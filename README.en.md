# Forum System Based on Spring Boot

[中文说明](README.md)

A forum system built with Spring Boot, Spring MVC, MyBatis, and MySQL. It implements end-to-end workflows for users, boards, articles, replies, and private messages, and adds a RAG knowledge base plus AI Q&A over forum articles. The project is intended for learning layered Java Web development, database modeling, transaction management, authentication, authorization, asynchronous browser-server interaction, and Spring AI application development.

## Overview

The project uses a front-end/back-end separated development style. The front end consists of HTML, CSS, JavaScript, and jQuery AJAX, while the back end exposes JSON APIs through Spring MVC. The forum's static pages and back-end code are served by the same Spring Boot application; AI Q&A is extracted into a separately deployed `forum-ai` service that the forum calls through a reverse proxy (see "Architecture").

Beyond basic CRUD operations, the project implements business rules such as:

- Updating the author's article count and the board's article count when publishing an article.
- Updating the article's reply count when adding a reply.
- Soft-deleting articles and rolling back the related counters.
- Updating the original message status and creating a new message when replying to a private message.
- Checking resource ownership when editing or deleting articles and when changing message states.

## Features

| Module | Implemented features |
| --- | --- |
| Users | Registration, login, logout, profile viewing and editing, password changes |
| Boards | Board list on the home page, ordered display, article count maintenance |
| Articles | Publishing, queries by board or user, details, visit counts, editing, like counts, soft deletion |
| Replies | First-level replies, reply lists, reply count maintenance |
| Private messages | Sending, unread counts, inbox lists, marking as read, replying |
| AI Q&A | RAG knowledge base built from forum articles, multi-turn chat, cited sources, knowledge-base status and rebuild |
| Shared capabilities | Session-based login, login interception, unified responses, global exception handling, Swagger API documentation, basic Actuator health checks |

## Technology Stack

| Category | Technologies |
| --- | --- |
| Runtime | Java 8, Maven |
| Back end | Spring Boot 2.7.6, Spring MVC |
| Persistence | MyBatis, MySQL, Druid |
| Front end | HTML, CSS, JavaScript, jQuery AJAX, Editor.md |
| Engineering support | Springfox Swagger, Spring Boot Actuator, Lombok |
| Authentication | HttpSession, Spring MVC HandlerInterceptor |
| AI service | Java 17, Spring Boot 3.5.3, Spring AI 1.0.1, Spring AI Alibaba (DashScope embeddings), SimpleVectorStore |
| Models | DeepSeek (OpenAI-compatible API), Alibaba Cloud DashScope `text-embedding-v4` |

## Architecture

```text
Static browser pages / jQuery AJAX
            |
            v
Spring MVC Controller
            |
            v
Service (business rules, ownership checks, transaction boundaries)
            |
            v
MyBatis Mapper (SQL and associated-object mapping)
            |
            v
MySQL
```

A login interceptor checks the session before Controller execution. A global exception handler and a unified response structure standardize API responses. Multi-step writes for publishing, replying, deleting, and private-message replies use declarative transactions so that they commit or roll back as a whole.

AI Q&A is provided by a separate `forum-ai` service (Java 17 + Spring AI). The forum forwards `/ai/api/**` to that service through `AiProxyController`, so the chat page remains same-origin and protected by the login interceptor, while the main application stays on Java 8.

```text
Browser (ai.html)
      |
      v
Forum Controller -- /ai/api/** reverse proxy --> forum-ai (8081)
      |                                             |
      |                                             +-- Knowledge base: MySQL articles -> split -> embed -> SimpleVectorStore
      |                                             +-- Retrieval: QuestionAnswerAdvisor (topK similarity search)
      |                                             +-- Generation: DeepSeek (OpenAI-compatible API)
      v
  JSON answer + cited sources
```

## Project Structure

```text
forum-system/                         # Repository root
├── forum-system/                     # Spring Boot application
│   ├── src/main/java/com/me/forum/
│   │   ├── common/                   # Unified responses and result codes
│   │   ├── config/                   # Application configuration
│   │   ├── controller/               # Web APIs
│   │   ├── dao/                      # MyBatis Mapper interfaces
│   │   ├── exception/                # Business and global exception handling
│   │   ├── interceptor/              # Login interceptor
│   │   ├── model/                    # Data models
│   │   ├── services/                 # Business interfaces and implementations
│   │   └── utils/                    # Utilities
│   ├── src/main/resources/
│   │   ├── mapper/                   # MyBatis XML mappers
│   │   ├── static/                   # Static pages and front-end assets
│   │   └── application.yml           # Application configuration
│   ├── src/forum_db.sql              # Schema and seed-data script
│   └── pom.xml                       # Maven configuration
├── forum-ai/                         # AI service (Java 17, standalone Maven project)
│   ├── src/main/java/com/me/forum/ai/
│   │   ├── config/                   # ChatClient, vector store, properties
│   │   ├── controller/               # Chat and knowledge-base APIs
│   │   ├── rag/                      # Document loading, splitting, embedding, knowledge base
│   │   └── service/                  # Retrieval-augmented answer generation
│   ├── src/main/resources/application.yml
│   └── pom.xml
├── README.md                         # Chinese documentation
└── README.en.md                      # English documentation
```

## Getting Started

### 1. Prerequisites

Install and prepare:

- JDK 8: runs the main forum application
- JDK 17: runs the `forum-ai` module (required by Spring AI)
- Maven 3.x
- An available MySQL server
- A DeepSeek API key (chat model)
- An Alibaba Cloud DashScope API key (embeddings, optional; an offline embedding model is also available)

### 2. Clone the Repository

```bash
git clone https://gitee.com/rae-gard712/forum-system.git
cd forum-system/forum-system
```

### 3. Initialize the Database

Execute [forum_db.sql](forum-system/src/forum_db.sql) with a MySQL client or database administration tool.

The script creates five core tables:

| Table | Purpose |
| --- | --- |
| `t_user` | User profiles, credentials, article counts, and states |
| `t_board` | Board information, ordering, and article counts |
| `t_article` | Article content, authors, boards, and interaction counters |
| `t_article_reply` | First-level article replies and reserved reply-relation fields |
| `t_message` | Private-message senders, recipients, content, and read states |

**Warning: the script drops and recreates the `forum_db` database. Back up any data you need before running it.**

### 4. Configure Environment Variables

Both services read sensitive settings from environment variables so that secrets are not committed:

| Variable | Purpose |
| --- | --- |
| `MYSQL_PASSWORD` | Database password (shared by the forum and the AI service) |
| `DEEPSEEK_API_KEY` | DeepSeek API key for chat generation |
| `DASHSCOPE_API_KEY` | Alibaba Cloud DashScope API key for online embeddings |
| `EMBEDDING_PROVIDER` | Embedding provider: `dashscope` (default) or `none` (built-in offline model) |

To change other settings, edit the forum [application.yml](forum-system/src/main/resources/application.yml) (port `27271`) or the AI service [application.yml](forum-ai/src/main/resources/application.yml) (port `8081`).

Do not commit real database passwords, API keys, or other sensitive configuration to a public repository.

### 5. Run the Applications

AI Q&A depends on the standalone service, so start `forum-ai` (JDK 17) first, then the forum:

```bash
# Terminal 1: AI service (8081)
mvn -f forum-ai/pom.xml spring-boot:run

# Terminal 2: forum (27271)
cd forum-system
mvn spring-boot:run
```

Alternatively, build and run the JAR:

```bash
mvn clean package
java -jar target/forum-system-0.0.1-SNAPSHOT.jar
```

When using IntelliJ IDEA: right-click `forum-ai/pom.xml` and choose **Add as Maven Project**, set the module SDK and language level to 17, and keep the root module on JDK 8. Do not mark `forum-ai/src` as a Sources Root of the root module, or Java 17 code will be compiled at language level 8 and fail.

### 6. Access the System

After startup, open the following URLs using your configured port:

- Home page: <http://localhost:27271/>
- AI Q&A: <http://localhost:27271/ai.html> (after signing in)
- Swagger API documentation: <http://localhost:27271/swagger-ui/index.html>
- Health check: <http://localhost:27271/actuator/health>

To try the main workflow, register an account, log in, select a board, publish an article, add a reply, or send a private message. After signing in, you can also open "AI Q&A" in the navigation bar and ask questions about existing articles.

## AI Q&A

### Knowledge Base

`KnowledgeBaseService` builds the knowledge base once on startup. Afterwards, every status check or question checks a data fingerprint (row counts, max IDs, and latest update times) and rebuilds automatically when articles or replies change, so no manual step is needed; the "Rebuild" button is only for forcing a refresh.

1. **Load**: `ForumDocumentLoader` reads `t_article`, `t_board`, `t_user`, and `t_article_reply`, assembling article content and replies into Spring AI `Document` objects with title, board, author, and URL metadata.
2. **Split**: `ChineseTextSplitter` splits on Chinese punctuation and newlines, accumulating chunks of at most 500 characters.
3. **Embed**: DashScope `text-embedding-v4` (1024 dimensions), or the built-in offline model when `EMBEDDING_PROVIDER=none`.
4. **Store**: chunks are written into `SimpleVectorStore`; rebuilds delete the previous chunks first.

### Request Flow

The page calls `POST /ai/api/chat`, which is proxied to `/api/chat` on the AI service. `RagChatService` first retrieves documents to return cited sources, then asks `ChatClient` to generate the answer. Two advisors are attached:

- `MessageChatMemoryAdvisor`: keeps the latest 10 messages per `sessionId` for multi-turn conversations.
- `QuestionAnswerAdvisor`: embeds the question, retrieves the top-K chunks, injects them into the prompt, and calls the model.

The system prompt instructs the model to prefer retrieved articles. When the retrieved chunks are unrelated to the question, the model answers from its own general knowledge, starts the reply with a clear note, and the API returns no article citations to avoid misleading sources.

### Endpoints

| Method | Path | Description |
| --- | --- | --- |
| POST | `/ai/api/chat` | Q&A with body `{"sessionId":"...","message":"..."}` |
| POST | `/ai/api/chat/reset` | Clear conversation memory |
| GET | `/ai/api/kb/status` | Knowledge-base status (articles, replies, chunks) |
| POST | `/ai/api/kb/rebuild` | Rebuild the knowledge base |
| GET | `/ai/api/kb/search?query=...` | Debug retrieval and inspect matched chunks |

Tunable properties live in the `forum-ai` `application.yml`: `forum.ai.knowledge.max-chunk-chars`, `top-k`, `similarity-threshold`, and `forum.ai.conversation.max-messages`.

## Engineering Highlights

### Transactional Business Consistency

Publishing articles, adding replies, deleting articles, and replying to private messages all modify multiple rows or tables. The related Service methods use `@Transactional` to define transaction boundaries and prevent partially completed business operations.

### Separate Authentication and Resource Authorization

The login interceptor verifies whether a user is authenticated. Business operations additionally verify article authorship or message-recipient identity, preventing an authenticated user from operating on arbitrary resources.

### Consistent API Behavior

`AppResult`, `ResultCode`, custom business exceptions, and a global exception handler provide a consistent response structure and error-handling path while reducing repeated Controller logic.

### Data Mapping for Page Models

MyBatis `resultMap` and `association` mappings assemble article-author-board, reply-user, and message-sender relationships so that API responses better match the data required by the pages.

### Separate Business and Deletion States

The `state` and `deleteState` fields represent business states and logical deletion separately. Soft deletion preserves historical data, but all related queries must consistently apply the deletion filter.

## Current Limitations and Future Work

The project is currently intended for learning and single-instance use. The following capabilities should not be considered complete:

- Only first-level replies are implemented; nested reply threads are not complete.
- Likes are stored as counters only, without user-like relations, duplicate-like prevention, or unlike support.
- The user model contains an administrator flag, but there is no complete administration console.
- List pagination, indexing, and concurrent counter updates need further work.
- Local sessions require shared session storage or a redesigned authentication approach for multi-instance deployment.
- Before production use, password hashing must be upgraded and logs containing passwords or other sensitive data must be removed.
- The vector store is in-memory: it is rebuilt on startup, and newly published articles are not synchronized automatically until a rebuild is triggered.
- AI Q&A depends on external model and embedding services, so it is unavailable when the network or API keys fail (the offline embedding model can be used as a fallback).

Future work should prioritize correctness, security, and testability. Caching, message queues, search services, or microservices should be introduced only in response to measured requirements rather than for technology stacking.

## Contributing

1. Fork the repository.
2. Create a feature branch, such as `feature/update-readme`.
3. Commit your changes and push the branch to your fork.
4. Open a Pull Request describing the changes and how they were verified.

## Links

- Gitee repository: <https://gitee.com/rae-gard712/forum-system>
- Database script: [forum_db.sql](forum-system/src/forum_db.sql)
- Maven configuration: [pom.xml](forum-system/pom.xml)
