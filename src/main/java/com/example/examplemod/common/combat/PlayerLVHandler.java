package com.example.examplemod.common.combat;

import com.example.examplemod.Determinant;
import com.example.examplemod.common.character.PlayerCharacterState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class PlayerLVHandler {

    // NBT keys (LOVE + XP)
    public static final String TAG_LV = "determinant_lv";
    public static final String TAG_XP = "determinant_lv_xp";

    // LOVE limits
    public static final int MIN_LV = 1;
    public static final int MAX_LV = 20;

    /* ===========================
     *  Basic getters / setters
     * ===========================
     */

    public static int getLV(ServerPlayer player) {
        if (!PlayerCharacterState.isChara(player)) return 0;
        CompoundTag data = player.getPersistentData();
        int lv = data.getInt(TAG_LV);
        if (lv < MIN_LV) {
            lv = MIN_LV;
            data.putInt(TAG_LV, lv);
        }
        if (lv > MAX_LV) {
            lv = MAX_LV;
            data.putInt(TAG_LV, lv);
        }
        return lv;
    }

    public static int getXP(ServerPlayer player) {
        if (!PlayerCharacterState.isChara(player)) return 0;
        return player.getPersistentData().getInt(TAG_XP);
    }

    public static void setLV(ServerPlayer player, int value) {
        if (!PlayerCharacterState.isChara(player)) {
            player.getPersistentData().putInt(TAG_LV, 0);
            player.getPersistentData().putInt(TAG_XP, 0);
            PlayerCharacterState.reapplyCharacterStats(player);
            return;
        }
        int clamped = Math.max(MIN_LV, Math.min(MAX_LV, value));
        CompoundTag data = player.getPersistentData();
        data.putInt(TAG_LV, clamped);

        // If at max, excess XP doesn’t matter much, but we keep it
        updateStats(player, clamped);
    }

    public static void addLV(ServerPlayer player, int delta) {
        setLV(player, getLV(player) + delta);
    }

    /* ===========================
     *  XP / kill progression
     * ===========================
     */

    /**
     * Add kill XP. Call this whenever the player kills something.
     */
    public static void addKillXP(ServerPlayer player, int amount) {
        if (!PlayerCharacterState.isChara(player)) return;
        int lv = getLV(player);
        if (lv >= MAX_LV) {
            return; // already capped
        }

        CompoundTag data = player.getPersistentData();
        int xp = data.getInt(TAG_XP);
        xp += amount;

        // Try to level up as long as we have enough XP
        while (lv < MAX_LV) {
            int required = getRequiredXPForNextLevel(lv);
            if (xp >= required) {
                xp -= required;
                lv++;
                data.putInt(TAG_LV, lv);
                updateStats(player, lv);
            } else {
                break;
            }
        }

        data.putInt(TAG_XP, xp);
    }

    /**
     * XP needed to go from this level -> next.
     * You can tweak this curve.
     *
     * Here: LV1->2 = 5 kills, LV2->3 = 10, LV3->4 = 15, ...
     * required = 5 + (lv - 1) * 5
     */
    public static int getRequiredXPForNextLevel(int currentLv) {
        if (currentLv >= MAX_LV) return Integer.MAX_VALUE;
        return 5 + (currentLv - 1) * 5;
    }

    /* ===========================
     *  Damage scaling helpers
     * ===========================
     */

    /**
     * Returns a multiplier based on LOVE.
     * E.g. LOVE 1 -> 1.0x, LOVE 10 -> 1.9x, LOVE 20 -> 2.9x
     *
     * Tweak the formula however you like.
     */
    public static float getLoveDamageMultiplier(int love) {
        love = Math.max(MIN_LV, Math.min(MAX_LV, love));
        // 10% more damage per LOVE above 1
        return 1.0F + (love - 1) * 0.10F;
    }

    public static float getLoveDamageMultiplier(ServerPlayer player) {
        return getLoveDamageMultiplier(getLV(player));
    }

    /* ===========================
     *  Stat scaling per LOVE
     * ===========================
     */

    /**
     * Update base stats when LOVE changes.
     * Adjust this to fit your design.
     */
    public static void updateStats(ServerPlayer player, int lv) {
        if (!PlayerCharacterState.isChara(player)) return;
        // Clamp
        lv = Math.max(MIN_LV, Math.min(MAX_LV, lv));

        // Health: start 20, +1 heart per LOVE
        double maxHealth = 20.0D + (lv * 2.0D); // LOVE 20 -> 60 HP
        if (player.getAttribute(Attributes.MAX_HEALTH) != null) {
            player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(maxHealth);
        }

        // Attack damage: start 4, +0.3 per LOVE
        if (player.getAttribute(Attributes.ATTACK_DAMAGE) != null) {
            double baseAttack = 4.0D + (lv * 0.3D);
            player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(baseAttack);
        }

        // Movement speed: tiny boost per LOVE
        if (player.getAttribute(Attributes.MOVEMENT_SPEED) != null) {
            double baseSpeed = 0.1D + (lv * 0.002D);
            player.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(baseSpeed);
        }

        // Make sure we don’t leave the player half-dead after max health changes
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }
}
