// systems/clones/CloneDeathSystem.java
package org.hystuck.systems.clones;

import com.hypixel.hytale.component.*;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3f;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.DeathComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.DeathSystems;
import com.hypixel.hytale.server.core.modules.entity.item.ItemComponent;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.components.CloneComponent;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

public class CloneDeathSystem extends DeathSystems.OnDeathSystem {

    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        return Query.and(
                CloneComponent.getComponentType(),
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
        TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
        HeadRotation headRotation = store.getComponent(ref, HeadRotation.getComponentType());
        if (transform == null || headRotation == null) return;

        List<ItemStack> toDrop = new ArrayList<>();

        collectFromContainer(store, ref, InventoryComponent.Hotbar.getComponentType(), toDrop);
        collectFromContainer(store, ref, InventoryComponent.Armor.getComponentType(), toDrop);
        collectFromContainer(store, ref, InventoryComponent.Storage.getComponentType(), toDrop);
        collectFromContainer(store, ref, InventoryComponent.Utility.getComponentType(), toDrop);
        collectFromContainer(store, ref, InventoryComponent.Tool.getComponentType(), toDrop);

        if (toDrop.isEmpty()) return;

        Vector3d dropPos = transform.getPosition().clone().add(0.0, 1.0, 0.0);
        Vector3f headRot = headRotation.getRotation().clone();

        Holder<EntityStore>[] drops = ItemComponent.generateItemDrops(store, toDrop, dropPos, headRot);
        cb.addEntities(drops, AddReason.SPAWN);
    }

    private <T extends InventoryComponent> void collectFromContainer(
            @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref,
            @Nonnull ComponentType<EntityStore, T> type,
            @Nonnull List<ItemStack> out) {
        T comp = store.getComponent(ref, type);
        if (comp == null) return;
        short cap = comp.getInventory().getCapacity();
        for (short i = 0; i < cap; i++) {
            ItemStack stack = comp.getInventory().getItemStack(i);
            if (stack != null && !stack.isEmpty()) {
                out.add(stack);
            }
        }
    }
}