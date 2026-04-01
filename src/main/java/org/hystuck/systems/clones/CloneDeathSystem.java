package org.hystuck.systems.clones;

import com.hypixel.hytale.component.*;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3f;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.Damage;
import com.hypixel.hytale.server.core.modules.entity.damage.DeathComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.DeathSystems;
import com.hypixel.hytale.server.core.modules.entity.item.ItemComponent;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;
import org.hystuck.components.CloneComponent;
import org.hystuck.components.CloneLineageComponent;
import org.hystuck.components.KillSubsequentClonesComponent;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;

public class CloneDeathSystem extends DeathSystems.OnDeathSystem {

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        return Query.and(
                CloneComponent.getComponentType(),
                CloneLineageComponent.getComponentType(),
                TransformComponent.getComponentType(),
                HeadRotation.getComponentType(),
                DeathComponent.getComponentType()
        );
    }

    @Override
    public void onComponentAdded(@Nonnull Ref<EntityStore> ref,
                                 @Nonnull DeathComponent component,
                                 @Nonnull Store<EntityStore> store,
                                 @Nonnull CommandBuffer<EntityStore> cb) {

        CloneComponent clone = store.getComponent(ref, CloneComponent.getComponentType());
        if (clone == null || clone.hasDroppedItems()) return;
        clone.setDroppedItems(true);

        CloneLineageComponent lineage = store.getComponent(
                ref, CloneLineageComponent.getComponentType());
        if (lineage == null) return;

        Ref<EntityStore> playerRef = lineage.getOwnerPlayerRef();
        int killedIndex = lineage.getSpawnIndex();

        dropItems(ref, store, cb);

        if (playerRef.isValid()) {
            clearPlayerInventory(playerRef, cb);
            DeathComponent.tryAddComponent(cb, playerRef,
                    new Damage(new Damage.EntitySource(ref), 0, Float.MAX_VALUE));
            HyStuck.get().getLogger().at(Level.WARNING).log("[KillSubsequentClonesComponent] Killed the player");
            cb.addComponent(playerRef,
                    KillSubsequentClonesComponent.getComponentType(),
                    new KillSubsequentClonesComponent(playerRef, killedIndex));
            HyStuck.get().getLogger().at(Level.WARNING).log("[KillSubsequentClonesComponent] Added KillSubsequentClonesComponent to clone with killedId: " + killedIndex);
        }
    }

    private void clearPlayerInventory(@Nonnull Ref<EntityStore> playerRef,
                                      @Nonnull CommandBuffer<EntityStore> cb) {
        clearContainer(playerRef, cb, InventoryComponent.Hotbar.getComponentType());
        clearContainer(playerRef, cb, InventoryComponent.Armor.getComponentType());
        clearContainer(playerRef, cb, InventoryComponent.Storage.getComponentType());
        clearContainer(playerRef, cb, InventoryComponent.Utility.getComponentType());
        clearContainer(playerRef, cb, InventoryComponent.Tool.getComponentType());
    }

    private <T extends InventoryComponent> void clearContainer(
            @Nonnull Ref<EntityStore> ref,
            @Nonnull CommandBuffer<EntityStore> cb,
            @Nonnull ComponentType<EntityStore, T> type) {
        T comp = cb.getComponent(ref, type);
        if (comp == null) return;
        short cap = comp.getInventory().getCapacity();
        for (short i = 0; i < cap; i++) {
            comp.getInventory().setItemStackForSlot(i, ItemStack.EMPTY);
        }
        comp.markDirty();
    }

    private void dropItems(@Nonnull Ref<EntityStore> ref,
                           @Nonnull Store<EntityStore> store,
                           @Nonnull CommandBuffer<EntityStore> cb) {
        TransformComponent transform = store.getComponent(
                ref, TransformComponent.getComponentType());
        HeadRotation headRotation = store.getComponent(
                ref, HeadRotation.getComponentType());
        if (transform == null || headRotation == null) return;

        List<ItemStack> toDrop = new ArrayList<>();
        collectContainer(store, ref, InventoryComponent.Hotbar.getComponentType(), toDrop);
        collectContainer(store, ref, InventoryComponent.Armor.getComponentType(), toDrop);
        collectContainer(store, ref, InventoryComponent.Storage.getComponentType(), toDrop);
        collectContainer(store, ref, InventoryComponent.Utility.getComponentType(), toDrop);
        collectContainer(store, ref, InventoryComponent.Tool.getComponentType(), toDrop);

        if (toDrop.isEmpty()) return;

        Vector3d dropPos = transform.getPosition().clone().add(0.0, 1.0, 0.0);
        Vector3f headRot = headRotation.getRotation().clone();
        Holder<EntityStore>[] drops = ItemComponent.generateItemDrops(
                store, toDrop, dropPos, headRot);
        cb.addEntities(drops, AddReason.SPAWN);
    }

    private <T extends InventoryComponent> void collectContainer(
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref,
            @Nonnull ComponentType<EntityStore, T> type,
            @Nonnull List<ItemStack> out) {
        T comp = store.getComponent(ref, type);
        if (comp == null) return;
        short cap = comp.getInventory().getCapacity();
        for (short i = 0; i < cap; i++) {
            ItemStack stack = comp.getInventory().getItemStack(i);
            if (stack != null && !stack.isEmpty()) out.add(stack);
        }
    }
}