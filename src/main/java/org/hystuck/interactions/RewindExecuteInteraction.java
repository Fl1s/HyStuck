package org.hystuck.interactions;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.protocol.*;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.inventory.transaction.ItemStackSlotTransaction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.RootInteraction;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.SimpleInstantInteraction;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.systems.NPCDamageSystems;
import org.hystuck.HyStuck;
import org.hystuck.components.*;
import org.hystuck.service.RewindService;
import org.hystuck.service.RewindTracker;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;

/**
 * Charged interaction: rewinds nearby mobs and clones, optionally other players, then attaches
 * {@link org.hystuck.components.RewindPendingComponent} for clone spawn. Duration scales with charge:
 * {@code rewindSeconds = (chargeTime / maxChargeTime) * maxRewindSeconds}.
 */
public class RewindExecuteInteraction extends SimpleInstantInteraction {

    /**
     * Codec for asset/config loading of this interaction.
     */
    public static BuilderCodec<RewindExecuteInteraction> CODEC;

    /**
     * Upper bound on charge time in seconds (input to normalized charge).
     */
    protected float maxChargeTime = 6.0F;
    /**
     * Maximum rewind span in seconds at full charge.
     */
    protected float maxRewindSeconds = 60.0F;
    /**
     * When true, {@link RewindService} may shorten requested seconds to available history.
     */
    protected boolean clampToAvailable = true;
    /**
     * Durability removed from the held item when {@link #consumeItem} is false.
     */
    protected double durabilityCost = 0.0;
    /**
     * Whether to remove one item from the held stack instead of durability.
     */
    protected boolean consumeItem = false;
    /**
     * Optional interaction cooldown configuration.
     */
    @Nullable
    protected InteractionCooldown cooldown = null;
    /**
     * Rewind playback speed passed to {@link RewindService#triggerRewind}.
     */
    protected float playbackSpeed = 2.0F;

    /**
     * Creates a default-configured interaction instance (codec may override fields).
     */
    public RewindExecuteInteraction() {
    }

    /**
     * Marks the interaction chain as failed (no rewind applied).
     */
    private static void fail(@Nonnull InteractionContext context) {
        context.getState().state = InteractionState.Failed;
    }

    /**
     * Counts how many targets successfully entered rewind vs skipped (e.g. no history).
     *
     * @param rewound number of successful or already-rewinding targets counted as applied
     * @param skipped targets that could not rewind
     */
    private record RewindBatchCounts(int rewound, int skipped) {
    }

    /**
     * Invokes {@link RewindService#triggerRewind} for each target, skipping duplicates in {@code alreadyQueued}.
     *
     * @param skippedKind label for log lines when a target is skipped
     * @return counts for logging and success checks
     */
// RewindExecuteInteraction — добавить trackerOwner в сигнатуру rewindTargets
    @Nonnull
    private RewindBatchCounts rewindTargets(@Nonnull CommandBuffer<EntityStore> cb,
                                            @Nonnull World world,
                                            float rewindSeconds,
                                            @Nonnull Set<Ref<EntityStore>> alreadyQueued,
                                            @Nonnull List<Ref<EntityStore>> targets,
                                            @Nonnull String skippedKind,
                                            @Nonnull Ref<EntityStore> trackerOwner) {
        int rewound = 0;
        int skipped = 0;
        for (Ref<EntityStore> targetRef : targets) {
            if (!alreadyQueued.add(targetRef)) continue;
            RewindService.RewindResult result = RewindService.triggerRewind(
                    targetRef, cb, world, rewindSeconds,
                    this.clampToAvailable, this.playbackSpeed, trackerOwner); // ← передаём trackerOwner
            if (result instanceof RewindService.RewindResult.Success
                    || result instanceof RewindService.RewindResult.AlreadyRewinding) {
                rewound++;
            } else {
                skipped++;
                HyStuck.get().getLogger().at(Level.FINE).log(
                        "[Rewind] Skipped %s: %s", skippedKind, RewindService.getErrorMessage(result));

            }
        }
        return new RewindBatchCounts(rewound, skipped);
    }
    /**
     * @return server-authoritative interaction (charge time and targets resolved on the server)
     */
    @Nonnull
    @Override
    public WaitForDataFrom getWaitForDataFrom() {
        return WaitForDataFrom.Server;
    }

    /**
     * Computes rewind duration from charge, rewinds nearby mobs/clones/players, then queues
     * {@link RewindPendingComponent} for clone spawn after rewinds complete.
     *
     * @param type            interaction type
     * @param context         runtime context (entity, buffer, held item)
     * @param cooldownHandler optional cooldown registration
     */
    @Override
    protected void firstRun(@Nonnull InteractionType type,
                            @Nonnull InteractionContext context,
                            @Nonnull CooldownHandler cooldownHandler) {

        Ref<EntityStore> playerRef = context.getEntity();
        CommandBuffer<EntityStore> cb = context.getCommandBuffer();

        if (cb == null) {
            fail(context);
            return;
        }

        Player playerComponent = cb.getComponent(playerRef, Player.getComponentType());
        if (playerComponent == null) {
            fail(context);
            return;
        }

        ItemStack heldItem = context.getHeldItem();
        if (heldItem != null && heldItem.isBroken()) {
            fail(context);
            return;
        }

        PlayerRecordingComponent recording = cb.getComponent(playerRef, PlayerRecordingComponent.getComponentType());
        if (recording == null) {
            HyStuck.get().getLogger().at(Level.WARNING).log("[RewindExecuteInteraction] No PlayerRecordingComponent on player");
            fail(context);
            return;
        }

        float chargeValue = Math.min(context.getChain().getTimeInSeconds(), this.maxChargeTime);
        float normalizedCharge = chargeValue / this.maxChargeTime;
        float rewindSeconds = normalizedCharge * this.maxRewindSeconds;
        World world = cb.getExternalData().getWorld();

        RewindTrackerComponent tracker = cb.getComponent(
                playerRef, RewindTrackerComponent.getComponentType());
        if (tracker == null) {
            fail(context);
            return;
        }
        tracker.reset();

        CloneSpawnCounterComponent counter = cb.getComponent(
                playerRef, CloneSpawnCounterComponent.getComponentType());
        if (counter != null) {
            counter.reset();
        }

        Set<Ref<EntityStore>> alreadyQueued = new HashSet<>();

        NearbyMobComponent mobTarget = cb.getComponent(playerRef, NearbyMobComponent.getComponentType());
        if (mobTarget == null || !mobTarget.hasMobs()) {
            fail(context);
            HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] No mobs in chunk radius to rewind");
        } else {
            List<Ref<EntityStore>> mobs = mobTarget.getNearbyMobs();
            RewindBatchCounts mobCounts = rewindTargets(cb, world, rewindSeconds, alreadyQueued, mobs, "mob", playerRef);
            if (mobCounts.rewound() == 0) {
                fail(context);
                HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] All %d mob(s) skipped (no history or already rewinding)", mobs.size());
            }
            HyStuck.get().getLogger().at(Level.INFO).log("[Rewind] Rewound %d mob(s) for %.1fs (skipped=%d)",
                    mobCounts.rewound(), rewindSeconds, mobCounts.skipped());
        }

        NearbyCloneComponent cloneTarget = cb.getComponent(playerRef, NearbyCloneComponent.getComponentType());
        if (cloneTarget == null || !cloneTarget.hasClones()) {
            fail(context);
            HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] No clones in chunk radius to rewind");
        } else {
            List<Ref<EntityStore>> clones = cloneTarget.getNearbyClones();
            RewindBatchCounts cloneCounts = rewindTargets(cb, world, rewindSeconds, alreadyQueued, clones, "clone", playerRef);
            if (cloneCounts.rewound() == 0) {
                fail(context);
                HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] All %d clone(s) skipped (no history or already rewinding)", clones.size());
            }
            HyStuck.get().getLogger().at(Level.INFO).log("[Rewind] Rewound %d clone(s) for %.1fs (skipped=%d)",
                    cloneCounts.rewound(), rewindSeconds, cloneCounts.skipped());
        }

        NearbyPlayerComponent nearbyPlayers = cb.getComponent(playerRef, NearbyPlayerComponent.getComponentType());
        if (nearbyPlayers != null) {
            for (Ref<EntityStore> otherPlayerRef : nearbyPlayers.getPlayers()) {
                if (!alreadyQueued.add(otherPlayerRef)) continue;
                RewindService.RewindResult result = RewindService.triggerRewind(
                        otherPlayerRef, cb, world, rewindSeconds, this.clampToAvailable, this.playbackSpeed);
                if (result instanceof RewindService.RewindResult.Success) {
                    HyStuck.get().getLogger().at(Level.INFO).log(
                            "[Rewind] Also rewound player ref=%s", otherPlayerRef);
                }
            }
        }

        if (cb.getComponent(playerRef, RewindPendingComponent.getComponentType()) != null) {
            cb.removeComponent(playerRef, RewindPendingComponent.getComponentType());
        }

        cb.addComponent(playerRef,
                RewindPendingComponent.getComponentType(),
                new RewindPendingComponent(rewindSeconds));

        HyStuck.get().getLogger().at(Level.INFO).log(
                "[RewindExecuteInteraction] Player rewinded for %.1fs", rewindSeconds);

        consumeItemCost(context, cb, playerRef);

        triggerCooldown(cooldownHandler);

        context.getState().state = InteractionState.Finished;
    }

    /**
     * Starts the configured cooldown on the handler when {@link #cooldown} is set.
     */
    private void triggerCooldown(@Nonnull CooldownHandler cooldownHandler) {
        if (this.cooldown == null || this.cooldown.cooldown <= 0.0F) return;
        String id = this.cooldown.cooldownId != null ? this.cooldown.cooldownId : "rewind_cooldown";
        CooldownHandler.Cooldown cd = cooldownHandler.getCooldown(
                id, this.cooldown.cooldown,
                this.cooldown.chargeTimes != null ? this.cooldown.chargeTimes : new float[0],
                true, this.cooldown.interruptRecharge);
        cd.setCooldownMax(this.cooldown.cooldown);
        cd.deductCharge();
    }

    /**
     * Consumes stack quantity or durability from the held item when configured.
     */
    private void consumeItemCost(@Nonnull InteractionContext context,
                                 @Nonnull CommandBuffer<EntityStore> cb,
                                 @Nonnull Ref<EntityStore> ref) {
        ItemStack heldItem = context.getHeldItem();
        if (heldItem == null) return;

        if (this.consumeItem) {
            if (heldItem.getQuantity() > 1) {
                context.setHeldItem(heldItem.withQuantity(heldItem.getQuantity() - 1));
            } else {
                ItemContainer container = context.getHeldItemContainer();
                if (container != null) container.removeItemStackFromSlot(context.getHeldItemSlot(), 1);
            }
        } else if (this.durabilityCost > 0.0) {
            ItemStack newItem = heldItem.withIncreasedDurability(-this.durabilityCost);
            ItemContainer container = context.getHeldItemContainer();
            if (container != null) {
                ItemStackSlotTransaction tx = container.setItemStackForSlot(
                        context.getHeldItemSlot(), newItem);
                if (tx.succeeded()) context.setHeldItem(newItem);
            }
        }
    }

    /**
     * @return packet sent to the client to show cooldown UI when applicable
     */
    @Nonnull
    @Override
    protected Interaction generatePacket() {
        return new TriggerCooldownInteraction();
    }

    /**
     * @return {@code true} if a cooldown is configured (needs sync), or the superclass requires sync
     */
    @Override
    public boolean needsRemoteSync() {
        return this.cooldown != null || super.needsRemoteSync();
    }

    /**
     * @return debug string including configured charge and clamp settings
     */
    @Nonnull
    @Override
    public String toString() {
        return "RewindExecuteInteraction{maxChargeTime=" + maxChargeTime
                + ", maxRewindSeconds=" + maxRewindSeconds
                + ", clampToAvailable=" + clampToAvailable
                + "} " + super.toString();
    }

    static {
        BuilderCodec.Builder<RewindExecuteInteraction> b = BuilderCodec.builder(
                        RewindExecuteInteraction.class,
                        RewindExecuteInteraction::new,
                        SimpleInstantInteraction.CODEC)
                .documentation("Unified Rewind + Paradox clone spawn interaction.")

                .appendInherited(new KeyedCodec<>("MaxChargeTime", Codec.FLOAT),
                        (i, v) -> i.maxChargeTime = v, i -> i.maxChargeTime,
                        (i, p) -> i.maxChargeTime = p.maxChargeTime).documentation("Maximum charge duration").add()

                .appendInherited(new KeyedCodec<>("MaxRewindSeconds", Codec.FLOAT),
                        (i, v) -> i.maxRewindSeconds = v, i -> i.maxRewindSeconds,
                        (i, p) -> i.maxRewindSeconds = p.maxRewindSeconds).documentation("Maximum rewind duration").add()

                .appendInherited(new KeyedCodec<>("ClampToAvailable", Codec.BOOLEAN),
                        (i, v) -> i.clampToAvailable = v, i -> i.clampToAvailable,
                        (i, p) -> i.clampToAvailable = p.clampToAvailable).documentation("Clamp rewind to available history").add()

                .appendInherited(new KeyedCodec<>("DurabilityCost", Codec.DOUBLE),
                        (i, v) -> i.durabilityCost = v, i -> i.durabilityCost,
                        (i, p) -> i.durabilityCost = p.durabilityCost).documentation("Durability consumed").add()

                .appendInherited(new KeyedCodec<>("ConsumeItem", Codec.BOOLEAN),
                        (i, v) -> i.consumeItem = v, i -> i.consumeItem,
                        (i, p) -> i.consumeItem = p.consumeItem).documentation("Whether to consume item").add()

                .appendInherited(new KeyedCodec<>("Cooldown", RootInteraction.COOLDOWN_CODEC),
                        (i, v) -> i.cooldown = v, i -> i.cooldown,
                        (i, p) -> i.cooldown = p.cooldown).documentation("Cooldown triggered").add()

                .appendInherited(new KeyedCodec<>("PlaybackSpeed", Codec.FLOAT),
                        (i, v) -> i.playbackSpeed = v, i -> i.playbackSpeed,
                        (i, p) -> i.playbackSpeed = p.playbackSpeed).documentation("Playback speed multiplier").add();

        CODEC = b.build();
    }
}