package com.waypoint.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.web.util.UriUtils;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Normalizes postgres:// / postgresql:// URIs (such as Northflank addon POSTGRES_URI or DATABASE_URL)
 * into a standard jdbc:postgresql:// URL with separate username and password properties.
 */
public class PostgresUrlEnvironmentPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String rawUrl = firstNonBlank(
                environment.getProperty("DATABASE_URL"),
                environment.getProperty("POSTGRES_URI")
        );
        if (rawUrl == null || (!rawUrl.startsWith("postgres://") && !rawUrl.startsWith("postgresql://"))) {
            return;
        }

        URI uri = URI.create(rawUrl);
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            return;
        }

        StringBuilder jdbcUrl = new StringBuilder("jdbc:postgresql://").append(uri.getHost());
        if (uri.getPort() > 0) {
            jdbcUrl.append(':').append(uri.getPort());
        }
        String path = uri.getPath();
        jdbcUrl.append(path == null || path.isEmpty() ? "/" : path);
        if (uri.getRawQuery() != null && !uri.getRawQuery().isBlank()) {
            jdbcUrl.append('?').append(uri.getRawQuery());
        }

        Map<String, Object> overrides = new HashMap<>();
        String normalized = jdbcUrl.toString();
        overrides.put("DATABASE_URL", normalized);
        overrides.put("spring.datasource.url", normalized);

        String rawUserInfo = uri.getRawUserInfo();
        if (rawUserInfo != null && !rawUserInfo.isEmpty()) {
            int colon = rawUserInfo.indexOf(':');
            String user = colon >= 0 ? rawUserInfo.substring(0, colon) : rawUserInfo;
            String decodedUser = UriUtils.decode(user, StandardCharsets.UTF_8);
            if (!decodedUser.isEmpty() && isBlank(environment.getProperty("DATABASE_USERNAME"))) {
                overrides.put("DATABASE_USERNAME", decodedUser);
                overrides.put("spring.datasource.username", decodedUser);
            }
            if (colon >= 0) {
                String decodedPass = UriUtils.decode(rawUserInfo.substring(colon + 1), StandardCharsets.UTF_8);
                if (isBlank(environment.getProperty("DATABASE_PASSWORD"))) {
                    overrides.put("DATABASE_PASSWORD", decodedPass);
                    overrides.put("spring.datasource.password", decodedPass);
                }
            }
        }

        environment.getPropertySources().addFirst(new MapPropertySource("postgresUrlNormalization", overrides));
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (!isBlank(v)) {
                return v.trim();
            }
        }
        return null;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
