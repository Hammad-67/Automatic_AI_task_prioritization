package com.waypoint.knowledge;

import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Repository
public class KnowledgeEntryRepository {
    private final Map<Long, KnowledgeEntry> store = new ConcurrentHashMap<>();
    private final AtomicLong ids = new AtomicLong(1L);

    public KnowledgeEntry save(KnowledgeEntry entry) {
        if (entry.getId() == null) {
            entry.setId(ids.getAndIncrement());
        }
        store.put(entry.getId(), entry);
        return entry;
    }

    public java.util.Optional<KnowledgeEntry> findById(Long id) {
        return java.util.Optional.ofNullable(store.get(id));
    }

    public List<KnowledgeEntry> findByTenantId(Long tenantId) {
        return store.values().stream().filter(e -> tenantId.equals(e.getTenantId())).toList();
    }
}
