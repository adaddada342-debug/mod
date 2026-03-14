package com.example.examplemod.mob.client.input;

import com.example.examplemod.Determinant;
import com.example.examplemod.mob.ability.MobAbilityType;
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

    private static MobAbilityType selectedAbility = MobAbilityType.TELEKINETIC_GRAB;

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

        if (MobClientKeyHandler.CYCLE_MOB_ABILITY_KEY != null) {
            while (MobClientKeyHandler.CYCLE_MOB_ABILITY_KEY.consumeClick()) {
                selectedAbility = selectedAbility.next();
                minecraft.player.displayClientMessage(Component.literal(selectedAbility.getDisplayName()), true);
            }
        }

        if (MobClientKeyHandler.ACTIVATE_MOB_ABILITY_KEY != null) {
            while (MobClientKeyHandler.ACTIVATE_MOB_ABILITY_KEY.consumeClick()) {
                ModNetworking.CHANNEL.sendToServer(new MobAbilityInputC2SPacket(selectedAbility));
            }
        }
    }
}
