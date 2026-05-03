package com.example.examplemod.events;

import com.example.examplemod.Determinant;
import com.example.examplemod.common.character.PlayerCharacterState;
import com.example.examplemod.common.chara.CharaDialogueHandler;
import com.example.examplemod.common.chara.CharaDialogueTrigger;
import com.example.examplemod.common.chara.CharaExplosionService;
import com.example.examplemod.network.CharaExplosionS2CPacket;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class VoidLineTrailTicker {

    private static final DustParticleOptions RED_CORE =
            new DustParticleOptions(new Vector3f(0.85f, 0.05f, 0.05f), 2.2f);
    private static final DustParticleOptions RED_SOFT =
            new DustParticleOptions(new Vector3f(0.60f, 0.05f, 0.05f), 1.6f);
    private static final DustParticleOptions RED_FLASH =
            new DustParticleOptions(new Vector3f(1.00f, 0.18f, 0.18f), 4.2f);

    // === GO FULL VFX ===
    private static final float SCALE = 3.0f;          // requested: 3× bigger
    private static final int BURST_ANIM_TICKS = 12;   // longer = feels like expanding firework
    private static final int IMPACT_FLASH_TICKS = 3;  // client overlay frames (packet drives this)
    private static final int SHAKE_TICKS = 14;        // camera shake duration

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        if (!(player.level() instanceof ServerLevel level)) return;

        CompoundTag data = player.getPersistentData();
        if (!data.contains("det_voidline_ax")) return;

        Vec3 a = new Vec3(
                data.getDouble("det_voidline_ax"),
                data.getDouble("det_voidline_ay"),
                data.getDouble("det_voidline_az")
        );
        Vec3 b = new Vec3(
                data.getDouble("det_voidline_bx"),
                data.getDouble("det_voidline_by"),
                data.getDouble("det_voidline_bz")
        );

        double width = data.contains("det_voidline_width") ? data.getDouble("det_voidline_width") : 0.35;

        // 1) charged line while waiting/fading
        int trailTicks = data.getInt("det_voidline_trail_ticks");
        if (trailTicks > 0) {
            data.putInt("det_voidline_trail_ticks", trailTicks - 1);
            if (!PlayerCharacterState.isChara(player)) {
                spawnChargedLine(level, a, b, width, trailTicks);
            }
        }

        // 2) detonation countdown
        int fired = data.getInt("det_voidline_detonate_fired");
        int delay = data.getInt("det_voidline_detonate_delay");

        if (fired == 0) {
            if (delay > 0) {
                delay--;
                data.putInt("det_voidline_detonate_delay", delay);
            }

            if (delay <= 0) {
                data.putInt("det_voidline_detonate_fired", 1);

                float power = data.contains("det_voidline_detonate_power")
                        ? data.getFloat("det_voidline_detonate_power")
                        : 2.6f;

                // Start expansion animation state
                data.putInt("det_voidline_burst_anim", BURST_ANIM_TICKS);
                data.putFloat("det_voidline_burst_power", power);

                Vec3 mid = a.add(b).scale(0.5);

                // SOUND STACK
                level.playSound(null, mid.x, mid.y, mid.z,
                        SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 2.3f, 0.62f);
                level.playSound(null, mid.x, mid.y, mid.z,
                        SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 1.8f, 0.92f);
                level.playSound(null, mid.x, mid.y, mid.z,
                        SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.1f, 0.80f);

                // ✅ SEND REAL IMPACT FX (shake + impact frame)
                // strength: push this hard, it's the finisher
                float shakeStrength = 1.2f * Math.min(1.6f, power);
                ModNetworking.sendImpactFxToTracking(level, mid, shakeStrength, SHAKE_TICKS, IMPACT_FLASH_TICKS);

                // Instant whole-line flash cue. Chara clients receive structured VFX packets instead.
                if (PlayerCharacterState.isChara(player)) {
                    CharaExplosionService.sendVfx(level, mid, CharaExplosionS2CPacket.Kind.VOID_LINE,
                            72.0f, (float) Math.min(24.0D, data.getDouble("det_voidline_detonate_radius")), power, 8, 34, 100);
                    CharaDialogueHandler.trySpeak(player, CharaDialogueTrigger.VOID_LINE_DETONATE);
                } else {
                    impactLineFlash(level, a, b, power);
                }

                // Make the line tail fade quickly after detonation
                data.putInt("det_voidline_trail_ticks", Math.min(data.getInt("det_voidline_trail_ticks"), 14));

                // clean knobs
                data.remove("det_voidline_detonate_delay");
                data.remove("det_voidline_detonate_power");
            }
        }

        // 3) expanding “firework sphere” bursts along the entire line
        int anim = data.getInt("det_voidline_burst_anim");
        if (anim > 0) {
            if (!PlayerCharacterState.isChara(player)) {
                float power = data.contains("det_voidline_burst_power") ? data.getFloat("det_voidline_burst_power") : 2.6f;
                int tickIndex = BURST_ANIM_TICKS - anim; // 0..end
                runFireworkBurstAnimation(level, a, b, width, power, tickIndex);
            }

            data.putInt("det_voidline_burst_anim", anim - 1);
            if (anim - 1 <= 0) {
                data.remove("det_voidline_burst_anim");
                data.remove("det_voidline_burst_power");
            }
        }

        // ===== DAMAGE (DELAYED HIT) =====
        double dmgRadius = data.contains("det_voidline_detonate_radius")
                ? data.getDouble("det_voidline_detonate_radius")
                : (3.0 * SCALE); // default: big tube

        float dmgAmount = data.contains("det_voidline_detonate_damage")
                ? data.getFloat("det_voidline_detonate_damage")
                : (28.0f); // default

        if (data.getInt("det_voidline_detonate_fired") == 1 && data.getInt("det_voidline_damage_done") == 0) {
            applyDetonationDamage(level, player, a, b, dmgRadius, dmgAmount);
            data.putInt("det_voidline_damage_done", 1);
        }


        // 4) cleanup
        if (data.getInt("det_voidline_detonate_fired") == 1
                && data.getInt("det_voidline_trail_ticks") <= 0
                && data.getInt("det_voidline_burst_anim") <= 0) {

            data.remove("det_voidline_ax"); data.remove("det_voidline_ay"); data.remove("det_voidline_az");
            data.remove("det_voidline_bx"); data.remove("det_voidline_by"); data.remove("det_voidline_bz");
            data.remove("det_voidline_width");
            data.remove("det_voidline_detonate_fired");
            data.remove("det_voidline_damage_done");
        }
    }

    private static void spawnChargedLine(ServerLevel level, Vec3 a, Vec3 b, double width, int ticksLeft) {
        Vec3 d = b.subtract(a);
        double len = d.length();
        if (len < 0.001) return;
        Vec3 dir = d.scale(1.0 / len);

        float intensity = clamp01(1.0f - (ticksLeft / 75.0f));
        int points = 22 + (int)(16 * intensity);

        for (int i = 0; i < points; i++) {
            double t = (i + level.random.nextDouble()) / points;
            Vec3 p = a.add(dir.scale(len * t));

            level.sendParticles(RED_CORE, p.x, p.y, p.z,
                    1, width * 0.85, width * 0.25, width * 0.85, 0.0);

            if (level.random.nextFloat() < (0.18f + 0.45f * intensity)) {
                level.sendParticles(RED_SOFT, p.x, p.y, p.z,
                        1, width * 1.25, width * 0.35, width * 1.25, 0.0);
            }
        }
    }

    private static void applyDetonationDamage(ServerLevel level, ServerPlayer owner,
                                              Vec3 a, Vec3 b, double radius, float damage) {

        // Big box around the line, then precise tube check
        var box = new net.minecraft.world.phys.AABB(a, b).inflate(radius + 1.0);

        var src = level.damageSources().playerAttack(owner);

        for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, box,
                ent -> ent != owner && ent.isAlive())) {

            // True distance-to-segment check (tube)
            double distSq = distanceSqPointToSegment(e.position().add(0, e.getBbHeight() * 0.5, 0), a, b);
            if (distSq > radius * radius) continue;

            // Deal damage
            e.hurt(src, damage);

            // Optional: feel “blasted”
            // (If you don’t want debuffs, delete the next line)
            e.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN,
                    30, 1, false, true
            ));

            // Knockback away from the line (push from closest point on segment)
            Vec3 closest = closestPointOnSegment(e.position(), a, b);
            Vec3 pushDir = e.position().subtract(closest);
            if (pushDir.lengthSqr() < 1e-6) {
                // fallback: push away from player
                pushDir = e.position().subtract(owner.position());
            }
            pushDir = pushDir.normalize();

            double kb = 1.25 + 0.35 * Math.min(3.0, radius); // scales a bit with radius
            e.push(pushDir.x * kb, 0.55, pushDir.z * kb);
        }
    }

    private static double distanceSqPointToSegment(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double abLenSq = ab.lengthSqr();
        if (abLenSq < 1e-9) return p.distanceToSqr(a);

        double t = (p.subtract(a)).dot(ab) / abLenSq;
        t = clamp01d(t);
        Vec3 proj = a.add(ab.scale(t));
        return p.distanceToSqr(proj);
    }

    private static Vec3 closestPointOnSegment(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double abLenSq = ab.lengthSqr();
        if (abLenSq < 1e-9) return a;

        double t = (p.subtract(a)).dot(ab) / abLenSq;
        t = clamp01d(t);
        return a.add(ab.scale(t));
    }

    private static double clamp01d(double v) {
        if (v < 0.0) return 0.0;
        if (v > 1.0) return 1.0;
        return v;
    }


    // Instant impact-line flash (server particle flash; real overlay comes from packet)
    private static void impactLineFlash(ServerLevel level, Vec3 a, Vec3 b, float power) {
        Vec3 d = b.subtract(a);
        double len = d.length();
        if (len < 0.001) return;
        Vec3 dir = d.scale(1.0 / len);

        int points = 40;
        double s = (0.18 + 0.10 * power) * SCALE;

        for (int i = 0; i < points; i++) {
            double t = i / (double)(points - 1);
            Vec3 p = a.add(dir.scale(len * t));
            level.sendParticles(RED_FLASH, p.x, p.y, p.z, 2, s, s * 0.35, s, 0.0);
        }
    }

    /**
     * Expanding fireworks: radius grows over ticks, along the entire line.
     * This reads as "exploding outwards" instead of "sparkles appeared".
     */
    private static void runFireworkBurstAnimation(ServerLevel level, Vec3 a, Vec3 b, double width, float power, int tickIndex) {
        Vec3 d = b.subtract(a);
        double len = d.length();
        if (len < 0.001) return;
        Vec3 dir = d.scale(1.0 / len);

        float u = tickIndex / (float)(BURST_ANIM_TICKS - 1);
        float grow = easeOutCubic(u);

        // more centers = the WHOLE line detonates
        int bursts = (int)Math.max(18, Math.min(42, Math.floor(len * 1.8)));

        double baseR = (0.75 + width * 2.4) * (1.0 + 0.45 * power) * SCALE;
        double radius = baseR + (5.4 * power * grow * SCALE); // big expansion

        // Heavy early density, taper late = firework vibe
        int flashPts = (int)(90 + 120 * (1.0 - u) * power);
        int corePts  = (int)(60 +  85 * (1.0 - u) * power);
        boolean embers = (tickIndex >= 6);
        int emberPts = embers ? (int)(55 + 55 * (1.0 - u) * power) : 0;

        double jitter = 0.22 * SCALE;

        for (int i = 0; i < bursts; i++) {
            double t = i / (double)(bursts - 1);

            Vec3 center = a.add(dir.scale(len * t)).add(
                    (level.random.nextDouble() - 0.5) * jitter,
                    (level.random.nextDouble() - 0.5) * (0.10 * SCALE),
                    (level.random.nextDouble() - 0.5) * jitter
            );

            // Outer flash shell
            spawnSphereShell(level, center, radius, flashPts, RED_FLASH);

            // Inner core shell
            spawnSphereShell(level, center, radius * 0.60, corePts, RED_CORE);

            // Late embers
            if (embers) spawnSphereShell(level, center, radius * 0.86, emberPts, RED_SOFT);
        }

        // Mid “nuke core” every tick (keeps it deadly)
        Vec3 mid = a.add(b).scale(0.5);
        spawnSphereShell(level, mid, radius * 1.22, (int)(110 + 90 * (1.0 - u) * power), RED_FLASH);
        if (embers) spawnSphereShell(level, mid, radius * 0.95, (int)(90 + 65 * (1.0 - u) * power), RED_SOFT);
    }

    private static void spawnSphereShell(ServerLevel level, Vec3 center, double radius, int points, DustParticleOptions dust) {
        for (int i = 0; i < points; i++) {
            double x = (level.random.nextDouble() * 2.0 - 1.0);
            double y = (level.random.nextDouble() * 2.0 - 1.0);
            double z = (level.random.nextDouble() * 2.0 - 1.0);
            double mag = Math.sqrt(x*x + y*y + z*z);
            if (mag < 1e-6) continue;

            x /= mag; y /= mag; z /= mag;

            double px = center.x + x * radius;
            double py = center.y + y * radius;
            double pz = center.z + z * radius;

            level.sendParticles(dust, px, py, pz, 1, 0.02, 0.02, 0.02, 0.0);
        }
    }

    private static float easeOutCubic(float x) {
        float p = 1.0f - x;
        return 1.0f - (p * p * p);
    }

    private static float clamp01(float v) {
        if (v < 0f) return 0f;
        if (v > 1f) return 1f;
        return v;
    }
}
