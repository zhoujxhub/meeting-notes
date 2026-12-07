package com.example.meeting.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "meeting")
public class Meeting {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String title;
    private String audioPath;
    private Integer durationSec;
    /** processing / done / failed */
    private String status;
    @Column(columnDefinition = "TEXT")
    private String transcript;
    @Column(columnDefinition = "TEXT")
    private String summaryJson;
    @Column(columnDefinition = "TEXT")
    private String errorMsg;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @PrePersist void prePersist() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
        if (status == null) status = "processing";
    }
    @PreUpdate void preUpdate() { updatedAt = LocalDateTime.now(); }

    // ===== Getters & Setters =====
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getAudioPath() { return audioPath; }
    public void setAudioPath(String audioPath) { this.audioPath = audioPath; }
    public Integer getDurationSec() { return durationSec; }
    public void setDurationSec(Integer durationSec) { this.durationSec = durationSec; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getTranscript() { return transcript; }
    public void setTranscript(String transcript) { this.transcript = transcript; }
    public String getSummaryJson() { return summaryJson; }
    public void setSummaryJson(String summaryJson) { this.summaryJson = summaryJson; }
    public String getErrorMsg() { return errorMsg; }
    public void setErrorMsg(String errorMsg) { this.errorMsg = errorMsg; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

    // ===== Builder =====
    public static Builder builder() { return new Builder(); }
    public static class Builder {
        private Meeting m = new Meeting();
        public Builder title(String v) { m.title = v; return this; }
        public Builder audioPath(String v) { m.audioPath = v; return this; }
        public Builder durationSec(Integer v) { m.durationSec = v; return this; }
        public Builder status(String v) { m.status = v; return this; }
        public Builder transcript(String v) { m.transcript = v; return this; }
        public Builder summaryJson(String v) { m.summaryJson = v; return this; }
        public Builder errorMsg(String v) { m.errorMsg = v; return this; }
        public Meeting build() { return m; }
    }
}
