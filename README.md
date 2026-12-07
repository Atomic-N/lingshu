# 灵枢（LingShu）：多模型智能路由与工作流编排平台

《软件设计与体系结构》课程设计作品。Java 17 + Spring Boot 3.5.16 单体应用，内置离线单页控制台。

## 技术栈（全部写死版本）

| 组件 | 版本 |
|---|---|
| JDK | 17 |
| Spring Boot | 3.5.16 |
| MyBatis-Plus | mybatis-plus-spring-boot3-starter 3.5.19 |
| MySQL | 8.0 |
| 大模型 SDK | dev.langchain4j:langchain4j-open-ai 1.24.1 |
| 编排画布 | LogicFlow 1.2.26（本地化） |
| 控制台 | Vue 3 + Element Plus（本地 vendor，零外网） |

## 分层与依赖规则

```
presentation → application → domain ← infrastructure
```

- `application` 严禁 import `infrastructure`，能力全部走 `domain.port`。
- `domain` 禁止 import `org.springframework` / `com.baomidou` / `dev.langchain4j` / `com.fasterxml.jackson` / `jakarta`，只允许 Lombok。
- 75 个类，一类一文件，与 `docs/class_manifest.csv` 逐字对应。

## 十种设计模式

策略（ModelRoutingEngine）、组合（AbstractWorkflowNode / CompositeNodeGroup）、状态（IWorkflowState 五态）、建造者（WorkflowBuilder 含环路检测）、备忘录（WorkflowMemento / WorkflowCaretaker）、适配器（三家 provider）、工厂（LLMAdapterFactory / WorkflowNodeFactory / WorkflowStateFactory）、责任链（鉴权→限流→敏感词）、代理（FallbackLLMProxy 主备切换）、观察者（ExecutionEventBus 同步分发）。

## 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | /api/workflow/validate | 真实拓扑排序校验 DAG，有环返回 400 + 环路径；无环存版本并压备忘录 |
| POST | /api/workflow/rollback | 回滚到上一版本快照 |
| POST | /api/workflow/execute | 责任链 → 状态迁移 → 节点执行 → 事件分发，返回实例、文本、渠道、账单、轨迹 |
| GET | /api/workflow/instances | 实例列表（状态 / 耗时 / 账单 / 节点日志） |
| GET | /api/channels | 渠道列表 |
| POST | /api/channels | 新增渠道（仅 ADMIN） |

控制台：启动后访问 `http://localhost:8080/`。

## 运行

```bash
# 1. 准备数据库账号，改 src/main/resources/application.yml 里的 username/password
# 2. 建表与种子数据由 spring.sql.init 自动执行（schema.sql）
./mvnw clean compile
./mvnw -DskipTests package
java -jar target/lingshu-1.0.0.jar
```

种子令牌：`admin-token-0001`（ADMIN）、`developer-token-0001`（DEVELOPER）、`enduser-token-0001`（END_USER）。

## 指标口径

- 网关开销 = Controller 入口 t0 → 适配器 chat() 调用前 t1，目标 P99 < 35 ms；
- 故障切换 = 捕获主渠道异常 t2 → 备用 chat() 调用前 t3，目标 < 200 ms；
- 两个耗时写 `node_execution_logs.gateway_cost_ms` / `fallback_cost_ms`，报告数字只从该表 SELECT。

## 文档

- `SPEC.md`：唯一事实源（75 类清单 / 5 张表 / 状态机 / 指标 / 约束 / 模式清单）
- `docs/01_requirements.md`、`docs/02_usecases.md`
- `docs/diagrams/`：9 张 UML 图（300dpi 纯黑白）
