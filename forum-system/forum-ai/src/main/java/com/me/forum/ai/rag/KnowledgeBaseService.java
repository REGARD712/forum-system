package com.me.forum.ai.rag;

import com.me.forum.ai.config.AiProperties;
import com.me.forum.ai.model.KbStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * RAG 知识库服务：串联“加载 -> 切分 -> 向量化 -> 存储”的完整 ETL 流程。
 *
 * <p> ETL 与 “构建 RAG 知识库”：
 * 文档来源为论坛数据库中的帖子，切分后由 Embedding 模型（内置本地模型或阿里云百炼）向量化，
 * 最终写入 SimpleVectorStore。</p>
 */
@Service
public class KnowledgeBaseService {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeBaseService.class);

    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ForumDocumentLoader documentLoader;

    private final ChineseTextSplitter textSplitter;

    private final EmbeddingModel embeddingModel;

    private final VectorStore vectorStore;

    private final AiProperties properties;

    private final Object rebuildLock = new Object();

    /** 当前已写入向量库的分块 ID，重建时用于清理旧数据 */
    private List<String> indexedIds = new ArrayList<>();

    /** 当前向量库对应的数据指纹，用于判断论坛帖子是否发生变化 */
    private volatile String indexedFingerprint;

    /** 最近一次自动重建失败时的数据指纹与时间，避免连续失败时反复重试 */
    private volatile String failedFingerprint;

    private volatile long failedAt;

    private volatile KbStatus status = new KbStatus(false, 0, 0, 0, null, "知识库尚未构建");

    public KnowledgeBaseService(ForumDocumentLoader documentLoader,
                                ChineseTextSplitter textSplitter,
                                EmbeddingModel embeddingModel,
                                VectorStore vectorStore,
                                AiProperties properties) {
        this.documentLoader = documentLoader;
        this.textSplitter = textSplitter;
        this.embeddingModel = embeddingModel;
        this.vectorStore = vectorStore;
        this.properties = properties;
    }

    /** 应用启动完成后自动构建知识库 */
    @EventListener(ApplicationReadyEvent.class)
    public void initOnStartup() {
        rebuild();
    }

    /**
     * 重建知识库。适用于需要强制刷新的场景。
     */
    public KbStatus rebuild() {
        synchronized (rebuildLock) {
            return doRebuild();
        }
    }

    /**
     * 检查论坛帖子是否发生变化，有变化时自动重建知识库。
     *
     * <p>在查看知识库状态和检索前调用，这样用户发帖后无需手动点击“重建知识库”。</p>
     */
    public void refreshIfStale() {
        String current;
        try {
            current = documentLoader.fingerprint();
        } catch (Exception e) {
            log.warn("检测知识库数据变化失败：{}", e.getMessage());
            return;
        }
        if (current.equals(indexedFingerprint)) {
            return;
        }
        // 刚失败过且数据没再变化时，短时间内不重复尝试
        if (current.equals(failedFingerprint)
                && System.currentTimeMillis() - failedAt < 60_000L) {
            return;
        }
        synchronized (rebuildLock) {
            if (current.equals(indexedFingerprint)) {
                return;
            }
            log.info("检测到论坛帖子变化，自动重建知识库");
            doRebuild();
            if (status.ready()) {
                failedFingerprint = null;
            } else {
                failedFingerprint = current;
                failedAt = System.currentTimeMillis();
            }
        }
    }

    private KbStatus doRebuild() {
        String now = LocalDateTime.now().format(TIME_FORMATTER);
        try {
            ForumDocumentLoader.LoadResult loadResult = documentLoader.load();
            List<Document> rawDocuments = loadResult.documents();

            // 1. 内置本地模型需要先用整篇帖子统计 IDF；在线向量模型无需该步骤
            if (embeddingModel instanceof LocalTextEmbeddingModel localModel) {
                localModel.fit(rawDocuments);
            }

            // 2. 文本切分
            List<Document> chunks = textSplitter.split(
                    rawDocuments, properties.getKnowledge().getMaxChunkChars());

            // 3. 清理旧向量
            if (!indexedIds.isEmpty()) {
                vectorStore.delete(new ArrayList<>(indexedIds));
            }

            // 4. 写入新的向量（SimpleVectorStore 内部会调用 EmbeddingModel）
            if (!chunks.isEmpty()) {
                vectorStore.add(chunks);
            }

            indexedIds = chunks.stream().map(Document::getId).toList();
            indexedFingerprint = documentLoader.fingerprint();
            status = new KbStatus(true,
                    loadResult.articleCount(),
                    loadResult.replyCount(),
                    chunks.size(),
                    now,
                    "知识库构建完成");
            log.info("RAG 知识库构建完成：帖子 {} 篇，回复 {} 条，文本块 {} 个",
                    loadResult.articleCount(), loadResult.replyCount(), chunks.size());
        } catch (Exception e) {
            status = new KbStatus(false, 0, 0, 0, now, "知识库构建失败：" + e.getMessage());
            log.error("RAG 知识库构建失败", e);
        }
        return status;
    }

    public KbStatus status() {
        refreshIfStale();
        return status;
    }

    /**
     * 相似性检索，用于问答时召回上下文，也用于调试检索效果。
     */
    public List<Document> search(String query, Integer topK) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        refreshIfStale();
        int limit = topK == null || topK <= 0
                ? properties.getKnowledge().getTopK()
                : topK;
        SearchRequest request = SearchRequest.builder()
                .query(query)
                .topK(limit)
                .similarityThreshold(properties.getKnowledge().getSimilarityThreshold())
                .build();
        return vectorStore.similaritySearch(request);
    }
}
