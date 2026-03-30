package org.hystuck.util;

import com.hypixel.hytale.server.core.inventory.ItemStack;
import org.bson.BsonDocument;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Copies {@link ItemStack} values for recording and clone playback (no shared live stacks).
 */
public final class ItemStackUtil {

    private ItemStackUtil() {
    }

    /**
     * @return {@link ItemStack#EMPTY} for null/empty stacks; otherwise a new stack with same id, quantity, metadata
     */
    @Nonnull
    public static ItemStack copy(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        BsonDocument meta = stack.getMetadata();
        if (meta != null) {
            return new ItemStack(stack.getItemId(), stack.getQuantity(), meta);
        }
        return new ItemStack(stack.getItemId(), stack.getQuantity());
    }
}
