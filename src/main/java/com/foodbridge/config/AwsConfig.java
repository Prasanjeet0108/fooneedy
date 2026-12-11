package com.foodbridge.config;

import com.foodbridge.notification.Notifier;
import com.foodbridge.notification.SnsNotifier;
import com.foodbridge.storage.PhotoStorage;
import com.foodbridge.storage.S3PhotoStorage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.sns.SnsClient;

/**
 * Real AWS integrations, active when {@code foodbridge.aws.enabled=true}.
 * Credentials come from the SDK default chain: on Elastic Beanstalk / EC2 that is the
 * instance profile role created by infra/foodbridge-stack.yml, so no keys are stored anywhere.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "foodbridge.aws", name = "enabled", havingValue = "true")
public class AwsConfig {

    @Bean
    S3Presigner s3Presigner(FoodBridgeProperties props) {
        S3Presigner.Builder builder = S3Presigner.builder();
        if (StringUtils.hasText(props.aws().region())) {
            builder.region(Region.of(props.aws().region()));
        }
        return builder.build();
    }

    @Bean
    SnsClient snsClient(FoodBridgeProperties props) {
        var builder = SnsClient.builder();
        if (StringUtils.hasText(props.aws().region())) {
            builder.region(Region.of(props.aws().region()));
        }
        return builder.build();
    }

    @Bean
    PhotoStorage s3PhotoStorage(S3Presigner presigner, FoodBridgeProperties props) {
        return new S3PhotoStorage(presigner, required(props.aws().photoBucket(), "foodbridge.aws.photo-bucket"),
                props.aws().presignTtl());
    }

    @Bean
    Notifier snsNotifier(SnsClient sns, FoodBridgeProperties props) {
        return new SnsNotifier(sns, required(props.aws().topicArn(), "foodbridge.aws.topic-arn"));
    }

    private static String required(String value, String property) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalStateException(property + " must be set when foodbridge.aws.enabled=true");
        }
        return value;
    }
}
