package org.hystuck.systems.clones;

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
import org.hystuck.components.NearbyCloneComponent;
import org.hystuck.systems.buffers.SpatialTickBuffer;
import org.hystuck.util.SpatialQueries;

import javax.annotation.Nonnull;

/**
 * Fills {@link NearbyCloneComponent} for clones in radius (excludes self).
 */
public class CloneTargetingSystem extends EntityTickingSystem<EntityStore> {

    private Query<EntityStore> query;

    /**
     * Creates the system; registered from {@link org.hystuck.HyStuck#setup()}.
     */
    public CloneTargetingSystem() {
    }

    /**
     * @return players with {@link NearbyCloneComponent} and a transform
     */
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

    /**
     * @return {@code false} (single-threaded)
     */
    @Override
    public boolean isParallel(int a, int b) {
        return false;
    }

    /**
     * Repopulates {@link NearbyCloneComponent} from {@link SpatialTickBuffer#getClones()} within radius.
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
        NearbyCloneComponent target = chunk.getComponent(index, NearbyCloneComponent.getComponentType());
        if (transform == null || target == null) return;

        Ref<EntityStore> self = chunk.getReferenceTo(index);
        Vector3d myPos = transform.getPosition();
        target.clear();

        for (SpatialTickBuffer.Entry entry : SpatialTickBuffer.getClones()) {
            if (entry.ref().equals(self)) continue;
            if (SpatialQueries.withinRadiusSq(entry.position(), myPos, GameConstants.NEARBY_RADIUS_SQ)) {
                target.add(entry.ref());
            }
        }
    }
}
