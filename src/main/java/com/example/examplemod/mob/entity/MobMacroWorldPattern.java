package com.example.examplemod.mob.entity;

public enum MobMacroWorldPattern {
    ORBIT,
    HELIX_LEFT,
    HELIX_RIGHT,
    CALAMITY;

    public int getId() {
        return ordinal();
    }

    public static MobMacroWorldPattern byId(int id) {
        MobMacroWorldPattern[] values = values();
        if (id < 0 || id >= values.length) {
            return ORBIT;
        }
        return values[id];
    }
}