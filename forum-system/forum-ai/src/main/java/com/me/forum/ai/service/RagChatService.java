package com.me.forum.ai.service;

import com.me.forum.ai.config.RagConfig;
import com.me.forum.ai.model.ChatAnswer;
import com.me.forum.ai.model.SourceItem;
import com.me.forum.ai.rag.KnowledgeBaseService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 聊天服务：先检索知识库，再交给大模型生成回答。
 *
 * <p>生成环节使用 ChatClient + QuestionAnswerAdvisor，Advisor 会自动完成
 * “问题向量化 -> 相似性检索 -> 拼接到提示词 -> 调用大模型”的流程。</p>
 */
@Service
public class RagChatService {

    private static final Logger log = LoggerFactory.getLogger(RagChatService.class);

    private final ChatClient forumChatClient;

    private final ChatClient generalChatClient;

    private final KnowledgeBaseService knowledgeBaseService;

    public RagChatService(ChatClient forumChatClient,
                          ChatClient generalChatClient,
                          KnowledgeBaseService knowledgeBaseService) {
        this.forumChatClient = forumChatClient;
        this.generalChatClient = generalChatClient;
        this.knowledgeBaseService = knowledgeBaseService;
    }

    public ChatAnswer chat(String sessionId, String message) {
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("消息内容不能为空");
        }
        if (sessionId == null || sessionId.isBlank()) {
            throw new IllegalArgumentException("sessionId 不能为空");
        }

        // 单独检索一次，用于向页面展示“回答依据”，生成时 Advisor 会再次检索并注入上下文
        List<Document> documents = List.of();
        try {
            documents = knowledgeBaseService.search(message, null);
        } catch (Exception e) {
            log.warn("知识库检索失败，将仅使用大模型自身知识回答：{}", e.getMessage());
        }

        // 没有检索结果时直接走通用知识回答；有结果时由模型判断是否相关并决定回答方式
        ChatClient client = documents.isEmpty() ? generalChatClient : forumChatClient;
        String answer = client.prompt()
                .user(message)
                .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, sessionId))
                .call()
                .content();

        // 模型声明使用通用知识回答时，不再展示论坛帖子引用，避免误导
        List<SourceItem> sources = usedGeneralKnowledge(answer) ? List.of() : toSources(documents);
        return new ChatAnswer(answer, sources);
    }

    /**
     * 判断回答是否使用了模型通用知识。
     */
    private static boolean usedGeneralKnowledge(String answer) {
        if (answer == null) {
            return false;
        }
        String head = answer.trim().replaceFirst("^[\\s\"'「『【\\[]+", "");
        return head.startsWith(RagConfig.GENERAL_ANSWER_MARK);
    }

    /**
     * 仅执行知识库检索，返回命中的帖子来源。
     */
    public List<SourceItem> searchSources(String query, Integer topK) {
        return toSources(knowledgeBaseService.search(query, topK));
    }

    private List<SourceItem> toSources(List<Document> documents) {
        // 同一篇帖子的多个分块只保留得分最高的一条
        Map<String, SourceItem> sources = new LinkedHashMap<>();
        for (Document document : documents) {
            Map<String, Object> metadata = document.getMetadata();
            String articleId = text(metadata.get("articleId"));
            if (articleId.isEmpty()) {
                continue;
            }
            double score = document.getScore() == null ? 0.0d : document.getScore();
            SourceItem item = new SourceItem(
                    articleId,
                    text(metadata.get("title")),
                    text(metadata.get("boardName")),
                    text(metadata.get("authorName")),
                    text(metadata.get("url")),
                    score,
                    snippet(document.getText()));
            SourceItem existing = sources.get(articleId);
            if (existing == null || existing.score() < score) {
                sources.put(articleId, item);
            }
        }
        return new ArrayList<>(sources.values());
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String snippet(String text) {
        if (text == null) {
            return "";
        }
        String singleLine = text.replaceAll("\\s+", " ").trim();
        int max = 160;
        return singleLine.length() <= max ? singleLine : singleLine.substring(0, max) + "...";
    }
}
