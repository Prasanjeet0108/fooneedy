package com.foodbridge.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Runs the matching engine every {@code foodbridge.matching.interval} (default 5 minutes). */
@Component
@ConditionalOnProperty(prefix = "foodbridge.matching", name = "scheduler-enabled", havingValue = "true")
public class MatchingScheduler {

    private static final Logger log = LoggerFactory.getLogger(MatchingScheduler.class);

    private final MatchingService matching;

    public MatchingScheduler(MatchingService matching) {
        this.matching = matching;
    }

    @Scheduled(fixedDelayString = "${foodbridge.matching.interval:PT5M}", initialDelayString = "PT20S")
    public void runMatching() {
        try {
            MatchingRunSummary summary = matching.run(null);
            log.debug("Scheduled matching: {} - {}", summary.status(), summary.message());
        } catch (RuntimeException e) {
            log.error("Scheduled matching run failed", e);
        }
    }
}
