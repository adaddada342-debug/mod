package com.example.examplemod.mob.server;

import com.example.examplemod.Determinant;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.server.transform.MobQuestionPhase;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MobExtractionPressureService {

    private static final Map<UUID, State> STATES = new HashMap<>();

    private MobExtractionPressureService() {}

    public static void tick(ServerPlayer player, IMobPlayerData data, MobQuestionPhase phase) {
        if (!data.isMobActive()) {
            cleanupForOwner(player);
            return;
        }

        State state = STATES.computeIfAbsent(player.getUUID(), ignored -> new State());
        recover(player, data, phase, state);
        double capacity = MobPsychicTuning.getExtractionBudgetCapacity(data);
        if (state.availablePressure > capacity) {
            state.availablePressure = capacity;
        }
    }

    public static boolean tryConsume(ServerPlayer player, IMobPlayerData data, MobQuestionPhase phase, double cost) {
        if (cost <= 0.0D) {
            return true;
        }

        State state = STATES.computeIfAbsent(player.getUUID(), ignored -> new State());
        recover(player, data, phase, state);
        if (state.availablePressure + 0.0001D < cost) {
            return false;
        }

        state.availablePressure = Math.max(0.0D, state.availablePressure - cost);
        return true;
    }

    public static double getAvailabilityRatio(ServerPlayer player, IMobPlayerData data, MobQuestionPhase phase) {
        State state = STATES.computeIfAbsent(player.getUUID(), ignored -> new State());
        recover(player, data, phase, state);
        double capacity = Math.max(1.0D, MobPsychicTuning.getExtractionBudgetCapacity(data));
        return Math.max(0.0D, Math.min(1.0D, state.availablePressure / capacity));
    }

    public static void cleanupForOwner(ServerPlayer player) {
        cleanupForOwner(player.getUUID());
    }

    public static void cleanupForOwner(UUID ownerUuid) {
        STATES.remove(ownerUuid);
    }

    public static void clearAll() {
        STATES.clear();
    }

    private static void recover(ServerPlayer player, IMobPlayerData data, MobQuestionPhase phase, State state) {
        long gameTime = player.level().getGameTime();
        double capacity = MobPsychicTuning.getExtractionBudgetCapacity(data);
        if (!state.initialized) {
            state.initialized = true;
            state.lastGameTime = gameTime;
            state.availablePressure = capacity;
            return;
        }

        if (gameTime <= state.lastGameTime) {
            return;
        }

        long elapsed = gameTime - state.lastGameTime;
        state.lastGameTime = gameTime;
        double recoveryPerTick = MobPsychicTuning.getExtractionBudgetRecoveryPerTick(data, phase);
        state.availablePressure = Math.min(capacity, state.availablePressure + (recoveryPerTick * elapsed));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cleanupForOwner(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cleanupForOwner(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.isCanceled()) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer player) {
            cleanupForOwner(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onServerStopping(ServerStoppingEvent event) {
        if (!STATES.isEmpty()) {
            Determinant.LOGGER.debug("Clearing {} Mob extraction pressure states", STATES.size());
        }
        clearAll();
    }

    private static final class State {
        private boolean initialized;
        private long lastGameTime;
        private double availablePressure;
    }
}