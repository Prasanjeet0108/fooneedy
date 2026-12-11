package com.foodbridge.config;

import com.foodbridge.notification.AllocationNotice;
import com.foodbridge.notification.SnsNotifier;
import com.foodbridge.storage.PhotoStorage;
import com.foodbridge.storage.S3PhotoStorage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.PublishRequest;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** The AWS adapters, tested without an AWS account (presigning is offline; SNS is mocked). */
class AwsAdaptersTest {

    @Test
    void s3PresignedUrlsAreSignedForTheRightBucketKeyAndLifetime() {
        try (S3Presigner presigner = S3Presigner.builder()
                .region(Region.AP_SOUTH_1)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("AKIDEXAMPLE", "secret")))
                .build()) {
            S3PhotoStorage storage = new S3PhotoStorage(presigner, "foodbridge-photos", Duration.ofMinutes(15));

            PhotoStorage.PresignedUpload upload = storage.createUpload("listings/7/photo.jpg", "image/jpeg");

            assertThat(upload.method()).isEqualTo("PUT");
            assertThat(upload.url())
                    .startsWith("https://foodbridge-photos.s3.ap-south-1.amazonaws.com/listings/7/photo.jpg?")
                    .contains("X-Amz-Expires=900", "X-Amz-Signature=", "content-type");
            assertThat(upload.expiresAt()).isBetween(Instant.now().plusSeconds(800), Instant.now().plusSeconds(1000));
            assertThat(storage.viewUrl("listings/7/photo.jpg")).contains("X-Amz-Signature=");
        }
    }

    @Test
    void snsMessagesCarryARecipientIdForSubscriptionFilters() {
        SnsClient sns = mock(SnsClient.class);
        SnsNotifier notifier = new SnsNotifier(sns, "arn:aws:sns:ap-south-1:123456789012:foodbridge");

        notifier.allocationCreated(new AllocationNotice(11, 42, "Hope Night Shelter", 5, "Veg biryani",
                "Spice Route Kitchen", 12.97, 77.64, 25, 31, Instant.parse("2026-01-15T18:00:00Z")));

        ArgumentCaptor<PublishRequest> captor = ArgumentCaptor.forClass(PublishRequest.class);
        verify(sns).publish(captor.capture());
        PublishRequest request = captor.getValue();
        assertThat(request.topicArn()).endsWith(":foodbridge");
        assertThat(request.subject()).hasSizeLessThanOrEqualTo(100).contains("25 meals");
        assertThat(request.message()).contains("Veg biryani", "Spice Route Kitchen", "maps.google.com");
        assertThat(request.messageAttributes().get("recipientId").dataType()).isEqualTo("Number");
        assertThat(request.messageAttributes().get("recipientId").stringValue()).isEqualTo("42");
        assertThat(request.messageAttributes().get("eventType").stringValue()).isEqualTo("ALLOCATION_CREATED");
    }

    @Test
    void readsTheRdsSecretFormatWrittenBySecretsManager() {
        var secret = SecretsManagerDataSourceConfig.DbSecret.parse("""
                {"username":"foodbridge","password":"p@ss","engine":"postgres",
                 "host":"foodbridge.abc123.ap-south-1.rds.amazonaws.com","port":5432,"dbname":"foodbridge"}""");

        assertThat(secret.username()).isEqualTo("foodbridge");
        assertThat(secret.password()).isEqualTo("p@ss");
        assertThat(secret.host()).endsWith(".rds.amazonaws.com");
        assertThat(secret.port()).isEqualTo("5432");
        assertThat(secret.dbname()).isEqualTo("foodbridge");
    }
}
