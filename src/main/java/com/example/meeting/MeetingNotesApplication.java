package com.example.meeting;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@EnableAsync
@SpringBootApplication
public class MeetingNotesApplication {
    public static void main(String[] args) {
        SpringApplication.run(MeetingNotesApplication.class, args);
    }
}
