package com.example.examplemod.mob.client.input;

import com.example.examplemod.Determinant;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = Determinant.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class MobClientKeyHandler {

    public static KeyMapping CYCLE_MOB_ABILITY_KEY;
    public static KeyMapping ACTIVATE_MOB_ABILITY_KEY;

    private MobClientKeyHandler() {}

    @SubscribeEvent
    public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        CYCLE_MOB_ABILITY_KEY = new KeyMapping(
                "key.determinant.mob_cycle_ability",
                GLFW.GLFW_KEY_X,
                "key.categories.determinant.mob"
        );
        ACTIVATE_MOB_ABILITY_KEY = new KeyMapping(
                "key.determinant.mob_activate_ability",
                GLFW.GLFW_KEY_G,
                "key.categories.determinant.mob"
        );

        event.register(CYCLE_MOB_ABILITY_KEY);
        event.register(ACTIVATE_MOB_ABILITY_KEY);
    }
}
