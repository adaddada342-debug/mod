package com.example.examplemod.common.character;

import com.example.examplemod.Determinant;
import com.example.examplemod.common.chara.CharaDialogueHandler;
import com.example.examplemod.common.chara.CharaDialogueTrigger;
import com.example.examplemod.common.chara.CharaStyleHandler;
import com.example.examplemod.common.combat.PlayerLVHandler;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

public final class PlayerCharacterState {

    public static final String TAG_SELECTED_CHARACTER = "det_selected_character";
    public static final String TAG_SELECTION_INTRO_SENT = "det_chara_intro_sent";

    private PlayerCharacterState() {}

    public static DeterminantCharacter getSelected(ServerPlayer player) {
        if (player == null) return DeterminantCharacter.NONE;
        CompoundTag data = player.getPersistentData();
        return DeterminantCharacter.byId(data.getString(TAG_SELECTED_CHARACTER));
    }

    public static void setSelected(ServerPlayer player, DeterminantCharacter character) {
        if (player == null || character == null) return;
        player.getPersistentData().putString(TAG_SELECTED_CHARACTER, character.id());
        reapplyCharacterStats(player);
        sync(player, false);
    }

    public static boolean hasSelected(ServerPlayer player) {
        return player != null && player.getPersistentData().contains(TAG_SELECTED_CHARACTER);
    }

    public static void clearSelected(ServerPlayer player) {
        if (player == null) return;
        CompoundTag data = player.getPersistentData();
        data.remove(TAG_SELECTED_CHARACTER);
        data.remove(TAG_SELECTION_INTRO_SENT);
        CharaStyleHandler.setStyle(player, 0, "");
        reapplyCharacterStats(player);
        sync(player, true);
    }

    public static boolean isChara(ServerPlayer player) {
        return getSelected(player) == DeterminantCharacter.CHARA;
    }

    public static void copyFrom(ServerPlayer oldPlayer, ServerPlayer newPlayer) {
        if (oldPlayer == null || newPlayer == null) return;
        CompoundTag from = oldPlayer.getPersistentData();
        CompoundTag to = newPlayer.getPersistentData();

        if (from.contains(TAG_SELECTED_CHARACTER)) {
            to.putString(TAG_SELECTED_CHARACTER, from.getString(TAG_SELECTED_CHARACTER));
        } else {
            to.remove(TAG_SELECTED_CHARACTER);
        }

        if (from.contains(TAG_SELECTION_INTRO_SENT)) {
            to.putBoolean(TAG_SELECTION_INTRO_SENT, from.getBoolean(TAG_SELECTION_INTRO_SENT));
        } else {
            to.remove(TAG_SELECTION_INTRO_SENT);
        }
    }

    public static void sync(ServerPlayer player, boolean openSelectIfMissing) {
        if (player == null || player.connection == null) return;
        ModNetworking.sendCharacterState(player, openSelectIfMissing && !hasSelected(player));
    }

    public static void requestSelection(ServerPlayer player) {
        sync(player, true);
    }

    public static void applySelectionEffects(ServerPlayer player) {
        if (player == null) return;

        if (!isChara(player)) {
            reapplyCharacterStats(player);
            sync(player, false);
            return;
        }

        ensureRealKnife(player);
        if (player.getPersistentData().getInt(PlayerLVHandler.TAG_LV) < PlayerLVHandler.MIN_LV) {
            PlayerLVHandler.setLV(player, PlayerLVHandler.MIN_LV);
        } else {
            PlayerLVHandler.updateStats(player, PlayerLVHandler.getLV(player));
        }

        CharaStyleHandler.sync(player, "");
        sync(player, false);

        if (!player.getPersistentData().getBoolean(TAG_SELECTION_INTRO_SENT)) {
            player.getPersistentData().putBoolean(TAG_SELECTION_INTRO_SENT, true);
            ModNetworking.sendCinematicBars(player, 80);
            ModNetworking.sendCinematicSubtitle(player, "A name has been chosen.", 1, 70);
            CharaDialogueHandler.trySpeak(player, CharaDialogueTrigger.SELECT_INTRO, true);
        }
    }

    public static void reapplyCharacterStats(ServerPlayer player) {
        if (player == null) return;
        if (isChara(player)) {
            PlayerLVHandler.updateStats(player, Math.max(PlayerLVHandler.MIN_LV, PlayerLVHandler.getLV(player)));
            return;
        }

        if (player.getAttribute(Attributes.MAX_HEALTH) != null) {
            player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20.0D);
        }
        if (player.getAttribute(Attributes.ATTACK_DAMAGE) != null) {
            player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(1.0D);
        }
        if (player.getAttribute(Attributes.MOVEMENT_SPEED) != null) {
            player.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.1D);
        }
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }

    private static void ensureRealKnife(ServerPlayer player) {
        boolean hasKnife = false;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.getItem() == Determinant.REAL_KNIFE.get()) {
                hasKnife = true;
                break;
            }
        }
        if (!hasKnife && player.getOffhandItem().getItem() == Determinant.REAL_KNIFE.get()) {
            hasKnife = true;
        }
        if (hasKnife) return;

        ItemStack knife = new ItemStack(Determinant.REAL_KNIFE.get());
        if (!player.getInventory().add(knife)) {
            player.drop(knife, false);
        }
    }
}
