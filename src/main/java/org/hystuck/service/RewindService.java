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
import org.hystuck.GameConstants;
import org.hystuck.HyStuck;
import org.hystuck.components.*;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.logging.Level;

/**
 * Starts a rewind: validates history, builds a path into {@link RewindStateComponent}, enables flight for players
 * during playback, and applies the Rewind VFX/sound when possible.
 */
public final class RewindService {
    private RewindService() {
    }

    /**
     * Queues rewind state on the entity using a direct {@link Store} (no deferred command buffer).
     * Does not clamp duration to available history.
     *
     * @param ref     entity to rewind
     * @param store   component store for {@code ref}
     * @param world   world providing the current tick
     * @param seconds how far back to rewind in seconds
     * @return outcome; on success {@link RewindResult.Success} holds the applied seconds
     */
    @Nonnull
    public static RewindResult triggerRewind(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, @Nonnull World world, float seconds) {
        return triggerRewindInternal(ref, store, null, world, seconds, false, 1.0F, null);
    }

    /**
     * Queues rewind via a {@link CommandBuffer} so the rewind component is applied with other deferred changes.
     * Playback speed is normal ({@code 1.0}).
     *
     * @param ref              entity to rewind
     * @param commandBuffer    buffer used both as accessor and for {@code addComponent}
     * @param world            world providing the current tick
     * @param seconds          requested rewind duration in seconds
     * @param clampToAvailable if true and history is shorter than requested, rewinds by the available span when possible
     * @return outcome
     */
    @Nonnull
    public static RewindResult triggerRewind(@Nonnull Ref<EntityStore> ref, @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull World world, float seconds, boolean clampToAvailable) {
        return triggerRewindInternal(ref, commandBuffer, commandBuffer, world, seconds, clampToAvailable, 1.0F, null);
    }

    /**
     * Queues rewind via a {@link CommandBuffer} with optional clamping and playback speed scaling.
     *
     * @param ref              entity to rewind
     * @param commandBuffer    buffer used both as accessor and for {@code addComponent}
     * @param world            world providing the current tick
     * @param seconds          requested rewind duration in seconds
     * @param clampToAvailable if true, may shorten duration to stored history
     * @param playbackSpeed    values {@code > 1} play the path faster (larger tick steps per world tick)
     * @return outcome
     */
    @Nonnull
    public static RewindResult triggerRewind(@Nonnull Ref<EntityStore> ref, @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull World world, float seconds, boolean clampToAvailable, float playbackSpeed) {
        return triggerRewindInternal(ref, commandBuffer, commandBuffer, world, seconds, clampToAvailable, playbackSpeed, null);
    }

    /**
     * Same as {@link #triggerRewind(Ref, CommandBuffer, World, float, boolean, float)}, but attributes active rewinds
     * to {@code trackerOwner}'s {@link RewindTrackerComponent} (increment on queue, decrement on completion in
     * {@link org.hystuck.systems.utils.RewindSystem}).
     *
     * @param ref              entity to rewind
     * @param cb               command buffer for deferred component changes
     * @param world            world providing the current tick
     * @param seconds          requested rewind duration in seconds
     * @param clampToAvailable if true, may shorten duration to stored history
     * @param playbackSpeed    values {@code > 1} advance the path faster per world tick
     * @param trackerOwner     entity whose tracker is updated for concurrent rewind bookkeeping
     * @return outcome
     */
    @Nonnull
    public static RewindResult triggerRewind(@Nonnull Ref<EntityStore> ref,
                                             @Nonnull CommandBuffer<EntityStore> cb,
                                             @Nonnull World world,
                                             float seconds,
                                             boolean clampToAvailable,
                                             float playbackSpeed,
                                             @Nonnull Ref<EntityStore> trackerOwner) {
        return triggerRewindInternal(ref, cb, cb, world, seconds, clampToAvailable, playbackSpeed, trackerOwner);
    }

    /**
     * Shared implementation: attaches {@link RewindStateComponent}, enables flight for players when applicable,
     * and applies rewind feedback.
     *
     * @param commandBuffer when non-null, rewind is added through the buffer and {@link RewindTracker#increment()} runs
     */
    @Nonnull
    private static RewindResult triggerRewindInternal(@Nonnull Ref<EntityStore> ref, @Nonnull ComponentAccessor<EntityStore> accessor, @Nullable CommandBuffer<EntityStore> commandBuffer, @Nonnull World world, float seconds, boolean clampToAvailable, float playbackSpeed, @Nullable Ref<EntityStore> trackerOwner) {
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
                        RewindStateComponent rewindState = new RewindStateComponent(rewindPath, currentTick, seconds, speedMultiplier, originalCanFly, originalFlying, trackerOwner);
                        if (commandBuffer != null) {
                            commandBuffer.addComponent(ref, RewindStateComponent.getComponentType(), rewindState);
                            if (trackerOwner != null) {
                                RewindTrackerComponent tracker = commandBuffer.getComponent(trackerOwner, RewindTrackerComponent.getComponentType());
                                if (tracker != null) {
                                    tracker.increment();
                                }
                            }

                            BlockHistoryComponent blockHistory = accessor.getComponent(ref, BlockHistoryComponent.getComponentType());
                            if (blockHistory != null) {
                                long rewindTicks = GameConstants.secondsToTicks(seconds);
                                List<BlockHistoryComponent.BlockDelta> newestFirst = blockHistory.collectWindowNewestFirst(currentTick, rewindTicks);
                                if (!newestFirst.isEmpty()) {
                                    blockHistory.beginRollback();
                                    blockHistory.endRollback();
                                    commandBuffer.addComponent(ref, BlockRewindStateComponent.getComponentType(), new BlockRewindStateComponent(newestFirst, currentTick, rewindTicks));
                                }
                            }
                        }

                        applyRewindEffect(ref, accessor, playerRef, seconds);
                        if (trackerOwner != null && trackerOwner.isValid()) {
                            PlayerRef trackerPlayer = accessor.getComponent(trackerOwner, PlayerRef.getComponentType());
                            applyTimeEffect(trackerOwner, accessor, trackerPlayer, seconds);
                        }

                        return new RewindResult.Success(seconds);
                    } else {
                        return new RewindResult.PathCalculationFailed();
                    }
                }
            }
        }
    }

    /**
     * Refreshes the {@code Rewind} entity effect and plays the rewind SFX to the player when present.
     *
     * @param duration logical rewind duration passed to the effect
     */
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
                if (effectIndex >= 0) {
                    effectController.removeEffect(ref, effectIndex, accessor);
                }

                effectController.addEffect(ref, effectIndex, rewindEffect, duration, OverlapBehavior.OVERWRITE, accessor);
                if (playerRef != null) {
                    SoundUtil.playSoundEvent2dToPlayer(playerRef, SoundEvent.getAssetMap().getIndex("SFX_Rewind"), SoundCategory.SFX, 3.0F, 1.0F);
                }

            }
        }
    }

    /**
     * Refreshes the {@code Rewind} entity effect and plays the rewind SFX to the player when present.
     *
     * @param duration logical rewind duration passed to the effect
     */
    private static void applyTimeEffect(@Nonnull Ref<EntityStore> ref, @Nonnull ComponentAccessor<EntityStore> accessor, @Nullable PlayerRef playerRef, float duration) {
        EffectControllerComponent effectController = accessor.getComponent(ref, EffectControllerComponent.getComponentType());
        if (effectController == null) {
            HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] No EffectControllerComponent on entity");
        } else {
            IndexedLookupTableAssetMap<String, EntityEffect> assetMap = EntityEffect.getAssetMap();
            int effectIndex = assetMap.getIndex("Time");
            EntityEffect rewindEffect = assetMap.getAsset(effectIndex);
            if (rewindEffect == null) {
                HyStuck.get().getLogger().at(Level.WARNING).log("[Rewind] Time effect asset not found");
            } else {
                if (effectIndex >= 0) {
                    effectController.removeEffect(ref, effectIndex, accessor);
                }

                effectController.addEffect(ref, effectIndex, rewindEffect, duration, OverlapBehavior.OVERWRITE, accessor);
//                if (playerRef != null) {
//                    SoundUtil.playSoundEvent2dToPlayer(playerRef, SoundEvent.getAssetMap().getIndex("SFX_Rewind"), SoundCategory.SFX, 3.0F, 1.0F);
//                }

            }
        }
    }

    /**
     * Maps a {@link RewindResult} to a short player-facing or log-friendly message.
     *
     * @param result outcome of {@link #triggerRewind}
     * @return human-readable description
     */
    @Nonnull
    public static String getErrorMessage(@Nonnull RewindResult result) {
        return switch (result) {
            case RewindResult.Success s -> "Rewinding " + String.format("%.1f", s.rewindSeconds()) + " seconds...";
            case RewindResult.AlreadyRewinding ignored -> "Already rewinding!";
            case RewindResult.NoHistory ignored -> "No position history available.";
            case RewindResult.InsufficientHistory ih ->
                    String.format("Not enough history. Have %.1fs, need %.1fs.", ih.availableSeconds(), ih.requestedSeconds());
            case RewindResult.InvalidDuration ignored -> "Rewind time must be positive.";
            case RewindResult.PathCalculationFailed ignored -> "Could not calculate rewind path.";
        };
    }

    /**
     * Outcome of {@link #triggerRewind}; used for logging and UX strings via {@link #getErrorMessage(RewindResult)}.
     */
    public sealed interface RewindResult {
        /**
         * Rewind state was attached; value is the applied duration in seconds (may be clamped).
         *
         * @param rewindSeconds applied rewind duration in seconds
         */
        record Success(float rewindSeconds) implements RewindResult {
        }

        /**
         * Entity already has a {@link RewindStateComponent}.
         */
        record AlreadyRewinding() implements RewindResult {
        }

        /**
         * Missing {@link PositionHistoryComponent}.
         */
        record NoHistory() implements RewindResult {
        }

        /**
         * History span is shorter than requested (and clamping did not apply).
         *
         * @param availableSeconds seconds of history actually stored
         * @param requestedSeconds seconds the caller asked for
         */
        record InsufficientHistory(float availableSeconds, float requestedSeconds) implements RewindResult {
        }

        /**
         * Requested seconds {@code <= 0}.
         */
        record InvalidDuration() implements RewindResult {
        }

        /**
         * Path builder returned empty (should be rare if history exists).
         */
        record PathCalculationFailed() implements RewindResult {
        }
    }
}
