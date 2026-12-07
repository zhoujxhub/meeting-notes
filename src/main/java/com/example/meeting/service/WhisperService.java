package com.example.meeting.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.io.File;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

@Service
public class WhisperService {
    private static final Logger log = LoggerFactory.getLogger(WhisperService.class);

    @Value("${whisper.api-key:}")
    private String apiKey;

    @Value("${whisper.api-url:https://api.openai.com/v1/audio/transcriptions}")
    private String apiUrl;

    @Value("${whisper.model:whisper-1}")
    private String model;

    private final RestTemplate restTemplate;

    public WhisperService(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    /** 转写音频文件，返回纯文本 */
    public String transcribe(File audioFile) {
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("Whisper API Key 未配置，返回模拟文本（MVP 开发模式）");
            return mockTranscript();
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.set("Authorization", "Bearer " + apiKey);

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("model", model);
        body.add("file", new FileSystemResource(audioFile));
        body.add("language", "zh");
        body.add("response_format", "json");

        HttpEntity<MultiValueMap<String, Object>> request = new HttpEntity<>(body, headers);

        log.info("Whisper 转写开始: {}", audioFile.getName());
        Instant start = Instant.now();

        ResponseEntity<Map> response = restTemplate.postForEntity(apiUrl, request, Map.class);

        long elapsed = Duration.between(start, Instant.now()).toMillis();
        log.info("Whisper 转写完成，耗时 {}ms，状态 {}", elapsed, response.getStatusCode());

        if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
            Object text = response.getBody().get("text");
            return text != null ? text.toString() : "";
        }
        throw new RuntimeException("Whisper API 调用失败: " + response.getStatusCode());
    }

    /** MVP 开发时没配 API Key 的兜底 */
    private String mockTranscript() {
        return "大家好，今天我们讨论一下 Q4 的 AI 导购项目进展。\n" +
                "首先说一下上周 RAG 命中率从 61% 提升到了 84%，主要是改了 RRF 的 k 值。\n" +
                "然后是待办事项：张三你负责这周把评测集 v1.2 上线，周五之前搞定。\n" +
                "李四，竞品对比的报告周一输出。\n" +
                "关于技术选型，我们决定继续用 Redis Stack 的 RediSearch，不上 Milvus，" +
                "因为现在 chunk 量才几万，没必要。\n" +
                "最后定一下下次评审是下周三下午 3 点。";
    }
}
