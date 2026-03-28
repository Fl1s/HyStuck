package org.hystuck.systems;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.math.vector.Vector3i;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;
import org.hystuck.components.BlockHistoryComponent;

import javax.annotation.Nonnull;
import java.util.logging.Level;

public class BlockPlaceSystem extends EntityEventSystem<EntityStore, PlaceBlockEvent> {

    public BlockPlaceSystem() {
        super(PlaceBlockEvent.class);
    }

    @Override
    public Query<EntityStore> getQuery() {
        return Query.and(BlockHistoryComponent.getComponentType());
    }

    @Override
    public void handle(int index,
                       @Nonnull ArchetypeChunk<EntityStore> chunk,
                       @Nonnull Store<EntityStore> store,
                       @Nonnull CommandBuffer<EntityStore> cb,
                       @Nonnull PlaceBlockEvent event) {
        BlockHistoryComponent history = chunk.getComponent(
                index, BlockHistoryComponent.getComponentType());

        HyStuck.get().getLogger().at(Level.INFO).log(
                "[BlockBreak] Event fired at %d,%d,%d, history=%s",
                event.getTargetBlock().getX(),
                event.getTargetBlock().getY(),
                event.getTargetBlock().getZ(),
                history != null ? "found" : "NULL");

        if (history == null) return;

        ItemStack item = event.getItemInHand();
        if (item == null) return;

        String placedBlockKey = item.getItem().getId();

        Vector3i pos = event.getTargetBlock();
        long tick = store.getExternalData().getWorld().getTick();

        history.record(pos.getX(), pos.getY(), pos.getZ(),
                "Air", placedBlockKey, tick);

        HyStuck.get().getLogger().at(Level.INFO).log(
                "[BlockTrack] Placed item key: %s at %d,%d,%d",
                placedBlockKey, pos.getX(), pos.getY(), pos.getZ());
    }
}
