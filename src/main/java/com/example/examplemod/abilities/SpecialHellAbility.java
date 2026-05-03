package com.example.examplemod.abilities;

import com.example.examplemod.common.character.PlayerCharacterState;
import com.example.examplemod.common.chara.CharaDialogueHandler;
import com.example.examplemod.common.chara.CharaDialogueTrigger;
import com.example.examplemod.common.chara.CharaExplosionService;
import com.example.examplemod.entity.SpecialHellZoneEntity;
import com.example.examplemod.integration.CmdCamUtil;
import com.example.examplemod.network.ModNetworking;
import com.example.examplemod.registry.ModEntities;
import com.example.examplemod.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

import static com.example.examplemod.abilities.AbilityStateKeys.*;

public class SpecialHellAbility {

    private static final int STEP_STAB            = 0;
    private static final int STEP_FADE_IN         = 1;
    private static final int STEP_VOICELINE       = 2;
    private static final int STEP_CINEMATIC_HOLD  = 3;
    private static final int STEP_TELEPORT_OUT    = 4;
    private static final int STEP_ERUPT_DELAY     = 5;
    private static final int STEP_ERUPT           = 6;
    private static final int STEP_FADE_OUT        = 7;
    private static final int STEP_CLEANUP         = 8;

    private static final int FADE_IN_TICKS = 12;
    private static final int FADE_OUT_TICKS = 14;
    private static final int CLEANUP_TICKS = 20;

    // Look lock keys (persistent data)
    private static final String HELL_LOCK_YAW = "det_hell_lock_yaw";
    private static final String HELL_LOCK_ACTIVE = "det_hell_lock_active";

    // One-shot guards (persistent data)
    private static final String HELL_SOUNDS_STARTED = "det_hell_sounds_started";
    private static final String HELL_ERUPT_FIRED = "det_hell_erupt_fired";

    // New: short-lived explosion VFX driver
    private static final String HELL_EXPLOSION_VFX_T = "det_hell_explosion_vfx_t";
    private static final int EXPLOSION_VFX_TICKS = 10; // how many ticks after detonation we keep adding “aftershock” particles

    private static final int CINEMATIC_HOLD_TICKS = 35;
    private static final int AFTER_TELEPORT_DELAY_TICKS = 14;
    private static final int ERUPT_HOLD_TICKS = 2;

    private static final double RADIUS = 8.0;
    private static final float TUBE_MAX_HEIGHT = 26.0f;

    private static final double STAB_RADIUS = 2.2;
    private static final float PINNED_DAMAGE = 20.3f;
    private static final float MIN_DMG = 7.5f;
    private static final float MAX_DMG = 19.6f;

    private static final String VOICE_LINE = "Welcome to my special hell.";
    private static final int TYPE_TICKS_PER_CHAR = 1;

    // camera duration
    private static final int CUTSCENE_MS = 3000;

    public static void start(ServerLevel level, ServerPlayer caster, int lv) {
        if (!PlayerCharacterState.isChara(caster)) return;
        CompoundTag data = caster.getPersistentData();
        if (data.getBoolean(HELL_ACTIVE)) return;

        double cx = caster.getX();
        double cy = caster.getY();
        double cz = caster.getZ();

        data.putBoolean(HELL_ACTIVE, true);
        data.putInt(HELL_STEP, STEP_STAB);
        data.putInt(HELL_T, 0);

        data.putLong(HELL_END_TICK, level.getGameTime() + 20L * 12);

        data.putDouble(HELL_CX, cx);
        data.putDouble(HELL_CY, cy);
        data.putDouble(HELL_CZ, cz);

        data.putBoolean(HELL_PINNED_HIT, false);
        data.remove(HELL_PINNED_UUID);

        // reset one-shot guards
        data.putBoolean(HELL_SOUNDS_STARTED, false);
        data.putBoolean(HELL_ERUPT_FIRED, false);
        data.remove(HELL_EXPLOSION_VFX_T);

        SpecialHellZoneEntity zone = ModEntities.SPECIAL_HELL_ZONE.get().create(level);
        if (zone != null) {
            zone.moveTo(cx, cy, cz, caster.getYRot(), 0.0f);
            zone.setAlpha(0.0f);
            zone.setTubeActive(false);
            zone.setTubeHeight(TUBE_MAX_HEIGHT);
            level.addFreshEntity(zone);
            data.putUUID(HELL_ZONE_UUID, zone.getUUID());
        }

        level.playSound(null, cx, cy, cz, SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.4f, 0.65f);
        level.sendParticles(ParticleTypes.CRIT, cx, cy + 0.1, cz, 25, 0.4, 0.05, 0.4, 0.2);
        CharaDialogueHandler.trySpeak(caster, CharaDialogueTrigger.SPECIAL_HELL_START);

        LivingEntity pinned = findNearestInRadius(level, caster, cx, cy, cz, STAB_RADIUS);
        if (pinned != null) {
            data.putBoolean(HELL_PINNED_HIT, true);
            data.putUUID(HELL_PINNED_UUID, pinned.getUUID());

            int pinDuration = 200;
            pinned.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, pinDuration, 10, false, false));
            pinned.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, pinDuration, 2, false, false));
            pinned.setDeltaMovement(Vec3.ZERO);
        }
    }

    public static void tick(ServerLevel level, ServerPlayer caster) {
        CompoundTag data = caster.getPersistentData();
        if (!data.getBoolean(HELL_ACTIVE)) return;
        if (!PlayerCharacterState.isChara(caster)) {
            forceCleanup(level, caster);
            return;
        }

        applyIFrames(caster);
        caster.setRemainingFireTicks(0);
        caster.fallDistance = 0.0f;
        data.putBoolean(HELL_IMMUNE, true);

        if (level.getGameTime() >= data.getLong(HELL_END_TICK)) {
            stop(level, caster);
            return;
        }

        int step = data.getInt(HELL_STEP);
        int t = data.getInt(HELL_T);

        double cx = data.getDouble(HELL_CX);
        double cy = data.getDouble(HELL_CY);
        double cz = data.getDouble(HELL_CZ);

        Vec3 center = new Vec3(cx, cy, cz);
        SpecialHellZoneEntity zone = getZone(level, data);

        // Drive “aftershock” particles for a few ticks post-detonation without changing ability timing
        if (data.contains(HELL_EXPLOSION_VFX_T)) {
            int vt = data.getInt(HELL_EXPLOSION_VFX_T);
            if (vt <= EXPLOSION_VFX_TICKS) {
                spawnExplosionAftershock(level, center, vt);
                data.putInt(HELL_EXPLOSION_VFX_T, vt + 1);
            } else {
                data.remove(HELL_EXPLOSION_VFX_T);
            }
        }

        switch (step) {

            case STEP_STAB -> {
                data.putInt(HELL_STEP, STEP_FADE_IN);
                data.putInt(HELL_T, 0);
            }

            case STEP_FADE_IN -> {
                keepPinnedStuck(level, data);

                if (zone != null) {
                    float a = (float) t / (float) FADE_IN_TICKS;
                    zone.setAlpha(clamp01(a));
                    zone.setTubeActive(false);
                }

                if (t >= FADE_IN_TICKS) {
                    if (zone != null) zone.setAlpha(1.0f);

                    data.putInt(HELL_STEP, STEP_VOICELINE);
                    data.putInt(HELL_T, 0);

                    // lock view state (server-side model/head)
                    data.putBoolean(HELL_LOCK_ACTIVE, true);
                    data.putFloat(HELL_LOCK_YAW, caster.getYRot());
                    forceLookStraight(caster, data);

                    // START sounds + UI + camera exactly once
                    if (!data.getBoolean(HELL_SOUNDS_STARTED)) {
                        data.putBoolean(HELL_SOUNDS_STARTED, true);

                        level.playSound(
                                null,
                                caster.blockPosition(),
                                ModSounds.SPECIAL_HELL_CHARGE.get(),
                                SoundSource.PLAYERS,
                                1.0f,
                                1.0f
                        );

                        level.playSound(
                                null,
                                caster.blockPosition(),
                                ModSounds.SPECIAL_HELL_AMBIENCE.get(),
                                SoundSource.PLAYERS,
                                0.9f,
                                1.0f
                        );

                        int typeDuration = VOICE_LINE.length() * TYPE_TICKS_PER_CHAR;
                        int barsTicks = typeDuration + CINEMATIC_HOLD_TICKS + 10;
                        ModNetworking.sendCinematicSubtitle(caster, VOICE_LINE, TYPE_TICKS_PER_CHAR, barsTicks);
                        ModNetworking.sendCinematicInputLock(caster, barsTicks);

                        CmdCamUtil.playOrbit(
                                level.getServer(),
                                caster,
                                CUTSCENE_MS,
                                9.0,
                                0.15,
                                92.0,
                                0
                        );
                        ModNetworking.sendCharaSpecialHellFxToTracking(level, center, 68.0f,
                                FADE_IN_TICKS + typeDuration + CINEMATIC_HOLD_TICKS + AFTER_TELEPORT_DELAY_TICKS + ERUPT_HOLD_TICKS + 130,
                                FADE_IN_TICKS + typeDuration + CINEMATIC_HOLD_TICKS + AFTER_TELEPORT_DELAY_TICKS);
                    }

                } else {
                    data.putInt(HELL_T, t + 1);
                }
            }

            case STEP_VOICELINE -> {
                keepPinnedStuck(level, data);

                forceLookStraight(caster, data);

                int typeDuration = VOICE_LINE.length() * TYPE_TICKS_PER_CHAR;
                if (t >= typeDuration) {
                    data.putInt(HELL_STEP, STEP_CINEMATIC_HOLD);
                    data.putInt(HELL_T, 0);
                } else {
                    data.putInt(HELL_T, t + 1);
                }
            }

            case STEP_CINEMATIC_HOLD -> {
                keepPinnedStuck(level, data);
                forceLookStraight(caster, data);

                if (zone != null) {
                    zone.setAlpha(1.0f);
                    zone.setTubeActive(false);
                }

                if (t >= CINEMATIC_HOLD_TICKS) {
                    data.putInt(HELL_STEP, STEP_TELEPORT_OUT);
                    data.putInt(HELL_T, 0);
                } else {
                    data.putInt(HELL_T, t + 1);
                }
            }

            case STEP_TELEPORT_OUT -> {

                CmdCamUtil.stop(level.getServer(), caster);
                data.putBoolean(HELL_LOCK_ACTIVE, false);
                data.remove(HELL_LOCK_YAW);
                ModNetworking.sendCinematicInputLock(caster, 0);

                ModNetworking.sendForceLook(caster, false, 0.0f, 0.0f);

                ModNetworking.sendCinematicSubtitle(caster, "", 1, 0);

                Vec3 look = caster.getLookAngle();
                Vec3 flat = new Vec3(look.x, 0.0, look.z);
                if (flat.lengthSqr() < 1.0E-6) flat = new Vec3(1.0, 0.0, 0.0);
                flat = flat.normalize();

                double teleportDistance = RADIUS + 10.0;
                double targetX = cx + flat.x * teleportDistance;
                double targetZ = cz + flat.z * teleportDistance;

                AbilityUtil.safeTeleportOrDig(level, caster, targetX, targetZ);

                level.playSound(null, caster.getX(), caster.getY(), caster.getZ(),
                        SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0f, 1.0f);

                data.putInt(HELL_STEP, STEP_ERUPT_DELAY);
                data.putInt(HELL_T, 0);
            }

            case STEP_ERUPT_DELAY -> {
                keepPinnedStuck(level, data);

                if (t >= AFTER_TELEPORT_DELAY_TICKS) {
                    data.putInt(HELL_STEP, STEP_ERUPT);
                    data.putInt(HELL_T, 0);
                } else {
                    data.putInt(HELL_T, t + 1);
                }
            }

            case STEP_ERUPT -> {
                keepPinnedStuck(level, data);

                if (zone != null) {
                    zone.setAlpha(1.0f);
                    zone.setTubeActive(true);
                    zone.setTubeHeight(TUBE_MAX_HEIGHT);
                }

                if (!data.getBoolean(HELL_ERUPT_FIRED)) {
                    data.putBoolean(HELL_ERUPT_FIRED, true);

                    stopSoundFor(caster, ModSounds.SPECIAL_HELL_AMBIENCE.get(), SoundSource.PLAYERS);

                    level.playSound(
                            null,
                            caster.blockPosition(),
                            ModSounds.SPECIAL_HELL_EXPLOSION.get(),
                            SoundSource.PLAYERS,
                            1.2f,
                            1.0f
                    );

                    CmdCamUtil.stop(level.getServer(), caster);
                    ModNetworking.sendCinematicInputLock(caster, 0);

                    // Your existing shake/flash system (keep this)
                    ModNetworking.sendImpactFxToTracking(level, center, 3.0f, 14, 2);

                    // Layered explosion VFX is client-managed; server keeps gameplay authoritative.
                    CharaExplosionService.sendSpecialHellVfx(level, center);
                    CharaDialogueHandler.trySpeak(caster, CharaDialogueTrigger.SPECIAL_HELL_ERUPT, true);

                    // Damage + debris
                    doEruptionDamage(level, caster, data, cx, cy, cz);
                }

                if (t >= ERUPT_HOLD_TICKS) {
                    data.putInt(HELL_STEP, STEP_FADE_OUT);
                    data.putInt(HELL_T, 0);
                } else {
                    data.putInt(HELL_T, t + 1);
                }
            }

            case STEP_FADE_OUT -> {
                if (zone != null) {
                    float a = 1.0f - ((float) t / (float) FADE_OUT_TICKS);
                    zone.setAlpha(clamp01(a));
                    zone.setTubeActive(true);
                    zone.setTubeHeight(TUBE_MAX_HEIGHT);

                    if (t >= FADE_OUT_TICKS) {
                        zone.discard();
                        data.remove(HELL_ZONE_UUID);

                        data.putInt(HELL_STEP, STEP_CLEANUP);
                        data.putInt(HELL_T, 0);
                        return;
                    }
                } else {
                    data.putInt(HELL_STEP, STEP_CLEANUP);
                    data.putInt(HELL_T, 0);
                    return;
                }

                data.putInt(HELL_T, t + 1);
            }

            case STEP_CLEANUP -> {
                if ((t & 1) == 0) spawnResidue(level, cx, cy, cz, RADIUS);

                if (t >= CLEANUP_TICKS) stop(level, caster);
                else data.putInt(HELL_T, t + 1);
            }
        }
    }

    private static void forceLookStraight(ServerPlayer caster, CompoundTag data) {
        if (!data.getBoolean(HELL_LOCK_ACTIVE)) return;

        float yaw = data.getFloat(HELL_LOCK_YAW);
        float pitch = 0.0f;

        caster.setYRot(yaw);
        caster.yRotO = yaw;
        caster.setXRot(pitch);
        caster.xRotO = pitch;

        caster.setYHeadRot(yaw);
        caster.yHeadRotO = yaw;
        caster.setYBodyRot(yaw);
        caster.yBodyRotO = yaw;

        if (caster.connection != null) {
            caster.connection.send(new ClientboundMoveEntityPacket.Rot(
                    caster.getId(),
                    rotToByte(yaw),
                    rotToByte(pitch),
                    caster.onGround()
            ));
        }
    }

    public static void forceCleanup(ServerLevel level, ServerPlayer caster) {
        CompoundTag data = caster.getPersistentData();
        boolean hadState = data.getBoolean(HELL_ACTIVE)
                || data.hasUUID(HELL_ZONE_UUID)
                || data.contains(HELL_STEP)
                || data.contains(HELL_END_TICK)
                || data.contains(HELL_CX)
                || data.contains(HELL_CY)
                || data.contains(HELL_CZ)
                || data.contains(HELL_PINNED_UUID)
                || data.getBoolean(HELL_LOCK_ACTIVE)
                || data.getBoolean(HELL_IMMUNE);
        if (!hadState) return;

        UUID zoneId = data.hasUUID(HELL_ZONE_UUID) ? data.getUUID(HELL_ZONE_UUID) : null;
        stop(level, caster);

        if (zoneId != null && level.getServer() != null) {
            for (ServerLevel otherLevel : level.getServer().getAllLevels()) {
                Entity e = otherLevel.getEntity(zoneId);
                if (e instanceof SpecialHellZoneEntity zone && !zone.isRemoved()) {
                    zone.discard();
                }
            }
        }
    }
    private static void stop(ServerLevel level, ServerPlayer caster) {
        CompoundTag data = caster.getPersistentData();

        CmdCamUtil.stop(level.getServer(), caster);

        ModNetworking.sendCinematicSubtitle(caster, "", 1, 0);

        stopSoundFor(caster, ModSounds.SPECIAL_HELL_AMBIENCE.get(), SoundSource.PLAYERS);

        data.putBoolean(HELL_ACTIVE, false);
        data.remove(HELL_STEP);
        data.remove(HELL_T);
        data.remove(HELL_END_TICK);

        data.remove(HELL_LOCK_YAW);
        data.remove(HELL_LOCK_ACTIVE);

        data.remove(HELL_CX);
        data.remove(HELL_CY);
        data.remove(HELL_CZ);

        data.remove(HELL_PINNED_HIT);
        data.remove(HELL_PINNED_UUID);

        data.putBoolean(HELL_IMMUNE, false);
        data.remove(HELL_IMMUNE);

        ModNetworking.sendForceLook(caster, false, 0.0f, 0.0f);

        data.remove(HELL_SOUNDS_STARTED);
        data.remove(HELL_ERUPT_FIRED);
        data.remove(HELL_EXPLOSION_VFX_T);

        SpecialHellZoneEntity zone = getZone(level, data);
        if (zone != null) zone.discard();
        data.remove(HELL_ZONE_UUID);
    }

    // ---------------- VFX: explosion-only ----------------

    /**
     * Immediate burst: flash already handled by ImpactFX packet; this is the “big readable” particle language.
     */
    private static void spawnExplosionBurst(ServerLevel level, Vec3 center, double radius) {
        final double cx = center.x;
        final double cy = center.y;
        final double cz = center.z;

        level.playSound(null, cx, cy, cz, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 3.0f, 0.55f);

        // Core: make it feel like a sudden “pop”
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, cx, cy + 1.0, cz, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.EXPLOSION, cx, cy + 1.0, cz, 2, 0.25, 0.25, 0.25, 0.0);

        // Big smoke body
        level.sendParticles(ParticleTypes.LARGE_SMOKE, cx, cy + 0.6, cz, 35, 0.45, 0.20, 0.45, 0.03);
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, cx, cy + 0.4, cz, 18, 0.85, 0.15, 0.85, 0.01);


        // Embers (red dust)
        DustParticleOptions redDust = new DustParticleOptions(new org.joml.Vector3f(0.92f, 0.10f, 0.10f), 1.25f);
        level.sendParticles(redDust, cx, cy + 0.9, cz, 70, 0.65, 0.35, 0.65, 0.02);

        spawnAirHalo(level, center, radius, 10.0);

        int uSegments = 8; // how many U-shapes around the circle

        for (int i = 0; i < uSegments; i++) {
            double ang = level.random.nextDouble() * Math.PI * 2.0;

            spawnSharpUShock(
                    level,
                    center,
                    RADIUS * 1.4,                 // base radius (outside the hell circle)
                    ang,                          // center angle
                    0.6,                         // angleSpan (radians)
                    2.8,                          // depth (blocks inward dip)
                    4.5,                          // sharpness (higher = sharper U)
                    26,                           // points
                    ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    0.01,                         // speed
                    0.05                          // thickness (compactness)
            );
        }




        // Anime shock: broken rings (smoke)
        spawnBrokenRings(
                level, center,
                radius * 1.15,
                2,
                radius * 0.18,
                5,
                0.45, 1.10,
                22,
                ParticleTypes.CAMPFIRE_COSY_SMOKE,
                0.01
        );

        spawnBrokenRings(
                level, center,
                radius * 1.55,
                2,
                radius * 0.20,
                4,
                0.40, 0.95,
                20,
                ParticleTypes.LARGE_SMOKE,
                0.008
        );

        spawnBrokenRings(
                level, center,
                radius * 1.95,
                1,
                0.0,
                3,
                0.35, 0.75,
                18,
                ParticleTypes.POOF,
                0.01
        );


        // Spokes (streaks) – choose a particle that reads “liney”
        spawnRadialStreaks(level, center, 18, radius * 0.35, radius * 1.15, ParticleTypes.CRIT, 0.04);

        // Optional: a thin “energy” halo
        spawnBrokenRings(level, center, radius * 0.55, 1, 0.0, 5, 0.25, 0.55, 10, redDust, 0.01);
    }


    /**
     * Aftershock: small additions for a few ticks so the explosion has a tail, not a single-frame puff.
     */
    private static void spawnExplosionAftershock(ServerLevel level, Vec3 center, int ageTicks) {
        float k = 1.0f - (ageTicks / (float) EXPLOSION_VFX_TICKS);
        if (k <= 0f) return;

        final double cx = center.x;
        final double cy = center.y;
        final double cz = center.z;

        // Baseline lingering smoke (light; don't drown the shaped effects)
        int baseSmoke = Mth.clamp((int) (14 * k), 3, 14);
        level.sendParticles(ParticleTypes.SMOKE, cx, cy + 0.65, cz, baseSmoke,
                0.55, 0.18, 0.55, 0.0035);

        // Phase A: tick 1-2 -> compact ground tail ring (keeps the explosion "moving")
        if (ageTicks == 1 || ageTicks == 2) {
            double r = (RADIUS * 0.55) + (ageTicks * 0.95);
            spawnBrokenRings(level, center, r, 1, 0.0,
                    5,               // arcs
                    0.30, 0.65,      // arc length: compact
                    14,              // points per arc
                    ParticleTypes.POOF,
                    0.010);
        }

        // Phase B: tick 3 -> first air halo pulse (you already had this idea; keep it)
        if (ageTicks == 3) {
            spawnAirHalo(level, center, RADIUS, 10.0);
        }

        // Phase C: tick 4-6 -> mid-air U-shaped "pressure claws" 10 blocks outside circle
        // This is the main new anime element.
        if (ageTicks == 4 || ageTicks == 5 || ageTicks == 6) {
            // radius outside your hell circle
            double baseR = RADIUS + 10.0 + (ageTicks - 4) * 1.2; // slight expansion over time

            // fewer segments than ground; bigger and clearer
            int uSegments = (ageTicks == 4) ? 6 : (ageTicks == 5 ? 5 : 4);

            for (int i = 0; i < uSegments; i++) {
                double ang = level.random.nextDouble() * Math.PI * 2.0;

                // pick a point on the air ring
                double x = cx + Math.cos(ang) * (baseR + (level.random.nextDouble() * 2.0 - 1.0) * 1.2);
                double z = cz + Math.sin(ang) * (baseR + (level.random.nextDouble() * 2.0 - 1.0) * 1.2);

                // put it in the air (not ground snapped)
                double y = cy + 4.5 + level.random.nextDouble() * 5.0; // ~4.5–9.5 blocks high
                Vec3 airCenter = new Vec3(x, y, z);

                // U-shape facing outward (toward explosion center -> flip by adding PI)
                // This makes them read like pressure "claws" expanding away from the blast.
                double outwardFacing = ang + Math.PI;

                spawnSharpUShock(
                        level,
                        airCenter,
                        2.6 + level.random.nextDouble() * 1.1,   // base radius of the U itself
                        outwardFacing,
                        0.70 + level.random.nextDouble() * 0.25, // angleSpan: compact
                        1.6 + level.random.nextDouble() * 1.2,   // depth: inward dip
                        4.2 + level.random.nextDouble() * 1.6,   // sharpness: "clawed"
                        22,                                      // points
                        ParticleTypes.CAMPFIRE_COSY_SMOKE,
                        0.010,
                        0.06                                     // thickness: tight
                );

                // add 1–2 big puffs so each claw reads at distance
                level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y, z, 2,
                        0.45, 0.25, 0.45, 0.01);
            }
        }

        // Phase D: tick 7-9 -> quieter tail ring + ash drift
        if (ageTicks == 7 || ageTicks == 8 || ageTicks == 9) {
            double r = (RADIUS * 1.10) + (ageTicks * 0.55);
            spawnBrokenRings(level, center, r, 1, 0.0,
                    3,
                    0.30, 0.60,
                    12,
                    ParticleTypes.POOF,
                    0.008);

            int ash = Mth.clamp((int) (10 * k), 2, 10);
            level.sendParticles(ParticleTypes.ASH, cx, cy + 0.35, cz, ash,
                    0.75, 0.12, 0.75, 0.0025);
        }
    }


    private static void spawnAirHalo(ServerLevel level, Vec3 center, double hellRadius, double extraDistance) {
        // "10 blocks away from the hell circle" -> outside the circle edge
        double r = hellRadius + extraDistance;

        // How many big clusters around the ring
        int clusters = 10 + level.random.nextInt(7); // 10–16

        for (int i = 0; i < clusters; i++) {
            double ang = level.random.nextDouble() * Math.PI * 2.0;

            // jitter so it's not a perfect ring
            double rr = r + (level.random.nextDouble() * 2.0 - 1.0) * 1.8;

            double x = center.x + Math.cos(ang) * rr;
            double z = center.z + Math.sin(ang) * rr;

            // Put them in the air; vary height so it reads “3D”
            double y = center.y + 3.5 + level.random.nextDouble() * 5.5; // ~4–9 blocks above

            // Big "anime smoke puffs" cluster
            int bigSmoke = 10 + level.random.nextInt(10); // 10–19
            level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y, z,
                    bigSmoke,
                    0.9, 0.6, 0.9,
                    0.02);

            // Softer trailing smoke to give it body
            int softSmoke = 10 + level.random.nextInt(12);
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, y, z,
                    softSmoke,
                    1.4, 0.9, 1.4,
                    0.01);

            // Optional: a couple "pressure pops" that make the halo feel violent
            if ((i & 1) == 0) {
                level.sendParticles(ParticleTypes.POOF, x, y, z,
                        3,
                        0.6, 0.4, 0.6,
                        0.02);
            }
        }
    }

    private static void spawnSharpUShock(ServerLevel level, Vec3 center,
                                         double baseRadius,
                                         double angleCenter,
                                         double angleSpan,
                                         double depth,
                                         double sharpness,
                                         int points,
                                         net.minecraft.core.particles.ParticleOptions particle,
                                         double speed,
                                         double thickness) {

        final double cx = center.x;
        final double cz = center.z;

        double a0 = angleCenter - angleSpan * 0.5;
        double a1 = angleCenter + angleSpan * 0.5;

        for (int i = 0; i < points; i++) {
            double t = (points <= 1) ? 0.0 : (i / (double) (points - 1));
            double ang = Mth.lerp(t, a0, a1);

            double u = Math.abs(2.0 * t - 1.0);
            double dipFactor = 1.0 - Math.pow(u, sharpness);

            double rr = baseRadius - depth * dipFactor;
            rr += (level.random.nextDouble() * 2.0 - 1.0) * thickness;

            double x = cx + Math.cos(ang) * rr;
            double z = cz + Math.sin(ang) * rr;

            int gx = Mth.floor(x);
            int gz = Mth.floor(z);
            int groundY = level.getHeight(
                    net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    gx, gz
            );

            double y = groundY + 0.18 + level.random.nextDouble() * 0.08;

            double dx = Math.cos(ang) * 0.10;
            double dz = Math.sin(ang) * 0.10;

            level.sendParticles(particle, x, y, z, 1, dx, 0.02, dz, speed);
        }
    }





    private static void spawnBrokenRings(ServerLevel level, Vec3 center, double baseRadius, int rings, double ringSpacing,
                                         int arcsPerRing, double arcLenMinRad, double arcLenMaxRad,
                                         int ptsPerArc, net.minecraft.core.particles.ParticleOptions particle,
                                         double outwardSpeed) {

        for (int ring = 0; ring < rings; ring++) {
            double r = baseRadius + ring * ringSpacing;

            // Each ring is composed of a few arcs with gaps
            for (int a = 0; a < arcsPerRing; a++) {
                double start = level.random.nextDouble() * Math.PI * 2.0;
                double arcLen = Mth.lerp(level.random.nextDouble(), arcLenMinRad, arcLenMaxRad);

                spawnArc(level, center, r, start, start + arcLen, ptsPerArc, particle, outwardSpeed, 0.08);
            }
        }
    }
    private static void spawnArc(ServerLevel level, Vec3 center, double radius, double ang0, double ang1,
                                 int points, net.minecraft.core.particles.ParticleOptions particle,
                                 double speed, double thickness) {

        final double cx = center.x;
        final double cz = center.z;

        for (int i = 0; i < points; i++) {
            double t = (points <= 1) ? 0.0 : (i / (double) (points - 1));
            double ang = Mth.lerp(t, ang0, ang1);

            // ring band thickness
            double rr = radius + (level.random.nextDouble() * 2.0 - 1.0) * thickness;

            double x = cx + Math.cos(ang) * rr;
            double z = cz + Math.sin(ang) * rr;

            // snap to ground height at that x/z (this is the key)
            int gx = Mth.floor(x);
            int gz = Mth.floor(z);
            int groundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, gx, gz);

            double y = groundY + 0.15 + level.random.nextDouble() * 0.10;

            // slight outward bias in offsets so it reads as expanding pressure
            double dx = Math.cos(ang) * 0.08;
            double dz = Math.sin(ang) * 0.08;

            level.sendParticles(particle, x, y, z, 1, dx, 0.02, dz, speed);
        }
    }


    private static void spawnRadialStreaks(ServerLevel level, Vec3 center, int streaks,
                                           double lenMin, double lenMax,
                                           net.minecraft.core.particles.ParticleOptions particle,
                                           double speed) {

        final double cx = center.x;
        final double cy = center.y + 0.8;
        final double cz = center.z;

        for (int s = 0; s < streaks; s++) {
            double ang = level.random.nextDouble() * Math.PI * 2.0;
            double len = Mth.lerp(level.random.nextDouble(), lenMin, lenMax);

            // place a few particles along the streak line
            int pts = 10 + level.random.nextInt(8);
            for (int i = 0; i < pts; i++) {
                double t = i / (double) (pts - 1);
                double r = t * len;

                double x = cx + Math.cos(ang) * r;
                double z = cz + Math.sin(ang) * r;
                double y = cy + (level.random.nextDouble() - 0.5) * 0.25;

                double dx = Math.cos(ang) * 0.08;
                double dz = Math.sin(ang) * 0.08;

                level.sendParticles(particle, x, y, z, 1, dx, 0.01, dz, speed);
            }
        }
    }


    // ---------------- helpers ----------------

    private static void stopSoundFor(ServerPlayer player, SoundEvent sound, SoundSource source) {
        if (player == null || player.connection == null || sound == null) return;
        ResourceLocation id = sound.getLocation();
        player.connection.send(new ClientboundStopSoundPacket(id, source));
    }

    private static byte rotToByte(float degrees) {
        return (byte) (degrees * 256.0f / 360.0f);
    }

    private static void keepPinnedStuck(ServerLevel level, CompoundTag data) {
        if (!data.getBoolean(HELL_PINNED_HIT)) return;
        if (!data.hasUUID(HELL_PINNED_UUID)) return;

        Entity e = level.getEntity(data.getUUID(HELL_PINNED_UUID));
        if (e instanceof LivingEntity le && le.isAlive()) {
            le.setDeltaMovement(Vec3.ZERO);
            le.hurtMarked = true;
        }
    }

    private static LivingEntity findNearestInRadius(ServerLevel level, ServerPlayer caster,
                                                    double cx, double cy, double cz, double radius) {
        AABB box = new AABB(cx - radius, cy - 1.0, cz - radius, cx + radius, cy + 2.0, cz + radius);
        List<LivingEntity> list = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && e != caster);

        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity le : list) {
            double d = le.distanceToSqr(cx, cy, cz);
            if (d < bestD) {
                bestD = d;
                best = le;
            }
        }
        return best;
    }

    private static void applyIFrames(ServerPlayer caster) {
        caster.invulnerableTime = 20;
        caster.setRemainingFireTicks(0);
        caster.hurtMarked = true;
    }

    private static void doEruptionDamage(ServerLevel level, ServerPlayer caster, CompoundTag data,
                                         double cx, double cy, double cz) {

        DamageSource src = level.damageSources().playerAttack(caster);
        Vec3 center = new Vec3(cx, cy, cz);

        if (data.getBoolean(HELL_PINNED_HIT) && data.hasUUID(HELL_PINNED_UUID)) {
            Entity e = level.getEntity(data.getUUID(HELL_PINNED_UUID));
            if (e instanceof LivingEntity le && le.isAlive()) {
                le.hurt(src, PINNED_DAMAGE);
            }
        }

        AABB area = new AABB(cx - RADIUS, cy - 8.0, cz - RADIUS,
                cx + RADIUS, cy + 40.0, cz + RADIUS);

        UUID pinnedId = data.hasUUID(HELL_PINNED_UUID) ? data.getUUID(HELL_PINNED_UUID) : null;

        for (LivingEntity le : level.getEntitiesOfClass(LivingEntity.class, area, e -> e.isAlive() && e != caster)) {
            if (pinnedId != null && le.getUUID().equals(pinnedId)) continue;

            double d = le.position().distanceTo(center);
            if (d > RADIUS) continue;

            if (!(le instanceof ServerPlayer)) {
                le.hurt(src, le.getMaxHealth() * 50.0f);
                if (le.isAlive()) le.kill();
                continue;
            }

            double tt = 1.0 - (d / RADIUS);
            float dmg = (float) (MIN_DMG + (MAX_DMG - MIN_DMG) * tt);
            le.hurt(src, dmg);
        }
    }

    private static void spawnDebrisBurst(ServerLevel level, Vec3 center, double radius) {
        int samples = 150; // slightly denser than before

        for (int i = 0; i < samples; i++) {
            double ang = level.random.nextDouble() * Math.PI * 2.0;
            double r = level.random.nextDouble() * radius;

            double x = center.x + Math.cos(ang) * r;
            double z = center.z + Math.sin(ang) * r;
            double y = center.y + (level.random.nextDouble() * 1.6);

            BlockPos bp = BlockPos.containing(x, center.y - 0.2, z);
            BlockState state = level.getBlockState(bp);

            if (state.isAir()) {
                BlockPos down = bp.below();
                BlockState downState = level.getBlockState(down);
                if (!downState.isAir()) state = downState;
            }

            if (!state.isAir()) {
                level.sendParticles(
                        new BlockParticleOption(ParticleTypes.BLOCK, state),
                        x, y, z, 1,
                        0.45, 0.45, 0.45,
                        0.24
                );
            }

            // extra dust/poof to sell “pressure”
            if ((i & 1) == 0) level.sendParticles(ParticleTypes.POOF, x, y, z, 1, 0.22, 0.22, 0.22, 0.06);
            if (i % 5 == 0) level.sendParticles(ParticleTypes.SMOKE, x, y, z, 1, 0.18, 0.12, 0.18, 0.02);
        }
    }

    private static void spawnResidue(ServerLevel level, double cx, double cy, double cz, double radius) {
        for (int i = 0; i < 16; i++) {
            double ang = level.random.nextDouble() * Math.PI * 2.0;
            double r = level.random.nextDouble() * (radius * 0.9);

            double x = cx + Math.cos(ang) * r;
            double z = cz + Math.sin(ang) * r;
            double y = cy + 0.05;

            level.sendParticles(ParticleTypes.ASH, x, y, z, 1, 0.05, 0.01, 0.05, 0.006);
        }
    }

    private static SpecialHellZoneEntity getZone(ServerLevel level, CompoundTag data) {
        if (!data.hasUUID(HELL_ZONE_UUID)) return null;
        Entity e = level.getEntity(data.getUUID(HELL_ZONE_UUID));
        return (e instanceof SpecialHellZoneEntity z) ? z : null;
    }

    private static float clamp01(float v) {
        if (v < 0f) return 0f;
        if (v > 1f) return 1f;
        return v;
    }
}

