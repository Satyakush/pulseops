package com.satyakush.pulseops.incident;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("postgres")
@Import(JpaIncidentActivityRepository.class)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:incident-activity-persistence-test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class JpaIncidentActivityRepositoryTest {
    @Autowired
    private JpaIncidentActivityEntityRepository entityRepository;

    @Autowired
    private IncidentActivityRepository repository;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void persistsActivityAndReturnsOnlyIncidentEntriesNewestFirst() {
        UUID incidentId = UUID.randomUUID();
        IncidentActivity older = activity(incidentId, "2026-10-14T10:00:00Z", "Incident created");
        IncidentActivity newer = activity(incidentId, "2026-10-14T11:00:00Z", "Incident status changed");
        IncidentActivity unrelated = activity(UUID.randomUUID(), "2026-10-14T12:00:00Z", "Unrelated incident");

        repository.save(older);
        repository.save(newer);
        repository.save(unrelated);
        entityRepository.flush();
        entityManager.clear();

        assertThat(repository.findByIncidentId(incidentId)).containsExactly(newer, older);
    }

    @Test
    void returnsEmptyListWhenIncidentHasNoActivity() {
        assertThat(repository.findByIncidentId(UUID.randomUUID())).isEmpty();
    }

    @Test
    void appliesActionFilterInDatabaseAndCountsOnlyMatchingEntries() {
        UUID incidentId = UUID.randomUUID();
        repository.save(new IncidentActivity(UUID.randomUUID(), incidentId, IncidentActivityAction.CREATED,
                "operator", "created", OffsetDateTime.parse("2026-10-14T10:00:00Z")));
        repository.save(new IncidentActivity(UUID.randomUUID(), incidentId, IncidentActivityAction.STATUS_CHANGED,
                "operator", "resolved", OffsetDateTime.parse("2026-10-14T11:00:00Z")));
        entityRepository.flush();
        entityManager.clear();

        IncidentActivityPage result = repository.findPageByIncidentId(
                incidentId, IncidentActivityAction.STATUS_CHANGED, 0, 10);

        assertThat(result.items()).hasSize(1);
        assertThat(result.items().get(0).action()).isEqualTo(IncidentActivityAction.STATUS_CHANGED);
        assertThat(result.totalElements()).isEqualTo(1);
    }

    @Test
    void usesDatabasePagingAndPreservesNewestFirstOrdering() {
        UUID incidentId = UUID.randomUUID();
        IncidentActivity older = activity(incidentId, "2026-10-14T10:00:00Z", "Older entry");
        IncidentActivity newer = activity(incidentId, "2026-10-14T11:00:00Z", "Newer entry");
        repository.save(older);
        repository.save(newer);
        entityRepository.flush();
        entityManager.clear();

        IncidentActivityPage first = repository.findPageByIncidentId(incidentId, 0, 1);
        IncidentActivityPage second = repository.findPageByIncidentId(incidentId, 1, 1);

        assertThat(first.items()).containsExactly(newer);
        assertThat(first.totalElements()).isEqualTo(2);
        assertThat(first.totalPages()).isEqualTo(2);
        assertThat(second.items()).containsExactly(older);
    }

    @Test
    void breaksTimestampTiesByDescendingIdForStableDatabasePagination() {
        UUID incidentId = UUID.randomUUID();
        OffsetDateTime sameTime = OffsetDateTime.parse("2026-11-10T10:00:00Z");
        IncidentActivity lowerId = new IncidentActivity(
                UUID.fromString("00000000-0000-0000-0000-000000000001"), incidentId,
                IncidentActivityAction.CREATED, "operator", "lower id", sameTime);
        IncidentActivity higherId = new IncidentActivity(
                UUID.fromString("00000000-0000-0000-0000-000000000002"), incidentId,
                IncidentActivityAction.STATUS_CHANGED, "operator", "higher id", sameTime);
        repository.save(lowerId);
        repository.save(higherId);
        entityRepository.flush();
        entityManager.clear();

        IncidentActivityPage first = repository.findPageByIncidentId(incidentId, 0, 1);
        IncidentActivityPage second = repository.findPageByIncidentId(incidentId, 1, 1);

        assertThat(first.items()).containsExactly(higherId);
        assertThat(second.items()).containsExactly(lowerId);
        assertThat(first.totalElements()).isEqualTo(2);
    }

    @Test
    void filteredPagesReportMetadataForTheFilteredResultSet() {
        UUID incidentId = UUID.randomUUID();
        repository.save(new IncidentActivity(UUID.randomUUID(), incidentId, IncidentActivityAction.CREATED,
                "operator", "created", OffsetDateTime.parse("2026-10-14T09:00:00Z")));
        repository.save(new IncidentActivity(UUID.randomUUID(), incidentId, IncidentActivityAction.STATUS_CHANGED,
                "operator", "investigating", OffsetDateTime.parse("2026-10-14T10:00:00Z")));
        repository.save(new IncidentActivity(UUID.randomUUID(), incidentId, IncidentActivityAction.STATUS_CHANGED,
                "operator", "resolved", OffsetDateTime.parse("2026-10-14T11:00:00Z")));
        repository.save(new IncidentActivity(UUID.randomUUID(), incidentId, IncidentActivityAction.STATUS_CHANGED,
                "operator", "reopened", OffsetDateTime.parse("2026-10-14T12:00:00Z")));
        entityRepository.flush();
        entityManager.clear();

        IncidentActivityPage result = repository.findPageByIncidentId(
                incidentId, IncidentActivityAction.STATUS_CHANGED, 1, 2);

        assertThat(result.items()).hasSize(1);
        assertThat(result.items().get(0).summary()).isEqualTo("investigating");
        assertThat(result.page()).isEqualTo(1);
        assertThat(result.size()).isEqualTo(2);
        assertThat(result.totalElements()).isEqualTo(3);
        assertThat(result.totalPages()).isEqualTo(2);
    }

    @Test
    void returnsEmptyPageBeyondLastResultWhilePreservingTotals() {
        UUID incidentId = UUID.randomUUID();
        repository.save(activity(incidentId, "2026-10-14T10:00:00Z", "Only entry"));
        entityRepository.flush();
        entityManager.clear();

        IncidentActivityPage result = repository.findPageByIncidentId(incidentId, 3, 2);

        assertThat(result.items()).isEmpty();
        assertThat(result.page()).isEqualTo(3);
        assertThat(result.size()).isEqualTo(2);
        assertThat(result.totalElements()).isEqualTo(1);
        assertThat(result.totalPages()).isEqualTo(1);
    }

    private IncidentActivity activity(UUID incidentId, String timestamp, String summary) {
        return new IncidentActivity(UUID.randomUUID(), incidentId, IncidentActivityAction.CREATED,
                "operator", summary, OffsetDateTime.parse(timestamp));
    }
    @Test
    void returnsEmptyFilteredActivityPageBeyondLastMatch() {
        UUID incidentId = UUID.randomUUID();
        repository.save(new IncidentActivity(UUID.randomUUID(), incidentId, IncidentActivityAction.CREATED,
                "operator", "created", OffsetDateTime.parse("2026-10-14T10:00:00Z")));
        repository.save(new IncidentActivity(UUID.randomUUID(), incidentId, IncidentActivityAction.STATUS_CHANGED,
                "operator", "resolved", OffsetDateTime.parse("2026-10-14T11:00:00Z")));
        entityRepository.flush();
        entityManager.clear();

        IncidentActivityPage result = repository.findPageByIncidentId(
                incidentId, IncidentActivityAction.STATUS_CHANGED, 2, 1);

        assertThat(result.items()).isEmpty();
        assertThat(result.page()).isEqualTo(2);
        assertThat(result.size()).isEqualTo(1);
        assertThat(result.totalElements()).isEqualTo(1);
        assertThat(result.totalPages()).isEqualTo(1);
    }

}
