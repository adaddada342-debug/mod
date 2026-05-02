package com.example.examplemod.mob.quality;

public enum MobQualityPreset {
    LOW_DEVICE("low_device", new MobQualityProfile(0.55D, 0.55D, 0.65D, 0.70D, 1.35D, 0.60D, 0.82D, 0.65D, 0.85D, 0.72D)),
    MEDIUM("medium", new MobQualityProfile(1.0D, 1.0D, 1.0D, 1.0D, 1.0D, 1.0D, 1.0D, 1.0D, 1.0D, 1.0D)),
    HIGH_END("high_end", new MobQualityProfile(1.28D, 1.20D, 1.20D, 1.20D, 0.85D, 1.20D, 1.12D, 1.18D, 1.08D, 1.12D)),
    FULL_MOB_PSYCHO_PACKAGE("full_mob_psycho_package", new MobQualityProfile(1.55D, 1.42D, 1.38D, 1.42D, 0.72D, 1.45D, 1.22D, 1.38D, 1.18D, 1.28D));

    private final String serializedName;
    private final MobQualityProfile profile;

    MobQualityPreset(String serializedName, MobQualityProfile profile) {
        this.serializedName = serializedName;
        this.profile = profile;
    }

    public String getSerializedName() {
        return serializedName;
    }

    public MobQualityProfile profile() {
        return profile;
    }

    public static MobQualityPreset byName(String name) {
        for (MobQualityPreset preset : values()) {
            if (preset.serializedName.equals(name)) {
                return preset;
            }
        }
        return MEDIUM;
    }
}