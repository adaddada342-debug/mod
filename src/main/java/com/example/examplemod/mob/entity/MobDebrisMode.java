package com.example.examplemod.mob.entity;

public enum MobDebrisMode {
    ORBIT(0),
    SUSPEND(1),
    LAUNCH(2),
    FALL(3);

    private final int id;

    MobDebrisMode(int id) {
        this.id = id;
    }

    public int getId() {
        return id;
    }

    public static MobDebrisMode byId(int id) {
        for (MobDebrisMode mode : values()) {
            if (mode.id == id) {
                return mode;
            }
        }
        return ORBIT;
    }
}
