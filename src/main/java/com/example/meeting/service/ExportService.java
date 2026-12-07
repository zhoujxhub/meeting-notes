package com.example.meeting.service;

import com.example.meeting.dto.MeetingSummary;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@Service
public class ExportService {

    private final ObjectMapper objectMapper;

    public ExportService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String toMarkdown(MeetingSummary summary, String title) {
        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(title != null ? title : "会议纪要").append("\n\n");

        if (summary.getSummary() != null && !summary.getSummary().isBlank()) {
            sb.append("## 📌 一句话总结\n").append(summary.getSummary()).append("\n\n");
        }
        List<String> kp = summary.getKeyPoints();
        if (kp != null && !kp.isEmpty()) {
            sb.append("## 🔑 关键要点\n");
            for (String k : kp) sb.append("- ").append(k).append("\n");
            sb.append("\n");
        }
        var todos = summary.getTodos();
        if (todos != null && !todos.isEmpty()) {
            sb.append("## ✅ 待办事项\n");
            sb.append("| 待办 | 负责人 | 截止日期 |\n|---|---|---|\n");
            for (var t : todos) {
                String dl = t.getDeadline() != null ? t.getDeadline() : "-";
                String owner = t.getOwner() != null ? t.getOwner() : "-";
                sb.append("| ").append(t.getTask()).append(" | ").append(owner).append(" | ").append(dl).append(" |\n");
            }
            sb.append("\n");
        }
        List<String> decs = summary.getDecisions();
        if (decs != null && !decs.isEmpty()) {
            sb.append("## 🎯 已达成决策\n");
            for (String d : decs) sb.append("- ").append(d).append("\n");
        }
        return sb.toString();
    }

    public String toJson(MeetingSummary summary) {
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(summary);
        } catch (JsonProcessingException e) {
            return "{}";
        }
    }

    public Path writeMarkdown(MeetingSummary summary, String title, String directory) throws IOException {
        String md = toMarkdown(summary, title);
        String safeTitle = (title != null ? title : "meeting").replaceAll("[^a-zA-Z0-9\u4e00-\u9fa5_-]", "_");
        Path file = Path.of(directory, safeTitle + ".md");
        Files.createDirectories(file.getParent());
        Files.writeString(file, md, StandardCharsets.UTF_8);
        return file;
    }
}
