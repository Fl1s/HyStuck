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

import java.util.logging.Level;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.hystuck.HyStuck;
import org.hystuck.service.RewindService;

public class RewindExecuteInteraction extends SimpleInstantInteraction {
    public static BuilderCodec<RewindExecuteInteraction> CODEC;
    protected float maxChargeTime = 2.0F;
    protected float maxRewindSeconds = 10.0F;
    protected boolean clampToAvailable = true;
    protected double durabilityCost = (double) 0.0F;
    protected boolean consumeItem = false;
    @Nullable
    protected InteractionCooldown cooldown = null;
    protected float playbackSpeed = 2.0F;

    @Nonnull
    public WaitForDataFrom getWaitForDataFrom() {
        return WaitForDataFrom.Server;
    }

    protected void firstRun(@Nonnull InteractionType type, @Nonnull InteractionContext context, @Nonnull CooldownHandler cooldownHandler) {
        Ref<EntityStore> ref = context.getEntity();
        CommandBuffer<EntityStore> commandBuffer = context.getCommandBuffer();
        if (commandBuffer == null) {
            context.getState().state = InteractionState.Failed;
        } else {
            Player playerComponent = (Player) commandBuffer.getComponent(ref, Player.getComponentType());
            if (playerComponent == null) {
                context.getState().state = InteractionState.Failed;
            } else {
                ItemStack heldItem = context.getHeldItem();
                if (heldItem != null && heldItem.isBroken()) {
                    context.getState().state = InteractionState.Failed;
                } else {
                    float chargeValue = context.getChain().getTimeInSeconds();
                    chargeValue = Math.min(chargeValue, this.maxChargeTime);
                    float normalizedCharge = Math.min(chargeValue / this.maxChargeTime, 1.0F);
                    float rewindSeconds = normalizedCharge * this.maxRewindSeconds;
                    World world = commandBuffer.getExternalData().getWorld();
                    RewindService.RewindResult result = RewindService.triggerRewind(ref, commandBuffer, world, rewindSeconds, this.clampToAvailable, this.playbackSpeed);
                    if (result instanceof RewindService.RewindResult.Success) {
                        RewindService.RewindResult.Success success = (RewindService.RewindResult.Success) result;
                        this.consumeItemCost(context, commandBuffer, ref);
                        this.triggerCooldown(cooldownHandler);
                        context.getState().state = InteractionState.Finished;
                    } else {
                        context.getState().state = InteractionState.Failed;
                        HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] Failed: %s", RewindService.getErrorMessage(result));
                    }
                }
            }
        }

    }

    private void triggerCooldown(@Nonnull CooldownHandler cooldownHandler) {
        if (this.cooldown != null && !(this.cooldown.cooldown <= 0.0F)) {
            String cooldownId = this.cooldown.cooldownId != null ? this.cooldown.cooldownId : "rewind_cooldown";
            CooldownHandler.Cooldown cd = cooldownHandler.getCooldown(cooldownId, this.cooldown.cooldown, this.cooldown.chargeTimes != null ? this.cooldown.chargeTimes : new float[0], true, this.cooldown.interruptRecharge);
            cd.setCooldownMax(this.cooldown.cooldown);
            cd.deductCharge();
        }

    }

    private void consumeItemCost(@Nonnull InteractionContext context, @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull Ref<EntityStore> ref) {
        ItemStack heldItem = context.getHeldItem();
        if (heldItem != null) {
            if (this.consumeItem) {
                if (heldItem.getQuantity() > 1) {
                    context.setHeldItem(heldItem.withQuantity(heldItem.getQuantity() - 1));
                } else {
                    ItemContainer container = context.getHeldItemContainer();
                    if (container != null) {
                        container.removeItemStackFromSlot((short) context.getHeldItemSlot(), 1);
                    }
                }
            } else if (this.durabilityCost > (double) 0.0F) {
                ItemStack newItem = heldItem.withIncreasedDurability(-this.durabilityCost);
                ItemContainer container = context.getHeldItemContainer();
                if (container != null) {
                    ItemStackSlotTransaction transaction = container.setItemStackForSlot((short) context.getHeldItemSlot(), newItem);
                    if (transaction.succeeded()) {
                        context.setHeldItem(newItem);
                    }
                }
            }
        }

    }

    @Nonnull
    protected Interaction generatePacket() {
        return new TriggerCooldownInteraction();
    }

    public boolean needsRemoteSync() {
        return this.cooldown != null || super.needsRemoteSync();
    }

    @Nonnull
    public String toString() {
        float var10000 = this.maxChargeTime;
        return "RewindLinearExecuteInteraction{maxChargeTime=" + var10000 + ", maxRewindSeconds=" + this.maxRewindSeconds + ", clampToAvailable=" + this.clampToAvailable + "} " + super.toString();
    }

    static {
        BuilderCodec.Builder<RewindExecuteInteraction> b = BuilderCodec.builder(
                        RewindExecuteInteraction.class,
                        RewindExecuteInteraction::new,
                        SimpleInstantInteraction.CODEC
                )
                .documentation("Executes rewind with linear scaling based on charge duration.")
                .appendInherited(new KeyedCodec<>("MaxChargeTime", Codec.FLOAT),
                        (i, v) -> i.maxChargeTime = v,
                        i -> i.maxChargeTime,
                        (i, p) -> i.maxChargeTime = p.maxChargeTime)
                .documentation("Maximum charge duration - used to normalize charge value.").add()

                .appendInherited(new KeyedCodec<>("MaxRewindSeconds", Codec.FLOAT),
                        (i, v) -> i.maxRewindSeconds = v,
                        i -> i.maxRewindSeconds,
                        (i, p) -> i.maxRewindSeconds = p.maxRewindSeconds)
                .documentation("Maximum rewind duration at full charge").add()

                .appendInherited(new KeyedCodec<>("ClampToAvailable", Codec.BOOLEAN),
                        (i, v) -> i.clampToAvailable = v,
                        i -> i.clampToAvailable,
                        (i, p) -> i.clampToAvailable = p.clampToAvailable)
                .documentation("Clamp rewind to available history instead of failing").add()
                .appendInherited(new KeyedCodec<>("DurabilityCost", Codec.DOUBLE),
                        (i, v) -> i.durabilityCost = v,
                        i -> i.durabilityCost,
                        (i, p) -> i.durabilityCost = p.durabilityCost)
                .documentation("Durability consumed on successful rewind").add()
                .appendInherited(new KeyedCodec<>("ConsumeItem", Codec.BOOLEAN),
                        (i, v) -> i.consumeItem = v,
                        i -> i.consumeItem,
                        (i, p) -> i.consumeItem = p.consumeItem)
                .documentation("Whether to consume the item on use").add()
                .appendInherited(new KeyedCodec<>("Cooldown", RootInteraction.COOLDOWN_CODEC),
                        (i, v) -> i.cooldown = v,
                        i -> i.cooldown,
                        (i, p) -> i.cooldown = p.cooldown)
                .documentation("Cooldown triggered on successful rewind").add()
                .appendInherited(new KeyedCodec<>("PlaybackSpeed", Codec.FLOAT),
                        (i, v) -> i.playbackSpeed = v,
                        i -> i.playbackSpeed,
                        (i, p) -> i.playbackSpeed = p.playbackSpeed)
                .documentation("Playback speed multiplier").add();

        CODEC = b.build();
    }
}