package com.foodbridge.config;

import com.foodbridge.matching.MatchingRules;
import com.foodbridge.matching.StrategyType;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.time.ZoneId;

/** All {@code foodbridge.*} settings, bound from application.yml / environment variables. */
@ConfigurationProperties(prefix = "foodbridge")
public record FoodBridgeProperties(
        @DefaultValue("UTC") ZoneId zone,
        String localPhotoDir,
        @DefaultValue Matching matching,
        @DefaultValue Aws aws,
        @DefaultValue Impact impact) {

    public record Matching(
            @DefaultValue("false") boolean schedulerEnabled,
            @DefaultValue("PT5M") Duration interval,
            @DefaultValue("MIN_COST_FLOW") StrategyType defaultStrategy,
            @DefaultValue("20") double averageSpeedKmph,
            @DefaultValue("15") int handlingMinutes,
            @DefaultValue("30") int safetyMarginMinutes,
            @DefaultValue("15") double maxRadiusKm,
            @DefaultValue("20") double urgencyMetersPerMinute,
            @DefaultValue("PT2M") Duration lockLease) {

        public MatchingRules toRules() {
            return new MatchingRules(averageSpeedKmph, handlingMinutes, safetyMarginMinutes,
                    maxRadiusKm, urgencyMetersPerMinute);
        }
    }

    /**
     * @param enabled     use real AWS services (S3, SNS) instead of local stand-ins
     * @param region      AWS region; empty = SDK default provider chain
     * @param photoBucket S3 bucket for food photos
     * @param topicArn    SNS topic that receives allocation events
     * @param dbSecretId  Secrets Manager secret (ARN or name) holding RDS credentials
     * @param presignTtl  lifetime of S3 presigned URLs
     */
    public record Aws(
            @DefaultValue("false") boolean enabled,
            String region,
            String photoBucket,
            String topicArn,
            String dbSecretId,
            @DefaultValue("PT15M") Duration presignTtl) {
    }

    /**
     * Environmental impact assumptions.
     *
     * @param kgFoodPerMeal   average weight of one cooked meal
     * @param kgCo2ePerKgFood greenhouse gas avoided per kg of food not wasted
     */
    public record Impact(
            @DefaultValue("0.4") double kgFoodPerMeal,
            @DefaultValue("2.5") double kgCo2ePerKgFood) {
    }
}
