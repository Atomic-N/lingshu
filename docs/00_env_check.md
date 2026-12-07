# 00 环境自检记录（第 0 步）

执行时间：2026-12-07　主机：Windows 11　工作目录：`E:\AI\统一大模型接入网关与可视化智能体编排平台`

| # | 检查项 | 命令 | 实测结果 | 判定 |
|---|---|---|---|---|
| 1 | JDK | `java -version` | `java version "21.0.10" 2026-01-20 LTS`（PATH 上的默认 JDK 21）；`mvn -v` 显示 Maven 运行时 `Java version: 17.0.12`，`runtime: D:\develop\java\jdk-17` | **通过**：JDK 17 已安装且被 Maven 采用，满足「17 或以上」 |
| 2 | Maven | `mvn -v` | `Apache Maven 3.9.16`（`D:\Maven\apache-maven-3.9.16`） | **通过**：mvn 存在，无需生成 `mvnw`（`mvn -N wrapper:wrapper` 需先有 `pom.xml`，本阶段不建工程，留到实现阶段） |
| 3 | MySQL 客户端 | `mysql --version` | `mysql  Ver 9.4.0 for Win64 on x86_64 (MySQL Community Server - GPL)` | **通过** |
| 3b | MySQL 连通性 | `mysql --host=127.0.0.1 --port=3306 --user=root --password=425603 --execute='select version(), @@character_set_server'` | `9.4.0`、`utf8mb4` | **通过**：账号 root / 425603（本机已有服务端，未使用 docker；docker 守护进程未启动） |
| 4 | 建库 | `CREATE DATABASE IF NOT EXISTS lingshu DEFAULT CHARSET utf8mb4` | 退出码 0；`SHOW DATABASES` 列表出现 `lingshu` | **通过** |
| 5 | PlantUML | `ls tools/plantuml.jar` | 原先不存在；`curl -L -o tools/plantuml.jar .../releases/latest/download/plantuml.jar` 下载成功（28 037 129 字节），`-version` 显示 `PlantUML version 1.2026.10` | **通过**（本机另有 `D:\tools\plantuml\plantuml.jar` 1.2025.4 作备份，未使用） |
| 6 | Graphviz | `dot -V` | `'dot' 不是内部或外部命令`；但 `plantuml.jar -version` 报告 `GraphViz: dot - graphviz version 2.44.1`，说明 PlantUML 内置/自带 dot 可用，7 张图全部正常布局 | **通过**（未额外 `apt-get install graphviz`，Windows 无 apt；内建 dot 已满足用例图/类图布局） |

## 依赖版本解析核验（Maven 中央仓库元数据实测）

| 坐标 | 是否命中 | 结论 |
|---|---|---|
| `dev.langchain4j:langchain4j-open-ai:1.24.1` | 命中（元数据含 `1.24.1`，共 93 个版本） | **保持 1.24.1，不启用 1.23.0 回退** |
| `org.springframework.boot:spring-boot-starter-parent:3.5.16` | 命中（3.5.x 序列止于 3.5.16） | 保持 |
| `com.baomidou:mybatis-plus-spring-boot3-starter:3.5.19` | 命中（共 19 个版本，最新即 3.5.19） | 保持 |

## 数据库落地

`sql/schema.sql`（由 `tools/extract_ddl.py` 从 SPEC 第 4 节逐字抽取）已在 `lingshu` 库执行成功，`SHOW TABLES` 结果：

```text
model_channels
node_execution_logs
sys_users
workflow_definitions
workflow_instances
```

## 与 SPEC 目标环境的差异（已写入 SPEC 第 7 节 A-7）

| 项 | SPEC 目标 | 本机实测 | 处理 |
|---|---|---|---|
| MySQL 服务端 | 8.0 | 9.4.0（与 8.0 协议兼容，字符集 utf8mb4） | DDL 只用 MySQL 8.0 语法，切换部署不改脚本 |
| JDK | 17 | PATH 默认 21，Maven 运行时 17 | 编译与运行一律用 JDK 17（`maven.compiler.release=17`） |
| 出图工具 | PlantUML + Graphviz | PlantUML 1.2026.10 + 自带 dot 2.44.1 | 渲染命令见下文 |

## 出图命令与产物尺寸（最终一次渲染，退出码 0，0 语法错误）

```powershell
java -DPLANTUML_LIMIT_SIZE=16384 -jar tools/plantuml.jar -tpng -Sdpi=300 docs/diagrams/*.puml
```

| 文件 | 尺寸（px） | 大小 | 宽度 > 2000 |
|---|---|---|---|
| 01_usecase.png | 2178 × 2442 | 191 KB | 是 |
| 02_system_design.png | 3660 × 2157 | 146 KB | 是 |
| 03_layered_arch.png | 2296 × 1740 | 117 KB | 是 |
| 04a_class_core.png | 5439 × 1611 | 224 KB | 是 |
| 04b_class_full.png | 7323 × 944 | 140 KB | 是 |
| 05_seq_workflow.png | 5744 × 3678 | 277 KB | 是 |
| 06_seq_routing.png | 4161 × 2260 | 169 KB | 是 |
| 07_state_instance.png | 4255 × 2220 | 168 KB | 是 |
| 08_seq_rollback.png | 4643 × 3800 | 246 KB | 是 |
| 04_class_diagram.png | 7323 × 944 | 140 KB | 是（与 04b 同源） |
| 04_class_diagram_v1.png | 5971 × 3116 | 238 KB | 旧版备份，不用于文档 |

说明：全部 .puml 均写 `skinparam dpi 300`，渲染时再加 `-Sdpi=300`；`skinparam monochrome true` + `backgroundColor #FFFFFF` 保证纯黑白底。线型统一 `skinparam linetype polyline`，只画直线段，不用贝塞尔曲线、不用直角折线。类图两张另加 `scale`（04a 0.60、04b 0.62）把像素尺寸收敛到可插入文档的宽度，dpi 仍为 300。