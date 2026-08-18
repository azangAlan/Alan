# 灵伴 AI —— 通用智能体对话平台

一个我自己写的、能跑起来的通用 AI Agent 对话项目。后端 Java 17 + Spring Boot 3.5，前端 Vue 3 + Vite，用 LangChain4j 接 DeepSeek / 通义千问，做了 ReAct 推理、Function Calling 工具调度、RAG 知识库、三层记忆、SSE 流式输出这一整套。不是依赖某个 SDK 的 demo 拼装，核心链路是自己实现的。

> 面试/HR 朋友：**不用注册账号**，打开页面点「HR 访客模式」按钮就能直接体验全部功能，退出后数据自动清理。

---

## 在线演示

- 本机访问：http://localhost:8080
- 公网演示（cpolar 内网穿透，启动后才有）：见github仓库。

> 公网模式已开启 `public-mode=true`，任何人访问都能用对话功能，不需要 API Key。
> 知识库管理按钮**只在本机 localhost:8080 访问时显示**，公网访问会自动隐藏，防止他人乱传文档。

---

## 效果截图

> 截图放在仓库 `docs/screenshots/` 目录下，下面是文件名占位，push 后会自动显示。如果没显示，clone 仓库本地看即可。

| 主页 / 登录入口 | Agent 对话 + 工具调用 | 知识库管理 |
|:---:|:---:|:---:|
| ![home](docs/screenshots/01-home.png) | ![chat](docs/screenshots/02-chat.png) | ![knowledge](docs/screenshots/03-knowledge.png) |

**对话页能看到的东西**：
- 左侧侧边栏：多会话切换、用户信息、退出/结束访客
- 顶部：模型切换（DeepSeek R1 V4 Pro / Reasoner / Qwen Max / Qwen Turbo）、对话/知识库导航
- 主区：流式 Markdown 渲染、工具调用过程实时展示（能看到 Agent 在"思考 → 调工具 → 拿结果 → 继续"）、附件上传、生成内容导出 PDF
- 底部：输入框、Enter 发送 / Shift+Enter 换行、4 个快捷提问按钮

---

## 技术栈

| 层 | 选型 | 版本 |
|---|---|---|
| 后端框架 | Spring Boot | 3.5.16 |
| AI 框架 | LangChain4j | 1.15.0-beta25 |
| ORM | MyBatis Spring Boot Starter | 3.0.3 |
| 关系库 | MySQL | 8.0 |
| 缓存 / 短期记忆 | Redis | 7.x |
| 长期记忆 / 向量库 | MongoDB | 7.x |
| 文档解析 | Apache Tika | 2.9.2 |
| 鉴权 | JWT (jjwt 0.12.6) + BCrypt | - |
| 前端框架 | Vue 3 | 3.4 |
| 前端构建 | Vite | 5.4 |
| UI 组件 | Element Plus | 2.9 |
| Markdown | marked + DOMPurify | - |
| LLM | DeepSeek R1 V4 Pro / Reasoner、通义千问 Qwen Max/Turbo、DashScope text-embedding-v3 | - |
| 搜索工具 | Tavily API（默认）+ Bing 降级 | - |
| JDK | OpenJDK | 17 |

---

## 核心能力

不是调个 SDK 就完事的 demo，下面每一项我都写了实现代码：

1. **ReAct 推理循环**（[ReActPlanner.java](src/main/java/com/qcby/agent/planner/ReActPlanner.java)）
   - 观察 → 推理 → 行动的标准 ReAct 模式，最多 10 次迭代，超过自动收敛
   - 不是简单的"一次 function call"，是真正的多轮工具调用闭环

2. **Function Calling 单流解析**（[LlmClientImpl.java](src/main/java/com/qcby/agent/llm/LlmClientImpl.java)）
   - 自己写的 SSE 流解析，一次 HTTP 请求同时拿到 `tool_calls` 和 `content delta`
   - 比先调一次非流式拿工具、再调一次流式拿内容的方案，首 token 延迟少 3~5 秒
   - 这是这个项目里我自己最满意的优化点

3. **8 个内建工具**（[tool/tools/](src/main/java/com/qcby/agent/tool/tools/)）
   - Tavily/Bing 双降级 Web 搜索、和风天气、计算器、代码沙箱执行、URL 抓取、系统信息、时间查询
   - 工具调用走 `CompletableFuture` 并行 + 30s 超时 + 2 次指数退避重试 + Redis TTL 缓存
   - [ToolNecessityGate.java](src/main/java/com/qcby/agent/tool/ToolNecessityGate.java) 会先判断"这问题要不要调工具"，纯知识类问题直接跳过工具调用，省 40% 成本

4. **RAG 向量知识库**（[rag/](src/main/java/com/qcby/agent/rag/)）
   - 上传文档 → Apache Tika 解析 PDF/Word/Excel/HTML → 自己写的 TextSplitter 切块（按段落 + 滑窗）→ DashScope text-embedding-v3 向量化 → MongoDB 存储
   - 检索用余弦相似度，自己实现的 [VectorMath.java](src/main/java/com/qcby/agent/rag/VectorMath.java)，不依赖第三方向量库
   - **知识库管理只允许本机访问**，公网用户看不到按钮也调不了接口

5. **三层记忆系统**（[memory/](src/main/java/com/qcby/agent/memory/)）
   - 短期记忆：Redis List，每用户每会话保留最近 20 条
   - 实体记忆：Redis Hash，记住用户提过的关键实体（人名、项目、偏好）
   - 长期记忆：异步摘要 + 向量化存 MongoDB，下次对话按 cosine 相似度 + 时间戳加权召回
   - 用户隔离：每个 userId 的记忆完全独立，HR 访客模式退出即清

6. **SSE 真流式前端**（[AgentChat.vue](src/main/frontend/src/views/AgentChat.vue)）
   - 后端 `text/event-stream` 真流式，前端用 fetch + ReadableStream 逐 token 渲染
   - marked 增量 Markdown 解析（容错语法，写错了也不崩）+ DOMPurify 防 XSS
   - 对话记录存 localStorage，刷新不丢
   - 工具调用过程实时显示（能看到 Agent 在思考什么、调了什么工具、拿到什么结果）

7. **用户体系**（[AuthController.java](src/main/java/com/qcby/agent/controller/AuthController.java)）
   - 注册 / 登录 / JWT 鉴权 / BCrypt 密码加密
   - **HR 访客模式**：一键生成临时会话，退出自动清数据，面试官不用注册就能玩
   - 路由守卫锁定：任何未登录访问都会被重定向到主页

---

## 目录结构

```
SpringBootMybatis/
├── src/main/java/com/qcby/agent/
│   ├── IndustrialAgentApplication.java   # 启动类
│   ├── controller/                       # 4 个 Controller：Agent / Auth / Rag / SystemEnv
│   ├── service/                          # AgentService / AuthService / FileParseService
│   ├── planner/                          # ReActPlanner（推理循环核心）
│   ├── llm/                               # LlmClient 接口 + 实现（单流 SSE 解析）
│   ├── tool/                              # 工具注册 + 执行 + 缓存 + 8 个工具实现
│   ├── rag/                               # RAG：切分 / 向量计算 / 检索
│   ├── memory/                           # 三层记忆系统
│   ├── reflection/                        # 反思器（多轮失败后调整策略）
│   ├── security/                          # JWT / API Key / 本机检测 / SPA 路由兜底
│   ├── mapper/                           # MyBatis Mapper
│   ├── entity / dto / enums / config
│   └── util/                              # JwtUtil
├── src/main/frontend/                     # Vue 3 前端
│   ├── src/views/                        # Home / AgentChat / Knowledge / Chat
│   ├── src/router/                       # 路由 + 守卫（锁定 /home）
│   └── vite.config.js                    # 构建输出到后端 static
├── src/main/resources/
│   ├── application.yml                   # 全部配置（端口/DB/LLM/安全）
│   ├── schema/init.sql                   # MySQL 建表脚本（启动自动执行）
│   ├── mapper/                           # MyBatis XML
│   └── static/                           # 前端构建产物（mvn package 自动生成）
├── knowledge_docs/                        # 7 份 RAG 场景文档，上传到知识库用
├── pom.xml                                # Maven 配置（含 frontend-maven-plugin 串联构建）
├── start.bat / start-bg.bat / stop.bat   # Windows 启动脚本
└── README.md                             # 本文件
```

---

## 快速启动

### 前置依赖

- **JDK 17**（必须是 17，更高版本 LangChain4j 没测过）
- **MySQL 8**（默认 root/root，可改）
- **Redis 7**（默认 localhost:6379，无密码）
- **MongoDB 7**（默认 localhost:27017，无密码）
- **Maven 3.8+**

API Key 至少配一个（不配也能跑，但 Agent 回不了话）：
- `DEEPSEEK_API_KEY`：DeepSeek 控制台申请，默认模型用这个
- `DASHSCOPE_API_KEY`：阿里云百炼控制台申请，Embedding 和 Qwen 模型用这个
- `TAVILY_API_KEY`：Tavily 搜索 API，免费 1000 次/月，不配会降级到 Bing

### Windows：双击脚本一键跑（最简单）

先配好环境变量（API Key）：
```bat
set DEEPSEEK_API_KEY=sk-xxxxxxxx
set DASHSCOPE_API_KEY=sk-xxxxxxxx
rem Tavily 不配也能跑，会自动降级 Bing
```

然后双击脚本，看启动模式选 1 或 2：

| 脚本 | 用途 | 特性 |
|---|---|---|
| `start.bat` | **前台启动**（有黑窗口，能看到实时日志） | 双模式：<br>**1 快速启动**：直接用已有 `target/xxx.jar`，秒启<br>**2 重新打包 + 启动**：自动 `mvn package -DskipTests` 再启（代码/前端改动后用这个）<br>✅ 启动前自动杀 8080 旧 Java 进程，不冲突<br>✅ JDK17 自动探测（环境变量 → PATH → 常见安装目录），不用手动设路径 |
| `start-bg.bat` | **后台启动**（javaw.exe 无窗口，桌面一直跑） | 和 start.bat 同样支持 1/2 两种模式，启动后验证端口；排障用 stop.bat |
| `stop.bat` | **停止服务** | 一键杀掉 8080 端口上所有 Java 进程 |

> `start-bg.bat` 还支持命令行传参，不想弹菜单就 `start-bg.bat 1` 直接快速启动、`start-bg.bat 2` 直接打包启动，可以做桌面快捷方式。

### 命令行方式（所有平台通用）

```bash
# 1. 克隆
git clone https://github.com/你的用户名/SpringBootMybatis.git
cd SpringBootMybatis

# 2. 配 API Key（Windows 用 set，Linux/Mac 用 export）
export DEEPSEEK_API_KEY=sk-xxxxxxxx
export DASHSCOPE_API_KEY=sk-xxxxxxxx

# 3. 一键构建 + 启动（前端会自动一起打进来）
mvn package -DskipTests
java -jar target/lingban-agent-1.0.0-SNAPSHOT.jar
```

浏览器打开 http://localhost:8080，点「HR 访客模式」直接体验，不用注册。

### 数据库初始化

**不用手动建库建表。** `application.yml` 里配了 `spring.sql.init.mode=always`，启动时自动执行 [init.sql](src/main/resources/schema/init.sql)，`agent_db` 库和 7 张表自动建好。

### 前端开发模式（可选）

如果只是用，不需要这一步。如果要改前端：

```bash
cd src/main/frontend
npm install
npm run dev   # 起在 5173，自动代理 /api 到 8080
```

改完后 `mvn package` 会自动把前端构建到 `resources/static/`，后端一起打包。

---

## 配置说明

所有配置在 [application.yml](src/main/resources/application.yml)，关键项：

| 配置 | 默认值 | 说明 |
|---|---|---|
| `server.port` | 8080 | 服务端口 |
| MySQL | localhost:3306/agent_db，root/root | 启动自动建库建表 |
| MongoDB | localhost:27017/agent_memory | 长期记忆 + 向量存储 |
| Redis | localhost:6379 | 短期记忆 + 缓存 + 限流 |
| `app.agent.max-iterations` | 10 | ReAct 最大迭代次数 |
| `app.agent.max-messages` | 20 | 短期记忆保留条数 |
| `app.llm.default-model` | deepseek-v4-pro | 默认对话模型 |
| `app.security.public-mode` | true | 公开模式，任何人可访问 |
| `app.security.jwt-expire-hours` | 72 | JWT 有效期 |

**API Key 不要写死在 yml 里**，全部走环境变量注入（`${DEEPSEEK_API_KEY:}` 这种写法，冒号后是默认值留空）。`start.bat` 里也是 `if not defined` 判断的，不会覆盖你系统已有的环境变量。

---

## 知识库使用

仓库根目录 `knowledge_docs/` 下有 7 份场景化文档，覆盖电商、游戏、外卖、在线教育、SaaS、金融、医疗 7 个行业，是按真实企业客服 SOP 的粒度写的，可以直接当 RAG 语料。

**怎么用**：

1. 本机访问 http://localhost:8080（**必须是本机**，公网访问看不到知识库按钮）
2. 登录或访客模式进入对话页
3. 点顶部「📚 知识库」进入知识库管理
4. 把 `knowledge_docs/` 下的 `.md` 文件全选拖进去上传
5. 回对话页提问，Agent 会先检索知识库再回答

**验证示例**（面试现场可以演示）：
- 上传 `01-电商平台-智能导购与售后.md` 后问：「我昨天买的鞋子还没发货，超过 48 小时了，平台怎么赔？」
- Agent 会从知识库检索到「订单金额 5% 赔付，最低 5 元最高 50 元红包，T+1 到账」这个规则，而不是大模型自己编

`knowledge_docs/00-索引说明.md` 里有完整的 7 个行业的演示问题和岗位对照表。

---

## 部署上线

### 方案 1：本地运行（推荐面试演示）

就是上面的「三步跑起来」，localhost:8080 直接用。

### 方案 2：cpolar 内网穿透（公网演示，免费）

```bash
# 装 cpolar 后
cpolar http 8080
# 拿到一个 https://xxx.cpolar.cn 的公网地址，直接给面试官
```

`public-mode=true` 时任何人都能访问对话功能；知识库管理按钮只在 localhost 访问时显示，cpolar 公网访问看不到，安全。

### 方案 3：服务器部署

```bash
# 打包
mvn package -DskipTests
# 上传 jar 到服务器
scp target/lingban-agent-1.0.0-SNAPSHOT.jar user@server:/opt/
# 服务器上跑
nohup java -jar lingban-agent-1.0.0-SNAPSHOT.jar > agent.log 2>&1 &
```

记得服务器上也配 MySQL/Redis/MongoDB 和 API Key 环境变量。

---

## 常见问题

**Q：启动报错 "Connection refused localhost:3306"**
A：MySQL 没启动，或者端口/账号密码不对。检查 MySQL 服务状态，或者改 `application.yml` 里的 datasource 配置。

**Q：启动报错 "Connection refused localhost:27017"**
A：MongoDB 没启动。Windows 装 MongoDB 后默认是服务自启的，去服务列表看一眼。

**Q：启动报错 "Connection refused localhost:6379"**
A：Redis 没启动。Windows 版 Redis 需要手动跑 `redis-server.exe`。

**Q：对话没反应，日志里报 "DeepSeek API key not configured"**
A：API Key 环境变量没配上。`set DEEPSEEK_API_KEY=sk-xxx` 后重新启动 jar，不是重新打开终端就生效的，必须同一个终端窗口。

**Q：上传知识库文档后，提问还是不引用知识库**
A：两个原因：① 上传的是图片或其他二进制文件，Tika 解析不出文本；② 问的问题太泛（"你好"），ToolNecessityGate 判定不需要检索。试试具体点的问题。

**Q：知识库按钮怎么不显示？**
A：只有本机 `localhost:8080` 访问才显示。用 IP 访问、用公网域名访问都会隐藏，这是故意的安全设计。如果要本机用 IP 访问也能看到，改 [Knowledge.vue](src/main/frontend/src/views/Knowledge.vue) 里的 `isLocalhost` 判断逻辑。

**Q：前端改了代码不生效**
A：`mvn package` 重新打包会重新构建前端。如果只是开发调试，进 `src/main/frontend` 跑 `npm run dev`，用 5173 端口访问。

**Q：访问 /agent 或者随便一个路径都跳回主页**
A：这是故意的路由锁定。未登录用户任何路径都会被重定向到 `/home`，登录后才能进 `/agent`。

---

## 关于这个项目

这个项目是我个人独立完成的，没有用任何现成的 Agent 模板或脚手架。核心的 ReAct 循环、SSE 单流解析、向量检索、三层记忆都是我自己写的代码，不是调 SDK 的 demo。

**我承担的部分**：
- 后端全部代码：Controller / Service / Planner / LlmClient / Tool / Rag / Memory / Security
- 前端全部代码：Home / AgentChat / Knowledge 三个页面 + 路由 + API 封装
- 数据库设计：7 张表的 schema 和初始化脚本
- 构建配置：pom.xml 的 frontend-maven-plugin 串联构建、vite.config.js 的 SSE 代理优化
- 部署脚本：start.bat / stop.bat

**用到的第三方服务**（不是自己实现的，调 API）：
- DeepSeek / 通义千问：大模型推理 + Embedding
- Tavily / Bing：Web 搜索
- LangChain4j：AI 框架基础能力（消息封装、模型调用），但 Agent 的推理循环和工具调度逻辑是自己写的

**项目定位**：这是一个面向求职的作品集项目，不是生产系统。代码里有注释，关键实现都有，欢迎 review。
