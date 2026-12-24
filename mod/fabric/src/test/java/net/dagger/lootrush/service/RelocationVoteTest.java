package net.dagger.lootrush.service;

import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RelocationVoteTest {
    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);
    private static final UUID C = new UUID(0, 3);
    private static final UUID D = new UUID(0, 4);

    private static RelocationVote started() {
        RelocationVote vote = new RelocationVote();
        vote.start(60_000);
        return vote;
    }

    @Test
    void needsMoreThanHalf() {
        assertEquals(2, RelocationVote.required(2));
        assertEquals(2, RelocationVote.required(3));
        assertEquals(3, RelocationVote.required(4));
    }

    @Test
    void passesAsSoonAsMajorityAgrees() {
        RelocationVote vote = started();
        vote.cast(A, true);
        assertEquals(RelocationVote.Outcome.RUNNING, vote.check(Set.of(A, B, C), 0));
        vote.cast(B, true);
        assertEquals(RelocationVote.Outcome.PASSED, vote.check(Set.of(A, B, C), 0));
    }

    @Test
    void exactlyHalfIsNotEnough() {
        RelocationVote vote = started();
        vote.cast(A, true);
        vote.cast(B, true);
        assertEquals(RelocationVote.Outcome.RUNNING, vote.check(Set.of(A, B, C, D), 59_999));
        assertEquals(RelocationVote.Outcome.REJECTED, vote.check(Set.of(A, B, C, D), 60_000));
    }

    @Test
    void endsEarlyWhenMajorityIsImpossible() {
        RelocationVote vote = started();
        vote.cast(A, false);
        assertEquals(RelocationVote.Outcome.REJECTED, vote.check(Set.of(A, B), 0));
    }

    @Test
    void votesOfThoseWhoLeftTheRoundDoNotCount() {
        RelocationVote vote = started();
        vote.cast(A, true);
        vote.cast(B, true);
        assertEquals(1, vote.yesVotes(Set.of(A, C)));
        assertEquals(RelocationVote.Outcome.RUNNING, vote.check(Set.of(A, C), 0));
    }

    @Test
    void voteCanBeChanged() {
        RelocationVote vote = started();
        vote.cast(A, true);
        vote.cast(A, false);
        assertEquals(0, vote.yesVotes(Set.of(A, B, C)));
    }

    @Test
    void settingsAreClamped() {
        RoundSettings low = new RoundSettings(-1, -1, 0);
        assertEquals(0, low.rejoinSeconds());
        assertEquals(0, low.relocateVoteMinutes());
        assertEquals(RoundSettings.MIN_RELOCATE_SECONDS, low.relocateVoteSeconds());
    }
}
