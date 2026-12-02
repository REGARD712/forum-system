package com.me.forum.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

import javax.servlet.http.HttpServletRequest;

/**
 * @ClassName: AiProxyController
 * @Description: 将论坛的 /ai/api/** 请求转发到独立的 AI 服务（forum-ai）。
 *               这样聊天页面与论坛同源，仍然受论坛登录拦截器保护。
 */
@Slf4j
@RestController
@RequestMapping("/ai/api")
public class AiProxyController {

    /** AI 服务地址，默认 http://127.0.0.1:8081 */
    @Value("${me-forum.ai.base-url:http://127.0.0.1:8081}")
    private String aiBaseUrl;

    private final RestTemplate restTemplate;

    public AiProxyController() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        // 大模型生成可能较慢，读超时设置得长一些
        factory.setReadTimeout(180000);
        this.restTemplate = new RestTemplate(factory);
    }

    @RequestMapping(value = "/**", method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<String> proxy(HttpServletRequest request,
                                        @RequestBody(required = false) String body) {
        // /ai/api/chat -> http://127.0.0.1:8081/api/chat
        String target = aiBaseUrl + request.getRequestURI().substring("/ai".length());
        if (request.getQueryString() != null) {
            target = target + "?" + request.getQueryString();
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<String> entity = new HttpEntity<>(body, headers);

        try {
            ResponseEntity<String> response = restTemplate.exchange(
                    target, HttpMethod.valueOf(request.getMethod()), entity, String.class);
            return ResponseEntity.status(response.getStatusCode())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(response.getBody());
        } catch (HttpStatusCodeException e) {
            return ResponseEntity.status(e.getRawStatusCode())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(e.getResponseBodyAsString());
        } catch (Exception e) {
            log.error("调用 AI 服务失败, target: {}", target, e);
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"error\":\"AI 服务不可用，请确认 forum-ai 已启动（默认端口 8081）\"}");
        }
    }
}
