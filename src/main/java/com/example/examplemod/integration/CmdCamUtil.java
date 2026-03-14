package com.example.examplemod.integration;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class CmdCamUtil {

    private static final Logger LOGGER = LogManager.getLogger("Determinant-CMDCam");

    /**
     * We cannot directly control the client's "hideGui" from the server, but CMDCam
     * often toggles it during playback. We counteract that by *not* relying on HUD
     * visibility changes from CMDCam at all:
     *
     * - We keep camera mode "outside" and use follow @s
     * - We keep the shot short
     * - We never request any CMDCam cinematic/hud-hide options
     *
     * This map tracks the active path name per player so stop() can cleanly stop/remove.
     */
    private static final Map<UUID, String> ACTIVE_PATH = new ConcurrentHashMap<>();

    private CmdCamUtil() {}

    /**
     * Front-facing cutscene relative to player's facing:
     * - Camera is always placed IN FRONT of the player (relative to where they're facing)
     * - Small arc from front -> front-side, never behind
     * - Player stays visible (outside + follow)
     */
    public static boolean playOrbit(MinecraftServer server,
                                    ServerPlayer player,
                                    int durationMs,
                                    double radius,
                                    double baseHeightAboveEyes,
                                    double fov,
                                    int ignored) {

        if (server == null || player == null) return false;
        if (!hasCamServerCommand(server)) {
            LOGGER.error("CMDCam not loaded: '/cam-server' command not found");
            return false;
        }

        CommandSourceStack src = player.createCommandSourceStack()
                .withSuppressedOutput()
                .withPermission(4);

        // Use a stable per-player id so we can stop/remove reliably
        String name = "det_orbit_" + player.getUUID().toString().replace("-", "").substring(0, 12);
        ACTIVE_PATH.put(player.getUUID(), name);

        // Ensure a clean slate
        exec(server, src, "cam-server stop @s");
        exec(server, src, "cam-server remove " + name);

        // Create empty path
        // Some versions use: cam-server create <name>
        // Others use: cam-server create <name> <x> <y> <z> <yaw> <pitch> <roll> <fov>
        // We support BOTH: try the simple one first, then fall back if needed.
        if (exec(server, src, "cam-server create " + name) == 0) {
            // fallback create with a point at player's eye
            Vec3 eye = player.position().add(0.0, player.getEyeHeight(), 0.0);
            LookAngles la0 = new LookAngles(player.getYRot(), player.getXRot());
            String fallbackCreate = String.format(Locale.ROOT,
                    "cam-server create %s %.5f %.5f %.5f %.2f %.2f %.2f %.2f",
                    name, eye.x, eye.y, eye.z,
                    Mth.wrapDegrees(la0.yaw),
                    Mth.clamp(la0.pitch, -89.9f, 89.9f),
                    0.0, fov
            );
            exec(server, src, fallbackCreate);
        }

        // Configure path to keep player visible and follow them
        // (these are valid in many builds; if one fails, it won't break the rest)
        exec(server, src, "cam-server get " + name + " mode outside");
        exec(server, src, "cam-server get " + name + " follow @s");
        exec(server, src, "cam-server get " + name + " inter hermite");
        exec(server, src, "cam-server get " + name + " smooth_start 1");

        Vec3 eye = player.position().add(0.0, player.getEyeHeight(), 0.0);

        // Determine player's facing direction but FLAT (ignore pitch)
        Vec3 look = player.getLookAngle();
        Vec3 forward = new Vec3(look.x, 0.0, look.z);
        if (forward.lengthSqr() < 1.0E-6) forward = new Vec3(0.0, 0.0, 1.0);
        forward = forward.normalize();

        // Place camera in FRONT of player. "Forward" points where the player looks,
        // but we want camera in front *facing* the player, so we go forward from player
        // and look back at them.
        double arcMax = Math.PI / 6.0; // 30°
        int points = 8;

        int ok = 0;

        for (int i = 0; i < points; i++) {
            double t = i / (double) (points - 1);
            double ease = t * t * (3.0 - 2.0 * t); // smoothstep
            double ang = arcMax * ease;

            Vec3 dir = rotateY(forward, ang);
            Vec3 camPos = eye.add(dir.scale(radius)).add(0.0, baseHeightAboveEyes + 0.6, 0.0);

            LookAngles la = lookAt(camPos.x, camPos.y, camPos.z, eye.x, eye.y, eye.z);

            // Try "add" first; if your CMDCam build uses "create" per-point, you’ll see it in logs.
            String cmdAdd = String.format(Locale.ROOT,
                    "cam-server add %s %.5f %.5f %.5f %.2f %.2f %.2f %.2f",
                    name,
                    camPos.x, camPos.y, camPos.z,
                    Mth.wrapDegrees(la.yaw),
                    Mth.clamp(la.pitch, -89.9f, 89.9f),
                    0.0,
                    fov
            );

            int rc = exec(server, src, cmdAdd);
            if (rc != 0) {
                ok++;
            } else {
                // Fallback syntax some builds use: "cam-server get <name> add ..."
                String cmdGetAdd = String.format(Locale.ROOT,
                        "cam-server get %s add %.5f %.5f %.5f %.2f %.2f %.2f %.2f",
                        name,
                        camPos.x, camPos.y, camPos.z,
                        Mth.wrapDegrees(la.yaw),
                        Mth.clamp(la.pitch, -89.9f, 89.9f),
                        0.0,
                        fov
                );
                if (exec(server, src, cmdGetAdd) != 0) ok++;
            }
        }

        LOGGER.info("CMDCam orbit points added: {}/{}", ok, points);

        // Start playback: CMDCam syntax varies. We attempt the common patterns.
        String time = Math.max(250, durationMs) + "ms";

        // Pattern A: cam-server start <playerSelector> <name> <mode> <time> <loop>
        int rcStart = exec(server, src, "cam-server start @s " + name + " outside " + time + " 0");

        // Pattern B: cam-server start <name> @s <time> <loop>
        if (rcStart == 0) {
            rcStart = exec(server, src, "cam-server start " + name + " @s " + time + " 0");
        }

        // Pattern C: cam-server start <playerName> <name> outside <time> 0
        if (rcStart == 0) {
            rcStart = exec(server, src, "cam-server start " + player.getGameProfile().getName() + " " + name + " outside " + time + " 0");
        }

        LOGGER.info("cam-server start rc={}", rcStart);

        return rcStart != 0;
    }

    public static void stop(MinecraftServer server, ServerPlayer player) {
        if (server == null || player == null) return;
        if (!hasCamServerCommand(server)) return;

        CommandSourceStack src = player.createCommandSourceStack()
                .withSuppressedOutput()
                .withPermission(4);

        exec(server, src, "cam-server stop @s");

        String name = ACTIVE_PATH.remove(player.getUUID());
        if (name != null && !name.isEmpty()) {
            exec(server, src, "cam-server remove " + name);
        }
    }

    // ---------------- helpers ----------------

    private static Vec3 rotateY(Vec3 v, double radians) {
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        double x = v.x * cos - v.z * sin;
        double z = v.x * sin + v.z * cos;
        return new Vec3(x, 0.0, z);
    }

    private static boolean hasCamServerCommand(MinecraftServer server) {
        return server.getCommands().getDispatcher().getRoot().getChild("cam-server") != null;
    }

    private static int exec(MinecraftServer server, CommandSourceStack src, String command) {
        CommandDispatcher<CommandSourceStack> disp = server.getCommands().getDispatcher();
        try {
            ParseResults<CommandSourceStack> parsed = disp.parse(command, src);
            return disp.execute(parsed);
        } catch (CommandSyntaxException e) {
            LOGGER.error("FAIL: {}", command);
            LOGGER.error("      {}", e.getMessage());
            return 0;
        } catch (Throwable t) {
            LOGGER.error("CRASH executing: {}", command, t);
            return 0;
        }
    }

    private static LookAngles lookAt(double camX, double camY, double camZ,
                                     double targetX, double targetY, double targetZ) {

        double dx = targetX - camX;
        double dy = targetY - camY;
        double dz = targetZ - camZ;

        double horiz = Math.sqrt(dx * dx + dz * dz);

        float yaw = (float) (Math.atan2(dz, dx) * 180.0 / Math.PI) - 90.0f;
        float pitch = (float) -(Math.atan2(dy, horiz) * 180.0 / Math.PI);

        return new LookAngles(yaw, pitch);
    }

    private record LookAngles(float yaw, float pitch) {}
}
