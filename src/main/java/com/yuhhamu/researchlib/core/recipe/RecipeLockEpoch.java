package com.yuhhamu.researchlib.core.recipe;

public final class RecipeLockEpoch {

    private static volatile int value;

    public static int get() {
        return value;
    }

    public static void bump() {
        value++;
    }

    private RecipeLockEpoch() {
    }
}
