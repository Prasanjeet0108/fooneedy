package com.foodbridge.notification;

import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.MessageAttributeValue;
import software.amazon.awssdk.services.sns.model.PublishRequest;

import java.util.Map;

/**
 * Publishes every allocation to one SNS topic. Message attributes let each subscriber filter:
 * an NGO's email/SMS subscription uses the filter policy {@code {"recipientId": [{"numeric": ["=", 42]}]}} to receive
 * only its own allocations, while an ops mailbox or a Lambda can subscribe to everything.
 */
public class SnsNotifier implements Notifier {

    private final SnsClient sns;
    private final String topicArn;

    public SnsNotifier(SnsClient sns, String topicArn) {
        this.sns = sns;
        this.topicArn = topicArn;
    }

    @Override
    public void allocationCreated(AllocationNotice notice) {
        String subject = notice.subject();
        PublishRequest request = PublishRequest.builder()
                .topicArn(topicArn)
                .subject(subject.length() > 100 ? subject.substring(0, 100) : subject)  // SNS limit
                .message(notice.body())
                .messageAttributes(Map.of(
                        "eventType", stringAttribute("ALLOCATION_CREATED"),
                        "recipientId", numberAttribute(notice.recipientId()),
                        "meals", numberAttribute(notice.meals())))
                .build();
        sns.publish(request);
    }

    private static MessageAttributeValue stringAttribute(String value) {
        return MessageAttributeValue.builder().dataType("String").stringValue(value).build();
    }

    private static MessageAttributeValue numberAttribute(long value) {
        return MessageAttributeValue.builder().dataType("Number").stringValue(Long.toString(value)).build();
    }
}
