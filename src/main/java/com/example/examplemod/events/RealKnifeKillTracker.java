package com.example.examplemod.events;

import com.example.examplemod.Determinant;
import com.example.examplemod.common.character.PlayerCharacterState;
import com.example.examplemod.common.chara.CharaDialogueHandler;
import com.example.examplemod.common.chara.CharaDialogueTrigger;
import com.example.examplemod.common.chara.CharaStyleHandler;
import com.example.examplemod.network.ImpactFXS2CPacket;
import com.example.examplemod.network.ModNetworking;
import com.example.examplemod.network.RealKnifeKillsS2CPacket;
import com.example.examplemod.network.RealKnifeStyleS2CPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.npc.Villager;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class RealKnifeKillTracker {

    // Streak state (per player)
    public static final String TAG_STREAK = "det_real_knife_killstreak";
    public static final String TAG_LAST_KILL_TICK = "det_real_knife_lastkill";
    private static final String TAG_LAST_KILL_TYPE = "det_chara_last_kill_type";
    private static final String TAG_REPEAT_KILL_TYPE = "det_chara_repeat_kill_type";

    // How long you have between kills before the streak resets
    private static final int STREAK_WINDOW_TICKS = 60; // 3 seconds

    private RealKnifeKillTracker() {}

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        DamageSource src = event.getSource();

        if (!(src.getEntity() instanceof ServerPlayer sp)) return;
        if (!PlayerCharacterState.isChara(sp)) return;

        // Only count if holding Real Knife in main hand
        if (sp.getMainHandItem().getItem() != Determinant.REAL_KNIFE.get()) return;

        long now = sp.level().getGameTime();

        long last = sp.getPersistentData().getLong(TAG_LAST_KILL_TICK);
        int streak = sp.getPersistentData().getInt(TAG_STREAK);

        // Reset streak if you waited too long
        // If streak expired, HARD reset
        if (last == 0L || (now - last) > STREAK_WINDOW_TICKS) {
            streak = 0;
            sp.getPersistentData().putInt(TAG_STREAK, 0);
            sp.getPersistentData().putLong(TAG_LAST_KILL_TICK, 0);
        }


        // Increment streak
        streak++;
        sp.getPersistentData().putInt(TAG_STREAK, streak);
        sp.getPersistentData().putLong(TAG_LAST_KILL_TICK, now);

        String killedType = EntityType.getKey(dead.getType()).toString();
        String previousType = sp.getPersistentData().getString(TAG_LAST_KILL_TYPE);
        int repeatedTypeKills = killedType.equals(previousType)
                ? sp.getPersistentData().getInt(TAG_REPEAT_KILL_TYPE) + 1
                : 1;
        sp.getPersistentData().putString(TAG_LAST_KILL_TYPE, killedType);
        sp.getPersistentData().putInt(TAG_REPEAT_KILL_TYPE, repeatedTypeKills);

        // =========================
        // STYLE POINTS (Ultrakill-ish)
        // =========================
        CharaStyleHandler.addStyle(sp, 15, "KILL");
        CharaDialogueTrigger killTrigger = classifyKill(dead);
        boolean behaviorMilestone = streak == 5 || streak == 10 || streak == 20
                || repeatedTypeKills == 4 || repeatedTypeKills == 8;
        CharaDialogueHandler.trySpeak(sp, killTrigger, behaviorMilestone);

        ModNetworking.CHANNEL.send(
                PacketDistributor.PLAYER.with(() -> sp),
                new RealKnifeStyleS2CPacket(120, "KILL")
        );

        // =========================
        // SEND STREAK TO CLIENT (HUD)
        // =========================
        ModNetworking.CHANNEL.send(
                PacketDistributor.PLAYER.with(() -> sp),
                new RealKnifeKillsS2CPacket(streak)
        );

        // =========================
        // IMPACT FX (severity + randomness)
        // =========================
        float strength =
                (streak < 5)  ? 0.35f :
                        (streak < 10) ? 0.55f :
                                (streak < 20) ? 0.80f :
                                        1.15f;

        int shakeTicks =
                (streak < 5)  ? 4 :
                        (streak < 10) ? 7 :
                                (streak < 20) ? 11 :
                                        16;

        int flashTicks =
                (streak < 5)  ? 2 :
                        (streak < 10) ? 3 :
                                (streak < 20) ? 5 :
                                        7;

        // Random variation so it feels chaotic instead of robotic
        var r = sp.getRandom();
        strength *= (0.85f + r.nextFloat() * 0.30f); // 0.85..1.15x
        flashTicks += r.nextInt(2);                  // +0..1
        shakeTicks += r.nextInt(3);                  // +0..2

        // First impact (always)
        ModNetworking.CHANNEL.send(
                PacketDistributor.PLAYER.with(() -> sp),
                new ImpactFXS2CPacket(strength, shakeTicks, 0)
        );

        // Extra burst at high streaks (feels more “severe”)
        if (streak >= 15) {
            ModNetworking.CHANNEL.send(
                    PacketDistributor.PLAYER.with(() -> sp),
                    new ImpactFXS2CPacket(
                            strength * (0.65f + r.nextFloat() * 0.25f), // 0.65..0.90x
                            Math.max(2, shakeTicks / 2),
                            Math.max(2, flashTicks - 1)
                    )
            );
        }

        // Even nastier triple-hit at truly stupid streaks
        if (streak >= 25 && r.nextFloat() < 0.60f) {
            ModNetworking.CHANNEL.send(
                    PacketDistributor.PLAYER.with(() -> sp),
                    new ImpactFXS2CPacket(
                            strength * (0.55f + r.nextFloat() * 0.25f), // 0.55..0.80x
                            Math.max(2, shakeTicks / 3),
                            Math.max(2, flashTicks - 2)
                    )
            );
        }
    }

    private static CharaDialogueTrigger classifyKill(LivingEntity dead) {
        if (dead instanceof Villager) return CharaDialogueTrigger.VILLAGER_KILL;
        if (dead.getMaxHealth() >= 80.0F) return CharaDialogueTrigger.BOSS_KILL;
        MobCategory category = dead.getType().getCategory();
        if (category == MobCategory.CREATURE
                || category == MobCategory.AMBIENT
                || category == MobCategory.WATER_CREATURE
                || category == MobCategory.WATER_AMBIENT) {
            return CharaDialogueTrigger.PASSIVE_KILL;
        }
        return CharaDialogueTrigger.KILL;
    }
}
