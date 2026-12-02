package com.me.forum.ai.model;

import java.util.List;

/**
 * 聊天响应：回答内容 + 命中的知识库来源。
 */
public record ChatAnswer(String answer, List<SourceItem> sources) {
}
