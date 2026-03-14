package com.example.examplemod.client;

import net.minecraft.client.Minecraft;

public final class ClientLeftArmHide {
    private ClientLeftArmHide() {}

    private static int hideLeftArmUntilClientTick = 0;

    public static void hideForTicks(int ticks) {
        int now = (int) Minecraft.getInstance().level.getGameTime();
        hideLeftArmUntilClientTick = Math.max(hideLeftArmUntilClientTick, now + ticks);
    }

    public static boolean shouldHide() {
        if (Minecraft.getInstance().level == null) return false;
        int now = (int) Minecraft.getInstance().level.getGameTime();
        return now < hideLeftArmUntilClientTick;
    }
}
