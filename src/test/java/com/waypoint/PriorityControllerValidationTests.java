package com.waypoint;

import com.waypoint.api.PriorityController;
import com.waypoint.api.dto.PrioritizeRequest;
import com.waypoint.domain.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class PriorityControllerValidationTests {

    @Autowired
    private PriorityController priorityController;

    private PrioritizeRequest requestWithSingleItem(WorkItem item) {
        PrioritizeRequest req = new PrioritizeRequest();
        req.setTenantId(1L);
        req.setItems(List.of(item));
        return req;
    }

    private MockHttpServletRequest authReq(Long tenantId) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setAttribute("tenantId", tenantId);
        return req;
    }

    @Test
    void extremeOutOfRangeValuesReturn400InsteadOfSilentClamping() {
        WorkItem extremeBv = WorkItem.builder().id("bad-bv")
                .businessValue(FieldValue.of(1000, FieldStatus.PROVIDED, 1.0, null))
                .build();
        assertEquals(400, priorityController.prioritize(requestWithSingleItem(extremeBv), authReq(1L)).getStatusCode().value());

        WorkItem negativeSp = WorkItem.builder().id("bad-sp")
                .stakeholderPriority(FieldValue.of(-5, FieldStatus.PROVIDED, 1.0, null))
                .build();
        assertEquals(400, priorityController.prioritize(requestWithSingleItem(negativeSp), authReq(1L)).getStatusCode().value());

        WorkItem negativeEffort = WorkItem.builder().id("bad-eff")
                .effortEstimate(FieldValue.of(-3.0, FieldStatus.PROVIDED, 1.0, null))
                .build();
        assertEquals(400, priorityController.prioritize(requestWithSingleItem(negativeEffort), authReq(1L)).getStatusCode().value());

        WorkItem negativeBlocking = WorkItem.builder().id("bad-blk")
                .blockingCount(-4)
                .build();
        assertEquals(400, priorityController.prioritize(requestWithSingleItem(negativeBlocking), authReq(1L)).getStatusCode().value());

        WorkItem missingId = WorkItem.builder().title("No ID").build();
        assertEquals(400, priorityController.prioritize(requestWithSingleItem(missingId), authReq(1L)).getStatusCode().value());
    }

    @Test
    void nearBoundaryValuesAreClampedAndAccepted() {
        WorkItem nearZero = WorkItem.builder().id("near-zero")
                .businessValue(FieldValue.of(0, FieldStatus.PROVIDED, 1.0, null))
                .stakeholderPriority(FieldValue.of(11, FieldStatus.PROVIDED, 1.0, null))
                .effortEstimate(FieldValue.of(2.0, FieldStatus.PROVIDED, 1.0, null))
                .build();

        var resp = priorityController.prioritize(requestWithSingleItem(nearZero), authReq(1L));
        assertEquals(200, resp.getStatusCode().value());
        double score = resp.getBody().getItems().get(0).getResult().getScore();
        assertTrue(score >= 0.0 && score <= 100.0);
    }
}
