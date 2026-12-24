package net.dagger.randomitemminigame.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VoteServiceTest {

    @Test
    void mostVotesWins() {
        assertEquals(1, VoteService.pickWinner(new int[]{1, 3, 2}, new Random(42)));
    }

    @Test
    void tiePicksOnlyAmongLeaders() {
        Set<Integer> winners = new HashSet<>();
        Random random = new Random(1);
        for (int i = 0; i < 200; i++) {
            winners.add(VoteService.pickWinner(new int[]{2, 0, 2}, random));
        }
        assertEquals(Set.of(0, 2), winners);
    }

    @Test
    void noVotesPicksAnyOption() {
        Set<Integer> winners = new HashSet<>();
        Random random = new Random(7);
        for (int i = 0; i < 200; i++) {
            winners.add(VoteService.pickWinner(new int[]{0, 0, 0}, random));
        }
        assertEquals(Set.of(0, 1, 2), winners);
    }

    @Test
    void optionsAreCenteredInMiddleRow() {
        assertEquals(List.of(11, 13, 15), slots(3));
        assertEquals(List.of(12, 14), slots(2));
        assertEquals(List.of(9, 11, 13, 15, 17), slots(5));
    }

    private static List<Integer> slots(int count) {
        List<Integer> result = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            result.add(VoteService.optionSlot(i, count));
        }
        return result;
    }

    @Test
    void settingsAreClamped() {
        VoteService.Settings low = new VoteService.Settings(true, 1, 1, -1);
        VoteService.Settings high = new VoteService.Settings(true, 1000, 10, 100);

        assertEquals(VoteService.Settings.MIN_SECONDS, low.seconds());
        assertEquals(VoteService.Settings.MIN_OPTIONS, low.options());
        assertEquals(VoteService.Settings.MAX_SECONDS, high.seconds());
        assertEquals(VoteService.Settings.MAX_OPTIONS, high.options());
        assertEquals(0, low.rerolls());
        assertEquals(VoteService.Settings.MAX_REROLLS, high.rerolls());
    }

    @Test
    void rerollNeedsMoreVotesThanAnyItem() {
        assertTrue(VoteService.rerollWins(new int[]{1, 0, 1}, 2));
        assertTrue(VoteService.rerollWins(new int[]{0, 0, 0}, 1));
        assertFalse(VoteService.rerollWins(new int[]{2, 0, 0}, 2));
        assertFalse(VoteService.rerollWins(new int[]{0, 0, 0}, 0));
    }
}
