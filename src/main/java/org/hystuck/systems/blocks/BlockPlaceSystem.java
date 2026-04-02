package org.hystuck.systems.blocks;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3i;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.RotationTuple;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.GameConstants;
import org.hystuck.components.BlockHistoryComponent;
import org.hystuck.util.SpatialQueries;

import javax.annotation.Nonnull;

/**
 * Records block placements by players into {@link BlockHistoryComponent} for rewind rollback and clone playback.
 * Both the pre-existing block state and the placed block are stored so rollback and forward replay are both possible.
 * Skips recording when a rollback is in progress to prevent feedback loops.
 * <p>
 * Query: {@link Player}, {@link BlockHistoryComponent}, {@link TransformComponent}.
 */
public class BlockPlaceSystem extends EntityEventSystem<EntityStore, PlaceBlockEvent> {

    private Query<EntityStore> query;

    /**
     * Creates the system; registered from {@link org.hystuck.HyStuck#setup()}.
     */
    public BlockPlaceSystem() {
        super(PlaceBlockEvent.class);
    }

    private static boolean withinTrackRadius(@Nonnull Vector3d playerFeet,
                                             @Nonnull Vector3i block) {
        Vector3d center = new Vector3d(
                block.getX() + 0.5, block.getY() + 0.5, block.getZ() + 0.5);
        return SpatialQueries.withinRadiusSq(
                playerFeet, center, GameConstants.BLOCK_TRACK_RADIUS_SQ);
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

    /**
     * Records the placement when the event is not cancelled, the player's
     * {@link BlockHistoryComponent} is not mid-rollback, the block is within tracking radius,
     * and the placed {@link BlockType} can be resolved from the held item.
     *
     * @param index         entity index within the chunk
     * @param chunk         archetype chunk
     * @param store         entity store
     * @param commandBuffer command buffer
     * @param event         place-block event carrying position, rotation, and held item
     */
    @Override
    public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull PlaceBlockEvent event) {
        if (!event.isCancelled()) {
            BlockHistoryComponent history = chunk.getComponent(index, BlockHistoryComponent.getComponentType());
            if (history != null && !history.isRollbackInProgress()) {
                TransformComponent transform = chunk.getComponent(index, TransformComponent.getComponentType());
                if (transform != null) {
                    World world = store.getExternalData().getWorld();
                    Vector3i pos = event.getTargetBlock();
                    if (withinTrackRadius(transform.getPosition(), pos)) {
                        BlockType pre = world.getBlockType(pos.getX(), pos.getY(), pos.getZ());
                        RotationTuple preRot = RotationTuple.get(world.getBlockRotationIndex(pos.getX(), pos.getY(), pos.getZ()));
                        BlockType placed = BlockType.getAssetMap().getAsset(event.getItemInHand().getItem().getId());
                        if (placed != null) {
                            RotationTuple placedRot = event.getRotation() != null ? event.getRotation() : RotationTuple.NONE;
                            history.recordPlace(world.getTick(), pos, pre, preRot, placed, placedRot);
                        }
                    }
                }
            }
        }
    }
}