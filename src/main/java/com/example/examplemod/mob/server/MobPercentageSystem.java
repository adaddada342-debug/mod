package com.example.examplemod.mob.server;

import com.example.examplemod.Determinant;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.server.audio.MobAudioSyncController;
import com.example.examplemod.mob.server.transform.MobTransformationController;
import net.minecraft.server.level.ServerPlayer;

public final class MobPercentageSystem {

    public static final int MIN_PERCENT = 0;
    public static final int MAX_PERCENT = 100;

    private MobPercentageSystem() {}

    public static void setPercent(ServerPlayer player, int value) {
        int clamped = clampPercent(value);
        MobPowerMode mode = clamped >= MAX_PERCENT ? MobPowerMode.HUNDRED : MobPowerMode.NORMAL;
        apply(player, true, clamped, mode);
    }

    public static void addPercent(ServerPlayer player, int delta) {
        MobStateAccess.get(player).ifPresent(data ->
                setPercent(player, data.getPercent() + delta)
        );
    }

    public static void reset(ServerPlayer player) {
        apply(player, true, MIN_PERCENT, MobPowerMode.NORMAL);
    }

    public static void forceHundred(ServerPlayer player) {
        apply(player, true, MAX_PERCENT, MobPowerMode.HUNDRED);
    }

    public static void enterQuestionMode(ServerPlayer player) {
        apply(player, true, MAX_PERCENT, MobPowerMode.QUESTION);
    }

    public static int getThresholdFloor(int percent, MobPowerMode mode) {
        if (mode == MobPowerMode.QUESTION) {
            return MAX_PERCENT;
        }
        if (percent >= 100) {
            return 100;
        }
        if (percent >= 80) {
            return 80;
        }
        if (percent >= 60) {
            return 60;
        }
        if (percent >= 40) {
            return 40;
        }
        if (percent >= 20) {
            return 20;
        }
        return 0;
    }

    private static void apply(ServerPlayer player, boolean mobActive, int percent, MobPowerMode mode) {
        MobStateAccess.get(player).ifPresent(data -> apply(player, data, mobActive, percent, mode));
    }

    private static void apply(ServerPlayer player, IMobPlayerData data,
                              boolean mobActive, int percent, MobPowerMode mode) {
        int clamped = clampPercent(percent);
        MobPowerMode resolvedMode = mode == MobPowerMode.QUESTION
                ? MobPowerMode.QUESTION
                : (clamped >= MAX_PERCENT ? MobPowerMode.HUNDRED : MobPowerMode.NORMAL);

        boolean changed =
                data.isMobActive() != mobActive
                        || data.getPercent() != clamped
                        || data.getMode() != resolvedMode;

        if (!changed) {
            return;
        }

        boolean oldActive = data.isMobActive();
        int oldThreshold = getThresholdFloor(data.getPercent(), data.getMode());
        MobPowerMode oldMode = data.getMode();
        int oldPercent = data.getPercent();

        data.setMobActive(mobActive);
        data.setPercent(clamped);
        data.setMode(resolvedMode);
        data.markDirty();

        Determinant.LOGGER.info(
                "Mob state changed for {}: active={}, percent {} -> {}, mode {} -> {}",
                player.getScoreboardName(),
                mobActive,
                oldPercent,
                clamped,
                oldMode.getSerializedName(),
                resolvedMode.getSerializedName()
        );

        int newThreshold = getThresholdFloor(clamped, resolvedMode);
        if (oldThreshold != newThreshold || oldMode != resolvedMode) {
            Determinant.LOGGER.info(
                    "Mob threshold crossed for {}: {} -> {} ({})",
                    player.getScoreboardName(),
                    oldThreshold,
                    newThreshold,
                    resolvedMode.getSerializedName()
            );
        }

        MobStateAccess.sync(player);
        MobTransformationController.onStateChanged(
                player,
                oldActive,
                oldPercent,
                oldMode,
                mobActive,
                clamped,
                resolvedMode
        );
        MobAudioSyncController.syncPlayerState(player, data);
    }

    private static int clampPercent(int percent) {
        return Math.max(MIN_PERCENT, Math.min(MAX_PERCENT, percent));
    }
}