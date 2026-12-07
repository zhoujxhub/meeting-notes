package com.example.meeting.dto;

import com.example.meeting.entity.Meeting;

import java.time.LocalDateTime;

public class MeetingStatus {
    private Long id;
    private String title;
    /** processing / done / failed */
    private String status;
    private Integer durationSec;
    private LocalDateTime createdAt;

    public MeetingStatus() {}
    public MeetingStatus(Long id, String title, String status, Integer durationSec, LocalDateTime createdAt) {
        this.id = id; this.title = title; this.status = status;
        this.durationSec = durationSec; this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getStatus() { return status; }
    public Integer getDurationSec() { return durationSec; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    public static MeetingStatus fromEntity(Meeting m) {
        return new MeetingStatus(m.getId(), m.getTitle(), m.getStatus(), m.getDurationSec(), m.getCreatedAt());
    }
}
