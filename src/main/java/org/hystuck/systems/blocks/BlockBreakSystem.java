package org.hystuck.systems.blocks;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3i;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.event.events.ecs.BreakBlockEvent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.GameConstants;
import org.hystuck.components.BlockHistoryComponent;
import org.hystuck.util.SpatialQueries;

import javax.annotation.Nonnull;

/**
 * Records block breaks by players into {@link BlockHistoryComponent} for rewind rollback.
 */
public class BlockBreakSystem extends EntityEventSystem<EntityStore, BreakBlockEvent> {

    private Query<EntityStore> query;

    public BlockBreakSystem() {
        super(BreakBlockEvent.class);
    }

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        if (query == null) {
            query = Query.and(
                    Player.getComponentType(),
                    BlockHistoryComponent.getComponentType(),
                    TransformComponent.getComponentType()
            );
        }
        return query;
    }

    @Override
    public void handle(int index,
                       @Nonnull ArchetypeChunk<EntityStore> chunk,
                       @Nonnull Store<EntityStore> store,
                       @Nonnull CommandBuffer<EntityStore> commandBuffer,
                       @Nonnull BreakBlockEvent event) {

        if (event.isCancelled()) {
            return;
        }

        BlockHistoryComponent history = chunk.getComponent(
                index, BlockHistoryComponent.getComponentType());
        if (history == null || history.isRollbackInProgress()) return;

        TransformComponent transform = chunk.getComponent(index, TransformComponent.getComponentType());
        if (transform == null) {
            return;
        }
        World world = store.getExternalData().getWorld();
        Vector3i pos = event.getTargetBlock();
        if (!withinTrackRadius(transform.getPosition(), pos)) {
            return;
        }
        long tick = world.getTick();
        history.recordBreak(tick, pos, event.getBlockType());
    }

    private static boolean withinTrackRadius(@Nonnull Vector3d playerFeet, @Nonnull Vector3i block) {
        Vector3d center = new Vector3d(block.getX() + 0.5, block.getY() + 0.5, block.getZ() + 0.5);
        return SpatialQueries.withinRadiusSq(playerFeet, center, GameConstants.BLOCK_TRACK_RADIUS_SQ);
    }
}
