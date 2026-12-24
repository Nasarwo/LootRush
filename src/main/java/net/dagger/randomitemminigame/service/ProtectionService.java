package net.dagger.randomitemminigame.service;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Temporary invulnerability after a teleport. The flag is saved with the player, so it is
 * lifted on quit and restored on join if the protection has not run out yet.
 */
public class ProtectionService {
	private static final int PROTECTION_TICKS = 500;

	private final JavaPlugin plugin;
	private final Map<UUID, Integer> endTicks = new HashMap<>();

	public ProtectionService(JavaPlugin plugin) {
		this.plugin = plugin;
	}

	public void protect(Player player) {
		UUID id = player.getUniqueId();
		int endTick = Bukkit.getCurrentTick() + PROTECTION_TICKS;
		endTicks.put(id, endTick);
		apply(player);
		Bukkit.getScheduler().runTaskLater(plugin, () -> {
			// A later protect() call has its own end tick and its own task.
			if (endTicks.remove(id, endTick)) {
				Player current = Bukkit.getPlayer(id);
				if (current != null) {
					lift(current);
				}
			}
		}, PROTECTION_TICKS);
	}

	public void onPlayerJoin(Player player) {
		if (endTicks.containsKey(player.getUniqueId())) {
			apply(player);
		}
	}

	public void onPlayerQuit(Player player) {
		if (endTicks.containsKey(player.getUniqueId())) {
			lift(player);
		}
	}

	public void liftAll() {
		for (UUID id : endTicks.keySet()) {
			Player player = Bukkit.getPlayer(id);
			if (player != null) {
				lift(player);
			}
		}
		endTicks.clear();
	}

	private static void apply(Player player) {
		player.setInvulnerable(true);
		player.setNoDamageTicks(Integer.MAX_VALUE);
	}

	private static void lift(Player player) {
		player.setInvulnerable(false);
		player.setNoDamageTicks(20);
	}
}
