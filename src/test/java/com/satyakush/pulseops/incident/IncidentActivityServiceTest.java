package com.satyakush.pulseops.incident;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class IncidentActivityServiceTest {
    private final InMemoryIncidentActivityRepository repository = new InMemoryIncidentActivityRepository();
    private final IncidentActivityService service = new IncidentActivityService(repository, () -> "operator");

    @Test
    void recordsActorTimestampAndNormalizedSummary() {
        UUID incidentId = UUID.randomUUID();

        IncidentActivity saved = service.record(incidentId, IncidentActivityAction.CREATED, "  Incident opened  ");

        assertThat(saved.incidentId()).isEqualTo(incidentId);
        assertThat(saved.action()).isEqualTo(IncidentActivityAction.CREATED);
        assertThat(saved.actor()).isEqualTo("operator");
        assertThat(saved.summary()).isEqualTo("Incident opened");
        assertThat(saved.id()).isNotNull();
        assertThat(saved.occurredAt()).isNotNull();
        assertThat(repository.findByIncidentId(incidentId)).containsExactly(saved);
    }

    @Test
    void rejectsBlankActivitySummary() {
        assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(() -> service.record(UUID.randomUUID(), IncidentActivityAction.CREATED, "  "))
                .withMessage("activity summary must not be blank");
    }

    @Test
    void stripsUnicodeWhitespaceAroundActivitySummary() {
        IncidentActivity saved = service.record(
                UUID.randomUUID(), IncidentActivityAction.CREATED, "\u2003Incident opened\u2003");

        assertThat(saved.summary()).isEqualTo("Incident opened");
    }

    @Test
    void rejectsSummaryContainingOnlyUnicodeWhitespace() {
        assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(() -> service.record(
                        UUID.randomUUID(), IncidentActivityAction.CREATED, "\u2003\u2003"))
                .withMessage("activity summary must not be blank");
    }

    @Test
    void stripsNonBreakingAndNarrowNoBreakSpacesAroundSummary() {
        IncidentActivity nonBreaking = service.record(
                UUID.randomUUID(), IncidentActivityAction.CREATED, "\u00A0Incident opened\u00A0");
        IncidentActivity narrowNoBreak = service.record(
                UUID.randomUUID(), IncidentActivityAction.CREATED, "\u202FIncident resolved\u202F");

        assertThat(nonBreaking.summary()).isEqualTo("Incident opened");
        assertThat(narrowNoBreak.summary()).isEqualTo("Incident resolved");
    }

    @Test
    void rejectsSummaryContainingOnlyNonBreakingSpaces() {
        assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(() -> service.record(
                        UUID.randomUUID(), IncidentActivityAction.CREATED, "\u00A0\u202F"))
                .withMessage("activity summary must not be blank");
    }

    @Test
    void stripsUnicodeNextLineWhitespaceAroundSummaryAndActor() {
        IncidentActivity summary = service.record(
                UUID.randomUUID(), IncidentActivityAction.CREATED, "\u0085Incident opened\u0085");
        IncidentActivityService paddedActorService =
                new IncidentActivityService(repository, () -> "\u0085operator\u0085");

        IncidentActivity actor = paddedActorService.record(
                UUID.randomUUID(), IncidentActivityAction.CREATED, "created");

        assertThat(summary.summary()).isEqualTo("Incident opened");
        assertThat(actor.actor()).isEqualTo("operator");
    }

    @Test
    void treatsUnicodeNextLineOnlyActorAsSystem() {
        IncidentActivityService nextLineActorService =
                new IncidentActivityService(repository, () -> "\u0085\u0085");

        IncidentActivity saved = nextLineActorService.record(
                UUID.randomUUID(), IncidentActivityAction.CREATED, "created");

        assertThat(saved.actor()).isEqualTo("system");
    }

    @Test
    void treatsUnicodeWhitespaceOnlyActorAsSystem() {
        IncidentActivityService unicodeBlankActorService =
                new IncidentActivityService(repository, () -> "\u00A0\u202F");

        IncidentActivity saved = unicodeBlankActorService.record(
                UUID.randomUUID(), IncidentActivityAction.CREATED, "created");

        assertThat(saved.actor()).isEqualTo("system");
    }

    @Test
    void acceptsSummaryWithFiveHundredSupplementaryUnicodeCharacters() {
        String summary = "😀".repeat(500);

        IncidentActivity saved = service.record(
                UUID.randomUUID(), IncidentActivityAction.CREATED, summary);

        assertThat(saved.summary()).isEqualTo(summary);
        assertThat(saved.summary().codePointCount(0, saved.summary().length())).isEqualTo(500);
    }

    @Test
    void rejectsSummaryWithMoreThanFiveHundredUnicodeCodePoints() {
        String summary = "😀".repeat(501);

        assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(() -> service.record(UUID.randomUUID(), IncidentActivityAction.CREATED, summary))
                .withMessage("activity summary must be at most 500 characters");
    }

    @Test
    void rejectsActivitySummaryLongerThanStorageContract() {
        assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(() -> service.record(UUID.randomUUID(), IncidentActivityAction.CREATED, "x".repeat(501)))
                .withMessage("activity summary must be at most 500 characters");
    }

    @Test
    void rejectsMissingIncidentAndAction() {
        assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(() -> service.record(null, IncidentActivityAction.CREATED, "created"));
        assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(() -> service.record(UUID.randomUUID(), null, "created"));
    }
    @Test
    void fallsBackToSystemWhenActorIsMissingOrBlank() {
        IncidentActivityService missingActorService =
                new IncidentActivityService(repository, () -> null);
        IncidentActivityService blankActorService =
                new IncidentActivityService(repository, () -> "   ");

        IncidentActivity missingActor = missingActorService.record(
                UUID.randomUUID(), IncidentActivityAction.CREATED, "created");
        IncidentActivity blankActor = blankActorService.record(
                UUID.randomUUID(), IncidentActivityAction.CREATED, "created");

        assertThat(missingActor.actor()).isEqualTo("system");
        assertThat(blankActor.actor()).isEqualTo("system");
    }

    @Test
    void normalizesUnicodeWhitespaceAroundActorName() {
        IncidentActivityService paddedActorService =
                new IncidentActivityService(repository, () -> "\u00A0\u2003operator\u202F\u00A0");

        IncidentActivity saved = paddedActorService.record(
                UUID.randomUUID(), IncidentActivityAction.CREATED, "created");

        assertThat(saved.actor()).isEqualTo("operator");
    }

    @Test
    void truncatesActorToStorageLimit() {
        String longActor = "a".repeat(121);
        IncidentActivityService longActorService =
                new IncidentActivityService(repository, () -> longActor);

        IncidentActivity saved = longActorService.record(
                UUID.randomUUID(), IncidentActivityAction.CREATED, "created");

        assertThat(saved.actor()).hasSize(120).isEqualTo("a".repeat(120));
    }

    @Test
    void truncatesActorByCodePointWithoutSplittingSurrogatePairs() {
        String actor = "a".repeat(119) + "😀" + "z";
        IncidentActivityService unicodeActorService =
                new IncidentActivityService(repository, () -> actor);

        IncidentActivity saved = unicodeActorService.record(
                UUID.randomUUID(), IncidentActivityAction.CREATED, "created");

        assertThat(saved.actor()).isEqualTo("a".repeat(119) + "😀");
        assertThat(saved.actor().codePointCount(0, saved.actor().length())).isEqualTo(120);
        assertThat(saved.actor()).doesNotContain("\uFFFD");
    }

    @Test
    void acceptsActivitySummaryAtMaximumStorageLength() {
        String summary = "x".repeat(500);

        IncidentActivity saved = service.record(
                UUID.randomUUID(), IncidentActivityAction.CREATED, summary);

        assertThat(saved.summary()).hasSize(500).isEqualTo(summary);
    }

    @Test
    void rejectsNegativeActivityPage() {
        assertThatExceptionOfType(InvalidIncidentPageRequestException.class)
                .isThrownBy(() -> service.findPageForIncident(UUID.randomUUID(), -1, 20))
                .withMessage("page must be zero or greater");
    }

    @Test
    void rejectsActivityPageSizesOutsideSupportedRange() {
        UUID incidentId = UUID.randomUUID();

        assertThatExceptionOfType(InvalidIncidentPageRequestException.class)
                .isThrownBy(() -> service.findPageForIncident(incidentId, 0, 0))
                .withMessage("size must be between 1 and 100");
        assertThatExceptionOfType(InvalidIncidentPageRequestException.class)
                .isThrownBy(() -> service.findPageForIncident(incidentId, 0, 101))
                .withMessage("size must be between 1 and 100");
    }

    @Test
    void allowsMaximumActivityPageSize() {
        IncidentActivityPage page = service.findPageForIncident(UUID.randomUUID(), 0, 100);

        assertThat(page.size()).isEqualTo(100);
        assertThat(page.items()).isEmpty();
    }

}
