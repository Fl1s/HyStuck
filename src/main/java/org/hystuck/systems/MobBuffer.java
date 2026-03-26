package org.hystuck.systems;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3f;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import java.util.ArrayList;
import java.util.List;

public final class MobBuffer {

    private static long lastResetTick = -1L;
    static final List<MobEntry> mobs = new ArrayList<>(128);

    private MobBuffer() {}

    public static void resetIfNeeded(long currentTick) {
        if (currentTick != lastResetTick) {
            mobs.clear();
            lastResetTick = currentTick;
        }
    }

    public static void add(Ref<EntityStore> ref,
                           Vector3d position, Vector3f rotation) {
        mobs.add(new MobEntry(ref, position));
    }

    public static List<MobEntry> getMobs() {
        return mobs;
    }

    public record MobEntry(
            Ref<EntityStore> ref,
            Vector3d position) {}
}