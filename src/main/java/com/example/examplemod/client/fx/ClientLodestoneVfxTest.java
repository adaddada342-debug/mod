package com.example.examplemod.client.fx;

import com.example.examplemod.Determinant;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.RegistryObject;

import java.awt.Color;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

@OnlyIn(Dist.CLIENT)
public final class ClientLodestoneVfxTest {
    private static boolean warnedMissing;
    private static boolean warnedFailure;

    private ClientLodestoneVfxTest() {}

    public static void trigger() {
        if (!ModList.get().isLoaded("lodestone")) {
            if (!warnedMissing) {
                warnedMissing = true;
                Determinant.LOGGER.info("Lodestone test skipped: Lodestone is not loaded.");
            }
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        Level level = mc.level;
        if (player == null || level == null) return;

        Vec3 center = player.position().add(0.0, 1.0, 0.0);
        Vec3 look = player.getLookAngle().normalize();
        Vec3 trailStart = center.subtract(look.scale(2.4)).add(0.0, 0.15, 0.0);
        Vec3 trailEnd = center.add(look.scale(0.8)).add(0.0, 0.2, 0.0);

        try {
            addScreenshake(center);
            spawnBurst(level, center);
            spawnTrail(level, trailStart, trailEnd);
        } catch (Throwable error) {
            if (!warnedFailure) {
                warnedFailure = true;
                Determinant.LOGGER.warn("Lodestone test effect failed; disabling noisy repeats for this session.", error);
            }
        }
    }

    public static void triggerCinematicAccent(Level level, Vec3 center, int age, int lod, boolean deathProfile) {
        if (level == null || !ModList.get().isLoaded("lodestone")) return;

        try {
            int detail = Math.max(1, Math.min(3, lod));
            if (age == 20) {
                addScreenshake(center, 16, 2.5f, 28.0f, 0.05f, 0.03f);
            } else if (age == 55 || age == 84) {
                addScreenshake(center, 20, 4.0f, 34.0f, 0.11f, 0.06f);
                spawnImplosionTrails(level, center, age, detail, deathProfile);
            } else if (age > 55 && age < 105 && age % 12 == 0) {
                spawnImplosionTrails(level, center, age, detail, deathProfile);
            } else if (age == 105) {
                addScreenshake(center, 24, 4.0f, 38.0f, 0.08f, 0.05f);
                spawnBurst(level, center, 18 * detail, 0.13f, 0.0f, 18, hotColor(deathProfile), redColor(deathProfile), 0.08d, 0.10d);
            } else if (age == 122) {
                addScreenshake(center, 34, 6.0f, 52.0f, 0.42f, 0.22f);
                spawnBurst(level, center, 34 * detail, 0.24f, 0.0f, 22, hotColor(deathProfile), redColor(deathProfile), 0.38d, 0.30d);
                spawnShockTrails(level, center, detail, deathProfile);
            } else if (age > 145 && age < 214 && age % 14 == 0) {
                Vec3 emberCenter = center.add(0.0D, 3.5D + (age - 145) * 0.035D, 0.0D);
                spawnBurst(level, emberCenter, 5 * detail, 0.09f, 0.0f, 28, redColor(deathProfile), new Color(55, 6, 3), 0.10d, 0.16d);
            }
        } catch (Throwable error) {
            if (!warnedFailure) {
                warnedFailure = true;
                Determinant.LOGGER.warn("Lodestone cinematic accents failed; continuing with native Chara VFX only.", error);
            }
        }
    }

    public static void playLodestoneShake(Vec3 center, int duration, float falloffStart, float falloffEnd,
                                          float xIntensity, float yIntensity) {
        if (center == null || !ModList.get().isLoaded("lodestone")) return;
        try {
            addScreenshake(center, duration, falloffStart, falloffEnd, xIntensity, yIntensity);
        } catch (Throwable error) {
            warnLodestoneFailure("shake", error);
        }
    }

    public static void playLodestoneTrail(Level level, Vec3 start, Vec3 end, boolean deathProfile, float scale, int lifetime) {
        if (level == null || start == null || end == null || !ModList.get().isLoaded("lodestone")) return;
        try {
            spawnTrail(level, start, end, deathProfile, scale, lifetime);
        } catch (Throwable error) {
            warnLodestoneFailure("trail", error);
        }
    }

    public static void playLodestoneBurst(Level level, Vec3 center, int count, boolean deathProfile, float scale, int lifetime) {
        if (level == null || center == null || !ModList.get().isLoaded("lodestone")) return;
        try {
            spawnBurst(level, center, count, scale, 0.0f, lifetime,
                    hotColor(deathProfile), redColor(deathProfile), 0.18d, 0.20d);
        } catch (Throwable error) {
            warnLodestoneFailure("burst", error);
        }
    }

    private static void warnLodestoneFailure(String effect, Throwable error) {
        if (!warnedFailure) {
            warnedFailure = true;
            Determinant.LOGGER.warn("Lodestone {} effect failed; continuing with native Chara VFX only.", effect, error);
        }
    }

    private static void addScreenshake(Vec3 center) throws ReflectiveOperationException {
        addScreenshake(center, 18, 3.0f, 18.0f, 0.12f, 0.08f);
    }

    private static void addScreenshake(Vec3 center, int duration, float falloffStart, float falloffEnd, float xIntensity, float yIntensity)
            throws ReflectiveOperationException {
        Class<?> baseClass = Class.forName("team.lodestar.lodestone.systems.screenshake.ScreenshakeInstance");
        Class<?> positionedClass = Class.forName("team.lodestar.lodestone.systems.screenshake.PositionedScreenshakeInstance");
        Class<?> handlerClass = Class.forName("team.lodestar.lodestone.handlers.ScreenshakeHandler");

        Constructor<?> constructor = positionedClass.getConstructor(int.class, Vec3.class, float.class, float.class);
        Object shake = constructor.newInstance(duration, center, falloffStart, falloffEnd);

        Method setIntensity = baseClass.getMethod("setIntensity", float.class, float.class, float.class);
        setIntensity.invoke(shake, xIntensity, yIntensity, 0.0f);

        Method addScreenshake = handlerClass.getMethod("addScreenshake", baseClass);
        addScreenshake.invoke(null, shake);
    }

    private static void spawnBurst(Level level, Vec3 center) throws ReflectiveOperationException {
        spawnBurst(level, center, 28, 0.18f, 0.02f, 16,
                new Color(255, 245, 220), new Color(255, 40, 50), 0.18d, 0.22d);
    }

    private static void spawnBurst(Level level, Vec3 center, int count, float startScale, float endScale, int lifetime,
                                   Color startColor, Color endColor, double horizontalMotion, double verticalMotion)
            throws ReflectiveOperationException {
        Object builder = createWorldBuilder("SPARK_PARTICLE");
        configureBuilder(builder, startColor, endColor, startScale, endScale, lifetime);

        invoke(builder, "setRandomMotion", double.class, double.class, double.class, horizontalMotion, verticalMotion, horizontalMotion);
        invoke(builder, "setRandomOffset", double.class, double.class, double.class, 0.35d, 0.18d, 0.35d);
        invoke(builder, "repeat", Level.class, double.class, double.class, double.class, int.class,
                level, center.x, center.y, center.z, count);
    }

    private static void spawnTrail(Level level, Vec3 start, Vec3 end) throws ReflectiveOperationException {
        Object builder = createWorldBuilder("WISP_PARTICLE");
        configureBuilder(builder, new Color(255, 85, 85), new Color(120, 0, 0), 0.12f, 0.0f, 12);

        invoke(builder, "setRandomOffset", double.class, double.class, double.class, 0.03d, 0.03d, 0.03d);
        invoke(builder, "spawnLine", Level.class, Vec3.class, Vec3.class, level, start, end);
    }

    private static void spawnImplosionTrails(Level level, Vec3 center, int age, int lod, boolean deathProfile)
            throws ReflectiveOperationException {
        int rays = 2 + lod;
        double baseRadius = 18.0D + lod * 4.0D;
        for (int i = 0; i < rays; i++) {
            double angle = (age * 0.19D + i * Math.PI * 2.0D / rays);
            double height = 1.0D + (i % 3) * 0.9D;
            Vec3 start = center.add(Math.cos(angle) * baseRadius, height, Math.sin(angle) * baseRadius);
            Vec3 end = center.add(Math.cos(angle + 0.15D) * 2.2D, 0.3D + height * 0.2D, Math.sin(angle + 0.15D) * 2.2D);
            spawnTrail(level, start, end, deathProfile, 0.11f, 15);
        }
    }

    private static void spawnShockTrails(Level level, Vec3 center, int lod, boolean deathProfile)
            throws ReflectiveOperationException {
        int rays = 8 + lod * 2;
        for (int i = 0; i < rays; i++) {
            double angle = i * Math.PI * 2.0D / rays;
            Vec3 start = center.add(Math.cos(angle) * 1.0D, 0.1D, Math.sin(angle) * 1.0D);
            Vec3 end = center.add(Math.cos(angle) * (10.0D + lod * 4.0D), 0.2D, Math.sin(angle) * (10.0D + lod * 4.0D));
            spawnTrail(level, start, end, deathProfile, 0.16f, 18);
        }
    }

    private static void spawnTrail(Level level, Vec3 start, Vec3 end, boolean deathProfile, float scale, int lifetime)
            throws ReflectiveOperationException {
        Object builder = createWorldBuilder("WISP_PARTICLE");
        configureBuilder(builder, hotColor(deathProfile), redColor(deathProfile), scale, 0.0f, lifetime);
        invoke(builder, "setRandomOffset", double.class, double.class, double.class, 0.02d, 0.02d, 0.02d);
        invoke(builder, "spawnLine", Level.class, Vec3.class, Vec3.class, level, start, end);
    }

    private static Color hotColor(boolean deathProfile) {
        return deathProfile ? new Color(255, 220, 210) : new Color(255, 245, 225);
    }

    private static Color redColor(boolean deathProfile) {
        return deathProfile ? new Color(185, 0, 18) : new Color(255, 45, 50);
    }

    private static Object createWorldBuilder(String particleFieldName) throws ReflectiveOperationException {
        Class<?> registryClass = Class.forName("team.lodestar.lodestone.registry.common.particle.LodestoneParticleRegistry");
        Class<?> builderClass = Class.forName("team.lodestar.lodestone.systems.particle.builder.WorldParticleBuilder");

        Field field = registryClass.getField(particleFieldName);
        Object particleType = field.get(null);
        Method create = builderClass.getMethod("create", RegistryObject.class);
        return create.invoke(null, particleType);
    }

    private static void configureBuilder(Object builder, Color startColor, Color endColor, float startScale, float endScale, int lifetime)
            throws ReflectiveOperationException {
        Object colorData = createColorData(startColor, endColor);
        Object scaleData = createGenericData(startScale, endScale, 0.65f);
        Object transparencyData = createGenericData(0.95f, 0.0f, 0.85f);

        invoke(builder, "setColorData", colorData.getClass(), colorData);
        invoke(builder, "setScaleData", scaleData.getClass(), scaleData);
        invoke(builder, "setTransparencyData", transparencyData.getClass(), transparencyData);
        invoke(builder, "setLifetime", int.class, lifetime);
        invoke(builder, "setFullBrightLighting");
        invoke(builder, "enableForcedSpawn");
    }

    private static Object createColorData(Color start, Color end) throws ReflectiveOperationException {
        Class<?> colorDataClass = Class.forName("team.lodestar.lodestone.systems.particle.data.color.ColorParticleData");
        Method create = colorDataClass.getMethod("create", Color.class, Color.class);
        Object builder = create.invoke(null, start, end);
        Method build = builder.getClass().getMethod("build");
        return build.invoke(builder);
    }

    private static Object createGenericData(float start, float end, float coefficient) throws ReflectiveOperationException {
        Class<?> genericDataClass = Class.forName("team.lodestar.lodestone.systems.particle.data.GenericParticleData");
        Method create = genericDataClass.getMethod("create", float.class, float.class, float.class);
        Object builder = create.invoke(null, start, end, coefficient);
        Method build = builder.getClass().getMethod("build");
        Object data = build.invoke(builder);
        Method bake = data.getClass().getMethod("bake");
        return bake.invoke(data);
    }

    private static Object invoke(Object target, String methodName, Class<?> firstType, Object firstValue) throws ReflectiveOperationException {
        Method method = target.getClass().getMethod(methodName, firstType);
        return method.invoke(target, firstValue);
    }

    private static Object invoke(Object target, String methodName, Class<?> firstType, Class<?> secondType, Class<?> thirdType,
                                 Object firstValue, Object secondValue, Object thirdValue) throws ReflectiveOperationException {
        Method method = target.getClass().getMethod(methodName, firstType, secondType, thirdType);
        return method.invoke(target, firstValue, secondValue, thirdValue);
    }

    private static Object invoke(Object target, String methodName, Class<?> firstType, Class<?> secondType, Class<?> thirdType,
                                 Class<?> fourthType, Object firstValue, Object secondValue, Object thirdValue, Object fourthValue)
            throws ReflectiveOperationException {
        Method method = target.getClass().getMethod(methodName, firstType, secondType, thirdType, fourthType);
        return method.invoke(target, firstValue, secondValue, thirdValue, fourthValue);
    }

    private static Object invoke(Object target, String methodName, Class<?> firstType, Class<?> secondType, Class<?> thirdType,
                                 Class<?> fourthType, Class<?> fifthType, Object firstValue, Object secondValue, Object thirdValue,
                                 Object fourthValue, Object fifthValue) throws ReflectiveOperationException {
        Method method = target.getClass().getMethod(methodName, firstType, secondType, thirdType, fourthType, fifthType);
        return method.invoke(target, firstValue, secondValue, thirdValue, fourthValue, fifthValue);
    }

    private static Object invoke(Object target, String methodName) throws ReflectiveOperationException {
        Method method = target.getClass().getMethod(methodName);
        return method.invoke(target);
    }
}
