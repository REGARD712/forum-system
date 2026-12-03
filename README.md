# 基于 Spring Boot 的论坛系统

[English](README.en.md)

一个以 Spring Boot、Spring MVC、MyBatis 和 MySQL 为核心的论坛系统，实现用户、版块、帖子、回复和站内信等完整业务流程，并集成了基于论坛帖子的 RAG 知识库与 AI 问答。项目适合用于学习 Java Web 分层开发、数据库设计、事务管理、登录鉴权、前后端异步交互以及 Spring AI 应用开发。

## 项目简介

本项目采用前后端分离的开发方式：前端由 HTML、CSS、JavaScript 和 jQuery AJAX 构成，后端通过 Spring MVC 提供 JSON 接口。论坛的静态页面与后端代码由同一个 Spring Boot 应用承载；AI 问答则拆分为独立部署的 `forum-ai` 服务，由论坛反向代理调用（见「系统架构」）。

项目重点不仅是实现增删改查，还包括以下业务规则：

- 发帖时同步维护用户发帖数和版块帖子数。
- 回复时同步维护帖子回复数。
- 删除帖子时使用软删除，并回退相关计数。
- 回复站内信时同时更新原消息状态并生成新消息。
- 编辑、删除帖子以及修改消息状态时校验资源归属。

## 功能列表

| 模块 | 已实现功能 |
| --- | --- |
| 用户 | 注册、登录、退出、查看与修改个人资料、修改密码 |
| 版块 | 首页版块展示、排序展示、版块帖子数维护 |
| 帖子 | 发帖、按版块或用户查询、详情浏览、访问量统计、编辑、点赞计数、软删除 |
| 回复 | 一级回复、回复列表、回复数维护 |
| 站内信 | 发送、未读数、接收列表、标记已读、回复站内信 |
| AI 问答 | 基于论坛帖子的 RAG 知识库、多轮对话、引用来源展示、知识库状态查看与重建 |
| 公共能力 | Session 登录态、登录拦截、统一响应、统一异常处理、Swagger 接口文档、Actuator 健康检查基础能力 |

## 技术栈

| 分类 | 技术 |
| --- | --- |
| 运行环境 | Java 8、Maven |
| 后端框架 | Spring Boot 2.7.6、Spring MVC |
| 持久层 | MyBatis、MySQL、Druid |
| 前端 | HTML、CSS、JavaScript、jQuery AJAX、Editor.md |
| 工程支撑 | Springfox Swagger、Spring Boot Actuator、Lombok |
| 认证方式 | HttpSession、Spring MVC HandlerInterceptor |
| AI 服务 | Java 17、Spring Boot 3.5.3、Spring AI 1.0.1、Spring AI Alibaba（百炼向量模型）、SimpleVectorStore |
| 大模型 | DeepSeek（OpenAI 兼容协议）、阿里云百炼 `text-embedding-v4` |

## 系统架构

```text
浏览器静态页面 / jQuery AJAX
            |
            v
Spring MVC Controller
            |
            v
Service（业务规则、资源归属校验、事务边界）
            |
            v
MyBatis Mapper（SQL 与关联对象映射）
            |
            v
MySQL
```

登录拦截器在 Controller 执行前统一检查登录态；全局异常处理器和统一响应结构负责规范接口返回。发帖、回复、删帖和站内信回复等多步写入操作通过声明式事务保证整体提交或回滚。

AI 问答由独立的 `forum-ai` 服务（Java 17 + Spring AI）提供。论坛通过 `AiProxyController` 将 `/ai/api/**` 反向代理到该服务，因此聊天页面与论坛同源、仍然受登录拦截器保护，同时无需升级主工程的 Java 版本。

```text
浏览器（ai.html）
      |
      v
论坛 Controller —— /ai/api/** 反向代理 ——> forum-ai（8081）
      |                                      |
      |                                      ├── 知识库：MySQL 帖子 -> 切分 -> 向量化 -> SimpleVectorStore
      |                                      ├── 检索：QuestionAnswerAdvisor（topK 相似度召回）
      |                                      └── 生成：DeepSeek（OpenAI 兼容协议）
      v
  JSON 回答 + 引用来源
```

## 项目结构

```text
forum-system/                         # 仓库根目录
├── forum-system/                     # Spring Boot 应用
│   ├── src/main/java/com/me/forum/
│   │   ├── common/                   # 统一响应与结果码
│   │   ├── config/                   # 应用配置
│   │   ├── controller/               # Web 接口
│   │   ├── dao/                      # MyBatis Mapper 接口
│   │   ├── exception/                # 业务异常与全局异常处理
│   │   ├── interceptor/              # 登录拦截器
│   │   ├── model/                    # 数据模型
│   │   ├── services/                 # 业务接口与实现
│   │   └── utils/                    # 工具类
│   ├── src/main/resources/
│   │   ├── mapper/                   # MyBatis XML 映射文件
│   │   ├── static/                   # 静态页面与前端资源
│   │   └── application.yml           # 应用配置
│   ├── src/forum_db.sql              # 数据库建表与初始数据脚本
│   └── pom.xml                       # Maven 配置
├── forum-ai/                         # AI 服务（Java 17，独立 Maven 工程）
│   ├── src/main/java/com/me/forum/ai/
│   │   ├── config/                   # ChatClient、向量库、参数配置
│   │   ├── controller/               # 聊天与知识库接口
│   │   ├── rag/                      # 文档加载、中文切分、向量化、知识库
│   │   └── service/                  # 检索增强与回答生成
│   ├── src/main/resources/application.yml
│   └── pom.xml
├── README.md                         # 中文说明
└── README.en.md                      # 英文说明
```

## 快速开始

### 1. 环境准备

请准备以下环境：

- JDK 8：运行论坛主工程
- JDK 17：运行 `forum-ai` 模块（Spring AI 要求）
- Maven 3.x
- 可用的 MySQL 服务
- DeepSeek API Key（对话模型）
- 阿里云百炼 API Key（向量模型，可选，也可改用离线向量模型）

### 2. 克隆项目

```bash
git clone https://gitee.com/rae-gard712/forum-system.git
cd forum-system/forum-system
```

### 3. 初始化数据库

在 MySQL 客户端或数据库管理工具中执行 [forum_db.sql](forum-system/src/forum_db.sql)。

脚本会创建五张核心表：

| 表名 | 用途 |
| --- | --- |
| `t_user` | 用户资料、登录信息、发帖数和状态 |
| `t_board` | 版块信息、排序和帖子数 |
| `t_article` | 帖子内容、作者、所属版块及互动计数 |
| `t_article_reply` | 帖子一级回复及预留的回复关联字段 |
| `t_message` | 站内信发送者、接收者、内容和读取状态 |

**注意：该脚本会删除并重新创建 `forum_db` 数据库。执行前请确认其中没有需要保留的数据。**

### 4. 配置环境变量

两个服务均从环境变量读取敏感配置，避免把密钥写入仓库：

| 变量 | 用途 |
| --- | --- |
| `MYSQL_PASSWORD` | 数据库密码（论坛与 AI 服务共用） |
| `DEEPSEEK_API_KEY` | DeepSeek API Key，用于对话生成 |
| `DASHSCOPE_API_KEY` | 阿里云百炼 API Key，用于在线向量化 |
| `EMBEDDING_PROVIDER` | 向量模型：`dashscope`（默认，百炼）或 `none`（内置离线模型） |

如需修改其他配置，可编辑论坛的 [application.yml](forum-system/src/main/resources/application.yml)（端口 `27271`）或 AI 服务的 [application.yml](forum-ai/src/main/resources/application.yml)（端口 `8081`）。

请不要将真实数据库密码、API Key 等敏感信息提交到公开仓库。

### 5. 启动应用

AI 问答依赖独立服务，请先启动 `forum-ai`（JDK 17），再启动论坛：

```bash
# 终端 1：AI 服务（8081）
mvn -f forum-ai/pom.xml spring-boot:run

# 终端 2：论坛（27271）
cd forum-system
mvn spring-boot:run
```

也可以先打包，再运行 JAR：

```bash
mvn clean package
java -jar target/forum-system-0.0.1-SNAPSHOT.jar
```

使用 IDEA 时注意：`forum-ai` 需右键 `pom.xml` 选择 **Add as Maven Project**，模块 SDK 设为 17、Language level 设为 17；根工程保持 JDK 8。不要把 `forum-ai/src` 标记为根模块的 Sources Root，否则会用 JDK 8 编译 Java 17 代码而报错。

### 6. 访问系统

服务启动后，根据实际端口访问：

- 系统首页：<http://localhost:27271/>
- AI 问答：<http://localhost:27271/ai.html>（登录后访问）
- Swagger 接口文档：<http://localhost:27271/swagger-ui/index.html>
- 健康检查：<http://localhost:27271/actuator/health>

首次使用时，可以先注册账号并登录，再选择版块发布帖子、回复帖子或发送站内信；登录后也可以通过导航栏「AI 问答」针对论坛已有帖子提问。

## AI 问答实现

### 知识库构建

`KnowledgeBaseService` 在应用启动后自动构建一次知识库。之后每次查看知识库状态或发起问答时，都会先检查帖子数据指纹（数量、最大 ID、最后更新时间），发现有新帖、回复或修改时自动重建，无需手动操作；页面上的「重建知识库」按钮仅用于强制刷新。

1. **加载**：`ForumDocumentLoader` 读取 `t_article`、`t_board`、`t_user`、`t_article_reply`，把帖子正文与回复组装成 `Document`，并记录标题、版块、作者、链接等元数据。
2. **切分**：`ChineseTextSplitter` 按中文标点与换行切句，累积成不超过 500 字的文本块。
3. **向量化**：百炼 `text-embedding-v4`（1024 维）；设置 `EMBEDDING_PROVIDER=none` 时使用内置离线向量模型。
4. **存储**：写入 `SimpleVectorStore`，重建时先删除旧块再写入。

### 问答流程

页面请求 `POST /ai/api/chat`，经反向代理转发到 AI 服务的 `/api/chat`。`RagChatService` 先检索一次用于返回引用来源，再通过 `ChatClient` 生成回答。`ChatClient` 上挂载了两个 Advisor：

- `MessageChatMemoryAdvisor`：按 `sessionId` 保留最近 10 条消息，支持多轮追问；
- `QuestionAnswerAdvisor`：自动完成“问题向量化 → topK 召回 → 注入提示词 → 调用大模型”。

系统提示要求模型优先依据检索到的帖子回答；当检索结果与问题无关时，改用自身的通用知识回答，并在开头注明“论坛暂无相关帖子，以下回答来自模型通用知识”，此时接口不返回帖子引用，避免误导。

### 接口

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/ai/api/chat` | 问答，body 为 `{"sessionId":"...","message":"..."}` |
| POST | `/ai/api/chat/reset` | 清空会话记忆 |
| GET | `/ai/api/kb/status` | 知识库状态（帖子数、回复数、文本块数） |
| POST | `/ai/api/kb/rebuild` | 重建知识库 |
| GET | `/ai/api/kb/search?query=...` | 检索调试，查看命中的帖子片段 |

可调参数位于 `forum-ai` 的 `application.yml`：`forum.ai.knowledge.max-chunk-chars`、`top-k`、`similarity-threshold`、`forum.ai.conversation.max-messages`。

## 工程设计亮点

### 事务保证业务一致性

发帖、回复、删帖和站内信回复都涉及多行或多张表的修改。相关 Service 方法通过 `@Transactional` 划定事务边界，避免只完成部分操作而留下不一致的数据。

### 认证与资源授权分离

登录拦截器负责判断用户是否登录，具体业务操作还会校验作者或消息接收者身份，避免“已登录即可操作任意资源”的横向越权问题。

### 统一接口行为

通过 `AppResult`、`ResultCode`、自定义业务异常和全局异常处理器统一响应结构与错误出口，减少 Controller 中的重复逻辑。

### 面向展示需求组装数据

使用 MyBatis `resultMap` 和 `association` 映射帖子—作者—版块、回复—用户、消息—发送者等关联数据，使后端返回结果更贴近页面展示模型。

### 区分业务状态与删除状态

通过 `state` 和 `deleteState` 分别表达业务状态与逻辑删除状态。软删除保留历史数据，但相关查询也需要遵守统一的删除过滤规则。

## 当前边界与后续方向

本项目目前以学习和单实例运行为主，以下能力不应视为已经完成：

- 当前仅实现一级回复，尚未实现完整的多级楼中楼。
- 点赞仅保存累计次数，尚无用户点赞关系、重复点赞限制和取消点赞。
- 用户模型包含管理员标识，但没有完整的后台管理功能。
- 列表分页、索引和并发计数仍有完善空间。
- 本地 Session 在多实例部署时需要共享会话或重新设计认证方案。
- 生产使用前需要升级密码哈希方案，并清理密码等敏感信息日志。
- 向量库为内存实现，重启后依赖启动时重建；新增帖子不会自动同步，需要手动重建知识库。
- AI 问答依赖外部大模型与向量服务，网络或密钥异常时不可用（可切换离线向量模型）。

后续演进应优先保证正确性、安全性和可测试性，再根据真实负载评估缓存、消息队列、搜索服务或微服务，而不是单纯堆叠技术组件。

## 参与贡献

1. Fork 本仓库。
2. 创建功能分支，例如 `feature/update-readme`。
3. 提交修改并推送到自己的仓库。
4. 创建 Pull Request，说明修改内容和验证方式。

## 相关链接

- Gitee 仓库：<https://gitee.com/rae-gard712/forum-system>
- 数据库脚本：[forum_db.sql](forum-system/src/forum_db.sql)
- Maven 配置：[pom.xml](forum-system/pom.xml)
