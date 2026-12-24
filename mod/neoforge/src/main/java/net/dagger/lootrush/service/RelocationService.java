package net.dagger.lootrush.service;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Periodic chat vote during a round: whether to search new locations for everyone. */
public class RelocationService {
    private final LanguageService languageService;
    private final Supplier<Set<UUID>> participants;
    private final Runnable onPassed;
    private final long intervalMillis;
    private final int voteSeconds;
    private final RelocationVote vote = new RelocationVote();

    private boolean scheduled;
    private long nextVoteAt;

    public RelocationService(LanguageService languageService, Supplier<Set<UUID>> participants, RoundSettings settings, Runnable onPassed) {
        this.languageService = languageService;
        this.participants = participants;
        this.onPassed = onPassed;
        this.intervalMillis = settings.relocateVoteMinutes() * 60_000L;
        this.voteSeconds = settings.relocateVoteSeconds();
    }

    /** Counts the time to the next vote from {@code now}. */
    public void schedule(long now) {
        vote.cancel();
        scheduled = intervalMillis > 0;
        nextVoteAt = now + intervalMillis;
    }

    public void stop() {
        vote.cancel();
        scheduled = false;
    }

    /** Called every second while the round is active. */
    public void tick(MinecraftServer server, long now) {
        if (!scheduled) {
            return;
        }
        Set<UUID> ids = participants.get();
        if (!vote.isActive()) {
            if (now >= nextVoteAt) {
                nextVoteAt = now + intervalMillis;
                vote.start(now + voteSeconds * 1000L);
                forEachOnline(server, ids, this::sendPrompt);
            }
            return;
        }
        RelocationVote.Outcome outcome = vote.check(ids, now);
        if (outcome == RelocationVote.Outcome.PASSED) {
            stop();
            onPassed.run();
        } else if (outcome == RelocationVote.Outcome.REJECTED) {
            int yes = vote.yesVotes(ids);
            vote.cancel();
            forEachOnline(server, ids, player -> player.sendSystemMessage(Messages.get(languageService.getLanguage(player),
                    Messages.MessageKey.RELOCATE_REJECTED, yes, RelocationVote.required(ids.size()))));
        }
    }

    /** Returns true if the vote was counted. */
    public boolean vote(ServerPlayer player, boolean yes) {
        LanguageService.Language lang = languageService.getLanguage(player);
        if (!vote.isActive()) {
            player.sendSystemMessage(Messages.get(lang, Messages.MessageKey.VOTE_NOT_ACTIVE));
            return false;
        }
        Set<UUID> ids = participants.get();
        if (!ids.contains(player.getUUID())) {
            player.sendSystemMessage(Messages.get(lang, Messages.MessageKey.VOTE_NOT_PARTICIPANT));
            return false;
        }
        vote.cast(player.getUUID(), yes);
        player.sendSystemMessage(Messages.get(lang, Messages.MessageKey.RELOCATE_CAST,
                vote.yesVotes(ids), RelocationVote.required(ids.size())));
        return true;
    }

    /** Shows the buttons again to a participant who came back during the vote. */
    public void onParticipantReturned(ServerPlayer player) {
        if (vote.isActive()) {
            sendPrompt(player);
        }
    }

    private void sendPrompt(ServerPlayer player) {
        LanguageService.Language lang = languageService.getLanguage(player);
        player.sendSystemMessage(Component.empty()
                .append(Messages.get(lang, Messages.MessageKey.RELOCATE_VOTE_STARTED, voteSeconds))
                .append(button(lang, Messages.MessageKey.RELOCATE_YES, "/lootrush relocate yes"))
                .append(button(lang, Messages.MessageKey.RELOCATE_NO, "/lootrush relocate no")));
    }

    private static Component button(LanguageService.Language lang, Messages.MessageKey label, String command) {
        return Component.literal(" ")
                .append(Component.literal("[").withStyle(ChatFormatting.GRAY)
                        .append(Messages.get(lang, label))
                        .append(Component.literal("]").withStyle(ChatFormatting.GRAY))
                        .withStyle(style -> style.withClickEvent(new ClickEvent.RunCommand(command))));
    }

    private static void forEachOnline(MinecraftServer server, Set<UUID> ids, Consumer<ServerPlayer> action) {
        for (UUID id : ids) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) {
                action.accept(player);
            }
        }
    }
}
