package net.dagger.randomitemminigame;

import net.dagger.randomitemminigame.game.GameState;
import net.dagger.randomitemminigame.game.Role;
import net.dagger.randomitemminigame.service.CommandService;
import net.dagger.randomitemminigame.service.GameInfoService;
import net.dagger.randomitemminigame.service.ItemService;
import net.dagger.randomitemminigame.service.LanguageService;
import net.dagger.randomitemminigame.service.LivesService;
import net.dagger.randomitemminigame.service.Messages;
import net.dagger.randomitemminigame.service.ParticipantTracker;
import net.dagger.randomitemminigame.service.ProtectionService;
import net.dagger.randomitemminigame.service.RelocationService;
import net.dagger.randomitemminigame.service.RoleService;
import net.dagger.randomitemminigame.service.RoundSettings;
import net.dagger.randomitemminigame.service.ScoreboardService;
import net.dagger.randomitemminigame.service.SwapService;
import net.dagger.randomitemminigame.service.TeleportService;
import net.dagger.randomitemminigame.service.TimerService;
import net.dagger.randomitemminigame.service.VoteService;
import net.dagger.randomitemminigame.service.WinCountService;
import net.dagger.randomitemminigame.service.WinService;
import net.dagger.randomitemminigame.service.WorldService;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import java.util.stream.Collectors;

public class LootRushGameManager implements Listener, CommandExecutor, TabCompleter {
	private static final int COUNTDOWN_SECONDS = 10;

	private final JavaPlugin plugin;
	private final LanguageService languageService;
	private final RoleService roleService;
	private final TeleportService teleportService;
	private final SwapService swapService;
	private final ItemService itemService;
	private final LivesService livesService;
	private final ScoreboardService scoreboardService;
	private final TimerService timerService;
	private final WinService winService;
	private final WinCountService winCountService;
	private final WorldService worldService;
	private final CommandService commandService;
	private final GameInfoService gameInfoService;
	private final VoteService voteService;
	private final VoteService.Settings voteSettings;
	private final RoundSettings roundSettings;
	private final ParticipantTracker participants;
	private final ProtectionService protectionService;
	private final RelocationService relocationService;
	private boolean debugEnabled = false;

	private GameState state = GameState.IDLE;
	private Material targetItem;
	private BukkitRunnable countdownTask;
	private BukkitRunnable monitorTask;
	/** Changes with every start and end of a round, so late callbacks can tell that theirs is over. */
	private int roundId;
	private boolean relocating;

	public LootRushGameManager(JavaPlugin plugin, List<String> bannedItems, int swapIntervalSeconds, int minScatterCoord, int maxScatterCoord,
			VoteService.Settings voteSettings, RoundSettings roundSettings) {
		this.plugin = plugin;
		this.voteSettings = voteSettings;
		this.roundSettings = roundSettings;
		this.participants = new ParticipantTracker(roundSettings.rejoinSeconds());
		this.protectionService = new ProtectionService(plugin);
		this.languageService = new LanguageService();
		this.roleService = new RoleService(languageService);
		this.itemService = new ItemService(bannedItems);
		this.livesService = new LivesService();
		this.scoreboardService = new ScoreboardService(languageService);
		this.timerService = new TimerService(plugin, scoreboardService);
		this.winService = new WinService(roleService);
		this.winCountService = new WinCountService(plugin, languageService);
		this.worldService = new WorldService();
		this.gameInfoService = new GameInfoService(languageService);
		this.voteService = new VoteService(plugin, languageService);
		Bukkit.getPluginManager().registerEvents(voteService, plugin);
		this.teleportService = new TeleportService(plugin, languageService, protectionService, participants::isParticipant,
				minScatterCoord, maxScatterCoord);
		this.relocationService = new RelocationService(languageService, participants::ids, roundSettings, this::startRelocation);
		this.swapService = new SwapService(
				plugin,
				languageService,
				protectionService,
				() -> state == GameState.ACTIVE && targetItem != null && !relocating,
				this::getOnlineParticipants,
				this::broadcastToParticipants,
				gameInfoService::setProgress,
				swapIntervalSeconds);
		this.commandService = new CommandService(
				languageService,
				this::handleStart,
				this::handleStop,
				this::handleStatus,
				this::handleSkip,
				this::handleDebug,
				args -> handleRole(args.sender, args.args),
				args -> handleLang(args.sender, args.args),
				args -> handleBanlist(args.sender, args.args),
				args -> handleVote(args.sender, args.args),
				args -> handleRelocate(args.sender, args.args),
				() -> itemService.getBannedItems());
		Bukkit.getScheduler().runTask(plugin, () -> winCountService.updateTabListForAll());
	}

	@Override
	public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
		return commandService.execute(sender, command, label, args);
	}

	@Override
	public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
		return commandService.onTabComplete(sender, command, alias, args);
	}

	private void handleStart(CommandSender sender) {
		LanguageService.Language lang = getLanguage(sender);
		if (state != GameState.IDLE) {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.GAME_ALREADY_RUNNING));
			return;
		}

		List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
		List<Player> players = online.stream()
				.filter(player -> roleService.getRole(player) == Role.PLAYER)
				.collect(Collectors.toList());
		List<Player> spectators = online.stream()
				.filter(player -> roleService.getRole(player) == Role.SPECTATOR)
				.collect(Collectors.toList());

		if (players.isEmpty()) {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.NO_PLAYERS));
			return;
		}

		List<Material> voteOptions = voteSettings.enabled()
				? itemService.pickRandomItems(voteSettings.options())
				: List.of();
		boolean voting = voteOptions.size() >= 2;
		targetItem = null;
		state = GameState.COUNTDOWN;
		int round = ++roundId;
		participants.start(players.stream()
				.map(player -> new ParticipantTracker.Member(player.getUniqueId(), player.getName()))
				.toList());
		spectators.forEach(player -> participants.addOutsider(player.getUniqueId()));
		roleService.prepareSpectators(spectators);
		try {
			worldService.setWorldStateForLoading();
		} catch (Exception e) {
			plugin.getLogger().log(Level.WARNING, "Failed to apply loading world state, continuing with defaults", e);
		}
		worldService.setSafetyBorder();

		for (Player player : online) {
			player.teleport(player.getWorld().getSpawnLocation());
			player.getInventory().clear();
			player.getInventory().setArmorContents(new ItemStack[] { null, null, null, null });
			player.getInventory().setItemInOffHand(null);
		}

		livesService.initializeLives(players);
		scoreboardService.createScoreboard(livesService.getAllLives());
		startMonitorTask();

		// With voting, players stay at spawn until the target is chosen; chunks load meanwhile.
		CompletableFuture<Void> targetChosen;
		if (voting) {
			targetChosen = voteService.start(players, voteOptions, voteSettings,
					shown -> itemService.pickRandomItems(voteSettings.options(), shown))
					.thenAccept(this::announceTarget);
		} else {
			announceTarget(itemService.pickRandomItem());
			targetChosen = CompletableFuture.completedFuture(null);
		}

		teleportService.scatterPlayers(participants.members(), targetChosen, false).whenComplete((ignored, throwable) -> Bukkit.getScheduler().runTask(plugin, () -> {
			if (round != roundId || state != GameState.COUNTDOWN) {
				return;
			}

			if (throwable != null) {
				plugin.getLogger().severe("Не удалось телепортировать игроков: " + throwable.getMessage());
				handleStop(sender);
				return;
			}

			winService.removeTargetItemFromPlayers(getOnlineParticipants(), targetItem);
			worldService.setWorldStateActive();
			worldService.resetBorder();
			gameInfoService.showTargetItem(targetItem);
			startCountdown();
		}));
	}

	private void handleStop(CommandSender sender) {
		LanguageService.Language lang = getLanguage(sender);
		if (state == GameState.IDLE) {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.GAME_ALREADY_STOPPED));
			return;
		}

		stopRound();
		broadcast(Messages.MessageKey.GAME_STOPPED);
	}

	private void stopRound() {
		cancelCountdown();
		cancelMonitor();
		timerService.cancel();
		timerService.updateState(GameState.IDLE);
		swapService.stop();
		voteService.cancel();
		stopRelocation();
		teleportService.cancel();
		livesService.clear();
		scoreboardService.clear();
		resetPlayersAfterGame();
		state = GameState.IDLE;
		targetItem = null;
		gameInfoService.hide();
		worldService.setWorldStateAfterGame();
		worldService.resetBorder();
	}

	private void handleSkip(CommandSender sender) {
		LanguageService.Language lang = getLanguage(sender);
		if (state == GameState.IDLE) {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.GAME_NOT_ACTIVE));
			return;
		}

		if (targetItem == null) {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.NO_CURRENT_ITEM));
			return;
		}

		targetItem = itemService.pickRandomItem();
		gameInfoService.updateTargetItem(targetItem);

		winService.removeTargetItemFromPlayers(winService.getAlivePlayers(), targetItem);

		for (Player player : Bukkit.getOnlinePlayers()) {
			LanguageService.Language playerLang = languageService.getLanguage(player);
			player.sendMessage(Component.text()
					.append(Messages.get(playerLang, Messages.MessageKey.ITEM_SKIPPED))
					.append(Messages.get(playerLang, Messages.MessageKey.NEW_ITEM))
					.append(formatMaterial(targetItem).color(NamedTextColor.AQUA))
					.build());
		}
		LanguageService.Language defaultLang = languageService.getDefaultLanguage();
		Bukkit.getConsoleSender().sendMessage(Component.text()
				.append(Messages.get(defaultLang, Messages.MessageKey.ITEM_SKIPPED))
				.append(Messages.get(defaultLang, Messages.MessageKey.NEW_ITEM))
				.append(formatMaterial(targetItem).color(NamedTextColor.AQUA))
				.build());
	}

	private void handleStatus(CommandSender sender) {
		LanguageService.Language lang = getLanguage(sender);
		if (state == GameState.IDLE) {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.GAME_NOT_STARTED));
		} else if (state == GameState.COUNTDOWN && voteService.isActive()) {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.VOTE_IN_PROGRESS));
		} else if (state == GameState.COUNTDOWN) {
			sender.sendMessage(Component.text()
					.append(Messages.get(lang, Messages.MessageKey.COUNTDOWN_IN_PROGRESS))
					.append(formatMaterial(targetItem).color(NamedTextColor.AQUA))
					.build());
		} else {
			sender.sendMessage(Component.text()
					.append(Messages.get(lang, Messages.MessageKey.GAME_ACTIVE))
					.append(formatMaterial(targetItem).color(NamedTextColor.AQUA))
					.build());
		}
	}

	private void handleDebug(CommandSender sender) {
		debugEnabled = !debugEnabled;
		teleportService.setDebugEnabled(debugEnabled);
		LanguageService.Language lang = getLanguage(sender);
		if (debugEnabled) {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.DEBUG_ENABLED));
		} else {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.DEBUG_DISABLED));
		}
	}

	private void handleRole(CommandSender sender, String[] args) {
		LanguageService.Language lang = getLanguage(sender);
		if (!sender.hasPermission("lootrush.admin")) {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.NO_PERMISSION_ROLE));
			return;
		}

		if (!(sender instanceof Player) && args.length < 3) {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.ROLE_USAGE));
			return;
		}

		if (args.length < 2) {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.ROLE_USAGE));
			return;
		}

		String roleName = args[1].toLowerCase(Locale.ROOT);
		Role newRole;
		if ("player".equals(roleName)) {
			newRole = Role.PLAYER;
		} else if ("spectator".equals(roleName)) {
			newRole = Role.SPECTATOR;
		} else {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.UNKNOWN_ROLE));
			return;
		}

		List<Player> targets = new ArrayList<>();
		if (args.length >= 3) {
			String selector = args[2];
			if (selector.startsWith("@")) {
				try {
					List<Entity> entities = Bukkit.selectEntities(sender, selector);
					for (Entity entity : entities) {
						if (entity instanceof Player player) {
							targets.add(player);
						}
					}
					if (targets.isEmpty()) {
						sender.sendMessage(Messages.get(lang, Messages.MessageKey.SELECTOR_NO_PLAYERS, selector));
						return;
					}
				} catch (IllegalArgumentException e) {
					sender.sendMessage(Messages.get(lang, Messages.MessageKey.INVALID_SELECTOR, e.getMessage()));
					return;
				}
			} else {
				Player target = Bukkit.getPlayer(selector);
				if (target == null) {
					sender.sendMessage(Messages.get(lang, Messages.MessageKey.PLAYER_NOT_FOUND, selector));
					return;
				}
				targets.add(target);
			}
		} else if (sender instanceof Player self) {
			targets.add(self);
		} else {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.NEED_PLAYER_OR_SELECTOR));
			return;
		}

		for (Player target : targets) {
			roleService.setRole(target, newRole);
			updateRoundMembership(target, newRole);
			if (!sender.equals(target)) {
				LanguageService.Language targetLang = languageService.getLanguage(target);
				target.sendMessage(Messages.get(targetLang, Messages.MessageKey.ROLE_SET_BY_ADMIN, roleName));
			}
		}

		if (targets.size() == 1) {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.ROLE_SET_SINGLE, roleName, targets.get(0).getName()));
		} else {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.ROLE_SET_MULTIPLE, roleName, targets.size()));
		}
	}

	/** An admin can add a player to a running round or take them out of it. */
	private void updateRoundMembership(Player player, Role role) {
		if (state == GameState.IDLE) {
			return;
		}
		if (role == Role.PLAYER) {
			participants.add(player.getUniqueId(), player.getName());
			livesService.ensureAlive(player);
			scoreboardService.updateAllPlayersLives(livesService.getAllLives());
		} else {
			participants.remove(player.getUniqueId());
			voteService.removeVoter(player.getUniqueId());
		}
	}

	private void handleRelocate(CommandSender sender, String[] args) {
		LanguageService.Language lang = getLanguage(sender);
		if (!(sender instanceof Player player)) {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.VOTE_NOT_PARTICIPANT));
			return;
		}
		String answer = args.length < 2 ? "" : args[1].toLowerCase(Locale.ROOT);
		if (!answer.equals("yes") && !answer.equals("no")) {
			player.sendMessage(Messages.get(lang, Messages.MessageKey.RELOCATE_USAGE));
			return;
		}
		relocationService.vote(player, answer.equals("yes"));
	}

	private void startRelocation() {
		relocating = true;
		int round = roundId;
		broadcastToParticipants(Messages.MessageKey.RELOCATE_PASSED);
		teleportService.scatterPlayers(participants.members(), CompletableFuture.completedFuture(null), true)
				.whenComplete((ignored, throwable) -> Bukkit.getScheduler().runTask(plugin, () -> {
					if (round != roundId || state != GameState.ACTIVE) {
						return;
					}
					if (throwable != null) {
						plugin.getLogger().log(Level.WARNING, "Не удалось найти новые локации", throwable);
					}
					relocating = false;
					long now = System.currentTimeMillis();
					swapService.start(now);
					relocationService.schedule(now);
					broadcastToParticipants(throwable == null
							? Messages.MessageKey.RELOCATE_DONE
							: Messages.MessageKey.RELOCATE_FAILED);
				}));
	}

	private void stopRelocation() {
		roundId++;
		relocating = false;
		relocationService.stop();
	}

	private void handleLang(CommandSender sender, String[] args) {
		LanguageService.Language lang = getLanguage(sender);
		if (args.length < 2) {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.LANG_USAGE));
			return;
		}

		String langCode = args[1].toLowerCase(Locale.ROOT);
		LanguageService.Language newLang = LanguageService.Language.fromCode(langCode);

		if (!langCode.equals("ru") && !langCode.equals("en") && !langCode.equals("ua")) {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.UNKNOWN_LANGUAGE));
			return;
		}

		if (sender instanceof Player player) {
			LanguageService.Language oldLang = languageService.getLanguage(player);
			languageService.setLanguage(player, newLang);
			teleportService.onPlayerLanguageChanged(player, oldLang, newLang);
			gameInfoService.updateLanguage(player, oldLang, newLang);
			voteService.updateLanguage(player);
			scoreboardService.updateLanguage(player, newLang);
			winCountService.updateTabListForAll();
			String langName;
			if (newLang == LanguageService.Language.EN) {
				langName = "English";
			} else if (newLang == LanguageService.Language.UK) {
				langName = "Українська";
			} else {
				langName = "Русский";
			}
			sender.sendMessage(Messages.get(newLang, Messages.MessageKey.LANGUAGE_SET, langName));
		} else {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.CURRENT_LANGUAGE,
					languageService.getDefaultLanguage().getCode()));
		}
	}

	private void handleBanlist(CommandSender sender, String[] args) {
		LanguageService.Language lang = getLanguage(sender);
		if (!sender.hasPermission("lootrush.admin")) {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.NO_PERMISSION_ROLE));
			return;
		}

		if (args.length == 1) {
			List<String> banned = itemService.getBannedItems();
			if (banned.isEmpty()) {
				sender.sendMessage(Messages.get(lang, Messages.MessageKey.BANLIST_EMPTY));
				return;
			}
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.BANLIST_HEADER, banned.size()));
			for (String entry : banned) {
				sender.sendMessage(Messages.get(lang, Messages.MessageKey.BANLIST_ENTRY, entry));
			}
			return;
		}

		if (args.length < 3) {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.BANLIST_USAGE));
			return;
		}

		String action = args[1].toLowerCase(Locale.ROOT);
		String entry = args[2];
		boolean changed;
		if ("add".equals(action)) {
			changed = itemService.addBannedItem(entry);
			if (changed) {
				updateConfigBanList();
				sender.sendMessage(Messages.get(lang, Messages.MessageKey.BANLIST_ADDED, normalizeBanlistEntry(entry)));
			} else {
				sender.sendMessage(Messages.get(lang, Messages.MessageKey.BANLIST_ADD_FAILED, entry));
			}
			return;
		}
		if ("remove".equals(action)) {
			changed = itemService.removeBannedItem(entry);
			if (changed) {
				updateConfigBanList();
				sender.sendMessage(Messages.get(lang, Messages.MessageKey.BANLIST_REMOVED, normalizeBanlistEntry(entry)));
			} else {
				sender.sendMessage(Messages.get(lang, Messages.MessageKey.BANLIST_REMOVE_FAILED, entry));
			}
			return;
		}

		sender.sendMessage(Messages.get(lang, Messages.MessageKey.BANLIST_USAGE));
	}

	private String normalizeBanlistEntry(String raw) {
		String trimmed = raw.trim();
		if (trimmed.regionMatches(true, 0, "REGEX:", 0, 6)) {
			return "REGEX:" + trimmed.substring(6);
		}
		return trimmed.toUpperCase(Locale.ROOT);
	}

	private void updateConfigBanList() {
		plugin.getConfig().set("banned-items", itemService.getBannedItems());
		plugin.saveConfig();
	}

	private LanguageService.Language getLanguage(CommandSender sender) {
		if (sender instanceof Player player) {
			return languageService.getLanguage(player);
		}
		return languageService.getDefaultLanguage();
	}

	@EventHandler
	public void onPlayerJoin(PlayerJoinEvent event) {
		// An empty server may pause its ticks, so time can run out without anyone noticing until the join.
		dropAbsent(System.currentTimeMillis());
		gameInfoService.addPlayer(event.getPlayer());
		voteService.onPlayerJoin(event.getPlayer());
		protectionService.onPlayerJoin(event.getPlayer());
		boolean returned = participants.onJoin(event.getPlayer().getUniqueId());
		if (state == GameState.ACTIVE || state == GameState.COUNTDOWN) {
			scoreboardService.addViewer(event.getPlayer(), livesService.getAllLives());
			scoreboardService.updateAllPlayersLives(livesService.getAllLives());
		}
		winCountService.updateTabListForAll();
		// Teleports and game mode changes are safer once the player is fully in the world.
		Bukkit.getScheduler().runTask(plugin, () -> joinRound(event.getPlayer(), returned));
	}

	private void joinRound(Player player, boolean returned) {
		if (!player.isOnline()) {
			return;
		}
		UUID id = player.getUniqueId();
		if (participants.consumeReset(id)) {
			resetPlayer(player);
		}
		if (state == GameState.IDLE) {
			return;
		}
		if (participants.isParticipant(id)) {
			if (returned) {
				broadcast(Messages.MessageKey.PLAYER_RETURNED, player.getName());
			}
			teleportService.deliverPending(player);
			relocationService.onParticipantReturned(player);
			return;
		}
		LanguageService.Language lang = languageService.getLanguage(player);
		if (roleService.getRole(player) == Role.SPECTATOR) {
			roleService.prepareSpectators(List.of(player));
			if (participants.isTimedOut(id)) {
				player.sendMessage(Messages.get(lang, Messages.MessageKey.REJOIN_TOO_LATE));
			}
		} else {
			roleService.setRole(player, Role.SPECTATOR);
			player.sendMessage(Messages.get(lang, Messages.MessageKey.LATE_JOIN));
		}
		participants.addOutsider(id);
	}

	@EventHandler
	public void onPlayerQuit(PlayerQuitEvent event) {
		gameInfoService.removePlayer(event.getPlayer());
		voteService.onPlayerQuit(event.getPlayer());
		scoreboardService.removePlayer(event.getPlayer());
		protectionService.onPlayerQuit(event.getPlayer());
		if (participants.onQuit(event.getPlayer().getUniqueId(), System.currentTimeMillis()) && roundSettings.rejoinSeconds() > 0) {
			int seconds = roundSettings.rejoinSeconds();
			broadcast(Messages.MessageKey.PLAYER_LEFT_ROUND, event.getPlayer().getName(),
					String.format("%d:%02d", seconds / 60, seconds % 60));
		}
	}

	@EventHandler
	public void onEntityDamage(EntityDamageEvent event) {
		if (event.getEntity() instanceof Player player) {
			if (player.isMarkedInvulnerable() ||(state == GameState.COUNTDOWN && roleService.getRole(player) == Role.PLAYER)) {
				event.setCancelled(true);
			}
		}
	}

	@EventHandler
	public void onPlayerMove(PlayerMoveEvent event) {
		if (state != GameState.COUNTDOWN) {
			return;
		}

		Player player = event.getPlayer();
		if (roleService.getRole(player) != Role.PLAYER) {
			return;
		}

		if (countdownTask == null) {
			return;
		}

		if (event.hasChangedBlock()) {
			Location from = event.getFrom();
			Location to = event.getTo();

			if (to.getX() != from.getX() || to.getY() != from.getY() || to.getZ() != from.getZ()) {
				event.setTo(new Location(from.getWorld(), from.getX(), from.getY(), from.getZ(), to.getYaw(), to.getPitch()));
			}
		}
	}

	@EventHandler
	public void onBlockBreak(BlockBreakEvent event) {
		if (state == GameState.COUNTDOWN && roleService.getRole(event.getPlayer()) == Role.PLAYER) {
			event.setCancelled(true);
		}
	}

	@EventHandler
	public void onItemPickup(EntityPickupItemEvent event) {
		if (state != GameState.ACTIVE) {
			return;
		}

		Entity entity = event.getEntity();
		if (!(entity instanceof Player player)) {
			return;
		}

		org.bukkit.inventory.ItemStack stack = event.getItem().getItemStack();
		if (targetItem != null && stack.getType() == targetItem) {
			handlePotentialWin(player);
		}
	}

	@EventHandler
	public void onPlayerDeath(PlayerDeathEvent event) {
		if (state != GameState.ACTIVE) {
			return;
		}

		Player player = event.getEntity();
		if (roleService.getRole(player) != Role.PLAYER) {
			return;
		}

		int lives = livesService.decreaseLives(player);
		LanguageService.Language lang = languageService.getLanguage(player);

		scoreboardService.updateAllPlayersLives(livesService.getAllLives());

		if (!livesService.hasLives(player)) {
			roleService.setRole(player, Role.SPECTATOR);
			participants.remove(player.getUniqueId());
			player.sendMessage(Messages.get(lang, Messages.MessageKey.NO_LIVES_LEFT));
			broadcastToParticipants(Messages.MessageKey.PLAYER_OUT, player.getName());
		} else {
			player.sendMessage(Messages.get(lang, Messages.MessageKey.LIVES_REMAINING, lives, LivesService.getMaxLives()));
		}
	}


	private void startCountdown() {
		cancelCountdown();
		countdownTask = new BukkitRunnable() {
			private int secondsLeft = COUNTDOWN_SECONDS;

			@Override
			public void run() {
				if (secondsLeft <= 0) {
					for (Player player : Bukkit.getOnlinePlayers()) {
						LanguageService.Language playerLang = languageService.getLanguage(player);
						player.sendMessage(Component.text()
								.append(Messages.get(playerLang, Messages.MessageKey.START_GOOD_LUCK))
								.append(formatMaterial(targetItem).color(NamedTextColor.AQUA))
								.build());
					}
					LanguageService.Language defaultLang = languageService.getDefaultLanguage();
					Bukkit.getConsoleSender().sendMessage(Component.text()
							.append(Messages.get(defaultLang, Messages.MessageKey.START_GOOD_LUCK))
							.append(formatMaterial(targetItem).color(NamedTextColor.AQUA))
							.build());
					state = GameState.ACTIVE;
					long gameStartTime = System.currentTimeMillis();
					timerService.updateState(state);
					timerService.start(gameStartTime, state);
					swapService.start(gameStartTime);
					relocationService.schedule(gameStartTime);
					cancel();
					countdownTask = null;
					return;
				}

				broadcast(Messages.MessageKey.START_IN_SECONDS, secondsLeft);
				secondsLeft--;
			}
		};
		countdownTask.runTaskTimer(plugin, 0L, 20L);
	}

	private void startMonitorTask() {
		cancelMonitor();
		monitorTask = new BukkitRunnable() {
			@Override
			public void run() {
				monitorRound();
			}
		};
		monitorTask.runTaskTimer(plugin, 20L, 20L);
	}

	/** Takes out of the round those who did not come back in time. */
	private void dropAbsent(long now) {
		for (ParticipantTracker.Member member : participants.expire(now)) {
			roleService.markSpectator(member.id());
			livesService.removePlayer(member.id());
			voteService.removeVoter(member.id());
			broadcast(Messages.MessageKey.PLAYER_TIMED_OUT, member.name());
		}
	}

	private void monitorRound() {
		if (state == GameState.IDLE) {
			return;
		}
		long now = System.currentTimeMillis();
		dropAbsent(now);
		if (participants.isEmpty()) {
			stopRound();
			broadcast(Messages.MessageKey.ROUND_NO_PLAYERS);
			return;
		}
		if (state != GameState.ACTIVE || targetItem == null) {
			return;
		}

		for (Player player : Bukkit.getOnlinePlayers()) {
			if (handlePotentialWin(player)) {
				return;
			}
		}
		checkLastPlayerStanding();
		if (state == GameState.ACTIVE) {
			relocationService.tick(now);
		}
	}

	private void cancelCountdown() {
		if (countdownTask != null) {
			countdownTask.cancel();
			countdownTask = null;
		}
	}

	private void cancelMonitor() {
		if (monitorTask != null) {
			monitorTask.cancel();
			monitorTask = null;
		}
	}

	private void endGameWithWinner(Player winner) {
		if (state == GameState.IDLE) {
			return;
		}

		state = GameState.IDLE;
		cancelCountdown();
		cancelMonitor();
		timerService.cancel();
		timerService.updateState(GameState.IDLE);
		swapService.stop();
		stopRelocation();
		teleportService.cancel();
		livesService.clear();
		scoreboardService.clear();
		gameInfoService.hide();
		winCountService.addWin(winner);
		winCountService.updateTabListForAll();
		for (Player player : Bukkit.getOnlinePlayers()) {
			LanguageService.Language playerLang = languageService.getLanguage(player);
			player.sendMessage(Component.text()
					.append(Messages.get(playerLang, Messages.MessageKey.PLAYER_WON))
					.append(Component.text(winner.getName(), NamedTextColor.GREEN))
					.append(Messages.get(playerLang, Messages.MessageKey.OBTAINED_FIRST))
					.append(formatMaterial(targetItem).color(NamedTextColor.AQUA))
					.append(Messages.get(playerLang, Messages.MessageKey.AND_WON))
					.build());
		}
		LanguageService.Language defaultLang = languageService.getDefaultLanguage();
		Bukkit.getConsoleSender().sendMessage(Component.text()
				.append(Messages.get(defaultLang, Messages.MessageKey.PLAYER_WON))
				.append(Component.text(winner.getName(), NamedTextColor.GREEN))
				.append(Messages.get(defaultLang, Messages.MessageKey.OBTAINED_FIRST))
				.append(formatMaterial(targetItem).color(NamedTextColor.AQUA))
				.append(Messages.get(defaultLang, Messages.MessageKey.AND_WON))
				.build());
		resetPlayersAfterGame();
		worldService.setWorldStateAfterGame();
		worldService.resetBorder();
		playSoundForAll(Sound.ENTITY_WITHER_DEATH, SoundCategory.MASTER, 1.5f, 0.8f);
		targetItem = null;
	}

	private void announceTarget(Material item) {
		if (state != GameState.COUNTDOWN) {
			return;
		}
		targetItem = item;
		broadcast(Messages.MessageKey.RANDOM_ITEM_HEADER);
		for (Player player : Bukkit.getOnlinePlayers()) {
			LanguageService.Language playerLang = languageService.getLanguage(player);
			player.sendMessage(Component.text()
					.append(Messages.get(playerLang, Messages.MessageKey.NEED_TO_OBTAIN))
					.append(formatMaterial(targetItem).color(NamedTextColor.AQUA))
					.build());
		}
		LanguageService.Language defaultLang = languageService.getDefaultLanguage();
		Bukkit.getConsoleSender().sendMessage(Component.text()
				.append(Messages.get(defaultLang, Messages.MessageKey.NEED_TO_OBTAIN))
				.append(formatMaterial(targetItem).color(NamedTextColor.AQUA))
				.build());
		playSoundForAll(Sound.ENTITY_ENDER_DRAGON_GROWL, 1.0f, 1.0f);
	}

	private void handleVote(CommandSender sender, String[] args) {
		LanguageService.Language lang = getLanguage(sender);
		if (!(sender instanceof Player player)) {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.VOTE_NOT_PARTICIPANT));
			return;
		}
		if (args.length < 2) {
			if (!voteService.isActive()) {
				player.sendMessage(Messages.get(lang, Messages.MessageKey.VOTE_NOT_ACTIVE));
			} else if (!voteService.openMenu(player)) {
				player.sendMessage(Messages.get(lang, Messages.MessageKey.VOTE_NOT_PARTICIPANT));
			}
			return;
		}
		int optionNumber;
		try {
			if (args[1].equalsIgnoreCase("reroll")) {
				optionNumber = VoteService.REROLL_OPTION;
			} else {
				optionNumber = Integer.parseInt(args[1]);
				// The internal number of the reroll option is not something to type.
				if (optionNumber == VoteService.REROLL_OPTION) {
					optionNumber = -1;
				}
			}
		} catch (NumberFormatException e) {
			player.sendMessage(Messages.get(lang, Messages.MessageKey.VOTE_USAGE));
			return;
		}
		VoteService.VoteResult result = voteService.vote(player, optionNumber);
		voteService.sendFailure(player, result);
	}

	private Component formatMaterial(Material material) {
		if (material == null) {
			return Component.text("?", NamedTextColor.WHITE);
		}
		return Component.translatable(material.translationKey());
	}

	private void playSoundForAll(Sound sound, float volume, float pitch) {
		playSoundForAll(sound, SoundCategory.MASTER, volume, pitch);
	}

	private void playSoundForAll(Sound sound, SoundCategory category, float volume, float pitch) {
		for (Player player : Bukkit.getOnlinePlayers()) {
			player.playSound(player.getLocation(), sound, category, volume, pitch);
		}
	}

	private void broadcast(Messages.MessageKey key, Object... args) {
		for (Player player : Bukkit.getOnlinePlayers()) {
			LanguageService.Language lang = languageService.getLanguage(player);
			player.sendMessage(Messages.get(lang, key, args));
		}
		LanguageService.Language defaultLang = languageService.getDefaultLanguage();
		Bukkit.getConsoleSender().sendMessage(Messages.get(defaultLang, key, args));
	}

	private void broadcastToParticipants(Component component) {
		for (Player player : Bukkit.getOnlinePlayers()) {
			if (roleService.getRole(player) == Role.PLAYER) {
				player.sendMessage(component);
			}
		}
	}

	private void broadcastToParticipants(Messages.MessageKey key, Object... args) {
		for (Player player : Bukkit.getOnlinePlayers()) {
			if (roleService.getRole(player) == Role.PLAYER) {
				LanguageService.Language lang = languageService.getLanguage(player);
				player.sendMessage(Messages.get(lang, key, args));
			}
		}
	}



	private void resetPlayersAfterGame() {
		participants.finish(Bukkit.getOnlinePlayers().stream().map(Player::getUniqueId).toList());
		for (Player player : Bukkit.getOnlinePlayers()) {
			resetPlayer(player);
		}
	}

	private void resetPlayer(Player player) {
		World defaultWorld = plugin.getServer().getWorlds().isEmpty() ? null : plugin.getServer().getWorlds().get(0);
		if (roleService.getRole(player) != Role.PLAYER) {
			roleService.setRole(player, Role.PLAYER);
		}
		player.getInventory().clear();
		player.getInventory().setArmorContents(new ItemStack[] { null, null, null, null });
		player.getInventory().setItemInOffHand(null);

		player.setRespawnLocation(null, false);

		Location spawn = player.getWorld().getSpawnLocation();
		if (defaultWorld != null) {
			spawn = defaultWorld.getSpawnLocation();
		}
		player.teleport(spawn);
		LanguageService.Language lang = languageService.getLanguage(player);
		player.sendMessage(Messages.get(lang, Messages.MessageKey.RETURNING_TO_SPAWN));
	}

	private boolean handlePotentialWin(Player player) {
		if (state != GameState.ACTIVE || targetItem == null) {
			return false;
		}

		if (roleService.getRole(player) != Role.PLAYER || !participants.isParticipant(player.getUniqueId())) {
			return false;
		}

		if (!winService.hasTargetItem(player, targetItem)) {
			return false;
		}

		endGameWithWinner(player);
		return true;
	}

	private void checkLastPlayerStanding() {
		if (state != GameState.ACTIVE || targetItem == null) {
			return;
		}

		// Absent participants still count: they have time to come back.
		List<ParticipantTracker.Member> remaining = participants.members();
		Player winner = remaining.size() == 1 ? Bukkit.getPlayer(remaining.get(0).id()) : null;

		if (winner != null) {
			for (Player player : Bukkit.getOnlinePlayers()) {
				LanguageService.Language playerLang = languageService.getLanguage(player);
				player.sendMessage(Messages.get(playerLang, Messages.MessageKey.LAST_PLAYER_STANDING)
						.append(Component.text(winner.getName(), NamedTextColor.GREEN))
						.append(Messages.get(playerLang, Messages.MessageKey.WINS_ROUND)));
			}
			LanguageService.Language defaultLang = languageService.getDefaultLanguage();
			Bukkit.getConsoleSender().sendMessage(Messages.get(defaultLang, Messages.MessageKey.LAST_PLAYER_STANDING)
					.append(Component.text(winner.getName(), NamedTextColor.GREEN))
					.append(Messages.get(defaultLang, Messages.MessageKey.WINS_ROUND)));
			endGameWithWinner(winner);
		}
	}

	private List<Player> getOnlineParticipants() {
		return Bukkit.getOnlinePlayers().stream()
				.filter(player -> participants.isParticipant(player.getUniqueId()))
				.collect(Collectors.toList());
	}

	/** The plugin is being disabled: do not leave players with a saved invulnerability flag. */
	public void shutdown() {
		protectionService.liftAll();
	}

}
