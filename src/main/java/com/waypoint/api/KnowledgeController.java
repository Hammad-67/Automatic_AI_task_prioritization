package com.waypoint.api;

import com.waypoint.knowledge.*;
import com.waypoint.knowledge.dto.CreateKnowledgeEntryRequest;
import com.waypoint.knowledge.dto.KnowledgeSearchResult;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class KnowledgeController {
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            ".txt", ".md", ".pdf", ".png", ".jpg", ".jpeg", ".gif", ".csv", ".json", ".log", ".yml", ".yaml", ".xml");
    private final KnowledgeEntryRepository knowledgeEntryRepository;
    private final Path storageDir;

    public KnowledgeController(KnowledgeEntryRepository knowledgeEntryRepository) {
        this(knowledgeEntryRepository, "./knowledge-attachments");
    }

    @Autowired
    public KnowledgeController(
            KnowledgeEntryRepository knowledgeEntryRepository,
            @Value("${waypoint.knowledge.storage-dir:./knowledge-attachments}") String storageDirPath) {
        this.knowledgeEntryRepository = knowledgeEntryRepository;
        this.storageDir = Paths.get(storageDirPath).toAbsolutePath().normalize();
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
            String rawName = file.getOriginalFilename();
            if (rawName == null || rawName.isBlank()) {
                rawName = "upload.txt";
            }
            if (rawName.contains("..") || rawName.contains("/") || rawName.contains("\\") || rawName.indexOf('\0') >= 0) {
                return ResponseEntity.badRequest().body(Map.of("error", "Invalid filename"));
            }
            if (rawName.length() > 120) {
                return ResponseEntity.badRequest().body(Map.of("error", "Filename exceeds maximum length"));
            }
            String safeName = rawName.replaceAll("[^a-zA-Z0-9._-]", "_");
            int dotIdx = safeName.lastIndexOf('.');
            String ext = dotIdx >= 0 ? safeName.substring(dotIdx).toLowerCase(Locale.ROOT) : "";
            if (!ALLOWED_EXTENSIONS.contains(ext)) {
                return ResponseEntity.badRequest().body(Map.of("error", "Unsupported file extension"));
            }

            String uniquePrefix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
            Path target = storageDir.resolve(id + "-" + uniquePrefix + "-" + safeName).normalize();
            if (!target.startsWith(storageDir)) {
                return ResponseEntity.badRequest().body(Map.of("error", "Invalid upload target"));
            }
            Files.copy(file.getInputStream(), target, StandardCopyOption.REPLACE_EXISTING);

            KnowledgeAttachment attachment = new KnowledgeAttachment();
            attachment.setFilename(safeName);
            attachment.setContentType(file.getContentType());
            attachment.setStoragePath(target.getFileName().toString());
            attachment.setUploadedAt(LocalDateTime.now());
            Long savedId;
            synchronized (entry) {
                entry.getAttachments().add(attachment);
                KnowledgeEntry savedEntry = knowledgeEntryRepository.saveAndFlush(entry);
                List<KnowledgeAttachment> savedList = savedEntry.getAttachments();
                savedId = savedList.get(savedList.size() - 1).getId();
            }
            return ResponseEntity.ok(Map.of("id", savedId, "filename", safeName, "storagePath", attachment.getStoragePath()));
        } catch (IOException | InvalidPathException e) {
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
