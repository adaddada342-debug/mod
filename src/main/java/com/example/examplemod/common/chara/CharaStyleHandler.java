package com.example.examplemod.common.chara;

import com.example.examplemod.common.character.PlayerCharacterState;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

public final class CharaStyleHandler {

    public static final String TAG_STYLE = "det_chara_style";
    public static final String TAG_DECAY_PAUSE = "det_chara_style_decay_pause";
    public static final String TAG_LAST_STYLE_TICK = "det_chara_last_style_tick";

    public static final int MAX_STYLE = 100;

    private CharaStyleHandler() {}

    public static int getStyle(ServerPlayer player) {
        if (player == null || !PlayerCharacterState.isChara(player)) return 0;
        return clamp(player.getPersistentData().getInt(TAG_STYLE));
    }

    public static void setStyle(ServerPlayer player, int value, String reason) {
        if (player == null) return;
        int clamped = clamp(value);
        CompoundTag data = player.getPersistentData();
        data.putInt(TAG_STYLE, clamped);
        data.putLong(TAG_LAST_STYLE_TICK, player.level().getGameTime());
        if (clamped >= 80) {
            data.putInt(TAG_DECAY_PAUSE, 60);
        }
        sync(player, reason);
    }

    public static void addStyle(ServerPlayer player, int amount, String reason) {
        if (player == null || !PlayerCharacterState.isChara(player) || amount <= 0) return;
        setStyle(player, getStyle(player) + amount, reason);
        if (getStyle(player) >= 80) {
            CharaDialogueHandler.trySpeak(player, CharaDialogueTrigger.STYLE_HIGH);
        }
    }

    public static void tick(ServerPlayer player) {
        if (player == null || !PlayerCharacterState.isChara(player)) return;
        CompoundTag data = player.getPersistentData();

        int pause = data.getInt(TAG_DECAY_PAUSE);
        if (pause > 0) {
            data.putInt(TAG_DECAY_PAUSE, pause - 1);
            return;
        }

        long now = player.level().getGameTime();
        long last = data.getLong(TAG_LAST_STYLE_TICK);
        if (last <= 0L || now - last < 100L) return;
        if ((now & 7L) != 0L) return;

        int style = getStyle(player);
        if (style <= 0) return;
        data.putInt(TAG_STYLE, Math.max(0, style - 1));
        if ((now & 31L) == 0L) sync(player, "");
    }

    public static void sync(ServerPlayer player, String reason) {
        if (player == null || player.connection == null) return;
        ModNetworking.sendCharaDetermination(player, getStyle(player), reason);
    }

    public static void copyFrom(ServerPlayer oldPlayer, ServerPlayer newPlayer) {
        if (oldPlayer == null || newPlayer == null) return;
        CompoundTag from = oldPlayer.getPersistentData();
        CompoundTag to = newPlayer.getPersistentData();
        copyInt(from, to, TAG_STYLE);
        copyInt(from, to, TAG_DECAY_PAUSE);
        if (from.contains(TAG_LAST_STYLE_TICK)) {
            to.putLong(TAG_LAST_STYLE_TICK, from.getLong(TAG_LAST_STYLE_TICK));
        } else {
            to.remove(TAG_LAST_STYLE_TICK);
        }
    }

    private static void copyInt(CompoundTag from, CompoundTag to, String key) {
        if (from.contains(key)) to.putInt(key, from.getInt(key));
        else to.remove(key);
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(MAX_STYLE, value));
    }
}
