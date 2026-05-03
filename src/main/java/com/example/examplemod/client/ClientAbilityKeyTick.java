package com.example.examplemod.client;

import com.example.examplemod.Determinant;
import com.example.examplemod.client.fx.ClientLodestoneVfxTest;
import com.example.examplemod.client.input.ClientKeyHandler;
import com.example.examplemod.network.CharaDevExplosionC2SPacket;
import com.example.examplemod.network.CycleKnifeAbilityC2SPacket;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientAbilityKeyTick {

    private ClientAbilityKeyTick() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        if (ClientKeyHandler.CYCLE_ABILITY_KEY != null) {
            while (ClientKeyHandler.CYCLE_ABILITY_KEY.consumeClick()) {
                ModNetworking.CHANNEL.sendToServer(new CycleKnifeAbilityC2SPacket());
            }
        }

        if (ClientKeyHandler.DEV_EXPLOSION_KEY != null) {
            while (ClientKeyHandler.DEV_EXPLOSION_KEY.consumeClick()) {
                ModNetworking.CHANNEL.sendToServer(new CharaDevExplosionC2SPacket());
            }
        }

        if (ClientKeyHandler.LODESTONE_TEST_KEY != null) {
            while (ClientKeyHandler.LODESTONE_TEST_KEY.consumeClick()) {
                ClientLodestoneVfxTest.trigger();
            }
        }
    }
}
