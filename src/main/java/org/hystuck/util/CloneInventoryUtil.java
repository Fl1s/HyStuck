package org.hystuck.util;

import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.inventory.container.SimpleItemContainer;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.components.InventorySnapshot;

import javax.annotation.Nonnull;

/**
 * Applies {@link InventorySnapshot} to clone entities and builds inventory {@link Holder} data.
 */
public final class CloneInventoryUtil {

    private CloneInventoryUtil() {
    }

    /**
     * Adds storage/armor/hotbar/utility/backpack/tool components derived from the snapshot.
     */
    public static void addInventoryToHolder(@Nonnull Holder<EntityStore> holder,
                                            @Nonnull InventorySnapshot snap) {
        SimpleItemContainer storageCont = containerFromSnapshot(snap.storage());
        SimpleItemContainer armorCont = containerFromSnapshot(snap.armor());
        SimpleItemContainer hotbarCont = containerFromSnapshot(snap.hotbar());
        SimpleItemContainer utilityCont = containerFromSnapshot(snap.utility());
        SimpleItemContainer toolCont = containerFromSnapshot(snap.tools());
        SimpleItemContainer backpackCont = containerFromSnapshot(snap.backpack());

        InventoryComponent.Storage storageComp = new InventoryComponent.Storage(storageCont);
        holder.addComponent(InventoryComponent.Storage.getComponentType(), storageComp);

        InventoryComponent.Armor armorComp = new InventoryComponent.Armor(armorCont);
        holder.addComponent(InventoryComponent.Armor.getComponentType(), armorComp);

        InventoryComponent.Hotbar hotbarComp = new InventoryComponent.Hotbar(hotbarCont, snap.activeHotbarSlot());
        holder.addComponent(InventoryComponent.Hotbar.getComponentType(), hotbarComp);

        InventoryComponent.Utility utilityComp = new InventoryComponent.Utility(utilityCont, snap.activeUtilitySlot());
        holder.addComponent(InventoryComponent.Utility.getComponentType(), utilityComp);

        InventoryComponent.Backpack backpackComp = new InventoryComponent.Backpack(backpackCont);
        holder.addComponent(InventoryComponent.Backpack.getComponentType(), backpackComp);

        InventoryComponent.Tool toolComp = new InventoryComponent.Tool(toolCont, snap.activeToolsSlot());
        toolComp.setUsingToolsItem(snap.usingToolsItem());
        holder.addComponent(InventoryComponent.Tool.getComponentType(), toolComp);

        markDirtyIfPresent(
                storageComp,
                armorComp,
                hotbarComp,
                utilityComp,
                backpackComp,
                toolComp
        );
    }

    /**
     * Writes snapshot stacks into an existing clone's inventory components (playback).
     */
    public static void applySnapshot(@Nonnull CommandBuffer<EntityStore> cb,
                                     @Nonnull Ref<EntityStore> ref,
                                     @Nonnull InventorySnapshot snap) {
        InventoryComponent.Storage storage = cb.getComponent(ref, InventoryComponent.Storage.getComponentType());
        if (storage != null) {
            fillContainer(storage.getInventory(), snap.storage());
        }
        InventoryComponent.Armor armor = cb.getComponent(ref, InventoryComponent.Armor.getComponentType());
        if (armor != null) {
            fillContainer(armor.getInventory(), snap.armor());
        }
        InventoryComponent.Hotbar hotbar = cb.getComponent(ref, InventoryComponent.Hotbar.getComponentType());
        if (hotbar != null) {
            fillContainer(hotbar.getInventory(), snap.hotbar());
            hotbar.setActiveSlot(snap.activeHotbarSlot());
        }
        InventoryComponent.Utility utility = cb.getComponent(ref, InventoryComponent.Utility.getComponentType());
        if (utility != null) {
            fillContainer(utility.getInventory(), snap.utility());
            utility.setActiveSlot(snap.activeUtilitySlot());
        }
        InventoryComponent.Backpack backpack = cb.getComponent(ref, InventoryComponent.Backpack.getComponentType());
        if (backpack != null) {
            fillContainer(backpack.getInventory(), snap.backpack());
        }
        InventoryComponent.Tool tool = cb.getComponent(ref, InventoryComponent.Tool.getComponentType());
        if (tool != null) {
            fillContainer(tool.getInventory(), snap.tools());
            tool.setActiveSlot(snap.activeToolsSlot());
            tool.setUsingToolsItem(snap.usingToolsItem());
        }

        markDirtyIfPresent(storage, armor, hotbar, utility, backpack, tool);
    }

    private static void markDirtyIfPresent(InventoryComponent... parts) {
        for (InventoryComponent c : parts) {
            if (c != null) {
                c.markDirty();
            }
        }
    }

    @Nonnull
    private static SimpleItemContainer containerFromSnapshot(@Nonnull ItemStack[] slots) {
        short cap = (short) Math.max(1, slots.length);
        SimpleItemContainer c = new SimpleItemContainer(cap);
        fillContainer(c, slots);
        return c;
    }

    private static void fillContainer(@Nonnull ItemContainer container, @Nonnull ItemStack[] items) {
        short cap = container.getCapacity();
        for (short i = 0; i < cap; i++) {
            ItemStack s = i < items.length ? items[i] : ItemStack.EMPTY;
            container.setItemStackForSlot(i, ItemStackUtil.copy(s));
        }
    }
}
