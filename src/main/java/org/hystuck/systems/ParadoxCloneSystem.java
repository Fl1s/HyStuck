package org.hystuck.systems;

import com.hypixel.hytale.component.*;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.teleport.Teleport;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;
import org.hystuck.components.ParadoxCloneComponent;
import org.hystuck.components.PlayerRecordingComponent;

import javax.annotation.Nonnull;
import java.util.logging.Level;

public class ParadoxCloneSystem extends EntityTickingSystem<EntityStore> {

    private Query<EntityStore> query;

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        if (query == null) {
            query = Query.and(
                    ParadoxCloneComponent.getComponentType(),
                    TransformComponent.getComponentType()
            );
        }
        return query;
    }

    @Override
    public boolean isParallel(int archetypeChunkSize, int taskCount) { return false; }

    @Override
    public void tick(float dt, int index,
                     @Nonnull ArchetypeChunk<EntityStore> chunk,
                     @Nonnull Store<EntityStore> store,
                     @Nonnull CommandBuffer<EntityStore> cb) {

        ParadoxCloneComponent clone = chunk.getComponent(index, ParadoxCloneComponent.getComponentType());
        if (clone == null) return;

        Ref<EntityStore> ref = chunk.getReferenceTo(index);
        World world = store.getExternalData().getWorld();

        if (clone.isFinished()) {
            HyStuck.get().getLogger().at(Level.INFO).log(
                    "[ParadoxClone] Playback complete — despawning clone");
            // TODO: эффект исчезновения (частицы, звук)
            cb.removeEntity(ref, RemoveReason.REMOVE);
            return;
        }

        int sampleInterval = HyStuck.get().getPositionSampleIntervalTicks();
        PlayerRecordingComponent.Frame frame = clone.advance(dt, sampleInterval);
        if (frame == null) return;

        Teleport teleport = Teleport.createForPlayer(world, frame.position(), frame.rotation())
                .withoutVelocityReset();
        cb.addComponent(ref, Teleport.getComponentType(), teleport);

        HeadRotation headRotation = chunk.getComponent(index, HeadRotation.getComponentType());
        if (headRotation != null) {
            headRotation.teleportRotation(frame.rotation());
        }

        MovementStatesComponent movComp = chunk.getComponent(index, MovementStatesComponent.getComponentType());
        if (movComp != null) {
            var states = movComp.getMovementStates();
            states.onGround        = frame.onGround();
            states.sprinting       = frame.sprinting();
            states.crouching       = frame.crouching();
            states.idle            = frame.idle();
            states.flying          = frame.flying();
            states.climbing        = frame.climbing();
            states.forcedCrouching = frame.forcedCrouching();
            states.horizontalIdle  = frame.horizontalIdle();
            states.falling         = frame.falling();
            states.jumping         = frame.jumping();
            states.mantling        = frame.mantling();
            states.mounting        = frame.mounting();
            states.running         = frame.running();
            states.sitting         = frame.sitting();
            states.sleeping        = frame.sleeping();
            states.sliding         = frame.sliding();
            states.swimJumping     = frame.swimJumping();
            states.swimming        = frame.swimming();
            states.walking         = frame.walking();
        }
    }
}