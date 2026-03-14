package com.example.examplemod.events;

import com.example.examplemod.Determinant;
import com.example.examplemod.entity.VoidRingEntity;
import com.example.examplemod.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;


@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class VoidRingTravelTicker {

    private static final String TAG_ACTIVE = "det_vring_active";
    private static final String TAG_TICKS_LEFT = "det_vring_ticks_left";
    private static final String TAG_SPAWN_CD = "det_vring_spawn_cd";

    private static final String TAG_SX = "det_vring_sx";
    private static final String TAG_SY = "det_vring_sy";
    private static final String TAG_SZ = "det_vring_sz";

    private static final String TAG_DX = "det_vring_dx";
    private static final String TAG_DY = "det_vring_dy";
    private static final String TAG_DZ = "det_vring_dz";

    private static final String TAG_DIST = "det_vring_dist";
    private static final String TAG_STEP = "det_vring_step";

    // tuning
    private static final int RING_LIFETIME = 100; // 5 seconds
    private static final int SPAWN_EVERY = 1;     // every 2 ticks = smooth travel
    private static final double Y_LIFT = 0.20;

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer)) return;

        ServerPlayer player = (ServerPlayer) event.player;
        if (!(player.level() instanceof ServerLevel)) return;
        ServerLevel level = (ServerLevel) player.level();

        CompoundTag data = player.getPersistentData();
        if (!data.getBoolean(TAG_ACTIVE)) return;

        int ticksLeft = data.getInt(TAG_TICKS_LEFT);
        if (ticksLeft <= 0) {
            stop(data);
            return;
        }
        data.putInt(TAG_TICKS_LEFT, ticksLeft - 1);

        int cd = data.getInt(TAG_SPAWN_CD);
        if (cd > 0) {
            data.putInt(TAG_SPAWN_CD, cd - 1);
            return;
        }
        data.putInt(TAG_SPAWN_CD, SPAWN_EVERY);

        double sx = data.getDouble(TAG_SX);
        double sy = data.getDouble(TAG_SY);
        double sz = data.getDouble(TAG_SZ);

        double dx = data.getDouble(TAG_DX);
        double dy = data.getDouble(TAG_DY);
        double dz = data.getDouble(TAG_DZ);

        double dist = data.getDouble(TAG_DIST);
        double step = data.getDouble(TAG_STEP);

        if (dist < 0) {
            stop(data);
            return;
        }

        Vec3 start = new Vec3(sx, sy, sz);
        Vec3 dir = new Vec3(dx, dy, dz).normalize();

        Vec3 p = start.add(dir.scale(dist));
        BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(p.x, 0, p.z));
        double y = top.getY() + 0.06; // sits on ground, avoids z-fighting
        Vec3 ringPos = new Vec3(p.x, y, p.z);


        VoidRingEntity ring = ModEntities.VOID_RING.get().create(level);
        if (ring != null) {
            ring.init(ringPos, RING_LIFETIME);
            level.addFreshEntity(ring);
        }

        data.putDouble(TAG_DIST, dist + step);
    }

    private static void stop(CompoundTag data) {
        data.remove(TAG_ACTIVE);
        data.remove(TAG_TICKS_LEFT);
        data.remove(TAG_SPAWN_CD);
        data.remove(TAG_SX);
        data.remove(TAG_SY);
        data.remove(TAG_SZ);
        data.remove(TAG_DX);
        data.remove(TAG_DY);
        data.remove(TAG_DZ);
        data.remove(TAG_DIST);
        data.remove(TAG_STEP);
    }

    /** Call this from your LV15 move to start the travelling line. */
    public static void startTravel(ServerPlayer player, Vec3 start, Vec3 dir, double length, double spacing) {
        CompoundTag data = player.getPersistentData();

        data.putBoolean(TAG_ACTIVE, true);
        data.putInt(TAG_TICKS_LEFT, (int) Math.ceil(length / spacing) * SPAWN_EVERY + 10);
        data.putInt(TAG_SPAWN_CD, 0);

        data.putDouble(TAG_SX, start.x);
        data.putDouble(TAG_SY, start.y);
        data.putDouble(TAG_SZ, start.z);

        Vec3 n = dir.normalize();
        data.putDouble(TAG_DX, n.x);
        data.putDouble(TAG_DY, n.y);
        data.putDouble(TAG_DZ, n.z);

        data.putDouble(TAG_DIST, 0.0);
        data.putDouble(TAG_STEP, Math.max(0.2, spacing));
    }
}
