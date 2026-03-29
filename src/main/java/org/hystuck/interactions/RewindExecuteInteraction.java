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

public class RewindExecuteInteraction extends SimpleInstantInteraction {

    public static BuilderCodec<RewindExecuteInteraction> CODEC;

    protected float maxChargeTime = 6.0F;
    protected float maxRewindSeconds = 60.0F;
    protected boolean clampToAvailable = true;
    protected double durabilityCost = 0.0;
    protected boolean consumeItem = false;
    @Nullable
    protected InteractionCooldown cooldown = null;
    protected float playbackSpeed = 2.0F;

    private static void fail(@Nonnull InteractionContext context) {
        context.getState().state = InteractionState.Failed;
    }

    @Nonnull
    @Override
    public WaitForDataFrom getWaitForDataFrom() {
        return WaitForDataFrom.Server;
    }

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
        int rewound = 0;
        int skipped = 0;

        RewindTracker.reset();
        Set<Ref<EntityStore>> alreadyQueued = new HashSet<>();

        NearbyMobComponent mobTarget = cb.getComponent(playerRef, NearbyMobComponent.getComponentType());
        if (mobTarget == null || !mobTarget.hasMobs()) {
            fail(context);
            HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] No mobs in chunk radius to rewind");
        } else {
            List<Ref<EntityStore>> mobs = mobTarget.getNearbyMobs();

            for (Ref<EntityStore> mobRef : mobs) {
                if (!alreadyQueued.add(mobRef)) continue;
                RewindService.RewindResult result = RewindService.triggerRewind(mobRef, cb, world, rewindSeconds, this.clampToAvailable, this.playbackSpeed);
                if (result instanceof RewindService.RewindResult.Success || result instanceof RewindService.RewindResult.AlreadyRewinding) {
                    rewound++;
                } else {
                    skipped++;
                    HyStuck.get().getLogger().at(Level.FINE).log("[Rewind] Skipped mob: %s", RewindService.getErrorMessage(result));
                }
            }
            if (rewound == 0) {
                fail(context);
                HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] All %d mob(s) skipped (no history or already rewinding)", mobs.size());
            }
            HyStuck.get().getLogger().at(Level.INFO).log("[Rewind] Rewound %d mob(s) for %.1fs (skipped=%d)", rewound, rewindSeconds, skipped);
        }

        NearbyCloneComponent cloneTarget = cb.getComponent(playerRef, NearbyCloneComponent.getComponentType());
        if (cloneTarget == null || !cloneTarget.hasClones()) {
            fail(context);
            HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] No clones in chunk radius to rewind");
        } else {
            List<Ref<EntityStore>> clones = cloneTarget.getNearbyClones();

            for (Ref<EntityStore> cloneRef : clones) {
                if (!alreadyQueued.add(cloneRef)) continue;
                RewindService.RewindResult result = RewindService.triggerRewind(cloneRef, cb, world, rewindSeconds, this.clampToAvailable, this.playbackSpeed);
                if (result instanceof RewindService.RewindResult.Success || result instanceof RewindService.RewindResult.AlreadyRewinding) {
                    rewound++;
                } else {
                    skipped++;
                    HyStuck.get().getLogger().at(Level.FINE).log("[Rewind] Skipped clone: %s", RewindService.getErrorMessage(result));
                }
            }
            if (rewound == 0) {
                fail(context);
                HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] All %d clone(s) skipped (no history or already rewinding)", clones.size());
            }
            HyStuck.get().getLogger().at(Level.INFO).log("[Rewind] Rewound %d clone(s) for %.1fs (skipped=%d)", rewound, rewindSeconds, skipped);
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
                "[RewindExecuteInteraction] Player rewinded for %.1fs + clone spawned", rewindSeconds);

        consumeItemCost(context, cb, playerRef);

        triggerCooldown(cooldownHandler);

        context.getState().state = InteractionState.Finished;
    }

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

    @Nonnull
    @Override
    protected Interaction generatePacket() {
        return new TriggerCooldownInteraction();
    }

    @Override
    public boolean needsRemoteSync() {
        return this.cooldown != null || super.needsRemoteSync();
    }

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