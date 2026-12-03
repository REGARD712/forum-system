package com.me.forum.ai.rag;

import org.springframework.ai.document.Document;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 从论坛数据库读取已发布的帖子与回复，转换为 Spring AI 的 {@link Document}。
 *
 * <p>文档加载（Document Loading）环节，只是这里的文档来源不是本地文件，
 * 而是论坛业务表：t_article / t_board / t_user / t_article_reply。</p>
 */
@Component
public class ForumDocumentLoader {

    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final String ARTICLE_SQL = """
            select a.id          as articleId,
                   a.title       as title,
                   a.content     as content,
                   a.createTime  as createTime,
                   a.visitCount  as visitCount,
                   a.likeCount   as likeCount,
                   a.replyCount  as replyCount,
                   b.name        as boardName,
                   u.nickname    as authorName
            from t_article a
            join t_board b on a.boardId = b.id
            join t_user u on a.userId = u.id
            where a.deleteState = 0
              and a.state = 0
              and b.deleteState = 0
            order by a.id
            """;

    private static final String REPLY_SQL = """
            select r.articleId   as articleId,
                   r.content     as content,
                   r.createTime  as createTime,
                   u.nickname    as authorName
            from t_article_reply r
            join t_user u on r.postUserId = u.id
            where r.deleteState = 0
              and r.state = 0
            order by r.articleId, r.id
            """;

    private static final String FINGERPRINT_SQL = """
            select concat(
                     (select count(*) from t_article), '|',
                     (select coalesce(max(id), 0) from t_article), '|',
                     (select coalesce(cast(max(updateTime) as char), '') from t_article), '|',
                     (select count(*) from t_article_reply), '|',
                     (select coalesce(max(id), 0) from t_article_reply), '|',
                     (select coalesce(cast(max(updateTime) as char), '') from t_article_reply)
                   ) as fingerprint
            """;

    private final JdbcTemplate jdbcTemplate;

    public ForumDocumentLoader(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 帖子与回复的数据指纹：数量、最大 ID 和最后更新时间。
     * 任意一项变化都说明知识库需要重建。
     */
    public String fingerprint() {
        return jdbcTemplate.queryForObject(FINGERPRINT_SQL, String.class);
    }

    /**
     * 加载全部帖子，并把回复追加在所属帖子正文之后。
     */
    public LoadResult load() {
        List<Map<String, Object>> articles = jdbcTemplate.queryForList(ARTICLE_SQL);
        List<Map<String, Object>> replies = jdbcTemplate.queryForList(REPLY_SQL);

        Map<Long, List<Map<String, Object>>> repliesByArticle = replies.stream()
                .collect(Collectors.groupingBy(
                        row -> toLong(row.get("articleId")),
                        LinkedHashMap::new,
                        Collectors.toList()));

        List<Document> documents = new ArrayList<>(articles.size());
        for (Map<String, Object> article : articles) {
            long articleId = toLong(article.get("articleId"));
            String title = toText(article.get("title"));
            String boardName = toText(article.get("boardName"));
            String authorName = toText(article.get("authorName"));
            String content = toText(article.get("content"));

            StringBuilder text = new StringBuilder();
            text.append("帖子标题：").append(title).append('\n');
            text.append("所属版块：").append(boardName).append('\n');
            text.append("作者：").append(authorName).append('\n');
            text.append("发布时间：").append(formatTime(article.get("createTime"))).append('\n');
            text.append("浏览量：").append(toText(article.get("visitCount")))
                    .append("，点赞数：").append(toText(article.get("likeCount")))
                    .append("，回复数：").append(toText(article.get("replyCount"))).append('\n');
            text.append("帖子正文：").append('\n').append(content);

            List<Map<String, Object>> articleReplies =
                    repliesByArticle.getOrDefault(articleId, List.of());
            if (!articleReplies.isEmpty()) {
                text.append('\n').append("帖子回复：").append('\n');
                for (Map<String, Object> reply : articleReplies) {
                    text.append("- ").append(toText(reply.get("authorName")))
                            .append("（").append(formatTime(reply.get("createTime"))).append("）：")
                            .append(toText(reply.get("content"))).append('\n');
                }
            }

            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("articleId", String.valueOf(articleId));
            metadata.put("title", title);
            metadata.put("boardName", boardName);
            metadata.put("authorName", authorName);
            metadata.put("url", "/details.html?id=" + articleId);
            metadata.put("type", "article");

            documents.add(Document.builder()
                    .id("article-" + articleId)
                    .text(text.toString())
                    .metadata(metadata)
                    .build());
        }

        return new LoadResult(documents, articles.size(), replies.size());
    }

    private static long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : Long.parseLong(String.valueOf(value));
    }

    private static String toText(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static String formatTime(Object value) {
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime().format(TIME_FORMATTER);
        }
        return value == null ? "" : String.valueOf(value);
    }

    /** 加载结果：文档 + 统计信息 */
    public record LoadResult(List<Document> documents, int articleCount, int replyCount) {
    }
}
