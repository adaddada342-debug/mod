package com.example.examplemod.mob.ability;

public enum MobAbilityType {
    TELEKINETIC_GRAB("Telekinetic Grab"),
    PSYCHIC_CRUSH("Psychic Crush"),
    TERRAIN_UPLIFT("Macro Telekinesis"),
    REPULSION_WAVE("Repulsion Wave"),
    PSYCHIC_IMPLOSION("Psychic Implosion"),
    PSYCHIC_BARRAGE("Psychic Barrage");

    private final String displayName;

    MobAbilityType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public int getId() {
        return ordinal();
    }

    public static MobAbilityType byId(int id) {
        MobAbilityType[] values = values();
        if (id < 0 || id >= values.length) {
            return TELEKINETIC_GRAB;
        }
        return values[id];
    }

    public MobAbilityType next() {
        MobAbilityType[] values = values();
        return values[(ordinal() + 1) % values.length];
    }
}
