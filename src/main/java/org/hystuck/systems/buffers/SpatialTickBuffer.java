package org.hystuck.systems.buffers;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

/**
 * Per-tick spatial scratch lists: collectors append positions; targeting systems read them in the same tick.
 * Cleared once per world tick via {@link #resetIfNeeded(long)}.
 */
public final class SpatialTickBuffer {

    /**
     * Entity reference and sampled position for one spatial list entry in the current tick.
     *
     * @param ref     entity in the world store
     * @param position position used for distance checks (typically feet or body center)
     */
    public record Entry(@Nonnull Ref<EntityStore> ref, @Nonnull Vector3d position) {
    }

    private static final List<Entry> MOBS = new ArrayList<>(128);
    private static final List<Entry> PLAYERS = new ArrayList<>(16);
    private static final List<Entry> CLONES = new ArrayList<>(128);
    private static long lastResetTick = -1L;

    private SpatialTickBuffer() {
    }

    /**
     * Clears mob, player, and clone lists when {@code currentTick} advances so each tick starts empty.
     *
     * @param currentTick world tick from {@link com.hypixel.hytale.server.core.universe.world.World#getTick()}
     */
    public static void resetIfNeeded(long currentTick) {
        if (currentTick != lastResetTick) {
            MOBS.clear();
            PLAYERS.clear();
            CLONES.clear();
            lastResetTick = currentTick;
        }
    }

    /**
     * Appends a mob to this tick's spatial list (for nearby queries).
     *
     * @param ref      mob entity reference
     * @param position position used for radius checks
     */
    public static void addMob(@Nonnull Ref<EntityStore> ref, @Nonnull Vector3d position) {
        MOBS.add(new Entry(ref, position));
    }

    /**
     * Appends a player to this tick's spatial list.
     *
     * @param ref      player entity reference
     * @param position position used for radius checks
     */
    public static void addPlayer(@Nonnull Ref<EntityStore> ref, @Nonnull Vector3d position) {
        PLAYERS.add(new Entry(ref, position));
    }

    /**
     * Appends a clone to this tick's spatial list.
     *
     * @param ref      clone entity reference
     * @param position position used for radius checks
     */
    public static void addClone(@Nonnull Ref<EntityStore> ref, @Nonnull Vector3d position) {
        CLONES.add(new Entry(ref, position));
    }

    /**
     * Mob scratch list for the active world tick.
     *
     * @return mutable list of mob entries for the current tick (cleared by {@link #resetIfNeeded(long)})
     */
    @Nonnull
    public static List<Entry> getMobs() {
        return MOBS;
    }

    /**
     * Player scratch list for the active world tick.
     *
     * @return mutable list of player entries for the current tick
     */
    @Nonnull
    public static List<Entry> getPlayers() {
        return PLAYERS;
    }

    /**
     * Clone scratch list for the active world tick.
     *
     * @return mutable list of clone entries for the current tick
     */
    @Nonnull
    public static List<Entry> getClones() {
        return CLONES;
    }
}
