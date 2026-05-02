package com.example.examplemod.common.combat;

import com.example.examplemod.abilities.DeadCalmAbility;
import com.example.examplemod.abilities.SpecialHellAbility;
import com.example.examplemod.common.character.PlayerCharacterState;
import com.example.examplemod.common.chara.CharaAbsoluteMode;
import com.example.examplemod.common.chara.CharaStyleHandler;
import com.example.examplemod.common.item.RealKnifeItem;
import com.example.examplemod.events.RealKnifeKillTracker;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.UUID;

public final class UndertaleRuntimeCleanup {

    private static final String TAG_GRAB_TICKS = "det_grab_ticks";
    private static final String TAG_GRAB_ANCHOR = "det_grab_anchor_uuid";
    private static final String TAG_GRAB_TARGET = "det_grab_target_uuid";
    private static final String TAG_GRAB_PREV_NO_GRAVITY = "det_grab_prev_no_gravity";

    private static final String TAG_IFRAMES_UNTIL = "determinant_iframes_until";
    private static final String TAG_SOULREAVER_LOCK = "det_soulreaver_lock_until";

    private static final String TAG_DASH_TICKS = "real_knife_dash_ticks";
    private static final String TAG_DASH_VX = "real_knife_dash_vx";
    private static final String TAG_DASH_VY = "real_knife_dash_vy";
    private static final String TAG_DASH_VZ = "real_knife_dash_vz";

    private static final String TAG_DEATH_REFUSAL_USED = "death_refusal_used";

    private static final String[] VOIDLINE_KEYS = {
            "det_voidline_ax",
            "det_voidline_ay",
            "det_voidline_az",
            "det_voidline_bx",
            "det_voidline_by",
            "det_voidline_bz",
            "det_voidline_width",
            "det_voidline_trail_ticks",
            "det_voidline_detonate_delay",
            "det_voidline_detonate_fired",
            "det_voidline_detonate_radius",
            "det_voidline_detonate_damage",
            "det_voidline_detonate_power",
            "det_voidline_damage_done",
            "det_voidline_burst_anim",
            "det_voidline_burst_power"
    };

    private static final String[] SPECIAL_HELL_PRESENTATION_KEYS = {
            "det_hell_lock_active",
            "det_hell_lock_yaw",
            "det_hell_sounds_started",
            "det_hell_erupt_fired",
            "det_hell_explosion_vfx_t"
    };

    private UndertaleRuntimeCleanup() {}

    public static void markGrabbed(Entity target) {
        if (target == null) return;

        CompoundTag data = target.getPersistentData();
        if (!data.contains(TAG_GRAB_PREV_NO_GRAVITY)) {
            data.putBoolean(TAG_GRAB_PREV_NO_GRAVITY, target.isNoGravity());
        }
    }

    public static void releaseGrabbed(Entity target) {
        if (target == null) return;

        CompoundTag data = target.getPersistentData();
        boolean restoreNoGravity = data.contains(TAG_GRAB_PREV_NO_GRAVITY) && data.getBoolean(TAG_GRAB_PREV_NO_GRAVITY);

        target.stopRiding();
        target.setNoGravity(restoreNoGravity);
        target.hurtMarked = true;

        data.remove(TAG_GRAB_PREV_NO_GRAVITY);
    }

    public static Entity findEntity(MinecraftServer server, UUID uuid) {
        if (server == null || uuid == null) return null;

        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(uuid);
            if (entity != null) {
                return entity;
            }
        }
        return null;
    }

    public static void cleanupGrabState(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        MinecraftServer server = player.getServer();

        Entity anchor = data.hasUUID(TAG_GRAB_ANCHOR) ? findEntity(server, data.getUUID(TAG_GRAB_ANCHOR)) : null;
        Entity target = data.hasUUID(TAG_GRAB_TARGET) ? findEntity(server, data.getUUID(TAG_GRAB_TARGET)) : null;

        if (anchor != null && !anchor.isRemoved()) {
            anchor.discard();
        }
        if (target != null && !target.isRemoved()) {
            releaseGrabbed(target);
        }

        data.remove(TAG_GRAB_TICKS);
        data.remove(TAG_GRAB_ANCHOR);
        data.remove(TAG_GRAB_TARGET);
    }

    public static void copyPersistentProgress(ServerPlayer original, ServerPlayer clone) {
        CompoundTag from = original.getPersistentData();
        CompoundTag to = clone.getPersistentData();

        copyInt(from, to, PlayerLVHandler.TAG_LV);
        copyInt(from, to, PlayerLVHandler.TAG_XP);
        copyInt(from, to, RealKnifeItem.TAG_SELECTED_ABILITY);
        copyBoolean(from, to, TAG_DEATH_REFUSAL_USED);
        PlayerCharacterState.copyFrom(original, clone);
        CharaStyleHandler.copyFrom(original, clone);
    }

    public static void reapplyProgression(ServerPlayer player) {
        PlayerLVHandler.updateStats(player, PlayerLVHandler.getLV(player));
    }

    public static void cleanupRuntime(ServerPlayer player, boolean keepDeathRefusalUsedFlag, boolean sendPresentationReset) {
        CompoundTag data = player.getPersistentData();
        boolean hadPresentation = hasUndertalePresentationState(player);

        cleanupGrabState(player);
        DeadCalmAbility.forceStop(player.serverLevel(), player);
        SpecialHellAbility.forceCleanup(player.serverLevel(), player);
        DeathRefusalHandler.clearRuntimeState(player, keepDeathRefusalUsedFlag);

        data.remove(TAG_IFRAMES_UNTIL);
        data.remove(TAG_SOULREAVER_LOCK);
        data.remove(CharaAbsoluteMode.TAG_ABSOLUTE_TICKS);
        data.remove(CharaAbsoluteMode.TAG_RESET_PULSE_CD);
        data.remove(TAG_DASH_TICKS);
        data.remove(TAG_DASH_VX);
        data.remove(TAG_DASH_VY);
        data.remove(TAG_DASH_VZ);
        data.remove(RealKnifeKillTracker.TAG_STREAK);
        data.remove(RealKnifeKillTracker.TAG_LAST_KILL_TICK);

        for (String key : VOIDLINE_KEYS) {
            data.remove(key);
        }

        for (String key : SPECIAL_HELL_PRESENTATION_KEYS) {
            data.remove(key);
        }

        if (sendPresentationReset && hadPresentation && player.connection != null) {
            ModNetworking.sendCinematicInputLock(player, 0);
            ModNetworking.sendForceLook(player, false, 0.0f, 0.0f);
            ModNetworking.sendCinematicBars(player, 0);
            ModNetworking.sendCinematicSubtitle(player, "", 1, 0);
            ModNetworking.sendCutscene(player, "", 0);
        }
    }

    private static boolean hasUndertalePresentationState(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        if (DeathRefusalHandler.hasRuntimeState(player)) {
            return true;
        }

        for (String key : SPECIAL_HELL_PRESENTATION_KEYS) {
            if (data.contains(key)) {
                return true;
            }
        }

        return data.getBoolean(com.example.examplemod.abilities.AbilityStateKeys.HELL_ACTIVE)
                || data.contains(com.example.examplemod.abilities.AbilityStateKeys.HELL_ZONE_UUID);
    }

    private static void copyInt(CompoundTag from, CompoundTag to, String key) {
        if (from.contains(key)) {
            to.putInt(key, from.getInt(key));
        } else {
            to.remove(key);
        }
    }

    private static void copyBoolean(CompoundTag from, CompoundTag to, String key) {
        if (from.contains(key)) {
            to.putBoolean(key, from.getBoolean(key));
        } else {
            to.remove(key);
        }
    }
}
