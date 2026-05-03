package com.example.examplemod.client.fx;

import com.example.examplemod.Determinant;
import com.example.examplemod.client.hud.CharaImpactFrameOverlay;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientCharaCinematicVfx {
    private static final List<Visual> ACTIVE = new ArrayList<>();
    private static final List<Visual> PENDING = new ArrayList<>();
    private static final DustParticleOptions WHITE_HOT = new DustParticleOptions(new Vector3f(1.0f, 0.84f, 0.72f), 1.9f);
    private static final DustParticleOptions RED_CORE = new DustParticleOptions(new Vector3f(0.95f, 0.03f, 0.035f), 1.55f);
    private static final DustParticleOptions RED_SOFT = new DustParticleOptions(new Vector3f(0.45f, 0.015f, 0.02f), 1.05f);

    private ClientCharaCinematicVfx() {}

    public static void playCharaImpact(Vec3 position, float radius, float strength, boolean deathProfile) {
        if (position == null) return;
        addVisual(new Visual(Kind.IMPACT, position, position, Math.max(1.0f, radius), 14, 0, strength, deathProfile, System.nanoTime()));
        addVisual(new Visual(Kind.IMPACT_FRAME, position, position, Math.max(1.0f, radius), 3, 0, strength, deathProfile, System.nanoTime() ^ 0xD37L));
        CharaImpactFrameOverlay.triggerWhiteCrimson(2, (int) (58 + Math.min(1.0f, strength) * 22));
        playLodestoneShake(position, 14, 3.0f, 30.0f, 0.18f * strength, 0.10f * strength);
        Level level = Minecraft.getInstance().level;
        if (level != null) {
            ClientLodestoneVfxTest.playLodestoneBurst(level, position, (int) (18 + strength * 10), deathProfile, 0.16f, 18);
        }
    }

    public static void playCharaCutLine(Vec3 start, Vec3 end, float width, int durationTicks,
                                        int detonationTick, long seed, float power) {
        if (start == null || end == null || start.distanceToSqr(end) < 0.01D) return;
        addVisual(new Visual(Kind.CUT_LINE, start, end, Math.max(0.04f, width), Math.max(20, durationTicks),
                Math.max(0, detonationTick), power, false, seed));
        Level level = Minecraft.getInstance().level;
        if (level != null) {
            ClientLodestoneVfxTest.playLodestoneTrail(level, start, end, false, Math.max(0.09f, width * 0.38f), durationTicks);
            playPhotonAccent(new ResourceLocation(Determinant.MODID, "photon/void_line/seam"), start.add(end).scale(0.5D), 1.0f);
        }
    }

    public static void playCharaEnergyPillar(Vec3 position, float radius, int durationTicks, boolean deathProfile) {
        if (position == null) return;
        addVisual(new Visual(Kind.PILLAR, position, position, Math.max(1.0f, radius), Math.max(12, durationTicks),
                0, 1.0f, deathProfile, System.nanoTime()));
        playLodestoneShake(position, 18, 5.0f, 42.0f, 0.12f, 0.07f);
    }

    public static void playCharaShockwave(Vec3 position, float radius, int durationTicks, boolean deathProfile) {
        if (position == null) return;
        addVisual(new Visual(Kind.SHOCKWAVE, position, position, Math.max(1.0f, radius), Math.max(10, durationTicks),
                0, 1.0f, deathProfile, System.nanoTime()));
    }

    public static void playCharaAftermath(Vec3 position, float radius, int durationTicks, boolean deathProfile) {
        if (position == null) return;
        addVisual(new Visual(Kind.AFTERMATH, position, position, Math.max(1.0f, radius), Math.max(20, durationTicks),
                0, 1.0f, deathProfile, System.nanoTime()));
    }

    public static void playSpecialHellField(Vec3 position, float radius, int durationTicks, int detonationTick, long seed) {
        if (position == null) return;
        ACTIVE.removeIf(visual -> visual.kind == Kind.SPECIAL_HELL_FIELD);
        PENDING.removeIf(visual -> visual.kind == Kind.SPECIAL_HELL_FIELD);
        float visualRadius = Mth.clamp(radius, 48.0f, 82.0f);
        addVisual(new Visual(Kind.SPECIAL_HELL_FIELD, position, position, visualRadius, Math.max(170, durationTicks),
                Math.max(10, detonationTick), 1.0f, true, seed));
        playPhotonAccent(new ResourceLocation(Determinant.MODID, "photon/special_hell/field"), position, 1.0f);
    }

    public static void playPhotonAccent(ResourceLocation id, Vec3 position, float scale) {
        if (id == null || position == null) return;
        Level level = Minecraft.getInstance().level;
        if (level != null) {
            ClientPhotonVfxAccents.playPhotonAccent(level, id, position);
        }
    }

    public static void playLodestoneShake(Vec3 position, int duration, float falloffStart, float falloffEnd,
                                          float xIntensity, float yIntensity) {
        ClientLodestoneVfxTest.playLodestoneShake(position, duration, falloffStart, falloffEnd, xIntensity, yIntensity);
    }

    private static void addVisual(Visual visual) {
        PENDING.add(visual);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            ACTIVE.clear();
            PENDING.clear();
            return;
        }
        if (!PENDING.isEmpty()) {
            ACTIVE.addAll(PENDING);
            PENDING.clear();
        }
        Iterator<Visual> it = ACTIVE.iterator();
        while (it.hasNext()) {
            Visual visual = it.next();
            visual.tick(mc.level);
            if (visual.age > visual.duration) it.remove();
        }
        if (!PENDING.isEmpty()) {
            ACTIVE.addAll(PENDING);
            PENDING.clear();
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ACTIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer energy = buffers.getBuffer(LocalCharaRenderTypes.energyAdditive());
        VertexConsumer distortion = buffers.getBuffer(LocalCharaRenderTypes.localDistortion());

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        for (Visual visual : ACTIVE) {
            visual.render(pose, energy, distortion, camera, event.getPartialTick());
        }
        buffers.endBatch();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    private enum Kind {
        IMPACT,
        IMPACT_FRAME,
        CUT_LINE,
        PILLAR,
        SHOCKWAVE,
        AFTERMATH,
        SPECIAL_HELL_FIELD
    }

    private static final class Visual {
        final Kind kind;
        final Vec3 a;
        final Vec3 b;
        final float radius;
        final int duration;
        final int detonationTick;
        final float power;
        final boolean deathProfile;
        final long seed;
        int age;

        Visual(Kind kind, Vec3 a, Vec3 b, float radius, int duration, int detonationTick,
               float power, boolean deathProfile, long seed) {
            this.kind = kind;
            this.a = a;
            this.b = b;
            this.radius = radius;
            this.duration = duration;
            this.detonationTick = detonationTick;
            this.power = Math.max(0.1f, power);
            this.deathProfile = deathProfile;
            this.seed = seed;
        }

        void tick(Level level) {
            RandomSource random = RandomSource.create(seed + age * 1723L);
            if (kind == Kind.CUT_LINE) tickCutLine(level, random);
            else if (kind == Kind.AFTERMATH) tickAftermath(level, random);
            else if (kind == Kind.SPECIAL_HELL_FIELD) tickSpecialHellField(level, random);
            age++;
        }

        private void tickCutLine(Level level, RandomSource random) {
            Vec3 dir = b.subtract(a);
            double len = dir.length();
            if (len < 0.01D) return;
            dir = dir.scale(1.0D / len);
            Vec3 mid = a.add(b).scale(0.5D);
            if (age == 0) {
                playLodestoneShake(mid, 9, 3.0f, 34.0f, 0.075f * power, 0.026f * power);
                playPhotonAccent(new ResourceLocation(Determinant.MODID, "photon/void_line/arm"), mid, power);
            }
            if (age == detonationTick) {
                playCharaImpact(mid, radius * 5.8f, power * 1.18f, false);
                playCharaShockwave(mid, radius * 28.0f, 30, false);
                playPhotonAccent(new ResourceLocation(Determinant.MODID, "photon/void_line/detonation"), mid, power);
                playLodestoneShake(mid, 20, 4.0f, 70.0f, 0.30f * power, 0.11f * power);
                for (int i = 0; i < 14; i++) {
                    double t = (i + 0.5D) / 14.0D;
                    Vec3 p = a.add(dir.scale(len * t));
                    ClientLodestoneVfxTest.playLodestoneBurst(level, p, 10, false, 0.16f, 18);
                }
            }
            if (age < detonationTick && (age & 4) == 0) {
                Vec3 up = dir.cross(new Vec3(0.0D, 1.0D, 0.0D));
                if (up.lengthSqr() < 0.001D) up = new Vec3(1.0D, 0.0D, 0.0D);
                up = up.normalize().cross(dir).normalize();
                for (int i = 0; i < 4; i++) {
                    Vec3 p = a.add(dir.scale(len * random.nextDouble()));
                    level.addParticle(random.nextBoolean() ? RED_CORE : RED_SOFT, p.x, p.y, p.z,
                            (random.nextDouble() - 0.5D) * 0.015D, 0.006D, (random.nextDouble() - 0.5D) * 0.015D);
                }
                if (age > detonationTick - 24) {
                    for (int i = 0; i < 2; i++) {
                        double t = random.nextDouble();
                        Vec3 end = a.add(dir.scale(len * t));
                        Vec3 start = end.add(up.scale((random.nextBoolean() ? 1.0D : -1.0D) * (2.4D + random.nextDouble() * 5.2D)));
                        ClientLodestoneVfxTest.playLodestoneTrail(level, start, end, false, 0.075f, 12);
                    }
                }
            }
            if (age > detonationTick && age < detonationTick + 28 && (age & 1) == 0) {
                Vec3 p = a.add(dir.scale(len * random.nextDouble()));
                level.addParticle(ParticleTypes.ASH, p.x, p.y + random.nextDouble() * 0.7D, p.z, 0.0D, 0.02D, 0.0D);
            }
        }

        private void tickAftermath(Level level, RandomSource random) {
            if ((age & 1) != 0) return;
            int count = age < 20 ? 7 : 3;
            for (int i = 0; i < count; i++) {
                double angle = random.nextDouble() * Math.PI * 2.0D;
                double r = random.nextDouble() * radius;
                level.addParticle(random.nextBoolean() ? ParticleTypes.ASH : RED_SOFT,
                        a.x + Math.cos(angle) * r, a.y + 0.1D + random.nextDouble() * 2.4D, a.z + Math.sin(angle) * r,
                        0.0D, 0.018D + random.nextDouble() * 0.025D, 0.0D);
            }
        }

        private void tickSpecialHellField(Level level, RandomSource random) {
            if (age == detonationTick) {
                playCharaEnergyPillar(a, radius * 0.58f, 76, true);
                playCharaShockwave(a, radius * 1.85f, 48, true);
                playCharaImpact(a.add(0.0D, 1.0D, 0.0D), radius * 0.8f, 2.4f, true);
                playCharaAftermath(a, radius * 0.95f, 110, true);
                playPhotonAccent(new ResourceLocation(Determinant.MODID, "photon/special_hell/detonation"), a, 1.0f);
                playLodestoneShake(a, 46, 8.0f, 128.0f, 0.52f, 0.24f);
            } else if (age == detonationTick + 12) {
                playLodestoneShake(a, 38, 16.0f, 148.0f, 0.18f, 0.09f);
            } else if (age == detonationTick + 38) {
                playLodestoneShake(a, 46, 24.0f, 160.0f, 0.07f, 0.035f);
            }
            if (age < detonationTick && age % 7 == 0) {
                for (int i = 0; i < 6; i++) {
                    double angle = random.nextDouble() * Math.PI * 2.0D;
                    float compress = age > detonationTick - 32 ? 0.34f : 1.0f;
                    Vec3 start = a.add(Math.cos(angle) * radius, 0.2D, Math.sin(angle) * radius);
                    Vec3 end = a.add(Math.cos(angle) * radius * (0.22D + 0.14D * compress),
                            42.0D + random.nextDouble() * 78.0D,
                            Math.sin(angle) * radius * (0.22D + 0.14D * compress));
                    ClientLodestoneVfxTest.playLodestoneTrail(level, start, end, true, 0.11f, 24);
                }
            }
            if (age > detonationTick && age < detonationTick + 92 && age % 6 == 0) {
                ClientLodestoneVfxTest.playLodestoneBurst(level,
                        a.add(0.0D, 12.0D + random.nextDouble() * 60.0D, 0.0D),
                        8, true, 0.12f, 34);
            }
        }

        void render(PoseStack pose, VertexConsumer energy, VertexConsumer distortion, Vec3 camera, float partialTick) {
            float t = age + partialTick;
            Matrix4f matrix;
            switch (kind) {
                case CUT_LINE -> renderCutLine(pose, energy, distortion, camera, t);
                case IMPACT -> {
                    pose.pushPose();
                    pose.translate(a.x - camera.x, a.y - camera.y, a.z - camera.z);
                    matrix = pose.last().pose();
                    float u = Mth.clamp(t / duration, 0.0f, 1.0f);
                    drawSphere(energy, matrix, radius * (0.16f + u * 0.34f), 1.0f, red(0.86f), redBlue(0.7f), (1.0f - u) * 0.34f, 16, 7);
                    drawRing(energy, matrix, 0.0f, radius * (0.20f + u * 0.82f), (1.0f - u) * 0.42f, 36);
                    pose.popPose();
                }
                case IMPACT_FRAME -> renderImpactFrame(pose, energy, distortion, camera, t);
                case PILLAR -> {
                    pose.pushPose();
                    pose.translate(a.x - camera.x, a.y - camera.y, a.z - camera.z);
                    matrix = pose.last().pose();
                    float u = Mth.clamp(t / duration, 0.0f, 1.0f);
                    renderPillar(energy, distortion, matrix, radius, (1.0f - u) * ClientShaderCompat.shellAlphaMultiplier(), t);
                    pose.popPose();
                }
                case SHOCKWAVE -> {
                    pose.pushPose();
                    pose.translate(a.x - camera.x, a.y - camera.y, a.z - camera.z);
                    matrix = pose.last().pose();
                    float u = 1.0f - (float) Math.pow(1.0f - Mth.clamp(t / duration, 0.0f, 1.0f), 3.0f);
                    drawRing(energy, matrix, -1.25f, radius * u, (1.0f - u) * 0.42f, 48);
                    pose.popPose();
                }
                case AFTERMATH, SPECIAL_HELL_FIELD -> {
                    pose.pushPose();
                    pose.translate(a.x - camera.x, a.y - camera.y, a.z - camera.z);
                    matrix = pose.last().pose();
                    if (kind == Kind.SPECIAL_HELL_FIELD) renderSpecialHellField(energy, distortion, matrix, t);
                    else drawRing(energy, matrix, -1.15f, radius * (0.55f + 0.08f * Mth.sin(t * 0.09f)), 0.10f * (1.0f - t / duration), 44);
                    pose.popPose();
                }
            }
        }

        private void renderImpactFrame(PoseStack pose, VertexConsumer energy, VertexConsumer distortion, Vec3 camera, float t) {
            float u = Mth.clamp(t / Math.max(1.0f, duration), 0.0f, 1.0f);
            float alpha = (1.0f - u) * 0.72f * ClientShaderCompat.shaderGlowMultiplier();
            Vec3 toCamera = camera.subtract(a);
            Vec3 normal = toCamera.lengthSqr() < 0.001D ? new Vec3(0.0D, 0.0D, 1.0D) : toCamera.normalize();
            Vec3 right = normal.cross(new Vec3(0.0D, 1.0D, 0.0D));
            if (right.lengthSqr() < 0.001D) right = normal.cross(new Vec3(1.0D, 0.0D, 0.0D));
            right = right.normalize();
            Vec3 up = right.cross(normal).normalize();
            Vec3 center = a.subtract(camera);
            float r = radius * (0.42f + u * 0.22f);

            Matrix4f matrix = pose.last().pose();
            drawLineQuad(energy, matrix, center.subtract(right.scale(r)), center.add(right.scale(r)), up, r * 0.018f,
                    1.0f, red(0.84f), redBlue(0.72f), alpha);
            drawLineQuad(energy, matrix, center.subtract(up.scale(r * 0.72D)), center.add(up.scale(r * 0.72D)), right, r * 0.014f,
                    1.0f, red(0.18f), redBlue(0.12f), alpha * 0.78f);
            drawLineQuad(distortion, matrix, center.subtract(right.scale(r * 1.2D)), center.add(right.scale(r * 1.2D)), up, r * 0.055f,
                    1.0f, 0.04f, 0.03f, alpha * 0.22f);
        }

        private void renderCutLine(PoseStack pose, VertexConsumer energy, VertexConsumer distortion, Vec3 camera, float t) {
            Vec3 dir = b.subtract(a);
            double len = dir.length();
            if (len < 0.01D) return;
            dir = dir.scale(1.0D / len);
            Vec3 mid = a.add(b).scale(0.5D);
            Vec3 side = camera.subtract(mid).cross(dir);
            if (side.lengthSqr() < 0.0001D) side = new Vec3(0.0D, 1.0D, 0.0D).cross(dir);
            side = side.normalize();
            Vec3 up = dir.cross(side).normalize();
            float charge = detonationTick <= 0 ? 1.0f : Mth.clamp(t / detonationTick, 0.0f, 1.0f);
            float after = t - detonationTick;
            float afterU = after <= 0.0f ? 0.0f : Mth.clamp(after / Math.max(1.0f, duration - detonationTick), 0.0f, 1.0f);
            float scarFade = after <= 0.0f ? 1.0f : 1.0f - afterU;
            float snap = after >= 0.0f && after < 6.0f ? 1.0f - after / 6.0f : 0.0f;
            float armPulse = 0.78f + 0.22f * Mth.sin(t * 0.72f) + 0.10f * Mth.sin(t * 1.91f);
            float seamWidth = radius * armPulse * (after >= 0.0f ? 3.8f : 1.34f + charge * 0.42f);

            pose.pushPose();
            Matrix4f matrix = pose.last().pose();
            Vec3 aa = a.subtract(camera);
            Vec3 bb = b.subtract(camera);
            float glow = ClientShaderCompat.shaderGlowMultiplier();
            float distortionStrength = ClientShaderCompat.distortionStrengthMultiplier();

            drawLineQuad(energy, matrix, aa, bb, side, seamWidth * 0.42f, 0.008f, 0.0f, 0.0f, 0.90f * scarFade);
            drawLineQuad(energy, matrix, aa.add(up.scale(0.045D)), bb.add(up.scale(0.045D)), side, seamWidth * 0.105f,
                    1.0f, red(0.74f), redBlue(0.56f), (0.72f + charge * 0.22f) * scarFade * glow);
            drawLineQuad(energy, matrix, aa.subtract(up.scale(0.045D)), bb.subtract(up.scale(0.045D)), side, seamWidth * 0.085f,
                    0.98f, 0.02f, 0.024f, 0.66f * scarFade * glow);
            drawLineQuad(distortion, matrix, aa, bb, side, seamWidth * (after >= 0.0f ? 2.8f : 1.25f + charge * 0.45f),
                    0.95f, 0.08f, 0.06f, 0.18f * scarFade * distortionStrength);

            for (int i = 0; i < 4; i++) {
                float layer = i / 3.0f;
                double offset = (layer - 0.5D) * (0.45D + charge * 0.9D);
                float alpha = (0.11f + charge * 0.05f) * scarFade * (1.0f - layer * 0.18f);
                drawLineQuad(distortion, matrix, aa.add(up.scale(offset)), bb.add(up.scale(offset)), side,
                        seamWidth * (1.8f + layer * 1.1f), 0.85f, 0.02f, 0.03f, alpha * distortionStrength);
            }

            int branches = after >= 0.0f ? 22 : 9;
            RandomSource random = RandomSource.create(seed + 91L);
            for (int i = 0; i < branches; i++) {
                double along = (i + 0.18D + random.nextDouble() * 0.64D) / branches;
                Vec3 base = aa.lerp(bb, along);
                double branchSide = (random.nextDouble() - 0.5D) * (after >= 0.0f ? 2.4D : 0.85D);
                double length = (after >= 0.0f ? 5.6D + power * 2.4D : 1.3D + charge * 1.2D) * (0.45D + random.nextDouble());
                Vec3 end = base.add(up.scale((random.nextBoolean() ? 1.0D : -1.0D) * length)).add(side.scale(branchSide));
                drawLineQuad(energy, matrix, base, end, side, seamWidth * (after >= 0.0f ? 0.055f : 0.035f),
                        1.0f, 0.10f, 0.08f, (after >= 0.0f ? 0.42f : 0.25f) * scarFade);
            }

            if (after >= 0.0f && after < 24.0f) {
                float burst = 1.0f - after / 24.0f;
                int slashes = 17;
                for (int i = 0; i < slashes; i++) {
                    double along = i / (double) (slashes - 1);
                    Vec3 base = aa.lerp(bb, along);
                    double jitter = Math.sin(seed * 0.001D + i * 2.31D) * 0.7D;
                    Vec3 bottom = base.subtract(up.scale((1.2D + power * 0.8D) * burst));
                    Vec3 top = base.add(up.scale((6.0D + power * 4.8D + (i % 4) * 1.1D + jitter) * burst));
                    drawLineQuad(energy, matrix, bottom, top, side, seamWidth * (0.16f + (i % 3) * 0.035f),
                            1.0f, red(0.20f), redBlue(0.12f), burst * 0.54f * glow);
                    drawLineQuad(distortion, matrix, bottom, top, side, seamWidth * 0.52f,
                            0.9f, 0.02f, 0.03f, burst * 0.12f * distortionStrength);
                }

                float shock = 1.0f - (float) Math.pow(1.0f - Mth.clamp(after / 24.0f, 0.0f, 1.0f), 2.6f);
                double spread = (2.0D + power * 5.8D) * shock;
                float planeAlpha = (1.0f - shock) * 0.30f * glow;
                drawLineQuad(energy, matrix, aa.add(side.scale(spread)), bb.add(side.scale(spread)), up,
                        seamWidth * 0.20f, 1.0f, 0.55f, 0.42f, planeAlpha);
                drawLineQuad(energy, matrix, aa.subtract(side.scale(spread)), bb.subtract(side.scale(spread)), up,
                        seamWidth * 0.20f, 1.0f, 0.55f, 0.42f, planeAlpha);
                drawLineQuad(distortion, matrix, aa.add(side.scale(spread * 0.72D)), bb.add(side.scale(spread * 0.72D)), up,
                        seamWidth * 1.30f, 0.82f, 0.02f, 0.02f, (1.0f - shock) * 0.17f * distortionStrength);
                drawLineQuad(distortion, matrix, aa.subtract(side.scale(spread * 0.72D)), bb.subtract(side.scale(spread * 0.72D)), up,
                        seamWidth * 1.30f, 0.82f, 0.02f, 0.02f, (1.0f - shock) * 0.17f * distortionStrength);
            }

            if (after > 12.0f) {
                float ghostFade = Mth.clamp(1.0f - (after - 12.0f) / 66.0f, 0.0f, 1.0f);
                for (int i = 0; i < 5; i++) {
                    double offset = (i - 2) * (0.18D + radius * 0.24D);
                    drawLineQuad(energy, matrix, aa.add(up.scale(offset)), bb.add(up.scale(offset)), side,
                            seamWidth * (0.030f + i * 0.006f), 0.72f, 0.0f, 0.018f, ghostFade * 0.26f);
                }
            }
            pose.popPose();
        }

        private void renderPillar(VertexConsumer energy, VertexConsumer distortion, Matrix4f matrix, float r, float alpha, float t) {
            int rings = 36;
            float height = Math.max(128.0f, r * 6.2f);
            for (int i = 0; i < rings; i++) {
                float y = i / (float) (rings - 1) * height;
                float layer = i / (float) (rings - 1);
                float wobble = 0.78f + 0.24f * Mth.sin(t * 0.45f + i * 1.35f);
                float tear = 1.0f + 0.25f * Mth.sin(t * 0.9f + i * 2.1f);
                drawRing(energy, matrix, y, r * (0.16f + layer * 0.12f) * wobble * tear, alpha * (0.22f - layer * 0.11f), 32);
                drawRing(energy, matrix, y, r * (0.07f + layer * 0.035f) * wobble, alpha * (0.28f - layer * 0.12f), 24);
                if ((i & 1) == 0) drawRing(distortion, matrix, y, r * 0.36f * wobble * tear, alpha * 0.065f, 24);
            }
        }

        private void renderSpecialHellField(VertexConsumer energy, VertexConsumer distortion, Matrix4f matrix, float t) {
            float build = detonationTick <= 0 ? 1.0f : Mth.clamp(t / Math.max(1.0f, detonationTick - 28.0f), 0.0f, 1.0f);
            float compression = t > detonationTick - 32.0f && t < detonationTick
                    ? 1.0f - Mth.clamp((detonationTick - t) / 32.0f, 0.0f, 1.0f) : 0.0f;
            float after = t - detonationTick;
            float baseRadius = Mth.lerp(compression * compression, radius, radius * 0.36f);
            float alphaScale = ClientShaderCompat.shellAlphaMultiplier();

            if (after < 0.0f) {
                renderSpecialHellDomain(energy, distortion, matrix, t, build, compression, baseRadius, alphaScale);
                return;
            }

            renderSpecialHellDomain(energy, distortion, matrix, t, 1.0f, 1.0f, radius * 0.32f, alphaScale * Mth.clamp(1.0f - after / 34.0f, 0.0f, 1.0f));
            renderSpecialHellDetonation(energy, distortion, matrix, after, alphaScale);
            renderSpecialHellAftermath(energy, distortion, matrix, after, alphaScale);
        }

        private void renderSpecialHellDomain(VertexConsumer energy, VertexConsumer distortion, Matrix4f matrix,
                                             float t, float build, float compression, float r, float alphaScale) {
            float ringAlpha = 0.30f * build * alphaScale;
            drawRing(energy, matrix, -1.18f, r, ringAlpha, 96);
            drawRing(energy, matrix, -1.10f, r * 0.985f, ringAlpha * 0.72f, 96);
            drawRing(energy, matrix, -1.02f, r * 1.035f, ringAlpha * 0.62f, 96);
            drawRing(distortion, matrix, -1.08f, r * 1.08f, 0.11f * build * alphaScale, 84);

            for (int i = 0; i < 6; i++) {
                float layer = i / 5.0f;
                float spin = (i % 2 == 0 ? 1.0f : -1.0f) * t * (0.006f + i * 0.0018f);
                float rr = r * (0.18f + layer * 0.13f) * (1.0f - compression * 0.18f);
                drawOffsetRing(energy, matrix, -0.75f + i * 0.22f, rr, spin, 0.13f * build * (1.0f - layer * 0.08f) * alphaScale, 72);
            }

            int threads = 28;
            float skyHeight = 164.0f + 24.0f * Mth.sin(t * 0.018f);
            for (int i = 0; i < threads; i++) {
                double angle = i * Math.PI * 2.0D / threads + t * 0.004D * (i % 2 == 0 ? 1.0D : -1.0D);
                double bend = Mth.lerp(compression, 0.82D, 0.18D);
                Vec3 bottom = new Vec3(Math.cos(angle) * r, -0.6D, Math.sin(angle) * r);
                Vec3 top = new Vec3(Math.cos(angle + 0.18D) * r * bend, skyHeight * (0.74D + (i % 5) * 0.055D), Math.sin(angle + 0.18D) * r * bend);
                Vec3 side = new Vec3(Math.cos(angle + Math.PI * 0.5D), 0.0D, Math.sin(angle + Math.PI * 0.5D));
                float pulse = 0.55f + 0.45f * Mth.sin(t * 0.13f + i * 1.7f);
                drawLineQuad(energy, matrix, bottom, top, side, 0.07f + pulse * 0.07f, 0.95f, 0.03f, 0.035f, (0.10f + pulse * 0.07f) * build * alphaScale);
                if ((i & 3) == 0) {
                    drawLineQuad(distortion, matrix, bottom, top, side, 0.30f, 0.85f, 0.03f, 0.035f, 0.035f * build * alphaScale);
                }
            }

            float corePulse = 0.74f + 0.26f * Mth.sin(t * 0.27f);
            drawSphereAt(energy, matrix, new Vec3(0.0D, 2.4D + compression * 3.6D, 0.0D),
                    2.4f + compression * 5.5f + corePulse * 1.4f, 1.0f, 0.22f, 0.15f, 0.34f * build * alphaScale, 18, 9);
            drawSphereAt(distortion, matrix, new Vec3(0.0D, 10.0D + compression * 15.0D, 0.0D),
                    r * (0.52f - compression * 0.22f), 0.9f, 0.04f, 0.035f, 0.045f * build * alphaScale, 18, 8);

            for (int i = 0; i < 10; i++) {
                float y = 18.0f + i * 13.0f;
                float hazeR = r * (0.18f + i * 0.035f) * (1.0f - compression * 0.35f);
                drawOffsetRing(distortion, matrix, y, hazeR, t * 0.01f + i, 0.025f * build * alphaScale, 48);
            }
        }

        private void renderSpecialHellDetonation(VertexConsumer energy, VertexConsumer distortion, Matrix4f matrix,
                                                 float after, float alphaScale) {
            float ignition = Mth.clamp(1.0f - after / 4.0f, 0.0f, 1.0f);
            if (ignition > 0.0f) {
                drawSphereAt(energy, matrix, new Vec3(0.0D, 3.0D, 0.0D),
                        radius * (0.08f + (1.0f - ignition) * 0.24f), 1.0f, 0.82f, 0.70f, ignition * 0.46f * alphaScale, 18, 8);
                drawRing(energy, matrix, -1.0f, radius * (0.18f + after * 0.08f), ignition * 0.56f * alphaScale, 72);
            }

            float pillarFade = Mth.clamp(1.0f - after / 92.0f, 0.0f, 1.0f);
            if (pillarFade > 0.0f) {
                float height = 205.0f;
                int rings = 46;
                for (int i = 0; i < rings; i++) {
                    float layer = i / (float) (rings - 1);
                    float y = layer * height;
                    float tear = 0.82f + 0.22f * Mth.sin(after * 0.55f + i * 1.44f) + 0.08f * Mth.sin(i * 4.1f);
                    float outward = 1.0f + Mth.clamp(after / 42.0f, 0.0f, 1.0f) * 0.62f * (1.0f - layer * 0.45f);
                    drawRing(energy, matrix, y, radius * (0.050f + layer * 0.035f) * tear * outward, pillarFade * (0.26f - layer * 0.12f) * alphaScale, 30);
                    drawRing(energy, matrix, y, radius * (0.16f + layer * 0.075f) * tear * outward, pillarFade * (0.14f - layer * 0.08f) * alphaScale, 36);
                    if ((i & 1) == 0) drawRing(distortion, matrix, y, radius * 0.30f * tear * outward, pillarFade * 0.052f * alphaScale, 28);
                }
            }

            if (after < 70.0f) {
                float u = 1.0f - (float) Math.pow(1.0f - Mth.clamp(after / 70.0f, 0.0f, 1.0f), 2.55f);
                float domeR = Mth.lerp(u, radius * 0.18f, radius * 1.08f);
                drawHemisphere(energy, matrix, domeR, 0.17f * (1.0f - u) * alphaScale, 38, 12);
                drawHemisphereWire(energy, matrix, domeR * 1.012f, 0.36f * (1.0f - u) * alphaScale, 44, 11);
                drawHemisphereWire(distortion, matrix, domeR * 0.90f, 0.07f * (1.0f - u) * alphaScale, 34, 8);
            }

            if (after < 58.0f) {
                float u = 1.0f - (float) Math.pow(1.0f - Mth.clamp(after / 58.0f, 0.0f, 1.0f), 3.0f);
                drawRing(energy, matrix, -1.22f, Mth.lerp(u, radius * 0.22f, radius * 1.78f), (1.0f - u) * 0.44f * alphaScale, 96);
                drawRing(distortion, matrix, -1.18f, Mth.lerp(u, radius * 0.25f, radius * 1.95f), (1.0f - u) * 0.09f * alphaScale, 96);
            }
        }

        private void renderSpecialHellAftermath(VertexConsumer energy, VertexConsumer distortion, Matrix4f matrix,
                                                float after, float alphaScale) {
            if (after < 42.0f) return;
            float u = Mth.clamp((after - 42.0f) / 86.0f, 0.0f, 1.0f);
            float alpha = (1.0f - u) * 0.18f * alphaScale;
            if (alpha <= 0.01f) return;
            float stemHeight = 86.0f + u * 24.0f;
            for (int i = 0; i < 12; i++) {
                float layer = i / 11.0f;
                float y = layer * stemHeight;
                float r = radius * (0.055f + layer * 0.085f) * (0.86f + 0.12f * Mth.sin(after * 0.08f + i));
                drawRing(energy, matrix, y, r, alpha * (0.75f - layer * 0.22f), 34);
            }
            for (int i = 0; i < 8; i++) {
                float layer = i / 7.0f;
                float cap = Mth.sin(layer * Mth.PI);
                float y = 74.0f + layer * 42.0f + u * 18.0f;
                float curl = i > 4 ? 0.24f : 0.0f;
                float r = radius * (0.22f + cap * 0.52f + curl + u * 0.14f);
                drawOffsetRing(energy, matrix, y, r, after * 0.012f + i, alpha * (0.95f - layer * 0.08f), 44);
                if ((i & 1) == 0) drawOffsetRing(distortion, matrix, y + 0.6f, r * 1.08f, after * -0.008f + i, alpha * 0.24f, 40);
            }
        }

        private void drawSphereAt(VertexConsumer consumer, Matrix4f matrix, Vec3 center, float r, float red, float green,
                                  float blue, float alpha, int segments, int rings) {
            if (alpha <= 0.0f || r <= 0.0f) return;
            for (int lat = 0; lat < rings; lat++) {
                double p0 = -Math.PI * 0.5D + Math.PI * lat / rings;
                double p1 = -Math.PI * 0.5D + Math.PI * (lat + 1) / rings;
                for (int lon = 0; lon < segments; lon++) {
                    double a0 = Math.PI * 2.0D * lon / segments;
                    double a1 = Math.PI * 2.0D * (lon + 1) / segments;
                    sphereVertexAt(consumer, matrix, center, r, p0, a0, red, green, blue, alpha);
                    sphereVertexAt(consumer, matrix, center, r, p0, a1, red, green, blue, alpha);
                    sphereVertexAt(consumer, matrix, center, r, p1, a1, red, green, blue, alpha);
                    sphereVertexAt(consumer, matrix, center, r, p1, a0, red, green, blue, alpha);
                }
            }
        }

        private void sphereVertexAt(VertexConsumer consumer, Matrix4f matrix, Vec3 center, float r, double pitch, double yaw,
                                    float red, float green, float blue, float alpha) {
            consumer.vertex(matrix,
                            (float) (center.x + Math.cos(pitch) * Math.cos(yaw) * r),
                            (float) (center.y + Math.sin(pitch) * r),
                            (float) (center.z + Math.cos(pitch) * Math.sin(yaw) * r))
                    .color(red, green, blue, alpha).endVertex();
        }

        private void drawHemisphere(VertexConsumer consumer, Matrix4f matrix, float r, float alpha, int segments, int rings) {
            if (alpha <= 0.0f || r <= 0.0f) return;
            for (int lat = 0; lat < rings; lat++) {
                double p0 = (Math.PI * 0.5D) * lat / rings;
                double p1 = (Math.PI * 0.5D) * (lat + 1) / rings;
                for (int lon = 0; lon < segments; lon++) {
                    double a0 = Math.PI * 2.0D * lon / segments;
                    double a1 = Math.PI * 2.0D * (lon + 1) / segments;
                    sphereVertex(consumer, matrix, r, p0, a0, 0.98f, 0.045f, 0.04f, alpha * 0.72f);
                    sphereVertex(consumer, matrix, r, p0, a1, 1.0f, 0.18f, 0.12f, alpha * 0.72f);
                    sphereVertex(consumer, matrix, r, p1, a1, 1.0f, 0.76f, 0.58f, alpha * 0.36f);
                    sphereVertex(consumer, matrix, r, p1, a0, 0.98f, 0.045f, 0.04f, alpha * 0.72f);
                }
            }
        }

        private void drawHemisphereWire(VertexConsumer consumer, Matrix4f matrix, float r, float alpha, int segments, int rings) {
            if (alpha <= 0.0f || r <= 0.0f) return;
            for (int lat = 1; lat <= rings; lat++) {
                float pitch = (Mth.HALF_PI * lat) / rings;
                float y = Mth.sin(pitch) * r;
                float rr = Mth.cos(pitch) * r;
                drawOffsetRing(consumer, matrix, y, rr, lat * 0.09f, alpha * (0.42f + 0.58f * lat / rings), segments);
            }
            int spokes = 12;
            for (int i = 0; i < spokes; i++) {
                double angle = Math.PI * 2.0D * i / spokes;
                Vec3 side = new Vec3(-Math.sin(angle), 0.0D, Math.cos(angle));
                Vec3 previous = new Vec3(Math.cos(angle) * r, 0.0D, Math.sin(angle) * r);
                for (int lat = 1; lat <= rings; lat++) {
                    float pitch = (Mth.HALF_PI * lat) / rings;
                    Vec3 next = new Vec3(Math.cos(angle) * Mth.cos(pitch) * r,
                            Mth.sin(pitch) * r,
                            Math.sin(angle) * Mth.cos(pitch) * r);
                    drawLineQuad(consumer, matrix, previous, next, side, Math.max(0.035f, r * 0.0025f),
                            1.0f, 0.62f, 0.46f, alpha * 0.34f);
                    previous = next;
                }
            }
        }

        private void drawSphere(VertexConsumer consumer, Matrix4f matrix, float r, float red, float green, float blue,
                                float alpha, int segments, int rings) {
            if (alpha <= 0.0f) return;
            for (int lat = 0; lat < rings; lat++) {
                double p0 = -Math.PI * 0.5D + Math.PI * lat / rings;
                double p1 = -Math.PI * 0.5D + Math.PI * (lat + 1) / rings;
                for (int lon = 0; lon < segments; lon++) {
                    double a0 = Math.PI * 2.0D * lon / segments;
                    double a1 = Math.PI * 2.0D * (lon + 1) / segments;
                    sphereVertex(consumer, matrix, r, p0, a0, red, green, blue, alpha);
                    sphereVertex(consumer, matrix, r, p0, a1, red, green, blue, alpha);
                    sphereVertex(consumer, matrix, r, p1, a1, red, green, blue, alpha);
                    sphereVertex(consumer, matrix, r, p1, a0, red, green, blue, alpha);
                }
            }
        }

        private void sphereVertex(VertexConsumer consumer, Matrix4f matrix, float r, double pitch, double yaw,
                                  float red, float green, float blue, float alpha) {
            consumer.vertex(matrix,
                            (float) (Math.cos(pitch) * Math.cos(yaw)) * r,
                            (float) Math.sin(pitch) * r,
                            (float) (Math.cos(pitch) * Math.sin(yaw)) * r)
                    .color(red, green, blue, alpha).endVertex();
        }

        private void drawRing(VertexConsumer consumer, Matrix4f matrix, float y, float r, float alpha, int segments) {
            if (alpha <= 0.0f || r <= 0.0f) return;
            float width = Math.max(0.035f, r * 0.018f);
            for (int i = 0; i < segments; i++) {
                double a0 = i * Math.PI * 2.0D / segments;
                double a1 = (i + 1) * Math.PI * 2.0D / segments;
                ringVertex(consumer, matrix, a0, r - width, y, 0.95f, 0.03f, 0.035f, alpha);
                ringVertex(consumer, matrix, a1, r - width, y, 0.95f, 0.03f, 0.035f, alpha);
                ringVertex(consumer, matrix, a1, r + width, y, 1.0f, 0.80f, 0.64f, alpha * 0.7f);
                ringVertex(consumer, matrix, a0, r + width, y, 1.0f, 0.80f, 0.64f, alpha * 0.7f);
            }
        }

        private void drawOffsetRing(VertexConsumer consumer, Matrix4f matrix, float y, float r, float rotation,
                                    float alpha, int segments) {
            if (alpha <= 0.0f || r <= 0.0f) return;
            float width = Math.max(0.035f, r * 0.015f);
            for (int i = 0; i < segments; i++) {
                double a0 = rotation + i * Math.PI * 2.0D / segments;
                double a1 = rotation + (i + 1) * Math.PI * 2.0D / segments;
                ringVertex(consumer, matrix, a0, r - width, y, 0.82f, 0.0f, 0.025f, alpha);
                ringVertex(consumer, matrix, a1, r - width, y, 0.82f, 0.0f, 0.025f, alpha);
                ringVertex(consumer, matrix, a1, r + width, y, 1.0f, 0.70f, 0.52f, alpha * 0.66f);
                ringVertex(consumer, matrix, a0, r + width, y, 1.0f, 0.70f, 0.52f, alpha * 0.66f);
            }
        }

        private void ringVertex(VertexConsumer consumer, Matrix4f matrix, double angle, float r, float y,
                                float red, float green, float blue, float alpha) {
            consumer.vertex(matrix, (float) Math.cos(angle) * r, y, (float) Math.sin(angle) * r)
                    .color(red, green, blue, alpha).endVertex();
        }

        private void drawLineQuad(VertexConsumer consumer, Matrix4f matrix, Vec3 start, Vec3 end, Vec3 side,
                                  float halfWidth, float red, float green, float blue, float alpha) {
            if (alpha <= 0.0f || halfWidth <= 0.0f) return;
            Vec3 s = side.normalize().scale(halfWidth);
            consumer.vertex(matrix, (float) (start.x + s.x), (float) (start.y + s.y), (float) (start.z + s.z)).color(red, green, blue, alpha).endVertex();
            consumer.vertex(matrix, (float) (end.x + s.x), (float) (end.y + s.y), (float) (end.z + s.z)).color(red, green, blue, alpha).endVertex();
            consumer.vertex(matrix, (float) (end.x - s.x), (float) (end.y - s.y), (float) (end.z - s.z)).color(red, green, blue, alpha).endVertex();
            consumer.vertex(matrix, (float) (start.x - s.x), (float) (start.y - s.y), (float) (start.z - s.z)).color(red, green, blue, alpha).endVertex();
        }

        private float red(float value) {
            return deathProfile ? Math.min(1.0f, value * 1.08f) : value;
        }

        private float redBlue(float value) {
            return deathProfile ? value * 0.48f : value;
        }
    }
}
