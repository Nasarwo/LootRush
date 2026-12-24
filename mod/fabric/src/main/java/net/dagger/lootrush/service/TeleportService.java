package net.dagger.lootrush.service;

import net.dagger.lootrush.LootRush;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

public class TeleportService {
    private final int minScatterCoord;
    private final int maxScatterCoord;
    private static final int MIN_PLAYER_DISTANCE = 10000;
    private static final int SAFE_LOCATION_ATTEMPTS = 256;
    private static final int MAX_PARALLEL_CHUNK_LOADS = 8;
    /** Chunks to preload around each location; twice as far in the second pass. */
    private static final int START_NEAR_RADIUS = 6;
    private static final int RELOCATION_NEAR_RADIUS = 3;
    private static final Set<Block> UNSAFE_FLOOR_BLOCKS = Set.of(
            Blocks.LAVA,
            Blocks.WATER,
            Blocks.KELP,
            Blocks.KELP_PLANT,
            Blocks.SEAGRASS,
            Blocks.TALL_SEAGRASS,
            Blocks.BUBBLE_COLUMN,
            Blocks.CACTUS,
            Blocks.MAGMA_BLOCK,
            Blocks.CAMPFIRE,
            Blocks.SOUL_CAMPFIRE,
            Blocks.FIRE,
            Blocks.SOUL_FIRE,
            Blocks.POWDER_SNOW,
            Blocks.SWEET_BERRY_BUSH,
            Blocks.COBWEB,
            Blocks.WITHER_ROSE
    );

    private final LanguageService languageService;
    private final ProtectionService protectionService;
    private final Predicate<UUID> stillPlaying;
    private final Random random = new Random();
    private final Map<LanguageService.Language, ServerBossEvent> currentBossBars = new HashMap<>();
    private volatile boolean cancelled = false;
    private volatile boolean debugEnabled = false;
    private final List<CompletableFuture<?>> activeOperations = new CopyOnWriteArrayList<>();
    private final Map<UUID, PendingTeleport> pendingTeleports = new HashMap<>();

    public TeleportService(LanguageService languageService, ProtectionService protectionService, Predicate<UUID> stillPlaying,
                           int minScatterCoord, int maxScatterCoord) {
        this.languageService = languageService;
        this.protectionService = protectionService;
        this.stillPlaying = stillPlaying;
        this.minScatterCoord = minScatterCoord;
        this.maxScatterCoord = maxScatterCoord;
    }

    /**
     * Finds locations and preloads chunks right away, but teleports players only after
     * {@code beforeTeleport} completes (for example, when the item vote ends). Locations are
     * always in the overworld. Members who are offline by then get theirs from
     * {@link #deliverPending} when they come back.
     *
     * @param relocation the round is already running: keep inventories, search quietly and load fewer chunks
     */
    public CompletableFuture<Void> scatterPlayers(MinecraftServer server, List<ParticipantTracker.Member> members,
                                                  CompletableFuture<?> beforeTeleport, boolean relocation) {
        cancelled = true;
        clearBossBar();
        for (CompletableFuture<?> operation : activeOperations) {
            if (operation != null && !operation.isDone()) {
                operation.cancel(false);
            }
        }
        activeOperations.clear();
        cancelled = false;

        Map<LanguageService.Language, ServerBossEvent> scatterBars = createScatterBossBar(onlinePlayers(server, members), members.size());
        currentBossBars.putAll(scatterBars);
        CompletableFuture<Void> mainFuture = teleportPlayers(new Scatter(server, List.copyOf(members), relocation, scatterBars), beforeTeleport);
        trackOperation(mainFuture);
        return mainFuture.whenComplete((ignored, throwable) -> {
            hideScatterBossBar(scatterBars, throwable == null && !cancelled, server);
            if (currentBossBars.equals(scatterBars)) {
                currentBossBars.clear();
            } else {
                for (ServerBossEvent bar : scatterBars.values()) {
                    currentBossBars.values().remove(bar);
                }
            }
            activeOperations.remove(mainFuture);
        });
    }

    /** Teleports a participant who was offline when the others were teleported. Returns false if there is nothing to do. */
    public boolean deliverPending(ServerPlayer player) {
        PendingTeleport pending = pendingTeleports.remove(player.getUUID());
        if (pending == null) {
            return false;
        }
        deliver(player, pending.level(), pending.location(), pending.clearInventory());
        return true;
    }

    private CompletableFuture<Void> teleportPlayers(Scatter scatter, CompletableFuture<?> beforeTeleport) {
        if (scatter.members().isEmpty() || cancelled) {
            return CompletableFuture.completedFuture(null);
        }

        CompletableFuture<List<PlayerScatterTarget>> targetsFuture = prepareScatterTargets(scatter, new ArrayList<>(), 0);
        trackOperation(targetsFuture);
        return targetsFuture.thenCompose(targets -> {
            if (cancelled || targets.isEmpty()) {
                return CompletableFuture.completedFuture(null);
            }

            MinecraftServer server = scatter.server();
            server.execute(() -> {
                if (debugEnabled) {
                    tell(scatter, Messages.MessageKey.LOADING_CHUNKS);
                }
            });

            CompletableFuture<Void> chunksFuture = preloadAllChunksParallel(targets, scatter.relocation());
            trackOperation(chunksFuture);
            CompletableFuture<Void> readyFuture = chunksFuture.thenCompose(ignored -> beforeTeleport.thenApply(result -> (Void) null));
            return readyFuture.thenRun(() -> {
                if (cancelled) {
                    return;
                }
                server.execute(() -> {
                    if (cancelled) {
                        return;
                    }
                    for (PlayerScatterTarget target : targets) {
                        if (!stillPlaying.test(target.playerId())) {
                            continue;
                        }
                        boolean clearInventory = !scatter.relocation();
                        // Look the player up again: rejoining and respawning replace the object.
                        ServerPlayer player = server.getPlayerList().getPlayer(target.playerId());
                        if (player == null) {
                            pendingTeleports.merge(target.playerId(), new PendingTeleport(target.level(), target.location(), clearInventory),
                                    (old, latest) -> new PendingTeleport(latest.level(), latest.location(),
                                            old.clearInventory() || latest.clearInventory()));
                            continue;
                        }
                        deliver(player, target.level(), target.location(), clearInventory);
                    }
                });
            }).whenComplete((ignored, throwable) -> activeOperations.remove(chunksFuture));
        }).whenComplete((ignored, throwable) -> activeOperations.remove(targetsFuture));
    }

    private CompletableFuture<List<PlayerScatterTarget>> prepareScatterTargets(Scatter scatter, List<PlayerScatterTarget> accumulator, int index) {
        int total = scatter.members().size();
        if (cancelled || index >= total) {
            return CompletableFuture.completedFuture(new ArrayList<>(accumulator));
        }

        ParticipantTracker.Member member = scatter.members().get(index);
        ServerLevel level = scatter.server().overworld();
        tellProgress(scatter, Messages.MessageKey.SEARCHING_LOCATION, member.name());
        updateScatterBossBar(scatter.bossBars(), accumulator.size(), total);

        List<ScatterLocation> existingLocations = accumulator.stream()
                .map(target -> new ScatterLocation(target.level(), target.location()))
                .toList();

        CompletableFuture<BlockPos> locationFuture = findRandomLocationAsync(scatter, level, existingLocations, member.name());
        trackOperation(locationFuture);
        return locationFuture.thenCompose(location -> {
            if (cancelled) {
                activeOperations.remove(locationFuture);
                return CompletableFuture.completedFuture(new ArrayList<>(accumulator));
            }

            if (debugEnabled) {
                tell(scatter, Messages.MessageKey.LOCATION_FOUND, member.name(), formatLocation(location));
            } else {
                tellProgress(scatter, Messages.MessageKey.LOCATION_FOUND_BRIEF, member.name());
            }
            accumulator.add(new PlayerScatterTarget(member.id(), level, location));
            updateScatterBossBar(scatter.bossBars(), accumulator.size(), total);
            CompletableFuture<List<PlayerScatterTarget>> nextFuture = prepareScatterTargets(scatter, accumulator, index + 1);
            nextFuture.whenComplete((ignored, throwable) -> activeOperations.remove(locationFuture));
            return nextFuture;
        });
    }

    private CompletableFuture<BlockPos> findRandomLocationAsync(Scatter scatter, ServerLevel level, List<ScatterLocation> existingLocations, String playerName) {
        CompletableFuture<BlockPos> future = new CompletableFuture<>();
        trackOperation(future);
        findRandomLocationAttempt(scatter, level, existingLocations, future, 0, playerName);
        return future;
    }

    private void findRandomLocationAttempt(Scatter scatter, ServerLevel level, List<ScatterLocation> existingLocations,
                                           CompletableFuture<BlockPos> future, int attempt, String playerName) {
        if (cancelled || future.isDone()) {
            if (cancelled && !future.isDone()) {
                level.getServer().execute(() -> future.cancel(false));
            }
            return;
        }

        if (attempt >= SAFE_LOCATION_ATTEMPTS) {
            LootRush.LOGGER.warn("Не удалось найти безопасную точку для телепорта после {} попыток.", SAFE_LOCATION_ATTEMPTS);
            level.getServer().execute(() -> {
                if (!cancelled && !future.isDone()) {
                    future.complete(fallbackRandomLocation(level));
                }
            });
            return;
        }

        int x = randomCoordinate();
        int z = randomCoordinate();

        if (!isFarEnough(level, x, z, existingLocations)) {
            tellProgress(scatter, Messages.MessageKey.ATTEMPT_TOO_CLOSE, attempt + 1, playerName, x, z);
            findRandomLocationAttempt(scatter, level, existingLocations, future, attempt + 1, playerName);
            return;
        }

        int chunkX = x >> 4;
        int chunkZ = z >> 4;
        CompletableFuture<ChunkAccess> chunkFuture = preloadSurroundingChunks(level, chunkX, chunkZ)
                .thenCompose(ignored -> loadChunk(level, chunkX, chunkZ));
        trackOperation(chunkFuture);
        chunkFuture.thenAccept(chunk -> {
            if (cancelled || future.isDone()) {
                return;
            }
            level.getServer().execute(() -> {
                if (cancelled || future.isDone()) {
                    return;
                }
                int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                int floorY = topY - 1;
                if (floorY < level.getMinY()) {
                    tellProgress(scatter, Messages.MessageKey.ATTEMPT_Y_TOO_LOW, attempt + 1, playerName, x, z);
                    findRandomLocationAttempt(scatter, level, existingLocations, future, attempt + 1, playerName);
                    return;
                }

                BlockPos floorPos = new BlockPos(x, floorY, z);
                BlockPos feetPos = floorPos.above();
                BlockPos headPos = floorPos.above(2);

                BlockState floor = level.getBlockState(floorPos);
                BlockState feet = level.getBlockState(feetPos);
                BlockState head = level.getBlockState(headPos);

                if (isSafeFloor(floor) && isPassable(level, feetPos) && isPassable(level, headPos)) {
                    if (debugEnabled) {
                        tell(scatter, Messages.MessageKey.ATTEMPT_LOCATION_FOUND, attempt + 1, playerName, x, feetPos.getY(), z);
                    }
                    future.complete(feetPos);
                } else {
                    if (debugEnabled) {
                        tell(scatter, Messages.MessageKey.ATTEMPT_UNSAFE_BLOCKS, attempt + 1, playerName, x, feetPos.getY(), z,
                                floor.getBlock().getName().getString(), feet.getBlock().getName().getString(), head.getBlock().getName().getString());
                    }
                    findRandomLocationAttempt(scatter, level, existingLocations, future, attempt + 1, playerName);
                }
            });
        }).exceptionally(ex -> {
            if (!cancelled) {
                tellProgress(scatter, Messages.MessageKey.CHUNK_LOAD_ERROR, ex.getMessage());
                findRandomLocationAttempt(scatter, level, existingLocations, future, attempt + 1, playerName);
            }
            return null;
        }).whenComplete((ignored, throwable) -> activeOperations.remove(chunkFuture));
    }

    private static List<ServerPlayer> onlinePlayers(MinecraftServer server, List<ParticipantTracker.Member> members) {
        List<ServerPlayer> players = new ArrayList<>();
        for (ParticipantTracker.Member member : members) {
            ServerPlayer player = server.getPlayerList().getPlayer(member.id());
            if (player != null) {
                players.add(player);
            }
        }
        return players;
    }

    private void tell(Scatter scatter, Messages.MessageKey key, Object... args) {
        for (ServerPlayer player : onlinePlayers(scatter.server(), scatter.members())) {
            player.sendSystemMessage(Messages.get(languageService.getLanguage(player), key, args));
        }
    }

    /** Search details are useful while waiting for the start, but only flood the chat during a round. */
    private void tellProgress(Scatter scatter, Messages.MessageKey key, Object... args) {
        if (!scatter.relocation() || debugEnabled) {
            tell(scatter, key, args);
        }
    }

    private CompletableFuture<ChunkAccess> loadChunk(ServerLevel level, int chunkX, int chunkZ) {
        CompletableFuture<ChunkAccess> resultFuture = new CompletableFuture<>();
        MinecraftServer server = level.getServer();
        ChunkPos pos = new ChunkPos(chunkX, chunkZ);

        server.execute(() -> {
            if (cancelled) {
                resultFuture.completeExceptionally(new IllegalStateException("Chunk load cancelled"));
                return;
            }
            CompletableFuture<?> ticketFuture = level.getChunkSource().addTicketAndLoadWithRadius(TicketType.FORCED, pos, 1);
            ticketFuture.whenComplete((ignored, ticketError) -> {
                if (ticketError != null) {
                    resultFuture.completeExceptionally(ticketError);
                    return;
                }
                CompletableFuture<ChunkAccess> chunkFuture = level.getChunkSource()
                        .getChunkFuture(chunkX, chunkZ, ChunkStatus.FULL, true)
                        .thenApply(result -> {
                            ChunkAccess chunk = result.orElse(null);
                            if (chunk == null) {
                                String error = result.getError() == null ? "unknown" : result.getError();
                                throw new IllegalStateException("Chunk load failed: " + error);
                            }
                            return chunk;
                        });

                chunkFuture.whenComplete((chunk, throwable) -> {
                    level.getChunkSource().removeTicketWithRadius(TicketType.FORCED, pos, 1);
                    if (throwable != null) {
                        resultFuture.completeExceptionally(throwable);
                        return;
                    }
                    resultFuture.complete(chunk);
                });
            });
        });

        return resultFuture;
    }

    private CompletableFuture<Void> preloadSurroundingChunks(ServerLevel level, int chunkX, int chunkZ) {
        List<CompletableFuture<ChunkAccess>> futures = new ArrayList<>();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                futures.add(loadChunk(level, chunkX + dx, chunkZ + dz));
            }
        }
        return CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new));
    }

    private CompletableFuture<Void> preloadAllChunksParallel(List<PlayerScatterTarget> targets, boolean relocation) {
        int nearRadius = relocation ? RELOCATION_NEAR_RADIUS : START_NEAR_RADIUS;
        int farRadius = nearRadius * 2;
        if (cancelled || targets.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }

        Set<ChunkKey> nearChunkKeys = new HashSet<>();
        Set<ChunkKey> farChunkKeys = new HashSet<>();

        for (PlayerScatterTarget target : targets) {
            BlockPos loc = target.location();
            int chunkX = loc.getX() >> 4;
            int chunkZ = loc.getZ() >> 4;
            ServerLevel level = target.level();

            for (int dx = -nearRadius; dx <= nearRadius; dx++) {
                for (int dz = -nearRadius; dz <= nearRadius; dz++) {
                    nearChunkKeys.add(new ChunkKey(level, chunkX + dx, chunkZ + dz));
                }
            }

            for (int dx = -farRadius; dx <= farRadius; dx++) {
                for (int dz = -farRadius; dz <= farRadius; dz++) {
                    if (Math.abs(dx) <= nearRadius && Math.abs(dz) <= nearRadius) {
                        continue;
                    }
                    farChunkKeys.add(new ChunkKey(level, chunkX + dx, chunkZ + dz));
                }
            }
        }

        int totalNearChunks = nearChunkKeys.size();
        int totalFarChunks = farChunkKeys.size();
        int totalChunks = totalNearChunks + totalFarChunks;
        AtomicInteger totalLoaded = new AtomicInteger(0);

        MinecraftServer server = targets.get(0).level().getServer();
        List<ServerPlayer> players = resolvePlayers(server, targets);
        server.execute(() -> {
            if (cancelled) {
                return;
            }
            updateLoadingBossBar(0, totalChunks);
            if (debugEnabled) {
                for (ServerPlayer player : players) {
                    LanguageService.Language lang = languageService.getLanguage(player);
                    player.sendSystemMessage(Component.empty()
                            .append(Messages.get(lang, Messages.MessageKey.LOADING_NEAR_CHUNKS))
                            .append(Component.literal(String.valueOf(totalNearChunks)).withStyle(net.minecraft.ChatFormatting.WHITE))
                            .append(Messages.get(lang, Messages.MessageKey.CHUNKS_TEXT)));
                }
            }
        });

        return preloadChunkSet(nearChunkKeys, totalNearChunks, totalLoaded, totalChunks, server, players)
                .thenRun(() -> server.execute(() -> {
                    if (cancelled) {
                        return;
                    }
                    if (debugEnabled) {
                        for (ServerPlayer player : players) {
                            LanguageService.Language lang = languageService.getLanguage(player);
                            player.sendSystemMessage(Component.empty()
                                    .append(Messages.get(lang, Messages.MessageKey.NEAR_CHUNKS_LOADED))
                                    .append(Messages.get(lang, Messages.MessageKey.LOADING_FAR_CHUNKS))
                                    .append(Component.literal(String.valueOf(totalFarChunks)).withStyle(net.minecraft.ChatFormatting.WHITE))
                                    .append(Messages.get(lang, Messages.MessageKey.CHUNKS_TEXT)));
                        }
                    }
                }))
                .thenCompose(ignored -> {
                    if (cancelled) {
                        return CompletableFuture.completedFuture(null);
                    }

                    return preloadChunkSet(farChunkKeys, totalFarChunks, totalLoaded, totalChunks, server, players)
                            .thenRun(() -> server.execute(() -> {
                                if (cancelled) {
                                    return;
                                }
                                updateLoadingBossBar(totalChunks, totalChunks);
                                if (debugEnabled) {
                                    for (ServerPlayer player : players) {
                                        LanguageService.Language lang = languageService.getLanguage(player);
                                        player.sendSystemMessage(Component.empty()
                                                .append(Messages.get(lang, Messages.MessageKey.ALL_CHUNKS_LOADED))
                                                .append(Messages.get(lang, Messages.MessageKey.CHUNKS_COUNT, totalChunks)));
                                    }
                                }
                            }));
                });
    }

    private CompletableFuture<Void> preloadChunkSet(Set<ChunkKey> chunkKeys, int totalChunks, AtomicInteger totalLoaded,
                                                    int totalAllChunks, MinecraftServer server, List<ServerPlayer> players) {
        if (cancelled || chunkKeys.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }

        CompletableFuture<Void> doneFuture = new CompletableFuture<>();
        AtomicInteger loadedCounter = new AtomicInteger();
        AtomicInteger inFlight = new AtomicInteger();
        AtomicBoolean pumpScheduled = new AtomicBoolean();
        java.util.ArrayDeque<ChunkKey> queue = new java.util.ArrayDeque<>(chunkKeys);

        Runnable pump = new Runnable() {
            @Override
            public void run() {
                if (doneFuture.isDone()) {
                    return;
                }
                if (cancelled) {
                    doneFuture.complete(null);
                    return;
                }
                while (inFlight.get() < MAX_PARALLEL_CHUNK_LOADS) {
                    ChunkKey key = queue.poll();
                    if (key == null) {
                        if (inFlight.get() == 0) {
                            doneFuture.complete(null);
                        }
                        return;
                    }
                    inFlight.incrementAndGet();
                    CompletableFuture<Void> chunkFuture = loadChunk(key.level(), key.x(), key.z())
                            .thenAccept(chunk -> {
                                if (cancelled || doneFuture.isDone()) {
                                    return;
                                }
                                int count = loadedCounter.incrementAndGet();
                                int loaded = totalLoaded.incrementAndGet();
                                server.execute(() -> {
                                    if (cancelled || doneFuture.isDone()) {
                                        return;
                                    }
                                    updateLoadingBossBar(loaded, totalAllChunks);
                                    if (debugEnabled) {
                                        for (ServerPlayer player : players) {
                                            LanguageService.Language lang = languageService.getLanguage(player);
                                            player.sendSystemMessage(Messages.get(lang, Messages.MessageKey.CHUNK_LOADED_WITH_COORDS,
                                                    key.x(), key.z(), count, totalChunks));
                                        }
                                    }
                                });
                            })
                            .exceptionally(ex -> {
                                if (!cancelled && !doneFuture.isDone()) {
                                    server.execute(() -> {
                                        for (ServerPlayer player : players) {
                                            LanguageService.Language lang = languageService.getLanguage(player);
                                            player.sendSystemMessage(Messages.get(lang, Messages.MessageKey.CHUNK_LOAD_ERROR, ex.getMessage()));
                                        }
                                    });
                                }
                                return null;
                            })
                            .whenComplete((ignored, throwable) -> {
                                inFlight.decrementAndGet();
                                schedulePump();
                            });
                    trackOperation(chunkFuture);
                }
            }

            private void schedulePump() {
                if (doneFuture.isDone() || cancelled) {
                    if (!doneFuture.isDone()) {
                        doneFuture.complete(null);
                    }
                    return;
                }
                if (!pumpScheduled.compareAndSet(false, true)) {
                    return;
                }
                CompletableFuture.runAsync(() -> {
                    try {
                        run();
                    } finally {
                        pumpScheduled.set(false);
                        if (!doneFuture.isDone() && (!queue.isEmpty() || inFlight.get() > 0)) {
                            schedulePump();
                        }
                    }
                });
            }
        };

        pump.run();
        return doneFuture;
    }

    private List<ServerPlayer> resolvePlayers(MinecraftServer server, List<PlayerScatterTarget> targets) {
        List<ServerPlayer> players = new ArrayList<>();
        for (PlayerScatterTarget target : targets) {
            ServerPlayer player = server.getPlayerList().getPlayer(target.playerId());
            if (player != null && !players.contains(player)) {
                players.add(player);
            }
        }
        return players;
    }

    private void deliver(ServerPlayer player, ServerLevel level, BlockPos pos, boolean clearInventory) {
        if (clearInventory) {
            player.getInventory().clearContent();
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            player.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
            player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
            player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        }
        player.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(level.dimension(), pos, player.getYRot(), player.getXRot()), true), false);
        LanguageService.Language lang = languageService.getLanguage(player);
        player.sendSystemMessage(Messages.get(lang, Messages.MessageKey.TELEPORTED_TO, formatLocation(pos)));
        if (!player.isAlive()) {
            // Cannot be teleported now, but will respawn at the new location.
            return;
        }
        player.stopRiding();
        player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Set.of(), player.getYRot(), player.getXRot(), false);
        player.resetFallDistance();
        protectionService.protect(player);
    }

    private boolean isSafeFloor(BlockState state) {
        return state.isSolidRender() && !UNSAFE_FLOOR_BLOCKS.contains(state.getBlock());
    }

    private boolean isPassable(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || state.getCollisionShape(level, pos).isEmpty();
    }

    private BlockPos fallbackRandomLocation(ServerLevel level) {
        BlockPos spawn = level.getLevelData().getRespawnData().pos();
        int offset = 5000 + random.nextInt(5000);
        return spawn.offset(offset, 0, offset);
    }

    private int randomCoordinate() {
        int range = maxScatterCoord - minScatterCoord;
        if (range <= 0) range = 1;
        int base = minScatterCoord + random.nextInt(range + 1);
        return random.nextBoolean() ? base : -base;
    }

    private boolean isFarEnough(ServerLevel level, int x, int z, List<ScatterLocation> existingLocations) {
        long minDistanceSq = (long) MIN_PLAYER_DISTANCE * (long) MIN_PLAYER_DISTANCE;
        for (ScatterLocation existing : existingLocations) {
            if (existing.level() != level) {
                continue;
            }
            double dx = existing.pos().getX() - x;
            double dz = existing.pos().getZ() - z;
            if ((dx * dx) + (dz * dz) < minDistanceSq) {
                return false;
            }
        }
        return true;
    }

    private Map<LanguageService.Language, ServerBossEvent> createScatterBossBar(Collection<? extends ServerPlayer> viewers, int totalPlayers) {
        Map<LanguageService.Language, ServerBossEvent> bars = new HashMap<>();

        for (LanguageService.Language lang : LanguageService.Language.values()) {
            Component title = Messages.get(lang, Messages.MessageKey.SCATTER_BOSS_BAR, 0, totalPlayers)
                    .copy()
                    .withStyle(ChatFormatting.WHITE);
            ServerBossEvent bossBar = new ServerBossEvent(UUID.randomUUID(), title, BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);
            bossBar.setProgress(totalPlayers == 0 ? 1.0f : 0.0f);
            bossBar.setVisible(true);
            bars.put(lang, bossBar);
        }

        for (ServerPlayer viewer : viewers) {
            LanguageService.Language lang = languageService.getLanguage(viewer);
            ServerBossEvent bar = bars.get(lang);
            if (bar != null) {
                bar.addPlayer(viewer);
            }
        }
        return bars;
    }

    private void updateScatterBossBar(Map<LanguageService.Language, ServerBossEvent> bossBars, int ready, int total) {
        if (bossBars == null || total <= 0) {
            return;
        }

        float progress = Math.min(1.0f, Math.max(0.0f, (float) ready / total));
        for (Map.Entry<LanguageService.Language, ServerBossEvent> entry : bossBars.entrySet()) {
            ServerBossEvent bossBar = entry.getValue();
            bossBar.setProgress(progress);
            bossBar.setName(Messages.get(entry.getKey(), Messages.MessageKey.SCATTER_BOSS_BAR, ready, total)
                    .copy()
                    .withStyle(ChatFormatting.WHITE));
        }
    }

    private void updateLoadingBossBar(int loadedChunks, int totalChunks) {
        if (currentBossBars.isEmpty() || totalChunks <= 0) {
            return;
        }
        float progress = Math.min(1.0f, Math.max(0.0f, (float) loadedChunks / totalChunks));
        int percent = Math.min(100, Math.max(0, Math.round(progress * 100.0f)));
        for (Map.Entry<LanguageService.Language, ServerBossEvent> entry : currentBossBars.entrySet()) {
            ServerBossEvent bossBar = entry.getValue();
            bossBar.setName(Messages.get(entry.getKey(), Messages.MessageKey.LOADING_CHUNKS_PERCENT, percent)
                    .copy()
                    .withStyle(ChatFormatting.WHITE));
            bossBar.setProgress(progress);
        }
    }

    private void hideScatterBossBar(Map<LanguageService.Language, ServerBossEvent> bossBars, boolean success, MinecraftServer server) {
        if (bossBars == null) {
            return;
        }

        if (success) {
            for (ServerBossEvent bossBar : bossBars.values()) {
                bossBar.removeAllPlayers();
                bossBar.setVisible(false);
            }
            return;
        }

        for (Map.Entry<LanguageService.Language, ServerBossEvent> entry : bossBars.entrySet()) {
            ServerBossEvent bossBar = entry.getValue();
            bossBar.setProgress(bossBar.getProgress());
            bossBar.setName(Messages.get(entry.getKey(), Messages.MessageKey.TELEPORTATION_STOPPED)
                    .copy()
                    .withStyle(ChatFormatting.WHITE));
        }

        if (server != null) {
            java.util.Timer timer = new java.util.Timer();
            timer.schedule(new java.util.TimerTask() {
                @Override
                public void run() {
                    server.execute(() -> {
                        for (ServerBossEvent bossBar : bossBars.values()) {
                            bossBar.removeAllPlayers();
                            bossBar.setVisible(false);
                        }
                    });
                }
            }, 2000L);
        }
    }

    public void clearBossBar() {
        for (ServerBossEvent bar : currentBossBars.values()) {
            bar.removeAllPlayers();
            bar.setVisible(false);
        }
        currentBossBars.clear();
    }

    public void cancel() {
        cancelled = true;
        pendingTeleports.clear();
        clearBossBar();
        for (CompletableFuture<?> operation : activeOperations) {
            if (operation != null && !operation.isDone()) {
                operation.cancel(false);
            }
        }
        activeOperations.clear();
    }

    public void onPlayerLanguageChanged(ServerPlayer player, LanguageService.Language oldLang, LanguageService.Language newLang) {
        if (player == null || oldLang == null || newLang == null || oldLang == newLang || currentBossBars.isEmpty()) {
            return;
        }

        ServerBossEvent oldBar = currentBossBars.get(oldLang);
        ServerBossEvent newBar = currentBossBars.get(newLang);
        if (oldBar != null) {
            oldBar.removePlayer(player);
        }
        if (newBar != null) {
            newBar.addPlayer(player);
        }
    }

    public void setDebugEnabled(boolean debugEnabled) {
        this.debugEnabled = debugEnabled;
    }

    private void trackOperation(CompletableFuture<?> future) {
        if (future != null && !future.isDone()) {
            activeOperations.add(future);
        }
    }

    private String formatLocation(BlockPos pos) {
        return "(" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")";
    }

    private record Scatter(MinecraftServer server, List<ParticipantTracker.Member> members, boolean relocation,
                           Map<LanguageService.Language, ServerBossEvent> bossBars) {
    }

    private record PendingTeleport(ServerLevel level, BlockPos location, boolean clearInventory) {
    }

    private record PlayerScatterTarget(UUID playerId, ServerLevel level, BlockPos location) {
    }

    private record ScatterLocation(ServerLevel level, BlockPos pos) {
    }

    private record ChunkKey(ServerLevel level, int x, int z) {
    }
}
