package com.example.scheduled;

import org.springframework.scheduling.annotation.Scheduled;

public abstract class AbstractBaseJob {

    @Scheduled(fixedRate = 1000)
    public void base() {
    }
}
