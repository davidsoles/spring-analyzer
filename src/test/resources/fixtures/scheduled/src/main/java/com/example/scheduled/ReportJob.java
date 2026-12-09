package com.example.scheduled;

import java.util.concurrent.TimeUnit;
import org.springframework.scheduling.annotation.Scheduled;

public class ReportJob {

    @Scheduled(fixedRate = 5000, initialDelay = 1000, timeUnit = TimeUnit.MILLISECONDS)
    public void generate() {
    }

    @Scheduled(fixedDelayString = SchedulingConstants.DELAY)
    public void refresh() {
    }
}
