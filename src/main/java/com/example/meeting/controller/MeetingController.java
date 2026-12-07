package com.example.meeting.controller;

import com.example.meeting.dto.MeetingStatus;
import com.example.meeting.dto.MeetingSummary;
import com.example.meeting.entity.Meeting;
import com.example.meeting.repository.MeetingRepository;
import com.example.meeting.service.ExportService;
import com.example.meeting.service.SummaryService;
import com.example.meeting.service.WhisperService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Async;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/meeting")
public class MeetingController {
    private static final Logger log = LoggerFactory.getLogger(MeetingController.class);

    @Value("${app.upload-dir:./uploads}")
    private String uploadDir;

    private final MeetingRepository repository;
    private final WhisperService whisperService;
    private final SummaryService summaryService;
    private final ExportService exportService;
    private final ObjectMapper objectMapper;

    public MeetingController(MeetingRepository repository,
                             WhisperService whisperService,
                             SummaryService summaryService,
                             ExportService exportService,
                             ObjectMapper objectMapper) {
        this.repository = repository;
        this.whisperService = whisperService;
        this.summaryService = summaryService;
        this.exportService = exportService;
        this.objectMapper = objectMapper;
    }

    /** 上传音频，立即返回 meetingId，后台异步处理 */
    @PostMapping("/upload")
    public Map<String, Object> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "title", required = false) String title) throws IOException {

        Files.createDirectories(Path.of(uploadDir));
        String originalName = file.getOriginalFilename();
        String safeName = System.currentTimeMillis() + "_" + (originalName != null ? originalName : "audio.mp3");
        File saved = new File(uploadDir, safeName);
        file.transferTo(saved);

        Meeting meeting = Meeting.builder()
                .title(title != null ? title : originalName)
                .audioPath(saved.getAbsolutePath())
                .build();
        meeting = repository.save(meeting);

        log.info("会议 {} 已保存，开始异步处理", meeting.getId());
        processAsync(meeting.getId());

        Map<String, Object> result = new HashMap<>();
        result.put("meetingId", meeting.getId());
        result.put("status", "processing");
        result.put("message", "已上传，后台处理中");
        return result;
    }

    @GetMapping("/{id}")
    public MeetingStatus getStatus(@PathVariable Long id) {
        Meeting m = repository.findById(id).orElseThrow();
        return MeetingStatus.fromEntity(m);
    }

    @GetMapping
    public List<MeetingStatus> list() {
        return repository.findAll().stream().map(MeetingStatus::fromEntity).toList();
    }

    @GetMapping("/{id}/transcript")
    public Map<String, Object> getTranscript(@PathVariable Long id) {
        Meeting m = repository.findById(id).orElseThrow();
        Map<String, Object> result = new HashMap<>();
        result.put("id", m.getId());
        result.put("status", m.getStatus());
        result.put("transcript", m.getTranscript() != null ? m.getTranscript() : "");
        result.put("hasTranscript", m.getTranscript() != null && !m.getTranscript().isBlank());
        return result;
    }

    @GetMapping("/{id}/summary")
    public ResponseEntity<?> getSummary(@PathVariable Long id) {
        Meeting m = repository.findById(id).orElseThrow();
        if (!"done".equals(m.getStatus())) {
            Map<String, Object> result = new HashMap<>();
            result.put("status", m.getStatus());
            result.put("message", "纪要尚未生成，当前状态: " + m.getStatus());
            return ResponseEntity.ok(result);
        }
        try {
            MeetingSummary summary = objectMapper.readValue(m.getSummaryJson(), MeetingSummary.class);
            Map<String, Object> result = new HashMap<>();
            result.put("id", m.getId());
            result.put("title", m.getTitle());
            result.put("summary", summary);
            return ResponseEntity.ok(result);
        } catch (JsonProcessingException e) {
            Map<String, Object> err = new HashMap<>();
            err.put("error", "summary 解析失败");
            return ResponseEntity.internalServerError().body(err);
        }
    }

    /** 导出 Markdown */
    @GetMapping("/{id}/export.md")
    public ResponseEntity<byte[]> exportMd(@PathVariable Long id) throws JsonProcessingException {
        Meeting m = repository.findById(id).orElseThrow();
        if (!"done".equals(m.getStatus())) {
            return ResponseEntity.status(400).body(("会议未完成处理").getBytes());
        }
        MeetingSummary summary = objectMapper.readValue(m.getSummaryJson(), MeetingSummary.class);
        String md = exportService.toMarkdown(summary, m.getTitle());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "markdown"));
        String safeTitle = (m.getTitle() != null ? m.getTitle() : "meeting").replaceAll("[^a-zA-Z0-9_-]", "_");
        headers.setContentDispositionFormData("attachment", safeTitle + ".md");
        return new ResponseEntity<>(md.getBytes(), headers, 200);
    }

    /** 手动触发重新处理（失败后重试） */
    @PostMapping("/{id}/reprocess")
    public Map<String, Object> reprocess(@PathVariable Long id) {
        Meeting m = repository.findById(id).orElseThrow();
        m.setStatus("processing");
        m.setErrorMsg(null);
        repository.save(m);
        processAsync(id);
        Map<String, Object> result = new HashMap<>();
        result.put("meetingId", id);
        result.put("status", "processing");
        return result;
    }

    @Async("taskExecutor")
    void processAsync(Long meetingId) {
        try {
            Meeting meeting = repository.findById(meetingId).orElseThrow();
            log.info("开始处理会议 {}", meetingId);

            File audio = new File(meeting.getAudioPath());
            String transcript = whisperService.transcribe(audio);
            meeting.setTranscript(transcript);

            MeetingSummary summary = summaryService.summarize(transcript);
            meeting.setSummaryJson(objectMapper.writeValueAsString(summary));

            meeting.setStatus("done");
            repository.save(meeting);
            log.info("会议 {} 处理完成", meetingId);

        } catch (Exception e) {
            log.error("会议 {} 处理失败: {}", meetingId, e.getMessage(), e);
            Meeting meeting = repository.findById(meetingId).orElseThrow();
            meeting.setStatus("failed");
            meeting.setErrorMsg(e.getMessage());
            repository.save(meeting);
        }
    }
}
