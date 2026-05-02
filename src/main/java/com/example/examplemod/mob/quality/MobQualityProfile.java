package com.example.examplemod.mob.quality;

import net.minecraft.util.Mth;

public record MobQualityProfile(
        double debrisScale,
        double orbitScale,
        double macroMassScale,
        double macroRenderDetail,
        double questionCadenceScale,
        double particleScale,
        double overlayScale,
        double passiveReactionScale,
        double chargeScale,
        double extractionBudgetScale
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

    public int scalePassiveCount(int baseValue, int minimum, int maximum) {
        return Mth.clamp((int) Math.round(baseValue * passiveReactionScale), minimum, maximum);
    }

    public double scaleCharge(double value) {
        return Math.max(0.40D, value * chargeScale);
    }

    public double scaleBudget(double value) {
        return Math.max(1.0D, value * extractionBudgetScale);
    }

    public float scaleOverlay(float value) {
        return Mth.clamp((float) (value * overlayScale), 0.0F, 1.45F);
    }
}