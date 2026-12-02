package com.me.forum.ai.model;

/**
 * 聊天请求：sessionId 用于标识一次会话，实现多轮对话记忆。
 */
public record ChatRequest(String sessionId, String message) {
}
