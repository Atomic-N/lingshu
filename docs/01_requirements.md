# 01 需求规格说明书 · 灵枢：多模型智能路由与工作流编排平台

| 项 | 内容 |
|---|---|
| 文档编号 | LS-REQ-01 |
| 版本 | v1.0 |
| 日期 | 2026-12-07 |
| 事实源 | `SPEC.md` v1.0（本文所有类名、表名、字段名、指标名、用例名均取自该文件，不另立命名） |
| 上游 / 下游 | 上游：无；下游：`docs/02_usecases.md`、`docs/diagrams/*.puml` |

---

## 1 项目背景与目标

### 1.1 背景
过去两年，企业内部接入大模型的方式基本是“一处业务、一个 SDK、一把 API Key”。业务方各自在代码里写死厂商地址与密钥，结果是同一家公司同时存在 OpenAI、DeepSeek、本地 Ollama 三条调用链，字段映射、错误码、超时重试各写一套。这种做法的代价在三个方向上同时显现。

**第一是选型被锁死。** 模型价格与延迟每月都在变：同一个任务，上午用最贵的旗舰模型是划算的，下午换到便宜 60% 的轻量模型同样能过；某厂商降价或限流，业务代码却要改一遍才能切过去。没有统一的选路层，就没有“按成本 / 按延迟 / 按权重”动态调度候选模型的可能，成本优化只能靠人工拍板。

**第二是故障不可控。** 单一渠道一旦超时或返回 5xx，调用方直接失败。工程上想要的降级是“主渠道异常后 200 毫秒内静默切到备用渠道，调用方无感”，而这要求调用点之上有一层能截获异常、持有备用候选、并且把切换耗时如实记录下来的结构。散落在各业务里的 try-catch 做不到这一点，也留不下可用于验收的度量数据。

**第三是流程难以复用。** 真实业务很少是“一次问答”，往往是“模板渲染 → 模型推理 → 工具计算 → 条件分支 → 再推理”的多步链路。用 if-else 硬编码的业务代码既画不出流程图，也无法版本化、无法回滚：改一处 prompt 就上线，出问题只能靠回滚整个应用包。

《灵枢》要解决的正是这三件事：**把模型接入收敛成一条统一网关，把选路收敛成可插拔策略，把多步链路收敛成可版本化的 DAG，并让每一次调用的成本与耗时都有账可查**。

### 1.2 目标
1. 统一接入：对外只暴露 `UnifiedChatRequest` / `UnifiedChatResponse` 一对模型，屏蔽至少 3 家 provider（OpenAI、DeepSeek、本地 Ollama）的协议差异；新增厂商只加一个适配器类，不改应用层。
2. 可插拔选路：`ModelRoutingEngine` 持有多套 `IRoutingStrategy`，支持按成本优先、按延迟优先、按权重轮询三种算法，运行期按请求参数切换。
3. 静默降级：主渠道异常时由 `FallbackLLMProxy` 透明切换到备用渠道，切换本身耗时有独立度量，目标小于 200 ms。
4. 可视化编排：浏览器端用本地化 LogicFlow 1.2.26 画布产出 DAG，服务端用组合模式串行执行，支持嵌套子流程与条件分支。
5. 可观测与可计费：每个节点的 tokens、费用、网关开销、切换耗时全部落 `node_execution_logs`，报表数字只从该表 `SELECT` 而来。
6. 安全：API Key 以 AES-256-GCM 加密后入库，明文不出库、不进日志、不进响应体。

---

## 2 用户角色与权限

### 2.1 三类内部角色

| 角色 | 角色码（`sys_users.role`） | 职责描述 | 典型操作 |
|---|---|---|---|
| 管理员 | `ADMIN` | 平台运维与成本负责人。维护渠道台账、密钥、单价与权重，对平台整体可用性负责 | 渠道增删改查与启停、查看全局监控与账单、导出报表 |
| 开发者 | `DEVELOPER` | 业务编排者。在画布上搭 DAG、保存版本、发布、回滚，调参测试路由策略效果 | 编排工作流、保存版本、回滚版本、选择路由策略、触发执行、导出执行日志 |
| 终端用户 | `END_USER` | 业务使用者。持有访问令牌，发起对话或触发已发布的工作流，查看自己的执行结果 | 触发工作流执行、查看自己的执行链路 |

### 2.2 两类外部系统

| 外部系统 | 交互方式 | 与平台的边界 |
|---|---|---|
| 外部大模型 API | HTTPS，由 `infrastructure.adapter` 下的 `OpenAIAdapter` / `DeepSeekAdapter` / `OllamaLocalAdapter` 出站调用 | 平台只依赖 `domain.port.IToolPlugin` 之外的 `ILLMClient` 端口；厂商错误码在这里归一 |
| 外部工具服务 | HTTP 插件（本期不联真实外部服务） | **本期以本地 `MathEvalToolPlugin` 实现，它就是一个“离线替身”**：实现 `domain.port.IToolPlugin`，签名 `String toolName()` / `Object invoke(Map<String,Object> args)` 与外部 HTTP 插件**完全一致**。因而换真实外部工具时，只需替换 infrastructure 的实现类，`ToolInvocationNode` 与领域层零改动 |

> 关于“离线替身”的明确说明：`MathEvalToolPlugin` 不发起任何网络请求，只对四则运算、幂、括号做确定性求值。之所以仍然按 `IToolPlugin` 端口实现、而不是在节点里直接算，是因为本期验收要证明“外部工具服务”这条协作关系成立且可替换；端口一致即契约一致，替身与真身在应用层看来不可区分。

### 2.3 角色 × 操作权限矩阵

图例：✓ 允许　— 不允许　（✓*）仅限本人资源。

| 操作 | 管理员 `ADMIN` | 开发者 `DEVELOPER` | 终端用户 `END_USER` | 外部大模型 API | 外部工具服务 |
|---|---|---|---|---|---|
| 新增模型渠道 | ✓ | — | — | — | — |
| 修改模型渠道 | ✓ | — | — | — | — |
| 删除模型渠道 | ✓ | — | — | — | — |
| 启停模型渠道 | ✓ | — | — | — | — |
| 加密存储密钥 | ✓ | — | — | — | — |
| 选择路由策略 | ✓ | ✓ | — | — | — |
| 路由模型请求 | ✓（系统代调） | ✓（系统代调） | ✓（系统代调） | 正常响应 / 返回异常触发降级 | — |
| 限流保护请求 | ✓（系统自动） | ✓（系统自动） | ✓（系统自动） | — | — |
| 校验访问令牌 | ✓（本人） | ✓（本人） | ✓（本人） | — | — |
| 过滤敏感词 | ✓（系统自动） | ✓（系统自动） | ✓（系统自动） | — | — |
| 编排与回滚工作流 | ✓ | ✓ | — | — | — |
| 保存工作流版本 | ✓ | ✓ | — | — | — |
| 发布工作流版本 | ✓ | ✓ | — | — | — |
| 触发工作流执行 | ✓ | ✓ | ✓ | — | 被调用 |
| 查询执行链路 | ✓（全局） | ✓（全局） | ✓*（本人） | — | — |
| 查看运行监控 | ✓ | ✓ | — | 提供延迟 / 错误率 | — |
| 统计Token账单 | ✓ | — | ✓*（本人） | — | — |
| 导出执行日志 | ✓ | ✓ | — | — | — |

矩阵的硬约束：**模型渠道的新增、修改、删除只有管理员独享**，开发者与终端用户即使在请求体里伪造 `role` 也无效——`ModelChannelController` 用从 `sys_users` 查回的真实 `role` 判定，不信任入参。

### 2.4 `sys_users.role` 如何支撑权限
1. `sys_users` 有唯一索引 `uk_sys_users_api_token (api_token)`；`AuthCheckHandler` 拿到请求头里的令牌后，调 `IUserRepository#findByToken` 做一次唯一索引等值查询，一次 I/O 同时取回 `id`、`username`、`role`、`status`，这就是 Token 校验指标的全部代价（目标 P99 < 5 ms）。
2. 取回的角色被写入 `ExecutionContext` 的 `role` 字段，随执行上下文一路传递；`ModelChannelController`、监控与报表接口在方法入口读取该字段做判定，判定结果为拒绝时抛领域异常，由 `GlobalExceptionHandler` 统一转成 403 错误体。
3. `enabled = 0` 的账号即使令牌正确也拒绝，这是“停用”语义，与角色正交。
4. 角色取值只有 `ADMIN`、`DEVELOPER`、`END_USER` 三个，写入时由应用服务校验；`role` 是字符串而非位图，便于审计时直接读懂授权依据。

---

## 3 功能模块与用例映射（4 个模块、18 个功能点）

### 3.1 模块一：模型渠道管理（5 个功能点）

| 编号 | 功能点 | 说明 |
|---|---|---|
| F-01 | 录入渠道名称、provider、baseUrl、模型标识与单价，落库为启用态渠道（用例：新增模型渠道） | 计量单位统一为“元/千 token”，input 与 output 分别定价，供 `CostFirstRoutingStrategy` 使用 |
| F-02 | 修改渠道单价、权重、优先级与平均延迟（用例：修改模型渠道） | 修改后立即影响下一次路由决策，不需要重启 |
| F-03 | 下线渠道并保留历史账单引用（用例：删除模型渠道） | 逻辑删除，`node_execution_logs.channel_id` 仍可回溯 |
| F-04 | 渠道启用与停用（用例：启停模型渠道） | 停用即从 `listEnabled` 候选中剔除，路由不再选中 |
| F-05 | 密钥加密入库与脱敏回显（用例：加密存储密钥） | 落库只存 `api_key_cipher` 与 `api_key_kid`，接口回显 `sk-****last4` |

### 3.2 模块二：智能路由与降级（5 个功能点）

| 编号 | 功能点 | 说明 |
|---|---|---|
| F-06 | 按成本 / 延迟 / 权重选择本次选路策略（用例：选择路由策略） | 请求参数 `strategy` 取 `cost`、`latency`、`roundrobin`，缺省用成本优先 |
| F-07 | 按策略排出有序主备候选并调用主渠道，主渠道异常时静默切备用（用例：路由模型请求） | 候选取自 `listEnabled`；切换耗时写 `fallback_cost_ms`，目标 < 200 ms |
| F-08 | 请求头令牌校验与角色注入（用例：校验访问令牌） | 命中 `uk_sys_users_api_token` 唯一索引，单条查询，目标 P99 < 5 ms |
| F-09 | 敏感词前置拦截（用例：过滤敏感词） | 命中即在网关侧拒答，不产生模型调用与费用 |
| F-10 | 单机内存令牌桶限流，超限快速失败（用例：限流保护请求） | `RateLimitHandler` 按令牌维度限速，拒绝返回 429，不产生模型费用 |

### 3.3 模块三：工作流编排（4 个功能点）

| 编号 | 功能点 | 说明 |
|---|---|---|
| F-11 | 画布上放置节点、连边、配置参数，并把历史版本一键回滚为最新定义（用例：编排与回滚工作流） | 节点类型限定 PROMPT / LLM / TOOL / CONDITION / GROUP；回滚写入 version+1 的新行 |
| F-12 | 保存为新版本并做环路检测（用例：保存工作流版本） | `WorkflowBuilder#build` 阶段检测环路与孤立节点，失败即拒绝落库 |
| F-13 | 把草稿版本发布为可执行定义（用例：发布工作流版本） | `status` 由 DRAFT 置 PUBLISHED，运行期只认 PUBLISHED |
| F-14 | 提交执行指令，串行跑完 DAG 并返回结果（用例：触发工作流执行） | `CompositeNodeGroup` 递归执行，事件同步分发，无并行节点 |

### 3.4 模块四：运行监控与账单（4 个功能点）

| 编号 | 功能点 | 说明 |
|---|---|---|
| F-15 | 按实例号查询逐节点链路（用例：查询执行链路） | 读 `node_execution_logs`，按 `seq_no` 排序，含 tokens、费用、两处耗时 |
| F-16 | 查看网关开销、切换次数、成功率等运行时看板（用例：查看运行监控） | 指标口径严格按 SPEC 第 6 节，数字由 SQL 聚合得到 |
| F-17 | 按用户 / 渠道 / 时段汇总 tokens 与金额（用例：统计Token账单） | 费用 = 单价 × tokens，单位元，保留 6 位小数 |
| F-18 | 导出链路与账单明细为 CSV 供离线核对（用例：导出执行日志） | 导出列与页面一致，禁止二次计算 |

### 3.5 功能点 → 用例映射汇总（18 对 18）

| 用例编号 | 用例名 | 对应功能点 | 主参与者 | 所属模块 |
|---|---|---|---|---|
| UC-01 | 新增模型渠道 | F-01 | 管理员 | 模型渠道管理 |
| UC-02 | 修改模型渠道 | F-02 | 管理员 | 模型渠道管理 |
| UC-03 | 删除模型渠道 | F-03 | 管理员 | 模型渠道管理 |
| UC-04 | 启停模型渠道 | F-04 | 管理员 | 模型渠道管理 |
| UC-05 | 加密存储密钥 | F-05 | 管理员 | 模型渠道管理 |
| UC-06 | 选择路由策略 | F-06 | 开发者 | 智能路由与降级 |
| UC-07 | 路由模型请求 | F-07 | 终端用户、外部大模型 API | 智能路由与降级 |
| UC-08 | 限流保护请求 | F-10 | 终端用户 | 智能路由与降级 |
| UC-09 | 校验访问令牌 | F-08 | 终端用户 | 智能路由与降级 |
| UC-10 | 过滤敏感词 | F-09 | 终端用户 | 智能路由与降级 |
| UC-11 | 编排与回滚工作流 | F-11 | 开发者 | 工作流编排 |
| UC-12 | 保存工作流版本 | F-12 | 开发者 | 工作流编排 |
| UC-13 | 发布工作流版本 | F-13 | 开发者 | 工作流编排 |
| UC-14 | 触发工作流执行 | F-14 | 终端用户 | 工作流编排 |
| UC-15 | 查询执行链路 | F-15 | 开发者 | 运行监控与账单 |
| UC-16 | 查看运行监控 | F-16 | 管理员 | 运行监控与账单 |
| UC-17 | 统计Token账单 | F-17 | 管理员 | 运行监控与账单 |
| UC-18 | 导出执行日志 | F-18 | 开发者 | 运行监控与账单 |

18 条功能点与 18 个用例**一一对应、无增无漏**；用例名与 `docs/diagrams/01_usecase.puml`、`docs/02_usecases.md` 逐字一致（自动化校验见第 5 步检查报告）。

---

## 4 非功能需求（口径与 SPEC 第 6 节完全一致）

| 编号 | 指标 | 目标 | 测量方法 | 测量点（起点 → 终点） | 取数位置 |
|---|---|---|---|---|---|
| NFR-1 | 网关开销 P99 | < 35 ms | 1000 次采样，升序第 990 个；`System.nanoTime()` 成对打点 | `WorkflowController#chat` 方法入口首行（= `GatewayTimingInterceptor#preHandle` 的 t0）→ 适配器 `chat()` 被调用前一行（`FallbackLLMProxy` 内 t1）；含责任链、路由决策、DB 读，不含 LLM 与网络 | `node_execution_logs.gateway_cost_ms`，`SELECT MAX(...)` 聚合 |
| NFR-2 | 故障切换耗时 | < 200 ms | 单次打点即最坏值，报告取全量最大；不含备用渠道自身推理 | `FallbackLLMProxy` 捕获主渠道异常的时刻 t1 → 备用适配器 `chat()` 被调用的时刻 t2 | `node_execution_logs.fallback_cost_ms` |
| NFR-3 | Token 校验 P99 | < 5 ms | 1000 次采样，升序第 990 个 | 收到请求（`GatewayTimingInterceptor#preHandle` 首行 t_a）→ `sys_users` 按 api_token 唯一索引查询返回（`MySqlUserRepositoryImpl#findByToken` 返回后一行 t_b） | Micrometer `Timer lingshu.token.verify`（`/actuator/metrics`） |
| NFR-4 | 密钥存储 | AES-256-GCM，明文不出库 | ① 库内正则扫描 `model_channels.api_key_cipher` 必须全部匹配 `^[A-Za-z0-9+/=]{40,}$` 且不含 `sk-`；② 解密仅在 `ApiKeyCipher` 内进行，出站调用前取明文、用后即弃；③ 日志与响应体正则扫描不得出现 `sk-` | `model_channels.api_key_cipher` / `api_key_kid`；响应体回显 `sk-****last4` | 库内字段 + 接口响应 |

补充说明三条：
1. **NFR-1 与 NFR-2 的报告数字只允许来自 `node_execution_logs` 的 `SELECT`**，禁止手填、禁止从日志文本里抄；表中查不到记录就只能写“未采样”，不能写估计值。
2. 计时一律 `System.nanoTime()`，换算 `(t2 - t1) / 1_000_000d` 后向下取整，小于 1 ms 记 1，避免 0 被误读为“未打点”。
3. NFR-4 的主密钥（KEK）来自环境变量 `LINGSHU_KEK`，不入库、不写日志；`api_key_kid` 只标识密钥版本，本身不含密钥材料。

---

## 5 主业务流程（10 步：从提交 Token 到账单落库）

| 步 | 动作 | 涉及类 |
|---|---|---|
| 1 | 浏览器画布提交 `POST /api/chat`（或 `/api/workflows/{key}/run`），请求头带令牌 | LogicFlow 1.2.26 画布、`WorkflowController` |
| 2 | 控制器入口取 t0（`GatewayTimingInterceptor` 已写入 ThreadLocal），把报文装配成领域入参 | `GatewayTimingInterceptor`、`WorkflowController`、`UnifiedChatRequest` |
| 3 | 责任链依次执行：令牌校验（唯一索引单条查询，M-TK 终点）、单机令牌桶限流、敏感词拦截，任一命中即短路 | `AbstractRequestHandler`、`AuthCheckHandler`、`IUserRepository`、`RateLimitHandler`、`SensitiveWordFilterHandler` |
| 4 | 把用户与角色写入执行上下文；路由引擎按策略从启用渠道里排出有序主备候选 | `ExecutionContext`、`ModelRoutingEngine`、`IRoutingStrategy`、`CostFirstRoutingStrategy`、`IChannelRepository` |
| 5 | 开实例：草稿态收到 SUBMIT 事件迁到运行态，`workflow_instances` 写入 `status=RUNNING` 与 `started_at` | `WorkflowExecutionAppService`、`WorkflowInstance`、`WorkflowStateFactory`、`DraftState`、`RunningState`、`IWorkflowRepository` |
| 6 | 递归执行 DAG：按 nodeType 造节点，模板节点先渲染 prompt，再进入模型节点 | `CompositeNodeGroup`、`WorkflowNodeFactory`、`PromptTemplateNode`、`LLMExecutionNode` |
| 7 | 模型节点经代理调主渠道适配器，t0→t1 得出网关开销；主渠道异常则捕获后切备用并记录切换耗时 | `FallbackLLMProxy`、`ILLMClient`、`OpenAIAdapter`、`DeepSeekAdapter` |
| 8 | 节点结果回填上下文；条件节点决定后继；工具节点经端口调本地求值工具 | `NodeResult`、`ConditionBranchNode`、`ToolInvocationNode`、`IToolPlugin`、`MathEvalToolPlugin` |
| 9 | 每节点完成即同步分发事件：计费观察者算 tokens 与费用，链路观察者写两处耗时，共同落 `node_execution_logs` | `ExecutionEventBus`、`WorkflowEvent`、`IExecutionObserver`、`TokenBillingObserver`、`TraceLogObserver`、`INodeLogRepository` |
| 10 | 全部节点成功则运行态收到 COMPLETE 迁到完成态，更新 `status` 与 `finished_at`，返回统一响应；异常路径由统一错误体兜底 | `WorkflowInstance`、`CompletedState`、`WorkflowStateFactory`、`IWorkflowRepository`、`UnifiedChatResponse`、`GlobalExceptionHandler` |

账单在**第 9 步**完成落库（`node_execution_logs.cost_amount` 与 tokens 列），第 10 步只做实例终态收口，二者不混在同一事务里：节点日志先落、实例状态后落，保证“实例失败也留得下已发生节点的账”。

---

## 6 约束与假设

| 编号 | 约束 / 假设 | 说明 |
|---|---|---|
| A-1 | **单机部署** | 不引入注册中心、消息队列、分布式缓存；全部状态在单 JVM 内，不做跨节点一致性设计 |
| A-2 | **限流为单机内存令牌桶**，不做分布式限流 | `RateLimitHandler` 持 `ConcurrentHashMap<token, Bucket>`；多实例扩容时实际限额近似等于单机限额 × 实例数，这是被接受的已知偏差 |
| A-3 | **DAG 串行执行，不做并行节点** | 故障注入头 `X-Simulate-Primary-Failure` 经 `RequestContextHolder` 读取，作用域仅当前请求线程；异步线程读不到，故本期不引入线程池跑节点 |
| A-4 | **真实模型走模拟模式** | 三个适配器在 `lingshu.llm.simulate=true` 下返回确定性桩响应（固定 tokens、120–300 ms 延迟），保证指标可复现；切真实渠道只改配置不改代码 |
| A-5 | **一键回滚仅回滚定义版本，不回滚已运行实例** | 回滚写入新的 `workflow_definitions` 行（version+1，内容取历史快照），历史实例仍锁定原 `definition_version`，审计链条不断 |
| A-6 | 敏感词库为本地内置文本，不做热更新 | `classpath:sensitive-words.txt`，属离线资源而非外部服务 |
| A-7 | 外部工具服务以本地 `MathEvalToolPlugin` 为离线替身 | 端口 `IToolPlugin` 与外部 HTTP 插件签名完全一致，替换时应用层零改动 |
| A-8 | 不接入真实计费 | 费用按单价 × tokens 内部核算，结果仅用于课程验收与成本回归 |
| A-9 | 域名与证书 | 本期只在本机与局域网访问，不涉及公网发布与证书签发 |
| A-10 | 前端只做“可用” | LogicFlow 画布保证能放节点、连边、导出 DAG JSON，不做复杂交互与皮肤定制 |
