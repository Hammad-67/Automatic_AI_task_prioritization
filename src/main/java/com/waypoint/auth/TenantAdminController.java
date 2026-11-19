package com.waypoint.auth;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class TenantAdminController {
    private final TenantRepository tenantRepository;
    private final AdminProperties adminProperties;

    public TenantAdminController(TenantRepository tenantRepository, AdminProperties adminProperties) {
        this.tenantRepository = tenantRepository;
        this.adminProperties = adminProperties;
    }

    @PostMapping("/admin/tenants")
    public ResponseEntity<?> createTenant(@RequestHeader(value = "X-Admin-Secret", required = false) String header,
                                          @RequestBody Map<String, String> body) {
        if (header == null || !header.equals(adminProperties.getBootstrapSecret())) {
            return ResponseEntity.status(403).body(Map.of("error", "Forbidden"));
        }
        String name = body != null && body.get("name") != null ? body.get("name") : "demo-tenant";
        if (tenantRepository.findByName(name).isPresent()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Tenant name already exists"));
        }
        String apiKey = ApiKeyGenerator.generateApiKey();
        Tenant tenant = new Tenant(name, ApiKeyGenerator.hash(apiKey));
        tenantRepository.save(tenant);
        return ResponseEntity.ok(Map.of("tenantId", tenant.getId(), "apiKey", apiKey));
    }
}
