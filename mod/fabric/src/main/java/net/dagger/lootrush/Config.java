package net.dagger.lootrush;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("lootrush.json");

    private static final List<String> DEFAULT_BANNED_ITEMS = List.of(
            "minecraft:structure_block", "minecraft:jigsaw", "minecraft:command_block",
            "minecraft:repeating_command_block", "minecraft:chain_command_block", "minecraft:barrier",
            "minecraft:debug_stick", "minecraft:knowledge_book", "minecraft:light", "minecraft:bundle",
            "minecraft:bedrock", "minecraft:budding_amethyst", "minecraft:command_block_minecart",
            "minecraft:spawner", "minecraft:reinforced_deepslate", "minecraft:structure_void",
            "minecraft:end_portal_frame", "minecraft:end_portal", "minecraft:end_gateway",
            "minecraft:nether_portal", "minecraft:farmland", "minecraft:dirt_path", "minecraft:vault",
            "minecraft:crimson_nylium", "minecraft:warped_nylium", "minecraft:suspicious_sand",
            "minecraft:suspicious_gravel", "minecraft:ice", "minecraft:packed_ice", "minecraft:blue_ice",
            "minecraft:frosted_ice", "minecraft:bee_nest", "minecraft:large_amethyst_bud",
            "minecraft:medium_amethyst_bud", "minecraft:small_amethyst_bud", "minecraft:amethyst_cluster",
            "minecraft:brown_mushroom_block", "minecraft:red_mushroom_block", "minecraft:mushroom_stem",
            "minecraft:grass_block", "minecraft:mycelium", "minecraft:podzol", "minecraft:snow_block",
            "minecraft:tube_coral_block", "minecraft:brain_coral_block", "minecraft:bubble_coral_block",
            "minecraft:fire_coral_block", "minecraft:horn_coral_block", "minecraft:dead_tube_coral_block",
            "minecraft:dead_brain_coral_block", "minecraft:dead_bubble_coral_block",
            "minecraft:dead_fire_coral_block", "minecraft:dead_horn_coral_block", "minecraft:sculk",
            "minecraft:sculk_sensor", "minecraft:calibrated_sculk_sensor", "minecraft:sculk_shrieker",
            "minecraft:sculk_vein", "minecraft:sculk_catalyst", "REGEX:^minecraft:music_disc.*",
            "REGEX:^minecraft:disc_fragment.*", "REGEX:.*_spawn_egg", "REGEX:.*_ore",
            "REGEX:^minecraft:infested_.*", "REGEX:.*portal.*", "REGEX:.*command_block.*",
            "REGEX:.*structure.*", "REGEX:.*barrier.*", "REGEX:.*vault.*",
            "REGEX:^minecraft:sculk.*", "REGEX:.*debug_stick.*", "REGEX:.*reinforced_deepslate.*",
            "REGEX:.*budding_amethyst.*", "REGEX:.*spawner.*", "REGEX:.*suspicious.*",
            "REGEX:.*sherd.*", "REGEX:.*coral_block.*", "REGEX:.*mushroom_block.*",
            "REGEX:.*mushroom_stem.*", "REGEX:.*amethyst_bud.*",
            // Explorer maps (26.3+): only from cartographer trades and structure loot.
            "REGEX:^minecraft:(?!filled_).*_map$",
            // Copper between fresh and fully oxidized, waxed or not: it takes too long to get.
            "REGEX:^minecraft:(waxed_)?(exposed|weathered)_.*"
    );

    @SerializedName("banned-items")
    public List<String> bannedItems = new ArrayList<>(DEFAULT_BANNED_ITEMS);
    @SerializedName("swap-interval-seconds")
    public int swapIntervalSeconds = 300;
    @SerializedName("scatter-min-coord")
    public int scatterMinCoord = 10000;
    @SerializedName("scatter-max-coord")
    public int scatterMaxCoord = 100000;
    @SerializedName("vote-enabled")
    public boolean voteEnabled = true;
    @SerializedName("vote-seconds")
    public int voteSeconds = 30;
    @SerializedName("vote-options")
    public int voteOptions = 3;
    @SerializedName("vote-rerolls")
    public int voteRerolls = 3;
    @SerializedName("rejoin-seconds")
    public int rejoinSeconds = 300;
    @SerializedName("relocate-vote-minutes")
    public int relocateVoteMinutes = 30;
    @SerializedName("relocate-vote-seconds")
    public int relocateVoteSeconds = 60;

    public static Config load() {
        Config config = new Config();
        if (Files.exists(CONFIG_PATH)) {
            try {
                Config loaded = GSON.fromJson(Files.readString(CONFIG_PATH), Config.class);
                if (loaded != null) {
                    config = loaded;
                }
            } catch (Exception exception) {
                LootRush.LOGGER.warn("Failed to read {}, using defaults", CONFIG_PATH, exception);
            }
        }

        config.normalize();
        config.save();
        return config;
    }

    public void setBannedItems(List<String> entries) {
        bannedItems = new ArrayList<>(entries);
        normalize();
        save();
    }

    private void normalize() {
        if (bannedItems == null) {
            bannedItems = new ArrayList<>(DEFAULT_BANNED_ITEMS);
        } else {
            bannedItems = new ArrayList<>(bannedItems);
        }
        swapIntervalSeconds = clamp(swapIntervalSeconds, 10, 3600);
        scatterMinCoord = clamp(scatterMinCoord, 0, 1_000_000);
        scatterMaxCoord = clamp(scatterMaxCoord, 1000, 1_000_000);
        voteSeconds = clamp(voteSeconds, 5, 300);
        voteOptions = clamp(voteOptions, 2, 5);
        voteRerolls = clamp(voteRerolls, 0, 10);
        rejoinSeconds = clamp(rejoinSeconds, 0, 3600);
        relocateVoteMinutes = clamp(relocateVoteMinutes, 0, 600);
        relocateVoteSeconds = clamp(relocateVoteSeconds, 10, 300);
    }

    private void save() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.writeString(CONFIG_PATH, GSON.toJson(this));
        } catch (IOException exception) {
            LootRush.LOGGER.warn("Failed to write {}", CONFIG_PATH, exception);
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private Config() {
    }
}
