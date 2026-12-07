-- 由 tools/extract_ddl.py 从 SPEC.md 第 4 节自动抽取，请勿手改
-- 1. 用户与访问令牌（token 唯一索引支撑 R6-3 的 P99 < 5ms）
CREATE TABLE IF NOT EXISTS sys_users (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  username      VARCHAR(64)     NOT NULL                COMMENT '登录名',
  password_hash CHAR(64)        NOT NULL                COMMENT 'SHA-256(密码+盐) 十六进制',
  api_token     CHAR(64)        NOT NULL                COMMENT '网关访问令牌，32 字节随机数的十六进制',
  role          VARCHAR(16)     NOT NULL                COMMENT 'ADMIN / DEVELOPER / END_USER',
  enabled       TINYINT         NOT NULL DEFAULT 1      COMMENT '1 启用，0 停用',
  created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_sys_users_api_token (api_token),
  UNIQUE KEY uk_sys_users_username (username)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '用户与访问令牌';

-- 2. 模型渠道（密钥只存密文，明文不出库）
CREATE TABLE IF NOT EXISTS model_channels (
  id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  channel_name     VARCHAR(64)     NOT NULL                COMMENT '渠道名，全局唯一',
  provider         VARCHAR(32)     NOT NULL                COMMENT 'OPENAI / DEEPSEEK / OLLAMA',
  base_url         VARCHAR(255)    NOT NULL                COMMENT '服务端地址',
  model_name       VARCHAR(64)     NOT NULL                COMMENT '模型标识，如 gpt-4o-mini',
  api_key_cipher   VARCHAR(512)    NOT NULL                COMMENT 'AES-256-GCM 密文，Base64(iv||ct||tag)',
  api_key_kid      VARCHAR(16)     NOT NULL                COMMENT '主密钥版本号，用于轮换',
  price_in_per_1k  DECIMAL(10,6)   NOT NULL DEFAULT 0      COMMENT '每千 input token 单价（元）',
  price_out_per_1k DECIMAL(10,6)   NOT NULL DEFAULT 0      COMMENT '每千 output token 单价（元）',
  avg_latency_ms   INT             NOT NULL DEFAULT 0      COMMENT '近 7 天平均首包延迟（ms），路由用',
  weight           INT             NOT NULL DEFAULT 100    COMMENT '加权轮询权重',
  priority         INT             NOT NULL DEFAULT 1      COMMENT '数值越小越优先',
  status           TINYINT         NOT NULL DEFAULT 1      COMMENT '1 启用，0 停用',
  created_at       DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at       DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_channels_name (channel_name),
  KEY idx_channels_provider_status (provider, status),
  KEY idx_channels_price (price_in_per_1k, price_out_per_1k)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '模型渠道';

-- 3. 工作流定义（按 key + version 版本化，回滚即取历史快照写成新版本）
CREATE TABLE IF NOT EXISTS workflow_definitions (
  id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  workflow_key VARCHAR(64)     NOT NULL                COMMENT '业务键，同一键多版本',
  name         VARCHAR(128)    NOT NULL                COMMENT '工作流名称',
  version      INT             NOT NULL                COMMENT '版本号，单调递增，从 1 开始',
  dag_json     JSON            NOT NULL                COMMENT 'DAG 定义（nodes/edges/config），格式见 WorkflowDefinitionDto',
  status       VARCHAR(16)     NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT / PUBLISHED / ARCHIVED',
  author_id    BIGINT UNSIGNED NOT NULL                COMMENT '作者 sys_users.id',
  remark       VARCHAR(255)    NULL                    COMMENT '提交备注',
  created_at   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_definitions_key_version (workflow_key, version),
  KEY idx_definitions_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '工作流定义（版本化）';

-- 4. 工作流实例（状态机在此表落库）
CREATE TABLE IF NOT EXISTS workflow_instances (
  id                 BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  workflow_key       VARCHAR(64)     NOT NULL                COMMENT '冗余业务键，便于按工作流检索',
  definition_id      BIGINT UNSIGNED NOT NULL                COMMENT 'workflow_definitions.id',
  definition_version INT             NOT NULL                COMMENT '运行时锁定的定义版本，不随定义漂移',
  status             VARCHAR(16)     NOT NULL                COMMENT 'DRAFT / RUNNING / PAUSED / COMPLETED / FAILED',
  trigger_user_id    BIGINT UNSIGNED NOT NULL                COMMENT '触发者 sys_users.id',
  context_json       JSON            NULL                    COMMENT 'ExecutionContext 快照，含 patternTraceLogs',
  error_msg          VARCHAR(512)    NULL                    COMMENT '失败原因摘要',
  started_at         DATETIME(3)     NULL                    COMMENT 'DRAFT→RUNNING 时写入',
  paused_at          DATETIME(3)     NULL                    COMMENT 'RUNNING→PAUSED 时写入',
  pause_total_ms     INT             NOT NULL DEFAULT 0      COMMENT '累计暂停时长，RESUME 时累加',
  finished_at        DATETIME(3)     NULL                    COMMENT '进入 COMPLETED / FAILED 时写入',
  created_at         DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at         DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_instances_status (status),
  KEY idx_instances_def (definition_id, definition_version),
  KEY idx_instances_user (trigger_user_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '工作流实例';

-- 5. 节点执行日志（两个耗时指标的唯一取数来源）
CREATE TABLE IF NOT EXISTS node_execution_logs (
  id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  instance_id      BIGINT UNSIGNED NOT NULL                COMMENT 'workflow_instances.id',
  node_id          VARCHAR(64)     NOT NULL                COMMENT 'DAG 内节点 id',
  node_name        VARCHAR(128)    NOT NULL                COMMENT '节点名称',
  node_type        VARCHAR(32)     NOT NULL                COMMENT 'PROMPT / LLM / TOOL / CONDITION / GROUP',
  seq_no           INT             NOT NULL                COMMENT '同实例内执行序号，从 1 递增',
  status           VARCHAR(16)     NOT NULL                COMMENT 'SUCCESS / FAILED / SKIPPED',
  channel_id       BIGINT UNSIGNED NULL                    COMMENT '实际命中的 model_channels.id',
  provider         VARCHAR(32)     NULL                    COMMENT '实际命中的 provider',
  input_tokens     INT             NOT NULL DEFAULT 0      COMMENT 'input token 数',
  output_tokens    INT             NOT NULL DEFAULT 0      COMMENT 'output token 数',
  cost_amount      DECIMAL(12,6)   NOT NULL DEFAULT 0      COMMENT '本次费用（元）',
  gateway_cost_ms  INT             NULL                    COMMENT 'R6-1 网关开销；NULL 表示非 LLM 节点',
  fallback_cost_ms INT             NULL                    COMMENT 'R6-2 故障切换耗时；NULL 表示未发生切换',
  pattern_trace_logs JSON          NULL                    COMMENT '命中的策略/状态/观察者轨迹',
  error_msg        VARCHAR(512)    NULL                    COMMENT '失败原因摘要',
  started_at       DATETIME(3)     NOT NULL                COMMENT '节点开始时刻',
  finished_at      DATETIME(3)     NOT NULL                COMMENT '节点结束时刻',
  PRIMARY KEY (id),
  KEY idx_logs_instance (instance_id, seq_no),
  KEY idx_logs_channel (channel_id),
  KEY idx_logs_gateway (gateway_cost_ms),
  KEY idx_logs_started (started_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '节点执行日志';
