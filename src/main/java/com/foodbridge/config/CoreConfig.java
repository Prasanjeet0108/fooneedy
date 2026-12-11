package com.foodbridge.config;

import com.foodbridge.matching.GreedyEdfStrategy;
import com.foodbridge.matching.MinCostFlowStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class CoreConfig {

    /** Injected everywhere "now" is needed, so tests can control time. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    GreedyEdfStrategy greedyEdfStrategy() {
        return new GreedyEdfStrategy();
    }

    @Bean
    MinCostFlowStrategy minCostFlowStrategy() {
        return new MinCostFlowStrategy();
    }
}
