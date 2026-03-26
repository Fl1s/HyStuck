package org.hystuck.systems;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3f;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.components.PlayerRecordingComponent;
import org.hystuck.components.RewindStateComponent;

import javax.annotation.Nonnull;

public class PlayerRecordingSystem extends EntityTickingSystem<EntityStore> {

    private Query<EntityStore> query;

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        if (query == null) {
            query = Query.and(
                    PlayerRecordingComponent.getComponentType(),
                    PlayerRef.getComponentType(),
                    TransformComponent.getComponentType()
            );
        }
        return query;
    }

    @Override
    public boolean isParallel(int archetypeChunkSize, int taskCount) {
        return false;
    }

    @Override
    public void tick(float dt, int index,
                     @Nonnull ArchetypeChunk<EntityStore> chunk,
                     @Nonnull Store<EntityStore> store,
                     @Nonnull CommandBuffer<EntityStore> cb) {

        if (chunk.getComponent(index, RewindStateComponent.getComponentType()) != null) return;

        PlayerRecordingComponent recording = chunk.getComponent(index, PlayerRecordingComponent.getComponentType());
        TransformComponent transform = chunk.getComponent(index, TransformComponent.getComponentType());
        HeadRotation headRotation = chunk.getComponent(index, HeadRotation.getComponentType());
        if (recording == null || transform == null || headRotation == null) return;

        long worldTick = store.getExternalData().getWorld().getTick();
        Vector3d position = transform.getPosition();
        Vector3f rotation = headRotation.getRotation();

        MovementStatesComponent movComp = chunk.getComponent(index, MovementStatesComponent.getComponentType());
        boolean idle = true;
        boolean onGround = true;
        boolean sprinting = false;
        boolean crouching = false;
        boolean flying = false;
        boolean climbing = false;
        boolean forcedCrouching = false;
        boolean horizontalIdle = false;
        boolean falling = false;
        boolean jumping = false;
        boolean mantling = false;
        boolean mounting = false;
        boolean running = false;
        boolean sitting = false;
        boolean sleeping = false;
        boolean sliding = false;
        boolean swimJumping = false;
        boolean swimming = false;
        boolean walking = false;

        if (movComp != null) {
            MovementStates states = movComp.getMovementStates();
            idle = states.idle;
            onGround = states.onGround;
            sprinting = states.sprinting;
            crouching = states.crouching;
            flying = states.flying;
            climbing = states.climbing;
            forcedCrouching = states.forcedCrouching;
            horizontalIdle = states.horizontalIdle;
            falling = states.falling;
            jumping = states.jumping;
            mantling = states.mantling;
            mounting = states.mounting;
            running = states.running;
            sitting = states.sitting;
            sleeping = states.sleeping;
            sliding = states.sliding;
            swimJumping = states.swimJumping;
            swimming = states.swimming;
            walking = states.walking;
        }

        recording.maybeSample(
                worldTick,
                position,
                rotation,
                onGround,
                sprinting,
                crouching,
                idle,
                flying,
                climbing,
                forcedCrouching,
                horizontalIdle,
                falling,
                jumping,
                mantling,
                mounting,
                running,
                sitting,
                sleeping,
                sliding,
                swimJumping,
                swimming,
                walking
        );
    }
}
