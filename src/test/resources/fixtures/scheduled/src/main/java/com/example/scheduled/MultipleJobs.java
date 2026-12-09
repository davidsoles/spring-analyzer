package com.example.scheduled;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.annotation.Schedules;

public class MultipleJobs {

    @Schedules({
            @Scheduled(cron = "0 */5 * * * *"),
            @Scheduled(fixedDelay = 60000)
    })
    public void run() {
    }
}
