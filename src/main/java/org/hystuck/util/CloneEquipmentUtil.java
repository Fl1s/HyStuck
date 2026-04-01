package org.hystuck.util;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.entity.Entity;
import com.hypixel.hytale.server.core.entity.EntityUtils;
import com.hypixel.hytale.server.core.entity.LivingEntity;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;

/**
 * Requests equipment/network sync after inventory changes. Uses {@link EntityUtils#getEntity} so any
 * {@link LivingEntity} (player, NPC, paradox clone) triggers {@link LivingEntity#invalidateEquipmentNetwork()}.
 *
 * <p>Only call when {@code ref} is valid on the {@link Store} — e.g. from a ticking system with a chunk
 * reference. Do not call with refs returned from {@link com.hypixel.hytale.component.CommandBuffer#addEntity}
 * in the same tick: the entity is not committed yet, and {@code Store.getComponent} (and
 * {@link com.hypixel.hytale.component.CommandBuffer#getComponent}, which validates the same way) will throw
 * {@code Invalid entity reference}.</p>
 */
public final class CloneEquipmentUtil {

    private CloneEquipmentUtil() {
    }

    /**
     * @param store committed entity store (entity must already exist in the store for {@code ref})
     */
    public static void afterInventoryMutation(@Nonnull Store<EntityStore> store,
                                              @Nonnull Ref<EntityStore> ref) {
        Entity entity = EntityUtils.getEntity(ref, store);
        if (entity instanceof LivingEntity living) {
            living.invalidateEquipmentNetwork();
        }
    }
}
