package com.foodbridge.config;

import com.foodbridge.notification.LoggingNotifier;
import com.foodbridge.notification.Notifier;
import com.foodbridge.storage.LocalPhotoStorage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

import java.nio.file.Path;
import java.time.Clock;

/** Offline stand-ins for S3 and SNS, active unless {@code foodbridge.aws.enabled=true}. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "foodbridge.aws", name = "enabled", havingValue = "false", matchIfMissing = true)
public class LocalInfraConfig {

    @Bean
    LocalPhotoStorage localPhotoStorage(FoodBridgeProperties props, Clock clock) {
        String dir = StringUtils.hasText(props.localPhotoDir())
                ? props.localPhotoDir()
                : Path.of(System.getProperty("java.io.tmpdir"), "foodbridge-photos").toString();
        return new LocalPhotoStorage(Path.of(dir), clock, props.aws().presignTtl());
    }

    @Bean
    Notifier loggingNotifier() {
        return new LoggingNotifier();
    }
}
