package com.example.examplemod;

import com.example.examplemod.common.combat.PlayerLVHandler;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.List;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class AbilityHandler {

    private static final String TAG_SOUL_COOLDOWN = "determinant_soul_cooldown";

    // === RED ONLY PARTICLES ===
    private static final DustParticleOptions RED_CORE =
            new DustParticleOptions(new Vector3f(0.85f, 0.05f, 0.05f), 1.7f);

    private static final DustParticleOptions RED_SOFT =
            new DustParticleOptions(new Vector3f(0.60f, 0.05f, 0.05f), 1.2f);

    private static final DustParticleOptions RED_FLASH =
            new DustParticleOptions(new Vector3f(1.00f, 0.15f, 0.15f), 2.5f);

    @SubscribeEvent
    public static void onRightClickEmpty(PlayerInteractEvent.RightClickEmpty event) {
        tryUseSoulBurst(event);
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        tryUseSoulBurst(event);
    }

    private static void tryUseSoulBurst(PlayerInteractEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        Level lvl = player.level();
        if (!(lvl instanceof ServerLevel level)) return;

        // Only main hand interactions
        if (event instanceof PlayerInteractEvent.RightClickBlock b && b.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        if (event instanceof PlayerInteractEvent.RightClickEmpty e && e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;

        // Require sneaking + empty main hand
        if (!player.isShiftKeyDown()) return;
        if (!player.getMainHandItem().isEmpty()) return;

        int lvValue = PlayerLVHandler.getLV(player);
        if (lvValue <= 0) return;

        var data = player.getPersistentData();
        long now = level.getGameTime();
        long nextAllowed = data.getLong(TAG_SOUL_COOLDOWN);
        if (now < nextAllowed) return;

        int cooldownTicks = Math.max(40, 100 - lvValue * 2);
        data.putLong(TAG_SOUL_COOLDOWN, now + cooldownTicks);

        double radius = 3.0 + lvValue * 0.3;
        float baseDamage = 4.0F;
        float dmgMult = PlayerLVHandler.getLoveDamageMultiplier(lvValue);
        float damage = baseDamage * dmgMult;

        double knockbackScale = 0.8;
        double knockup = 0.5;

        if (lvValue >= 10) {
            radius += 2.0;
            damage *= 1.3F;
            knockbackScale = 1.0;
        }

        boolean tier3 = lvValue >= 15;
        if (tier3) {
            radius += 1.5;
            damage *= 1.2F;
            knockbackScale = 1.2;
            knockup = 0.7;
        }

        DamageSource source = level.damageSources().playerAttack(player);

        List<LivingEntity> targets = level.getEntitiesOfClass(
                LivingEntity.class,
                player.getBoundingBox().inflate(radius),
                e -> e != player && e.isAlive()
        );

        for (LivingEntity target : targets) {
            target.hurt(source, damage);

            double dx = target.getX() - player.getX();
            double dz = target.getZ() - player.getZ();
            double dist = Math.max(0.1, Math.sqrt(dx * dx + dz * dz));
            dx /= dist;
            dz /= dist;

            target.push(dx * knockbackScale, knockup, dz * knockbackScale);
        }

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.0f, 1.3f);

        if (lvValue >= 10) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.7f, 0.6f);
        }

        // === Replace SOUL_FIRE_FLAME with RED dust ===
        // Main burst (red-only)
        int mainCount = 40;
        level.sendParticles(
                RED_FLASH,
                player.getX(), player.getY() + 1.0, player.getZ(),
                mainCount,
                radius / 3.0, 0.4, radius / 3.0,
                0.02
        );

        // Add a darker core layer so it looks “void-ish” but still red-only
        level.sendParticles(
                RED_CORE,
                player.getX(), player.getY() + 1.0, player.getZ(),
                22,
                radius / 3.4, 0.25, radius / 3.4,
                0.00
        );

        if (tier3) {
            // Red ring (still red-only)
            double ringRadius = radius + 1.0;
            int segments = 32;

            for (int i = 0; i < segments; i++) {
                double angle = (Math.PI * 2 * i) / segments;
                double px = player.getX() + Math.cos(angle) * ringRadius;
                double pz = player.getZ() + Math.sin(angle) * ringRadius;

                level.sendParticles(
                        RED_SOFT,
                        px, player.getY() + 0.8, pz,
                        2,
                        0.15, 0.08, 0.15,
                        0.00
                );

                // occasional brighter spark on the ring
                if (level.random.nextFloat() < 0.20f) {
                    level.sendParticles(
                            RED_FLASH,
                            px, player.getY() + 0.8, pz,
                            1,
                            0.08, 0.05, 0.08,
                            0.00
                    );
                }
            }
        }

        // Prevent normal right-click behaviour from also happening
        event.setCanceled(true);
    }
}
