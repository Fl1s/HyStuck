package org.hystuck.systems;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.server.core.event.events.ecs.BreakBlockEvent;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;
import org.hystuck.components.BlockHistoryComponent;

import javax.annotation.Nonnull;
import java.util.logging.Level;

public class BlockBreakSystem extends EntityEventSystem<EntityStore, BreakBlockEvent> {

    public BlockBreakSystem() {
        super(BreakBlockEvent.class);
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
                       @Nonnull BreakBlockEvent event) {
        BlockHistoryComponent history = chunk.getComponent(
                index, BlockHistoryComponent.getComponentType());

        HyStuck.get().getLogger().at(Level.INFO).log(
                "[BlockBreak] Event fired at %d,%d,%d, history=%s",
                event.getTargetBlock().getX(),
                event.getTargetBlock().getY(),
                event.getTargetBlock().getZ(),
                history != null ? "found" : "NULL");

        if (history == null) return;

        long tick = store.getExternalData().getWorld().getTick();

        history.record(
                event.getTargetBlock().getX(),
                event.getTargetBlock().getY(),
                event.getTargetBlock().getZ(),
                event.getBlockType().getId(),
                "Air",
                tick);
    }
}
