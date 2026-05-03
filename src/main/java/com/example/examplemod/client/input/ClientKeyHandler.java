package com.example.examplemod.client.input;

import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;
import com.example.examplemod.Determinant;


@Mod.EventBusSubscriber(modid = Determinant.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public class ClientKeyHandler {

    public static KeyMapping OPEN_STATS_KEY;
    public static KeyMapping CYCLE_ABILITY_KEY;
    public static KeyMapping OPEN_CHARACTER_SELECT_KEY;
    public static KeyMapping DEV_EXPLOSION_KEY;
    public static KeyMapping LODESTONE_TEST_KEY;

    @SubscribeEvent
    public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        OPEN_STATS_KEY = new KeyMapping(
                "key.determinant.open_stats",
                GLFW.GLFW_KEY_V,
                "key.categories.determinant"
        );
        event.register(OPEN_STATS_KEY);

        // ✅ NEW: press to cycle abilities
        CYCLE_ABILITY_KEY = new KeyMapping(
                "key.determinant.cycle_ability",
                GLFW.GLFW_KEY_R,
                "key.categories.determinant"
        );
        event.register(CYCLE_ABILITY_KEY);

        OPEN_CHARACTER_SELECT_KEY = new KeyMapping(
                "key.determinant.open_character_select",
                GLFW.GLFW_KEY_C,
                "key.categories.determinant"
        );
        event.register(OPEN_CHARACTER_SELECT_KEY);

        DEV_EXPLOSION_KEY = new KeyMapping(
                "key.determinant.dev_explosion",
                GLFW.GLFW_KEY_P,
                "key.categories.determinant"
        );
        event.register(DEV_EXPLOSION_KEY);

        LODESTONE_TEST_KEY = new KeyMapping(
                "key.determinant.lodestone_test",
                GLFW.GLFW_KEY_Z,
                "key.categories.determinant"
        );
        event.register(LODESTONE_TEST_KEY);
    }
}
