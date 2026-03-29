package org.hystuck.systems.mobs;


import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.components.NearbyMobComponent;
import org.hystuck.systems.buffers.MobBuffer;

import javax.annotation.Nonnull;

public class MobTargetingSystem extends EntityTickingSystem<EntityStore> {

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
                    NearbyMobComponent.getComponentType()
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

        TransformComponent transform = chunk.getComponent(index, TransformComponent.getComponentType());
        NearbyMobComponent target = chunk.getComponent(index, NearbyMobComponent.getComponentType());
        if (transform == null || target == null) return;

        Vector3d playerPos = transform.getPosition();
        target.clearMobs();

        for (MobBuffer.MobEntry mob : MobBuffer.getMobs()) {
            float dx = (float) (mob.position().getX() - playerPos.getX());
            float dy = (float) (mob.position().getY() - playerPos.getY());
            float dz = (float) (mob.position().getZ() - playerPos.getZ());
            if (dx * dx + dy * dy + dz * dz <= CHUNK_RADIUS_SQ) {
                target.addMob(mob.ref());
            }
        }
    }
}
