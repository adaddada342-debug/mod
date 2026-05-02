package com.example.examplemod.client.events;

import com.example.examplemod.Determinant;
import com.example.examplemod.common.character.PlayerCharacterState;
import com.example.examplemod.common.chara.CharaStyleHandler;
import com.example.examplemod.common.combat.DeterminantIFrames;
import com.example.examplemod.common.combat.PlayerLVHandler;
import com.example.examplemod.common.combat.UndertaleRuntimeCleanup;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class GrabReleaseTicker {

    private static final String TAG_GRAB_TICKS = "det_grab_ticks";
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
        if (ticks > 0) return;

        if (!(player.level() instanceof ServerLevel sl)) {
            UndertaleRuntimeCleanup.cleanupGrabState(player);
            return;
        }

        Entity anchor = data.hasUUID(TAG_GRAB_ANCHOR)
                ? UndertaleRuntimeCleanup.findEntity(player.getServer(), data.getUUID(TAG_GRAB_ANCHOR))
                : null;
        Entity target = data.hasUUID(TAG_GRAB_TARGET)
                ? UndertaleRuntimeCleanup.findEntity(player.getServer(), data.getUUID(TAG_GRAB_TARGET))
                : null;

        if (target != null && target.isAlive()) {
            UndertaleRuntimeCleanup.releaseGrabbed(target);

            DeterminantIFrames.grant(player, 8);
            target.getPersistentData().putInt("det_throw_trail", 12);

            Vec3 look = player.getLookAngle().normalize();
            Vec3 launch = look.scale(2.6).add(0, 0.95, 0);
            target.setDeltaMovement(launch);
            target.hurtMarked = true;

            if (PlayerCharacterState.isChara(player)) {
                float damage = 8.0F + PlayerLVHandler.getLV(player) * 1.2F;
                target.hurt(sl.damageSources().playerAttack(player), damage);
                player.heal(Math.min(8.0F, damage * 0.18F));
                CharaStyleHandler.addStyle(player, 12, "REAVER");
            }

            Vec3 p = target.position().add(0, target.getBbHeight() * 0.6, 0);
            sl.sendParticles(ParticleTypes.EXPLOSION, p.x, p.y, p.z, 1, 0, 0, 0, 0);
            sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.x, p.y, p.z, 45, 0.35, 0.25, 0.35, 0.03);
            sl.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 30, 0.35, 0.25, 0.35, 0.35);
            sl.sendParticles(ParticleTypes.POOF, p.x, p.y, p.z, 22, 0.35, 0.18, 0.35, 0.02);

            sl.playSound(null, p.x, p.y, p.z,
                    SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.9f, 0.9f);
            sl.playSound(null, p.x, p.y, p.z,
                    SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 0.35f, 1.8f);

            ModNetworking.sendImpactFxToTracking(sl, p, 1.35f, 12, 6);
        }

        if (anchor != null && !anchor.isRemoved()) {
            anchor.discard();
        }
        UndertaleRuntimeCleanup.cleanupGrabState(player);
    }
}
