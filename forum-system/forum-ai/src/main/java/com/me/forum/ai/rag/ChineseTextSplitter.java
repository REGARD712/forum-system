package com.me.forum.ai.rag;

import org.springframework.ai.document.Document;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 中文文本切分器。
 *
 * <p>“文本分割”环节：把长文本按句号、问号、感叹号、分号、换行等边界拆分为
 * 不超过 {@code maxChars} 个字符的文本块，避免超长文本影响向量化与检索。</p>
 */
@Component
public class ChineseTextSplitter {

    /**
     * 对文档列表进行切分，保留原始元数据并生成新的分块 ID。
     */
    public List<Document> split(List<Document> documents, int maxChars) {
        List<Document> chunks = new ArrayList<>();
        if (documents == null || documents.isEmpty()) {
            return chunks;
        }
        int safeMaxChars = Math.max(maxChars, 80);

        for (Document document : documents) {
            List<String> pieces = chunkText(document.getText(), safeMaxChars);
            for (int i = 0; i < pieces.size(); i++) {
                Map<String, Object> metadata = new LinkedHashMap<>(document.getMetadata());
                metadata.put("chunkIndex", i);
                chunks.add(Document.builder()
                        .id(document.getId() + "#" + i)
                        .text(pieces.get(i))
                        .metadata(metadata)
                        .build());
            }
        }
        return chunks;
    }

    private List<String> chunkText(String text, int maxChars) {
        List<String> result = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return result;
        }

        String content = text.replace("\r\n", "\n").replace('\r', '\n').trim();
        StringBuilder current = new StringBuilder();
        StringBuilder sentence = new StringBuilder();

        for (int i = 0; i < content.length(); i++) {
            char c = content.charAt(i);
            sentence.append(c);
            if (isBoundary(c)) {
                appendSentence(sentence.toString(), current, result, maxChars);
                sentence.setLength(0);
            }
        }
        if (sentence.length() > 0) {
            appendSentence(sentence.toString(), current, result, maxChars);
        }
        if (current.length() > 0) {
            addIfNotBlank(result, current.toString());
        }
        return result;
    }

    private void appendSentence(String sentence, StringBuilder current,
                                List<String> result, int maxChars) {
        if (sentence.isBlank()) {
            return;
        }
        if (current.length() + sentence.length() > maxChars && current.length() > 0) {
            addIfNotBlank(result, current.toString());
            current.setLength(0);
        }

        if (sentence.length() > maxChars) {
            for (int i = 0; i < sentence.length(); i += maxChars) {
                addIfNotBlank(result,
                        sentence.substring(i, Math.min(sentence.length(), i + maxChars)));
            }
        } else {
            current.append(sentence);
        }
    }

    private void addIfNotBlank(List<String> result, String text) {
        String trimmed = text.trim();
        if (!trimmed.isEmpty()) {
            result.add(trimmed);
        }
    }

    private boolean isBoundary(char c) {
        return c == '。' || c == '！' || c == '？' || c == '；'
                || c == '!' || c == '?' || c == ';' || c == '\n';
    }
}
