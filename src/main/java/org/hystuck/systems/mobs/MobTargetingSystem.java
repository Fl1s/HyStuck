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
import org.hystuck.GameConstants;
import org.hystuck.components.NearbyMobComponent;
import org.hystuck.systems.buffers.SpatialTickBuffer;
import org.hystuck.util.SpatialQueries;

import javax.annotation.Nonnull;

/**
 * Fills {@link org.hystuck.components.NearbyMobComponent} from the spatial buffer using squared-distance radius
 * {@link org.hystuck.GameConstants#NEARBY_RADIUS_SQ}.
 */
public class MobTargetingSystem extends EntityTickingSystem<EntityStore> {

    /** Creates the system (registered by the plugin). */
    public MobTargetingSystem() {
    }

    private Query<EntityStore> query;

    /**
     * @return players with {@link org.hystuck.components.NearbyMobComponent} and a transform
     */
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

    /**
     * @return {@code false} (runs single-threaded)
     */
    @Override
    public boolean isParallel(int archetypeChunkSize, int taskCount) {
        return false;
    }

    /**
     * Repopulates {@link org.hystuck.components.NearbyMobComponent} from {@link SpatialTickBuffer#getMobs()}.
     *
     * @param dt    delta seconds
     * @param index entity index in the chunk
     * @param chunk archetype chunk
     * @param store entity store
     * @param cb    command buffer
     */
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

        for (SpatialTickBuffer.Entry mob : SpatialTickBuffer.getMobs()) {
            if (SpatialQueries.withinRadiusSq(mob.position(), playerPos, GameConstants.NEARBY_RADIUS_SQ)) {
                target.addMob(mob.ref());
            }
        }
    }
}
