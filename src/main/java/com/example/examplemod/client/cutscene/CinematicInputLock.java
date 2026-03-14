package com.example.examplemod.client.cutscene;

import com.example.examplemod.Determinant;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CinematicInputLock {

    private static boolean active = false;
    private static int ticksLeft = 0;

    private static boolean saved = false;
    private static double savedSensitivity = 0.5;

    // Hard anchor to stop client prediction “micro movement”
    private static double lockX, lockY, lockZ;
    private static float lockYaw;

    private CinematicInputLock() {}

    public static boolean isActive() {
        return active;
    }

    public static void start(int durationTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        active = true;
        ticksLeft = Math.max(1, durationTicks);

        if (!saved) {
            try {
                savedSensitivity = mc.options.sensitivity().get();
            } catch (Throwable ignored) {
                savedSensitivity = 0.5;
            }
            saved = true;
        }

        // Save the exact position we want to hold
        lockX = mc.player.getX();
        lockY = mc.player.getY();
        lockZ = mc.player.getZ();
        lockYaw = mc.player.getYRot();

        // Disable mouse-look
        try { mc.options.sensitivity().set(0.0); } catch (Throwable ignored) {}

        // Immediately clear motion and keys
        hardFreeze(mc, mc.player);
    }

    public static void stop() {
        Minecraft mc = Minecraft.getInstance();

        active = false;
        ticksLeft = 0;

        if (saved) {
            try { mc.options.sensitivity().set(savedSensitivity); } catch (Throwable ignored) {}
            saved = false;
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (!active) return;

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;

        if (p == null || mc.level == null) {
            stop();
            return;
        }

        // Keep mouse-look disabled even if something tries to restore it
        try { mc.options.sensitivity().set(0.0); } catch (Throwable ignored) {}

        // Hard-freeze each tick (prevents even the tiny predicted nudge)
        hardFreeze(mc, p);

        ticksLeft--;
        if (ticksLeft <= 0) stop();
    }

    private static void hardFreeze(Minecraft mc, LocalPlayer p) {
        // 1) Kill movement input (prediction source)
        p.zza = 0.0f;
        p.xxa = 0.0f;
        p.setJumping(false);
        p.setShiftKeyDown(false);

        // 2) Release all relevant keys
        releaseAllKeys(mc);

        // 3) Cancel actual motion
        Vec3 dm = p.getDeltaMovement();
        p.setDeltaMovement(0.0, dm.y, 0.0); // keep Y so you don't fight gravity in weird cases
        p.fallDistance = 0.0f;

        // 4) Hard anchor position (this removes the “move then snap back” feeling)
        p.setPos(lockX, lockY, lockZ);

        // 5) Keep the player’s body facing stable (optional; doesn’t touch camera angles)
        p.setYRot(lockYaw);
        p.setYHeadRot(lockYaw);
        p.setYBodyRot(lockYaw);
        p.setXRot(0.0f);
    }

    private static void releaseAllKeys(Minecraft mc) {
        setKey(mc.options.keyUp, false);
        setKey(mc.options.keyDown, false);
        setKey(mc.options.keyLeft, false);
        setKey(mc.options.keyRight, false);

        setKey(mc.options.keyJump, false);
        setKey(mc.options.keyShift, false);
        setKey(mc.options.keySprint, false);

        setKey(mc.options.keyAttack, false);
        setKey(mc.options.keyUse, false);

        // Optional “harder” lockouts
        setKey(mc.options.keyInventory, false);
        setKey(mc.options.keyDrop, false);
        setKey(mc.options.keySwapOffhand, false);
        setKey(mc.options.keyPickItem, false);
    }

    private static void setKey(KeyMapping key, boolean down) {
        if (key != null) key.setDown(down);
    }
}
