package com.me.forum.ai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AI 模块的可配置参数。
 */
@ConfigurationProperties(prefix = "forum.ai")
public class AiProperties {

    private Knowledge knowledge = new Knowledge();

    private Conversation conversation = new Conversation();

    public Knowledge getKnowledge() {
        return knowledge;
    }

    public void setKnowledge(Knowledge knowledge) {
        this.knowledge = knowledge;
    }

    public Conversation getConversation() {
        return conversation;
    }

    public void setConversation(Conversation conversation) {
        this.conversation = conversation;
    }

    public static class Knowledge {

        /** 单个文本块的最大字符数 */
        private int maxChunkChars = 500;

        /** 检索返回的文档块数量 */
        private int topK = 4;

        /** 相似度阈值，0 表示不过滤 */
        private double similarityThreshold = 0.05;

        public int getMaxChunkChars() {
            return maxChunkChars;
        }

        public void setMaxChunkChars(int maxChunkChars) {
            this.maxChunkChars = maxChunkChars;
        }

        public int getTopK() {
            return topK;
        }

        public void setTopK(int topK) {
            this.topK = topK;
        }

        public double getSimilarityThreshold() {
            return similarityThreshold;
        }

        public void setSimilarityThreshold(double similarityThreshold) {
            this.similarityThreshold = similarityThreshold;
        }
    }

    public static class Conversation {

        /** 单次会话保留的最大消息条数 */
        private int maxMessages = 10;

        public int getMaxMessages() {
            return maxMessages;
        }

        public void setMaxMessages(int maxMessages) {
            this.maxMessages = maxMessages;
        }
    }
}
