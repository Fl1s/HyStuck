package org.hystuck.service;

import com.hypixel.hytale.assetstore.map.IndexedLookupTableAssetMap;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.MovementSettings;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.protocol.SavedMovementStates;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.protocol.packets.player.SetMovementStates;
import com.hypixel.hytale.protocol.packets.player.UpdateMovementSettings;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.EntityEffect;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.OverlapBehavior;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.entity.effect.EffectControllerComponent;
import com.hypixel.hytale.server.core.entity.entities.player.movement.MovementManager;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;
import org.hystuck.components.BlockHistoryComponent;
import org.hystuck.components.PositionHistoryComponent;
import org.hystuck.components.RewindStateComponent;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.logging.Level;

public final class RewindService {
    private RewindService() {
    }

    @Nonnull
    public static RewindResult triggerRewind(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, @Nonnull World world, float seconds) {
        return triggerRewindInternal(ref, store, null, world, seconds, false, 1.0F);
    }

    @Nonnull
    public static RewindResult triggerRewind(@Nonnull Ref<EntityStore> ref, @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull World world, float seconds, boolean clampToAvailable) {
        return triggerRewindInternal(ref, commandBuffer, commandBuffer, world, seconds, clampToAvailable, 1.0F);
    }

    @Nonnull
    public static RewindResult triggerRewind(@Nonnull Ref<EntityStore> ref, @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull World world, float seconds, boolean clampToAvailable, float playbackSpeed) {
        return triggerRewindInternal(ref, commandBuffer, commandBuffer, world, seconds, clampToAvailable, playbackSpeed);
    }

    @Nonnull
    private static RewindResult triggerRewindInternal(@Nonnull Ref<EntityStore> ref, @Nonnull ComponentAccessor<EntityStore> accessor, @Nullable CommandBuffer<EntityStore> commandBuffer, @Nonnull World world, float seconds, boolean clampToAvailable, float playbackSpeed) {
        if (seconds <= 0.0F) {
            return new RewindResult.InvalidDuration();
        } else {
            RewindStateComponent existingRewind = accessor.getComponent(ref, RewindStateComponent.getComponentType());
            if (existingRewind != null) {
                return new RewindResult.AlreadyRewinding();
            } else {
                PositionHistoryComponent history = accessor.getComponent(ref, PositionHistoryComponent.getComponentType());
                if (history == null) {
                    HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] No PositionHistoryComponent on entity!");
                    return new RewindResult.NoHistory();
                } else {
                    float availableSeconds = history.getAvailableSeconds();
                    if (!history.hasEnoughHistory(seconds)) {
                        if (!clampToAvailable || !(availableSeconds > 0.1F)) {
                            return new RewindResult.InsufficientHistory(availableSeconds, seconds);
                        }

                        seconds = availableSeconds;
                    }

                    long currentTick = world.getTick();
                    List<PositionHistoryComponent.TimestampedPosition> rewindPath = history.getRewindHistory(seconds, currentTick);
                    if (rewindPath != null && !rewindPath.isEmpty()) {
                        MovementManager movementManager = accessor.getComponent(ref, MovementManager.getComponentType());
                        MovementStatesComponent movementStatesComponent = accessor.getComponent(ref, MovementStatesComponent.getComponentType());
                        PlayerRef playerRef = accessor.getComponent(ref, PlayerRef.getComponentType());
                        boolean originalCanFly = false;
                        boolean originalFlying = false;
                        if (movementManager != null && movementStatesComponent != null && playerRef != null) {
                            MovementSettings settings = movementManager.getSettings();
                            MovementStates states = movementStatesComponent.getMovementStates();
                            originalCanFly = settings.canFly;
                            originalFlying = states.flying;
                            settings.canFly = true;
                            states.flying = true;
                            playerRef.getPacketHandler().writeNoCache(new UpdateMovementSettings(settings));
                            playerRef.getPacketHandler().writeNoCache(new SetMovementStates(new SavedMovementStates(true)));
                        }

                        float speedMultiplier = 1.0F / playbackSpeed;
                        RewindStateComponent rewindState = new RewindStateComponent(rewindPath, currentTick, seconds, speedMultiplier, originalCanFly, originalFlying);
                        if (commandBuffer != null) {
                            commandBuffer.addComponent(ref, RewindStateComponent.getComponentType(), rewindState);
                            RewindTracker.increment();
                        } else {
                            accessor.addComponent(ref, RewindStateComponent.getComponentType(), rewindState);
                        }

                        applyRewindEffect(ref, accessor, playerRef, seconds);
//                        history.clearHistory();
                        return new RewindResult.Success(seconds);
                    } else {
                        return new RewindResult.PathCalculationFailed();
                    }
                }
            }
        }
    }

    private static void applyRewindEffect(@Nonnull Ref<EntityStore> ref, @Nonnull ComponentAccessor<EntityStore> accessor, @Nullable PlayerRef playerRef, float duration) {
        EffectControllerComponent effectController = accessor.getComponent(ref, EffectControllerComponent.getComponentType());
        if (effectController == null) {
            HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] No EffectControllerComponent on entity");
        } else {
            IndexedLookupTableAssetMap<String, EntityEffect> assetMap = EntityEffect.getAssetMap();
            int effectIndex = assetMap.getIndex("Rewind");
            EntityEffect rewindEffect = assetMap.getAsset(effectIndex);
            if (rewindEffect == null) {
                HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] Rewind effect asset not found");
            } else {
                int existingEffectIndex = assetMap.getIndex("Rewind");
                if (existingEffectIndex >= 0 && effectController != null) {
                    effectController.removeEffect(ref, existingEffectIndex, accessor);
                }

                if (accessor instanceof Store var10000) {
                } else {
                    ((CommandBuffer) accessor).getStore();
                }

                effectController.addEffect(ref, effectIndex, rewindEffect, duration, OverlapBehavior.OVERWRITE, accessor);
                if (playerRef != null) {
                    SoundUtil.playSoundEvent2dToPlayer(playerRef, SoundEvent.getAssetMap().getIndex("SFX_Rewind"), SoundCategory.SFX, 3.0F, 1.0F);
                }

            }
        }
    }

    public static void rewindBlocks(@Nonnull Ref<EntityStore> playerRef,
                                    @Nonnull ComponentAccessor<EntityStore> accessor,
                                    @Nonnull World world,
                                    float seconds) {
        BlockHistoryComponent blockHistory = accessor.getComponent(
                playerRef, BlockHistoryComponent.getComponentType());
        if (blockHistory == null) return;

        long currentTick = world.getTick();
        List<BlockHistoryComponent.BlockChange> changes =
                blockHistory.getChangesInRange(seconds, currentTick);

        for (int i = changes.size() - 1; i >= 0; i--) {
            BlockHistoryComponent.BlockChange change = changes.get(i);
            world.setBlock(change.x(), change.y(), change.z(), change.blockTypeBefore());
        }

        blockHistory.clearHistory();
    }

    @Nonnull
    public static String getErrorMessage(@Nonnull RewindResult result) {
        String var10000;
        switch (result) {
            case RewindResult.Success s ->
                    var10000 = "Rewinding " + String.format("%.1f", s.rewindSeconds()) + " seconds...";
            case RewindResult.AlreadyRewinding ignored -> var10000 = "Already rewinding!";
            case RewindResult.NoHistory ignored -> var10000 = "No position history available.";
            case RewindResult.InsufficientHistory ih ->
                    var10000 = String.format("Not enough history. Have %.1fs, need %.1fs.", ih.availableSeconds(), ih.requestedSeconds());
            case RewindResult.InvalidDuration ignored -> var10000 = "Rewind time must be positive.";
            case RewindResult.PathCalculationFailed ignored -> var10000 = "Could not calculate rewind path.";
        }

        return var10000;
    }

    public sealed interface RewindResult {
        record Success(float rewindSeconds) implements RewindResult {
        }

        record AlreadyRewinding() implements RewindResult {
        }

        record NoHistory() implements RewindResult {
        }

        record InsufficientHistory(float availableSeconds, float requestedSeconds) implements RewindResult {
        }

        record InvalidDuration() implements RewindResult {
        }

        record PathCalculationFailed() implements RewindResult {
        }
    }
}
