package org.hystuck.systems.buffers;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.ArrayList;
import java.util.List;

public final class CloneBuffer {

    static final List<CloneBuffer.CloneEntry> clones = new ArrayList<>(128);
    private static long lastResetTick = -1L;

    private CloneBuffer() {
    }

    public static void resetIfNeeded(long currentTick) {
        if (currentTick != lastResetTick) {
            clones.clear();
            lastResetTick = currentTick;
        }
    }

    public static void add(Ref<EntityStore> ref,
                           Vector3d position) {
        clones.add(new CloneBuffer.CloneEntry(ref, position));
    }

    public static List<CloneBuffer.CloneEntry> getClones() {
        return clones;
    }

    public record CloneEntry(
            Ref<EntityStore> ref,
            Vector3d position) {
    }
}