package net.dagger.lootrush.service;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParticipantTrackerTest {
    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);
    private static final UUID C = new UUID(0, 3);

    private static ParticipantTracker started() {
        ParticipantTracker tracker = new ParticipantTracker(300);
        tracker.start(List.of(new ParticipantTracker.Member(A, "a"), new ParticipantTracker.Member(B, "b")));
        return tracker;
    }

    @Test
    void absentPlayerStaysInRoundUntilDeadline() {
        ParticipantTracker tracker = started();
        assertTrue(tracker.onQuit(A, 1_000));

        assertEquals(List.of(), tracker.expire(300_999));
        assertTrue(tracker.isParticipant(A));
        assertEquals(Set.of(A, B), tracker.ids());
    }

    @Test
    void returningInTimeKeepsPlayerInRound() {
        ParticipantTracker tracker = started();
        tracker.onQuit(A, 0);

        assertTrue(tracker.onJoin(A));
        assertEquals(List.of(), tracker.expire(1_000_000));
        assertTrue(tracker.isParticipant(A));
        assertFalse(tracker.isTimedOut(A));
    }

    @Test
    void everyExitGetsFullTime() {
        ParticipantTracker tracker = started();
        tracker.onQuit(A, 0);
        tracker.onJoin(A);
        tracker.onQuit(A, 200_000);

        assertEquals(List.of(), tracker.expire(499_999));
        assertEquals(List.of(new ParticipantTracker.Member(A, "a")), tracker.expire(500_000));
    }

    @Test
    void lateReturnIsTimedOut() {
        ParticipantTracker tracker = started();
        tracker.onQuit(A, 0);
        tracker.expire(300_000);

        assertFalse(tracker.isParticipant(A));
        assertTrue(tracker.isTimedOut(A));
        assertFalse(tracker.onJoin(A));
        assertEquals(Set.of(B), tracker.ids());
    }

    @Test
    void outsidersHaveNoTimeToReturn() {
        ParticipantTracker tracker = started();
        assertFalse(tracker.onQuit(C, 0));
        tracker.remove(B);
        assertFalse(tracker.onQuit(B, 0));
    }

    @Test
    void onlyAbsentPlayersAreResetAfterRound() {
        ParticipantTracker tracker = started();
        tracker.addOutsider(C);
        tracker.onQuit(A, 0);
        tracker.finish(List.of(B));

        assertTrue(tracker.isEmpty());
        assertFalse(tracker.consumeReset(B));
        assertTrue(tracker.consumeReset(A));
        assertFalse(tracker.consumeReset(A));
        assertTrue(tracker.consumeReset(C));
    }

    @Test
    void clearForgetsPendingResets() {
        ParticipantTracker tracker = started();
        tracker.finish(List.of());
        tracker.clear();

        assertFalse(tracker.consumeReset(A));
    }

    @Test
    void resetSurvivesNextRound() {
        ParticipantTracker tracker = started();
        tracker.finish(List.of(B));
        tracker.start(List.of(new ParticipantTracker.Member(B, "b")));

        assertFalse(tracker.isParticipant(A));
        assertTrue(tracker.consumeReset(A));
    }
}
