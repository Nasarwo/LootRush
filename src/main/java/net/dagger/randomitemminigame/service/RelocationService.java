package net.dagger.randomitemminigame.service;

import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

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
	public void tick(long now) {
		if (!scheduled) {
			return;
		}
		Set<UUID> ids = participants.get();
		if (!vote.isActive()) {
			if (now >= nextVoteAt) {
				nextVoteAt = now + intervalMillis;
				vote.start(now + voteSeconds * 1000L);
				forEachOnline(ids, this::sendPrompt);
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
			forEachOnline(ids, player -> player.sendMessage(Messages.get(languageService.getLanguage(player),
					Messages.MessageKey.RELOCATE_REJECTED, yes, RelocationVote.required(ids.size()))));
		}
	}

	public void vote(Player player, boolean yes) {
		LanguageService.Language lang = languageService.getLanguage(player);
		if (!vote.isActive()) {
			player.sendMessage(Messages.get(lang, Messages.MessageKey.VOTE_NOT_ACTIVE));
			return;
		}
		Set<UUID> ids = participants.get();
		if (!ids.contains(player.getUniqueId())) {
			player.sendMessage(Messages.get(lang, Messages.MessageKey.VOTE_NOT_PARTICIPANT));
			return;
		}
		vote.cast(player.getUniqueId(), yes);
		player.sendMessage(Messages.get(lang, Messages.MessageKey.RELOCATE_CAST,
				vote.yesVotes(ids), RelocationVote.required(ids.size())));
	}

	/** Shows the buttons again to a participant who came back during the vote. */
	public void onParticipantReturned(Player player) {
		if (vote.isActive()) {
			sendPrompt(player);
		}
	}

	private void sendPrompt(Player player) {
		LanguageService.Language lang = languageService.getLanguage(player);
		player.sendMessage(Component.text()
				.append(Messages.get(lang, Messages.MessageKey.RELOCATE_VOTE_STARTED, voteSeconds))
				.append(button(lang, Messages.MessageKey.RELOCATE_YES, "/lootrush relocate yes"))
				.append(button(lang, Messages.MessageKey.RELOCATE_NO, "/lootrush relocate no"))
				.build());
	}

	private static Component button(LanguageService.Language lang, Messages.MessageKey label, String command) {
		return Component.text(" ")
				.append(Component.text("[", NamedTextColor.GRAY)
						.append(Messages.get(lang, label))
						.append(Component.text("]", NamedTextColor.GRAY))
						.clickEvent(ClickEvent.runCommand(command)));
	}

	private static void forEachOnline(Set<UUID> ids, java.util.function.Consumer<Player> action) {
		for (UUID id : ids) {
			Player player = Bukkit.getPlayer(id);
			if (player != null) {
				action.accept(player);
			}
		}
	}
}
