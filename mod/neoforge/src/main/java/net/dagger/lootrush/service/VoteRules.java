package net.dagger.lootrush.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Pure item vote rules, kept free of Minecraft classes so they can be unit tested. */
public final class VoteRules {
    public record Settings(boolean enabled, int seconds, int options, int rerolls) {
        public static final int MIN_SECONDS = 5;
        public static final int MAX_SECONDS = 300;
        public static final int MIN_OPTIONS = 2;
        public static final int MAX_OPTIONS = 5;
        public static final int MAX_REROLLS = 10;

        public Settings {
            seconds = Math.max(MIN_SECONDS, Math.min(MAX_SECONDS, seconds));
            options = Math.max(MIN_OPTIONS, Math.min(MAX_OPTIONS, options));
            rerolls = Math.max(0, Math.min(MAX_REROLLS, rerolls));
        }
    }

    private VoteRules() {
    }

    /** Index of the winning option: the most votes, a random leader on ties (all options tie when nobody voted). */
    public static int pickWinner(int[] counts, Random random) {
        int max = 0;
        for (int count : counts) {
            max = Math.max(max, count);
        }
        List<Integer> leaders = new ArrayList<>();
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] == max) {
                leaders.add(i);
            }
        }
        return leaders.get(random.nextInt(leaders.size()));
    }

    /** Whether to replace the items: strictly more votes than any item, so ties keep the items. */
    public static boolean rerollWins(int[] counts, int rerollVotes) {
        for (int count : counts) {
            if (count >= rerollVotes) {
                return false;
            }
        }
        return rerollVotes > 0;
    }

    /** Menu slot of option {@code index} out of {@code count}: centered in the middle row, one slot apart. */
    public static int optionSlot(int index, int count) {
        return 13 - (count - 1) + index * 2;
    }
}
