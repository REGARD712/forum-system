package com.me.forum.ai.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RAG 与聊天机器人相关 Bean 配置。
 *
 * <p>SimpleVectorStore 作为向量库，QuestionAnswerAdvisor 负责检索增强，
 * MessageChatMemoryAdvisor 负责多轮对话记忆。</p>
 */
@Configuration
public class RagConfig {

    private static final String SYSTEM_PROMPT = """
            你是论坛系统的智能助手，负责根据论坛已有的帖子内容回答用户问题。
            回答要求：
            1. 优先依据知识库中检索到的帖子内容作答，不要编造帖子中不存在的信息；
            2. 如果知识库中没有相关内容，请明确说明“论坛中暂未找到相关信息”，并建议用户发帖提问；
            3. 使用简体中文，回答简洁、准确、友好；
            4. 不要使用“根据上下文”“根据您提供的信息”这类冗余表达。
            """;

    private static final String QA_PROMPT_TEMPLATE = """
            {query}

            下面是论坛知识库中检索到的相关内容：
            ---------------------
            {question_answer_context}
            ---------------------

            请仅依据以上内容回答用户问题。如果以上内容不足以回答，请说明论坛中暂未找到相关信息，
            并建议用户在论坛发帖提问。
            """;

    @Bean
    public VectorStore vectorStore(EmbeddingModel embeddingModel) {
        return SimpleVectorStore.builder(embeddingModel).build();
    }

    @Bean
    public ChatMemory chatMemory(AiProperties properties) {
        return MessageWindowChatMemory.builder()
                .maxMessages(properties.getConversation().getMaxMessages())
                .build();
    }

    @Bean
    public ChatClient forumChatClient(ChatModel chatModel,
                                      VectorStore vectorStore,
                                      ChatMemory chatMemory,
                                      AiProperties properties) {
        PromptTemplate promptTemplate = PromptTemplate.builder()
                .template(QA_PROMPT_TEMPLATE)
                .build();

        QuestionAnswerAdvisor questionAnswerAdvisor = QuestionAnswerAdvisor.builder(vectorStore)
                .searchRequest(SearchRequest.builder()
                        .topK(properties.getKnowledge().getTopK())
                        .similarityThreshold(properties.getKnowledge().getSimilarityThreshold())
                        .build())
                .promptTemplate(promptTemplate)
                .build();

        return ChatClient.builder(chatModel)
                .defaultSystem(SYSTEM_PROMPT)
                .defaultAdvisors(
                        MessageChatMemoryAdvisor.builder(chatMemory).build(),
                        questionAnswerAdvisor)
                .build();
    }
}
