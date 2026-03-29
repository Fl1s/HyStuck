package org.hystuck.systems.players;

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
import org.hystuck.GameConstants;
import org.hystuck.components.NearbyPlayerComponent;
import org.hystuck.systems.buffers.SpatialTickBuffer;
import org.hystuck.util.SpatialQueries;

import javax.annotation.Nonnull;

/**
 * Fills {@link org.hystuck.components.NearbyPlayerComponent} for other players in radius (excludes self).
 */
public class PlayerTargetingSystem extends EntityTickingSystem<EntityStore> {

    /** Creates the system (registered by the plugin). */
    public PlayerTargetingSystem() {
    }

    private Query<EntityStore> query;

    /**
     * @return players with {@link org.hystuck.components.NearbyPlayerComponent} and a transform
     */
    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        if (query == null) {
            query = Query.and(
                    TransformComponent.getComponentType(),
                    PlayerRef.getComponentType(),
                    NearbyPlayerComponent.getComponentType()
            );
        }
        return query;
    }

    /**
     * @return {@code false} (runs single-threaded)
     */
    @Override
    public boolean isParallel(int a, int b) {
        return false;
    }

    /**
     * Repopulates {@link org.hystuck.components.NearbyPlayerComponent} from other players in {@link SpatialTickBuffer}.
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
        NearbyPlayerComponent target = chunk.getComponent(index, NearbyPlayerComponent.getComponentType());
        if (transform == null || target == null) return;

        Ref<EntityStore> self = chunk.getReferenceTo(index);
        Vector3d myPos = transform.getPosition();
        target.clear();

        for (SpatialTickBuffer.Entry entry : SpatialTickBuffer.getPlayers()) {
            if (entry.ref().equals(self)) continue;
            if (SpatialQueries.withinRadiusSq(entry.position(), myPos, GameConstants.NEARBY_RADIUS_SQ)) {
                target.add(entry.ref());
            }
        }
    }
}
