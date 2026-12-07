# 02 核心用例规约 · 灵枢：多模型智能路由与工作流编排平台

| 项 | 内容 |
|---|---|
| 文档编号 | LS-UC-02 |
| 版本 | v1.0（2026-12-07） |
| 事实源 | `SPEC.md` v1.0 |
| 用例来源 | `docs/01_requirements.md` 第 3.5 节 18 个用例中的 3 个核心用例 |
| 命名约束 | 本文 3 个用例名与 `docs/diagrams/01_usecase.puml` 中的用例名**逐字一致**：`触发工作流执行`、`路由模型请求`、`编排与回滚工作流` |

---

## 用例 1

### 1.1 用例编号

`UC-14`

### 1.2 用例名

**触发工作流执行**

### 1.3 参与者

| 参与者 | 类型 | 在用例中的职责 |
|---|---|---|
| 终端用户 | 内部角色 `END_USER` | 携带访问令牌发起执行请求，指定工作流键与输入变量 |
| 开发者 | 内部角色 `DEVELOPER` | 提供已发布的工作流版本；执行失败时查看链路定位问题 |
| 外部大模型 API | 外部系统 | 在 LLM 节点被调用，返回推理结果或异常（异常可触发降级） |
| 外部工具服务 | 外部系统 | 在工具节点被调用；本期由本地 `MathEvalToolPlugin` 离线替身承担，端口 `IToolPlugin` 与外部 HTTP 插件一致 |
| 管理员 | 内部角色 `ADMIN` | 保障渠道可用与额度；查看执行监控 |

### 1.4 前置条件

1. 终端用户的令牌有效且账号 `enabled = 1`（`sys_users` 命中 `uk_sys_users_api_token`）。
2. 目标 `workflow_key` 存在一条 `status = 'PUBLISHED'` 的 `workflow_definitions` 记录。
3. `model_channels` 中至少有一条 `status = 1` 的启用渠道，`api_key_cipher` 可被 `ApiKeyCipher` 解密。
4. 请求未超过 `RateLimitHandler` 的令牌桶配额，且未命中敏感词。

### 1.5 主流程

| 步 | 参与者 | 动作 |
|---|---|---|
| 1 | 终端用户 | 提交 `POST /api/workflows/{key}/run`，请求头带令牌，请求体带输入变量。 |
| 2 | 系统（`WorkflowController`） | 方法入口首行取 t0（`GatewayTimingInterceptor#preHandle` 已写入 ThreadLocal），把报文装配为 `UnifiedChatRequest`。 |
| 3 | 系统（`AbstractRequestHandler` 链） | `AuthCheckHandler` 经 `IUserRepository#findByToken` 做唯一索引单条查询完成令牌校验并记录 Token 校验终点；`RateLimitHandler` 扣减令牌桶；`SensitiveWordFilterHandler` 扫描输入。三者全过，继续。 |
| 4 | 系统（`ExecutionContext`） | 把用户 `id`、`role`、输入变量、`traceId` 写入执行上下文，初始化空的节点结果集与 `patternTraceLogs`。 |
| 5 | 系统（`WorkflowExecutionAppService`） | 读取该键最新 PUBLISHED 版本（含 `dag_json`，经 `WorkflowDefinitionConverter` 还原为 `WorkflowDefinition`），创建 `WorkflowInstance`，`definition_version` 锁定到本次读取的版本号。 |
| 6 | 系统（`WorkflowStateFactory` + `DraftState`） | 实例处于 `DRAFT`，接收 `SUBMIT` 事件，`canTransit` 通过，`onExit` 写入 `status='RUNNING'`、`started_at=NOW(3)`，`IWorkflowRepository` 落 `workflow_instances`。 |
| 7 | 系统（`CompositeNodeGroup` + `WorkflowNodeFactory`） | 从根节点开始，按边的 `seq_no` **串行**递归：工厂按 `nodeType` 造 `PromptTemplateNode` / `LLMExecutionNode` / `ToolInvocationNode` / `ConditionBranchNode`，`PromptTemplateNode` 先用变量表渲染 prompt。 |
| 8 | 系统 + 外部大模型 API | `LLMExecutionNode` 调 `ILLMClient`（运行时为 `FallbackLLMProxy`）。代理按 `ModelRoutingEngine` 给出的候选序调主渠道适配器；此处记录网关开销终点 t1，落 `gateway_cost_ms` 初值。 |
| 9 | 系统 | 节点结果封装为 `NodeResult` 回填 `ExecutionContext`；`ExecutionEventBus` **同步**分发 `WorkflowEvent`，`TokenBillingObserver` 累加 tokens 与费用、`TraceLogObserver` 写 `pattern_trace_logs` 与两处耗时，二者经 `INodeLogRepository` 落 `node_execution_logs`。 |
| 10 | 系统（`RunningState` → `CompletedState`） | 根节点返回成功，实例接收 `COMPLETE` 事件，写入 `status='COMPLETED'`、`finished_at=NOW(3)`、`context_json` 终态快照。 |
| 11 | 系统（`UnifiedChatResponse`） | 汇总各节点结果、总 tokens、总费用、命中渠道与两处耗时，返回 200 与统一响应体。 |

### 1.6 异常流

| 编号 | 触发条件 | 处理 |
|---|---|---|
| E-1 | 令牌缺失 / 无效 / 账号 `status=0` | `AuthCheckHandler` 立即短路，不进入路由与执行；`GlobalExceptionHandler` 返回 401（令牌无效）或 403（账号停用），错误体含 `code`、`message`、`traceId`，不写 `workflow_instances`。 |
| E-2 | 令牌桶耗尽 | `RateLimitHandler` 拒绝，返回 429 与 `Retry-After`（按桶容量与补充速率算出），零模型调用、零计费。 |
| E-3 | 输入命中敏感词 | `SensitiveWordFilterHandler` 拒答，返回 400，`error_msg` 记命中片段哈希（不落原文），实例不创建。 |
| E-4 | 目标 `workflow_key` 无 PUBLISHED 版本 | `WorkflowExecutionAppService` 抛领域异常，返回 404，提示“未发布的工作流”。 |
| E-5 | 建实例时 DAG 与定义版本不一致（例如读到 `dag_json` 解析失败） | `WorkflowDefinitionConverter` 抛转换异常，实例以 `status='FAILED'`、`error_msg='dag_invalid'`、`finished_at` 落库后返回 500。 |
| E-6 | 节点执行超时或抛业务异常 | `AbstractWorkflowNode` 捕获并回填失败 `NodeResult`，`CompositeNodeGroup` 立即中止后续节点；实例由 `RunningState` 收到 `FAIL` 迁到 `FAILED`，写 `finished_at` 与 `error_msg`，已成功节点的日志保留。 |
| E-7 | 用户在执行中申请暂停 | `RunningState` 收 `PAUSE` 迁 `PAUSED`，写 `status` 与 `paused_at`；恢复时按 SPEC 表 T3 累加 `pause_total_ms` 后回到 `RUNNING`。 |

### 1.7 后置条件

1. `workflow_instances` 有且仅有一条本次实例记录，`status` ∈ {`COMPLETED`, `FAILED`}（暂停场景可为 `PAUSED` 且带 `paused_at`）。
2. `node_execution_logs` 按节点逐条落库，`seq_no` 连续，LLM 节点的 `gateway_cost_ms` 非空；发生切换的节点 `fallback_cost_ms` 非空。
3. 本次执行的 tokens 与费用可从 `node_execution_logs` 聚合得出，无需二次计算；`ExecutionContext.patternTraceLogs` 可复现变更轨迹。
4. 令牌桶按本次消耗扣减，未产生费用的请求不计入账单。

---

## 用例 2

### 2.1 用例编号

`UC-07`

### 2.2 用例名

**路由模型请求**

### 2.3 参与者

| 参与者 | 类型 | 在用例中的职责 |
|---|---|---|
| 终端用户 | 内部角色 `END_USER` | 发起请求，可通过参数指定选路策略偏好 |
| 开发者 | 内部角色 `DEVELOPER` | 指定 `strategy` 参数、维护渠道权重与优先级，观察策略效果 |
| 外部大模型 API | 外部系统 | 主渠道与备用渠道的对端；正常返回结果，或返回异常触发降级 |
| 管理员 | 内部角色 `ADMIN` | 维护渠道台账、单价与平均延迟，决定候选集合 |

### 2.4 前置条件

1. `model_channels` 中启用渠道不少于 2 条（一条可作主、一条可作备）。
2. 每条渠道的 `api_key_cipher` 可由 `ApiKeyCipher` 用 `LINGSHU_KEK` 解密；`api_key_kid` 与当前主密钥版本匹配。
3. `ModelRoutingEngine` 已装配 3 套 `IRoutingStrategy` 实现；请求的 `strategy` 参数合法（`cost` / `latency` / `roundrobin`）或为空。

### 2.5 主流程

| 步 | 参与者 | 动作 |
|---|---|---|
| 1 | 终端用户 | 提交请求，`strategy` 缺省时按成本优先处理。 |
| 2 | 系统（`AuthCheckHandler`） | 校验令牌通过，`ExecutionContext` 中带上角色与用户 id。 |
| 3 | 系统（`IChannelRepository`） | 一次性查出全部启用渠道（`status = 1`），按 `priority` 预排序，过滤掉解密失败的脏渠道。 |
| 4 | 系统（`ModelRoutingEngine`） | 按 `strategy` 选中一个 `IRoutingStrategy` 实现（`CostFirstRoutingStrategy` / `LowLatencyRoutingStrategy` / `RoundRobinRoutingStrategy`），把候选渠道交给它排序，得到**有序主备链**。 |
| 5 | 系统（`FallbackLLMProxy`） | 取候选链首位为主渠道，通过 `LLMAdapterFactory` 取得对应 provider 的适配器（`OpenAIAdapter` / `DeepSeekAdapter` / `OllamaLocalAdapter`）。 |
| 6 | 系统 | 记录 t1（此刻 = 调用主适配器 `chat()` 的上一行），与 t0 相减即得网关开销，写 `gateway_cost_ms`。 |
| 7 | 外部大模型 API | 主渠道正常返回，`UnifiedChatResponse` 带上 `channelKey`、usage 与 t1 时刻。 |
| 8 | 系统（`NodeResult` + `TraceLogObserver`） | 结果回填，观察者把命中渠道、网关开销、`pattern_trace_logs`（含策略名与候选序）写入 `node_execution_logs`。 |
| 9 | 系统（`ExecutionEventBus`） | 同步分发事件，`TokenBillingObserver` 按主渠道单价结算费用。 |
| 10 | 系统（`UnifiedChatResponse`） | 返回统一响应体；`fallback_cost_ms` 为空表示本次未降级。 |

### 2.6 异常流

| 编号 | 触发条件 | 处理 |
|---|---|---|
| E-1 | 主渠道超时 / 5xx / 限流（429） | `FallbackLLMProxy` 在 catch 块首行记 t1；按候选链取下一渠道，经工厂取备用适配器，在**调用 `chat()` 的前一行**记 t2；`fallback_cost_ms = t2 − t1`，目标 < 200 ms；成功后按备用渠道单价计费，并在 `pattern_trace_logs` 记 `primary=<渠道名>, fallback=<渠道名>, reason=<异常类>`。 |
| E-2 | 请求头带 `X-Simulate-Primary-Failure: true` | `OpenAIAdapter` 经 `RequestContextHolder` 读到头后直接抛受控异常，用于回归验证 E-1 全链路，不污染领域模型、不改数据库。 |
| E-3 | 候选链全部失败 | 代理抛 `AllChannelsFailedException`，`AbstractWorkflowNode` 捕获并回填失败 `NodeResult`，实例迁 `FAILED`，返回 502；`node_execution_logs` 记每个失败渠道的尝试轨迹，`fallback_cost_ms` 记最后一次切换耗时。 |
| E-4 | 启用渠道为 0 条 | `ModelRoutingEngine` 抛出 `NoChannelAvailableException`，返回 503，不进入代理，`gateway_cost_ms` 仍落库以便定位是“路由空”而非“模型慢”。 |
| E-5 | `strategy` 为非枚举值 | 引擎回退到成本优先并在 `pattern_trace_logs` 记 `strategy=COST_FIRST (fallback from invalid input)`，不报 500。 |
| E-6 | 主渠道返回内容为空但 HTTP 200 | 视为软失败：代理按可配置开关（默认开启）切备用，`pattern_trace_logs` 记 `reason=EMPTY_CONTENT`，避免空答案穿过网关。 |
| E-7 | `api_key_cipher` 解密失败（主密钥版本不匹配） | `ApiKeyCipher` 抛 `KeyDecryptException`，该渠道在候选集合阶段即被剔除，并在监控计数；若剔除后无渠道可用，转 E-4。 |

### 2.7 后置条件

1. 一次请求只产生一条 LLM 节点的 `node_execution_logs` 记录，其 `channel_id` 为**最终成功**的渠道。
2. `gateway_cost_ms` 必填；发生降级时 `fallback_cost_ms` 必填，且两者互不包含（前者到主适配器调用前，后者从异常到备用调用）。
3. 费用按实际成功渠道的单价结算，未成功渠道不计费。
4. 报表可取 `SELECT MAX(fallback_cost_ms), COUNT(*) FROM node_execution_logs` 得到最坏切换耗时与降级次数。

---

## 用例 3

### 3.1 用例编号

`UC-11`

### 3.2 用例名

**编排与回滚工作流**

### 3.3 参与者

| 参与者 | 类型 | 在用例中的职责 |
|---|---|---|
| 开发者 | 内部角色 `DEVELOPER` | 在画布上搭 DAG、保存版本、选择历史版本回滚 |
| 管理员 | 内部角色 `ADMIN` | 审核发布、保障渠道可用；可执行同一操作 |
| 外部工具服务 | 外部系统 | 工具节点的对端；本期为 `MathEvalToolPlugin` 离线替身 |
| 外部大模型 API | 外部系统 | LLM 节点声明的目标模型，用于校验渠道可用性 |

### 3.4 前置条件

1. 操作者令牌有效且 `role` ∈ {`ADMIN`, `DEVELOPER`}。
2. 目标 `workflow_key` 已存在（新建时首版允许为空历史）。
3. 画布导出的 DAG JSON 结构合规：节点 `nodeType` 在枚举内，边指向存在的节点。

### 3.5 主流程

| 步 | 参与者 | 动作 |
|---|---|---|
| 1 | 开发者 | 在本地化 LogicFlow 1.2.26 画布上放置节点、连边、填写节点配置。 |
| 2 | 开发者 | 点击保存，浏览器提交 DAG JSON 与 `workflow_key`。 |
| 3 | 系统（`WorkflowController` → `WorkflowOrchestrationAppService`） | 校验角色与请求体结构，把 JSON 交给 `WorkflowDefinitionConverter` 反序列化为 `WorkflowDefinitionDto`。 |
| 4 | 系统（`WorkflowDefinitionConverter`） | DTO 转领域对象：`nodes` → `AbstractWorkflowNode` 树，`edges` → `WorkflowEdge` 集合，节点配置转 `Map<String,Object>`；此层是唯一允许出现 Jackson 注解的位置。 |
| 5 | 系统（`WorkflowBuilder`） | `addNode` / `addEdge` 逐步装配，`build` 时执行**环路检测**（DFS 染色）与孤立节点校验；检测失败即抛异常，不落库。 |
| 6 | 系统（`WorkflowBuilder` → `WorkflowDefinition`） | 产出不可变定义对象，版本号 = 该 `workflow_key` 现有最大版本 + 1，`status='DRAFT'`。 |
| 7 | 系统（`WorkflowCaretaker`） | 把本次定义包成 `WorkflowMemento` 压入快照栈；`IWorkflowRepository` 落 `workflow_definitions`（`dag_json` 存 DTO 序列化结果）。 |
| 8 | 开发者 | 发布：调用发布接口，`status` 由 `DRAFT` 置 `PUBLISHED`；此后执行侧只读 PUBLISHED 版本。 |
| 9 | 开发者 | 发现新版本效果变差，选择历史版本执行一键回滚。 |
| 10 | 系统（`WorkflowCaretaker` → `WorkflowMemento`） | `rollback(targetVersion)` 取出对应快照，校验其 DAG 完整性，按 version+1 **写入一条新记录**（内容等于旧快照），把被回滚到的内容标为当前最新 PUBLISHED。 |
| 11 | 系统（`WorkflowOrchestrationAppService`） | 提交事务，返回新版本号与回滚来源版本；**不修改**任何已存在的 `workflow_instances` 行。 |

### 3.6 异常流

| 编号 | 触发条件 | 处理 |
|---|---|---|
| E-1 | DAG 存在环路 | `WorkflowBuilder#build` 抛 `CyclicGraphException`，返回 400，响应体给出环路节点路径（如 `n3 → n5 → n3`），本次不写入任何版本。 |
| E-2 | 存在孤立节点（无入边且非根） | 抛 `OrphanNodeException`，返回 400 并列出节点 id，提示补边或删除。 |
| E-3 | `nodeType` 不在枚举内 | `WorkflowDefinitionConverter` 或 `WorkflowNodeFactory` 抛 `UnknownNodeTypeException`，返回 400，不做兜底推断，避免静默跑错节点。 |
| E-4 | 版本号并发冲突（两个开发者同时保存） | `uk_definitions_key_version (workflow_key, version)` 唯一键冲突，服务重算版本号后重试一次；仍冲突则返回 409。 |
| E-5 | 回滚目标版本不存在或已 ARCHIVED | `WorkflowCaretaker#rollback` 抛 `MementoNotFoundException`，返回 404，当前最新版本保持不变。 |
| E-6 | 非管理员/开发者调用编排接口 | 角色判定失败，返回 403；`ModelChannelController` 同理，渠道增删改仅管理员可用。 |
| E-7 | 回滚后 DAG 引用的工具名已下线 | 保存能成功但发布校验失败：发布前用 `IToolPlugin#toolName` 做一次存在性核查，缺失即返回 422 并指出节点 id。 |

### 3.7 后置条件

1. `workflow_definitions` 追加一条新版本记录，`uk_definitions_key_version` 不冲突；历史版本行保持原样，作为审计证据。
2. 回滚生成的新行内容与该历史快照一致，且 `version` 为当前最大值 + 1——**回滚不是删除，也不是覆盖**。
3. 已运行的 `workflow_instances` 仍指向其原始 `definition_version`，`status` 与 `context_json` 不被本次操作改动。
4. `WorkflowMemento`/`WorkflowCaretaker` 快照栈与被回滚内容可在 `pattern_trace_logs` 中追溯（记录源版本与目标版本号）。
