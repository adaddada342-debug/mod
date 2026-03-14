package com.example.examplemod.client.events;

import com.example.examplemod.Determinant;
import com.example.examplemod.entity.KnifeSlashVfxEntity;
import com.example.examplemod.registry.ModEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicInteger;

@Mod.EventBusSubscriber(modid = Determinant.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class KnifeSlashSwingClient {

    private static boolean wasSwinging = false;
    private static final AtomicInteger LOCAL_ID = new AtomicInteger(2_000_000); // avoid collisions

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) return;

        if (player.getMainHandItem().getItem() != Determinant.REAL_KNIFE.get()) {
            wasSwinging = player.swinging;
            return;
        }

        boolean swingingNow = player.swinging;
        if (swingingNow && !wasSwinging) {
            spawnHugeSlash(player);
        }
        wasSwinging = swingingNow;
    }

    private static void spawnHugeSlash(Player player) {
        if (!(player.level() instanceof ClientLevel level)) return;

        Vec3 base = player.getEyePosition()
                .add(player.getLookAngle().scale(3.0))
                .add(0, 0.25, 0);

        float roll = player.getRandom().nextFloat() * 360f;
        float scale = 0.2f;

        KnifeSlashVfxEntity e = new KnifeSlashVfxEntity(
                ModEntities.KNIFE_SLASH_VFX.get(),
                level,
                base.x, base.y, base.z,
                roll, scale
        );

        // Don't use addFreshEntity on client: it returns false for many entity types.
        int id = LOCAL_ID.getAndIncrement();
        e.setId(id);

        boolean added = forceAddToClientLevel(level, id, e);

        var renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e);
        System.out.println("[Determinant] forceAdd=" + added
                + " id=" + e.getId()
                + " uuid=" + e.getUUID()
                + " renderer=" + renderer.getClass().getName());
    }

    /**
     * Adds an entity to the client world using whatever method exists in your mappings.
     * Tries common names: addEntity(int, Entity) and putNonPlayerEntity(int, Entity).
     */
    private static boolean forceAddToClientLevel(ClientLevel level, int id, net.minecraft.world.entity.Entity entity) {
        try {
            // 1) try addEntity(int, Entity)
            Method m = ClientLevel.class.getDeclaredMethod("addEntity", int.class, net.minecraft.world.entity.Entity.class);
            m.setAccessible(true);
            m.invoke(level, id, entity);
            return true;
        } catch (Throwable ignored) {}

        try {
            // 2) try putNonPlayerEntity(int, Entity)
            Method m = ClientLevel.class.getDeclaredMethod("putNonPlayerEntity", int.class, net.minecraft.world.entity.Entity.class);
            m.setAccessible(true);
            m.invoke(level, id, entity);
            return true;
        } catch (Throwable ignored) {}

        // If neither exists, your mappings use a different name.
        // In that case, we’ll fall back to a visible debug message.
        System.out.println("[Determinant] ERROR: Could not find ClientLevel add method (addEntity / putNonPlayerEntity).");
        return false;
    }
}
