package com.example.examplemod.mob.server.audio;

import com.example.examplemod.mob.audio.MobAudioCue;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.server.debris.MobDebrisController;
import com.example.examplemod.mob.server.macro.MobMacroChunkController;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.server.level.ServerPlayer;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class MobAudioSyncController {

    private static final Map<UUID, AudioState> AUDIO_STATES = new HashMap<>();

    private MobAudioSyncController() {}

    public static void tick(ServerPlayer player, IMobPlayerData data) {
        AudioState state = AUDIO_STATES.computeIfAbsent(player.getUUID(), ignored -> new AudioState());
        boolean questionActive = data.isMobActive() && data.getMode() == MobPowerMode.QUESTION;
        boolean debrisActive = data.isMobActive()
                && (MobDebrisController.getOwnedOrbitingDebrisCount(player) > 0
                || MobMacroChunkController.getAutonomousChunkCount(player) > 0);

        setLoop(player, state, MobAudioCue.QUESTION_PRIMARY_LOOP, questionActive);
        setLoop(player, state, MobAudioCue.QUESTION_REALITY_BEND_LOOP, questionActive);
        setLoop(player, state, MobAudioCue.PERCEPTUAL_DAMPEN_LOOP, questionActive);
        setLoop(player, state, MobAudioCue.DEBRIS_ORBIT_LOOP, debrisActive);

        if (!questionActive && !debrisActive && state.loops.isEmpty()) {
            AUDIO_STATES.remove(player.getUUID());
        }
    }

    public static void syncPlayerState(ServerPlayer player, IMobPlayerData data) {
        tick(player, data);
    }

    public static void cleanupForOwner(ServerPlayer player) {
        AudioState state = AUDIO_STATES.remove(player.getUUID());
        if (state == null) {
            return;
        }

        for (MobAudioCue cue : state.loops.keySet()) {
            ModNetworking.sendMobAudioCue(player, cue, false);
        }
        state.loops.clear();
    }

    public static void clearRuntime() {
        AUDIO_STATES.clear();
    }

    public static void playCue(ServerPlayer player, MobAudioCue cue) {
        ModNetworking.sendMobAudioCue(player, cue, true);
    }

    private static void setLoop(ServerPlayer player, AudioState state, MobAudioCue cue, boolean active) {
        boolean current = state.loops.getOrDefault(cue, false);
        if (current == active) {
            return;
        }

        if (active) {
            state.loops.put(cue, true);
        } else {
            state.loops.remove(cue);
        }
        ModNetworking.sendMobAudioCue(player, cue, active);
    }

    private static final class AudioState {
        private final EnumMap<MobAudioCue, Boolean> loops = new EnumMap<>(MobAudioCue.class);
    }
}