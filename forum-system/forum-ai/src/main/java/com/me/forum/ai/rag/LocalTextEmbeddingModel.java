package com.me.forum.ai.rag;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 轻量级中文文本向量化实现。
 *
 * <p>说明：Spring AI 的 RAG 流程（VectorStore + Advisor）需要一个 {@link EmbeddingModel}。
 * 本项目为了在没有外部向量服务时也能直接运行，
 * 内置了一个基于中文单字/二元词组的哈希 TF-IDF 向量化实现。它把文本映射到固定维度的
 * 稠密向量，并通过余弦相似度完成语义近似（词面相似）检索。</p>
 *
 * <p>如果需要切换到在线向量模型，只需替换本类的 Bean 即可，其余 RAG 代码无需改动。</p>
 *
 * <p>启用条件：spring.ai.model.embedding=none（默认）。当该属性改为 dashscope 时，
 * 本 Bean 自动失效，由 Spring AI Alibaba 的 DashScopeEmbeddingModel 接管。</p>
 */
@Component
@ConditionalOnProperty(prefix = "spring.ai.model", name = "embedding", havingValue = "none", matchIfMissing = true)
public class LocalTextEmbeddingModel implements EmbeddingModel {

    /** 向量维度 */
    public static final int DIMENSIONS = 2048;

    private static final int HASH_SEED_1 = 0x811C9DC5;
    private static final int HASH_SEED_2 = 0x01000193;

    /** 词 -> IDF 权重，构建知识库前通过 {@link #fit(List)} 统计 */
    private volatile Map<String, Double> idf = Map.of();

    /** 未登录词（查询中出现但语料中没有）的默认 IDF */
    private volatile double defaultIdf = 1.0d;

    /**
     * 根据语料统计 IDF。应在写入向量库之前调用。
     */
    public void fit(List<Document> documents) {
        if (documents == null || documents.isEmpty()) {
            this.idf = Map.of();
            this.defaultIdf = 1.0d;
            return;
        }

        Map<String, Integer> documentFrequency = new HashMap<>();
        for (Document document : documents) {
            Set<String> uniqueTokens = new HashSet<>(tokenize(document.getText()));
            for (String token : uniqueTokens) {
                documentFrequency.merge(token, 1, Integer::sum);
            }
        }

        int total = documents.size();
        Map<String, Double> computed = new HashMap<>(documentFrequency.size() * 2);
        for (Map.Entry<String, Integer> entry : documentFrequency.entrySet()) {
            computed.put(entry.getKey(),
                    Math.log((total + 1.0d) / (entry.getValue() + 1.0d)) + 1.0d);
        }

        this.idf = computed;
        // 查询中出现但语料中没有的词按基础权重计算，避免未登录词稀释相似度
        this.defaultIdf = 1.0d;
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<String> inputs = request.getInstructions();
        List<Embedding> embeddings = new ArrayList<>();
        if (inputs != null) {
            for (int i = 0; i < inputs.size(); i++) {
                embeddings.add(new Embedding(embedText(inputs.get(i)), i));
            }
        }
        return new EmbeddingResponse(embeddings);
    }

    @Override
    public float[] embed(Document document) {
        return embedText(document.getText());
    }

    @Override
    public float[] embed(String text) {
        return embedText(text);
    }

    @Override
    public int dimensions() {
        return DIMENSIONS;
    }

    private float[] embedText(String text) {
        float[] vector = new float[DIMENSIONS];
        List<String> tokens = tokenize(text);
        if (tokens.isEmpty()) {
            return vector;
        }

        Map<String, Integer> termFrequency = new HashMap<>();
        for (String token : tokens) {
            termFrequency.merge(token, 1, Integer::sum);
        }

        Map<String, Double> currentIdf = this.idf;
        double unseenIdf = this.defaultIdf;

        for (Map.Entry<String, Integer> entry : termFrequency.entrySet()) {
            String token = entry.getKey();
            int count = entry.getValue();
            double weight = (1.0d + Math.log(count))
                    * currentIdf.getOrDefault(token, unseenIdf);

            int dimension = Math.floorMod(hash(token, HASH_SEED_1), DIMENSIONS);
            double sign = (hash(token, HASH_SEED_2) & 1) == 0 ? 1.0d : -1.0d;
            vector[dimension] += (float) (sign * weight);
        }

        normalize(vector);
        return vector;
    }

    private static void normalize(float[] vector) {
        double norm = 0.0d;
        for (float value : vector) {
            norm += value * value;
        }
        if (norm <= 0.0d) {
            return;
        }
        double scale = 1.0d / Math.sqrt(norm);
        for (int i = 0; i < vector.length; i++) {
            vector[i] = (float) (vector[i] * scale);
        }
    }

    private static int hash(String token, int seed) {
        int hash = seed;
        for (int i = 0; i < token.length(); i++) {
            hash = (hash ^ token.charAt(i)) * 16777619;
        }
        return hash;
    }

    /**
     * 中文按单字（长度为 1 时）与二元词组切分，英文/数字按连续片段切分。
     * 例如“如何发帖” -> 如何、何发、发帖。
     */
    static List<String> tokenize(String text) {
        List<String> tokens = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return tokens;
        }
        String content = text.toLowerCase(Locale.ROOT);
        int length = content.length();
        int index = 0;
        while (index < length) {
            char current = content.charAt(index);
            if (isCjk(current)) {
                int end = index;
                while (end < length && isCjk(content.charAt(end))) {
                    end++;
                }
                String run = content.substring(index, end);
                if (run.length() == 1) {
                    tokens.add("c:" + run);
                } else {
                    for (int i = 0; i + 1 < run.length(); i++) {
                        tokens.add("b:" + run.substring(i, i + 2));
                    }
                }
                index = end;
            } else if (Character.isLetterOrDigit(current)) {
                int end = index;
                while (end < length
                        && Character.isLetterOrDigit(content.charAt(end))
                        && !isCjk(content.charAt(end))) {
                    end++;
                }
                tokens.add("w:" + content.substring(index, end));
                index = end;
            } else {
                index++;
            }
        }
        return tokens;
    }

    private static boolean isCjk(char c) {
        return c >= '\u4e00' && c <= '\u9fff';
    }
}
