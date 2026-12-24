package net.dagger.randomitemminigame;

import java.util.Objects;

import net.dagger.randomitemminigame.service.RoundSettings;
import net.dagger.randomitemminigame.service.VoteService;

import org.bukkit.Server;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class LootRushMod extends JavaPlugin {
	public static JavaPlugin plugin;
	public static Server server;

	private LootRushGameManager gameManager;

	@Override
	public void onEnable() {
		plugin = this;
		server = this.getServer();

		saveDefaultConfig();
		reloadConfig();

		gameManager = new LootRushGameManager(
				this,
				getConfig().getStringList("banned-items"),
				getConfig().getInt("swap-interval-seconds", 300),
				getConfig().getInt("scatter-min-coord", 10000),
				getConfig().getInt("scatter-max-coord", 100000),
				new VoteService.Settings(
						getConfig().getBoolean("vote-enabled", true),
						getConfig().getInt("vote-seconds", 30),
						getConfig().getInt("vote-options", 3),
						getConfig().getInt("vote-rerolls", 3)),
				new RoundSettings(
						getConfig().getInt("rejoin-seconds", 300),
						getConfig().getInt("relocate-vote-minutes", 30),
						getConfig().getInt("relocate-vote-seconds", 60)));
		getServer().getPluginManager().registerEvents(gameManager, this);

		PluginCommand command = Objects.requireNonNull(getCommand("lootrush"),
				"Command lootrush is not defined in plugin.yml");
		command.setExecutor(gameManager);
		command.setTabCompleter(gameManager);
	}

	@Override
	public void onDisable() {
		if (gameManager != null) {
			gameManager.shutdown();
		}
	}
}
