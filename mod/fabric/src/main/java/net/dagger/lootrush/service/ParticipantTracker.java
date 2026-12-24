package net.dagger.lootrush.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Who is still in the round, including players who left and have time to come back.
 * Kept free of Minecraft classes so it can be unit tested.
 */
public final class ParticipantTracker {
    public record Member(UUID id, String name) {
    }

    private final long rejoinMillis;
    private final Map<UUID, String> participants = new LinkedHashMap<>();
    /** When each absent participant is dropped from the round. */
    private final Map<UUID, Long> deadlines = new HashMap<>();
    private final Set<UUID> timedOut = new HashSet<>();
    /** Seen in this round but not (or no longer) playing. */
    private final Set<UUID> outsiders = new HashSet<>();
    /** Missed the end of a round, so they must be reset when they come back. */
    private final Set<UUID> awaitingReset = new HashSet<>();

    public ParticipantTracker(int rejoinSeconds) {
        this.rejoinMillis = rejoinSeconds * 1000L;
    }

    public void start(Collection<Member> members) {
        clearRound();
        for (Member member : members) {
            participants.put(member.id(), member.name());
            awaitingReset.remove(member.id());
        }
    }

    public void add(UUID id, String name) {
        participants.put(id, name);
        deadlines.remove(id);
        timedOut.remove(id);
        outsiders.remove(id);
    }

    /** Takes a player out of the round: no lives left or made a spectator. */
    public void remove(UUID id) {
        participants.remove(id);
        deadlines.remove(id);
        outsiders.add(id);
    }

    public void addOutsider(UUID id) {
        outsiders.add(id);
    }

    public boolean isParticipant(UUID id) {
        return participants.containsKey(id);
    }

    public boolean isEmpty() {
        return participants.isEmpty();
    }

    public Set<UUID> ids() {
        return new HashSet<>(participants.keySet());
    }

    public List<Member> members() {
        List<Member> members = new ArrayList<>();
        participants.forEach((id, name) -> members.add(new Member(id, name)));
        return members;
    }

    /** Starts the time to come back. Returns false if the player is not in the round. */
    public boolean onQuit(UUID id, long now) {
        if (!participants.containsKey(id)) {
            return false;
        }
        deadlines.put(id, now + rejoinMillis);
        return true;
    }

    /** Returns true if an absent participant came back in time. */
    public boolean onJoin(UUID id) {
        return deadlines.remove(id) != null;
    }

    /** Drops everyone whose time to come back has run out and returns them. */
    public List<Member> expire(long now) {
        List<Member> expired = new ArrayList<>();
        for (Map.Entry<UUID, Long> entry : new ArrayList<>(deadlines.entrySet())) {
            if (now < entry.getValue()) {
                continue;
            }
            UUID id = entry.getKey();
            expired.add(new Member(id, participants.get(id)));
            remove(id);
            timedOut.add(id);
        }
        return expired;
    }

    public boolean isTimedOut(UUID id) {
        return timedOut.contains(id);
    }

    /** Ends the round. Everyone who took part or watched but is offline now is reset on the next join. */
    public void finish(Collection<UUID> online) {
        Set<UUID> absent = new HashSet<>(participants.keySet());
        absent.addAll(outsiders);
        absent.removeAll(new HashSet<>(online));
        awaitingReset.addAll(absent);
        clearRound();
    }

    /** Returns true once for a player who missed the end of a round. */
    public boolean consumeReset(UUID id) {
        return awaitingReset.remove(id);
    }

    /** Forgets everything, including pending resets: another world must not be affected by this one. */
    public void clear() {
        clearRound();
        awaitingReset.clear();
    }

    private void clearRound() {
        participants.clear();
        deadlines.clear();
        timedOut.clear();
        outsiders.clear();
    }
}
