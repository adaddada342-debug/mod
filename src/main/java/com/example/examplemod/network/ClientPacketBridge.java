package com.example.examplemod.network;

import com.example.examplemod.Determinant;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import java.lang.reflect.Method;

public final class ClientPacketBridge {

    private ClientPacketBridge() {}

    public static void dispatch(String methodName, Object packet) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> invoke(methodName, packet));
    }

    private static void invoke(String methodName, Object packet) {
        try {
            Class<?> handlerClass = Class.forName("com.example.examplemod.client.ClientCharaPacketHandlers");
            for (Method method : handlerClass.getMethods()) {
                if (!method.getName().equals(methodName)) continue;
                Class<?>[] types = method.getParameterTypes();
                if (types.length == 1 && types[0].isAssignableFrom(packet.getClass())) {
                    method.invoke(null, packet);
                    return;
                }
            }
            Determinant.LOGGER.warn("No client packet handler {} for {}", methodName, packet.getClass().getName());
        } catch (Throwable throwable) {
            Determinant.LOGGER.error("Failed to dispatch client packet {}", methodName, throwable);
        }
    }
}
