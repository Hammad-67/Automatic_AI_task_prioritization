package com.waypoint.knowledge;

import com.waypoint.knowledge.dto.KnowledgeSearchResult;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class KnowledgeSearchService {

    public List<KnowledgeSearchResult> fallbackSearch(List<KnowledgeEntry> entries, String query) {
        return fallbackSearch(entries, query, null);
    }

    public List<KnowledgeSearchResult> fallbackSearch(List<KnowledgeEntry> entries, String query, Long tenantId) {
        if (entries == null || query == null || query.trim().isEmpty()) {
            return List.of();
        }
        String q = query.toLowerCase(Locale.ROOT).trim();
        List<String> terms = List.of(q.split("\\s+"));
        List<KnowledgeSearchResult> results = new ArrayList<>();
        for (KnowledgeEntry entry : entries) {
            if (tenantId != null && !tenantId.equals(entry.getTenantId())) {
                continue;
            }
            String title = entry.getTitle() == null ? "" : entry.getTitle().toLowerCase(Locale.ROOT);
            String steps = entry.getStepsFollowed() == null ? "" : entry.getStepsFollowed().toLowerCase(Locale.ROOT);
            String issues = entry.getIssuesFaced() == null ? "" : entry.getIssuesFaced().toLowerCase(Locale.ROOT);
            String sols = entry.getSolutionsUsed() == null ? "" : entry.getSolutionsUsed().toLowerCase(Locale.ROOT);
            String tags = entry.getTags() == null ? "" : entry.getTags().toLowerCase(Locale.ROOT);
            String fullText = String.join(" ", title, steps, issues, sols, tags);

            int score = 0;
            if (title.contains(q)) score += 50;
            if (tags.contains(q)) score += 40;
            if (issues.contains(q) || sols.contains(q)) score += 30;
            if (fullText.contains(q)) score += 20;

            for (String t : terms) {
                if (t.isBlank()) continue;
                if (title.contains(t)) score += 15;
                if (tags.contains(t)) score += 10;
                if (issues.contains(t) || sols.contains(t)) score += 5;
                if (fullText.contains(t)) score += 2;
            }

            if (score > 0) {
                String snippet = buildSnippet(concat(entry), q, terms);
                results.add(new KnowledgeSearchResult(entry.getId(), entry.getWorkItemId(), entry.getTitle(), snippet, entry.getTags(), score));
            }
        }
        results.sort(Comparator.comparingInt(KnowledgeSearchResult::getRelevanceScore).reversed());
        return results;
    }

    private String concat(KnowledgeEntry entry) {
        return String.join(" ",
                entry.getTitle() == null ? "" : entry.getTitle(),
                entry.getStepsFollowed() == null ? "" : entry.getStepsFollowed(),
                entry.getIssuesFaced() == null ? "" : entry.getIssuesFaced(),
                entry.getSolutionsUsed() == null ? "" : entry.getSolutionsUsed(),
                entry.getTags() == null ? "" : entry.getTags());
    }

    private String buildSnippet(String text, String query, List<String> terms) {
        String normalized = text == null ? "" : text.replaceAll("\\s+", " ").trim();
        if (normalized.isEmpty()) return "";
        String lower = normalized.toLowerCase(Locale.ROOT);
        String target = query.trim().toLowerCase(Locale.ROOT);
        int matchLen = target.length();
        int index = lower.indexOf(target);
        if (index < 0 && terms != null) {
            for (String term : terms) {
                if (!term.isBlank()) {
                    int idx = lower.indexOf(term);
                    if (idx >= 0) {
                        index = idx;
                        matchLen = term.length();
                        break;
                    }
                }
            }
        }
        if (index < 0) {
            if (normalized.length() <= 120) return normalized;
            int cut = normalized.lastIndexOf(' ', 120);
            return normalized.substring(0, cut > 40 ? cut : 120) + "...";
        }
        int start = Math.max(0, index - 40);
        if (start > 0 && normalized.charAt(start - 1) != ' ') {
            int nextSpace = normalized.indexOf(' ', start);
            if (nextSpace >= 0 && nextSpace < index) {
                start = nextSpace + 1;
            }
        }
        int end = Math.min(normalized.length(), index + matchLen + 40);
        if (end < normalized.length() && normalized.charAt(end) != ' ') {
            int prevSpace = normalized.lastIndexOf(' ', end);
            if (prevSpace > index + matchLen) {
                end = prevSpace;
            }
        }
        String slice = normalized.substring(start, end).trim();
        return (start > 0 ? "..." : "") + slice + (end < normalized.length() ? "..." : "");
    }
}
