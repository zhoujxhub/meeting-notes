package com.example.meeting.service;

import com.example.meeting.dto.MeetingSummary;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 调用 DeepSeek 生成结构化会议纪要
 * 三层 Prompt：主摘要 → 兜底待办提取 → JSON 容错正则解析
 */
@Service
public class SummaryService {
    private static final Logger log = LoggerFactory.getLogger(SummaryService.class);

    @Value("${deepseek.api-key:}")
    private String apiKey;

    @Value("${deepseek.api-url:https://api.deepseek.com/v1/chat/completions}")
    private String apiUrl;

    @Value("${deepseek.model:deepseek-chat}")
    private String model;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public SummaryService(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    public MeetingSummary summarize(String transcript) {
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("DeepSeek API Key 未配置，返回模拟摘要（MVP 开发模式）");
            return mockSummary();
        }

        try {
            String jsonStr = callLlm(buildMainPrompt(transcript));
            MeetingSummary summary = parseSummaryJson(jsonStr);

            if (summary.getTodos() == null || summary.getTodos().isEmpty()) {
                log.info("主摘要未提取到待办，调用兜底 prompt");
                String todoJson = callLlm(buildTodoFallbackPrompt(transcript));
                summary.setTodos(parseTodosOnly(todoJson));
            }
            return summary;
        } catch (Exception e) {
            log.error("DeepSeek API 调用失败: {}，回退 mock 摘要", e.getMessage());
            return mockSummary();
        }
    }

    private String callLlm(String userPrompt) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Authorization", "Bearer " + apiKey);

        Map<String, Object> message = new HashMap<>();
        message.put("role", "user");
        message.put("content", userPrompt);

        Map<String, Object> responseFormat = new HashMap<>();
        responseFormat.put("type", "json_object");

        Map<String, Object> body = new HashMap<>();
        body.put("model", model);
        body.put("messages", List.of(message));
        body.put("temperature", 0.3);
        body.put("response_format", responseFormat);

        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);
        ResponseEntity<Map> response = restTemplate.postForEntity(apiUrl, request, Map.class);

        if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
            Object choices = response.getBody().get("choices");
            if (choices instanceof List<?> list && !list.isEmpty()) {
                Object msg = ((Map<?, ?>) list.get(0)).get("message");
                if (msg instanceof Map<?, ?> m) {
                    Object content = m.get("content");
                    return content != null ? content.toString() : "{}";
                }
            }
        }
        throw new RuntimeException("LLM API 调用失败: " + response.getStatusCode());
    }

    private MeetingSummary parseSummaryJson(String raw) {
        String cleaned = extractJson(raw);
        try {
            return objectMapper.readValue(cleaned, MeetingSummary.class);
        } catch (JsonProcessingException e) {
            log.warn("JSON 解析失败，尝试宽松模式: {}", e.getMessage());
            return MeetingSummary.builder()
                    .summary(extractField(cleaned, "summary"))
                    .keyPoints(extractArrayField(cleaned, "keyPoints"))
                    .decisions(extractArrayField(cleaned, "decisions"))
                    .todos(new ArrayList<>())
                    .build();
        }
    }

    @SuppressWarnings("unchecked")
    private List<MeetingSummary.TodoItem> parseTodosOnly(String raw) {
        String cleaned = extractJson(raw);
        try {
            return objectMapper.readValue(
                    cleaned,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, MeetingSummary.TodoItem.class)
            );
        } catch (JsonProcessingException e) {
            log.warn("待办 JSON 解析失败: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    /** 从 LLM 输出中提取 JSON（去 markdown 包裹） */
    private String extractJson(String raw) {
        if (raw == null) return "{}";
        Pattern p = Pattern.compile("```(?:json)?\s*(.*?)\s*```", Pattern.DOTALL);
        Matcher m = p.matcher(raw);
        if (m.find()) return m.group(1).trim();
        int start = raw.indexOf('{');
        int end = raw.lastIndexOf('}');
        if (start >= 0 && end > start) return raw.substring(start, end + 1);
        return raw.trim();
    }

    private String extractField(String json, String field) {
        String regex = "\"" + field + "\"\\s*:\\s*\"([^\"]*)\"";
        Pattern p = Pattern.compile(regex);
        Matcher m = p.matcher(json);
        return m.find() ? m.group(1) : "";
    }

    private List<String> extractArrayField(String json, String field) {
        List<String> result = new ArrayList<>();
        String regex = "\"" + field + "\"\\s*:\\s*\\[(.*?)\\]";
        Pattern p = Pattern.compile(regex, Pattern.DOTALL);
        Matcher m = p.matcher(json);
        if (m.find()) {
            Pattern inner = Pattern.compile("\"([^\"]*)\"");
            Matcher im = inner.matcher(m.group(1));
            while (im.find()) result.add(im.group(1));
        }
        return result;
    }

    // ============ Prompt 模板 ============

    private String buildMainPrompt(String transcript) {
        String truncated = transcript.length() > 8000 ? transcript.substring(0, 8000) + "...(截断)" : transcript;
        return "你是一个会议纪要助理。请根据以下会议转写原文，生成结构化纪要。\n" +
                "严格输出 JSON 格式，不要任何解释文字。\n" +
                "JSON 结构：\n" +
                "{\n" +
                "  \"keyPoints\": [\"要点1\", \"要点2\"],\n" +
                "  \"todos\": [{\"task\": \"要做什么\", \"owner\": \"谁做\", \"deadline\": \"截止日期或null\"}],\n" +
                "  \"decisions\": [\"决策1\"],\n" +
                "  \"summary\": \"一句话总结，不超过50字\"\n" +
                "}\n" +
                "规则：\n" +
                "- keyPoints 3-8 条，每条不超过 30 字\n" +
                "- todos 要真实存在的待办，没有就返回空数组\n" +
                "- decisions 是已达成的决定，不是讨论\n" +
                "- deadline 没明确说就填 null\n\n" +
                "会议原文：\n" + truncated;
    }

    private String buildTodoFallbackPrompt(String transcript) {
        String truncated = transcript.length() > 4000 ? transcript.substring(0, 4000) + "...(截断)" : transcript;
        return "从以下会议原文中提取所有待办事项。\n" +
                "输出 JSON 数组：[{\"task\":\"...\",\"owner\":\"...\",\"deadline\":\"...或null\"}]\n" +
                "没有待办就输出 []\n\n" +
                "原文：\n" + truncated;
    }

    private MeetingSummary mockSummary() {
        return MeetingSummary.builder()
                .summary("Q4 AI 导购项目进展同步，定下评测集上线时间和竞品对比责任人")
                .keyPoints(List.of("RAG 命中率 61% 提升到 84%，改了 RRF k 值", "评测集 v1.2 本周上线", "继续用 Redis Stack，不上 Milvus"))
                .decisions(List.of("技术选型：继续用 RediSearch", "下次评审：下周三下午 3 点"))
                .todos(List.of(
                        new MeetingSummary.TodoItem("评测集 v1.2 上线", "张三", "2026-12-12"),
                        new MeetingSummary.TodoItem("竞品对比报告", "李四", "2026-12-09")))
                .build();
    }
}
