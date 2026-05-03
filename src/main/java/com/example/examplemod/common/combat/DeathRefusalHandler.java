package com.example.examplemod.common.combat;

import com.example.examplemod.Determinant;
import com.example.examplemod.common.character.PlayerCharacterState;
import com.example.examplemod.common.chara.CharaAbsoluteMode;
import com.example.examplemod.common.chara.CharaDialogueHandler;
import com.example.examplemod.common.chara.CharaDialogueTrigger;
import com.example.examplemod.common.chara.CharaExplosionService;
import com.example.examplemod.common.chara.CharaStyleHandler;
import com.example.examplemod.entity.vfx.DeathRefusalVfxEntity;
import com.example.examplemod.network.ModNetworking;
import com.example.examplemod.registry.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DeathRefusalHandler {

    public static final String TAG_USED = "death_refusal_used";
    private static final String TAG_ACTIVE = "death_refusal_active";
    private static final String TAG_SEQUENCE_T = "death_refusal_sequence_t";
    private static final String TAG_DELAY = "death_refusal_delay";
    private static final String TAG_ULT = "death_refusal_ult";
    private static final String TAG_AFTER = "death_refusal_after";
    private static final String TAG_AFTER_APPLIED = "death_refusal_after_applied";
    private static final String TAG_LEAK = "death_refusal_leak_active";
    private static final String TAG_VFX_ID = "death_refusal_vfx_id";
    private static final String TAG_VFX_UUID = "death_refusal_vfx_uuid";
    private static final String TAG_LOOK_LOCK = "death_refusal_look_lock";
    private static final String TAG_IMPLODE_BOOM = "death_refusal_implode_boom";
    private static final String SUB_1 = "dr_sub_1";
    private static final String SUB_2 = "dr_sub_2";

    public static final int FAKE_DEATH_DURATION = 70;
    public static final int REFUSAL_TEXT_TICK = 35;
    public static final int SOUL_FOCUS_TICK = 55;
    public static final int CINEMATIC_START_TICK = 70;
    public static final int CINEMATIC_DETONATION_TICK = 122;
    public static final int GAMEPLAY_DETONATION_TICK = CINEMATIC_START_TICK + CINEMATIC_DETONATION_TICK;
    public static final int OVERRIDE_START_TICK = 195;
    public static final int CONTROL_RESTORE_TICK = 280;

    public static final int EXPLOSION_DELAY = GAMEPLAY_DETONATION_TICK;
    public static final int CUTSCENE_DURATION = CONTROL_RESTORE_TICK;
    public static final int MERGE_TICK = SOUL_FOCUS_TICK;

    public static final int ULT_TICKS = 20 * 120;
    public static final int AFTER_TICKS = 20 * 45;
    public static final int IMPLODE_TICK = EXPLOSION_DELAY - 24;
    public static final int IMPLODE_TO_BOOM = 18;

    private DeathRefusalHandler() {}

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.isCanceled()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        CompoundTag tag = player.getPersistentData();
        if (!PlayerCharacterState.isChara(player)) return;
        if (tag.getBoolean(TAG_USED)) return;
        if (tag.getBoolean(TAG_ACTIVE)) return;
        if (PlayerLVHandler.getLV(player) < 10) return;

        event.setCanceled(true);

        player.setHealth(1.0F);
        player.invulnerableTime = 40;

        beginSequence(player, true);

        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, CUTSCENE_DURATION, 4, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, CUTSCENE_DURATION, 0, false, false));

        player.level().playSound(null, player.blockPosition(), ModSounds.DEATH_REFUSAL_THEME.get(), SoundSource.PLAYERS, 0.45f, 0.65f);
    }

    public static void debugStartSequence(ServerPlayer player) {
        if (player == null) return;
        player.setHealth(Math.max(1.0f, Math.min(player.getHealth(), player.getMaxHealth())));
        beginSequence(player, false);
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, CUTSCENE_DURATION, 4, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, CUTSCENE_DURATION, 0, false, false));
    }

    private static void beginSequence(ServerPlayer player, boolean markUsed) {
        CompoundTag tag = player.getPersistentData();
        if (markUsed) tag.putBoolean(TAG_USED, true);
        tag.putBoolean(TAG_ACTIVE, true);
        tag.putInt(TAG_SEQUENCE_T, 0);
        tag.putInt(TAG_DELAY, EXPLOSION_DELAY);
        tag.putInt(TAG_ULT, 0);
        tag.putInt(TAG_AFTER, 0);
        tag.putBoolean(TAG_AFTER_APPLIED, false);
        tag.putBoolean(TAG_LEAK, true);
        discardTrackedVfx(player);

        ModNetworking.sendCinematicInputLock(player, CUTSCENE_DURATION);
        ModNetworking.sendDeathRefusalSequence(player, FAKE_DEATH_DURATION,
                player.serverLevel().random.nextLong());
        CharaStyleHandler.setStyle(player, 100, "REFUSAL");
    }

    public static boolean hasUsed(ServerPlayer player) {
        return player != null && player.getPersistentData().getBoolean(TAG_USED);
    }

    public static boolean isSequenceActive(ServerPlayer player) {
        return player != null && player.getPersistentData().getBoolean(TAG_ACTIVE);
    }

    public static int getSequenceTick(ServerPlayer player) {
        return player.getPersistentData().getInt(TAG_SEQUENCE_T);
    }

    public static void setSequenceTick(ServerPlayer player, int value) {
        player.getPersistentData().putInt(TAG_SEQUENCE_T, Math.max(0, value));
    }

    public static void finishSequence(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        data.remove(TAG_ACTIVE);
        data.remove(TAG_SEQUENCE_T);
        data.remove(TAG_DELAY);
        data.remove(TAG_LOOK_LOCK);
        clearSubtitleFlags(data);
    }

    public static int getVfxId(ServerPlayer player) {
        return player.getPersistentData().getInt(TAG_VFX_ID);
    }

    public static void clearVfxId(ServerPlayer player) {
        player.getPersistentData().remove(TAG_VFX_ID);
        player.getPersistentData().remove(TAG_VFX_UUID);
    }

    public static DeathRefusalVfxEntity getVfxEntity(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        MinecraftServer server = player.getServer();

        if (data.hasUUID(TAG_VFX_UUID) && server != null) {
            UUID uuid = data.getUUID(TAG_VFX_UUID);
            for (ServerLevel level : server.getAllLevels()) {
                if (level.getEntity(uuid) instanceof DeathRefusalVfxEntity vfx) {
                    if (data.getInt(TAG_VFX_ID) != vfx.getId()) {
                        data.putInt(TAG_VFX_ID, vfx.getId());
                    }
                    return vfx;
                }
            }
            data.remove(TAG_VFX_UUID);
        }

        int legacyId = data.getInt(TAG_VFX_ID);
        if (legacyId > 0 && player.level().getEntity(legacyId) instanceof DeathRefusalVfxEntity vfx) {
            data.putUUID(TAG_VFX_UUID, vfx.getUUID());
            return vfx;
        }

        clearVfxId(player);
        return null;
    }

    public static void discardTrackedVfx(ServerPlayer player) {
        DeathRefusalVfxEntity vfx = getVfxEntity(player);
        if (vfx != null && !vfx.isRemoved()) {
            vfx.discard();
        }
        clearVfxId(player);
    }

    public static boolean hasRuntimeState(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        return data.contains(TAG_DELAY)
                || data.getBoolean(TAG_ACTIVE)
                || data.contains(TAG_SEQUENCE_T)
                || data.contains(TAG_ULT)
                || data.contains(TAG_AFTER)
                || data.getBoolean(TAG_LEAK)
                || data.contains(TAG_LOOK_LOCK)
                || data.contains(TAG_IMPLODE_BOOM)
                || data.contains(TAG_VFX_ID)
                || data.contains(TAG_VFX_UUID);
    }

    public static void clearRuntimeState(ServerPlayer player, boolean keepUsedFlag) {
        discardTrackedVfx(player);

        CompoundTag data = player.getPersistentData();
        if (!keepUsedFlag) {
            data.remove(TAG_USED);
        }

        data.remove(TAG_DELAY);
        data.remove(TAG_ACTIVE);
        data.remove(TAG_SEQUENCE_T);
        data.remove(TAG_ULT);
        data.remove(TAG_AFTER);
        data.remove(TAG_AFTER_APPLIED);
        data.remove(TAG_LEAK);
        data.remove(TAG_LOOK_LOCK);
        data.remove(TAG_IMPLODE_BOOM);
        data.remove(SUB_1);
        data.remove(SUB_2);
    }

    public static boolean isLeakActive(ServerPlayer player) {
        return player.getPersistentData().getBoolean(TAG_LEAK);
    }

    public static void setLeakActive(ServerPlayer player, boolean value) {
        player.getPersistentData().putBoolean(TAG_LEAK, value);
    }

    public static int getDelay(ServerPlayer player) {
        return player.getPersistentData().getInt(TAG_DELAY);
    }

    public static void setDelay(ServerPlayer player, int value) {
        if (value <= 0) player.getPersistentData().remove(TAG_DELAY);
        else player.getPersistentData().putInt(TAG_DELAY, value);
    }

    public static int getUlt(ServerPlayer player) {
        return player.getPersistentData().getInt(TAG_ULT);
    }

    public static void setUlt(ServerPlayer player, int value) {
        if (value <= 0) player.getPersistentData().remove(TAG_ULT);
        else player.getPersistentData().putInt(TAG_ULT, value);
    }

    public static int getAfter(ServerPlayer player) {
        return player.getPersistentData().getInt(TAG_AFTER);
    }

    public static void setAfter(ServerPlayer player, int value) {
        if (value <= 0) player.getPersistentData().remove(TAG_AFTER);
        else player.getPersistentData().putInt(TAG_AFTER, value);
    }

    public static boolean isAfterApplied(ServerPlayer player) {
        return player.getPersistentData().getBoolean(TAG_AFTER_APPLIED);
    }

    public static void markAfterApplied(ServerPlayer player) {
        player.getPersistentData().putBoolean(TAG_AFTER_APPLIED, true);
    }

    public static void sendCinematicVfx(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return;
        CharaExplosionService.sendDeathRefusalCinematicVfx(level,
                player.position().add(0.0D, player.getBbHeight() * 0.45D, 0.0D));
    }

    public static void applyGameplayDetonation(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return;
        CharaExplosionService.applyDeathRefusalGameplayOnly(level, player);
    }

    public static void startOverride(ServerPlayer player) {
        setUlt(player, ULT_TICKS);
        CharaAbsoluteMode.start(player);

        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, ULT_TICKS, 4, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, ULT_TICKS, 2, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, ULT_TICKS, 3, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, ULT_TICKS, 2, false, false));
    }

    public static void applyAftermath(ServerPlayer player) {
        if (isAfterApplied(player)) return;

        markAfterApplied(player);
        setAfter(player, AFTER_TICKS);

        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, AFTER_TICKS, 2, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, AFTER_TICKS, 1, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, AFTER_TICKS, 1, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.HUNGER, AFTER_TICKS, 1, false, true));

        player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 80, 0, false, true));
    }

    private static void clearSubtitleFlags(CompoundTag data) {
        data.remove(SUB_1);
        data.remove(SUB_2);
    }
}
