package com.example.examplemod.common.chara.presence;

/**
 * LOVE band classifier. Bands shape tone (max words / disabled angles) and
 * raise the gate threshold so higher LOVE speaks less, not more.
 */
public enum CharaLoveBand {
    RESIDUAL(12, 1.00f, 0),
    OBSERVING(10, 1.00f, 0),
    DETACHED(8, 1.10f, 30),
    ABSOLUTE(5, 1.25f, 60);

    public final int maxWords;
    public final float gateThresholdMult;
    public final int reflectionShrinkMs;

    CharaLoveBand(int maxWords, float gateThresholdMult, int reflectionShrinkMs) {
        this.maxWords = maxWords;
        this.gateThresholdMult = gateThresholdMult;
        this.reflectionShrinkMs = reflectionShrinkMs;
    }

    public static CharaLoveBand of(int love) {
        if (love <= 3) return RESIDUAL;
        if (love <= 9) return OBSERVING;
        if (love <= 15) return DETACHED;
        return ABSOLUTE;
    }

    public boolean disablesObservationAndMemoryAngles() {
        return this == ABSOLUTE;
    }
}
