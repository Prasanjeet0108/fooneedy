package com.foodbridge.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LoggingNotifier implements Notifier {

    private static final Logger log = LoggerFactory.getLogger(LoggingNotifier.class);

    @Override
    public void allocationCreated(AllocationNotice notice) {
        log.info("[notification] {}", notice.subject());
    }
}
