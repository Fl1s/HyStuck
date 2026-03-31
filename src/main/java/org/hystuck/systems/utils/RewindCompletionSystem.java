package org.hystuck.systems.utils;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.entities.NPCEntity;
import org.hystuck.GameConstants;
import org.hystuck.components.*;
import org.hystuck.service.CloneService;

import javax.annotation.Nonnull;
import java.util.List;

public class RewindCompletionSystem extends EntityTickingSystem<EntityStore> {

    private Query<EntityStore> query;

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        if (query == null) {
            query = Query.and(
                    RewindPendingComponent.getComponentType(),
                    RewindTrackerComponent.getComponentType()
            );
        }
        return query;
    }

    @Override
    public boolean isParallel(int a, int b) {
        return false;
    }

    /**
     * Spawns a paradox clone when no rewinds are active and the entity has no {@link RewindStateComponent}.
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

        RewindTrackerComponent tracker = chunk.getComponent(
                index, RewindTrackerComponent.getComponentType());
        if (tracker == null || !tracker.allComplete()) return;

        if (chunk.getComponent(index, RewindStateComponent.getComponentType()) != null) return;

        RewindPendingComponent pending =
                chunk.getComponent(index, RewindPendingComponent.getComponentType());
        if (pending == null) return;

        Ref<EntityStore> ref = chunk.getReferenceTo(index);
        World world = store.getExternalData().getWorld();

        CloneService.spawnClone(ref, cb, world, pending.getRewindSeconds());

        CloneTimelineBufferComponent timeline = store.getComponent(
                ref, CloneTimelineBufferComponent.getComponentType());
        if (timeline != null) {
            long currentTick = world.getTick();
            long rewindStartTick = currentTick - GameConstants.secondsToTicks(
                    pending.getRewindSeconds());
            List<CloneTimelineBufferComponent.TimelineEntry> historical =
                    timeline.findOverlapping(rewindStartTick, currentTick);

            for (CloneTimelineBufferComponent.TimelineEntry entry : historical) {
                // Фильтруем кадры которые входят в текущее окно
                List<PlayerRecordingComponent.Frame> filtered = entry.frames()
                        .stream()
                        .filter(f -> f.tickNumber() >= rewindStartTick
                                && f.tickNumber() <= currentTick)
                        .collect(java.util.stream.Collectors.toList());

                if (filtered.isEmpty()) continue;

                CloneService.spawnHistoricalClone(ref, cb, world,
                        filtered, entry.sampleIntervalTicks());
            }
        }

        cb.removeComponent(ref, RewindPendingComponent.getComponentType());
    }
}