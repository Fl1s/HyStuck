package org.hystuck.systems.buffers;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.ArrayList;
import java.util.List;

public final class PlayerBuffer {

    static final List<PlayerEntry> players = new ArrayList<>(16);
    private static long lastResetTick = -1L;

    private PlayerBuffer() {
    }

    public static void resetIfNeeded(long currentTick) {
        if (currentTick != lastResetTick) {
            players.clear();
            lastResetTick = currentTick;
        }
    }

    public static void add(Ref<EntityStore> ref, Vector3d position) {
        players.add(new PlayerEntry(ref, position));
    }

    public static List<PlayerEntry> getPlayers() {
        return players;
    }

    public record PlayerEntry(Ref<EntityStore> ref, Vector3d position) {
    }
}