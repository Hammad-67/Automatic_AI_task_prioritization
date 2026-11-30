package com.waypoint;

import com.waypoint.connector.openproject.OpenProjectConnector;
import com.waypoint.connector.openproject.OpenProjectProperties;
import com.waypoint.connector.taiga.TaigaAuthService;
import com.waypoint.connector.taiga.TaigaConnector;
import com.waypoint.connector.taiga.TaigaProperties;
import com.waypoint.domain.*;
import com.waypoint.inference.MissingFieldInferenceService;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ConnectorContractTests {

    private String loadFixture(String path) throws Exception {
        ClassPathResource res = new ClassPathResource(path);
        return new String(res.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }

    @Test
    void openProjectConnectorFetchesWorkPackagesAndPushesPriorityWithLockVersion() throws Exception {
        OpenProjectProperties props = new OpenProjectProperties();
        props.setBaseUrl("https://op.example.org");
        props.setUsername("apikey");
        props.setApiKey("secret-op-key");

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        String wpJson = loadFixture("fixtures/openproject_work_packages.json");
        server.expect(requestTo("https://op.example.org/api/v3/work_packages?pageSize=100"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", org.hamcrest.Matchers.startsWith("Basic ")))
                .andRespond(withSuccess(wpJson, MediaType.APPLICATION_JSON));

        server.expect(requestTo("https://op.example.org/api/v3/work_packages/101"))
                .andExpect(method(HttpMethod.PATCH))
                .andExpect(jsonPath("$.lockVersion").value(3))
                .andExpect(jsonPath("$.customField3").value(84.5))
                .andExpect(jsonPath("$.customField4").value(1))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        OpenProjectConnector connector = new OpenProjectConnector(props, builder);
        List<WorkItem> items = connector.fetchWorkItems(7L);

        assertEquals(2, items.size());

        WorkItem first = items.get(0);
        assertEquals("openproject", first.getSourceSystem());
        assertEquals("101", first.getExternalId());
        assertEquals(7L, first.getTenantId());
        assertEquals(WorkItemType.TASK, first.getType());
        assertEquals(WorkItemStatus.IN_PROGRESS, first.getStatus());
        assertEquals(LocalDate.of(2026, 12, 5), first.getDeadline().getValue());
        assertEquals(9, first.getBusinessValue().getValue());
        assertEquals(8, first.getStakeholderPriority().getValue());
        assertEquals(6.0, first.getEffortEstimate().getValue(), 0.001);
        assertEquals(25.0, first.getProgressPercent(), 0.001);

        WorkItem second = items.get(1);
        assertEquals(WorkItemType.PROJECT, second.getType());
        assertEquals(WorkItemStatus.TODO, second.getStatus());
        assertEquals(FieldStatus.MISSING, second.getDeadline().getStatus());
        assertEquals(FieldStatus.MISSING, second.getBusinessValue().getStatus());
        assertEquals(FieldStatus.MISSING, second.getEffortEstimate().getStatus());

        // Inference fills missing fields smoothly on fetched OpenProject items
        WorkItem enrichedSecond = new MissingFieldInferenceService().inferMissingFields(second, items);
        assertEquals(3, enrichedSecond.getBusinessValue().getValue());
        assertEquals(FieldStatus.INFERRED, enrichedSecond.getBusinessValue().getStatus());

        PriorityResult pr = new PriorityResult(first.getId(), 84.5, 1, Map.of(), "rule", ReviewStatus.CONFIRMED, null);
        connector.pushPriority(first, pr);
        assertEquals(84.5, first.getCustomFields().get("customField3"));
        assertEquals(1, first.getCustomFields().get("customField4"));

        server.verify();
    }

    @Test
    void taigaConnectorAuthenticatesFetchesStoriesAndPatchesPriority() throws Exception {
        TaigaProperties props = new TaigaProperties();
        props.setBaseUrl("https://taiga.example.org");
        props.setUsername("hammad");
        props.setPassword("secret123");
        props.setProjectId(99L);

        RestClient.Builder authBuilder = RestClient.builder();
        MockRestServiceServer authServer = MockRestServiceServer.bindTo(authBuilder).build();
        authServer.expect(requestTo("https://taiga.example.org/api/v1/auth"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.username").value("hammad"))
                .andExpect(jsonPath("$.type").value("normal"))
                .andRespond(withSuccess(loadFixture("fixtures/taiga_auth.json"), MediaType.APPLICATION_JSON));

        RestClient.Builder apiBuilder = RestClient.builder();
        MockRestServiceServer apiServer = MockRestServiceServer.bindTo(apiBuilder).build();
        apiServer.expect(requestTo("https://taiga.example.org/api/v1/userstories?project=99"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer taiga-live-token-xyz"))
                .andExpect(header("x-disable-pagination", "true"))
                .andRespond(withSuccess(loadFixture("fixtures/taiga_userstories.json"), MediaType.APPLICATION_JSON));

        apiServer.expect(requestTo("https://taiga.example.org/api/v1/userstories/501"))
                .andExpect(method(HttpMethod.PATCH))
                .andExpect(header("Authorization", "Bearer taiga-live-token-xyz"))
                .andExpect(jsonPath("$.version").value(4))
                .andExpect(jsonPath("$.score").value(78.0))
                .andExpect(jsonPath("$.rank").value(1))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        TaigaAuthService authService = new TaigaAuthService(props, authBuilder);
        TaigaConnector connector = new TaigaConnector(props, authService, apiBuilder);

        List<WorkItem> items = connector.fetchWorkItems(12L);
        assertEquals(2, items.size());

        WorkItem first = items.get(0);
        assertEquals("taiga", first.getSourceSystem());
        assertEquals("501", first.getExternalId());
        assertEquals(12L, first.getTenantId());
        assertEquals(WorkItemStatus.BLOCKED, first.getStatus());
        assertEquals(LocalDate.of(2026, 12, 10), first.getDeadline().getValue());
        assertEquals(5.0, first.getEffortEstimate().getValue(), 0.001);
        assertEquals(8, first.getBusinessValue().getValue());
        assertEquals(9, first.getStakeholderPriority().getValue());

        WorkItem second = items.get(1);
        assertEquals(WorkItemStatus.DONE, second.getStatus());
        assertEquals(FieldStatus.MISSING, second.getDeadline().getStatus());
        assertEquals(FieldStatus.MISSING, second.getBusinessValue().getStatus());

        PriorityResult pr = new PriorityResult(first.getId(), 78.0, 1, Map.of(), "ml", ReviewStatus.CONFIRMED, null);
        connector.pushPriority(first, pr);
        assertEquals(78.0, first.getCustomFields().get("score"));
        assertEquals(1, first.getCustomFields().get("rank"));

        authServer.verify();
        apiServer.verify();
    }
}
