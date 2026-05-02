package com.example.examplemod.mob.ability;

public enum MobAbilityType {
    TELEKINETIC_GRAB("Telekinetic Grab", 20, "Press G to seize targets ahead. Press G again to throw, or look down to slam."),
    PSYCHIC_CRUSH("Psychic Crush", 20, "Press G near seized or close targets to compress them with psychic pressure."),
    TERRAIN_UPLIFT("Macro Telekinesis", 0, "Hold G to charge a larger lift. Release to tear terrain free, then press G again to launch it."),
    REPULSION_WAVE("Repulsion Wave", 20, "Press G to blast nearby threats and loose debris away from you."),
    PSYCHIC_IMPLOSION("Psychic Implosion", 60, "Press G to collapse nearby space into a temporary gravity knot."),
    PSYCHIC_BARRAGE("Psychic Barrage", 40, "Press G to hammer targets with rapid invisible impacts.");

    private final String displayName;
    private final int requiredPercent;
    private final String actionHint;

    MobAbilityType(String displayName, int requiredPercent, String actionHint) {
        this.displayName = displayName;
        this.requiredPercent = requiredPercent;
        this.actionHint = actionHint;
    }

    public String getDisplayName() {
        return displayName;
    }

    public int getRequiredPercent() {
        return requiredPercent;
    }

    public boolean isUnlockedAt(int percent) {
        return percent >= requiredPercent;
    }

    public String getActionHint() {
        return actionHint;
    }

    public int getId() {
        return ordinal();
    }

    public static MobAbilityType byId(int id) {
        MobAbilityType[] values = values();
        if (id < 0 || id >= values.length) {
            return TERRAIN_UPLIFT;
        }
        return values[id];
    }

    public MobAbilityType next() {
        MobAbilityType[] values = values();
        return values[(ordinal() + 1) % values.length];
    }
}
