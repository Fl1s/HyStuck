package org.hystuck.interactions;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.protocol.Interaction;
import com.hypixel.hytale.protocol.InteractionCooldown;
import com.hypixel.hytale.protocol.InteractionState;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.protocol.TriggerCooldownInteraction;
import com.hypixel.hytale.protocol.WaitForDataFrom;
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
import org.hystuck.components.MobTargetComponent;
import org.hystuck.components.PlayerRecordingComponent;
import org.hystuck.service.ParadoxCloneService;
import org.hystuck.service.RewindService;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.logging.Level;

public class RewindExecuteInteraction extends SimpleInstantInteraction {

    public static BuilderCodec<RewindExecuteInteraction> CODEC;

    protected float maxChargeTime = 2.0F;
    protected float maxRewindSeconds = 10.0F;
    protected boolean clampToAvailable = true;
    protected double durabilityCost = 0.0;
    protected boolean consumeItem = false;
    @Nullable
    protected InteractionCooldown cooldown = null;
    protected float playbackSpeed = 2.0F;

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

        MobTargetComponent mobTarget = cb.getComponent(playerRef, MobTargetComponent.getComponentType());
        if (mobTarget == null || !mobTarget.hasMobs()) {
            fail(context);
            HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] No mobs in chunk radius to rewind");
            return;
        }

        List<Ref<EntityStore>> mobs = mobTarget.getNearbyMobs();
        World world = cb.getExternalData().getWorld();
        int rewound = 0;
        int skipped = 0;
        for (Ref<EntityStore> mobRef : mobs) {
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
            return;
        }

        HyStuck.get().getLogger().at(Level.INFO).log("[Rewind] Rewound %d mob(s) for %.1fs (skipped=%d)", rewound, rewindSeconds, skipped);

        ParadoxCloneService.SpawnResult spawnResult =
                ParadoxCloneService.spawnClone(playerRef, cb, world, rewindSeconds);

        if (!(spawnResult instanceof ParadoxCloneService.SpawnResult.Success)) {
            String msg = switch (spawnResult) {
                case ParadoxCloneService.SpawnResult.NoHistory _ -> "No history";
                case ParadoxCloneService.SpawnResult.InsufficientHistory(var avail, var req) ->
                        "Insufficient history (%.1fs / %.1fs)".formatted(avail, req);
                case ParadoxCloneService.SpawnResult.SpawnFailed _ -> "Spawn failed";
                default -> "Unknown error";
            };
            HyStuck.get().getLogger().at(Level.WARNING).log("[RewindExecuteInteraction] Clone spawn failed: " + msg);
            fail(context);
            return;
        }

        HyStuck.get().getLogger().at(Level.INFO).log(
                "[RewindExecuteInteraction] Player rewinded for %.1fs + clone spawned", rewindSeconds);

        consumeItemCost(context, cb, playerRef);

        triggerCooldown(cooldownHandler);

        context.getState().state = InteractionState.Finished;
    }

    private static void fail(@Nonnull InteractionContext context) {
        context.getState().state = InteractionState.Failed;
    }

    private void triggerCooldown(@Nonnull CooldownHandler cooldownHandler) {
        if (this.cooldown == null || this.cooldown.cooldown <= 0.0F) return;
        String id = this.cooldown.cooldownId != null ? this.cooldown.cooldownId : "rewind_interaction_cooldown";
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
                if (container != null) container.removeItemStackFromSlot((short) context.getHeldItemSlot(), 1);
            }
        } else if (this.durabilityCost > 0.0) {
            ItemStack newItem = heldItem.withIncreasedDurability(-this.durabilityCost);
            ItemContainer container = context.getHeldItemContainer();
            if (container != null) {
                ItemStackSlotTransaction tx = container.setItemStackForSlot(
                        (short) context.getHeldItemSlot(), newItem);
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
/*
package org.hystuck.interactions; import com.hypixel.hytale.codec.Codec; import com.hypixel.hytale.codec.KeyedCodec; import com.hypixel.hytale.codec.builder.BuilderCodec; import com.hypixel.hytale.component.CommandBuffer; import com.hypixel.hytale.component.Ref; import com.hypixel.hytale.protocol.Interaction; import com.hypixel.hytale.protocol.InteractionCooldown; import com.hypixel.hytale.protocol.InteractionState; import com.hypixel.hytale.protocol.InteractionType; import com.hypixel.hytale.protocol.TriggerCooldownInteraction; import com.hypixel.hytale.protocol.WaitForDataFrom; import com.hypixel.hytale.server.core.entity.InteractionContext; import com.hypixel.hytale.server.core.entity.entities.Player; import com.hypixel.hytale.server.core.inventory.ItemStack; import com.hypixel.hytale.server.core.inventory.container.ItemContainer; import com.hypixel.hytale.server.core.inventory.transaction.ItemStackSlotTransaction; import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler; import com.hypixel.hytale.server.core.modules.interaction.interaction.config.RootInteraction; import com.hypixel.hytale.server.core.modules.interaction.interaction.config.SimpleInstantInteraction; import com.hypixel.hytale.server.core.universe.world.World; import com.hypixel.hytale.server.core.universe.world.storage.EntityStore; import org.hystuck.HyStuck; import org.hystuck.components.MobTargetComponent; import org.hystuck.service.RewindService; import javax.annotation.Nonnull; import javax.annotation.Nullable; import java.util.List; import java.util.logging.Level; import static org.hystuck.systems.MobTargetingSystem.CHUNK_RADIUS;

public class RewindExecuteInteraction extends SimpleInstantInteraction {
    public static BuilderCodec<RewindExecuteInteraction> CODEC;
    protected float maxChargeTime = 2.0F;
    protected float maxRewindSeconds = 10.0F;
    protected boolean clampToAvailable = true;
    protected double durabilityCost = 0.0;
    protected boolean consumeItem = false;
    @Nullable
    protected InteractionCooldown cooldown = null;
    protected float playbackSpeed = 2.0F;

    @Nonnull
    @Override
    public WaitForDataFrom getWaitForDataFrom() {
        return WaitForDataFrom.Server;
    }

    @Override
    protected void firstRun(@Nonnull InteractionType type, @Nonnull InteractionContext context, @Nonnull CooldownHandler cooldownHandler) {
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
        MobTargetComponent mobTarget = cb.getComponent(playerRef, MobTargetComponent.getComponentType());
        if (mobTarget == null || !mobTarget.hasMobs()) {
            fail(context);
            HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] No mobs in chunk radius to rewind");
            return;
        }
        List<Ref<EntityStore>> mobs = mobTarget.getNearbyMobs();
        float chargeValue = Math.min(context.getChain().getTimeInSeconds(), this.maxChargeTime);
        float normalizedCharge = chargeValue / this.maxChargeTime;
        float rewindSeconds = normalizedCharge * this.maxRewindSeconds;
        World world = cb.getExternalData().getWorld();
        int rewound = 0;
        int skipped = 0;
        for (Ref<EntityStore> mobRef : mobs) {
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
            return;
        }
        HyStuck.get().getLogger().at(Level.INFO).log("[Rewind] Rewound %d mob(s) for %.1fs (skipped=%d)", rewound, rewindSeconds, skipped);
        this.consumeItemCost(context, cb, playerRef);
        this.triggerCooldown(cooldownHandler);
        context.getState().state = InteractionState.Finished;
    }

    private static void fail(@Nonnull InteractionContext context) {
        context.getState().state = InteractionState.Failed;
    }

    private void triggerCooldown(@Nonnull CooldownHandler cooldownHandler) {
        if (this.cooldown == null || this.cooldown.cooldown <= 0.0F) return;
        String id = this.cooldown.cooldownId != null ? this.cooldown.cooldownId : "rewind_cooldown";
        CooldownHandler.Cooldown cd = cooldownHandler.getCooldown(id, this.cooldown.cooldown, this.cooldown.chargeTimes != null ? this.cooldown.chargeTimes : new float[0], true, this.cooldown.interruptRecharge);
        cd.setCooldownMax(this.cooldown.cooldown);
        cd.deductCharge();
    }

    private void consumeItemCost(@Nonnull InteractionContext context, @Nonnull CommandBuffer<EntityStore> cb, @Nonnull Ref<EntityStore> ref) {
        ItemStack heldItem = context.getHeldItem();
        if (heldItem == null) return;
        if (this.consumeItem) {
            if (heldItem.getQuantity() > 1) {
                context.setHeldItem(heldItem.withQuantity(heldItem.getQuantity() - 1));
            } else {
                ItemContainer container = context.getHeldItemContainer();
                if (container != null) container.removeItemStackFromSlot((short) context.getHeldItemSlot(), 1);
            }
        } else if (this.durabilityCost > 0.0) {
            ItemStack newItem = heldItem.withIncreasedDurability(-this.durabilityCost);
            ItemContainer container = context.getHeldItemContainer();
            if (container != null) {
                ItemStackSlotTransaction tx = container.setItemStackForSlot((short) context.getHeldItemSlot(), newItem);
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
        return "RewindExecuteInteraction{maxChargeTime=" + maxChargeTime + ", maxRewindSeconds=" + maxRewindSeconds + ", clampToAvailable=" + clampToAvailable + ", chunkRadius=" + CHUNK_RADIUS + "} " + super.toString();
    }

    static {
        BuilderCodec.Builder<RewindExecuteInteraction> b = BuilderCodec.builder(RewindExecuteInteraction.class, RewindExecuteInteraction::new, SimpleInstantInteraction.CODEC).documentation("Rewinds ALL mobs within a chunk radius (16 blocks) based on charge duration.").appendInherited(new KeyedCodec<>("MaxChargeTime", Codec.FLOAT), (i, v) -> i.maxChargeTime = v, i -> i.maxChargeTime, (i, p) -> i.maxChargeTime = p.maxChargeTime).documentation("Maximum charge duration - used to normalize charge value.").add().appendInherited(new KeyedCodec<>("MaxRewindSeconds", Codec.FLOAT), (i, v) -> i.maxRewindSeconds = v, i -> i.maxRewindSeconds, (i, p) -> i.maxRewindSeconds = p.maxRewindSeconds).documentation("Maximum rewind duration at full charge").add().appendInherited(new KeyedCodec<>("ClampToAvailable", Codec.BOOLEAN), (i, v) -> i.clampToAvailable = v, i -> i.clampToAvailable, (i, p) -> i.clampToAvailable = p.clampToAvailable).documentation("Clamp rewind to available history instead of failing").add().appendInherited(new KeyedCodec<>("DurabilityCost", Codec.DOUBLE), (i, v) -> i.durabilityCost = v, i -> i.durabilityCost, (i, p) -> i.durabilityCost = p.durabilityCost).documentation("Durability consumed on successful rewind").add().appendInherited(new KeyedCodec<>("ConsumeItem", Codec.BOOLEAN), (i, v) -> i.consumeItem = v, i -> i.consumeItem, (i, p) -> i.consumeItem = p.consumeItem).documentation("Whether to consume the item on use").add().appendInherited(new KeyedCodec<>("Cooldown", RootInteraction.COOLDOWN_CODEC), (i, v) -> i.cooldown = v, i -> i.cooldown, (i, p) -> i.cooldown = p.cooldown).documentation("Cooldown triggered on successful rewind").add().appendInherited(new KeyedCodec<>("PlaybackSpeed", Codec.FLOAT), (i, v) -> i.playbackSpeed = v, i -> i.playbackSpeed, (i, p) -> i.playbackSpeed = p.playbackSpeed).documentation("Playback speed multiplier").add();
        CODEC = b.build();
    }
}*/
