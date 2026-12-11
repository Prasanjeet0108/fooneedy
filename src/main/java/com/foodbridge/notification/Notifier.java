package com.foodbridge.notification;

/** Tells recipients about new allocations. Production: Amazon SNS. Local: application log. */
public interface Notifier {

    void allocationCreated(AllocationNotice notice);
}
