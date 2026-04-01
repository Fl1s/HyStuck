package org.hystuck.systems.clones;

import com.hypixel.hytale.component.*;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.entity.AnimationUtils;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.DeathComponent;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatsModule;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.GameConstants;
import org.hystuck.HyStuck;
import org.hystuck.components.*;
import org.hystuck.util.CloneEquipmentUtil;
import org.hystuck.util.CloneInventoryUtil;
import org.hystuck.util.EntityStatUtil;
import org.hystuck.util.ItemStackUtil;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.logging.Level;

/**
 * Advances {@link org.hystuck.components.CloneComponent} playback: teleport, movement, stats, despawn when finished.
 */
public class CloneSystem extends EntityTickingSystem<EntityStore> {

    /**
     * Creates the system (registered by the plugin).
     */
    public CloneSystem() {
    }

    private Query<EntityStore> query;

    /**
     * @return clone entities with transform and head rotation (playback-capable)
     */
    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        if (query == null) {
            query = Query.and(
                    CloneComponent.getComponentType(),
                    TransformComponent.getComponentType(),
                    HeadRotation.getComponentType());
        }
        return query;
    }

    /**
     * @return {@code false} (runs single-threaded)
     */
    @Override
    public boolean isParallel(int archetypeChunkSize, int taskCount) {
        return false;
    }

    /**
     * Advances clone playback; despawns with SFX when finished; skips entities that are mid-player rewind.
     *
     * @param dt    delta seconds
     * @param index entity index in the chunk
     * @param chunk archetype chunk
     * @param store entity store
     * @param cb    command buffer
     */
    @Override
    public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> cb) {
        if (chunk.getComponent(index, DeathComponent.getComponentType()) != null) return;
        CloneComponent clone = chunk.getComponent(index, CloneComponent.getComponentType());
        if (chunk.getComponent(index, RewindStateComponent.getComponentType()) != null) return;
        if (clone == null) return;

        Ref<EntityStore> ref = chunk.getReferenceTo(index);

        if (clone.isFinished()) {
            HyStuck.get().getLogger().at(Level.INFO).log("[ParadoxClone] Complete // Despawning clone");
            despawnClone(ref, store, cb);
            return;
        }

        CloneLineageComponent lineage = chunk.getComponent(index, CloneLineageComponent.getComponentType());
        if (lineage != null && lineage.getOwnerPlayerRef().isValid()) {
            CloneSpawnCounterComponent counter = store.getComponent(lineage.getOwnerPlayerRef(), CloneSpawnCounterComponent.getComponentType());
            if (counter != null && !counter.isValidIndex(lineage.getSpawnIndex())) {
                despawnClone(ref, store, cb);
                return;
            }
        }

        PlayerRecordingComponent.Frame frame = clone.advance(dt);
        if (frame == null) return;

        PlayerRecordingComponent.Frame lastFrame = clone.getLastFrame();

        boolean equipmentChanged = lastFrame == null ||
                !ItemStackUtil.arraysEqual(lastFrame.inventory().armor(), frame.inventory().armor())
                || !ItemStack.isEquivalentType(lastFrame.inventory().itemInHand(), frame.inventory().itemInHand());

        CloneInventoryUtil.applySnapshot(cb, ref, frame.inventory());

        if (equipmentChanged) {
            CloneEquipmentUtil.afterInventoryMutation(store, ref);
        }

//        clone.setLastFrame(frame);

//        CloneInventoryUtil.applySnapshot(cb, ref, frame.inventory());
//        CloneEquipmentUtil.afterInventoryMutation(store, ref);
        logItemInHandMismatchIfAny(store, ref, frame.inventory().itemInHand());

//        HyStuck.get().getLogger().at(Level.INFO).log("[ParadoxClone] Teleporting= { frame.pos: " + frame.position() + ", frame.rot: " + frame.rotation() + ", frame.headRot: " + frame.headRotation() + "}");

        Teleport teleport = Teleport.createExact(frame.position(), frame.rotation(), frame.headRotation()).withoutVelocityReset();

        PlayerRecordingComponent.Frame current = frame != null ? frame : clone.getCurrentFrame();

        if (current == null) return;

        applyMovementAnimation(ref, current, clone.getPreviousFrame(), cb);
        cb.addComponent(ref, Teleport.getComponentType(), teleport);

        PlayerRecordingComponent.Frame prevFrame = clone.getPreviousFrame();
        Velocity velocity = chunk.getComponent(index, Velocity.getComponentType());
        if (velocity != null) {
            if (prevFrame != null) {
                double dx = frame.position().getX() - prevFrame.position().getX();
                double dy = frame.position().getY() - prevFrame.position().getY();
                double dz = frame.position().getZ() - prevFrame.position().getZ();
                float sps = 1.0f / (float) GameConstants.TICKS_PER_SECOND;
                velocity.set(dx / sps, dy / sps, dz / sps);
            } else {
                velocity.set(0, 0, 0);
            }
        }

        MovementStatesComponent movComp = chunk.getComponent(index, MovementStatesComponent.getComponentType());
        if (movComp != null) {
            var states = movComp.getMovementStates();
            states.onGround = frame.onGround();
            states.running = frame.isRunning();
            states.inFluid = frame.inFluid();
            states.sprinting = frame.isSprinting();
            states.crouching = frame.isCrouching();
            states.idle = frame.isIdle();
            states.falling = frame.isFalling();
            states.jumping = frame.isJumping();
        }

        EntityStatMap statMap = chunk.getComponent(index, EntityStatsModule.get().getEntityStatMapComponentType());
        if (statMap != null) {
            EntityStatUtil.applyHealthStaminaDelta(statMap, frame.health(), frame.stamina());
        }
    }

    private boolean isMovingBackward(@Nonnull PlayerRecordingComponent.Frame frame,
                                     @Nonnull PlayerRecordingComponent.Frame prevFrame) {
        if (prevFrame == null) return false;

        var pos = frame.position();
        var prev = prevFrame.position();

        double dx = pos.getX() - prev.getX();
        double dz = pos.getZ() - prev.getZ();

        if (dx * dx + dz * dz < 1e-4) return false;

        float yaw = frame.rotation().getY();
        double rad = Math.toRadians(yaw);

        double forwardX = -Math.sin(rad);
        double forwardZ = Math.cos(rad);

        double dot = dx * forwardX + dz * forwardZ;

        return dot < 0;
    }

    private void applyMovementAnimation(@Nonnull Ref<EntityStore> ref, @Nonnull PlayerRecordingComponent.Frame frame, @Nullable PlayerRecordingComponent.Frame prevFrame, @Nonnull CommandBuffer<EntityStore> cb) {
        final String animId;

        if (frame.inFluid()) {
            if (frame.isSprinting()) animId = "SwimFast";
            else if (frame.isRunning()) animId = "Swim";
            else if (frame.isFalling()) animId = "SwimSink";
            else animId = "SwimIdle";
        } else if (frame.isCrouching()) {
            if (frame.isRunning() || frame.isSprinting()) animId = "CrouchWalk";
            else animId = "Crouch";
        } else if (frame.isJumping()) {
            if (frame.isSprinting()) animId = "JumpRun";
            else if (frame.isRunning()) animId = "JumpWalk";
            else animId = "Jump";
        } else if (frame.isFalling() && !frame.onGround()) {
            animId = "Fall";
        } else if (frame.isSprinting()) {
            if (isMovingBackward(frame, prevFrame)) {
                animId = "RunBackward";
            } else {
                animId = "Sprint";
            }
        } else if (frame.isRunning()) {
            if (isMovingBackward(frame, prevFrame)) {
                animId = "RunBackward";
            } else {
                animId = "Run";
            }
        } else if (frame.isWalking()) {
            if (isMovingBackward(frame, prevFrame)) {
                animId = "WalkBackward";
            } else {
                animId = "Walk";
            }
        } else {
            animId = "Idle";
        }

        AnimationUtils.playAnimation(ref, AnimationSlot.Movement, animId, cb);
    }

    /**
     * Plays a hit SFX at the clone position and removes the entity.
     */
    private void despawnClone(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> cb) {
        TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
        if (transform != null) {
            int sfxIndex = SoundEvent.getAssetMap().getIndex("SFX_Arrow_Fire_Hit");
            if (sfxIndex >= 0) {
                SoundUtil.playSoundEvent3d(sfxIndex, SoundCategory.SFX, transform.getPosition(), store);
            }
        }
        cb.removeEntity(ref, RemoveReason.REMOVE);
    }

    /**
     * FINE-level diagnostic: snapshot hand vs {@link InventoryComponent#getItemInHand} after apply.
     */
    private static void logItemInHandMismatchIfAny(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref, @Nonnull ItemStack expectedFromRecording) {
        ItemStack resolved = InventoryComponent.getItemInHand(store, ref);
        if (resolved != null) {
            if (itemHandMatches(expectedFromRecording, resolved)) {
                return;
            }
        }
        HyStuck.get().getLogger().at(Level.FINE).log("[ParadoxClone] itemInHand mismatch after apply: recorded=%s resolved=%s", expectedFromRecording, resolved);
    }

    private static boolean itemHandMatches(@Nonnull ItemStack a, @Nonnull ItemStack b) {
        if ((a.isEmpty() && b.isEmpty() || (a == null || b == null))) {
            return true;
        }
        return ItemStack.isEquivalentType(a, b) && a.getQuantity() == b.getQuantity();
    }
}