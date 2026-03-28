package org.hystuck.systems;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.components.NearbyCloneComponent;
import org.hystuck.components.NearbyPlayerComponent;
import org.hystuck.systems.buffers.CloneBuffer;
import org.hystuck.systems.buffers.PlayerBuffer;

import javax.annotation.Nonnull;

public class CloneTargetingSystem extends EntityTickingSystem<EntityStore> {

    public static final float CHUNK_RADIUS = 16.0F;
    private static final float CHUNK_RADIUS_SQ = CHUNK_RADIUS * CHUNK_RADIUS;

    private Query<EntityStore> query;

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        if (query == null) {
            query = Query.and(
                    TransformComponent.getComponentType(),
                    PlayerRef.getComponentType(),
                    NearbyCloneComponent.getComponentType()
            );
        }
        return query;
    }

    @Override
    public boolean isParallel(int a, int b) {
        return false;
    }

    @Override
    public void tick(float dt, int index,
                     @Nonnull ArchetypeChunk<EntityStore> chunk,
                     @Nonnull Store<EntityStore> store,
                     @Nonnull CommandBuffer<EntityStore> cb) {

        TransformComponent transform = chunk.getComponent(index, TransformComponent.getComponentType());
        NearbyCloneComponent target = chunk.getComponent(index, NearbyCloneComponent.getComponentType());
        if (transform == null || target == null) return;

        Ref<EntityStore> self = chunk.getReferenceTo(index);
        Vector3d myPos = transform.getPosition();
        target.clear();

        for (CloneBuffer.CloneEntry entry : CloneBuffer.getClones()) {
            if (entry.ref().equals(self)) continue;
            float dx = (float) (entry.position().getX() - myPos.getX());
            float dy = (float) (entry.position().getY() - myPos.getY());
            float dz = (float) (entry.position().getZ() - myPos.getZ());
            if (dx * dx + dy * dy + dz * dz <= CHUNK_RADIUS_SQ) {
                target.add(entry.ref());
            }
        }
    }
}