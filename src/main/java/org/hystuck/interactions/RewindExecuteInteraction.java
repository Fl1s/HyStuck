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
import org.hystuck.GameConstants;
import org.hystuck.HyStuck;
import org.hystuck.components.*;
import org.hystuck.service.RewindService;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;

/**
 * Charged interaction: rewinds nearby mobs and clones, optionally other players, then attaches
 * {@link RewindPendingComponent} for clone spawn. Duration scales with charge:
 * {@code rewindSeconds = (chargeTime / maxChargeTime) * maxRewindSeconds}.
 */
public class RewindExecuteInteraction extends SimpleInstantInteraction {

    /**
     * Codec for asset/config loading of this interaction.
     */
    public static BuilderCodec<RewindExecuteInteraction> CODEC;

    /**
     * Optional interaction cooldown configuration.
     */
    @Nullable
    public static InteractionCooldown cooldown = null;

    /**
     * When true, {@link RewindService} may shorten requested seconds to available history.
     */
    public static boolean clampToAvailable = true;

    static {
        BuilderCodec.Builder<RewindExecuteInteraction> b = BuilderCodec.builder(
                        RewindExecuteInteraction.class,
                        RewindExecuteInteraction::new,
                        SimpleInstantInteraction.CODEC)
                .documentation("Unified Rewind + Paradox clone spawn interaction.")

                .appendInherited(new KeyedCodec<>("MaxChargeTime", Codec.FLOAT),
                        (i, v) -> GameConstants.maxChargeTime = v, i -> GameConstants.maxChargeTime,
                        (i, p) -> GameConstants.maxChargeTime = GameConstants.maxChargeTime).documentation("Maximum charge duration").add()

                .appendInherited(new KeyedCodec<>("MaxRewindSeconds", Codec.FLOAT),
                        (i, v) -> GameConstants.maxRewindSeconds = v, i -> GameConstants.maxRewindSeconds,
                        (i, p) -> GameConstants.maxRewindSeconds = GameConstants.maxRewindSeconds).documentation("Maximum rewind duration").add()

                .appendInherited(new KeyedCodec<>("ClampToAvailable", Codec.BOOLEAN),
                        (i, v) -> clampToAvailable = v, i -> clampToAvailable,
                        (i, p) -> clampToAvailable = clampToAvailable).documentation("Clamp rewind to available history").add()

                .appendInherited(new KeyedCodec<>("DurabilityCost", Codec.DOUBLE),
                        (i, v) -> GameConstants.durabilityCost = v, i -> GameConstants.durabilityCost,
                        (i, p) -> GameConstants.durabilityCost = GameConstants.durabilityCost).documentation("Durability consumed").add()

                .appendInherited(new KeyedCodec<>("ConsumeItem", Codec.BOOLEAN),
                        (i, v) -> GameConstants.consumeItem = v, i -> GameConstants.consumeItem,
                        (i, p) -> GameConstants.consumeItem = GameConstants.consumeItem).documentation("Whether to consume item").add()

                .appendInherited(new KeyedCodec<>("Cooldown", RootInteraction.COOLDOWN_CODEC),
                        (i, v) -> cooldown = v, i -> cooldown,
                        (i, p) -> cooldown = cooldown).documentation("Cooldown triggered").add()

                .appendInherited(new KeyedCodec<>("PlaybackSpeed", Codec.FLOAT),
                        (i, v) -> GameConstants.playbackSpeed = v, i -> GameConstants.playbackSpeed,
                        (i, p) -> GameConstants.playbackSpeed = GameConstants.playbackSpeed).documentation("Playback speed multiplier").add();

        CODEC = b.build();
    }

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
     * Invokes {@link RewindService#triggerRewind} for each target, skipping duplicates in {@code alreadyQueued}.
     *
     * @param cb            command buffer for rewind and tracker updates
     * @param world         world providing the current tick
     * @param rewindSeconds requested rewind duration
     * @param alreadyQueued refs already scheduled in this batch (deduplication)
     * @param targets       entities to rewind
     * @param skippedKind   label for log lines when a target is skipped
     * @param trackerOwner  entity whose {@link RewindTrackerComponent} counts active rewinds
     * @return counts for logging and success checks
     */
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
                    clampToAvailable, GameConstants.playbackSpeed, trackerOwner);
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
    protected void firstRun(@Nonnull InteractionType type, @Nonnull InteractionContext context, @Nonnull CooldownHandler cooldownHandler) {
        Ref<EntityStore> playerRef = context.getEntity();
        CommandBuffer<EntityStore> cb = context.getCommandBuffer();
        if (cb == null) {
            fail(context);
        } else {
            Player playerComponent = cb.getComponent(playerRef, Player.getComponentType());
            if (playerComponent == null) {
                fail(context);
            } else {
                ItemStack heldItem = context.getHeldItem();
                if (heldItem != null && heldItem.isBroken()) {
                    fail(context);
                } else {
                    PlayerRecordingComponent recording = cb.getComponent(playerRef, PlayerRecordingComponent.getComponentType());
                    if (recording == null) {
                        HyStuck.get().getLogger().at(Level.WARNING).log("[RewindExecuteInteraction] No PlayerRecordingComponent on player");
                        fail(context);
                    } else {
                        float chargeValue = 0.0F;
                        if (context.getChain() != null) {
                            chargeValue = Math.min(context.getChain().getTimeInSeconds(), GameConstants.maxChargeTime);
                        }

                        float normalizedCharge = chargeValue / GameConstants.maxChargeTime;
                        float rewindSeconds = normalizedCharge * GameConstants.maxRewindSeconds;
                        World world = cb.getExternalData().getWorld();
                        RewindTrackerComponent tracker = cb.getComponent(playerRef, RewindTrackerComponent.getComponentType());
                        if (tracker == null) {
                            fail(context);
                        } else {
                            tracker.reset();
                            Set<Ref<EntityStore>> alreadyQueued = new HashSet();
                            NearbyMobComponent mobTarget = cb.getComponent(playerRef, NearbyMobComponent.getComponentType());
                            if (mobTarget != null && mobTarget.hasMobs()) {
                                List<Ref<EntityStore>> mobs = mobTarget.getNearbyMobs();
                                RewindBatchCounts mobCounts = this.rewindTargets(cb, world, rewindSeconds, alreadyQueued, mobs, "mob", playerRef);
                                if (mobCounts.rewound() == 0) {
                                    fail(context);
                                    HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] All %d mob(s) skipped (no history or already rewinding)", mobs.size());
                                }

                                HyStuck.get().getLogger().at(Level.INFO).log("[Rewind] Rewound %d mob(s) for %.1fs (skipped=%d)", mobCounts.rewound(), rewindSeconds, mobCounts.skipped());
                            } else {
                                fail(context);
                                HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] No mobs in chunk radius to rewind");
                            }

                            NearbyCloneComponent cloneTarget = cb.getComponent(playerRef, NearbyCloneComponent.getComponentType());
                            if (cloneTarget != null && cloneTarget.hasClones()) {
                                List<Ref<EntityStore>> clones = cloneTarget.getNearbyClones();
                                RewindBatchCounts cloneCounts = this.rewindTargets(cb, world, rewindSeconds, alreadyQueued, clones, "clone", playerRef);
                                if (cloneCounts.rewound() == 0) {
                                    fail(context);
                                    HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] All %d clone(s) skipped (no history or already rewinding)", clones.size());
                                }

                                HyStuck.get().getLogger().at(Level.INFO).log("[Rewind] Rewound %d clone(s) for %.1fs (skipped=%d)", cloneCounts.rewound(), rewindSeconds, cloneCounts.skipped());
                            } else {
                                fail(context);
                                HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] No clones in chunk radius to rewind");
                            }

                            NearbyPlayerComponent nearbyPlayers = cb.getComponent(playerRef, NearbyPlayerComponent.getComponentType());
                            if (nearbyPlayers != null) {
                                for (Ref<EntityStore> otherPlayerRef : nearbyPlayers.getPlayers()) {
                                    if (alreadyQueued.add(otherPlayerRef)) {
                                        RewindService.RewindResult result = RewindService.triggerRewind(otherPlayerRef, cb, world, rewindSeconds, clampToAvailable, GameConstants.playbackSpeed);
                                        if (result instanceof RewindService.RewindResult.Success) {
                                            HyStuck.get().getLogger().at(Level.INFO).log("[Rewind] Also rewound player ref=%s", otherPlayerRef);
                                        }
                                    }
                                }
                            }

                            if (cb.getComponent(playerRef, RewindPendingComponent.getComponentType()) != null) {
                                cb.removeComponent(playerRef, RewindPendingComponent.getComponentType());
                            }

                            cb.addComponent(playerRef, RewindPendingComponent.getComponentType(), new RewindPendingComponent(rewindSeconds));
                            HyStuck.get().getLogger().at(Level.INFO).log("[RewindExecuteInteraction] Player rewinded for %.1fs", rewindSeconds);
                            this.consumeItemCost(context, cb);
                            this.triggerCooldown(cooldownHandler);
                            context.getState().state = InteractionState.Finished;
                        }
                    }
                }
            }
        }
    }


    /**
     * Starts the configured cooldown on the handler when {@link #cooldown} is set.
     */
    private void triggerCooldown(@Nonnull CooldownHandler cooldownHandler) {
        if (cooldown == null || cooldown.cooldown <= 0.0F) return;
        String id = cooldown.cooldownId != null ? cooldown.cooldownId : "rewind_cooldown";
        CooldownHandler.Cooldown cd = cooldownHandler.getCooldown(
                id, cooldown.cooldown,
                cooldown.chargeTimes != null ? cooldown.chargeTimes : new float[0],
                true, cooldown.interruptRecharge);
        if (cd != null) {
            cd.setCooldownMax(cooldown.cooldown);
            cd.deductCharge();
        }
    }

    /**
     * Consumes stack quantity or durability from the held item when configured.
     */
    private void consumeItemCost(@Nonnull InteractionContext context,
                                 @Nonnull CommandBuffer<EntityStore> cb) {
        ItemStack heldItem = context.getHeldItem();
        if (heldItem == null) return;

        if (GameConstants.consumeItem) {
            if (heldItem.getQuantity() > 1) {
                context.setHeldItem(heldItem.withQuantity(heldItem.getQuantity() - 1));
            } else {
                ItemContainer container = context.getHeldItemContainer();
                if (container != null) container.removeItemStackFromSlot(context.getHeldItemSlot(), 1);
            }
        } else if (GameConstants.durabilityCost > 0.0) {
            ItemStack newItem = heldItem.withIncreasedDurability(-GameConstants.durabilityCost);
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
        return cooldown != null || super.needsRemoteSync();
    }

    /**
     * @return debug string including configured charge and clamp settings
     */
    @Nonnull
    @Override
    public String toString() {
        return "RewindExecuteInteraction{maxChargeTime=" + GameConstants.maxChargeTime +
                ", maxRewindSeconds=" + GameConstants.maxRewindSeconds
                + ", clampToAvailable=" + clampToAvailable
                + "} " + super.toString();
    }

    /**
     * Counts how many targets successfully entered rewind vs skipped (e.g. no history).
     *
     * @param rewound number of successful or already-rewinding targets counted as applied
     * @param skipped targets that could not rewind
     */
    private record RewindBatchCounts(int rewound, int skipped) {
    }
}