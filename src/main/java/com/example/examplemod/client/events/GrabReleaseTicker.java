package com.example.examplemod.client.events;

import com.example.examplemod.Determinant;
import com.example.examplemod.common.combat.DeterminantIFrames;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class GrabReleaseTicker {

    private static final String TAG_GRAB_TICKS  = "det_grab_ticks";
    private static final String TAG_GRAB_ANCHOR = "det_grab_anchor_uuid";
    private static final String TAG_GRAB_TARGET = "det_grab_target_uuid";

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;

        CompoundTag data = player.getPersistentData();
        int ticks = data.getInt(TAG_GRAB_TICKS);
        if (ticks <= 0) return;

        ticks--;
        data.putInt(TAG_GRAB_TICKS, ticks);

        // still holding
        if (ticks > 0) return;

        // release moment
        if (!(player.level() instanceof ServerLevel sl)) {
            cleanup(data);
            return;
        }

        if (!data.hasUUID(TAG_GRAB_ANCHOR) || !data.hasUUID(TAG_GRAB_TARGET)) {
            cleanup(data);
            return;
        }

        Entity anchor = sl.getEntity(data.getUUID(TAG_GRAB_ANCHOR));
        Entity targetEnt = sl.getEntity(data.getUUID(TAG_GRAB_TARGET));

        if (targetEnt instanceof LivingEntity target && target.isAlive()) {
            // detach
            target.stopRiding();
            target.setNoGravity(false);

            // ✅ post-throw grace i-frames so you don't get clipped/hit instantly
            DeterminantIFrames.grant(player, 8);

            // ✅ mark for particle trail (MUST be inside the target scope)
            target.getPersistentData().putInt("det_throw_trail", 12);

            // launch
            Vec3 look = player.getLookAngle().normalize();
            Vec3 launch = look.scale(2.6).add(0, 0.95, 0);
            target.setDeltaMovement(launch);
            target.hurtMarked = true;

            // --- THROW VFX ---
            Vec3 p = target.position().add(0, target.getBbHeight() * 0.6, 0);

            sl.sendParticles(ParticleTypes.EXPLOSION, p.x, p.y, p.z,
                    1, 0, 0, 0, 0);

            sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.x, p.y, p.z,
                    45, 0.35, 0.25, 0.35, 0.03);

            sl.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z,
                    30, 0.35, 0.25, 0.35, 0.35);

            sl.sendParticles(ParticleTypes.POOF, p.x, p.y, p.z,
                    22, 0.35, 0.18, 0.35, 0.02);

            sl.playSound(null, p.x, p.y, p.z,
                    SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.9f, 0.9f);

            sl.playSound(null, p.x, p.y, p.z,
                    SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 0.35f, 1.8f);

            // screen shake + flash for nearby players
            ModNetworking.sendImpactFxToTracking(sl, p, 1.35f, 12, 6);
        }

        if (anchor != null) anchor.discard();
        cleanup(data);
    }

    private static void cleanup(CompoundTag data) {
        data.remove(TAG_GRAB_TICKS);
        data.remove(TAG_GRAB_ANCHOR);
        data.remove(TAG_GRAB_TARGET);
    }
}
