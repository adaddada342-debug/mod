package com.example.examplemod.mob.server;

import com.example.examplemod.Determinant;
import com.example.examplemod.mob.ability.MobAbilityType;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobPowerMode;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MobSurvivalProgressionService {

    private static final double DAMAGE_GAIN_PER_POINT = 0.60D;
    private static final float LARGE_HIT_THRESHOLD = 6.0F;
    private static final int LARGE_HIT_BONUS = 2;
    private static final int EXPLOSION_BONUS = 2;
    private static final int NEAR_DEATH_BONUS = 5;
    private static final int HOSTILE_SCAN_RADIUS = 14;
    private static final int HOSTILE_SCAN_VERTICAL = 6;
    private static final int HOSTILE_PULSE_TICKS = 30;
    private static final int CALM_DECAY_DELAY_TICKS = 20 * 6;
    private static final int CALM_DECAY_TICKS = 20 * 3;
    private static final int HUNDRED_HOLD_TICKS = 20 * 10;

    private static final Map<UUID, RuntimeState> RUNTIME = new HashMap<>();

    private MobSurvivalProgressionService() {}

    public static void tick(ServerPlayer player, IMobPlayerData data) {
        RuntimeState runtime = RUNTIME.computeIfAbsent(player.getUUID(), ignored -> new RuntimeState());
        long gameTime = player.level().getGameTime();

        if (runtime.lastMode != data.getMode()) {
            if (data.getMode() == MobPowerMode.HUNDRED) {
                runtime.hundredEnteredGameTime = gameTime;
                runtime.lastStressGameTime = gameTime;
            } else if (data.getMode() == MobPowerMode.QUESTION) {
                runtime.lastStressGameTime = gameTime;
            }
            runtime.lastMode = data.getMode();
        }

        if (gameTime >= runtime.nextThreatPulseGameTime) {
            runtime.nextThreatPulseGameTime = gameTime + HOSTILE_PULSE_TICKS;
            applyHostilePressure(player, data, runtime, gameTime);
        }

        if (shouldDecay(data, runtime, gameTime)) {
            MobPercentageSystem.addPercent(player, -1);
            runtime.nextDecayGameTime = gameTime + CALM_DECAY_TICKS;
        }

        if (data.getPercent() <= 0 && !data.isMobActive() && runtime.isIdle(gameTime)) {
            RUNTIME.remove(player.getUUID());
        }
    }

    public static void onAbilityUsed(ServerPlayer player, IMobPlayerData data, MobAbilityType abilityType) {
        int gain = switch (abilityType) {
            case TELEKINETIC_GRAB, PSYCHIC_CRUSH, REPULSION_WAVE -> 1;
            case TERRAIN_UPLIFT, PSYCHIC_BARRAGE -> 2;
            case PSYCHIC_IMPLOSION -> 3;
        };
        awardPercent(player, gain, "ability:" + abilityType.name().toLowerCase());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide) {
            return;
        }
        if (player.isCreative() || player.isSpectator()) {
            return;
        }

        float damage = event.getAmount();
        if (damage <= 0.25F) {
            return;
        }

        int gain = Mth.clamp(1 + Mth.floor((float) (damage * DAMAGE_GAIN_PER_POINT)), 1, 10);
        if (damage >= LARGE_HIT_THRESHOLD) {
            gain += LARGE_HIT_BONUS;
        }
        if (event.getSource().is(DamageTypeTags.IS_EXPLOSION)) {
            gain += EXPLOSION_BONUS;
        }

        float remainingHealth = player.getHealth() - damage;
        float nearDeathThreshold = Math.max(4.0F, player.getMaxHealth() * 0.25F);
        if (remainingHealth <= nearDeathThreshold) {
            gain += NEAR_DEATH_BONUS;
        }

        awardPercent(player, gain, "damage");
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            RUNTIME.remove(player.getUUID());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            RUNTIME.remove(player.getUUID());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.isCanceled()) {
            return;
        }
        if (event.getEntity() instanceof ServerPlayer player) {
            RUNTIME.remove(player.getUUID());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onServerStopping(ServerStoppingEvent event) {
        RUNTIME.clear();
    }

    private static void applyHostilePressure(ServerPlayer player, IMobPlayerData data, RuntimeState runtime, long gameTime) {
        if (data.getMode() == MobPowerMode.QUESTION) {
            runtime.lastStressGameTime = gameTime;
            runtime.nextDecayGameTime = gameTime + CALM_DECAY_TICKS;
            return;
        }

        double radiusSq = HOSTILE_SCAN_RADIUS * HOSTILE_SCAN_RADIUS;
        AABB box = player.getBoundingBox().inflate(HOSTILE_SCAN_RADIUS, HOSTILE_SCAN_VERTICAL, HOSTILE_SCAN_RADIUS);
        int hostileCount = 0;
        double closestDistanceSq = Double.MAX_VALUE;

        for (Monster monster : player.serverLevel().getEntitiesOfClass(Monster.class, box, Monster::isAlive)) {
            double distanceSq = player.distanceToSqr(monster);
            if (distanceSq > radiusSq) {
                continue;
            }
            hostileCount++;
            closestDistanceSq = Math.min(closestDistanceSq, distanceSq);
            if (hostileCount >= 8) {
                break;
            }
        }

        if (hostileCount <= 0) {
            return;
        }

        int gain = 1;
        if (hostileCount >= 3) {
            gain++;
        }
        if (hostileCount >= 6) {
            gain++;
        }
        if (closestDistanceSq <= 25.0D) {
            gain++;
        }
        if (player.getHealth() <= player.getMaxHealth() * 0.35F) {
            gain++;
        }

        awardPercent(player, gain, "hostile_pressure");
        runtime.lastStressGameTime = gameTime;
        runtime.nextDecayGameTime = gameTime + CALM_DECAY_TICKS;
    }

    private static boolean shouldDecay(IMobPlayerData data, RuntimeState runtime, long gameTime) {
        if (!data.isMobActive()) {
            return false;
        }
        if (data.getPercent() <= 0) {
            return false;
        }
        if (data.getMode() == MobPowerMode.QUESTION) {
            return false;
        }
        if (data.getMode() == MobPowerMode.HUNDRED && (gameTime - runtime.hundredEnteredGameTime) < HUNDRED_HOLD_TICKS) {
            return false;
        }
        if ((gameTime - runtime.lastStressGameTime) < CALM_DECAY_DELAY_TICKS) {
            return false;
        }
        return gameTime >= runtime.nextDecayGameTime;
    }

    private static void awardPercent(ServerPlayer player, int amount, String reason) {
        if (amount <= 0) {
            return;
        }

        MobPercentageSystem.addPercent(player, amount);
        RuntimeState runtime = RUNTIME.computeIfAbsent(player.getUUID(), ignored -> new RuntimeState());
        long gameTime = player.level().getGameTime();
        runtime.lastStressGameTime = gameTime;
        runtime.nextDecayGameTime = gameTime + CALM_DECAY_TICKS;
        Determinant.LOGGER.debug("Mob percent +{} for {} ({})", amount, player.getScoreboardName(), reason);
    }

    private static final class RuntimeState {
        private MobPowerMode lastMode = MobPowerMode.NORMAL;
        private long lastStressGameTime;
        private long nextThreatPulseGameTime;
        private long nextDecayGameTime;
        private long hundredEnteredGameTime;

        private boolean isIdle(long gameTime) {
            return (gameTime - lastStressGameTime) > (CALM_DECAY_DELAY_TICKS * 2L);
        }
    }
}