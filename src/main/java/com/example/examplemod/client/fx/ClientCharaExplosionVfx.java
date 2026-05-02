package com.example.examplemod.client.fx;

import com.example.examplemod.Determinant;
import com.example.examplemod.network.CharaExplosionS2CPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientCharaExplosionVfx {

    private static final int MAX_ACTIVE = 5;
    private static final List<ExplosionInstance> ACTIVE = new ArrayList<>();
    private static final DustParticleOptions RED_CORE = new DustParticleOptions(new Vector3f(1.0f, 0.05f, 0.04f), 1.8f);
    private static final DustParticleOptions RED_SOFT = new DustParticleOptions(new Vector3f(0.55f, 0.02f, 0.02f), 1.3f);
    private static final DustParticleOptions WHITE_HOT = new DustParticleOptions(new Vector3f(1.0f, 0.82f, 0.72f), 2.2f);
    private static final DustParticleOptions BLACK_RED = new DustParticleOptions(new Vector3f(0.08f, 0.0f, 0.0f), 1.7f);

    private ClientCharaExplosionVfx() {}

    public static void trigger(CharaExplosionS2CPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || packet == null) return;
        Vec3 center = new Vec3(packet.x(), packet.y(), packet.z());
        double distance = mc.player.position().distanceTo(center);
        int lod;
        if (distance < 48.0D) lod = 3;
        else if (distance < 96.0D) lod = 2;
        else if (distance < 144.0D) lod = 1;
        else return;

        while (ACTIVE.size() >= MAX_ACTIVE) ACTIVE.remove(0);
        ACTIVE.add(new ExplosionInstance(packet.kind(), center, packet.radius(), packet.intensity(), packet.durationTicks(), packet.seed(), lod));
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            ACTIVE.clear();
            return;
        }

        Iterator<ExplosionInstance> it = ACTIVE.iterator();
        while (it.hasNext()) {
            ExplosionInstance instance = it.next();
            instance.tick(mc);
            if (instance.age > instance.duration) it.remove();
        }
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        float shake = 0.0f;
        for (ExplosionInstance instance : ACTIVE) {
            if (instance.age < instance.detTick) continue;
            int after = instance.age - instance.detTick;
            if (after > 32) continue;
            float t = 1.0f - after / 32.0f;
            shake = Math.max(shake, t * instance.intensity * instance.lod * 0.18f);
        }
        if (shake <= 0.001f) return;
        RandomSource random = RandomSource.create(Minecraft.getInstance().player == null ? 0L : Minecraft.getInstance().player.tickCount * 31L);
        event.setYaw(event.getYaw() + (random.nextFloat() - 0.5f) * shake);
        event.setPitch(event.getPitch() + (random.nextFloat() - 0.5f) * shake);
        event.setRoll(event.getRoll() + (random.nextFloat() - 0.5f) * shake * 0.35f);
    }

    @SubscribeEvent
    public static void onOverlay(RenderGuiOverlayEvent.Post event) {
        float darkness = 0.0f;
        float flash = 0.0f;
        for (ExplosionInstance instance : ACTIVE) {
            if (instance.age < instance.quietTicks + instance.implosionTicks) {
                darkness = Math.max(darkness, 0.16f * instance.intensity * instance.lod / 3.0f);
            }
            int delta = Math.abs(instance.age - instance.detTick);
            if (delta <= 2) {
                flash = Math.max(flash, (1.0f - delta / 3.0f) * 0.45f * instance.intensity);
            }
        }
        int w = event.getWindow().getGuiScaledWidth();
        int h = event.getWindow().getGuiScaledHeight();
        if (darkness > 0.01f) {
            int a = Mth.clamp((int) (darkness * 180.0f), 0, 190);
            event.getGuiGraphics().fill(0, 0, w, h, (a << 24));
        }
        if (flash > 0.01f) {
            int a = Mth.clamp((int) (flash * 180.0f), 0, 210);
            event.getGuiGraphics().fill(0, 0, w, h, (a << 24) | 0xFFFFFF);
        }
    }

    private static final class ExplosionInstance {
        final CharaExplosionS2CPacket.Kind kind;
        final Vec3 center;
        final float radius;
        final float intensity;
        final int duration;
        final long seed;
        final int lod;
        final int quietTicks;
        final int implosionTicks;
        final int compressionTicks;
        final int detTick;
        int age;

        ExplosionInstance(CharaExplosionS2CPacket.Kind kind, Vec3 center, float radius, float intensity,
                          int duration, long seed, int lod) {
            this.kind = kind;
            this.center = center;
            this.radius = Math.max(1.0f, radius);
            this.intensity = Math.max(0.05f, intensity);
            this.duration = Math.max(30, duration);
            this.seed = seed;
            this.lod = Math.max(1, lod);
            this.quietTicks = kind == CharaExplosionS2CPacket.Kind.DEATH_REFUSAL ? 14 : 9;
            this.implosionTicks = kind == CharaExplosionS2CPacket.Kind.VOID_LINE ? 20 : 34;
            this.compressionTicks = 6;
            this.detTick = quietTicks + implosionTicks + compressionTicks;
        }

        void tick(Minecraft mc) {
            if (mc.level == null) return;
            RandomSource random = RandomSource.create(seed + age * 341873128712L);
            int cap = lod == 3 ? 180 : lod == 2 ? 85 : 30;

            if (age < quietTicks) {
                spawnCore(mc, random, 2 + lod, radius * 0.08f, BLACK_RED);
                if ((age & 3) == 0) spawnGroundRing(mc, random, radius * 0.25f, 20, RED_SOFT, 0.0D);
            } else if (age < quietTicks + implosionTicks) {
                float u = (age - quietTicks) / (float) implosionTicks;
                float r = Mth.lerp(u, radius * 0.9f, radius * 0.08f);
                spawnInwardRing(mc, random, r, Math.min(cap, 18 * lod), RED_SOFT);
                spawnInwardStreaks(mc, random, r, Math.min(cap, 12 * lod));
                spawnCore(mc, random, 3 + lod, radius * (0.04f + 0.05f * u), u > 0.7f ? WHITE_HOT : RED_CORE);
            } else if (age < detTick) {
                spawnCore(mc, random, 12 * lod, radius * 0.035f, WHITE_HOT);
                spawnCore(mc, random, 8 * lod, radius * 0.05f, BLACK_RED);
            } else {
                int after = age - detTick;
                if (after == 0) {
                    spawnSphere(mc, random, radius * 0.25f, Math.min(cap, 70 * lod), WHITE_HOT);
                    spawnSphere(mc, random, radius * 0.5f, Math.min(cap, 80 * lod), RED_CORE);
                }
                float u = Math.min(1.0f, after / 42.0f);
                float eased = 1.0f - (float) Math.pow(1.0f - u, 3.0f);
                spawnGroundRing(mc, random, radius * (0.18f + 1.65f * eased), Math.min(cap, 26 * lod), RED_CORE, 0.02D);
                spawnDome(mc, random, radius * (0.20f + 1.10f * eased), Math.min(cap, 10 * lod), after);
                spawnColumn(mc, random, Math.min(cap, 8 * lod), after);
                spawnDustWall(mc, random, radius * (0.20f + 1.25f * eased), Math.min(cap, 12 * lod));
                if (after > 18) {
                    spawnAftermath(mc, random, Math.min(cap, 8 * lod));
                }
                if (after == 9 || after == 17) {
                    spawnGroundRing(mc, random, radius * (1.0f + after * 0.05f), Math.min(cap, 18 * lod), RED_SOFT, 0.01D);
                }
            }
            age++;
        }

        private void spawnCore(Minecraft mc, RandomSource random, int count, float spread, ParticleOptions particle) {
            for (int i = 0; i < count; i++) {
                double ox = (random.nextDouble() - 0.5D) * spread;
                double oy = (random.nextDouble() - 0.5D) * spread;
                double oz = (random.nextDouble() - 0.5D) * spread;
                mc.level.addParticle(particle, center.x + ox, center.y + oy, center.z + oz, 0.0D, 0.01D, 0.0D);
            }
        }

        private void spawnInwardRing(Minecraft mc, RandomSource random, float r, int points, ParticleOptions particle) {
            for (int i = 0; i < points; i++) {
                double a = (Math.PI * 2.0D * i) / points;
                double jitter = (random.nextDouble() - 0.5D) * 0.8D;
                double x = center.x + Math.cos(a) * (r + jitter);
                double z = center.z + Math.sin(a) * (r + jitter);
                double y = center.y + random.nextDouble() * 2.4D;
                Vec3 to = center.subtract(x, y, z).normalize().scale(0.18D + intensity * 0.04D);
                mc.level.addParticle(particle, x, y, z, to.x, to.y, to.z);
            }
        }

        private void spawnInwardStreaks(Minecraft mc, RandomSource random, float r, int count) {
            for (int i = 0; i < count; i++) {
                double a = random.nextDouble() * Math.PI * 2.0D;
                double dist = r * (0.45D + random.nextDouble() * 0.7D);
                double x = center.x + Math.cos(a) * dist;
                double z = center.z + Math.sin(a) * dist;
                double y = center.y + (random.nextDouble() - 0.35D) * radius * 0.35D;
                Vec3 to = center.subtract(x, y, z).normalize().scale(0.22D);
                mc.level.addParticle(random.nextBoolean() ? RED_CORE : RED_SOFT, x, y, z, to.x, to.y, to.z);
            }
        }

        private void spawnSphere(Minecraft mc, RandomSource random, float r, int points, ParticleOptions particle) {
            for (int i = 0; i < points; i++) {
                Vec3 dir = randomUnit(random);
                Vec3 pos = center.add(dir.scale(r * (0.9D + random.nextDouble() * 0.15D)));
                mc.level.addParticle(particle, pos.x, pos.y, pos.z, dir.x * 0.07D, dir.y * 0.07D, dir.z * 0.07D);
            }
        }

        private void spawnGroundRing(Minecraft mc, RandomSource random, float r, int points, ParticleOptions particle, double speed) {
            for (int i = 0; i < points; i++) {
                double a = (Math.PI * 2.0D * i) / Math.max(1, points);
                double x = center.x + Math.cos(a) * r;
                double z = center.z + Math.sin(a) * r;
                double y = center.y + 0.12D + random.nextDouble() * 0.08D;
                mc.level.addParticle(particle, x, y, z, Math.cos(a) * speed, 0.015D, Math.sin(a) * speed);
            }
        }

        private void spawnDome(Minecraft mc, RandomSource random, float r, int rings, int after) {
            for (int ring = 1; ring <= rings; ring++) {
                double v = ring / (double) (rings + 1);
                double y = center.y + Math.sin(v * Math.PI * 0.5D) * r * 0.72D;
                double rr = Math.cos(v * Math.PI * 0.5D) * r;
                int points = Math.max(8, lod * 10 - ring);
                for (int i = 0; i < points; i++) {
                    if (random.nextFloat() < 0.28f && lod < 3) continue;
                    double a = (Math.PI * 2.0D * i) / points + after * 0.025D;
                    mc.level.addParticle(RED_SOFT, center.x + Math.cos(a) * rr, y, center.z + Math.sin(a) * rr, 0.0D, 0.01D, 0.0D);
                }
            }
        }

        private void spawnColumn(Minecraft mc, RandomSource random, int count, int after) {
            float height = radius * (kind == CharaExplosionS2CPacket.Kind.SPECIAL_HELL ? 2.2f : 1.65f);
            for (int i = 0; i < count; i++) {
                double y = center.y + random.nextDouble() * height;
                double spiral = (after * 0.22D) + random.nextDouble() * Math.PI * 2.0D;
                double rr = radius * 0.08D * (1.0D + random.nextDouble());
                mc.level.addParticle(random.nextBoolean() ? RED_CORE : WHITE_HOT,
                        center.x + Math.cos(spiral) * rr, y, center.z + Math.sin(spiral) * rr,
                        0.0D, 0.10D + intensity * 0.02D, 0.0D);
            }
        }

        private void spawnDustWall(Minecraft mc, RandomSource random, float r, int count) {
            for (int i = 0; i < count; i++) {
                double a = random.nextDouble() * Math.PI * 2.0D;
                double x = center.x + Math.cos(a) * (r + random.nextDouble() * 1.5D);
                double z = center.z + Math.sin(a) * (r + random.nextDouble() * 1.5D);
                mc.level.addParticle(random.nextBoolean() ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.POOF,
                        x, center.y + 0.18D, z, Math.cos(a) * 0.04D, 0.02D, Math.sin(a) * 0.04D);
            }
        }

        private void spawnAftermath(Minecraft mc, RandomSource random, int count) {
            for (int i = 0; i < count; i++) {
                double a = random.nextDouble() * Math.PI * 2.0D;
                double r = random.nextDouble() * radius * 1.2D;
                mc.level.addParticle(random.nextBoolean() ? ParticleTypes.ASH : RED_SOFT,
                        center.x + Math.cos(a) * r,
                        center.y + random.nextDouble() * 3.5D,
                        center.z + Math.sin(a) * r,
                        0.0D, 0.015D + random.nextDouble() * 0.02D, 0.0D);
            }
        }

        private Vec3 randomUnit(RandomSource random) {
            double x = random.nextDouble() * 2.0D - 1.0D;
            double y = random.nextDouble() * 2.0D - 1.0D;
            double z = random.nextDouble() * 2.0D - 1.0D;
            Vec3 v = new Vec3(x, y, z);
            if (v.lengthSqr() < 0.0001D) return new Vec3(0, 1, 0);
            return v.normalize();
        }
    }
}
