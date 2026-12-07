-- 灵枢平台建表与种子数据（MySQL 8.0 / utf8mb4）
-- 建表一律 CREATE TABLE IF NOT EXISTS；种子数据一律 INSERT ... ON DUPLICATE KEY UPDATE id=id
-- 不使用 INSERT IGNORE（它会吞掉字段截断、唯一键缺失之类的真实错误）

CREATE TABLE IF NOT EXISTS sys_users (
  id          BIGINT       NOT NULL AUTO_INCREMENT,
  username    VARCHAR(64)  NOT NULL,
  api_token   VARCHAR(128) NOT NULL COMMENT '网关访问令牌',
  role        VARCHAR(16)  NOT NULL COMMENT 'ADMIN / DEVELOPER / END_USER',
  enabled     TINYINT      NOT NULL DEFAULT 1,
  created_at  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_sys_users_api_token (api_token),
  UNIQUE KEY uk_sys_users_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户与访问令牌';

CREATE TABLE IF NOT EXISTS model_channels (
  id             BIGINT        NOT NULL AUTO_INCREMENT,
  channel_name   VARCHAR(64)   NOT NULL,
  provider       VARCHAR(32)   NOT NULL COMMENT 'OPENAI / DEEPSEEK / OLLAMA',
  model_name     VARCHAR(64)   NOT NULL,
  base_url       VARCHAR(255)  NOT NULL DEFAULT '',
  api_key_cipher VARCHAR(512)  NOT NULL DEFAULT '',
  cost_per_1k    DECIMAL(10,6) NOT NULL DEFAULT 0 COMMENT '每千 token 单价（元）',
  avg_latency_ms INT           NOT NULL DEFAULT 0,
  priority       INT           NOT NULL DEFAULT 1,
  enabled        TINYINT       NOT NULL DEFAULT 1,
  created_at     DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_channels_name (channel_name),
  KEY idx_channels_priority (priority, enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='模型渠道';

CREATE TABLE IF NOT EXISTS workflow_definitions (
  id           BIGINT       NOT NULL AUTO_INCREMENT,
  workflow_key VARCHAR(64)  NOT NULL,
  name         VARCHAR(128) NOT NULL,
  version      INT          NOT NULL DEFAULT 1,
  dag_json     LONGTEXT     NOT NULL,
  status       VARCHAR(16)  NOT NULL DEFAULT 'PUBLISHED',
  author_id    BIGINT       NOT NULL DEFAULT 0,
  created_at   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_definitions_key_version (workflow_key, version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='工作流定义（版本化）';

CREATE TABLE IF NOT EXISTS workflow_instances (
  id            BIGINT       NOT NULL AUTO_INCREMENT,
  definition_id BIGINT       NOT NULL,
  workflow_key  VARCHAR(64)  NOT NULL,
  status        VARCHAR(16)  NOT NULL COMMENT 'DRAFT / RUNNING / PAUSED / COMPLETED / FAILED',
  current_node  VARCHAR(64)  NOT NULL DEFAULT '',
  error_msg     VARCHAR(512) NOT NULL DEFAULT '',
  started_at    DATETIME(3)  NULL,
  finished_at   DATETIME(3)  NULL,
  created_at    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_instances_definition (definition_id),
  KEY idx_instances_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='工作流实例';

CREATE TABLE IF NOT EXISTS node_execution_logs (
  id                BIGINT        NOT NULL AUTO_INCREMENT,
  instance_id       BIGINT        NOT NULL,
  node_id           VARCHAR(64)   NOT NULL,
  node_type         VARCHAR(32)   NOT NULL,
  prompt_tokens     INT           NOT NULL DEFAULT 0,
  completion_tokens INT           NOT NULL DEFAULT 0,
  cost              DECIMAL(12,6) NOT NULL DEFAULT 0,
  gateway_cost_ms   BIGINT        NOT NULL DEFAULT 0,
  fallback_cost_ms  BIGINT        NOT NULL DEFAULT 0,
  trace             TEXT          NULL,
  created_at        DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_logs_instance (instance_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='节点执行日志';

-- ---------- 种子数据 ----------
INSERT INTO sys_users (username, api_token, role, enabled)
VALUES ('admin', 'admin-token-0001', 'ADMIN', 1)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO sys_users (username, api_token, role, enabled)
VALUES ('developer', 'developer-token-0001', 'DEVELOPER', 1)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO sys_users (username, api_token, role, enabled)
VALUES ('enduser', 'enduser-token-0001', 'END_USER', 1)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO model_channels (channel_name, provider, model_name, base_url, api_key_cipher, cost_per_1k, avg_latency_ms, priority, enabled)
VALUES ('openai-mini', 'OPENAI', 'gpt-4o-mini', 'https://api.openai.com/v1', 'SIMULATED', 0.002000, 900, 1, 1)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO model_channels (channel_name, provider, model_name, base_url, api_key_cipher, cost_per_1k, avg_latency_ms, priority, enabled)
VALUES ('deepseek-chat', 'DEEPSEEK', 'deepseek-chat', 'https://api.deepseek.com/v1', 'SIMULATED', 0.001000, 600, 2, 1)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO model_channels (channel_name, provider, model_name, base_url, api_key_cipher, cost_per_1k, avg_latency_ms, priority, enabled)
VALUES ('local-ollama', 'OLLAMA', 'llama3.1:8b', 'http://localhost:11434', 'SIMULATED', 0.000000, 1500, 3, 1)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO workflow_definitions (workflow_key, name, version, dag_json, status, author_id)
VALUES ('demo-flow', '示例四节点流程', 1,
'{"workflowKey":"demo-flow","name":"示例四节点流程","nodes":[{"id":"n1","type":"PROMPT","name":"渲染提示词","config":{"template":"请回答：$(input)"}},{"id":"n2","type":"LLM","name":"模型推理","config":{"strategy":"COST_FIRST"}},{"id":"n3","type":"TOOL","name":"工具计算","config":{"tool":"math.eval","expression":"(1+2)*3.5"}},{"id":"n4","type":"PROMPT","name":"汇总输出","config":{"template":"计算与推理完成：$(input)"}}],"edges":[{"from":"n1","to":"n2"},{"from":"n2","to":"n3"},{"from":"n3","to":"n4"}]}',
'PUBLISHED', 1)
ON DUPLICATE KEY UPDATE id = id;
