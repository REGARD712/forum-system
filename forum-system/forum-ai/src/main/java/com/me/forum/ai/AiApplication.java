package com.me.forum.ai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * 论坛 AI 服务启动类。
 *
 * 该服务读取论坛数据库中的帖子与回复，基于 Spring AI 构建 RAG 知识库，
 * 并通过 HTTP 接口为论坛前端提供聊天机器人能力。
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class AiApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiApplication.class, args);
    }
}
