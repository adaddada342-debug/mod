package com.example.examplemod.client.cutscene;

import com.example.examplemod.Determinant;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CutsceneManager {

    private static boolean active = false;
    private static String cutsceneId = "";
    private static int time = 0;
    private static int duration = 0;


    // Frozen anchor captured at cutscene start to prevent jitter
    private static Vec3 anchorPos = null;      // player's feet position
    private static Vec3 anchorEye = null;      // player's eye position
    private static float anchorYaw = 0.0f;
    private static float anchorEyeHeight = 0.0f;


    private static CutsceneCameraEntity cam;
    private static net.minecraft.world.entity.Entity oldCameraEntity;

    // Camera framing
    private static float radius = 9.0f;
    private static float heightAboveEyes = 0.35f;

    // ✅ Front-only arc (never behind)
    private static float arcMaxDegrees = 25.0f; // front-left -> front-right
    private static float arcOffsetRad = 0.0f;

    // Smooth look-at
    private static float desiredYaw = 0.0f;
    private static float desiredPitch = 0.0f;
    private static float smoothYaw = 0.0f;
    private static float smoothPitch = 0.0f;

    private static float anchorPitch = 0.0f;


    private static float yawSmoothFactor = 0.18f;
    private static float pitchSmoothFactor = 0.18f;

    // Typed subtitle
    private static String subtitle = "";
    private static int typeTick = 0;
    private static int ticksPerChar = 1;

    private CutsceneManager() {}

    public static boolean isActive() { return active; }

    public static void start(String id, int durationTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        cutsceneId = id;
        duration = Math.max(1, durationTicks);
        time = 0;

        anchorYaw = mc.player.getYRot();
        anchorPitch = mc.player.getXRot();


        // Freeze anchor so camera doesn't chase tiny Y changes
        anchorPos = mc.player.position();
        anchorEyeHeight = mc.player.getEyeHeight();
        anchorEye = anchorPos.add(0.0, anchorEyeHeight, 0.0);
        anchorYaw = mc.player.getYRot();


        // reset arc
        arcOffsetRad = 0.0f;

        // default subtitle settings
        subtitle = "";
        ticksPerChar = 1;
        typeTick = 0;

        if ("special_hell_intro".equals(id)) {
            subtitle = "Welcome to my special hell.";
            ticksPerChar = 1;
        } else if ("death_refusal".equals(id)) {
            // Start silent; we stage lines during tick below.
            subtitle = "";
            ticksPerChar = 1;
        }

        cam = CutsceneCameraEntity.createClientCamera();
        if (cam == null) return;

        oldCameraEntity = mc.getCameraEntity();
        mc.setCameraEntity(cam);

        // Initialize smoothing from current view
        float startYaw = mc.player.getYRot();
        float startPitch = mc.player.getXRot();
        desiredYaw = startYaw;
        desiredPitch = startPitch;
        smoothYaw = startYaw;
        smoothPitch = startPitch;

        active = true;
    }

    public static void stop() {
        Minecraft mc = Minecraft.getInstance();
        if (!active) return;

        active = false;
        cutsceneId = "";
        time = 0;
        duration = 0;

        anchorPos = null;
        anchorEye = null;
        anchorEyeHeight = 0.0f;


        if (oldCameraEntity != null) mc.setCameraEntity(oldCameraEntity);
        else if (mc.player != null) mc.setCameraEntity(mc.player);

        cam = null;
        oldCameraEntity = null;

        subtitle = "";
        typeTick = 0;
    }

    // Helper: set a new subtitle line and reset typing
    private static void setSubtitle(String text, int tpc) {
        subtitle = (text == null) ? "" : text;
        ticksPerChar = Math.max(1, tpc);
        typeTick = 0;
    }

    private static void hardSetCameraPos(double x, double y, double z) {
        if (cam == null) return;

        // Position
        cam.setPos(x, y, z);

        // Kill interpolation jitter (THIS is the big one)
        cam.xo = x;
        cam.yo = y;
        cam.zo = z;

        // Kill any residual motion
        cam.setDeltaMovement(0.0, 0.0, 0.0);
        cam.fallDistance = 0.0F;

        // If your CutsceneCameraEntity extends Entity, these exist:
        cam.setNoGravity(true);
        cam.noPhysics = true; // 1.20.x: prevents collision pushes
    }


    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        if (!active) return;
        if (mc.level == null || mc.player == null || cam == null) {
            stop();
            return;
        }

        LocalPlayer player = mc.player;

        // hard lock player input during cutscene
        zeroMovement(player);
        releaseKeys(mc);
        player.setYRot(anchorYaw);
        player.setXRot(anchorPitch);
        player.yRotO = anchorYaw;
        player.xRotO = anchorPitch;


        // --- Cutscene-specific camera + staging ---
        if ("death_refusal".equals(cutsceneId)) {
            // Phase A (0-50): tight & oppressive
            if (time < 50) {
                radius = 50.8f;
                heightAboveEyes = 0.08f;
                yawSmoothFactor = 0.20f;
                pitchSmoothFactor = 0.20f;
                arcMaxDegrees = 12.0f;
            }
            // Phase B (50-140): pull back as power leaks
            else if (time < 140) {
                radius = 80.8f;
                heightAboveEyes = 0.22f;
                yawSmoothFactor = 0.16f;
                pitchSmoothFactor = 0.16f;
                arcMaxDegrees = 20.0f;
            }
            // Phase C (140+): wider “reality framing”
            else {
                radius = 100.8f;
                heightAboveEyes = 0.35f;
                yawSmoothFactor = 0.12f;
                pitchSmoothFactor = 0.12f;
                arcMaxDegrees = 25.0f;
            }

            // Subtitle timeline (typed)
            if (time == 1)   setSubtitle("", 1);
            if (time == 25)  setSubtitle("NO.", 2);
            if (time == 55)  setSubtitle("I refuse.", 1);
            if (time == 120) setSubtitle("So, partner... you're the one shaking the balance of this universe.", 1);
            if (time == 170) setSubtitle("Your hatred is leaking. I'll stabilize it.", 1);
            if (time == 205) setSubtitle("", 1);

            // Chara stabilize moment: collapse particles inward (170 -> 205)
            if (time >= 170 && time <= 205) {
                spawnCollapseParticles(mc, player);
            } else if (time > 55 && time < 170) {
                // subtle “leak” during the mid section
                spawnLeakParticles(mc, player);
            }
        } else {
            // Defaults for other cutscenes
            radius = 9.0f;
            heightAboveEyes = 0.35f;
            yawSmoothFactor = 0.18f;
            pitchSmoothFactor = 0.18f;
            arcMaxDegrees = 25.0f;
        }

        updateFrontArcPosition(player);
        updateDesiredAngles(player);

        smoothYaw = rotLerp(smoothYaw, desiredYaw, yawSmoothFactor);
        smoothPitch = Mth.lerp(pitchSmoothFactor, smoothPitch, desiredPitch);

        typeTick++;

        time++;
        if (time >= duration) stop();
    }

    /**
     * ✅ Places camera always IN FRONT of the player (relative to player yaw),
     * then sweeps a small arc across the front. It never wraps behind.
     */
    private static void updateFrontArcPosition(LocalPlayer player) {
        if (anchorEye == null) {
            // fallback if anchor didn't initialize for some reason
            anchorEye = player.position().add(0.0, player.getEyeHeight(), 0.0);
            anchorYaw = player.getYRot();
        }

        Vec3 forward = forwardFromYaw(anchorYaw).normalize();

        float t = (duration <= 1) ? 1.0f : (time / (float)(duration - 1));
        t = Mth.clamp(t, 0.0f, 1.0f);
        float ease = t * t * (3.0f - 2.0f * t);

        float arcMaxRad = (float) Math.toRadians(arcMaxDegrees);
        arcOffsetRad = Mth.lerp(ease, -arcMaxRad, arcMaxRad);

        Vec3 dir = rotateY(forward, arcOffsetRad);

        // Camera in front of the anchored eye, with slight lift
        Vec3 camPos = anchorEye.add(dir.scale(radius)).add(0.0, heightAboveEyes, 0.0);
        hardSetCameraPos(camPos.x, camPos.y, camPos.z);

    }


    /**
     * ✅ Look at player's upper chest/face, clamp pitch to stay cinematic.
     */
    private static void updateDesiredAngles(LocalPlayer player) {
        if (anchorPos == null || anchorEye == null) {
            anchorPos = player.position();
            anchorEye = anchorPos.add(0.0, player.getEyeHeight(), 0.0);
            anchorYaw = player.getYRot();
        }

        // Aim at a stable point on the body (upper chest / face)
        double tx = anchorPos.x;
        double ty = anchorPos.y + (player.getBbHeight() * 0.75);
        double tz = anchorPos.z;

        double cx = cam.getX();
        double cy = cam.getY();
        double cz = cam.getZ();

        double dx = tx - cx;
        double dz = tz - cz;
        double dy = ty - cy;

        float targetYaw = (float)(Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
        float targetPitch = (float)(-(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * (180.0 / Math.PI)));

        desiredYaw = targetYaw;
        desiredPitch = Mth.clamp(targetPitch, -25.0f, 15.0f);
    }


    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles e) {
        if (!active) return;
        e.setYaw(smoothYaw);
        e.setPitch(smoothPitch);
        e.setRoll(0.0f);
    }

    private static void zeroMovement(LocalPlayer p) {
        // Kill ALL motion including vertical jitter
        p.setDeltaMovement(0.0, 0.0, 0.0);
        p.xxa = 0.0f;
        p.zza = 0.0f;

        // Also clear client input impulses
        if (p.input != null) {
            p.input.leftImpulse = 0.0f;
            p.input.forwardImpulse = 0.0f;
            p.input.jumping = false;
            p.input.shiftKeyDown = false;
        }

        p.fallDistance = 0.0f;
    }


    private static void releaseKeys(Minecraft mc) {
        setKey(mc.options.keyAttack, false);
        setKey(mc.options.keyUse, false);
        setKey(mc.options.keyJump, false);
        setKey(mc.options.keyShift, false);
        setKey(mc.options.keySprint, false);
        setKey(mc.options.keyUp, false);
        setKey(mc.options.keyDown, false);
        setKey(mc.options.keyLeft, false);
        setKey(mc.options.keyRight, false);
    }

    private static void setKey(KeyMapping key, boolean down) {
        if (key != null) key.setDown(down);
    }

    private static float rotLerp(float current, float target, float factor) {
        float delta = Mth.wrapDegrees(target - current);
        return current + delta * factor;
    }

    private static Vec3 forwardFromYaw(float yawDeg) {
        float yawRad = (float) Math.toRadians(yawDeg);
        double x = -Math.sin(yawRad);
        double z =  Math.cos(yawRad);
        return new Vec3(x, 0.0, z);
    }

    private static Vec3 rotateY(Vec3 v, double radians) {
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        double x = v.x * cos - v.z * sin;
        double z = v.x * sin + v.z * cos;
        return new Vec3(x, 0.0, z);
    }

    // ---- Particles ----

    // “Power leaking” around player (subtle)
    private static void spawnLeakParticles(Minecraft mc, LocalPlayer player) {
        if (mc.level == null) return;

        Vec3 center = player.position().add(0.0, player.getBbHeight() * 0.6, 0.0);
        for (int i = 0; i < 2; i++) {
            double ox = (mc.level.random.nextDouble() - 0.5) * 0.8;
            double oy = (mc.level.random.nextDouble() - 0.5) * 0.8;
            double oz = (mc.level.random.nextDouble() - 0.5) * 0.8;

            mc.level.addParticle(ParticleTypes.CRIMSON_SPORE,
                    center.x + ox, center.y + oy, center.z + oz,
                    0.0, 0.01, 0.0);
        }
    }

    // “Stabilize” collapse inward: particles spawned around and move toward player
    private static void spawnCollapseParticles(Minecraft mc, LocalPlayer player) {
        if (mc.level == null) return;

        Vec3 center = player.position().add(0.0, player.getBbHeight() * 0.65, 0.0);

        for (int i = 0; i < 10; i++) {
            double angle = mc.level.random.nextDouble() * Math.PI * 2.0;
            double r = 2.2 + mc.level.random.nextDouble() * 1.2;

            double sx = center.x + Math.cos(angle) * r;
            double sz = center.z + Math.sin(angle) * r;
            double sy = center.y + (mc.level.random.nextDouble() - 0.5) * 1.6;

            // velocity toward the center (collapse)
            double vx = (center.x - sx) * 0.10;
            double vy = (center.y - sy) * 0.10;
            double vz = (center.z - sz) * 0.10;

            mc.level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, sx, sy, sz, vx, vy, vz);
            mc.level.addParticle(ParticleTypes.CRIMSON_SPORE, sx, sy, sz, vx * 0.7, vy * 0.7, vz * 0.7);
        }
    }

    // ---- Subtitle overlay ----

    @SubscribeEvent
    public static void onOverlay(RenderGuiOverlayEvent.Post e) {
        if (!active) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (subtitle == null || subtitle.isEmpty()) return;

        int chars = Math.min(subtitle.length(), typeTick / Math.max(1, ticksPerChar));
        String shown = subtitle.substring(0, chars);

        int w = e.getWindow().getGuiScaledWidth();
        int h = e.getWindow().getGuiScaledHeight();

        e.getGuiGraphics().drawCenteredString(
                mc.font,
                Component.literal(shown),
                w / 2,
                h - 60,
                0xFFFFFF
        );
    }
}
