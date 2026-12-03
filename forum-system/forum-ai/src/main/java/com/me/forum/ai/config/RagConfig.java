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

    /**
     * 通用知识回答的固定标记，服务端据此判断回答是否来自论坛知识库。
     */
    public static final String GENERAL_ANSWER_MARK = "论坛暂无相关帖子";

    public static final String GENERAL_ANSWER_PREFIX = GENERAL_ANSWER_MARK + "，以下回答来自模型通用知识：";

    private static final String SYSTEM_PROMPT = """
            你是论坛系统的智能助手，既可以依据论坛帖子回答，也可以使用通用知识回答。
            回答要求：
            1. 当参考资料能够回答问题时，优先依据资料作答，不要编造资料中没有的论坛信息；
            2. 当参考资料为空、与问题无关或不足以回答时，直接使用你自己的通用知识回答，
               并且回答必须以“论坛暂无相关帖子，以下回答来自模型通用知识：”开头；
            3. 使用简体中文，回答简洁、准确、友好；
            4. 不要使用“根据上下文”“根据您提供的信息”“根据参考资料”这类冗余表达。
            """;

    private static final String QA_PROMPT_TEMPLATE = """
            {query}

            下面是论坛知识库中检索到的相关内容：
            ---------------------
            {question_answer_context}
            ---------------------

            请先判断以上内容是否与问题相关且足以回答：
            - 如果相关且足够，请依据以上内容回答；
            - 如果不相关、内容不足或为空，请使用你的通用知识回答，
              并以“论坛暂无相关帖子，以下回答来自模型通用知识：”开头。
            """;

    private static final String GENERAL_SYSTEM_PROMPT = """
            你是论坛系统的智能助手。论坛知识库中没有检索到与用户问题相关的帖子。
            请直接使用你的通用知识回答，并且回答必须以“论坛暂无相关帖子，以下回答来自模型通用知识：”开头。
            使用简体中文，回答简洁、准确、友好，不要提及“上下文”“参考资料”等字样。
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

    /**
     * 知识库没有可用结果时使用：不挂载检索 Advisor，直接让模型用通用知识回答。
     */
    @Bean
    public ChatClient generalChatClient(ChatModel chatModel, ChatMemory chatMemory) {
        return ChatClient.builder(chatModel)
                .defaultSystem(GENERAL_SYSTEM_PROMPT)
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .build();
    }
}
