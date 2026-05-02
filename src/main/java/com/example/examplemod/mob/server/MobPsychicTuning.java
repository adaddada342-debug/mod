package com.example.examplemod.mob.server;

import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.server.transform.MobQuestionPhase;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class MobPsychicTuning {

    public static final double QUESTION_TERRAIN_PROTECTED_RADIUS = 6.5D;
    public static final double QUESTION_TERRAIN_PROTECTED_RADIUS_SQ = QUESTION_TERRAIN_PROTECTED_RADIUS * QUESTION_TERRAIN_PROTECTED_RADIUS;

    public static final int MAX_TERRAIN_CHARGE_TICKS = 60;
    public static final int MEDIUM_CHARGE_TICKS = 12;
    public static final int HEAVY_CHARGE_TICKS = 26;
    public static final int CATASTROPHIC_CHARGE_TICKS = 42;

    private MobPsychicTuning() {}

    public static FieldZones getFieldZones(IMobPlayerData data) {
        double outerRadius = MobPsychicFieldService.getFieldRadius(data);
        double innerRadius = Math.max(
                data.getMode() == MobPowerMode.QUESTION ? QUESTION_TERRAIN_PROTECTED_RADIUS : 3.75D,
                outerRadius * (data.getMode() == MobPowerMode.QUESTION ? 0.24D : 0.18D)
        );
        double extractionInnerRadius = Math.min(outerRadius - 2.5D, innerRadius + Math.max(1.75D, outerRadius * 0.12D));
        double extractionOuterRadius = Math.max(
                extractionInnerRadius + 1.5D,
                Math.min(outerRadius - 1.0D, outerRadius * (data.getMode() == MobPowerMode.QUESTION ? 0.74D : 0.68D))
        );
        return new FieldZones(innerRadius, extractionInnerRadius, extractionOuterRadius, outerRadius);
    }

    public static boolean isInsideProtectedZone(IMobPlayerData data, Vec3 ownerCenter, Vec3 sampleCenter) {
        return horizontalDistanceSq(ownerCenter, sampleCenter) < Mth.square((float) getFieldZones(data).innerRadius());
    }

    public static double getExtractionSuitability(IMobPlayerData data, Vec3 ownerCenter, Vec3 sampleCenter) {
        FieldZones zones = getFieldZones(data);
        double distance = Math.sqrt(horizontalDistanceSq(ownerCenter, sampleCenter));
        if (distance < zones.innerRadius() || distance > zones.outerRadius()) {
            return 0.0D;
        }

        if (distance <= zones.extractionInnerRadius()) {
            double progress = (distance - zones.innerRadius()) / Math.max(0.001D, zones.extractionInnerRadius() - zones.innerRadius());
            return 0.25D + (progress * 0.45D);
        }

        if (distance <= zones.extractionOuterRadius()) {
            double center = (zones.extractionInnerRadius() + zones.extractionOuterRadius()) * 0.5D;
            double halfWidth = Math.max(0.001D, (zones.extractionOuterRadius() - zones.extractionInnerRadius()) * 0.5D);
            double band = 1.0D - Math.abs(distance - center) / halfWidth;
            return 0.80D + (band * 0.20D);
        }

        double outerProgress = (distance - zones.extractionOuterRadius()) / Math.max(0.001D, zones.outerRadius() - zones.extractionOuterRadius());
        return 0.45D - (outerProgress * 0.25D);
    }

    public static int clampChargeTicks(int chargeTicks) {
        return Mth.clamp(chargeTicks, 0, MAX_TERRAIN_CHARGE_TICKS);
    }

    public static int getChargeStage(int chargeTicks) {
        int clamped = clampChargeTicks(chargeTicks);
        if (clamped >= CATASTROPHIC_CHARGE_TICKS) {
            return 3;
        }
        if (clamped >= HEAVY_CHARGE_TICKS) {
            return 2;
        }
        if (clamped >= MEDIUM_CHARGE_TICKS) {
            return 1;
        }
        return 0;
    }

    public static double getChargeFactor(IMobPlayerData data, int chargeTicks) {
        double normalized = clampChargeTicks(chargeTicks) / (double) MAX_TERRAIN_CHARGE_TICKS;
        double curved = Math.pow(normalized, 1.35D);
        return Mth.clamp(data.getQualityPreset().profile().scaleCharge(curved), 0.0D, 1.30D);
    }

    public static long getQuestionPhaseDuration(IMobPlayerData data, MobQuestionPhase phase) {
        long base = switch (phase) {
            case PRESSURE -> 96L;
            case EXTRACTION_SURGE -> 140L;
            case CATASTROPHIC_CONTROL -> 132L;
            case AFTERMATH -> 88L;
        };
        long minimum = switch (phase) {
            case PRESSURE -> 60L;
            case EXTRACTION_SURGE -> 96L;
            case CATASTROPHIC_CONTROL -> 84L;
            case AFTERMATH -> 52L;
        };
        return data.getQualityPreset().profile().scaleCadence(base, minimum);
    }

    public static double getExtractionBudgetCapacity(IMobPlayerData data) {
        double base = switch (data.getMode()) {
            case QUESTION -> 620.0D;
            case HUNDRED -> 340.0D;
            case NORMAL -> 52.0D + (data.getPercent() * 0.40D);
        };
        return data.getQualityPreset().profile().scaleBudget(base);
    }

    public static double getExtractionBudgetRecoveryPerTick(IMobPlayerData data, MobQuestionPhase phase) {
        double base = switch (data.getMode()) {
            case QUESTION -> switch (phase) {
                case PRESSURE -> 4.20D;
                case EXTRACTION_SURGE -> 3.20D;
                case CATASTROPHIC_CONTROL -> 2.20D;
                case AFTERMATH -> 5.10D;
            };
            case HUNDRED -> 3.60D;
            case NORMAL -> data.getPercent() >= 80 ? 0.88D : data.getPercent() >= 60 ? 0.72D : 0.58D;
        };
        return Math.max(0.10D, data.getQualityPreset().profile().scaleBudget(base));
    }

    public static double getDebrisExtractionCost(IMobPlayerData data, int requested, double suitability) {
        double base = 4.0D + (requested * 3.25D);
        double zoneMultiplier = 0.85D + (Math.max(0.0D, suitability) * 0.55D);
        return data.getQualityPreset().profile().scaleBudget(base * zoneMultiplier);
    }

    public static double getMacroExtractionCost(IMobPlayerData data,
                                                boolean autonomous,
                                                int sampledBlocks,
                                                int chargeTicks,
                                                double suitability) {
        double massFactor = Math.cbrt(Math.max(1, sampledBlocks));
        double chargeFactor = getChargeFactor(data, chargeTicks);
        double base = 16.0D + (massFactor * 5.2D) + (chargeFactor * 14.0D) + (autonomous ? 8.0D : 0.0D);
        double zoneMultiplier = 0.90D + (Math.max(0.0D, suitability) * 0.65D);
        return data.getQualityPreset().profile().scaleBudget(base * zoneMultiplier);
    }

    private static double horizontalDistanceSq(Vec3 first, Vec3 second) {
        double dx = first.x - second.x;
        double dz = first.z - second.z;
        return (dx * dx) + (dz * dz);
    }

    public record FieldZones(double innerRadius,
                             double extractionInnerRadius,
                             double extractionOuterRadius,
                             double outerRadius) {

        public double bandCenter() {
            return (extractionInnerRadius + extractionOuterRadius) * 0.5D;
        }
    }
}