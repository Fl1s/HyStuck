package org.hystuck.components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.asset.type.modelvfx.config.ModelVFX;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.HyStuck;

import javax.annotation.Nonnull;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class BlockHistoryComponent implements Component<EntityStore> {
    private final Deque<BlockChange> history = new ArrayDeque<>();
    private final int maxEntries;

    public BlockHistoryComponent(int maxEntries) {
        this.maxEntries = maxEntries;
    }

    @Nonnull
    public static ComponentType<EntityStore, BlockHistoryComponent> getComponentType() {
        return HyStuck.get().getBlockHistoryComponentType();
    }

    public void record(int x, int y, int z,
                       @Nonnull String before,
                       @Nonnull String after,
                       long tick) {
        if (history.size() >= maxEntries) history.removeFirst();
        history.addLast(new BlockChange(x, y, z, before, after, tick));
    }

    @Nonnull
    public List<BlockChange> getChangesInRange(float seconds, long currentTick) {
        long cutoff = currentTick - (long) (seconds * 30.0F);
        List<BlockChange> result = new ArrayList<>();
        for (BlockChange c : history) {
            if (c.tickNumber() >= cutoff) result.add(c);
        }
        return result;
    }

    public void clearHistory() {
        history.clear();
    }

    @Override
    public Component<EntityStore> clone() {
        BlockHistoryComponent c = new BlockHistoryComponent(maxEntries);
        c.history.addAll(this.history);
        return c;
    }

    public record BlockChange(
            int x, int y, int z,
            String blockTypeBefore,
            String blockTypeAfter,
            long tickNumber
    ) {
    }
}