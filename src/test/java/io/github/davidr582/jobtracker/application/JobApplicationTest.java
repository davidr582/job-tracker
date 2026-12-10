package io.github.davidr582.jobtracker.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import io.github.davidr582.jobtracker.common.ConflictException;
import io.github.davidr582.jobtracker.company.Company;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Unit-Tests für JobApplication.changeStatus(): die Regeln am Objekt selbst.
 *
 * <p>Aufbau jedes Tests nach dem Muster "Given / When / Then"
 * (Ausgangslage / Aktion / Prüfung). So bleiben Tests gleichförmig und lesbar.
 */
class JobApplicationTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 10);
    private static final long OWNER_ID = 1L;
    private static final Company COMPANY = new Company(OWNER_ID, "ACME GmbH", null, null);

    private static JobApplication applicationWith(ApplicationStatus status, LocalDate appliedOn) {
        return new JobApplication("Java Developer", COMPANY, status, null, appliedOn, null);
    }

    @Test
    void changeStatus_allowedTransition_changesStatus() {
        // Given
        JobApplication application = applicationWith(ApplicationStatus.APPLIED, TODAY.minusDays(5));
        // When
        application.changeStatus(ApplicationStatus.INTERVIEW, CLOCK);
        // Then
        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.INTERVIEW);
    }

    @Test
    void changeStatus_forbiddenTransition_throwsAndKeepsStatus() {
        JobApplication application = applicationWith(ApplicationStatus.REJECTED, TODAY.minusDays(5));

        assertThatThrownBy(() -> application.changeStatus(ApplicationStatus.APPLIED, CLOCK))
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessage("Statuswechsel von REJECTED nach APPLIED ist nicht erlaubt");

        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.REJECTED);
    }

    @Test
    void changeStatus_forbiddenTransition_reportsAllowedTargets() {
        JobApplication application = applicationWith(ApplicationStatus.WISHLIST, null);

        assertThatThrownBy(() -> application.changeStatus(ApplicationStatus.OFFER, CLOCK))
                .isInstanceOfSatisfying(InvalidStatusTransitionException.class, ex -> {
                    assertThat(ex.title()).isEqualTo("Statuswechsel nicht erlaubt");
                    assertThat(ex.details())
                            .containsEntry("currentStatus", ApplicationStatus.WISHLIST)
                            .containsEntry("requestedStatus", ApplicationStatus.OFFER)
                            .containsEntry("allowedStatuses",
                                    Set.of(ApplicationStatus.APPLIED, ApplicationStatus.WITHDRAWN));
                });
    }

    @Test
    void changeStatus_sameStatus_isNoOp() {
        JobApplication application = applicationWith(ApplicationStatus.INTERVIEW, TODAY.minusDays(5));

        application.changeStatus(ApplicationStatus.INTERVIEW, CLOCK);

        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.INTERVIEW);
    }

    @Test
    void changeStatus_fromWishlistToApplied_setsAppliedOnToToday() {
        JobApplication application = applicationWith(ApplicationStatus.WISHLIST, null);

        application.changeStatus(ApplicationStatus.APPLIED, CLOCK);

        assertThat(application.getAppliedOn()).isEqualTo(TODAY);
    }

    @Test
    void changeStatus_fromWishlistToApplied_keepsExistingAppliedOn() {
        LocalDate earlier = TODAY.minusDays(3);
        JobApplication application = applicationWith(ApplicationStatus.WISHLIST, earlier);

        application.changeStatus(ApplicationStatus.APPLIED, CLOCK);

        assertThat(application.getAppliedOn()).isEqualTo(earlier);
    }

    @Test
    void changeStatus_otherTransitions_doNotTouchAppliedOn() {
        JobApplication application = applicationWith(ApplicationStatus.WISHLIST, null);

        application.changeStatus(ApplicationStatus.WITHDRAWN, CLOCK);

        assertThat(application.getAppliedOn()).isNull();
    }

    @Test
    void changeStatus_recordsEachChangeInHistory() {
        JobApplication application = applicationWith(ApplicationStatus.WISHLIST, null);

        application.changeStatus(ApplicationStatus.APPLIED, CLOCK);
        application.changeStatus(ApplicationStatus.INTERVIEW, CLOCK);

        assertThat(application.getStatusChanges())
                .extracting(StatusChange::getFromStatus, StatusChange::getToStatus, StatusChange::getChangedAt)
                .containsExactly(
                        tuple(ApplicationStatus.WISHLIST, ApplicationStatus.APPLIED, NOW),
                        tuple(ApplicationStatus.APPLIED, ApplicationStatus.INTERVIEW, NOW));
    }

    @Test
    void changeStatus_noOpOrForbidden_recordsNothing() {
        JobApplication application = applicationWith(ApplicationStatus.REJECTED, TODAY);

        application.changeStatus(ApplicationStatus.REJECTED, CLOCK);
        assertThatThrownBy(() -> application.changeStatus(ApplicationStatus.APPLIED, CLOCK))
                .isInstanceOf(InvalidStatusTransitionException.class);

        assertThat(application.getStatusChanges()).isEmpty();
    }

    @Test
    void undoLastStatusChange_restoresPreviousStatusAndDropsTheEntry() {
        JobApplication application = applicationWith(ApplicationStatus.APPLIED, TODAY.minusDays(5));
        application.changeStatus(ApplicationStatus.INTERVIEW, CLOCK);
        application.changeStatus(ApplicationStatus.REJECTED, CLOCK);

        application.undoLastStatusChange(CLOCK);

        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.INTERVIEW);
        assertThat(application.getStatusChanges()).extracting(StatusChange::getToStatus)
                .containsExactly(ApplicationStatus.INTERVIEW);
        // Danach geht es ganz normal weiter, auch Schritt für Schritt weiter zurück
        application.undoLastStatusChange(CLOCK);
        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(application.getStatusChanges()).isEmpty();
    }

    @Test
    void undoLastStatusChange_withoutHistory_throwsConflict() {
        JobApplication application = applicationWith(ApplicationStatus.REJECTED, TODAY);

        assertThatThrownBy(() -> application.undoLastStatusChange(CLOCK))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("keinen Statuswechsel");
        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.REJECTED);
    }

    @Test
    void undoLastStatusChange_backToWishlist_clearsTheAutomaticallySetDate() {
        JobApplication application = applicationWith(ApplicationStatus.WISHLIST, null);
        application.changeStatus(ApplicationStatus.APPLIED, CLOCK);   // setzt appliedOn = heute

        application.undoLastStatusChange(CLOCK);

        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.WISHLIST);
        assertThat(application.getAppliedOn()).isNull();
    }

    @Test
    void undoLastStatusChange_backToWishlist_keepsADateEnteredByHand() {
        LocalDate enteredByHand = TODAY.minusDays(3);
        JobApplication application = applicationWith(ApplicationStatus.WISHLIST, enteredByHand);
        application.changeStatus(ApplicationStatus.APPLIED, CLOCK);

        application.undoLastStatusChange(CLOCK);

        assertThat(application.getAppliedOn()).isEqualTo(enteredByHand);
    }

    @Test
    void newApplication_belongsToOwnerOfItsCompany() {
        assertThat(applicationWith(ApplicationStatus.WISHLIST, null).getOwnerId()).isEqualTo(OWNER_ID);
    }

    @Test
    void setCompany_ofSameOwner_isAllowed() {
        JobApplication application = applicationWith(ApplicationStatus.WISHLIST, null);
        Company other = new Company(OWNER_ID, "Zeta AG", null, null);

        application.setCompany(other);

        assertThat(application.getCompany()).isSameAs(other);
    }

    @Test
    void setCompany_ofOtherOwner_isRejected() {
        JobApplication application = applicationWith(ApplicationStatus.WISHLIST, null);
        Company foreign = new Company(2L, "Fremd GmbH", null, null);

        assertThatThrownBy(() -> application.setCompany(foreign)).isInstanceOf(IllegalArgumentException.class);
        assertThat(application.getCompany()).isSameAs(COMPANY);
    }
}
