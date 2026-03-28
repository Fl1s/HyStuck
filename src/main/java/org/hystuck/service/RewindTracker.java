package org.hystuck.service;

public final class RewindTracker {

    private static int activeRewinds = 0;

    private RewindTracker() {
    }

    public static void increment() {
        activeRewinds++;
    }

    public static void decrement() {
        activeRewinds = Math.max(0, activeRewinds - 1);
    }

    public static boolean allComplete() {
        return activeRewinds == 0;
    }

    public static void reset() {
        activeRewinds = 0;
    }
}