package org.hystuck.components;

import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import org.hystuck.util.ItemStackUtil;

import javax.annotation.Nonnull;
import java.util.Arrays;

/**
 * Immutable copy of player inventory sections for clone playback.
 */
public record InventorySnapshot(
        @Nonnull ItemStack[] hotbar,
        @Nonnull ItemStack[] armor,
        @Nonnull ItemStack[] utility,
        @Nonnull ItemStack[] tools,
        @Nonnull ItemStack[] storage,
        @Nonnull ItemStack[] backpack,
        byte activeHotbarSlot,
        byte activeUtilitySlot,
        byte activeToolsSlot,
        boolean usingToolsItem,
        /** Resolved hand item at sample time ({@code Inventory#getItemInHand()}); for replication checks. */
        @Nonnull ItemStack itemInHand
) {
    /**
     * Empty slots for all default-sized sections (used when no player inventory is available).
     */
    @Nonnull
    public static InventorySnapshot empty() {
        return new InventorySnapshot(
                emptySlots(InventoryComponent.DEFAULT_HOTBAR_CAPACITY),
                emptySlots(InventoryComponent.DEFAULT_ARMOR_CAPACITY),
                emptySlots(InventoryComponent.DEFAULT_UTILITY_CAPACITY),
                emptySlots(InventoryComponent.DEFAULT_TOOLS_CAPACITY),
                emptySlots(InventoryComponent.DEFAULT_STORAGE_CAPACITY),
                new ItemStack[0],
                (byte) 0,
                (byte) 0,
                (byte) 0,
                false,
                ItemStack.EMPTY
        );
    }

    /**
     * @param player in-world player; must not be null
     */
    @SuppressWarnings("deprecation")
    @Nonnull
    public static InventorySnapshot capture(@Nonnull Player player) {
        var inv = player.getInventory();
        return new InventorySnapshot(
                copyContainer(inv.getHotbar()),
                copyContainer(inv.getArmor()),
                copyContainer(inv.getUtility()),
                copyContainer(inv.getTools()),
                copyContainer(inv.getStorage()),
                copyContainer(inv.getBackpack()),
                inv.getActiveHotbarSlot(),
                inv.getActiveUtilitySlot(),
                inv.getActiveToolsSlot(),
                inv.usingToolsItem(),
                ItemStackUtil.copy(inv.getItemInHand())
        );
    }

    @Nonnull
    private static ItemStack[] copyContainer(@Nonnull ItemContainer container) {
        short cap = container.getCapacity();
        ItemStack[] out = new ItemStack[cap];
        for (short i = 0; i < cap; i++) {
            out[i] = ItemStackUtil.copy(container.getItemStack(i));
        }
        return out;
    }

    @Nonnull
    private static ItemStack[] emptySlots(short capacity) {
        ItemStack[] a = new ItemStack[capacity];
        Arrays.fill(a, ItemStack.EMPTY);
        return a;
    }
}
