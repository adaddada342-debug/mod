package com.example.examplemod.mob.capability;

public enum MobPowerMode {
    NORMAL("normal"),
    HUNDRED("hundred"),
    QUESTION("question");

    private final String serializedName;

    MobPowerMode(String serializedName) {
        this.serializedName = serializedName;
    }

    public String getSerializedName() {
        return serializedName;
    }

    public static MobPowerMode byName(String name) {
        for (MobPowerMode mode : values()) {
            if (mode.serializedName.equals(name)) {
                return mode;
            }
        }
        return NORMAL;
    }
}
