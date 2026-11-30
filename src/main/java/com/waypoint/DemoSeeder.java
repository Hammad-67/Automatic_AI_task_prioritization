package com.waypoint;

import com.waypoint.api.PrioritizationService;
import com.waypoint.auth.ApiKeyGenerator;
import com.waypoint.auth.Tenant;
import com.waypoint.auth.TenantRepository;
import com.waypoint.domain.*;
import com.waypoint.feedback.LearnedWeights;
import com.waypoint.knowledge.KnowledgeEntry;
import com.waypoint.knowledge.KnowledgeEntryRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
@Profile("demo")
public class DemoSeeder implements CommandLineRunner {
    private final TenantRepository tenantRepository;
    private final KnowledgeEntryRepository knowledgeEntryRepository;
    private final PrioritizationService prioritizationService;

    public DemoSeeder(TenantRepository tenantRepository, KnowledgeEntryRepository knowledgeEntryRepository, PrioritizationService prioritizationService) {
        this.tenantRepository = tenantRepository;
        this.knowledgeEntryRepository = knowledgeEntryRepository;
        this.prioritizationService = prioritizationService;
    }

    @Override
    public void run(String... args) {
        Tenant existing = tenantRepository.findByName("demo-tenant").orElse(null);
        if (existing != null) {
            System.out.println("DEMO TENANT ID=" + existing.getId() + " ALREADY EXISTS (skipping demo re-seed)");
            return;
        }
        String apiKey = ApiKeyGenerator.generateApiKey();
        Tenant tenant = tenantRepository.save(new Tenant("demo-tenant", ApiKeyGenerator.hash(apiKey)));
        System.out.println("DEMO TENANT ID=" + tenant.getId() + " API_KEY=" + apiKey);

        WorkItem critical = WorkItem.builder().id(1001L).tenantId(tenant.getId()).title("Deploy Payment Gateway").description("Critical security compliance outage affecting revenue SLA and customer trust").status(WorkItemStatus.TODO).type(WorkItemType.TASK).businessValue(FieldValue.of(9, FieldStatus.PROVIDED, 1.0, null)).stakeholderPriority(FieldValue.of(9, FieldStatus.PROVIDED, 1.0, null)).deadline(FieldValue.of(LocalDate.now().plusDays(3), FieldStatus.PROVIDED, 1.0, null)).blockingCount(2).effortEstimate(FieldValue.of(3, FieldStatus.PROVIDED, 1.0, null)).build();
        WorkItem support = WorkItem.builder().id(1002L).tenantId(tenant.getId()).title("Refresh marketing landing page").description("Minor cosmetic cleanup someday for brand refresh").status(WorkItemStatus.TODO).type(WorkItemType.TASK).businessValue(FieldValue.of(3, FieldStatus.PROVIDED, 1.0, null)).stakeholderPriority(FieldValue.of(4, FieldStatus.PROVIDED, 1.0, null)).deadline(FieldValue.of(LocalDate.now().plusDays(14), FieldStatus.PROVIDED, 1.0, null)).blockingCount(1).effortEstimate(FieldValue.of(5, FieldStatus.PROVIDED, 1.0, null)).build();
        WorkItem missing = WorkItem.builder().id(1003L).tenantId(tenant.getId()).title("Backfill audit trail").description("Compliance requirement with contractual obligations and SLA expectations").status(WorkItemStatus.TODO).type(WorkItemType.TASK).businessValue(FieldValue.missing()).stakeholderPriority(FieldValue.missing()).deadline(FieldValue.missing()).blockingCount(3).effortEstimate(FieldValue.missing()).build();
        WorkItem internal = WorkItem.builder().id(1004L).tenantId(tenant.getId()).title("Refactor onboarding wizard").description("Internal cleanup to remove brittle validation and improve flow").status(WorkItemStatus.TODO).type(WorkItemType.TASK).businessValue(FieldValue.missing()).stakeholderPriority(FieldValue.missing()).deadline(FieldValue.missing()).blockingCount(0).effortEstimate(FieldValue.missing()).build();

        List<WorkItem> items = List.of(critical, support, missing, internal);
        prioritizationService.inferAndScore(items, tenant.getId(), new LearnedWeights());

        KnowledgeEntry knowledge = new KnowledgeEntry();
        knowledge.setTenantId(tenant.getId());
        knowledge.setWorkItemId(1001L);
        knowledge.setTitle("Deploy Payment Gateway");
        knowledge.setStepsFollowed("1. Validate staging configuration\n2. Run database migration\n3. Deploy application\n4. Watch webhook health");
        knowledge.setIssuesFaced("Webhook timeout occurred after release because the retry windows were too short and a downstream dependency was still warming up.");
        knowledge.setSolutionsUsed("Increase timeout to 30s, add exponential backoff, and validate the webhook callback response before marking deployment successful.");
        knowledge.setTags("payments,webhooks,deploy,production");
        knowledge.setCreatedBy("ops");
        knowledgeEntryRepository.save(knowledge);
    }
}
