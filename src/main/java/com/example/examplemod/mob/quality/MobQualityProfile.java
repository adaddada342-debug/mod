package com.example.examplemod.mob.quality;

import net.minecraft.util.Mth;

public record MobQualityProfile(
        double debrisScale,
        double orbitScale,
        double macroMassScale,
        double macroRenderDetail,
        double questionCadenceScale,
        double particleScale,
        double overlayScale
) {

    public int scaleCount(int baseValue, int minimum, int maximum) {
        return Mth.clamp((int) Math.round(baseValue * debrisScale), minimum, maximum);
    }

    public int scaleOrbitCount(int baseValue, int minimum, int maximum) {
        return Mth.clamp((int) Math.round(baseValue * orbitScale), minimum, maximum);
    }

    public int scaleMacroMass(int baseValue, int minimum, int maximum) {
        return Mth.clamp((int) Math.round(baseValue * macroMassScale), minimum, maximum);
    }

    public int scaleRenderCells(int baseValue, int minimum, int maximum) {
        return Mth.clamp((int) Math.round(baseValue * macroRenderDetail), minimum, maximum);
    }

    public long scaleCadence(long baseValue, long minimum) {
        return Math.max(minimum, Math.round(baseValue * questionCadenceScale));
    }

    public int scaleParticles(int baseValue, int minimum, int maximum) {
        return Mth.clamp((int) Math.round(baseValue * particleScale), minimum, maximum);
    }

    public float scaleOverlay(float value) {
        return Mth.clamp((float) (value * overlayScale), 0.0F, 1.45F);
    }
}