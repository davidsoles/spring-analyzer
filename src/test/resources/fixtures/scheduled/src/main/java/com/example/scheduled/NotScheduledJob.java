package com.example.scheduled;

import org.springframework.scheduling.annotation.Scheduled;

public class NotScheduledJob {

    @Scheduled(fixedRate = 1000)
    private void hidden() {
    }

    @Scheduled(fixedRate = 1000)
    public static void staticJob() {
    }

    public void plain() {
    }
}
