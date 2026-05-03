package com.example.examplemod.client.fx;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.fml.ModList;

@OnlyIn(Dist.CLIENT)
public final class ClientShaderCompat {
    private static Boolean oculusLoaded;

    private ClientShaderCompat() {}

    public static boolean isOculusLoaded() {
        if (oculusLoaded == null) {
            oculusLoaded = ModList.get().isLoaded("oculus");
        }
        return oculusLoaded;
    }

    public static boolean isShaderPackActive() {
        return isOculusLoaded();
    }

    public static float shaderGlowMultiplier() {
        return isShaderPackActive() ? 0.78f : 1.08f;
    }

    public static float shellAlphaMultiplier() {
        return isShaderPackActive() ? 0.72f : 1.0f;
    }

    public static float distortionStrengthMultiplier() {
        return isShaderPackActive() ? 0.66f : 1.08f;
    }
}
