package com.foodbridge.config;

import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

/**
 * Builds the DataSource from an AWS Secrets Manager secret instead of plain-text passwords.
 *
 * <p>Active when {@code foodbridge.aws.db-secret-id} is set. The secret created by
 * infra/foodbridge-stack.yml is attached to the RDS instance, so it contains
 * {@code host, port, dbname, username, password}; the JDBC URL is built from it.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "foodbridge.aws", name = "db-secret-id")
public class SecretsManagerDataSourceConfig {

    private static final Logger log = LoggerFactory.getLogger(SecretsManagerDataSourceConfig.class);

    @Bean
    HikariDataSource dataSource(FoodBridgeProperties props, Environment env) {
        String secretId = props.aws().dbSecretId();
        var builder = SecretsManagerClient.builder();
        if (StringUtils.hasText(props.aws().region())) {
            builder.region(Region.of(props.aws().region()));
        }
        String secretJson;
        try (SecretsManagerClient client = builder.build()) {
            secretJson = client.getSecretValue(request -> request.secretId(secretId)).secretString();
        }
        DbSecret secret = DbSecret.parse(secretJson);

        String jdbcUrl = secret.host() != null
                ? "jdbc:postgresql://%s:%s/%s".formatted(secret.host(), secret.port(), secret.dbname())
                : env.getRequiredProperty("spring.datasource.url");

        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setPoolName("foodbridge-rds");
        dataSource.setJdbcUrl(jdbcUrl);
        dataSource.setUsername(secret.username());
        dataSource.setPassword(secret.password());
        dataSource.setMaximumPoolSize(env.getProperty("spring.datasource.hikari.maximum-pool-size", Integer.class, 10));
        log.info("Using database credentials from Secrets Manager secret '{}' ({})", secretId, secret.host());
        return dataSource;
    }

    record DbSecret(String username, String password, String host, String port, String dbname) {

        @SuppressWarnings("unchecked")
        static DbSecret parse(String json) {
            Map<String, Object> map = JsonMapper.builder().build().readValue(json, Map.class);
            Object port = map.getOrDefault("port", 5432);
            Object dbname = map.getOrDefault("dbname", "foodbridge");
            return new DbSecret(
                    (String) map.get("username"),
                    (String) map.get("password"),
                    (String) map.get("host"),
                    String.valueOf(port),
                    String.valueOf(dbname));
        }
    }
}
