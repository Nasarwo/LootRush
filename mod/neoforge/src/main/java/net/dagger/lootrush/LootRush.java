package net.dagger.lootrush;

import com.mojang.logging.LogUtils;
import net.dagger.lootrush.service.RoundSettings;
import net.dagger.lootrush.service.VoteRules;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;

@Mod(LootRush.MODID)
public class LootRush {
    public static final String MODID = "lootrush";
    public static final Logger LOGGER = LogUtils.getLogger();

    private LootRushGameManager gameManager;
    private MinecraftServer server;

    public LootRush(ModContainer modContainer) {
        // NeoForge 26.3 renamed COMMON to LOCAL; keep the 1.6 file name so existing configs are picked up.
        modContainer.registerConfig(ModConfig.Type.LOCAL, Config.SPEC, MODID + "-common.toml");

        NeoForge.EVENT_BUS.register(this);
    }

    private void initGameManager() {
        if (gameManager != null) {
            return;
        }
        this.gameManager = new LootRushGameManager(
                new java.util.ArrayList<>(Config.BANNED_ITEMS.get()),
                Config.SWAP_INTERVAL_SECONDS.get(),
                Config.SCATTER_MIN_COORD.get(),
                Config.SCATTER_MAX_COORD.get(),
                Config::setBannedItems,
                new VoteRules.Settings(Config.VOTE_ENABLED.get(), Config.VOTE_SECONDS.get(), Config.VOTE_OPTIONS.get(), Config.VOTE_REROLLS.get()),
                new RoundSettings(Config.REJOIN_SECONDS.get(), Config.RELOCATE_VOTE_MINUTES.get(), Config.RELOCATE_VOTE_SECONDS.get())
        );
        NeoForge.EVENT_BUS.register(gameManager);
        if (server != null) {
            gameManager.setServer(server);
        }
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        LOGGER.info("LootRush server starting...");
        this.server = event.getServer();
        initGameManager();
        gameManager.setServer(server);
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        if (gameManager != null) {
            gameManager.onServerStopped();
        }
        this.server = null;
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        initGameManager();
        gameManager.registerCommands(event.getDispatcher());
    }
}
