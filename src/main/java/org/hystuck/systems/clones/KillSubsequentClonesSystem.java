package org.hystuck.systems.clones;

import com.hypixel.hytale.component.*;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;
import org.hystuck.components.CloneComponent;
import org.hystuck.components.CloneLineageComponent;
import org.hystuck.components.KillSubsequentClonesComponent;

import javax.annotation.Nonnull;
import java.util.logging.Level;

public class KillSubsequentClonesSystem extends EntityTickingSystem<EntityStore> {

    private Query<EntityStore> query;

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        if (query == null) {
            query = Query.and(KillSubsequentClonesComponent.getComponentType());
        }
        return query;
    }

    @Override
    public boolean isParallel(int a, int b) { return false; }

    @Override
    public void tick(float dt, int index,
                     @Nonnull ArchetypeChunk<EntityStore> chunk,
                     @Nonnull Store<EntityStore> store,
                     @Nonnull CommandBuffer<EntityStore> cb) {

        KillSubsequentClonesComponent kill = chunk.getComponent(
                index, KillSubsequentClonesComponent.getComponentType());
        if (kill == null) return;

        Ref<EntityStore> self = chunk.getReferenceTo(index);
        cb.removeComponent(self, KillSubsequentClonesComponent.getComponentType());

        Ref<EntityStore> ownerRef = kill.getOwnerPlayerRef();
        int fromIndex = kill.getFromSpawnIndex();

        HyStuck.get().getLogger().at(Level.WARNING).log("[KillSubsequentClonesSystem] Killing clone with kill: " + kill + ", fromIndex: " + fromIndex);
        store.forEachChunk(CloneLineageComponent.getComponentType(),
                (cloneChunk, commandBuffer) -> {
                    for (int i = 0; i < cloneChunk.size(); i++) {
                        CloneLineageComponent lineage = cloneChunk.getComponent(
                                i, CloneLineageComponent.getComponentType());
                        if (lineage == null){
                            HyStuck.get().getLogger().at(Level.WARNING).log("[KillSubsequentClonesSystem] Lineage is null");
                            continue;
                        }
                        if (!lineage.getOwnerPlayerRef().equals(ownerRef)){
                            HyStuck.get().getLogger().at(Level.WARNING).log("[KillSubsequentClonesSystem] owner == ownerRef");
                            continue;
                        }
                        if (lineage.getSpawnIndex() <= fromIndex){
                            HyStuck.get().getLogger().at(Level.WARNING).log("[KillSubsequentClonesSystem] spawnIndex: " +  lineage.getSpawnIndex() + " <= fromIndex: " + fromIndex);
                            continue;
                        }

                        Ref<EntityStore> cloneRef = cloneChunk.getReferenceTo(i);
                        CloneComponent cloneComp = cloneChunk.getComponent(
                                i, CloneComponent.getComponentType());
                        if (cloneComp != null && !cloneComp.hasDroppedItems()) {
                            cloneComp.setDroppedItems(true);
                        }
                        HyStuck.get().getLogger().at(Level.WARNING).log("[KillSubsequentClonesSystem] Remowing clone: " + cloneRef);
                        cb.removeEntity(cloneRef, RemoveReason.REMOVE);
                    }
                });
    }
}