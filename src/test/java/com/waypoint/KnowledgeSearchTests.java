package com.waypoint;

import com.waypoint.knowledge.*;
import com.waypoint.knowledge.dto.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class KnowledgeSearchTests {

    @Autowired
    private KnowledgeEntryRepository knowledgeEntryRepository;

    @Autowired
    private com.waypoint.api.KnowledgeController knowledgeController;

    @Test
    void fallbackSearchFindsTitleMatch() {
        KnowledgeEntry entry = new KnowledgeEntry();
        entry.setTenantId(1L);
        entry.setWorkItemId(10L);
        entry.setTitle("Deploy Payment Gateway");
        entry.setStepsFollowed("run migration");
        entry.setIssuesFaced("webhook timeout");
        entry.setSolutionsUsed("retry with backoff");
        entry.setTags("payments,deploy");

        KnowledgeSearchService service = new KnowledgeSearchService();
        List<KnowledgeSearchResult> results = service.fallbackSearch(List.of(entry), "gateway");
        assertFalse(results.isEmpty());
        assertTrue(results.get(0).getTitle().contains("Gateway"));
    }

    @Test
    void fallbackSearchFindsIssueTextMatch() {
        KnowledgeEntry entry = new KnowledgeEntry();
        entry.setTenantId(1L);
        entry.setWorkItemId(11L);
        entry.setTitle("Ops task");
        entry.setIssuesFaced("webhook timeout occurred after deploy");
        entry.setSolutionsUsed("increase timeout");

        KnowledgeSearchService service = new KnowledgeSearchService();
        List<KnowledgeSearchResult> results = service.fallbackSearch(List.of(entry), "timeout");
        assertFalse(results.isEmpty());
        assertTrue(results.get(0).getSnippet().toLowerCase().contains("timeout"));
    }

    @Test
    void fallbackSearchIgnoresDifferentTenant() {
        KnowledgeEntry entry = new KnowledgeEntry();
        entry.setTenantId(2L);
        entry.setTitle("Foreign entry");
        entry.setIssuesFaced("sensitive data");

        KnowledgeSearchService service = new KnowledgeSearchService();
        List<KnowledgeSearchResult> results = service.fallbackSearch(List.of(entry), "sensitive", 1L);
        assertTrue(results.isEmpty());
    }

    @Test
    void fallbackSearchReturnsSnippetWithMatchedPortion() {
        KnowledgeEntry entry = new KnowledgeEntry();
        entry.setTenantId(1L);
        entry.setTitle("Customer issue");
        entry.setSolutionsUsed("we retried the webhook after lowering the timeout");

        KnowledgeSearchService service = new KnowledgeSearchService();
        List<KnowledgeSearchResult> results = service.fallbackSearch(List.of(entry), "timeout");
        assertNotNull(results.get(0).getSnippet());
        assertFalse(results.get(0).getSnippet().startsWith("etried"), "snippet should not clip mid-word: " + results.get(0).getSnippet());
    }

    @Test
    void fallbackSearchIncludesTagsInResult() {
        KnowledgeEntry entry = new KnowledgeEntry();
        entry.setTenantId(1L);
        entry.setTitle("Deploy Payment Gateway");
        entry.setIssuesFaced("webhook timeout after deploy");
        entry.setTags("payments,webhooks,deploy");

        KnowledgeSearchService service = new KnowledgeSearchService();
        List<KnowledgeSearchResult> results = service.fallbackSearch(List.of(entry), "webhook", 1L);
        assertEquals(1, results.size());
        assertEquals("payments,webhooks,deploy", results.get(0).getTags());
    }

    @Test
    void fallbackSearchCountsMultipleMatchingTerms() {
        KnowledgeEntry entry = new KnowledgeEntry();
        entry.setTenantId(1L);
        entry.setTitle("Payment gateway timeout fix");
        entry.setIssuesFaced("webhook timeout after deploy");
        entry.setSolutionsUsed("retry with backoff");

        KnowledgeSearchService service = new KnowledgeSearchService();
        List<KnowledgeSearchResult> results = service.fallbackSearch(List.of(entry), "gateway timeout");
        assertTrue(results.get(0).getRelevanceScore() > 0);
    }

    @Test
    void searchServiceRejectsBlankQuery() {
        KnowledgeSearchService service = new KnowledgeSearchService();
        List<KnowledgeSearchResult> results = service.fallbackSearch(List.of(), "   ");
        assertTrue(results.isEmpty());
    }

    @Test
    void deterministicEmbeddingIsStable() {
        DeterministicHashEmbeddingService service = new DeterministicHashEmbeddingService();
        float[] first = service.embed("Deploy payment gateway");
        float[] second = service.embed("Deploy payment gateway");
        assertArrayEquals(first, second);
    }

    @Test
    void knowledgeAttachmentRecordsMetadata() {
        KnowledgeAttachment attachment = new KnowledgeAttachment();
        attachment.setKnowledgeEntryId(12L);
        attachment.setFilename("screenshot.png");
        attachment.setContentType("image/png");
        attachment.setStoragePath("/tmp/screenshot.png");
        assertEquals("screenshot.png", attachment.getFilename());
    }

    @Test
    void knowledgeEntryStoresTagsAndTitle() {
        KnowledgeEntry entry = new KnowledgeEntry();
        entry.setTitle("Deploy Payment Gateway");
        entry.setTags("payments,deploy,webhooks");
        assertTrue(entry.getTags().contains("payments"));
    }

    @Test
    void createKnowledgeRequestCarriesValues() {
        CreateKnowledgeEntryRequest request = new CreateKnowledgeEntryRequest();
        request.setTenantId(5L);
        request.setWorkItemId(44L);
        request.setTitle("Deploy Payment Gateway");
        request.setStepsFollowed("Deploy to production");
        assertEquals(44L, request.getWorkItemId());
    }

    @Test
    void uploadAttachmentAssignsIdAndBlocksUnsafeFilenames() {
        KnowledgeEntry entry = new KnowledgeEntry();
        entry.setTenantId(1L);
        entry.setTitle("Upload test entry");
        entry = knowledgeEntryRepository.save(entry);

        org.springframework.mock.web.MockHttpServletRequest req = new org.springframework.mock.web.MockHttpServletRequest();
        req.setAttribute("tenantId", 1L);

        org.springframework.mock.web.MockMultipartFile okFile =
                new org.springframework.mock.web.MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes());
        var okResp = knowledgeController.uploadAttachment(entry.getId(), okFile, req);
        try {
            assertEquals(200, okResp.getStatusCode().value());
            assertNotNull(okResp.getBody().get("id"));

            for (String badName : List.of("../../evil.txt", "..\\..\\evil.txt", "a".repeat(300) + ".txt", "malware.exe")) {
                org.springframework.mock.web.MockMultipartFile badFile =
                        new org.springframework.mock.web.MockMultipartFile("file", badName, "text/plain", "data".getBytes());
                var badResp = knowledgeController.uploadAttachment(entry.getId(), badFile, req);
                assertEquals(400, badResp.getStatusCode().value(), "expected 400 for " + badName);
                assertFalse(String.valueOf(badResp.getBody()).contains(".."));
            }
        } finally {
            Object sp = okResp.getBody() != null ? okResp.getBody().get("storagePath") : null;
            if (sp != null) {
                try {
                    java.nio.file.Files.deleteIfExists(java.nio.file.Paths.get("./knowledge-attachments", sp.toString()));
                } catch (Exception ignored) {
                }
            }
        }
    }
}
