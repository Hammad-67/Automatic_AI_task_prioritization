package com.waypoint;

import com.waypoint.config.PostgresUrlEnvironmentPostProcessor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class DeploymentReadinessTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void postgresUriInPostgresUriOrDatabaseUrlIsNormalizedToJdbc() {
        PostgresUrlEnvironmentPostProcessor processor = new PostgresUrlEnvironmentPostProcessor();

        MockEnvironment env1 = new MockEnvironment();
        env1.getPropertySources().addLast(new MapPropertySource("env", Map.of(
                "DATABASE_URL", "postgresql://wp_user:p%40ss%2B1@pg.internal:5432/waypoint_db?sslmode=require"
        )));
        processor.postProcessEnvironment(env1, new SpringApplication(WaypointApplication.class));

        assertEquals("jdbc:postgresql://pg.internal:5432/waypoint_db?sslmode=require", env1.getProperty("spring.datasource.url"));
        assertEquals("jdbc:postgresql://pg.internal:5432/waypoint_db?sslmode=require", env1.getProperty("DATABASE_URL"));
        assertEquals("wp_user", env1.getProperty("spring.datasource.username"));
        assertEquals("p@ss+1", env1.getProperty("spring.datasource.password"));

        MockEnvironment env2 = new MockEnvironment();
        env2.getPropertySources().addLast(new MapPropertySource("env", Map.of(
                "POSTGRES_URI", "postgres://addon_u:secret@addon-host/appdb",
                "DATABASE_USERNAME", "explicit_user"
        )));
        processor.postProcessEnvironment(env2, new SpringApplication(WaypointApplication.class));

        assertEquals("jdbc:postgresql://addon-host/appdb", env2.getProperty("spring.datasource.url"));
        assertEquals("explicit_user", env2.getProperty("DATABASE_USERNAME"));
        assertNull(env2.getProperty("spring.datasource.username"));
        assertEquals("secret", env2.getProperty("spring.datasource.password"));

        MockEnvironment env3 = new MockEnvironment();
        env3.getPropertySources().addLast(new MapPropertySource("env", Map.of(
                "DATABASE_URL", "jdbc:postgresql://localhost:5432/waypoint"
        )));
        processor.postProcessEnvironment(env3, new SpringApplication(WaypointApplication.class));
        assertNull(env3.getProperty("spring.datasource.url"));
    }

    @Test
    void healthAndDashboardRoutesWorkWithoutApiKeyWhileApiStaysProtected() throws Exception {
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"));

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/dashboard.html"));

        mockMvc.perform(get("/dashboard.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Waypoint")));

        mockMvc.perform(post("/api/v1/prioritize")
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }
}
