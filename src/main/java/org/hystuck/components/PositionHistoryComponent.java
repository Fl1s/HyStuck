package components;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3f;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nullable;
import java.util.Deque;

public class PositionHistoryComponent implements Component<EntityStore> {
    private final Deque<> history;

    public PositionHistoryComponent(Deque history) {
        this.history = history;
    }

    @Nullable
    @Override
    public Component<EntityStore> clone() {
        return null;
    }
    public static record MovementSnapshot (
            boolean onGround,
            boolean inFluid,
            boolean isSprinting,
            boolean isCrouching
    ){
        public static final MovementSnapshot DEFAULT = new MovementSnapshot(true, true, false, false);
    }

    public static record StatsSnapshot (
            float health,
            float maxHealth,
            float stamina,
            float maxStamina
    ){
        public static final StatsSnapshot DEFAULT = new StatsSnapshot(20.0F,20.0F,100.0F,100.0F);
    }

    public static record TimestampedPosition(
            Vector3d position,
            Vector3f rotation,
            Vector3d velocity,
            MovementSnapshot movement,
            StatsSnapshot stats,
            long tickNumber) {
        public TimestampedPosition copy(){
            return new TimestampedPosition(this.position.clone(), this.rotation.clone(), this.velocity.clone(), this.movement, this.stats, this.tickNumber);
        }
    }
}
