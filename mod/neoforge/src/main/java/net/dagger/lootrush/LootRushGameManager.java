package net.dagger.lootrush;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.dagger.lootrush.game.GameState;
import net.dagger.lootrush.game.Role;
import net.dagger.lootrush.service.*;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class LootRushGameManager {
    private static final int COUNTDOWN_SECONDS = 10;

    private final LanguageService languageService;
    private final RoleService roleService;
    private final TeleportService teleportService;
    private final SwapService swapService;
    private final ItemService itemService;
    private final Consumer<List<String>> banlistSaver;
    private final LivesService livesService;
    private final ScoreboardService scoreboardService;
    private final TimerService timerService;
    private final WinService winService;
    private final WinCountService winCountService;
    private final GameInfoService gameInfoService;
    private final VoteService voteService;
    private final VoteRules.Settings voteSettings;

    private MinecraftServer server;
    private GameState state = GameState.IDLE;
    private Item targetItem;
    private boolean debugEnabled = false;

    private boolean isCountingDown = false;
    private int countdownSecondsLeft = 0;
    private long lastCountdownTick = 0;
    private final Map<UUID, BlockPos> countdownPositions = new HashMap<>();

    public LootRushGameManager(List<String> bannedItems, int swapIntervalSeconds, int scatterMinCoord, int scatterMaxCoord,
                               Consumer<List<String>> banlistSaver, VoteRules.Settings voteSettings) {
        this.voteSettings = voteSettings;
        this.languageService = new LanguageService();
        this.roleService = new RoleService(languageService);
        this.itemService = new ItemService(bannedItems);
        this.banlistSaver = banlistSaver;
        this.livesService = new LivesService();
        this.scoreboardService = new ScoreboardService(languageService);
        this.timerService = new TimerService(scoreboardService);
        this.winService = new WinService(roleService);
        this.winCountService = new WinCountService(languageService);
        this.gameInfoService = new GameInfoService(languageService);
        this.voteService = new VoteService(languageService);

        this.teleportService = new TeleportService(languageService, scatterMinCoord, scatterMaxCoord);

        this.swapService = new SwapService(
                languageService,
                () -> state == GameState.ACTIVE && targetItem != null,
                this::getActiveParticipants,
                this::broadcastToParticipants,
                gameInfoService::setProgress,
                swapIntervalSeconds);
    }

    public void setServer(MinecraftServer server) {
        this.server = server;
        if (winCountService != null) {
            winCountService.setServer(server);
            if (server != null) {
                server.execute(() -> winCountService.updateTabListForAll());
            }
        }
    }

    private WorldService getWorldService() {
        if (this.server == null) return null;
        return new WorldService(server);
    }

    public void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        registerLootRushCommand(dispatcher, "lootrush");
        registerLootRushCommand(dispatcher, "lr");
    }

    private void registerLootRushCommand(CommandDispatcher<CommandSourceStack> dispatcher, String root) {
        dispatcher.register(Commands.literal(root)
                .executes(this::handleUsage)
                // Only "vote" is open to everyone; the rest needs Game Master level and is hidden from others.
                .then(Commands.literal("vote")
                        .executes(this::handleVoteMenu)
                        .then(Commands.argument("option", IntegerArgumentType.integer(1))
                                .executes(this::handleVoteOption)))
                .then(Commands.literal("start").requires(this::isAdmin).executes(this::handleStart))
                .then(Commands.literal("stop").requires(this::isAdmin).executes(this::handleStop))
                .then(Commands.literal("status").requires(this::isAdmin).executes(this::handleStatus))
                .then(Commands.literal("skip").requires(this::isAdmin).executes(this::handleSkip))
                .then(Commands.literal("debug").requires(this::isAdmin).executes(this::handleDebug))
                .then(Commands.literal("banlist").requires(this::isAdmin)
                        .executes(this::handleBanlist)
                        .then(Commands.literal("add")
                                .executes(this::handleBanlistUsage)
                                .then(Commands.argument("entry", StringArgumentType.greedyString())
                                        .executes(this::handleBanlistAdd)))
                        .then(Commands.literal("remove")
                                .executes(this::handleBanlistUsage)
                                .then(Commands.argument("entry", StringArgumentType.greedyString())
                                        .executes(this::handleBanlistRemove))))
                .then(Commands.literal("lang").requires(this::isAdmin)
                        .executes(this::handleLangUsage)
                        .then(Commands.argument("language", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    for (String lang : List.of("ru", "en", "ua")) {
                                        if (lang.startsWith(builder.getRemaining().toLowerCase())) {
                                            builder.suggest(lang);
                                        }
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(this::handleLang)))
                .then(Commands.literal("role").requires(this::isAdmin)
                        .executes(this::handleRoleUsage)
                        .then(Commands.argument("role", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    for (String role : List.of("player", "spectator")) {
                                        if (role.startsWith(builder.getRemaining().toLowerCase())) {
                                            builder.suggest(role);
                                        }
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(this::handleRoleSelf)
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(this::handleRole))))
        );
    }

    private int handleUsage(CommandContext<CommandSourceStack> context) {
        LanguageService.Language lang = getLanguage(context.getSource());
        context.getSource().sendFailure(Messages.get(lang, Messages.MessageKey.USAGE));
        return 0;
    }

    private int handleStart(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        LanguageService.Language lang = getLanguage(source);

        if (state != GameState.IDLE) {
            source.sendFailure(Messages.get(lang, Messages.MessageKey.GAME_ALREADY_RUNNING));
            return 0;
        }

        List<ServerPlayer> online = source.getServer().getPlayerList().getPlayers();
        List<ServerPlayer> participants = online.stream()
                .filter(player -> roleService.getRole(player) == Role.PLAYER)
                .collect(Collectors.toList());
        List<ServerPlayer> spectators = online.stream()
                .filter(player -> roleService.getRole(player) == Role.SPECTATOR)
                .collect(Collectors.toList());

        if (participants.isEmpty()) {
            source.sendFailure(Messages.get(lang, Messages.MessageKey.NO_PLAYERS));
            return 0;
        }

        List<Item> voteOptions = voteSettings.enabled()
                ? itemService.pickRandomItems(voteSettings.options())
                : List.of();
        boolean voting = voteOptions.size() >= 2;
        targetItem = null;
        state = GameState.COUNTDOWN;
        roleService.prepareSpectators(spectators);
        try {
            getWorldService().setWorldStateForLoading();
        } catch (Exception e) {
            LootRush.LOGGER.warn("Failed to apply loading world state, continuing with defaults", e);
        }
        getWorldService().setSafetyBorder();

        for (ServerPlayer player : online) {
            BlockPos spawnPos = player.level().getLevelData().getRespawnData().pos();
            player.teleportTo(spawnPos.getX(), spawnPos.getY(), spawnPos.getZ());
            clearInventory(player);
        }

        List<ServerPlayer> participantsSnapshot = new ArrayList<>(participants);
        livesService.initializeLives(participantsSnapshot);
        scoreboardService.createScoreboard(source.getServer().getScoreboard(), livesService.getAllLives(), online);

        // With voting, players stay at spawn until the target is chosen; chunks load meanwhile.
        CompletableFuture<Void> targetChosen;
        if (voting) {
            targetChosen = voteService.start(source.getServer(), participantsSnapshot, voteOptions, voteSettings.seconds())
                    .thenAccept(this::announceTarget);
        } else {
            announceTarget(itemService.pickRandomItem());
            targetChosen = CompletableFuture.completedFuture(null);
        }

        teleportService.scatterPlayers(participantsSnapshot, targetChosen).whenComplete((ignored, throwable) -> {
             source.getServer().execute(() -> {
                 if (throwable != null) {
                     if (isCancellation(throwable)) {
                         return;
                     }
                     LootRush.LOGGER.error("Не удалось телепортировать игроков", throwable);
                     stopGame(false);
                     source.sendFailure(Component.literal("Не удалось телепортировать игроков: " + throwable.getMessage()));
                     return;
                 }
                 if (state != GameState.COUNTDOWN) return;

                 winService.removeTargetItemFromPlayers(participantsSnapshot, targetItem);
                 getWorldService().setWorldStateActive();
                 getWorldService().resetBorder();
                 gameInfoService.showTargetItem(targetItem, source.getServer().getPlayerList().getPlayers());
                 startCountdown();
             });
        });

        return 1;
    }

    private void announceTarget(Item item) {
        if (state != GameState.COUNTDOWN) {
            return;
        }
        targetItem = item;
        broadcast(Messages.MessageKey.RANDOM_ITEM_HEADER);
        if (server != null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                LanguageService.Language playerLang = languageService.getLanguage(player);
                MutableComponent msg = Component.empty()
                        .append(Messages.get(playerLang, Messages.MessageKey.NEED_TO_OBTAIN))
                        .append(formatItem(targetItem).withStyle(ChatFormatting.AQUA));
                player.sendSystemMessage(msg);
            }
            LanguageService.Language defaultLang = languageService.getDefaultLanguage();
            server.sendSystemMessage(Component.empty()
                    .append(Messages.get(defaultLang, Messages.MessageKey.NEED_TO_OBTAIN))
                    .append(formatItem(targetItem).withStyle(ChatFormatting.AQUA)));
        }

        playSoundForAll(SoundEvents.ENDER_DRAGON_GROWL, 1.0f, 1.0f);
    }

    private boolean isAdmin(CommandSourceStack source) {
        return source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS));
    }

    private int handleVoteMenu(CommandContext<CommandSourceStack> context) {
        LanguageService.Language lang = getLanguage(context.getSource());
        if (!(context.getSource().getEntity() instanceof ServerPlayer player)) {
            context.getSource().sendFailure(Messages.get(lang, Messages.MessageKey.VOTE_NOT_PARTICIPANT));
            return 0;
        }
        if (!voteService.isActive()) {
            context.getSource().sendFailure(Messages.get(lang, Messages.MessageKey.VOTE_NOT_ACTIVE));
            return 0;
        }
        if (!voteService.openMenu(player)) {
            context.getSource().sendFailure(Messages.get(lang, Messages.MessageKey.VOTE_NOT_PARTICIPANT));
            return 0;
        }
        return 1;
    }

    private int handleVoteOption(CommandContext<CommandSourceStack> context) {
        LanguageService.Language lang = getLanguage(context.getSource());
        if (!(context.getSource().getEntity() instanceof ServerPlayer player)) {
            context.getSource().sendFailure(Messages.get(lang, Messages.MessageKey.VOTE_NOT_PARTICIPANT));
            return 0;
        }
        VoteService.VoteResult result = voteService.vote(player, IntegerArgumentType.getInteger(context, "option"));
        voteService.sendFailure(player, result);
        return result == VoteService.VoteResult.ACCEPTED ? 1 : 0;
    }

    private boolean isCancellation(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof java.util.concurrent.CancellationException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private int handleStop(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        LanguageService.Language lang = getLanguage(source);

        if (state == GameState.IDLE) {
            source.sendFailure(Messages.get(lang, Messages.MessageKey.GAME_ALREADY_STOPPED));
            return 0;
        }

        stopGame(true);
        broadcast(Messages.MessageKey.GAME_STOPPED);
        return 1;
    }

    private int handleSkip(CommandContext<CommandSourceStack> context) {
        LanguageService.Language lang = getLanguage(context.getSource());
        if (state != GameState.ACTIVE && state != GameState.COUNTDOWN) {
            context.getSource().sendFailure(Messages.get(lang, Messages.MessageKey.GAME_NOT_ACTIVE));
            return 0;
        }
        if (targetItem == null) {
            context.getSource().sendFailure(Messages.get(lang, Messages.MessageKey.NO_CURRENT_ITEM));
            return 0;
        }

        targetItem = itemService.pickRandomItem();
        gameInfoService.updateTargetItem(targetItem);
        if (server != null) {
            winService.removeTargetItemFromPlayers(server.getPlayerList().getPlayers(), targetItem);
        }

        if (server != null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                LanguageService.Language playerLang = languageService.getLanguage(player);
                player.sendSystemMessage(Component.empty()
                        .append(Messages.get(playerLang, Messages.MessageKey.ITEM_SKIPPED))
                        .append(Messages.get(playerLang, Messages.MessageKey.NEW_ITEM))
                        .append(formatItem(targetItem).withStyle(ChatFormatting.AQUA)));
            }
            LanguageService.Language defaultLang = languageService.getDefaultLanguage();
            server.sendSystemMessage(Component.empty()
                    .append(Messages.get(defaultLang, Messages.MessageKey.ITEM_SKIPPED))
                    .append(Messages.get(defaultLang, Messages.MessageKey.NEW_ITEM))
                    .append(formatItem(targetItem).withStyle(ChatFormatting.AQUA)));
        }
        return 1;
    }

    private int handleStatus(CommandContext<CommandSourceStack> context) {
        LanguageService.Language lang = getLanguage(context.getSource());
        if (state == GameState.IDLE) {
            context.getSource().sendSuccess(() -> Messages.get(lang, Messages.MessageKey.GAME_NOT_STARTED), false);
        } else if (state == GameState.COUNTDOWN && voteService.isActive()) {
            context.getSource().sendSuccess(() -> Messages.get(lang, Messages.MessageKey.VOTE_IN_PROGRESS), false);
        } else if (state == GameState.COUNTDOWN) {
            context.getSource().sendSuccess(() -> Component.empty()
                    .append(Messages.get(lang, Messages.MessageKey.COUNTDOWN_IN_PROGRESS))
                    .append(formatItem(targetItem).withStyle(ChatFormatting.AQUA)), false);
        } else {
            context.getSource().sendSuccess(() -> Component.empty()
                    .append(Messages.get(lang, Messages.MessageKey.GAME_ACTIVE))
                    .append(formatItem(targetItem).withStyle(ChatFormatting.AQUA)), false);
        }
        return 1;
    }

    private int handleDebug(CommandContext<CommandSourceStack> context) {
        debugEnabled = !debugEnabled;
        teleportService.setDebugEnabled(debugEnabled);
        LanguageService.Language lang = getLanguage(context.getSource());
        if (debugEnabled) {
            context.getSource().sendSuccess(() -> Messages.get(lang, Messages.MessageKey.DEBUG_ENABLED), false);
        } else {
            context.getSource().sendSuccess(() -> Messages.get(lang, Messages.MessageKey.DEBUG_DISABLED), false);
        }
        return 1;
    }

    private int handleLang(CommandContext<CommandSourceStack> context) {
        String langCode = StringArgumentType.getString(context, "language");
        LanguageService.Language newLang = LanguageService.Language.fromCode(langCode);

        if (!Objects.equals(langCode, "ru") && !Objects.equals(langCode, "en") && !Objects.equals(langCode, "ua")) {
            LanguageService.Language lang = getLanguage(context.getSource());
            context.getSource().sendFailure(Messages.get(lang, Messages.MessageKey.UNKNOWN_LANGUAGE));
            return 0;
        }

        if (context.getSource().getEntity() instanceof ServerPlayer player) {
            LanguageService.Language oldLang = languageService.getLanguage(player);
            languageService.setLanguage(player, newLang);
            teleportService.onPlayerLanguageChanged(player, oldLang, newLang);
            gameInfoService.updateLanguage(player, oldLang, newLang);
            voteService.updateLanguage(player);
            if (server != null) {
                scoreboardService.updateLanguage(server.getScoreboard(), player, newLang);
                winCountService.updateTabListForAll();
            }
            String langName;
            if (newLang == LanguageService.Language.EN) {
                langName = "English";
            } else if (newLang == LanguageService.Language.UK) {
                langName = "Українська";
            } else {
                langName = "Русский";
            }
            context.getSource().sendSuccess(() -> Messages.get(newLang, Messages.MessageKey.LANGUAGE_SET, langName), false);
        } else {
            LanguageService.Language lang = getLanguage(context.getSource());
            context.getSource().sendSuccess(() -> Messages.get(lang, Messages.MessageKey.CURRENT_LANGUAGE,
                    languageService.getDefaultLanguage().getCode()), false);
        }
        return 1;
    }

    private int handleLangUsage(CommandContext<CommandSourceStack> context) {
        LanguageService.Language lang = getLanguage(context.getSource());
        context.getSource().sendFailure(Messages.get(lang, Messages.MessageKey.LANG_USAGE));
        return 0;
    }

    private int handleBanlist(CommandContext<CommandSourceStack> context) {
        LanguageService.Language lang = getLanguage(context.getSource());
        List<String> bannedItems = itemService.getBannedItems();
        if (bannedItems.isEmpty()) {
            context.getSource().sendSuccess(() -> Messages.get(lang, Messages.MessageKey.BANLIST_EMPTY), false);
            return 1;
        }

        context.getSource().sendSuccess(() -> Messages.get(lang, Messages.MessageKey.BANLIST_HEADER), false);
        for (String entry : bannedItems) {
            context.getSource().sendSuccess(() -> Messages.get(lang, Messages.MessageKey.BANLIST_ENTRY, entry), false);
        }
        return bannedItems.size();
    }

    private int handleBanlistUsage(CommandContext<CommandSourceStack> context) {
        LanguageService.Language lang = getLanguage(context.getSource());
        context.getSource().sendFailure(Messages.get(lang, Messages.MessageKey.BANLIST_USAGE));
        return 0;
    }

    private int handleBanlistAdd(CommandContext<CommandSourceStack> context) {
        String entry = StringArgumentType.getString(context, "entry");
        LanguageService.Language lang = getLanguage(context.getSource());
        if (!itemService.addBannedItem(entry)) {
            context.getSource().sendFailure(Messages.get(lang, Messages.MessageKey.BANLIST_ADD_FAILED, entry));
            return 0;
        }

        banlistSaver.accept(itemService.getBannedItems());
        context.getSource().sendSuccess(() -> Messages.get(lang, Messages.MessageKey.BANLIST_ADDED,
                ItemService.normalizeEntry(entry)), false);
        return 1;
    }

    private int handleBanlistRemove(CommandContext<CommandSourceStack> context) {
        String entry = StringArgumentType.getString(context, "entry");
        LanguageService.Language lang = getLanguage(context.getSource());
        if (!itemService.removeBannedItem(entry)) {
            context.getSource().sendFailure(Messages.get(lang, Messages.MessageKey.BANLIST_REMOVE_FAILED, entry));
            return 0;
        }

        banlistSaver.accept(itemService.getBannedItems());
        context.getSource().sendSuccess(() -> Messages.get(lang, Messages.MessageKey.BANLIST_REMOVED,
                ItemService.normalizeEntry(entry)), false);
        return 1;
    }

    private int handleRoleUsage(CommandContext<CommandSourceStack> context) {
        LanguageService.Language lang = getLanguage(context.getSource());
        context.getSource().sendFailure(Messages.get(lang, Messages.MessageKey.ROLE_USAGE));
        return 0;
    }

    private int handleRoleSelf(CommandContext<CommandSourceStack> context) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        if (!(context.getSource().getEntity() instanceof ServerPlayer player)) {
            LanguageService.Language lang = getLanguage(context.getSource());
            context.getSource().sendFailure(Messages.get(lang, Messages.MessageKey.NEED_PLAYER_OR_SELECTOR));
            return 0;
        }
        String roleName = StringArgumentType.getString(context, "role");
        return handleRoleInternal(context, roleName, List.of(player));
    }

    private int handleRole(CommandContext<CommandSourceStack> context) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        String roleName = StringArgumentType.getString(context, "role");
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        return handleRoleInternal(context, roleName, new ArrayList<>(targets));
    }

    private int handleRoleInternal(CommandContext<CommandSourceStack> context, String roleName, List<ServerPlayer> targets) {
        LanguageService.Language lang = getLanguage(context.getSource());
        if (!context.getSource().permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.GAMEMASTERS))) {
            context.getSource().sendFailure(Messages.get(lang, Messages.MessageKey.NO_PERMISSION_ROLE));
            return 0;
        }
        if (targets.isEmpty()) {
            context.getSource().sendFailure(Messages.get(lang, Messages.MessageKey.NEED_PLAYER_OR_SELECTOR));
            return 0;
        }

        Role newRole;
        if ("player".equalsIgnoreCase(roleName)) {
            newRole = Role.PLAYER;
        } else if ("spectator".equalsIgnoreCase(roleName)) {
            newRole = Role.SPECTATOR;
        } else {
            context.getSource().sendFailure(Messages.get(lang, Messages.MessageKey.UNKNOWN_ROLE));
            return 0;
        }

        for (ServerPlayer target : targets) {
            roleService.setRole(target, newRole);
            if (context.getSource().getEntity() == null || context.getSource().getEntity() != target) {
                LanguageService.Language targetLang = languageService.getLanguage(target);
                target.sendSystemMessage(Messages.get(targetLang, Messages.MessageKey.ROLE_SET_BY_ADMIN, roleName));
            }
        }

        if (targets.size() == 1) {
            context.getSource().sendSuccess(() -> Messages.get(lang, Messages.MessageKey.ROLE_SET_SINGLE, roleName, targets.get(0).getName().getString()), false);
        } else {
            context.getSource().sendSuccess(() -> Messages.get(lang, Messages.MessageKey.ROLE_SET_MULTIPLE, roleName, targets.size()), false);
        }
        return targets.size();
    }

    private void stopGame(boolean clearInventories) {
        isCountingDown = false;
        countdownPositions.clear();
        timerService.updateState(GameState.IDLE);
        timerService.cancel();
        swapService.stop();
        voteService.cancel();
        teleportService.cancel();
        livesService.clear();
        if (server != null) {
            scoreboardService.clear(server.getScoreboard(), server.getPlayerList().getPlayers());
            getWorldService().setWorldStateAfterGame();
            getWorldService().resetBorder();

            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (clearInventories) {
                    clearInventory(player);
                }
                player.setRespawnPosition(null, false);
            }
        }
        state = GameState.IDLE;
        targetItem = null;
        gameInfoService.hide();
    }

    private void startCountdown() {
        isCountingDown = true;
        countdownSecondsLeft = COUNTDOWN_SECONDS;
        lastCountdownTick = System.currentTimeMillis();
        countdownPositions.clear();
        if (server != null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (roleService.getRole(player) == Role.PLAYER) {
                    countdownPositions.put(player.getUUID(), player.blockPosition());
                }
            }
        }
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        if (server == null) return;

        long now = System.currentTimeMillis();
        teleportService.tickInvulnerability(server);
        voteService.tick();

        if (isCountingDown) {
            if (now - lastCountdownTick >= 1000) {
                lastCountdownTick = now;
                if (countdownSecondsLeft <= 0) {
                    isCountingDown = false;
                    startGame();
                } else {
                    broadcast(Messages.MessageKey.START_IN_SECONDS, countdownSecondsLeft);
                    countdownSecondsLeft--;
                }
            }
        }

        if (state == GameState.ACTIVE) {
            timerService.tick(server.getScoreboard(), server.getPlayerList().getPlayers());
            swapService.tick();

            if (server.getTickCount() % 20 == 0) {
                checkWinConditions();
            }
        }
    }

    private void startGame() {
        if (server != null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                LanguageService.Language playerLang = languageService.getLanguage(player);
                player.sendSystemMessage(Component.empty()
                        .append(Messages.get(playerLang, Messages.MessageKey.START_GOOD_LUCK))
                        .append(formatItem(targetItem).withStyle(ChatFormatting.AQUA)));
            }
            LanguageService.Language defaultLang = languageService.getDefaultLanguage();
            server.sendSystemMessage(Component.empty()
                    .append(Messages.get(defaultLang, Messages.MessageKey.START_GOOD_LUCK))
                    .append(formatItem(targetItem).withStyle(ChatFormatting.AQUA)));
        }
        state = GameState.ACTIVE;
        long gameStartTime = System.currentTimeMillis();
        timerService.start(gameStartTime, state);
        swapService.start(gameStartTime);
    }

    private void checkWinConditions() {
        if (targetItem == null) return;

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (winService.hasTargetItem(player, targetItem)) {
                endGameWithWinner(player);
                return;
            }
        }

        List<ServerPlayer> alive = getPlayersWithLives();
        if (alive.size() == 1) {
            ServerPlayer winner = alive.get(0);
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                LanguageService.Language playerLang = languageService.getLanguage(player);
                player.sendSystemMessage(Component.empty()
                        .append(Messages.get(playerLang, Messages.MessageKey.LAST_PLAYER_STANDING))
                        .append(Component.literal(winner.getName().getString()).withStyle(ChatFormatting.GREEN))
                        .append(Messages.get(playerLang, Messages.MessageKey.WINS_ROUND)));
            }
            LanguageService.Language defaultLang = languageService.getDefaultLanguage();
            server.sendSystemMessage(Component.empty()
                    .append(Messages.get(defaultLang, Messages.MessageKey.LAST_PLAYER_STANDING))
                    .append(Component.literal(winner.getName().getString()).withStyle(ChatFormatting.GREEN))
                    .append(Messages.get(defaultLang, Messages.MessageKey.WINS_ROUND)));
            endGameWithWinner(winner);
        }
    }

    private void endGameWithWinner(ServerPlayer winner) {
        if (server != null) {
            winCountService.addWin(winner);
            winCountService.updateTabListForAll();
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                LanguageService.Language playerLang = languageService.getLanguage(player);
                player.sendSystemMessage(Component.empty()
                        .append(Messages.get(playerLang, Messages.MessageKey.PLAYER_WON))
                        .append(Component.literal(winner.getName().getString()).withStyle(ChatFormatting.GREEN))
                        .append(Messages.get(playerLang, Messages.MessageKey.OBTAINED_FIRST))
                        .append(formatItem(targetItem).withStyle(ChatFormatting.AQUA))
                        .append(Messages.get(playerLang, Messages.MessageKey.AND_WON)));
            }
            LanguageService.Language defaultLang = languageService.getDefaultLanguage();
            server.sendSystemMessage(Component.empty()
                    .append(Messages.get(defaultLang, Messages.MessageKey.PLAYER_WON))
                    .append(Component.literal(winner.getName().getString()).withStyle(ChatFormatting.GREEN))
                    .append(Messages.get(defaultLang, Messages.MessageKey.OBTAINED_FIRST))
                    .append(formatItem(targetItem).withStyle(ChatFormatting.AQUA))
                    .append(Messages.get(defaultLang, Messages.MessageKey.AND_WON)));
        }
        resetPlayersAfterGame();
        stopGame(false);
        playSoundForAll(SoundEvents.WITHER_DEATH, 1.0f, 1.0f);
    }

    private List<ServerPlayer> getPlayersWithLives() {
        if (server == null) {
            return new ArrayList<>();
        }
        return server.getPlayerList().getPlayers().stream()
                .filter(player -> roleService.getRole(player) == Role.PLAYER && livesService.hasLives(player))
                .collect(Collectors.toList());
    }

    @SubscribeEvent
    public void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            gameInfoService.addPlayer(player);
            voteService.onPlayerJoin(player);
            if (state == GameState.ACTIVE || state == GameState.COUNTDOWN) {
                scoreboardService.addViewer(server.getScoreboard(), player, livesService.getAllLives(), server.getPlayerList().getPlayers());
            }
            winCountService.updateTabListForAll();
        }
    }

    @SubscribeEvent
    public void onPlayerQuit(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            gameInfoService.removePlayer(player);
            voteService.onPlayerQuit(player);
            if (server != null) {
                scoreboardService.removePlayer(server.getScoreboard(), player);
            }
        }
    }

    @SubscribeEvent
    public void onPlayerDeath(LivingDeathEvent event) {
        if (state != GameState.ACTIVE) return;
        if (event.getEntity() instanceof ServerPlayer player) {
            if (roleService.getRole(player) != Role.PLAYER) return;

            int lives = livesService.decreaseLives(player);
            scoreboardService.updateAllPlayersLives(server.getScoreboard(), livesService.getAllLives(), server.getPlayerList().getPlayers());

            if (!livesService.hasLives(player)) {
                roleService.setRole(player, Role.SPECTATOR);
                LanguageService.Language lang = languageService.getLanguage(player);
                player.sendSystemMessage(Messages.get(lang, Messages.MessageKey.NO_LIVES_LEFT));
                broadcastToParticipants(Messages.get(lang, Messages.MessageKey.PLAYER_OUT, player.getName().getString()));
            } else {
                LanguageService.Language lang = languageService.getLanguage(player);
                player.sendSystemMessage(Messages.get(lang, Messages.MessageKey.LIVES_REMAINING, lives, LivesService.getMaxLives()));
            }
        }
    }

    @SubscribeEvent
    public void onItemPickup(ItemEntityPickupEvent.Post event) {
        if (state != GameState.ACTIVE) return;
        if (event.getPlayer() instanceof ServerPlayer player) {
            ItemStack stack = event.getItemEntity().getItem();
            if (targetItem != null && stack.is(targetItem)) {
                server.execute(() -> {
                     if (winService.hasTargetItem(player, targetItem)) {
                         endGameWithWinner(player);
                     }
                });
            }
        }
    }

    @SubscribeEvent
    public void onBlockBreak(PlayerInteractEvent.LeftClickBlock event) {
        if (state == GameState.COUNTDOWN && event.getEntity() instanceof ServerPlayer player && roleService.getRole(player) == Role.PLAYER) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onDamage(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            if (player.isInvulnerable() || (state == GameState.COUNTDOWN && roleService.getRole(player) == Role.PLAYER)) {
                event.setNewDamage(0.0f);
            }
        }
    }

    @SubscribeEvent
    public void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (state != GameState.COUNTDOWN || roleService.getRole(player) != Role.PLAYER || !isCountingDown) {
            return;
        }
        BlockPos stored = countdownPositions.get(player.getUUID());
        if (stored == null) {
            countdownPositions.put(player.getUUID(), player.blockPosition());
            return;
        }
        BlockPos current = player.blockPosition();
        if (!current.equals(stored)) {
            player.teleportTo((ServerLevel) player.level(), stored.getX() + 0.5, stored.getY() + 0.0, stored.getZ() + 0.5, java.util.Set.of(), player.getYRot(), player.getXRot(), false);
        }
    }

    private LanguageService.Language getLanguage(CommandSourceStack source) {
        if (source.getEntity() instanceof ServerPlayer player) {
            return languageService.getLanguage(player);
        }
        return languageService.getDefaultLanguage();
    }

    private void broadcast(Messages.MessageKey key, Object... args) {
        if (server == null) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            LanguageService.Language lang = languageService.getLanguage(player);
            player.sendSystemMessage(Messages.get(lang, key, args));
        }
        LanguageService.Language defaultLang = languageService.getDefaultLanguage();
        server.sendSystemMessage(Messages.get(defaultLang, key, args));
    }

    private void broadcastToParticipants(Component component) {
        if (server == null) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (roleService.getRole(player) == Role.PLAYER) {
                player.sendSystemMessage(component);
            }
        }
    }

    private List<ServerPlayer> getActiveParticipants() {
        return getPlayersWithLives();
    }

    private MutableComponent formatItem(Item item) {
        if (item == null) return Component.literal("?");
        return Component.translatable(item.getDescriptionId());
    }

    private void playSoundForAll(net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        if (server == null) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.connection.send(new ClientboundSoundPacket(
                    BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.MASTER,
                    player.getX(), player.getY(), player.getZ(),
                    volume, pitch, player.getRandom().nextLong()));
        }
    }

    private void clearInventory(ServerPlayer player) {
        player.getInventory().clearContent();
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
    }

    private void resetPlayersAfterGame() {
        if (server == null) return;
        BlockPos defaultSpawn = server.overworld().getLevelData().getRespawnData().pos();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (roleService.getRole(player) != Role.PLAYER) {
                roleService.setRole(player, Role.PLAYER);
            }
            clearInventory(player);
            player.setRespawnPosition(null, false);
            player.teleportTo(defaultSpawn.getX(), defaultSpawn.getY(), defaultSpawn.getZ());
            LanguageService.Language lang = languageService.getLanguage(player);
            player.sendSystemMessage(Messages.get(lang, Messages.MessageKey.RETURNING_TO_SPAWN));
        }
    }
}
