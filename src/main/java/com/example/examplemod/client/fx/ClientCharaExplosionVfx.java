package com.example.examplemod.client.fx;

import com.example.examplemod.Determinant;
import com.example.examplemod.client.cutscene.CinematicInputLock;
import com.example.examplemod.client.cutscene.CutsceneCameraEntity;
import com.example.examplemod.client.gui.ClientScreenOverlayGuard;
import com.example.examplemod.client.hud.CharaImpactFrameOverlay;
import com.example.examplemod.network.CharaExplosionS2CPacket;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientCharaExplosionVfx {

    private static final int MAX_ACTIVE = 1;
    private static final List<ExplosionInstance> ACTIVE = new ArrayList<>();
    private static final DustParticleOptions RED_CORE = new DustParticleOptions(new Vector3f(1.0f, 0.05f, 0.04f), 1.8f);
    private static final DustParticleOptions RED_SOFT = new DustParticleOptions(new Vector3f(0.55f, 0.02f, 0.02f), 1.3f);
    private static final DustParticleOptions WHITE_HOT = new DustParticleOptions(new Vector3f(1.0f, 0.82f, 0.72f), 2.2f);
    private static final DustParticleOptions BLACK_RED = new DustParticleOptions(new Vector3f(0.08f, 0.0f, 0.0f), 1.7f);
    private static Boolean shaderModLoaded;

    private ClientCharaExplosionVfx() {}

    private static boolean externalShaderPipelineLikelyActive() {
        if (shaderModLoaded == null) {
            shaderModLoaded = ModList.get().isLoaded("oculus");
        }
        return shaderModLoaded;
    }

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

        if (isCinematicKind(packet.kind())) clearActive();
        while (ACTIVE.size() >= MAX_ACTIVE) ACTIVE.remove(0);
        ACTIVE.add(new ExplosionInstance(mc, packet.kind(), center, packet.radius(), packet.intensity(),
                packet.durationTicks(), packet.detonationTick(), packet.seed(), lod));
    }

    private static void clearActive() {
        for (ExplosionInstance instance : ACTIVE) {
            instance.finish(Minecraft.getInstance());
        }
        ACTIVE.clear();
    }

    public static boolean isDevTestActive() {
        return isCinematicActive();
    }

    public static boolean isCinematicActive() {
        for (ExplosionInstance instance : ACTIVE) {
            if (instance.isCinematic() && instance.age <= instance.duration) return true;
        }
        return false;
    }

    private static boolean isCinematicKind(CharaExplosionS2CPacket.Kind kind) {
        return kind == CharaExplosionS2CPacket.Kind.DEV_TEST || kind == CharaExplosionS2CPacket.Kind.DEATH_REFUSAL;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            clearActive();
            return;
        }

        Iterator<ExplosionInstance> it = ACTIVE.iterator();
        while (it.hasNext()) {
            ExplosionInstance instance = it.next();
            instance.tick(mc);
            if (instance.age > instance.duration) {
                instance.finish(mc);
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (ACTIVE.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer energyConsumer = buffers.getBuffer(LocalCharaRenderTypes.energyAdditive());
        VertexConsumer distortionConsumer = buffers.getBuffer(LocalCharaRenderTypes.localDistortion());

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        for (ExplosionInstance instance : ACTIVE) {
            if (instance.isCinematic()) {
                instance.renderCinematic(pose, energyConsumer, distortionConsumer, event.getPartialTick(), camera);
            }
        }
        buffers.endBatch();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        float shake = 0.0f;
        float yawAdd = 0.0f;
        float pitchAdd = 0.0f;
        float rollAdd = 0.0f;
        for (ExplosionInstance instance : ACTIVE) {
            if (instance.isCinematic()) {
                float[] offsets = instance.cameraShakeOffsets();
                yawAdd += offsets[0];
                pitchAdd += offsets[1];
                rollAdd += offsets[2];
                continue;
            }
            if (instance.age >= instance.detTick) {
                int after = instance.age - instance.detTick;
                if (after <= 32) {
                    float t = 1.0f - after / 32.0f;
                    shake = Math.max(shake, t * instance.intensity * instance.lod * 0.18f);
                }
            }
        }
        if (shake > 0.001f) {
            RandomSource random = RandomSource.create(Minecraft.getInstance().player == null ? 0L : Minecraft.getInstance().player.tickCount * 31L);
            yawAdd += (random.nextFloat() - 0.5f) * shake;
            pitchAdd += (random.nextFloat() - 0.5f) * shake;
            rollAdd += (random.nextFloat() - 0.5f) * shake * 0.35f;
        }
        if (Math.abs(yawAdd) <= 0.0001f && Math.abs(pitchAdd) <= 0.0001f && Math.abs(rollAdd) <= 0.0001f) return;
        event.setYaw(event.getYaw() + yawAdd);
        event.setPitch(event.getPitch() + pitchAdd);
        event.setRoll(event.getRoll() + rollAdd);
    }

    @SubscribeEvent
    public static void onOverlay(RenderGuiOverlayEvent.Post event) {
        float darkness = 0.0f;
        float flash = 0.0f;
        boolean devFlash = false;
        if (ClientScreenOverlayGuard.disableAllScreenOverlays) return;
        for (ExplosionInstance instance : ACTIVE) {
            if (instance.isCinematic()) {
                if (instance.age < 70) darkness = Math.max(darkness, 50.0f / 255.0f);
                else if (instance.age < instance.detTick) darkness = Math.max(darkness, 70.0f / 255.0f);
                int delta = Math.abs(instance.age - instance.detTick);
                if (delta <= 2) {
                    flash = Math.max(flash, 1.0f - delta / 3.0f);
                    devFlash = true;
                }
            } else {
                if (instance.age < instance.quietTicks + instance.implosionTicks) {
                    darkness = Math.max(darkness, 0.16f * instance.intensity * instance.lod / 3.0f);
                }
                int delta = Math.abs(instance.age - instance.detTick);
                if (delta <= 2) flash = Math.max(flash, (1.0f - delta / 3.0f) * 0.45f * instance.intensity);
            }
        }
        int w = event.getWindow().getGuiScaledWidth();
        int h = event.getWindow().getGuiScaledHeight();
        if (darkness > 0.01f) {
            int a = Mth.clamp((int) (darkness * 255.0f), 0, 70);
            if (!isCinematicActive()) {
                event.getGuiGraphics().fill(0, 0, w, h, (ClientScreenOverlayGuard.capAlpha(a) << 24));
            }
        }
        if (flash > 0.01f) {
            int a = devFlash ? Mth.clamp((int) (flash * 85.0f), 0, 85) : Mth.clamp((int) (flash * 180.0f), 0, 210);
            if (devFlash) {
                event.getGuiGraphics().fill(0, 0, w, h, ClientScreenOverlayGuard.cappedArgb(a, 0xFFF4F0));
            } else {
                event.getGuiGraphics().fill(0, 0, w, h, ClientScreenOverlayGuard.cappedArgb(a, 0xFFFFFF));
            }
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
        final boolean deathProfile;
        final int quietTicks;
        final int implosionTicks;
        final int compressionTicks;
        final int detTick;
        final List<Debris> debris = new ArrayList<>();
        final List<ImplosionRay> rays = new ArrayList<>();
        CutsceneCameraEntity cameraEntity;
        Entity oldCameraEntity;
        Vec3 anchorFeet;
        Vec3 anchorChest;
        float anchorYaw;
        boolean finished;
        boolean detonationImpactFrameFired;
        int age;

        ExplosionInstance(Minecraft mc, CharaExplosionS2CPacket.Kind kind, Vec3 center, float radius, float intensity,
                          int duration, int detonationTick, long seed, int lod) {
            this.kind = kind;
            this.center = center;
            this.deathProfile = kind == CharaExplosionS2CPacket.Kind.DEATH_REFUSAL;
            this.radius = isCinematicKind(kind) ? Math.max(32.0f, radius) : Math.max(1.0f, radius);
            this.intensity = Math.max(0.05f, intensity);
            this.duration = isCinematicKind(kind) ? Math.max(220, duration) : Math.max(30, duration);
            this.seed = seed;
            this.lod = Math.max(1, lod);
            this.quietTicks = isCinematicKind(kind) ? 20 : 9;
            this.implosionTicks = isCinematicKind(kind) ? 85 : kind == CharaExplosionS2CPacket.Kind.VOID_LINE ? 20 : 34;
            this.compressionTicks = isCinematicKind(kind) ? 17 : 6;
            this.detTick = detonationTick >= 0 ? detonationTick : quietTicks + implosionTicks + compressionTicks;
            if (isCinematic()) {
                sampleDebris(mc);
                sampleRays();
                startCamera(mc);
            }
        }

        boolean isDev() {
            return kind == CharaExplosionS2CPacket.Kind.DEV_TEST;
        }

        boolean isCinematic() {
            return isCinematicKind(kind);
        }

        private float red(float value) {
            return deathProfile ? Math.min(1.0f, value * 1.08f) : value;
        }

        private float green(float value) {
            return deathProfile ? value * 0.22f : value;
        }

        private float blue(float value) {
            return deathProfile ? value * 0.28f : value;
        }

        private float shellAlpha(float value) {
            float shader = ClientShaderCompat.shellAlphaMultiplier();
            return value * shader * (deathProfile ? 0.62f : 0.86f);
        }

        private float rimAlpha(float value) {
            float shader = ClientShaderCompat.shellAlphaMultiplier();
            return value * shader * (deathProfile ? 1.05f : 1.0f);
        }

        void finish(Minecraft mc) {
            if (finished) return;
            finished = true;
            if (isCinematic()) {
                CinematicInputLock.stop();
            }
            if (mc != null && cameraEntity != null) {
                if (mc.getCameraEntity() == cameraEntity) {
                    if (oldCameraEntity != null) mc.setCameraEntity(oldCameraEntity);
                    else if (mc.player != null) mc.setCameraEntity(mc.player);
                }
                cameraEntity.discard();
                cameraEntity = null;
                oldCameraEntity = null;
            }
        }

        private void startCamera(Minecraft mc) {
            LocalPlayer player = mc.player;
            if (player == null || mc.level == null) return;
            anchorFeet = player.position();
            anchorChest = anchorFeet.add(0.0D, player.getBbHeight() * 0.62D, 0.0D);
            anchorYaw = player.getYRot();
            CinematicInputLock.start(duration + 10);
            oldCameraEntity = mc.getCameraEntity();
            cameraEntity = CutsceneCameraEntity.createClientCamera();
            if (cameraEntity != null) {
                mc.setCameraEntity(cameraEntity);
                updateCamera(mc, 0.0f);
            }
        }

        private void updateCamera(Minecraft mc, float partialTick) {
            if (!isCinematic() || cameraEntity == null || anchorChest == null) return;
            float t = age + partialTick;
            float baseYaw = anchorYaw + 180.0f;
            float distance;
            float height;
            float orbit;
            float side = 0.0f;

            if (t < 20.0f) {
                float u = smooth(t / 20.0f);
                distance = Mth.lerp(u, 14.0f, 12.0f);
                height = Mth.lerp(u, 5.8f, 5.0f);
                orbit = 0.0f;
            } else if (t < 55.0f) {
                float u = smooth((t - 20.0f) / 35.0f);
                distance = Mth.lerp(u, 13.5f, 9.0f);
                height = Mth.lerp(u, 5.4f, 4.3f);
                orbit = Mth.lerp(u, -8.0f, 18.0f);
            } else if (t < 105.0f) {
                float u = smooth((t - 55.0f) / 50.0f);
                distance = Mth.lerp(u, 12.0f, 16.0f);
                height = Mth.lerp(u, 5.0f, 7.2f);
                orbit = Mth.lerp(u, 18.0f, 134.0f);
                side = Mth.sin(t * 0.18f) * 0.8f;
            } else if (t < 122.0f) {
                float u = smooth((t - 105.0f) / 17.0f);
                distance = Mth.lerp(u, 7.5f, 4.2f);
                height = Mth.lerp(u, -0.95f, 0.45f);
                orbit = 150.0f;
            } else if (t < 140.0f) {
                float u = 1.0f - (float) Math.pow(1.0f - Mth.clamp((t - 122.0f) / 18.0f, 0.0f, 1.0f), 3.0f);
                distance = Mth.lerp(u, 11.0f, 30.0f);
                height = Mth.lerp(u, 5.0f, 15.0f);
                orbit = Mth.lerp(u, 154.0f, 176.0f);
            } else if (t < 170.0f) {
                float u = smooth((t - 140.0f) / 30.0f);
                distance = Mth.lerp(u, 32.0f, 45.0f);
                height = Mth.lerp(u, 16.0f, 25.0f);
                orbit = Mth.lerp(u, 176.0f, 205.0f);
            } else {
                float u = smooth((t - 170.0f) / 50.0f);
                distance = Mth.lerp(u, 45.0f, 20.0f);
                height = Mth.lerp(u, 25.0f, 7.0f);
                orbit = Mth.lerp(u, 205.0f, 360.0f);
            }

            float yaw = baseYaw + orbit;
            Vec3 back = dirFromYaw(yaw).scale(distance);
            Vec3 right = dirFromYaw(yaw + 90.0f).scale(side);
            Vec3 pos = anchorChest.add(back).add(right).add(0.0D, height, 0.0D);
            if (t >= 122.0f && t < 124.0f) {
                pos = pos.add(dirFromYaw(yaw).scale(5.0D));
            }
            setCameraPose(cameraEntity, pos, anchorChest.add(0.0D, t < 105.0f ? 0.0D : 0.7D, 0.0D));
        }

        private void setCameraPose(CutsceneCameraEntity cam, Vec3 pos, Vec3 target) {
            cam.setPos(pos.x, pos.y, pos.z);
            cam.xo = pos.x;
            cam.yo = pos.y;
            cam.zo = pos.z;
            Vec3 delta = target.subtract(pos);
            double flat = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
            float yaw = (float) (Mth.atan2(delta.z, delta.x) * (180.0D / Math.PI)) - 90.0f;
            float pitch = (float) (-(Mth.atan2(delta.y, flat) * (180.0D / Math.PI)));
            cam.setYRot(yaw);
            cam.setXRot(pitch);
            cam.yRotO = yaw;
            cam.xRotO = pitch;
        }

        private float[] cameraShakeOffsets() {
            if (!isCinematic()) return new float[] {0.0f, 0.0f, 0.0f};
            float t = age;
            float amp = 0.0f;
            if (t >= 55.0f && t < 105.0f) {
                amp = Mth.lerp((t - 55.0f) / 50.0f, 0.03f, 0.25f);
            } else if (t >= 118.0f && t < 122.0f) {
                amp = 0.08f;
            } else if (t == 122.0f) {
                amp = 4.2f;
            } else if (t > 122.0f && t < 170.0f) {
                amp = 1.0f * (1.0f - (t - 122.0f) / 48.0f);
            } else if (t >= 170.0f && t < 205.0f) {
                amp = 0.18f * (1.0f - (t - 170.0f) / 35.0f);
            }
            if (amp <= 0.0f) return new float[] {0.0f, 0.0f, 0.0f};
            float slow = Mth.sin(t * 0.47f + seed * 0.001f);
            float fast = Mth.sin(t * 2.91f + 1.7f);
            return new float[] {
                    (slow * 0.7f + fast * 0.3f) * amp,
                    Mth.cos(t * 0.39f + 2.4f) * amp * 0.42f,
                    Mth.sin(t * 0.31f) * amp * 0.28f
            };
        }

        private Vec3 dirFromYaw(float yawDeg) {
            double r = Math.toRadians(yawDeg);
            return new Vec3(-Math.sin(r), 0.0D, Math.cos(r));
        }

        void tick(Minecraft mc) {
            if (mc.level == null) return;
            if (isCinematic()) {
                tickCinematic(mc);
            } else {
                tickLegacy(mc);
            }
            age++;
        }

        private void tickCinematic(Minecraft mc) {
            RandomSource random = RandomSource.create(seed + age * 341873128712L);
            updateCamera(mc, 0.0f);
            playStagedSound(mc);
            ClientLodestoneVfxTest.triggerCinematicAccent(mc.level, center, age, lod, deathProfile);
            ClientPhotonVfxAccents.triggerCinematicAccent(mc.level, center, age, deathProfile);
            if (age < 20) {
                if ((age & 3) == 0) spawnCore(mc, random, lod, radius * 0.05f, RED_SOFT);
                return;
            }

            if (age < 105) {
                if ((age & 1) == 0) spawnInwardRing(mc, random, implosionRadiusFor(0, age), 8 * lod, RED_SOFT);
                if ((age & 3) == 0) spawnInwardStreaks(mc, random, Math.max(4.0f, implosionRadiusFor(1, age)), 2 + lod);
                if ((age & 5) == 0) spawnCore(mc, random, lod, radius * 0.04f, RED_CORE);
                return;
            }

            if (age < 122) {
                if ((age & 1) == 0) spawnCore(mc, random, 2 * lod, radius * 0.025f, WHITE_HOT);
                return;
            }

            int after = age - 122;
            if (after == 0) {
                spawnSphere(mc, random, radius * 1.2f, 6 * lod, WHITE_HOT);
                spawnGroundRing(mc, random, radius * 0.55f, 12 * lod, RED_CORE, 0.18D);
            }
            if (after < 48 && (age & 1) == 0) spawnColumn(mc, random, 2 * lod, after);
            if (after < 52 && (age & 1) == 0) spawnGroundRing(mc, random, radius * (0.42f + after * 0.135f), 7 * lod, RED_SOFT, 0.09D);
            if (after > 48 && age < 220 && (age & 1) == 0) spawnMushroomSmoke(mc, random, after, 2 + lod);
        }

        private void playStagedSound(Minecraft mc) {
            if (mc.level == null) return;
            if (age == 0) {
                mc.level.playLocalSound(center.x, center.y, center.z, SoundEvents.AMBIENT_CAVE.value(), SoundSource.PLAYERS, 0.45f, 0.55f, false);
            } else if (age == 55) {
                mc.level.playLocalSound(center.x, center.y, center.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.1f, 0.45f, false);
            } else if (age == 105) {
                mc.level.playLocalSound(center.x, center.y, center.z, SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.8f, 0.25f, false);
            } else if (age == 122) {
                if (deathProfile && !detonationImpactFrameFired) {
                    detonationImpactFrameFired = true;
                    CharaImpactFrameOverlay.triggerWhiteCrimson(2, 82);
                    ClientCharaCinematicVfx.playCharaImpact(center, radius * 0.38f, 2.2f, true);
                }
                mc.level.playLocalSound(center.x, center.y, center.z, SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 3.0f, 0.35f, false);
                mc.level.playLocalSound(center.x, center.y, center.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 4.0f, 0.42f, false);
                mc.level.playLocalSound(center.x, center.y, center.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 2.7f, 0.55f, false);
            } else if (age == 170) {
                mc.level.playLocalSound(center.x, center.y, center.z, SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, 0.65f, 0.75f, false);
            }
        }

        private void tickLegacy(Minecraft mc) {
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
                if (after > 18) spawnAftermath(mc, random, Math.min(cap, 8 * lod));
                if (after == 9 || after == 17) spawnGroundRing(mc, random, radius * (1.0f + after * 0.05f), Math.min(cap, 18 * lod), RED_SOFT, 0.01D);
            }
        }

        private void renderCinematic(PoseStack pose, VertexConsumer energyConsumer, VertexConsumer distortionConsumer,
                                     float partialTick, Vec3 camera) {
            float t = age + partialTick;
            updateCamera(Minecraft.getInstance(), partialTick);
            pose.pushPose();
            pose.translate(center.x - camera.x, center.y - camera.y, center.z - camera.z);
            Matrix4f matrix = pose.last().pose();
            float cameraDistance = (float) camera.distanceTo(center);
            float distortionStrength = localDistortionStrength(t);

            if (t < 122.0f) {
                if (t >= 20.0f) {
                    drawLocalDistortionShell(distortionConsumer, matrix, t, distortionStrength);
                    drawImplosionSphere(energyConsumer, matrix, t, 0, radius * 1.58f, red(0.74f), green(0.025f), blue(0.025f), shellAlpha(0.105f), true);
                    drawImplosionSphere(energyConsumer, matrix, t, 1, radius * 1.34f, red(0.90f), green(0.035f), blue(0.035f), shellAlpha(0.115f), false);
                    drawImplosionSphere(energyConsumer, matrix, t, 2, radius * 1.11f, red(1.0f), green(0.065f), blue(0.055f), shellAlpha(0.13f), true);
                    drawImplosionSphere(energyConsumer, matrix, t, 3, radius * 0.89f, red(1.0f), green(0.13f), blue(0.10f), shellAlpha(0.14f), false);
                    drawImplosionSphere(energyConsumer, matrix, t, 4, radius * 0.68f, red(1.0f), green(0.25f), blue(0.18f), shellAlpha(0.15f), true);
                    drawImplosionSphere(energyConsumer, matrix, t, 5, radius * 0.50f, red(1.0f), green(0.48f), blue(0.32f), shellAlpha(0.13f), false);
                    drawImplosionSphere(energyConsumer, matrix, t, 6, radius * 0.34f, red(1.0f), green(0.82f), blue(0.62f), shellAlpha(0.115f), false);
                    drawImplosionRays(energyConsumer, matrix, t);
                    drawDistortionRings(distortionConsumer, matrix, t, distortionStrength);
                }
                renderDebris(energyConsumer, matrix, t);
                if (t >= 105.0f) {
                    float pulse = 0.72f + 0.28f * Mth.sin(t * 1.7f);
                    drawLocalDistortionShell(distortionConsumer, matrix, t, distortionStrength * 1.18f);
                    drawSphere(energyConsumer, matrix, 0.48f + pulse * 0.22f, red(1.0f), green(0.92f), blue(0.78f), deathProfile ? 0.48f : 0.62f, 0.70f, 12, 7);
                    drawRingAtY(energyConsumer, matrix, 0.0f, 1.0f + pulse * 0.7f, deathProfile ? 0.16f : 0.22f, 24);
                    if (deathProfile) drawImpactCross(energyConsumer, distortionConsumer, matrix, t, Mth.clamp((t - 105.0f) / 17.0f, 0.0f, 1.0f) * 0.22f);
                }
            } else {
                float after = t - 122.0f;
                if (after < 34.0f) drawLocalDistortionShell(distortionConsumer, matrix, t, localDetonationDistortion(after));
                if (deathProfile && after < 3.0f) drawImpactCross(energyConsumer, distortionConsumer, matrix, t, 1.0f - after / 3.0f);
                drawCoreFlash(energyConsumer, matrix, after);
                if (after < 70.0f) drawPillar(energyConsumer, distortionConsumer, matrix, after);
                if (after < 55.0f) {
                    float u = after / 55.0f;
                    float sphereRadius = Mth.lerp(1.0f - (float) Math.pow(1.0f - u, 2.8f), radius * 0.28f, radius * 2.35f);
                    if (cameraDistance > sphereRadius * 0.92f) {
                        drawSphere(energyConsumer, matrix, sphereRadius, red(1.0f), green(0.09f), blue(0.06f), shellAlpha(0.18f) * (1.0f - u), 0.36f, 20, 12);
                    }
                    drawSphereWire(energyConsumer, matrix, sphereRadius * 1.015f, red(1.0f), green(0.58f), blue(0.38f), rimAlpha(0.34f) * (1.0f - u), 32, 9);
                    if (deathProfile) {
                        drawSphereWire(energyConsumer, matrix, sphereRadius * 0.72f, red(1.0f), green(0.18f), blue(0.12f), rimAlpha(0.20f) * (1.0f - u), 28, 7);
                        drawSphereWire(energyConsumer, matrix, sphereRadius * 1.30f, red(0.85f), green(0.03f), blue(0.04f), rimAlpha(0.14f) * (1.0f - u), 34, 8);
                    }
                    if (cameraDistance > sphereRadius * 0.76f) {
                        drawSphere(energyConsumer, matrix, sphereRadius * 0.80f, red(1.0f), green(0.62f), blue(0.42f), shellAlpha(0.065f) * (1.0f - u), 0.28f, 14, 8);
                    }
                }
                if (after < 62.0f) drawGroundRing(energyConsumer, matrix, radius * (0.35f + after * 0.15f), 0.18f * (1.0f - after / 62.0f), 40);
                renderDebris(energyConsumer, matrix, t);
                if (after >= 48.0f) drawMushroomCloud(energyConsumer, matrix, after);
            }

            pose.popPose();
        }

        private void sampleDebris(Minecraft mc) {
            if (mc.level == null) return;
            RandomSource random = RandomSource.create(seed ^ 0x5F3759DFL);
            int target = lod == 3 ? 40 : lod == 2 ? 24 : 12;
            BlockPos origin = BlockPos.containing(center.x, center.y - 1.5D, center.z);
            int attempts = target * 8;
            for (int i = 0; i < attempts && debris.size() < target; i++) {
                double angle = random.nextDouble() * Math.PI * 2.0D;
                double dist = 3.0D + random.nextDouble() * 17.0D;
                int x = Mth.floor(Math.cos(angle) * dist);
                int z = Mth.floor(Math.sin(angle) * dist);
                BlockPos found = null;
                for (int y = 3; y >= -5; y--) {
                    BlockPos pos = origin.offset(x, y, z);
                    BlockState state = mc.level.getBlockState(pos);
                    if (!state.isAir() && state.getDestroySpeed(mc.level, pos) >= 0.0f) {
                        found = pos;
                        break;
                    }
                }
                if (found == null) continue;
                double dx = found.getX() + 0.5D - center.x;
                double dz = found.getZ() + 0.5D - center.z;
                double baseRadius = Math.sqrt(dx * dx + dz * dz);
                if (baseRadius < 2.8D) continue;
                debris.add(new Debris(
                        Math.atan2(dz, dx),
                        (float) baseRadius,
                        (float) (found.getY() + 0.35D - center.y),
                        0.18f + random.nextFloat() * 0.24f,
                        random.nextFloat() * 0.45f,
                        0.35f + random.nextFloat() * 0.28f,
                        0.03f + random.nextFloat() * 0.05f
                ));
            }
        }

        private void sampleRays() {
            RandomSource random = RandomSource.create(seed ^ 0x17C0FFEEL);
            int count = lod == 3 ? 26 : lod == 2 ? 18 : 10;
            for (int i = 0; i < count; i++) {
                double yaw = random.nextDouble() * Math.PI * 2.0D;
                double pitch = (random.nextDouble() - 0.5D) * 0.85D;
                Vec3 dir = new Vec3(Math.cos(pitch) * Math.cos(yaw), Math.sin(pitch), Math.cos(pitch) * Math.sin(yaw)).normalize();
                rays.add(new ImplosionRay(dir, 0.4f + random.nextFloat() * 0.5f, random.nextFloat() * 0.7f));
            }
        }

        private float implosionRadiusFor(int layer, float t) {
            float start = deathProfile
                    ? radius * (1.68f - layer * 0.205f)
                    : radius * (1.50f - layer * 0.22f);
            float end = 0.62f + layer * 0.14f;
            float u = Mth.clamp((t - 20.0f) / 85.0f, 0.0f, 1.0f);
            float violent = (float) Math.pow(u, 2.75f);
            float beat = Mth.floor(u * 8.0f) / 8.0f;
            float stepped = Mth.lerp(0.42f, violent, beat);
            float spike = compressionSpike(t, 74.0f, 4.0f) * 0.08f + compressionSpike(t, 96.0f, 3.2f) * 0.12f;
            float skip = ((int) (t + layer * 3) % 17 == 0 && t > 55.0f && t < 103.0f) ? 0.035f : 0.0f;
            float p = Mth.clamp(stepped + spike + skip, 0.0f, 1.0f);
            float pulse = 1.0f + Mth.sin(t * (0.23f + layer * 0.04f) + layer) * 0.035f;
            return Mth.lerp(p, start, end) * pulse;
        }

        private float compressionSpike(float t, float centerTick, float width) {
            float d = Math.abs(t - centerTick) / width;
            return d >= 1.0f ? 0.0f : (1.0f - d) * (1.0f - d);
        }

        private float smooth(float v) {
            float x = Mth.clamp(v, 0.0f, 1.0f);
            return x * x * (3.0f - 2.0f * x);
        }

        private void drawImplosionSphere(VertexConsumer consumer, Matrix4f matrix, float t, int layer, float startRadius,
                                         float red, float green, float blue, float alpha, boolean broken) {
            float r = implosionRadiusFor(layer, t);
            float rotate = t * (0.012f + layer * 0.006f);
            int segments = lod == 3 ? 20 : lod == 2 ? 16 : 12;
            int rings = lod == 3 ? 12 : lod == 2 ? 9 : 7;
            Minecraft mc = Minecraft.getInstance();
            Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
            if (camera.distanceTo(center) > r * 0.92f) {
                drawWarpedSphere(consumer, matrix, r, rotate, red, green, blue, alpha, broken, segments, rings, layer);
            }
            drawSphereWire(consumer, matrix, r * 1.01f, Math.min(1.0f, red + 0.12f), Math.min(1.0f, green + 0.08f), Math.min(1.0f, blue + 0.08f), rimAlpha(alpha * 1.12f), segments + 4, rings);
        }

        private void drawWarpedSphere(VertexConsumer consumer, Matrix4f matrix, float r, float rotate, float red, float green,
                                      float blue, float alpha, boolean broken, int segments, int rings, int layer) {
            for (int lat = 0; lat < rings; lat++) {
                for (int lon = 0; lon < segments; lon++) {
                    if (broken && ((lon + lat * 3 + layer) % 7 == 0 || (lon + layer) % 11 == 0)) continue;
                    double p0 = -Math.PI * 0.5D + Math.PI * lat / rings;
                    double p1 = -Math.PI * 0.5D + Math.PI * (lat + 1) / rings;
                    double a0 = rotate + Math.PI * 2.0D * lon / segments;
                    double a1 = rotate + Math.PI * 2.0D * (lon + 1) / segments;
                    warpedSphereVertex(consumer, matrix, r, p0, a0, red, green, blue, alpha, layer);
                    warpedSphereVertex(consumer, matrix, r, p0, a1, red, green, blue, alpha, layer);
                    warpedSphereVertex(consumer, matrix, r, p1, a1, red, green, blue, alpha, layer);
                    warpedSphereVertex(consumer, matrix, r, p1, a0, red, green, blue, alpha, layer);
                }
            }
        }

        private void warpedSphereVertex(VertexConsumer consumer, Matrix4f matrix, float r, double pitch, double yaw,
                                        float red, float green, float blue, float alpha, int layer) {
            float warp = 1.0f + 0.035f * Mth.sin((float) (yaw * 5.0D + pitch * 3.0D + age * 0.18f + layer));
            float x = (float) (Math.cos(pitch) * Math.cos(yaw)) * r * warp;
            float y = (float) Math.sin(pitch) * r * (0.95f + 0.03f * layer) * warp;
            float z = (float) (Math.cos(pitch) * Math.sin(yaw)) * r * warp;
            consumer.vertex(matrix, x, y, z).color(red, green, blue, alpha).endVertex();
        }

        private void drawImplosionRays(VertexConsumer consumer, Matrix4f matrix, float t) {
            float u = Mth.clamp((t - 20.0f) / 85.0f, 0.0f, 1.0f);
            float outer = Mth.lerp((float) Math.pow(u, 2.4f), radius * 1.65f, 2.0f);
            float len = Mth.lerp(u, radius * 0.65f, radius * 0.18f);
            for (int i = 0; i < rays.size(); i++) {
                ImplosionRay ray = rays.get(i);
                Vec3 end = ray.dir.scale(outer * ray.scale);
                Vec3 start = ray.dir.scale(Math.max(1.1f, outer * ray.scale + len));
                float a = (0.20f + 0.20f * Mth.sin(t * 0.19f + ray.phase * 5.0f)) * (1.0f - Mth.clamp((t - 104.0f) / 18.0f, 0.0f, 1.0f));
                drawRay(consumer, matrix, start, end, 0.12f + 0.12f * u, 1.0f, 0.82f, 0.68f, a);
            }
        }

        private float localDistortionStrength(float t) {
            if (t < 20.0f || t >= 122.0f) return 0.0f;
            float rise = Mth.clamp((t - 35.0f) / 87.0f, 0.0f, 1.0f);
            float holdSpike = Mth.clamp((t - 105.0f) / 17.0f, 0.0f, 1.0f);
            float strength = 0.13f + rise * 0.58f + holdSpike * 0.34f;
            strength += compressionSpike(t, 74.0f, 4.0f) * 0.22f;
            strength += compressionSpike(t, 96.0f, 3.2f) * 0.28f;
            return strength * (externalShaderPipelineLikelyActive() ? 0.62f : 1.0f);
        }

        private float localDetonationDistortion(float after) {
            float kick = Mth.clamp(1.0f - after / 34.0f, 0.0f, 1.0f);
            return kick * kick * (externalShaderPipelineLikelyActive() ? 0.44f : 0.75f);
        }

        private void drawDistortionRings(VertexConsumer consumer, Matrix4f matrix, float t, float strength) {
            float u = Mth.clamp((t - 55.0f) / 67.0f, 0.0f, 1.0f);
            if (u <= 0.0f) return;
            int rings = lod == 3 ? 5 : 3;
            for (int i = 0; i < rings; i++) {
                float y = -0.4f + i * 0.45f + Mth.sin(t * 0.14f + i) * 0.18f;
                float r = Mth.lerp(u, radius * (0.42f - i * 0.045f), 1.1f + i * 0.3f);
                drawWobbleRing(consumer, matrix, y, r, (0.025f + u * 0.09f) * strength, 34, t + i * 13.0f);
            }
        }

        private void drawLocalDistortionShell(VertexConsumer consumer, Matrix4f matrix, float t, float strength) {
            if (strength <= 0.01f) return;
            float phase = t * 0.15f;
            float u = t < 122.0f ? Mth.clamp((t - 20.0f) / 102.0f, 0.0f, 1.0f) : Mth.clamp((t - 122.0f) / 34.0f, 0.0f, 1.0f);
            float shellRadius = t < 122.0f
                    ? Mth.lerp((float) Math.pow(u, 2.2f), radius * 0.78f, 1.6f)
                    : Mth.lerp(1.0f - (float) Math.pow(1.0f - u, 2.0f), radius * 0.22f, radius * 1.25f);
            float alpha = Mth.clamp(0.085f * strength, 0.0f, externalShaderPipelineLikelyActive() ? 0.052f : 0.092f);
            int segments = lod == 3 ? 18 : lod == 2 ? 14 : 10;
            int rings = lod == 3 ? 9 : lod == 2 ? 7 : 5;
            Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            if (camera.distanceTo(center) <= shellRadius * 0.86f) {
                drawSphereWire(consumer, matrix, shellRadius, red(1.0f), green(0.32f), blue(0.22f), alpha * 1.8f, segments + 8, rings);
                return;
            }
            for (int lat = 0; lat < rings; lat++) {
                for (int lon = 0; lon < segments; lon++) {
                    double p0 = -Math.PI * 0.5D + Math.PI * lat / rings;
                    double p1 = -Math.PI * 0.5D + Math.PI * (lat + 1) / rings;
                    double a0 = phase + Math.PI * 2.0D * lon / segments;
                    double a1 = phase + Math.PI * 2.0D * (lon + 1) / segments;
                    distortionVertex(consumer, matrix, shellRadius, p0, a0, strength, alpha);
                    distortionVertex(consumer, matrix, shellRadius, p0, a1, strength, alpha * 0.72f);
                    distortionVertex(consumer, matrix, shellRadius, p1, a1, strength, alpha);
                    distortionVertex(consumer, matrix, shellRadius, p1, a0, strength, alpha * 0.72f);
                }
            }
        }

        private void distortionVertex(VertexConsumer consumer, Matrix4f matrix, float r, double pitch, double yaw,
                                      float strength, float alpha) {
            float wave = Mth.sin((float) yaw * 6.0f + (float) pitch * 4.0f + age * 0.27f);
            float snap = Mth.sin((float) yaw * 2.0f - age * 0.11f);
            float local = 1.0f + (wave * 0.035f + snap * 0.018f) * strength;
            float edgeFade = 0.35f + 0.65f * (float) Math.cos(pitch);
            float x = (float) (Math.cos(pitch) * Math.cos(yaw)) * r * local;
            float y = (float) Math.sin(pitch) * r * 0.58f * local;
            float z = (float) (Math.cos(pitch) * Math.sin(yaw)) * r * local;
            consumer.vertex(matrix, x, y, z)
                    .color(red(1.0f), green(0.30f + edgeFade * 0.24f), blue(0.22f + edgeFade * 0.20f), alpha * edgeFade)
                    .endVertex();
        }

        private void renderDebris(VertexConsumer consumer, Matrix4f matrix, float t) {
            if (debris.isEmpty() || t < 30.0f) return;
            for (Debris d : debris) {
                Vec3 pos;
                float alpha;
                if (t < 105.0f) {
                    float u = Mth.clamp((t - 30.0f) / 75.0f, 0.0f, 1.0f);
                    float violent = (float) Math.pow(u, 2.35f);
                    float radiusNow = Mth.lerp(violent, d.baseRadius, 2.75f + d.safeOffset);
                    double angle = d.angle + (u * 1.4D) + (violent * (8.0D + d.spin * 7.0D));
                    double y = d.yOffset + Math.sin(u * Math.PI) * (4.4D + d.lift * 5.0D) + violent * 3.8D;
                    pos = new Vec3(Math.cos(angle) * radiusNow, y, Math.sin(angle) * radiusNow);
                    alpha = 0.92f;
                } else if (t < 122.0f) {
                    float radiusNow = 2.75f + d.safeOffset;
                    double angle = d.angle + 9.4D + d.spin * 7.0D;
                    pos = new Vec3(Math.cos(angle) * radiusNow, d.yOffset + 5.4D + d.lift * 4.1D, Math.sin(angle) * radiusNow);
                    alpha = 0.98f;
                } else {
                    float u = Mth.clamp((t - 122.0f) / 42.0f, 0.0f, 1.0f);
                    float blast = 1.0f - (float) Math.pow(1.0f - u, 2.4f);
                    float radiusNow = Mth.lerp(blast, 3.0f + d.safeOffset, d.baseRadius * 2.0f + 14.0f);
                    double angle = d.angle + 9.4D + d.spin * 7.0D + u * 0.25D;
                    double y = d.yOffset + 5.4D + d.lift * 4.1D - blast * (5.2D + d.lift * 2.0D);
                    pos = new Vec3(Math.cos(angle) * radiusNow, y, Math.sin(angle) * radiusNow);
                    alpha = 1.0f - Mth.clamp((t - 168.0f) / 34.0f, 0.0f, 1.0f);
                }
                if (alpha > 0.02f) drawCube(consumer, matrix, pos, d.size, 0.36f, 0.10f, 0.08f, alpha);
            }
        }

        private void drawCoreFlash(VertexConsumer consumer, Matrix4f matrix, float after) {
            float alpha = Mth.clamp(1.0f - after / 5.0f, 0.0f, 1.0f);
            if (alpha <= 0.0f) return;
            drawSphere(consumer, matrix, 1.5f + after * 0.65f, red(1.0f), green(0.92f), blue(0.76f), alpha * (deathProfile ? 0.46f : 0.62f), 0.50f, 12, 7);
            drawWobbleRing(consumer, matrix, 0.0f, 2.0f + after * 0.9f, alpha * (deathProfile ? 0.36f : 0.5f), 30, after * 9.0f);
        }

        private void drawImpactCross(VertexConsumer energyConsumer, VertexConsumer distortionConsumer, Matrix4f matrix, float t, float alpha) {
            if (alpha <= 0.0f) return;
            float length = radius * (0.23f + 0.07f * Mth.sin(t * 0.8f));
            float width = radius * 0.006f;
            drawRay(energyConsumer, matrix, new Vec3(-length, 0.0D, 0.0D), new Vec3(length, 0.0D, 0.0D), width, red(1.0f), green(0.76f), blue(0.60f), alpha * 0.72f);
            drawRay(energyConsumer, matrix, new Vec3(0.0D, -length * 0.45f, 0.0D), new Vec3(0.0D, length * 0.45f, 0.0D), width, red(1.0f), green(0.10f), blue(0.08f), alpha * 0.58f);
            drawRingAtY(distortionConsumer, matrix, 0.0f, length * 0.42f, alpha * 0.14f, 28);
        }

        private void drawPillar(VertexConsumer energyConsumer, VertexConsumer distortionConsumer, Matrix4f matrix, float after) {
            float alpha = Mth.clamp(1.0f - after / 70.0f, 0.0f, 1.0f);
            float height = radius * 5.8f;
            int rings = lod == 3 ? 28 : lod == 2 ? 18 : 12;
            for (int i = 0; i < rings; i++) {
                float y = (i / (float) (rings - 1)) * height;
                float climb = i / (float) Math.max(1, rings - 1);
                float tear = 0.75f + 0.26f * Mth.sin((after * 0.7f) + i * 1.41f) + 0.10f * Mth.sin(i * 3.2f);
                float outward = 1.0f + Mth.clamp(after / 34.0f, 0.0f, 1.0f) * 0.7f * (1.0f - climb * 0.35f);
                drawWobbleRing(energyConsumer, matrix, y, radius * 0.12f * tear * outward, 0.13f * alpha * (1.0f - climb * 0.35f), 24, after + i * 3.0f);
                if ((i & 1) == 0) {
                    drawWobbleRing(distortionConsumer, matrix, y, radius * 0.22f * tear * outward, 0.05f * alpha, 22, after * 1.5f + i);
                }
            }
            drawCylinder(distortionConsumer, matrix, radius * (0.11f + after * 0.0018f), height, 1.0f, 0.16f, 0.08f, 0.10f * alpha, 22);
            drawCylinder(energyConsumer, matrix, radius * (0.055f + after * 0.001f), height * 1.08f, 1.0f, 0.92f, 0.72f, 0.13f * alpha, 18);
        }

        private void drawMushroomCloud(VertexConsumer consumer, Matrix4f matrix, float after) {
            float u = Mth.clamp((after - 48.0f) / 50.0f, 0.0f, 1.0f);
            float alpha = 0.18f * (1.0f - Mth.clamp((after - 88.0f) / 42.0f, 0.0f, 1.0f));
            if (alpha <= 0.01f) return;
            drawWobbleRing(consumer, matrix, -1.05f + u * 0.9f, radius * (0.65f + 0.95f * u), alpha * 0.8f, 36, after);
            for (int i = 0; i < 7; i++) {
                float layer = i / 6.0f;
                float cap = Mth.sin(layer * Mth.PI);
                float y = radius * (0.14f + layer * 0.40f) + u * 5.8f;
                float r = radius * (0.16f + cap * 0.62f + u * 0.35f + (i > 4 ? 0.22f : 0.0f));
                drawWobbleRing(consumer, matrix, y, r, alpha * (0.95f - layer * 0.07f), 34, after + i * 9.0f);
            }
            drawCylinder(consumer, matrix, radius * 0.12f, radius * (1.0f + u * 0.35f), 0.72f, 0.08f, 0.06f, alpha * 0.5f, 16);
        }

        private void drawSphere(VertexConsumer consumer, Matrix4f matrix, float r, float red, float green, float blue,
                                float alpha, float squishY, int segments, int rings) {
            if (r <= 0.01f || alpha <= 0.0f) return;
            if (isCinematic() && Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(center) <= r * 0.92f) return;
            for (int lat = 0; lat < rings; lat++) {
                double p0 = -Math.PI * 0.5D + Math.PI * lat / rings;
                double p1 = -Math.PI * 0.5D + Math.PI * (lat + 1) / rings;
                for (int lon = 0; lon < segments; lon++) {
                    double a0 = Math.PI * 2.0D * lon / segments;
                    double a1 = Math.PI * 2.0D * (lon + 1) / segments;
                    vertexSphere(consumer, matrix, r, p0, a0, squishY, red, green, blue, alpha);
                    vertexSphere(consumer, matrix, r, p0, a1, squishY, red, green, blue, alpha);
                    vertexSphere(consumer, matrix, r, p1, a1, squishY, red, green, blue, alpha);
                    vertexSphere(consumer, matrix, r, p1, a0, squishY, red, green, blue, alpha);
                }
            }
        }

        private void vertexSphere(VertexConsumer consumer, Matrix4f matrix, float r, double pitch, double yaw, float squishY,
                                  float red, float green, float blue, float alpha) {
            float x = (float) (Math.cos(pitch) * Math.cos(yaw)) * r;
            float y = (float) Math.sin(pitch) * r * squishY;
            float z = (float) (Math.cos(pitch) * Math.sin(yaw)) * r;
            consumer.vertex(matrix, x, y, z).color(red, green, blue, alpha).endVertex();
        }

        private void drawSphereWire(VertexConsumer consumer, Matrix4f matrix, float r, float red, float green, float blue,
                                    float alpha, int segments, int rings) {
            if (alpha <= 0.0f || r <= 0.0f) return;
            for (int lat = 1; lat < rings; lat++) {
                double pitch = -Math.PI * 0.5D + Math.PI * lat / rings;
                for (int lon = 0; lon < segments; lon++) {
                    double a0 = Math.PI * 2.0D * lon / segments;
                    double a1 = Math.PI * 2.0D * (lon + 1) / segments;
                    Vec3 p0 = spherePoint(r, pitch, a0, 0.34f);
                    Vec3 p1 = spherePoint(r, pitch, a1, 0.34f);
                    drawRay(consumer, matrix, p0, p1, Math.max(0.06f, r * 0.0025f), red, green, blue, alpha);
                }
            }
            for (int lon = 0; lon < segments; lon += 3) {
                double yaw = Math.PI * 2.0D * lon / segments;
                for (int lat = 0; lat < rings; lat++) {
                    double p0 = -Math.PI * 0.5D + Math.PI * lat / rings;
                    double p1 = -Math.PI * 0.5D + Math.PI * (lat + 1) / rings;
                    drawRay(consumer, matrix, spherePoint(r, p0, yaw, 0.34f), spherePoint(r, p1, yaw, 0.34f), Math.max(0.05f, r * 0.002f), red, green, blue, alpha * 0.65f);
                }
            }
        }

        private Vec3 spherePoint(float r, double pitch, double yaw, float yScale) {
            return new Vec3(
                    Math.cos(pitch) * Math.cos(yaw) * r,
                    Math.sin(pitch) * r * yScale,
                    Math.cos(pitch) * Math.sin(yaw) * r
            );
        }

        private void drawWobbleRing(VertexConsumer consumer, Matrix4f matrix, float y, float ringRadius, float alpha, int points, float phase) {
            float width = Math.max(0.05f, ringRadius * 0.018f);
            for (int i = 0; i < points; i++) {
                double a0 = Math.PI * 2.0D * i / points;
                double a1 = Math.PI * 2.0D * (i + 1) / points;
                float r0 = ringRadius + Mth.sin((float) a0 * 5.0f + phase * 0.11f) * ringRadius * 0.035f;
                float r1 = ringRadius + Mth.sin((float) a1 * 5.0f + phase * 0.11f) * ringRadius * 0.035f;
                ringVertex(consumer, matrix, a0, r0 - width, y, 0.9f, 0.15f, 0.10f, alpha);
                ringVertex(consumer, matrix, a1, r1 - width, y, 0.9f, 0.15f, 0.10f, alpha);
                ringVertex(consumer, matrix, a1, r1 + width, y, 1.0f, 0.85f, 0.70f, alpha * 0.55f);
                ringVertex(consumer, matrix, a0, r0 + width, y, 1.0f, 0.85f, 0.70f, alpha * 0.55f);
            }
        }

        private void drawRay(VertexConsumer consumer, Matrix4f matrix, Vec3 start, Vec3 end, float width,
                             float red, float green, float blue, float alpha) {
            Vec3 axis = end.subtract(start);
            if (axis.lengthSqr() < 0.0001D || alpha <= 0.0f) return;
            Vec3 side = axis.cross(new Vec3(0.0D, 1.0D, 0.0D));
            if (side.lengthSqr() < 0.0001D) side = axis.cross(new Vec3(1.0D, 0.0D, 0.0D));
            side = side.normalize().scale(width);
            quad(consumer, matrix,
                    (float) (start.x + side.x), (float) (start.y + side.y), (float) (start.z + side.z),
                    (float) (end.x + side.x), (float) (end.y + side.y), (float) (end.z + side.z),
                    (float) (end.x - side.x), (float) (end.y - side.y), (float) (end.z - side.z),
                    (float) (start.x - side.x), (float) (start.y - side.y), (float) (start.z - side.z),
                    red, green, blue, alpha);
        }

        private void drawGroundRing(VertexConsumer consumer, Matrix4f matrix, float ringRadius, float alpha, int points) {
            drawRingAtY(consumer, matrix, -1.35f, ringRadius, alpha, points);
            drawRingAtY(consumer, matrix, -1.22f, ringRadius + 0.35f, alpha * 0.5f, points);
        }

        private void drawRingAtY(VertexConsumer consumer, Matrix4f matrix, float y, float ringRadius, float alpha, int points) {
            if (alpha <= 0.0f) return;
            float width = Math.max(0.08f, ringRadius * 0.025f);
            for (int i = 0; i < points; i++) {
                double a0 = Math.PI * 2.0D * i / points;
                double a1 = Math.PI * 2.0D * (i + 1) / points;
                ringVertex(consumer, matrix, a0, ringRadius - width, y, 1.0f, 0.20f, 0.14f, alpha);
                ringVertex(consumer, matrix, a1, ringRadius - width, y, 1.0f, 0.20f, 0.14f, alpha);
                ringVertex(consumer, matrix, a1, ringRadius + width, y, 1.0f, 0.72f, 0.60f, alpha);
                ringVertex(consumer, matrix, a0, ringRadius + width, y, 1.0f, 0.72f, 0.60f, alpha);
            }
        }

        private void ringVertex(VertexConsumer consumer, Matrix4f matrix, double angle, float r, float y,
                                float red, float green, float blue, float alpha) {
            consumer.vertex(matrix, (float) Math.cos(angle) * r, y, (float) Math.sin(angle) * r)
                    .color(red, green, blue, alpha).endVertex();
        }

        private void drawCylinder(VertexConsumer consumer, Matrix4f matrix, float r, float height, float red, float green,
                                  float blue, float alpha, int segments) {
            if (isCinematic()) {
                Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
                double dx = camera.x - center.x;
                double dz = camera.z - center.z;
                if ((dx * dx + dz * dz) <= r * r) return;
            }
            for (int i = 0; i < segments; i++) {
                double a0 = Math.PI * 2.0D * i / segments;
                double a1 = Math.PI * 2.0D * (i + 1) / segments;
                ringVertex(consumer, matrix, a0, r, 0.0f, red, green, blue, alpha);
                ringVertex(consumer, matrix, a1, r, 0.0f, red, green, blue, alpha);
                ringVertex(consumer, matrix, a1, r, height, red, green, blue, alpha * 0.2f);
                ringVertex(consumer, matrix, a0, r, height, red, green, blue, alpha * 0.2f);
            }
        }

        private void drawCube(VertexConsumer consumer, Matrix4f matrix, Vec3 pos, float size, float red, float green, float blue, float alpha) {
            float x = (float) pos.x;
            float y = (float) pos.y;
            float z = (float) pos.z;
            float s = size * 0.5f;
            quad(consumer, matrix, x - s, y - s, z - s, x + s, y - s, z - s, x + s, y + s, z - s, x - s, y + s, z - s, red, green, blue, alpha);
            quad(consumer, matrix, x + s, y - s, z + s, x - s, y - s, z + s, x - s, y + s, z + s, x + s, y + s, z + s, red, green, blue, alpha);
            quad(consumer, matrix, x - s, y - s, z + s, x - s, y - s, z - s, x - s, y + s, z - s, x - s, y + s, z + s, red, green, blue, alpha);
            quad(consumer, matrix, x + s, y - s, z - s, x + s, y - s, z + s, x + s, y + s, z + s, x + s, y + s, z - s, red, green, blue, alpha);
            quad(consumer, matrix, x - s, y + s, z - s, x + s, y + s, z - s, x + s, y + s, z + s, x - s, y + s, z + s, red + 0.12f, green + 0.08f, blue + 0.06f, alpha);
            quad(consumer, matrix, x - s, y - s, z + s, x + s, y - s, z + s, x + s, y - s, z - s, x - s, y - s, z - s, red * 0.65f, green * 0.65f, blue * 0.65f, alpha);
        }

        private void quad(VertexConsumer consumer, Matrix4f matrix,
                          float x1, float y1, float z1, float x2, float y2, float z2,
                          float x3, float y3, float z3, float x4, float y4, float z4,
                          float red, float green, float blue, float alpha) {
            consumer.vertex(matrix, x1, y1, z1).color(red, green, blue, alpha).endVertex();
            consumer.vertex(matrix, x2, y2, z2).color(red, green, blue, alpha).endVertex();
            consumer.vertex(matrix, x3, y3, z3).color(red, green, blue, alpha).endVertex();
            consumer.vertex(matrix, x4, y4, z4).color(red, green, blue, alpha).endVertex();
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
                double y = center.y + (isCinematic() ? -1.2D : 0.12D) + random.nextDouble() * 0.08D;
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
            float height = radius * (isCinematic() ? 3.2f : kind == CharaExplosionS2CPacket.Kind.SPECIAL_HELL ? 2.2f : 1.65f);
            for (int i = 0; i < count; i++) {
                double y = center.y + random.nextDouble() * height;
                double spiral = (after * 0.22D) + random.nextDouble() * Math.PI * 2.0D;
                double rr = radius * 0.08D * (1.0D + random.nextDouble());
                mc.level.addParticle(random.nextBoolean() ? RED_CORE : WHITE_HOT,
                        center.x + Math.cos(spiral) * rr, y, center.z + Math.sin(spiral) * rr,
                        0.0D, 0.10D + intensity * 0.02D, 0.0D);
            }
        }

        private void spawnMushroomSmoke(Minecraft mc, RandomSource random, int after, int count) {
            for (int i = 0; i < count; i++) {
                double layer = random.nextDouble();
                double a = random.nextDouble() * Math.PI * 2.0D;
                double rr = radius * (0.30D + Math.sin(layer * Math.PI) * 0.48D);
                double y = center.y + radius * (0.20D + layer * 0.70D) + after * 0.025D;
                mc.level.addParticle(random.nextBoolean() ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.LARGE_SMOKE,
                        center.x + Math.cos(a) * rr, y, center.z + Math.sin(a) * rr,
                        Math.cos(a) * 0.015D, 0.025D, Math.sin(a) * 0.015D);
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

    private record Debris(double angle, float baseRadius, float yOffset, float size, float spin,
                          float lift, float safeOffset) {
    }

    private record ImplosionRay(Vec3 dir, float scale, float phase) {
    }
}
