package net.dagger.randomitemminigame.service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

/**
 * Item vote before a round: participants pick the target from a few random items
 * in a chest menu. The item with the most votes wins; ties and no votes are
 * resolved randomly among the leaders. If the reroll option gets more votes than any
 * item, the vote starts over with new items.
 */
public class VoteService implements Listener {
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

	public enum VoteResult {
		ACCEPTED,
		NOT_ACTIVE,
		NOT_PARTICIPANT,
		INVALID_OPTION
	}

	/** Option number of "replace all the items". */
	public static final int REROLL_OPTION = 0;

	private static final int MENU_SIZE = 27;
	private static final int TIMER_SLOT = 22;
	private static final int REROLL_SLOT = 26;
	private static final int REROLL_INDEX = REROLL_OPTION - 1;
	private static final int TICK_SECONDS = 5;

	/** Marks our menu inventories so clicks in them can be recognized and cancelled. */
	private static final class VoteMenu implements InventoryHolder {
		private final long session;
		private final Inventory inventory;

		private VoteMenu(long session, Component title) {
			this.session = session;
			this.inventory = Bukkit.createInventory(this, MENU_SIZE, title);
		}

		@Override
		public Inventory getInventory() {
			return inventory;
		}
	}

	private final JavaPlugin plugin;
	private final LanguageService languageService;
	private final Random random = new Random();
	private final Map<UUID, Integer> votes = new HashMap<>();
	private final Set<UUID> voters = new HashSet<>();
	private final Map<UUID, VoteMenu> openMenus = new HashMap<>();

	private List<Material> options = List.of();
	private final Set<Material> shownItems = new HashSet<>();
	private Function<Set<Material>, List<Material>> itemSource;
	/** Items for the next reroll; fewer than two means that rerolling is not possible. */
	private List<Material> nextOptions = List.of();
	private int rerollsLeft;
	private CompletableFuture<Material> result;
	private BukkitRunnable task;
	private int durationSeconds;
	private int secondsLeft;
	private long session;

	public VoteService(JavaPlugin plugin, LanguageService languageService) {
		this.plugin = plugin;
		this.languageService = languageService;
	}

	public boolean isActive() {
		return result != null && !result.isDone();
	}

	/**
	 * Starts a vote among {@code participants}. The returned future completes on the
	 * main thread with the chosen item, or exceptionally if the vote is cancelled.
	 * {@code itemSource} picks items for a reroll and gets the ones already shown.
	 */
	public CompletableFuture<Material> start(Collection<? extends Player> participants, List<Material> options, Settings settings,
			Function<Set<Material>, List<Material>> itemSource) {
		cancel();
		this.itemSource = itemSource;
		this.rerollsLeft = settings.rerolls();
		this.durationSeconds = settings.seconds();
		shownItems.clear();
		setOptions(options);
		voters.clear();
		for (Player player : participants) {
			voters.add(player.getUniqueId());
		}
		result = new CompletableFuture<>();

		for (Player player : participants) {
			sendChatOptions(player);
			openMenu(player);
		}

		task = new BukkitRunnable() {
			@Override
			public void run() {
				secondsLeft--;
				if (secondsLeft <= 0 || allVotersVoted()) {
					finish();
					return;
				}
				refreshMenus();
				if (secondsLeft <= TICK_SECONDS) {
					for (VoteMenu menu : openMenus.values()) {
						for (var viewer : menu.getInventory().getViewers()) {
							if (viewer instanceof Player player) {
								player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.6f);
							}
						}
					}
				}
			}
		};
		task.runTaskTimer(plugin, 20L, 20L);
		return result;
	}

	private void setOptions(List<Material> newOptions) {
		session++;
		options = List.copyOf(newOptions);
		secondsLeft = durationSeconds;
		votes.clear();
		shownItems.addAll(options);
		nextOptions = rerollsLeft > 0 ? itemSource.apply(Set.copyOf(shownItems)) : List.of();
	}

	private boolean canReroll() {
		return rerollsLeft > 0 && nextOptions.size() >= Settings.MIN_OPTIONS;
	}

	/** Records a vote for option {@code optionNumber} (1-based or {@link #REROLL_OPTION}) and confirms it in chat. */
	public VoteResult vote(Player player, int optionNumber) {
		VoteResult voteResult = recordVote(player, optionNumber);
		if (voteResult == VoteResult.ACCEPTED) {
			LanguageService.Language lang = languageService.getLanguage(player);
			player.sendMessage(Component.text()
					.append(Messages.get(lang, Messages.MessageKey.VOTE_CAST))
					.append(optionNumber == REROLL_OPTION
							? Messages.get(lang, Messages.MessageKey.VOTE_REROLL)
							: itemName(options.get(optionNumber - 1)).color(NamedTextColor.AQUA))
					.build());
		}
		return voteResult;
	}

	/** Opens the vote menu for a participant. Returns false if there is no vote or the player cannot vote. */
	public boolean openMenu(Player player) {
		if (!isActive() || !voters.contains(player.getUniqueId())) {
			return false;
		}
		VoteMenu menu = new VoteMenu(session, Messages.get(languageService.getLanguage(player), Messages.MessageKey.VOTE_MENU_TITLE));
		fillMenu(menu, player);
		openMenus.put(player.getUniqueId(), menu);
		player.openInventory(menu.getInventory());
		return true;
	}

	public void cancel() {
		if (task != null) {
			task.cancel();
			task = null;
		}
		closeMenus();
		if (result != null && !result.isDone()) {
			result.completeExceptionally(new CancellationException("Vote cancelled"));
		}
	}

	/** A player who is out of the round no longer votes. */
	public void removeVoter(UUID playerId) {
		if (!voters.remove(playerId)) {
			return;
		}
		votes.remove(playerId);
		VoteMenu menu = openMenus.remove(playerId);
		Player player = Bukkit.getPlayer(playerId);
		if (menu != null && player != null && isViewing(player, menu)) {
			player.closeInventory(InventoryCloseEvent.Reason.PLUGIN);
		}
	}

	/** A participant who rejoins during the vote gets the menu back. */
	public void onPlayerJoin(Player player) {
		if (isActive() && voters.contains(player.getUniqueId())) {
			Bukkit.getScheduler().runTask(plugin, () -> openMenu(player));
		}
	}

	public void onPlayerQuit(Player player) {
		openMenus.remove(player.getUniqueId());
	}

	/** Reopens the menu in the player's new language if it is open. */
	public void updateLanguage(Player player) {
		VoteMenu menu = openMenus.get(player.getUniqueId());
		if (menu != null && isActive() && isViewing(player, menu)) {
			openMenu(player);
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onInventoryClick(InventoryClickEvent event) {
		if (!(event.getView().getTopInventory().getHolder(false) instanceof VoteMenu menu)) {
			return;
		}
		event.setCancelled(true);
		if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() != menu.getInventory()) {
			return;
		}
		int optionNumber = optionAtSlot(event.getRawSlot());
		if (optionNumber < 0) {
			return;
		}
		if (menu.session != session || !isActive()) {
			player.closeInventory(InventoryCloseEvent.Reason.PLUGIN);
			return;
		}
		Integer previous = votes.get(player.getUniqueId());
		if (previous != null && previous == optionNumber - 1) {
			return;
		}
		VoteResult voteResult = recordVote(player, optionNumber);
		if (voteResult == VoteResult.ACCEPTED) {
			player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.2f);
		} else {
			sendFailure(player, voteResult);
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onInventoryDrag(InventoryDragEvent event) {
		if (event.getView().getTopInventory().getHolder(false) instanceof VoteMenu) {
			event.setCancelled(true);
		}
	}

	@EventHandler
	public void onInventoryClose(InventoryCloseEvent event) {
		if (event.getInventory().getHolder(false) instanceof VoteMenu menu) {
			openMenus.remove(event.getPlayer().getUniqueId(), menu);
		}
	}

	/** Index of the winning option: the most votes, a random leader on ties (all options tie when nobody voted). */
	static int pickWinner(int[] counts, Random random) {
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
	static boolean rerollWins(int[] counts, int rerollVotes) {
		for (int count : counts) {
			if (count >= rerollVotes) {
				return false;
			}
		}
		return rerollVotes > 0;
	}

	/** Menu slot of option {@code index} out of {@code count}: centered in the middle row, one slot apart. */
	static int optionSlot(int index, int count) {
		return 13 - (count - 1) + index * 2;
	}

	private int optionAtSlot(int slot) {
		if (slot == REROLL_SLOT && canReroll()) {
			return REROLL_OPTION;
		}
		for (int i = 0; i < options.size(); i++) {
			if (optionSlot(i, options.size()) == slot) {
				return i + 1;
			}
		}
		return -1;
	}

	private VoteResult recordVote(Player player, int optionNumber) {
		if (!isActive()) {
			return VoteResult.NOT_ACTIVE;
		}
		if (!voters.contains(player.getUniqueId())) {
			return VoteResult.NOT_PARTICIPANT;
		}
		if (optionNumber == REROLL_OPTION ? !canReroll() : optionNumber < 1 || optionNumber > options.size()) {
			return VoteResult.INVALID_OPTION;
		}
		votes.put(player.getUniqueId(), optionNumber - 1);
		if (allVotersVoted()) {
			Bukkit.getScheduler().runTask(plugin, this::finishIfActive);
		}
		refreshMenus();
		return VoteResult.ACCEPTED;
	}

	private int[] counts() {
		int[] counts = new int[options.size()];
		for (int index : votes.values()) {
			if (index != REROLL_INDEX) {
				counts[index]++;
			}
		}
		return counts;
	}

	private int rerollVotes() {
		int count = 0;
		for (int index : votes.values()) {
			if (index == REROLL_INDEX) {
				count++;
			}
		}
		return count;
	}

	private boolean allVotersVoted() {
		boolean anyOnline = false;
		for (UUID voter : voters) {
			Player player = Bukkit.getPlayer(voter);
			if (player == null || !player.isOnline()) {
				continue;
			}
			anyOnline = true;
			if (!votes.containsKey(voter)) {
				return false;
			}
		}
		return anyOnline;
	}

	private void finishIfActive() {
		// Votes may have been cleared by a reroll since this was scheduled.
		if (isActive() && allVotersVoted()) {
			finish();
		}
	}

	private void reroll() {
		rerollsLeft--;
		setOptions(nextOptions);
		for (Player player : Bukkit.getOnlinePlayers()) {
			player.sendMessage(Messages.get(languageService.getLanguage(player), Messages.MessageKey.VOTE_REROLLED));
		}
		for (UUID voter : voters) {
			Player player = Bukkit.getPlayer(voter);
			if (player != null) {
				sendChatOptions(player);
				openMenu(player);
			}
		}
	}

	private void finish() {
		int[] counts = counts();
		if (canReroll() && rerollWins(counts, rerollVotes())) {
			reroll();
			return;
		}
		if (task != null) {
			task.cancel();
			task = null;
		}
		int winnerIndex = pickWinner(counts, random);
		Material winner = options.get(winnerIndex);
		closeMenus();

		for (Player player : Bukkit.getOnlinePlayers()) {
			LanguageService.Language lang = languageService.getLanguage(player);
			player.sendMessage(Component.text()
					.append(Messages.get(lang, Messages.MessageKey.VOTE_RESULT))
					.append(itemName(winner).color(NamedTextColor.AQUA))
					.append(Messages.get(lang, Messages.MessageKey.VOTE_RESULT_VOTES, counts[winnerIndex]))
					.build());
		}
		result.complete(winner);
	}

	private void fillMenu(VoteMenu menu, Player player) {
		Inventory inventory = menu.getInventory();
		ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
		filler.editMeta(meta -> meta.setHideTooltip(true));
		for (int slot = 0; slot < MENU_SIZE; slot++) {
			inventory.setItem(slot, filler);
		}
		updateMenu(menu, player);
	}

	private void updateMenu(VoteMenu menu, Player player) {
		LanguageService.Language lang = languageService.getLanguage(player);
		Integer chosen = votes.get(player.getUniqueId());
		int[] counts = counts();
		Inventory inventory = menu.getInventory();
		for (int i = 0; i < options.size(); i++) {
			boolean isChosen = chosen != null && chosen == i;
			ItemStack item = new ItemStack(options.get(i));
			int votesForItem = counts[i];
			item.editMeta(meta -> {
				meta.displayName(itemName(item.getType())
						.color(isChosen ? NamedTextColor.GREEN : NamedTextColor.AQUA)
						.decoration(TextDecoration.BOLD, isChosen));
				meta.lore(List.of(
						plain(Messages.get(lang, Messages.MessageKey.VOTE_MENU_VOTES, votesForItem)),
						Component.empty(),
						plain(Messages.get(lang, isChosen ? Messages.MessageKey.VOTE_MENU_YOUR_CHOICE : Messages.MessageKey.VOTE_MENU_CLICK))));
				meta.setEnchantmentGlintOverride(isChosen ? Boolean.TRUE : null);
			});
			inventory.setItem(optionSlot(i, options.size()), item);
		}

		if (canReroll()) {
			boolean isChosen = chosen != null && chosen == REROLL_INDEX;
			ItemStack reroll = new ItemStack(Material.ENDER_PEARL);
			reroll.editMeta(meta -> {
				meta.displayName(plain(Messages.get(lang, Messages.MessageKey.VOTE_REROLL))
						.decoration(TextDecoration.BOLD, isChosen));
				meta.lore(List.of(
						plain(Messages.get(lang, Messages.MessageKey.VOTE_MENU_VOTES, rerollVotes())),
						plain(Messages.get(lang, Messages.MessageKey.VOTE_REROLL_LEFT, rerollsLeft)),
						Component.empty(),
						plain(Messages.get(lang, isChosen ? Messages.MessageKey.VOTE_MENU_YOUR_CHOICE : Messages.MessageKey.VOTE_MENU_CLICK))));
				meta.setEnchantmentGlintOverride(isChosen ? Boolean.TRUE : null);
			});
			inventory.setItem(REROLL_SLOT, reroll);
		}

		ItemStack timer = new ItemStack(Material.CLOCK, Math.max(1, Math.min(64, secondsLeft)));
		timer.editMeta(meta -> {
			meta.displayName(plain(Messages.get(lang, Messages.MessageKey.VOTE_MENU_TIMER, Math.max(0, secondsLeft))));
			meta.lore(List.of(plain(Messages.get(lang, Messages.MessageKey.VOTE_MENU_HINT))));
		});
		inventory.setItem(TIMER_SLOT, timer);
	}

	private void refreshMenus() {
		for (Map.Entry<UUID, VoteMenu> entry : openMenus.entrySet()) {
			Player player = Bukkit.getPlayer(entry.getKey());
			if (player != null) {
				updateMenu(entry.getValue(), player);
			}
		}
	}

	private void closeMenus() {
		for (Map.Entry<UUID, VoteMenu> entry : new ArrayList<>(openMenus.entrySet())) {
			Player player = Bukkit.getPlayer(entry.getKey());
			if (player != null && isViewing(player, entry.getValue())) {
				player.closeInventory(InventoryCloseEvent.Reason.PLUGIN);
			}
		}
		openMenus.clear();
	}

	private static boolean isViewing(Player player, VoteMenu menu) {
		return player.getOpenInventory().getTopInventory() == menu.getInventory();
	}

	private void sendChatOptions(Player player) {
		long chatSession = session;
		LanguageService.Language lang = languageService.getLanguage(player);
		TextComponent.Builder line = Component.text()
				.append(Messages.get(lang, Messages.MessageKey.VOTE_STARTED, durationSeconds));
		for (int i = 0; i < options.size(); i++) {
			line.append(chatButton(itemName(options.get(i)).color(NamedTextColor.AQUA),
					Messages.get(lang, Messages.MessageKey.VOTE_BUTTON_TOOLTIP), chatSession, i + 1));
		}
		if (canReroll()) {
			line.append(chatButton(Messages.get(lang, Messages.MessageKey.VOTE_REROLL),
					Messages.get(lang, Messages.MessageKey.VOTE_REROLL_TOOLTIP), chatSession, REROLL_OPTION));
		}
		player.sendMessage(line.build());
	}

	private Component chatButton(Component label, Component tooltip, long chatSession, int optionNumber) {
		return Component.text(" ")
				.append(Component.text("[", NamedTextColor.GRAY)
						.append(label)
						.append(Component.text("]", NamedTextColor.GRAY))
						.hoverEvent(HoverEvent.showText(tooltip))
						.clickEvent(ClickEvent.callback(audience -> {
							if (audience instanceof Player clicker) {
								voteFromCallback(clicker, chatSession, optionNumber);
							}
						}, callbackOptions())));
	}

	private void voteFromCallback(Player player, long callbackSession, int optionNumber) {
		if (callbackSession != session) {
			LanguageService.Language lang = languageService.getLanguage(player);
			player.sendMessage(Messages.get(lang, isActive() ? Messages.MessageKey.VOTE_OUTDATED : Messages.MessageKey.VOTE_NOT_ACTIVE));
			return;
		}
		sendFailure(player, vote(player, optionNumber));
	}

	public void sendFailure(Player player, VoteResult voteResult) {
		LanguageService.Language lang = languageService.getLanguage(player);
		switch (voteResult) {
			case NOT_ACTIVE -> player.sendMessage(Messages.get(lang, Messages.MessageKey.VOTE_NOT_ACTIVE));
			case NOT_PARTICIPANT -> player.sendMessage(Messages.get(lang, Messages.MessageKey.VOTE_NOT_PARTICIPANT));
			case INVALID_OPTION -> player.sendMessage(Messages.get(lang, Messages.MessageKey.VOTE_INVALID_OPTION, options.size()));
			case ACCEPTED -> { }
		}
	}

	private ClickCallback.Options callbackOptions() {
		return ClickCallback.Options.builder()
				.uses(ClickCallback.UNLIMITED_USES)
				.lifetime(Duration.ofSeconds(durationSeconds + 60L))
				.build();
	}

	private static Component plain(Component component) {
		return component.decoration(TextDecoration.ITALIC, false);
	}

	private static Component itemName(Material item) {
		return Component.translatable(item.translationKey());
	}
}
