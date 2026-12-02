package com.me.forum.ai.model;

/**
 * 知识库状态。
 */
public record KbStatus(boolean ready,
                       int articleCount,
                       int replyCount,
                       int chunkCount,
                       String updatedAt,
                       String message) {
}
