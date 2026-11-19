package com.waypoint.api;

import com.waypoint.knowledge.*;
import com.waypoint.knowledge.dto.CreateKnowledgeEntryRequest;
import com.waypoint.knowledge.dto.KnowledgeSearchResult;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class KnowledgeController {
    private final KnowledgeEntryRepository knowledgeEntryRepository;
    private final Path storageDir;

    public KnowledgeController(KnowledgeEntryRepository knowledgeEntryRepository) {
        this.knowledgeEntryRepository = knowledgeEntryRepository;
        this.storageDir = Paths.get("./knowledge-attachments");
        try {
            Files.createDirectories(this.storageDir);
        } catch (IOException e) {
            throw new IllegalStateException("Unable to create attachment storage dir", e);
        }
    }

    @PostMapping("/knowledge")
    public ResponseEntity<Map<String, Object>> createKnowledge(@RequestBody CreateKnowledgeEntryRequest request, HttpServletRequest servletRequest) {
        Long tenantIdFromAuth = (Long) servletRequest.getAttribute("tenantId");
        if (tenantIdFromAuth != null && !tenantIdFromAuth.equals(request.getTenantId())) {
            return ResponseEntity.status(403).body(Map.of("error", "tenant mismatch"));
        }
        KnowledgeEntry entry = new KnowledgeEntry();
        entry.setTenantId(request.getTenantId());
        entry.setWorkItemId(request.getWorkItemId());
        entry.setTitle(request.getTitle());
        entry.setStepsFollowed(request.getStepsFollowed());
        entry.setIssuesFaced(request.getIssuesFaced());
        entry.setSolutionsUsed(request.getSolutionsUsed());
        entry.setTags(request.getTags());
        entry.setCreatedBy("system");
        knowledgeEntryRepository.save(entry);
        return ResponseEntity.ok(Map.of("id", entry.getId(), "tenantId", entry.getTenantId()));
    }

    @PostMapping("/knowledge/{id}/attachments")
    public ResponseEntity<Map<String, Object>> uploadAttachment(@PathVariable Long id, @RequestParam("file") MultipartFile file, HttpServletRequest servletRequest) {
        Long tenantIdFromAuth = (Long) servletRequest.getAttribute("tenantId");
        KnowledgeEntry entry = knowledgeEntryRepository.findById(id).orElse(null);
        if (entry == null) {
            return ResponseEntity.notFound().build();
        }
        if (tenantIdFromAuth != null && !tenantIdFromAuth.equals(entry.getTenantId())) {
            return ResponseEntity.status(403).body(Map.of("error", "tenant mismatch"));
        }
        try {
            String filename = file.getOriginalFilename() == null ? "upload" : file.getOriginalFilename();
            Path target = storageDir.resolve(id + "-" + filename);
            Files.copy(file.getInputStream(), target, StandardCopyOption.REPLACE_EXISTING);
            KnowledgeAttachment attachment = new KnowledgeAttachment();
            attachment.setKnowledgeEntryId(id);
            attachment.setFilename(filename);
            attachment.setContentType(file.getContentType());
            attachment.setStoragePath(target.toString());
            attachment.setUploadedAt(LocalDateTime.now());
            entry.getAttachments().add(attachment);
            knowledgeEntryRepository.save(entry);
            return ResponseEntity.ok(Map.of("id", attachment.getId(), "filename", filename, "storagePath", target.toString()));
        } catch (IOException e) {
            return ResponseEntity.internalServerError().body(Map.of("error", "upload failed"));
        }
    }

    @GetMapping("/knowledge/{id}")
    public ResponseEntity<Map<String, Object>> getEntry(@PathVariable Long id, HttpServletRequest servletRequest) {
        Long tenantIdFromAuth = (Long) servletRequest.getAttribute("tenantId");
        KnowledgeEntry entry = knowledgeEntryRepository.findById(id).orElse(null);
        if (entry == null) {
            return ResponseEntity.notFound().build();
        }
        if (tenantIdFromAuth != null && !tenantIdFromAuth.equals(entry.getTenantId())) {
            return ResponseEntity.status(403).body(Map.of("error", "tenant mismatch"));
        }
        return ResponseEntity.ok(Map.of("entry", entry, "attachments", entry.getAttachments()));
    }

    @GetMapping("/knowledge/search")
    public ResponseEntity<List<KnowledgeSearchResult>> search(@RequestParam Long tenantId, @RequestParam String q, HttpServletRequest servletRequest) {
        Long tenantIdFromAuth = (Long) servletRequest.getAttribute("tenantId");
        if (tenantIdFromAuth != null && !tenantIdFromAuth.equals(tenantId)) {
            return ResponseEntity.status(403).build();
        }
        List<KnowledgeEntry> entries = knowledgeEntryRepository.findByTenantId(tenantId);
        KnowledgeSearchService service = new KnowledgeSearchService();
        return ResponseEntity.ok(service.fallbackSearch(entries, q, tenantId));
    }

    @PostMapping("/knowledge/{workItemId}/prompt")
    public ResponseEntity<Map<String, Object>> promptForKnowledge(@PathVariable Long workItemId, HttpServletRequest servletRequest) {
        return ResponseEntity.ok(Map.of("prompt", true, "workItemId", workItemId));
    }
}
