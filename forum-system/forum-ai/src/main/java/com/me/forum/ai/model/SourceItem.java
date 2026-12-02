package com.me.forum.ai.model;

/**
 * 知识库来源引用，返回给页面展示“回答依据”。
 */
public record SourceItem(String articleId,
                         String title,
                         String boardName,
                         String authorName,
                         String url,
                         double score,
                         String snippet) {
}
