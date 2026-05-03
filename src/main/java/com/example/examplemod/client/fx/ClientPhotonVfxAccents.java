package com.example.examplemod.client.fx;

import com.example.examplemod.Determinant;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

@OnlyIn(Dist.CLIENT)
public final class ClientPhotonVfxAccents {
    private static boolean warnedFailure;

    private ClientPhotonVfxAccents() {}

    public static void triggerCinematicAccent(Level level, Vec3 center, int age, boolean deathProfile) {
        if (level == null || center == null || !ModList.get().isLoaded("photon")) return;

        ResourceLocation effect = null;
        if (age == 20) {
            effect = effect("chara/first_pull", deathProfile);
        } else if (age == 55) {
            effect = effect("chara/violent_implosion", deathProfile);
        } else if (age == 105) {
            effect = effect("chara/compression_hold", deathProfile);
        } else if (age == 122) {
            effect = effect("chara/detonation", deathProfile);
        } else if (age == 170) {
            effect = effect("chara/aftermath", deathProfile);
        }

        if (effect != null) {
            tryPlayBlockEffect(level, center, effect);
        }
    }

    public static void playPhotonAccent(Level level, ResourceLocation effectLocation, Vec3 center) {
        if (level == null || center == null || effectLocation == null || !ModList.get().isLoaded("photon")) return;
        tryPlayBlockEffect(level, center, effectLocation);
    }

    private static ResourceLocation effect(String path, boolean deathProfile) {
        return new ResourceLocation(Determinant.MODID, deathProfile ? "photon/death_refusal/" + path : "photon/dev_test/" + path);
    }

    private static void tryPlayBlockEffect(Level level, Vec3 center, ResourceLocation effectLocation) {
        try {
            Class<?> helperClass = Class.forName("com.lowdragmc.photon.client.fx.FXHelper");
            Class<?> fxClass = Class.forName("com.lowdragmc.photon.client.fx.FX");
            Class<?> blockEffectClass = Class.forName("com.lowdragmc.photon.client.fx.BlockEffect");

            Method getFx = helperClass.getMethod("getFX", ResourceLocation.class);
            Object fx = getFx.invoke(null, effectLocation);
            if (fx == null) return;

            Constructor<?> constructor = blockEffectClass.getConstructor(fxClass, Level.class, BlockPos.class);
            Object blockEffect = constructor.newInstance(fx, level, BlockPos.containing(center));

            Method setCheckState = blockEffectClass.getMethod("setCheckState", boolean.class);
            setCheckState.invoke(blockEffect, false);

            Method start = blockEffectClass.getMethod("start");
            start.invoke(blockEffect);
        } catch (Throwable error) {
            if (!warnedFailure) {
                warnedFailure = true;
                Determinant.LOGGER.warn("Photon cinematic accent failed; continuing without authored Photon detail effects.", error);
            }
        }
    }
}
