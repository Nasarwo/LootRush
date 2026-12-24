package net.dagger.lootrush.service;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Yes/no vote for new locations. Passes with more than half of all participants in
 * the round, so not answering counts as "no". Kept free of Minecraft classes.
 */
public final class RelocationVote {
    public enum Outcome {
        RUNNING,
        PASSED,
        REJECTED
    }

    private final Map<UUID, Boolean> votes = new HashMap<>();
    private boolean active;
    private long endsAt;

    public void start(long endsAt) {
        votes.clear();
        this.endsAt = endsAt;
        active = true;
    }

    public void cancel() {
        active = false;
        votes.clear();
    }

    public boolean isActive() {
        return active;
    }

    public void cast(UUID id, boolean yes) {
        votes.put(id, yes);
    }

    public int yesVotes(Collection<UUID> participants) {
        return count(participants, true);
    }

    public static int required(int participants) {
        return participants / 2 + 1;
    }

    /** Ends early once the remaining votes can no longer change the result. */
    public Outcome check(Collection<UUID> participants, long now) {
        int required = required(participants.size());
        if (count(participants, true) >= required) {
            return Outcome.PASSED;
        }
        if (now >= endsAt || participants.size() - count(participants, false) < required) {
            return Outcome.REJECTED;
        }
        return Outcome.RUNNING;
    }

    private int count(Collection<UUID> participants, boolean answer) {
        int count = 0;
        for (UUID id : participants) {
            Boolean vote = votes.get(id);
            if (vote != null && vote == answer) {
                count++;
            }
        }
        return count;
    }
}
