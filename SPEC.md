# SPEC.md · 《灵枢：多模型智能路由与工作流编排平台》设计基线

> **地位**：本文档是本项目**唯一事实源（Single Source of Truth）**。`docs/01_requirements.md`、`docs/02_usecases.md`、`docs/diagrams/*.puml` 以及后续任何实现，只允许引用本文档已定义的**类名、包名、表名、字段名、状态名、指标名**，不得另起一套命名。
> **基线版本**：v1.0　**定稿日期**：2026-12-07　**阶段**：设计基线（只出文档与图，不写业务代码）

---

## 1. 技术栈与版本（逐项写死，全表禁用 latest / 稳定版等模糊表述）

| # | 组件 | 坐标 / 版本 | 用途 | 落地校验 |
|---|---|---|---|---|
| 1 | JDK | **Java 17**（本机 `D:\develop\java\jdk-17`，17.0.12） | 编译与运行；`maven.compiler.release=17` | `mvn -v` 输出 `Java version: 17.0.12` |
| 2 | Spring Boot | **org.springframework.boot:spring-boot-starter-parent:3.5.16** | 应用骨架、Web、Jackson、HikariCP | 中央仓库 `spring-boot-starter-parent` 版本清单含 3.5.16 |
| 3 | Web 起步依赖 | **org.springframework.boot:spring-boot-starter-web:3.5.16** | REST 入口、拦截器、内嵌 Tomcat | 随父 POM 继承 |
| 4 | ORM | **com.baomidou:mybatis-plus-spring-boot3-starter:3.5.19** | PO/Mapper 持久化 | 中央仓库版本清单含 3.5.19 |
| 5 | 数据库服务端 | **MySQL 8.0**（`utf8mb4`，排序规则 `utf8mb4_0900_ai_ci`，端口 3306） | 5 张表 | `SELECT VERSION()` |
| 6 | JDBC 驱动 | **com.mysql:mysql-connector-j:8.0.33** | 连接 MySQL 8.0 | 本项目锁定 8.0.33 |
| 7 | 大模型 SDK | **dev.langchain4j:langchain4j-open-ai:1.24.1** | OpenAI 兼容协议调用 | 中央仓库 `langchain4j-open-ai/maven-metadata.xml` 含 **1.24.1**，解析成功，**不启用 1.23.0 回退** |
| 8 | 前端编排画布 | **LogicFlow 1.2.26（本地化，随包内置）** | 浏览器端 DAG 编排画布 | 静态资源本地部署，无 CDN 依赖 |
| 9 | 编译期注解 | **org.projectlombok:lombok:1.18.34**（provided） | 样板代码；领域层允许 | `provided` 作用域，不产生运行时依赖 |
| 10 | JSON | **com.fasterxml.jackson.core:jackson-databind:2.19.2**（随 Boot 3.5.16） | infrastructure 层 DTO 序列化 | 仅 infrastructure 使用，domain 不得 import |
| 11 | 测试 | **org.junit.jupiter:junit-jupiter:5.11.4** ＋ **com.tngtech.archunit:archunit-junit5:1.3.0** | 分层规则 R1/R2 的自动化回归 | `mvn -q test` |
| 12 | 出图工具 | **PlantUML 1.2026.10** ＋ **Graphviz 2.44.1**（`tools/plantuml.jar`） | 7 份 PlantUML 渲染 300dpi PNG | `java -jar tools/plantuml.jar -version` |

> 版本变更规则：仅当某坐标在 Maven 中央仓库解析失败时才允许调整，且**只改本文档的对应一行**。本次已实测 `langchain4j-open-ai:1.24.1` 存在，故无任何变更。

---

## 2. 分层与依赖规则（硬规则，违反即缺陷）

包根：`com.lingshu`。四层与子包如下：

```text
com.lingshu
├── presentation            # 表现层：controller / web
├── application             # 应用层：filter / proxy / event / service
├── domain                  # 领域层：model / routing.strategy / workflow.node / workflow.state / workflow.builder / port
└── infrastructure          # 基础设施层：adapter / persistence / converter / config
```

### R1 依赖方向
- 允许：`presentation → application → domain`；`infrastructure → domain`（实现端口）与 `infrastructure → application`（仅装配，禁止反向被调）。
- **`application` 严禁 import `infrastructure` 的任何类**；需要能力时只依赖 `domain.port` 下的接口。
- `infrastructure` 通过**实现 `domain.port`** 提供能力（依赖倒置），Controller 只认应用服务与领域端口。
- 落地检查：`grep -rn "com.lingshu.infrastructure" src/main/java/com/lingshu/application` 必须 0 命中；ArchUnit `layeredArchitecture()` 回归。

### R2 domain 包禁止 import 的清单
| 禁止 | 原因 |
|---|---|
| `org.springframework.*` | 领域不得感知容器与 Web |
| `com.baomidou.*` | 领域不得感知 ORM |
| `dev.langchain4j.*` | 领域不得绑定厂商 SDK |
| `com.fasterxml.jackson.*` | 领域不得绑定序列化实现（含注解） |
| `jakarta.*` | 领域不得感知 Servlet/Jakarta EE |

允许 Lombok（`lombok.*`，编译期注解，不产生运行时依赖）；**禁止在领域模型上打任何 Jackson 注解**（`@JsonProperty`、`@JsonIgnore`、`@JsonFormat` 等一律不允许），序列化只发生在 infrastructure 的 DTO 上。

### R3 故障注入只能走请求头，领域模型不得含测试开关字段
- 领域模型（`UnifiedChatRequest`/`ModelChannel`/`WorkflowInstance` 等）**不得出现** `simulateFailure`、`debugMode`、`mockEnabled` 一类字段。
- 故障注入入口：HTTP 请求头 **`X-Simulate-Primary-Failure`**，由 `infrastructure` 的适配器（`OpenAIAdapter`）通过 `RequestContextHolder` 读取 `ServletRequestAttributes`，作用域**仅限当前请求线程**。
- 由此派生约束：**异步线程读不到该请求头**，因此本期 `CompositeNodeGroup` 一律串行执行，**不做并行节点**，不引入线程池跑节点。

### R4 JSON 只在 infrastructure 的 DTO + Converter 里过边界
- 三种 JSON 载荷：① DAG 定义 `WorkflowDefinitionDto`；② 节点配置 `WorkflowDefinitionDto.NodeDto#config`；③ `patternTraceLogs`（`ExecutionContext` 内）。
- 序列化/反序列化**只在** `infrastructure.converter` 完成；`WorkflowDefinitionConverter` 负责 `WorkflowDefinitionDto ⇄ WorkflowDefinition / WorkflowEdge` 的双向翻译，转成 domain 对象后才允许进入应用层。
- `NodeResult`、`ExecutionContext` 的 JSON 载荷由 `MySqlNodeLogRepositoryImpl` / `MySqlWorkflowRepositoryImpl` 调 DTO 完成，不在实体上挂注解。

### R5 一类一文件
每个类独立一个 `.java` 文件，**文件名 = 类名 = 第 3 节清单里的类名，逐字一致**（含大小写与缩写），不得合并内部类、不得改名。

### R6 三个指标必须真实打点（代码里必须有计时语句，不许估算）
| 指标 | 起点 t_a | 终点 t_b | 落库字段 | 目标 |
|---|---|---|---|---|
| 网关开销 | `WorkflowController#chat` 方法入口首行（t0 由 `GatewayTimingInterceptor#preHandle` 写入 ThreadLocal，Controller 首行读取，二者同刻） | `FallbackLLMProxy#chat` 内**调用主适配器 `chat()` 前一行**（t1） | `node_execution_logs.gateway_cost_ms` | P99 < 35 ms |
| 故障切换 | `FallbackLLMProxy#chat` 捕获主渠道异常的时刻（t1） | **备用适配器 `chat()` 被调用的时刻**（t2） | `node_execution_logs.fallback_cost_ms` | < 200 ms（不含备用渠道自身推理） |
| Token 校验 | 收到请求（`GatewayTimingInterceptor#preHandle` 首行，t_a） | `sys_users` 按 api_token 唯一索引查询返回（`MySqlUserRepositoryImpl#findByToken` 的 mapper 调用返回后一行，t_b） | Micrometer `Timer` `lingshu.token.verify`（本期不落表） | P99 < 5 ms |

- 计时统一 `System.nanoTime()`，差值除以 `1_000_000d` 后**向下取整**，小于 1 ms 记 1，避免 0 值被误判为“未打点”。
- 两个耗时字段（`gateway_cost_ms`、`fallback_cost_ms`）**由 `TraceLogObserver` 随 `WorkflowEvent` 写入 `node_execution_logs`**；报告中的数字一律由该表 `SELECT` 得到，禁止手填。
- 查询口径（报告引用原文）：
```sql
-- 网关开销 P99（近 1 天、LLM 节点、取最高的 10 条中的最大值）
SELECT MAX(gateway_cost_ms) AS p99_gateway_ms FROM (
  SELECT gateway_cost_ms FROM node_execution_logs
  WHERE gateway_cost_ms IS NOT NULL AND node_type = 'LLM' AND started_at >= NOW(3) - INTERVAL 1 DAY
  ORDER BY gateway_cost_ms DESC LIMIT 10) t;
-- 故障切换最坏值与次数
SELECT MAX(fallback_cost_ms) AS worst_fallback_ms, COUNT(*) AS fallback_times
FROM node_execution_logs WHERE fallback_cost_ms IS NOT NULL;
```

---

## 3. 类清单总表（75 个，A 组 51 + B 组 24，不得增删改名）

### 3.1 A 组：核心类 51 个（全部进 `04_class_diagram.puml`）

| 序号 | 类名 | 所属包 | 类型 | 一句话职责 | 关联设计模式 |
|---|---|---|---|---|---|
| 1 | UnifiedChatRequest | domain.model | class | 网关统一入参：token、workflowKey、messages、模型参数、幂等号 | — |
| 2 | UnifiedChatResponse | domain.model | class | 统一出参：content、usage、channelKey、两处耗时、traceId | — |
| 3 | ModelChannel | domain.model | class | 渠道值对象：provider、baseUrl、密钥密文引用、单价、平均延迟、权重、优先级、状态 | —（由工厂产出） |
| 4 | ExecutionContext | domain.model | class | 一次执行的上下文：入参、变量表、节点结果集、patternTraceLogs | — |
| 5 | WorkflowDefinition | domain.model | class | 工作流定义聚合根：workflowKey、version、节点树根、边集、发布状态 | —（被备忘录快照） |
| 6 | WorkflowInstance | domain.model | class | 工作流实例聚合根：当前状态、定义版本号、上下文快照、起止时间、错误信息 | 状态（行为委托 IWorkflowState） |
| 7 | WorkflowEdge | domain.model | class | DAG 边：fromNodeId、toNodeId、条件表达式、序号 | — |
| 8 | NodeResult | domain.model | class | 单节点结果：节点 id/名称/类型、状态、输出、tokens、费用、gatewayCostMs、fallbackCostMs | — |
| 9 | IRoutingStrategy | domain.routing.strategy | interface | 选路算法契约：select(candidates, request) 返回有序主备候选 | 策略 |
| 10 | CostFirstRoutingStrategy | domain.routing.strategy | class | 按千 token 单价升序选主渠道，最便宜者优先 | 策略 |
| 11 | LowLatencyRoutingStrategy | domain.routing.strategy | class | 按 avg_latency_ms 升序选主渠道，最快者优先 | 策略 |
| 12 | RoundRobinRoutingStrategy | domain.routing.strategy | class | 按 weight 加权轮询选主渠道，AtomicLong 游标保证单机单调 | 策略 |
| 13 | ModelRoutingEngine | domain.routing.strategy | class | 持有多策略，按请求参数与运行期开关选策略，产出有序主备候选链 | 策略（上下文） |
| 14 | AbstractWorkflowNode | domain.workflow.node | abstract class | 节点模板方法：validate → doExecute → 组装 NodeResult，统一异常与短路 | 组合（Component）+ 模板方法 |
| 15 | CompositeNodeGroup | domain.workflow.node | class | 组合节点：按边序号串行递归子节点，任一失败即中止并回填失败态 | 组合（Composite） |
| 16 | PromptTemplateNode | domain.workflow.node | class | 叶子节点：按变量表渲染 prompt 模板，产出文本结果 | 组合（Leaf） |
| 17 | LLMExecutionNode | domain.workflow.node | class | 叶子节点：经 ILLMClient（运行时为 FallbackLLMProxy）完成一次模型调用 | 组合（Leaf） |
| 18 | ToolInvocationNode | domain.workflow.node | class | 叶子节点：经 IToolPlugin 调用外部工具（本期为本地 MathEvalToolPlugin） | 组合（Leaf）+ 适配器 |
| 19 | ConditionBranchNode | domain.workflow.node | class | 叶子节点：按条件表达式判定后继分支，返回下一跳节点 id | 组合（Leaf） |
| 20 | WorkflowNodeFactory | domain.workflow.node | class | 按 nodeType 字符串（PROMPT/LLM/TOOL/CONDITION/GROUP）创建节点，消除散落 switch | 工厂 |
| 21 | IWorkflowState | domain.workflow.state | interface | 状态契约：canTransit(event)、onEnter(instance)、onExit(instance) | 状态 |
| 22 | DraftState | domain.workflow.state | class | 草稿态：仅允许 SUBMIT 事件 | 状态 |
| 23 | RunningState | domain.workflow.state | class | 运行态：允许 PAUSE / COMPLETE / FAIL | 状态 |
| 24 | PausedState | domain.workflow.state | class | 暂停态：允许 RESUME / FAIL | 状态 |
| 25 | CompletedState | domain.workflow.state | class | 完成态：终态，拒绝一切事件 | 状态 |
| 26 | FailedState | domain.workflow.state | class | 失败态：终态，拒绝一切事件 | 状态 |
| 27 | WorkflowStateFactory | domain.workflow.state | class | 按 status 字符串（DRAFT/RUNNING/PAUSED/COMPLETED/FAILED）取状态对象，含非法值兜底 | 工厂 |
| 28 | WorkflowBuilder | domain.workflow.builder | class | 分步构建 DAG（addNode/addEdge/build），构建期即做环路检测与孤立节点校验 | 建造者 |
| 29 | WorkflowMemento | domain.workflow.builder | class | 定义版本快照：workflowKey＋version＋DAG 深拷贝＋创建时刻 | 备忘录（Memento） |
| 30 | WorkflowCaretaker | domain.workflow.builder | class | 快照栈：push/latest/rollback 到指定版本 | 备忘录（Caretaker） |
| 31 | ILLMClient | domain.port | interface | 厂商无关调用契约：chat(UnifiedChatRequest, ModelChannel) → UnifiedChatResponse | 适配器（目标接口） |
| 32 | IToolPlugin | domain.port | interface | 外部工具契约：toolName()、invoke(args)；HTTP 插件与本地替身同一签名 | 适配器（目标接口） |
| 33 | IWorkflowRepository | domain.port | interface | 定义与实例的读写端口：save/updateStatus/findByKeyAndVersion/findInstance | —（端口，依赖倒置） |
| 34 | IChannelRepository | domain.port | interface | 渠道端口：listEnabled/findByProvider/save/updateStatus/delete | —（端口） |
| 35 | INodeLogRepository | domain.port | interface | 节点日志端口：append(NodeResult)、queryGatewayCostP99、queryFallbackMax | —（端口） |
| 36 | IUserRepository | domain.port | interface | 用户端口：findByToken（命中 api_token 唯一索引的单条查询） | —（端口） |
| 37 | AbstractRequestHandler | application.filter | abstract class | 责任链基类：setNext/handle 模板，命中即短路并记审计 | 责任链 |
| 38 | AuthCheckHandler | application.filter | class | 校验 api_token（经 IUserRepository），把用户与角色写入 ExecutionContext | 责任链 |
| 39 | RateLimitHandler | application.filter | class | 单机内存令牌桶限流，按 api_token 维度限速，超限直接拒绝 | 责任链 |
| 40 | SensitiveWordFilterHandler | application.filter | class | 敏感词前置拦截，命中即在网关侧拒答，不消耗 token | 责任链 |
| 41 | FallbackLLMProxy | application.proxy | class | 实现 ILLMClient，构造入参 Map<String, ILLMClient>；捕获主渠道异常后切备用并记录 fallback_cost_ms | 代理 |
| 42 | WorkflowEvent | application.event | class | 事件值对象：instanceId、nodeId、eventType、payload、occurredAt | 观察者（事件） |
| 43 | IExecutionObserver | application.event | interface | 观察者契约：onEvent(WorkflowEvent) | 观察者（Observer） |
| 44 | ExecutionEventBus | application.event | class | 注册与**同步**分发观察者，按 eventType 过滤；本期不使用线程池 | 观察者（Subject） |
| 45 | TokenBillingObserver | application.event | class | 累加 input/output tokens 与费用，调 INodeLogRepository 落 node_execution_logs | 观察者（ConcreteObserver） |
| 46 | TraceLogObserver | application.event | class | 写 pattern_trace_logs 与 gateway_cost_ms / fallback_cost_ms，供指标报表取值 | 观察者（ConcreteObserver） |
| 47 | WorkflowOrchestrationAppService | application.service | class | 编排侧用例：构建、保存版本、发布、回滚（走 WorkflowBuilder + WorkflowCaretaker） | —（应用服务，编排事务边界） |
| 48 | WorkflowExecutionAppService | application.service | class | 执行侧用例：开实例、递归执行节点组、驱动状态迁移、同步分发事件 | —（应用服务） |
| 49 | WorkflowController | presentation.controller | class | REST 入口：POST /api/chat、POST /api/workflows/{key}/run；入口首行取网关计时 t0 | 责任链（链的起点） |
| 50 | ModelChannelController | presentation.controller | class | 渠道 CRUD 与启停接口，仅管理员角色可用 | — |
| 51 | GlobalExceptionHandler | presentation.controller | class | @RestControllerAdvice 统一错误体（code/message/traceId），避免栈信息外泄 | — |

A 组小计：8 + 5 + 7 + 7 + 3 + 6 + 4 + 1 + 5 + 2 + 3 = **51**。

### 3.2 B 组：实现类 24 个（不进类图，报告以表格列出）

| 序号 | 类名 | 所属包 | 类型 | 一句话职责 | 关联设计模式 |
|---|---|---|---|---|---|
| 52 | LLMAdapterFactory | infrastructure.adapter | class | 按 provider 字符串产出 ILLMClient 实现并做单例缓存 | 工厂 |
| 53 | OpenAIAdapter | infrastructure.adapter | class | OpenAI 兼容协议实现 ILLMClient；用 RequestContextHolder 读 X-Simulate-Primary-Failure | 适配器 |
| 54 | DeepSeekAdapter | infrastructure.adapter | class | DeepSeek 协议实现 ILLMClient，字段映射与错误码归一 | 适配器 |
| 55 | OllamaLocalAdapter | infrastructure.adapter | class | 本地 Ollama 实现 ILLMClient，无密钥、零单价 | 适配器 |
| 56 | MathEvalToolPlugin | infrastructure.adapter | class | 本地数学求值工具，实现 IToolPlugin；**外部 HTTP 工具服务的离线替身** | 适配器 |
| 57 | ApiKeyCipher | infrastructure.adapter | class | AES-256-GCM 加密/解密 API Key，Base64(iv||密文||tag)，并输出脱敏串 | —（安全工具类） |
| 58 | SysUserPO | infrastructure.persistence | class | sys_users 表持久化对象（含 api_token、role、enabled） | — |
| 59 | ModelChannelPO | infrastructure.persistence | class | model_channels 表持久化对象 | — |
| 60 | WorkflowDefinitionPO | infrastructure.persistence | class | workflow_definitions 表持久化对象（dag_json 原文） | — |
| 61 | WorkflowInstancePO | infrastructure.persistence | class | workflow_instances 表持久化对象（status、context_json） | — |
| 62 | NodeExecutionLogPO | infrastructure.persistence | class | node_execution_logs 表持久化对象（含两处耗时字段） | — |
| 63 | SysUserMapper | infrastructure.persistence | interface | MyBatis-Plus BaseMapper<SysUserPO>，按 api_token 单条查询 | — |
| 64 | ModelChannelMapper | infrastructure.persistence | interface | BaseMapper<ModelChannelPO> | — |
| 65 | WorkflowDefinitionMapper | infrastructure.persistence | interface | BaseMapper<WorkflowDefinitionPO>，按 key+version 查询 | — |
| 66 | WorkflowInstanceMapper | infrastructure.persistence | interface | BaseMapper<WorkflowInstancePO>，按 status 条件更新 | — |
| 67 | NodeExecutionLogMapper | infrastructure.persistence | interface | BaseMapper<NodeExecutionLogPO>，含 P99 聚合查询 | — |
| 68 | MySqlUserRepositoryImpl | infrastructure.persistence | class | 实现 IUserRepository，token 校验唯一下推 SQL | —（端口实现） |
| 69 | MySqlChannelRepositoryImpl | infrastructure.persistence | class | 实现 IChannelRepository，负责 PO ⇄ ModelChannel 翻译 | —（端口实现） |
| 70 | MySqlWorkflowRepositoryImpl | infrastructure.persistence | class | 实现 IWorkflowRepository，DAG JSON 经 Converter 过边界，状态迁移用 CAS 更新 | —（端口实现） |
| 71 | MySqlNodeLogRepositoryImpl | infrastructure.persistence | class | 实现 INodeLogRepository，批量插入节点日志并执行指标聚合 SQL | —（端口实现） |
| 72 | WorkflowDefinitionDto | infrastructure.converter | class | DAG JSON 的结构化 DTO（nodes/edges/nodeConfig），只在此层出现 Jackson 注解 | —（DTO） |
| 73 | WorkflowDefinitionConverter | infrastructure.converter | class | WorkflowDefinitionDto ⇄ WorkflowDefinition/WorkflowEdge 双向翻译，兼做结构校验 | —（Converter） |
| 74 | AppBeanConfig | infrastructure.config | class | 只装配需手写的 Bean（FallbackLLMProxy、责任链、EventBus、Cipher），其余用 @Component | 工厂（装配） |
| 75 | GatewayTimingInterceptor | presentation.web | class | HandlerInterceptor：preHandle 记 t0 入 ThreadLocal、afterCompletion 汇总总耗时并回写 X-Gateway-Cost-Ms | —（Web 拦截器） |

B 组小计：6 + 14 + 2 + 1 + 1 = **24**。全表合计 **75**，CSV 副本见 `docs/class_manifest.csv`。

---
## 4. 数据模型（5 张表的完整 DDL，MySQL 8.0）

表清单：`sys_users`、`model_channels`、`workflow_definitions`、`workflow_instances`、`node_execution_logs`。字符集一律 `utf8mb4`。

```sql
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
```

可执行副本：`sql/schema.sql`（由 `tools/extract_ddl.py` 从本节抽取，保证与 SPEC 逐字一致，已在 `lingshu` 库跑通）。

---
## 5. 状态机：`WorkflowInstance` 状态迁移表

状态集：`DRAFT`、`RUNNING`、`PAUSED`、`COMPLETED`、`FAILED`。落库字段：`workflow_instances.status`。

| # | 当前态 | 事件 | 目标态 | 落库字段与动作 |
|---|---|---|---|---|
| T1 | DRAFT | SUBMIT（提交执行） | RUNNING | `status='RUNNING'`, `started_at=NOW(3)`, `updated_at` 自动 |
| T2 | RUNNING | PAUSE（暂停） | PAUSED | `status='PAUSED'`, `paused_at=NOW(3)` |
| T3 | PAUSED | RESUME（恢复） | RUNNING | `status='RUNNING'`, `pause_total_ms = pause_total_ms + TIMESTAMPDIFF(MICROSECOND, paused_at, NOW(3))/1000`, `paused_at=NULL` |
| T4 | RUNNING | COMPLETE（全部节点成功） | COMPLETED | `status='COMPLETED'`, `finished_at=NOW(3)`, `context_json=终态快照` |
| T5 | RUNNING | FAIL（任一节点或渠道异常超出降级范围） | FAILED | `status='FAILED'`, `finished_at=NOW(3)`, `error_msg=摘要` |
| T6 | PAUSED | FAIL（暂停期间取消或超时） | FAILED | `status='FAILED'`, `finished_at=NOW(3)`, `error_msg='cancelled'` |
| T7 | DRAFT | ABANDON（草稿作废） | FAILED | `status='FAILED'`, `error_msg='abandoned'`, `finished_at=NOW(3)` |

非法迁移一律由 `IWorkflowState#canTransit` 拦截并抛 `IllegalStateException`，**不落库**：

| 当前态 | 被拒绝的事件 | 目标态 | 拦截位置 |
|---|---|---|---|
| DRAFT | PAUSE / RESUME / COMPLETE / FAIL | — | `DraftState#canTransit` 返回 false |
| RUNNING | SUBMIT / RESUME | — | `RunningState#canTransit`（防重复提交，幂等） |
| PAUSED | SUBMIT / PAUSE / COMPLETE | — | `PausedState#canTransit` |
| COMPLETED | 任意 | — | `CompletedState#canTransit` 恒 false |
| FAILED | 任意 | — | `FailedState#canTransit` 恒 false |

并发约束：迁移以 `UPDATE workflow_instances SET status=? WHERE id=? AND status=?` 的 CAS 形式提交；影响行数为 0 视为并发冲突，重读后按上表重新判定。

---
## 6. 指标定义（三个指标，测量起止点唯一）

| 指标 | 代号 | 起点 | 终点 | 是否含 LLM / 网络 | 目标 | 落库位置 |
|---|---|---|---|---|---|---|
| 网关开销 | M-GW | `WorkflowController` 方法入口首行（= `GatewayTimingInterceptor#preHandle` 记录的 t0） | 适配器 `chat()` 被调用前一行（`FallbackLLMProxy` 内 t1） | **不含** LLM 调用与网络；**含**责任链、路由决策、DB 读 | P99 < 35 ms | `node_execution_logs.gateway_cost_ms` |
| 故障切换 | M-FB | `FallbackLLMProxy` 捕获主渠道异常的时刻（t1） | 备用适配器 `chat()` 被调用的时刻（t2） | 不含备用渠道自身推理耗时 | < 200 ms | `node_execution_logs.fallback_cost_ms` |
| Token 校验 | M-TK | 收到请求（`GatewayTimingInterceptor#preHandle` 首行，t_a） | `sys_users` 按 api_token 唯一索引查询返回（`MySqlUserRepositoryImpl#findByToken` 返回后一行，t_b） | 不含限流与敏感词 | P99 < 5 ms | Micrometer `Timer lingshu.token.verify` |

测量方法（三条统一）：① 打点用 `System.nanoTime()`，同一请求线程内成对出现；② 采样 1000 次，P99 = 升序第 990 个样本；③ 报告中的数字**只能**由 `node_execution_logs` 的 `SELECT`（见 R6 两条 SQL）或 Micrometer `/actuator/metrics/lingshu.token.verify` 得到，禁止手填与估算。

---
## 7. 约束与假设

| 编号 | 约束 / 假设 | 影响 |
|---|---|---|
| A-1 | **单机部署**：不引入注册中心、消息队列、分布式缓存 | 所有状态在单 JVM 内，无跨节点一致性设计 |
| A-2 | **限流为单机内存令牌桶**（`RateLimitHandler` 持 `ConcurrentHashMap<token, Bucket>`） | 多实例扩容时限额近似 N 倍，本期不做分布式限流 |
| A-3 | **DAG 串行执行**：`CompositeNodeGroup` 按边序号逐个执行子节点，不用线程池 | 由 R3（`RequestContextHolder` 仅当前请求线程可见）决定 |
| A-4 | **真实模型走模拟模式**：三个适配器在 `lingshu.llm.simulate=true` 下返回确定性桩响应（固定 tokens、120–300ms 延迟） | 指标可复现；切真实渠道只改配置 |
| A-5 | **一键回滚仅回滚定义版本**，不回滚已运行实例：回滚写入新的 `workflow_definitions` 行（version+1，内容取旧快照），历史实例仍锁定原 `definition_version` | 审计可追溯 |
| A-6 | 敏感词库为本地内置文本（`classpath:sensitive-words.txt`），不做热更新 | 离线资源，非外部服务 |
| A-7 | 本机开发库为 MySQL **9.4.0**（与 8.0 协议兼容），目标部署为 **MySQL 8.0**；DDL 只用 8.0 语法 | 部署切换不改 DDL |
| A-8 | 外部工具服务本期以本地 `MathEvalToolPlugin` 实现，`IToolPlugin` 签名与 HTTP 插件完全一致 | 后续换 HTTP 插件不改领域与应用层 |
| A-9 | 不接入真实计费，费用由 `price_in_per_1k/price_out_per_1k × tokens` 计算，单位元、保留 6 位小数 | 账单为内部核算值 |
| A-10 | 主密钥（KEK）来自环境变量 `LINGSHU_KEK`（32 字节 Base64），**不入库、不写日志** | 库中只有 `api_key_cipher` 与 `api_key_kid` |

---
## 8. 设计模式应用清单（10 条）

| # | 模式 | 位置（包.类） | 解决的具体问题 |
|---|---|---|---|
| 1 | 策略 | `domain.routing.strategy.ModelRoutingEngine` ＋ `IRoutingStrategy` 三实现 | 多选路算法（最便宜 / 最低延迟 / 加权轮询）可插拔，运行期按请求参数切换，新增算法只加类不改引擎 |
| 2 | 组合 | `domain.workflow.node.AbstractWorkflowNode` ＋ `CompositeNodeGroup` | 单节点与节点组统一 `execute`，支持嵌套子流程；`ConditionBranchNode` 决定后继走向 |
| 3 | 状态 | `domain.workflow.state.IWorkflowState` 及 5 个子类 | 拦截非法迁移（如 COMPLETED 后再 PAUSE），状态行为内聚，`if-else` 从应用服务里消失 |
| 4 | 建造者 | `domain.workflow.builder.WorkflowBuilder` | 复杂 DAG 分步构建（addNode / addEdge / build），构建期即做环路检测与孤立节点校验 |
| 5 | 备忘录 | `domain.workflow.builder.WorkflowMemento` ＋ `WorkflowCaretaker` | 定义版本快照与一键回滚，回滚不触碰已运行实例 |
| 6 | 适配器 | `infrastructure.adapter.OpenAIAdapter` / `DeepSeekAdapter` / `OllamaLocalAdapter` / `MathEvalToolPlugin` | 屏蔽厂商 API 差异，统一到 `ILLMClient` / `IToolPlugin` 两个端口 |
| 7 | 工厂 | `LLMAdapterFactory` / `WorkflowNodeFactory` / `WorkflowStateFactory` | 分别按 provider、nodeType、status 创建对象，消除散落在应用层的 switch |
| 8 | 责任链 | `application.filter.AbstractRequestHandler` 及 `AuthCheckHandler` / `RateLimitHandler` / `SensitiveWordFilterHandler` | 鉴权、限流、敏感词可插拔串联，命中即短路，顺序在 `AppBeanConfig` 一次装配 |
| 9 | 代理 | `application.proxy.FallbackLLMProxy` | 透明拦截主渠道故障并降级到备用，调用方（`LLMExecutionNode`）无感 |
| 10 | 观察者 | `application.event.ExecutionEventBus` ＋ `TokenBillingObserver` / `TraceLogObserver` | 执行完成事件解耦计费与链路日志，新增订阅方不改执行流程 |
