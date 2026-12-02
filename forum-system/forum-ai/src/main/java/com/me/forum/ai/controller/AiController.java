package com.me.forum.ai.controller;

import com.me.forum.ai.model.ChatAnswer;
import com.me.forum.ai.model.ChatRequest;
import com.me.forum.ai.model.KbStatus;
import com.me.forum.ai.model.SourceItem;
import com.me.forum.ai.rag.KnowledgeBaseService;
import com.me.forum.ai.service.RagChatService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * AI 聊天与知识库管理接口。
 */
@RestController
@RequestMapping("/api")
public class AiController {

    private static final Logger log = LoggerFactory.getLogger(AiController.class);

    private final RagChatService ragChatService;

    private final KnowledgeBaseService knowledgeBaseService;

    private final ChatMemory chatMemory;

    public AiController(RagChatService ragChatService,
                        KnowledgeBaseService knowledgeBaseService,
                        ChatMemory chatMemory) {
        this.ragChatService = ragChatService;
        this.knowledgeBaseService = knowledgeBaseService;
        this.chatMemory = chatMemory;
    }

    /**
     * 基于论坛帖子的 RAG 问答。
     */
    @PostMapping("/chat")
    public ChatAnswer chat(@RequestBody ChatRequest request) {
        String sessionId = request.sessionId();
        if (sessionId == null || sessionId.isBlank()) {
            sessionId = UUID.randomUUID().toString();
        }
        log.debug("收到聊天请求, sessionId={}", sessionId);
        return ragChatService.chat(sessionId, request.message());
    }

    /**
     * 清空某个会话的对话记忆。
     */
    @PostMapping("/chat/reset")
    public Map<String, Object> reset(@RequestBody(required = false) ChatRequest request) {
        if (request != null && request.sessionId() != null && !request.sessionId().isBlank()) {
            chatMemory.clear(request.sessionId());
        }
        return Map.of("ok", true);
    }

    /**
     * 查看知识库状态。
     */
    @GetMapping("/kb/status")
    public KbStatus status() {
        return knowledgeBaseService.status();
    }

    /**
     * 重新读取帖子并重建知识库（论坛新增或修改帖子后调用）。
     */
    @PostMapping("/kb/rebuild")
    public KbStatus rebuild() {
        return knowledgeBaseService.rebuild();
    }

    /**
     * 检索调试接口：查看某个问题会命中哪些帖子片段。
     */
    @GetMapping("/kb/search")
    public List<SourceItem> search(@RequestParam("query") String query,
                                   @RequestParam(value = "topK", required = false) Integer topK) {
        return ragChatService.searchSources(query, topK);
    }
}
