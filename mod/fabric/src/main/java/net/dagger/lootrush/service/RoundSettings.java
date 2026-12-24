package net.dagger.lootrush.service;

/** Settings of a running round: time to come back after leaving and the vote for new locations. */
public record RoundSettings(int rejoinSeconds, int relocateVoteMinutes, int relocateVoteSeconds) {
    public static final int MAX_REJOIN_SECONDS = 3600;
    public static final int MAX_RELOCATE_MINUTES = 600;
    public static final int MIN_RELOCATE_SECONDS = 10;
    public static final int MAX_RELOCATE_SECONDS = 300;

    public RoundSettings {
        rejoinSeconds = Math.max(0, Math.min(MAX_REJOIN_SECONDS, rejoinSeconds));
        relocateVoteMinutes = Math.max(0, Math.min(MAX_RELOCATE_MINUTES, relocateVoteMinutes));
        relocateVoteSeconds = Math.max(MIN_RELOCATE_SECONDS, Math.min(MAX_RELOCATE_SECONDS, relocateVoteSeconds));
    }
}
