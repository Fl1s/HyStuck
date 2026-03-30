package org.hystuck.util;

import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes;
import com.hypixel.hytale.server.core.universe.world.World;

import javax.annotation.Nonnull;

/**
 * Applies small health/stamina deltas to an {@link EntityStatMap}, skipping negligible changes.
 */
public final class EntityStatUtil {

    private static final float EPS = 0.01F;

    private EntityStatUtil() {
    }

    /**
     * Nudges health and stamina toward the given targets; skips updates when the delta magnitude is below
     * an internal epsilon.
     *
     * @param statMap entity stats to mutate
     * @param targetHealth desired health value
     * @param targetStamina desired stamina value
     */
    public static void applyHealthStaminaDelta(@Nonnull EntityStatMap statMap, float targetHealth, float targetStamina) {
        int healthIndex = DefaultEntityStatTypes.getHealth();
        if (statMap.get(healthIndex) != null) {
            float diff = targetHealth - statMap.get(healthIndex).get();
            if (Math.abs(diff) > EPS) {
                statMap.addStatValue(healthIndex, diff);
            }
        }
        int staminaIndex = DefaultEntityStatTypes.getStamina();
        if (statMap.get(staminaIndex) != null) {
            float diff = targetStamina - statMap.get(staminaIndex).get();
            if (Math.abs(diff) > EPS) {
                statMap.addStatValue(staminaIndex, diff);
            }
        }
    }

    /**
     * Sets current health and stamina to exact values (e.g. clone spawn aligned with first playback frame).
     */
    public static void setHealthStaminaAbsolute(@Nonnull EntityStatMap statMap, float health, float stamina) {
        int healthIndex = DefaultEntityStatTypes.getHealth();
        if (statMap.get(healthIndex) != null) {
            statMap.setStatValue(healthIndex, health);
        }
        int staminaIndex = DefaultEntityStatTypes.getStamina();
        if (statMap.get(staminaIndex) != null) {
            statMap.setStatValue(staminaIndex, stamina);
        }
    }
}
