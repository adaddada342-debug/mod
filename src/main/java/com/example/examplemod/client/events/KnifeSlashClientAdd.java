package com.example.examplemod.client.events;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;

import java.lang.reflect.Method;

public final class KnifeSlashClientAdd {

    private KnifeSlashClientAdd() {}

    public static boolean forceAdd(ClientLevel level, int id, Entity entity) {
        try {
            Method m = ClientLevel.class.getDeclaredMethod("addEntity", int.class, Entity.class);
            m.setAccessible(true);
            m.invoke(level, id, entity);
            return true;
        } catch (Throwable ignored) {}

        try {
            Method m = ClientLevel.class.getDeclaredMethod("putNonPlayerEntity", int.class, Entity.class);
            m.setAccessible(true);
            m.invoke(level, id, entity);
            return true;
        } catch (Throwable ignored) {}

        return false;
    }
}
