package net.dagger.lootrush.service;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Temporary invulnerability after a teleport. The flag is saved with the player, so it is
 * lifted on quit and restored on join if the protection has not run out yet.
 */
public class ProtectionService {
    private static final int PROTECTION_TICKS = 500;

    private final Map<UUID, Integer> ticksLeft = new HashMap<>();

    public void protect(ServerPlayer player) {
        ticksLeft.put(player.getUUID(), PROTECTION_TICKS);
        player.setPermanentlyInvulnerable(true);
    }

    /** Called every server tick. */
    public void tick(MinecraftServer server) {
        Iterator<Map.Entry<UUID, Integer>> iterator = ticksLeft.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Integer> entry = iterator.next();
            int left = entry.getValue() - 1;
            if (left > 0) {
                entry.setValue(left);
                continue;
            }
            iterator.remove();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player != null) {
                player.setPermanentlyInvulnerable(false);
            }
        }
    }

    public void onPlayerJoin(ServerPlayer player) {
        if (ticksLeft.containsKey(player.getUUID())) {
            player.setPermanentlyInvulnerable(true);
        }
    }

    public void onPlayerQuit(ServerPlayer player) {
        if (ticksLeft.containsKey(player.getUUID())) {
            player.setPermanentlyInvulnerable(false);
        }
    }

    public void clear() {
        ticksLeft.clear();
    }
}
