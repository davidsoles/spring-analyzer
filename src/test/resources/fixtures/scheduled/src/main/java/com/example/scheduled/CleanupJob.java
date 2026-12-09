package com.example.scheduled;

import org.springframework.scheduling.annotation.Scheduled;

public class CleanupJob {

    @Scheduled(cron = SchedulingConstants.NIGHTLY_CRON, zone = "Europe/Madrid")
    public void cleanup() {
    }
}
