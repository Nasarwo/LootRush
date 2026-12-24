package net.dagger.lootrush;

import net.dagger.lootrush.service.RoundSettings;
import net.dagger.lootrush.service.VoteRules;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LootRush implements ModInitializer {
	public static final String MOD_ID = "lootrush";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	private LootRushGameManager gameManager;
	private MinecraftServer server;
	private Config config;

	@Override
	public void onInitialize() {
		config = Config.load();

		ServerLifecycleEvents.SERVER_STARTING.register(server -> {
			this.server = server;
			initGameManager();
			gameManager.setServer(server);
		});

		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			if (gameManager != null) {
				gameManager.onServerStopped();
			}
			this.server = null;
		});

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			initGameManager();
			gameManager.registerCommands(dispatcher);
		});

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (gameManager != null) {
				gameManager.onServerTick();
				for (ServerPlayer player : server.getPlayerList().getPlayers()) {
					gameManager.onPlayerTick(player);
				}
			}
		});

		ServerPlayerEvents.JOIN.register(player -> {
			if (gameManager != null) {
				gameManager.onPlayerJoin(player);
			}
		});

		// Runs before the player is saved, unlike the network disconnect event.
		ServerPlayerEvents.LEAVE.register(player -> {
			if (gameManager != null) {
				gameManager.onPlayerQuit(player);
			}
		});

		ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
			if (entity instanceof ServerPlayer player && gameManager != null) {
				gameManager.onPlayerDeath(player);
			}
		});

		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, damageSource, amount) ->
				!(entity instanceof ServerPlayer player) || gameManager == null || gameManager.shouldAllowDamage(player));

		UseItemCallback.EVENT.register((player, world, hand) -> {
			if (!(player instanceof ServerPlayer serverPlayer) || gameManager == null) {
				return InteractionResult.PASS;
			}
			Item item = player.getItemInHand(hand).getItem();
			gameManager.onPotentialTargetItemInteraction(serverPlayer, item);
			return InteractionResult.PASS;
		});

		PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
			if (!(player instanceof ServerPlayer serverPlayer) || gameManager == null) {
				return true;
			}
			return gameManager.canBreakBlock(serverPlayer);
		});
	}

	private void initGameManager() {
		if (gameManager != null) {
			return;
		}
		gameManager = new LootRushGameManager(
				config.bannedItems,
				config.swapIntervalSeconds,
				config.scatterMinCoord,
				config.scatterMaxCoord,
				config::setBannedItems,
				new VoteRules.Settings(config.voteEnabled, config.voteSeconds, config.voteOptions, config.voteRerolls),
				new RoundSettings(config.rejoinSeconds, config.relocateVoteMinutes, config.relocateVoteSeconds));
		if (server != null) {
			gameManager.setServer(server);
		}
	}
}
