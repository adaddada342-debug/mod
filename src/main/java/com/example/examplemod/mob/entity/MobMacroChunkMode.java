package com.example.examplemod.mob.entity;

public enum MobMacroChunkMode {
    RISE(0),
    SUSPEND(1),
    AIMED(2),
    LAUNCH(3),
    IMPACT(4),
    RELEASE(5);

    private final int id;

    MobMacroChunkMode(int id) {
        this.id = id;
    }

    public int getId() {
        return id;
    }

    public static MobMacroChunkMode byId(int id) {
        for (MobMacroChunkMode mode : values()) {
            if (mode.id == id) {
                return mode;
            }
        }
        return RISE;
    }
}
