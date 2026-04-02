package org.hystuck.util;

import com.hypixel.hytale.math.vector.Vector3d;

import javax.annotation.Nonnull;

/**
 * Cheap spatial predicates (squared distance) for per-tick nearby lists.
 */
public final class SpatialQueries {

    private SpatialQueries() {
    }

    /**
     * Squared Euclidean distance between two positions (no {@code sqrt}).
     *
     * @param a first position (player)
     * @param b second position (radius)
     * @return squared distance in world units
     */
    public static float distanceSq(@Nonnull Vector3d a, @Nonnull Vector3d b) {
        float dx = (float) (a.getX() - b.getX());
        float dy = (float) (a.getY() - b.getY());
        float dz = (float) (a.getZ() - b.getZ());
        return dx * dx + dy * dy + dz * dz;
    }

    /**
     * True when squared distance does not exceed the given threshold.
     *
     * @param a        center or first point
     * @param b        second point
     * @param radiusSq squared radius threshold (same units as {@link #distanceSq})
     * @return {@code true} if {@code distanceSq(a, b) <= radiusSq}
     */
    public static boolean withinRadiusSq(@Nonnull Vector3d a, @Nonnull Vector3d b, float radiusSq) {
        return distanceSq(a, b) <= radiusSq;
    }
}
