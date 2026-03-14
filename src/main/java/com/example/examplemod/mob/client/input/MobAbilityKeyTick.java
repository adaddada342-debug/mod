package com.example.examplemod.mob.client.input;

import com.example.examplemod.Determinant;
import com.example.examplemod.mob.ability.MobAbilityType;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobCapabilities;
import com.example.examplemod.network.MobAbilityInputC2SPacket;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class MobAbilityKeyTick {

    private static MobAbilityType selectedAbility = MobAbilityType.TERRAIN_UPLIFT;

    private MobAbilityKeyTick() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            return;
        }

        IMobPlayerData mobData = minecraft.player.getCapability(MobCapabilities.MOB_PLAYER_DATA).resolve().orElse(null);

        if (MobClientKeyHandler.CYCLE_MOB_ABILITY_KEY != null) {
            while (MobClientKeyHandler.CYCLE_MOB_ABILITY_KEY.consumeClick()) {
                selectedAbility = selectedAbility.next();
                minecraft.player.displayClientMessage(buildSelectionMessage(mobData), true);
            }
        }

        if (MobClientKeyHandler.ACTIVATE_MOB_ABILITY_KEY != null) {
            while (MobClientKeyHandler.ACTIVATE_MOB_ABILITY_KEY.consumeClick()) {
                if (mobData == null) {
                    minecraft.player.displayClientMessage(Component.literal(selectedAbility.getDisplayName()), true);
                }
                ModNetworking.CHANNEL.sendToServer(new MobAbilityInputC2SPacket(selectedAbility));
            }
        }
    }

    private static Component buildSelectionMessage(IMobPlayerData data) {
        StringBuilder builder = new StringBuilder(selectedAbility.getDisplayName());
        if (data == null || !data.isMobActive()) {
            builder.append(" - dormant until danger or strain raises your %.");
            return Component.literal(builder.toString());
        }

        int effectivePercent = data.getMode() == com.example.examplemod.mob.capability.MobPowerMode.QUESTION ? 100 : data.getPercent();
        if (selectedAbility.isUnlockedAt(effectivePercent)) {
            builder.append(" - ").append(selectedAbility.getActionHint());
        } else {
            builder.append(" - unlocks at ").append(selectedAbility.getRequiredPercent()).append("%.");
        }
        return Component.literal(builder.toString());
    }
}