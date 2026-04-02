package org.hystuck.systems.players;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.math.vector.Vector3d;
import com.hypixel.hytale.math.vector.Vector3f;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatValue;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatsModule;
import com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import org.hystuck.components.InventorySnapshot;
import org.hystuck.components.PlayerRecordingComponent;
import org.hystuck.components.RewindStateComponent;

import javax.annotation.Nonnull;

/**
 * Records player {@link PlayerRecordingComponent.Frame}s while not rewinding.
 */
public class PlayerRecordingSystem extends EntityTickingSystem<EntityStore> {

    private Query<EntityStore> query;

    /**
     * Creates the system; registered from {@link org.hystuck.HyStuck#setup()}.
     */
    public PlayerRecordingSystem() {
    }

    /**
     * @return players with recording, transform, and head rotation
     */
    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        if (query == null) {
            query = Query.and(
                    PlayerRecordingComponent.getComponentType(),
                    PlayerRef.getComponentType(),
                    Player.getComponentType(),
                    TransformComponent.getComponentType(),
                    HeadRotation.getComponentType()
            );
        }
        return query;
    }

    /**
     * @return {@code false} (single-threaded)
     */
    @Override
    public boolean isParallel(int archetypeChunkSize, int taskCount) {
        return false;
    }

    /**
     * Appends a {@link PlayerRecordingComponent.Frame} when not rewinding.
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

        if (chunk.getComponent(index, RewindStateComponent.getComponentType()) != null) return;

        PlayerRecordingComponent recording = chunk.getComponent(index, PlayerRecordingComponent.getComponentType());
        Player player = chunk.getComponent(index, Player.getComponentType());
        TransformComponent transform = chunk.getComponent(index, TransformComponent.getComponentType());
        HeadRotation headRotation = chunk.getComponent(index, HeadRotation.getComponentType());
        if (recording == null || transform == null || headRotation == null) return;

        long worldTick = store.getExternalData().getWorld().getTick();
        Vector3d position = transform.getPosition();
        Vector3f rotation = transform.getRotation();
        Vector3f headRot = headRotation != null ?
                headRotation.getRotation() : transform.getRotation();

        MovementStatesComponent movComp = chunk.getComponent(index, MovementStatesComponent.getComponentType());
        boolean onGround = true;
        boolean walking = false;
        boolean running = false;
        boolean inFluid = false;
        boolean sprinting = false;
        boolean crouching = false;
        boolean idle = true;
        boolean falling = false;
        boolean jumping = false;
        boolean climbing = false;


        EntityStatMap statMap = chunk.getComponent(index,
                EntityStatsModule.get().getEntityStatMapComponentType());

        float health = 20.0F, maxHealth = 20.0F;
        float stamina = 100.0F, maxStamina = 100.0F;

        if (statMap != null) {
            EntityStatValue healthStat = statMap.get(DefaultEntityStatTypes.getHealth());
            EntityStatValue staminaStat = statMap.get(DefaultEntityStatTypes.getStamina());
            if (healthStat != null) {
                health = healthStat.get();
                maxHealth = healthStat.getMax();
            }
            if (staminaStat != null) {
                stamina = staminaStat.get();
                maxStamina = staminaStat.getMax();
            }
        }
        if (movComp != null) {
            MovementStates states = movComp.getMovementStates();
            onGround = states.onGround;
            walking = states.walking;
            running = states.running;
            inFluid = states.inFluid;
            sprinting = states.sprinting;
            crouching = states.crouching;
            idle = states.idle;
            falling = states.falling;
            jumping = states.jumping;
            climbing = states.climbing;
        }

        InventorySnapshot inventory = player != null
                ? InventorySnapshot.capture(player)
                : InventorySnapshot.empty();
        recording.maybeSample(
                worldTick,
                position,
                rotation,
                headRot,
                onGround,
                walking,
                running,
                inFluid,
                sprinting,
                crouching,
                idle,
                falling,
                health,
                maxHealth,
                stamina,
                maxStamina,
                jumping,
                climbing,
                inventory
        );
    }
}
