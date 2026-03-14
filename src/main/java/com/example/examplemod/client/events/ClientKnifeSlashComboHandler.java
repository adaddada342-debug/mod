package com.example.examplemod.client.events;

import com.example.examplemod.entity.KnifeSlashVfxEntity;
import com.example.examplemod.registry.ModEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class ClientKnifeSlashComboHandler {

    private static int localId = 2_500_000;

    private ClientKnifeSlashComboHandler() {}

    public static void onCombo(int step) {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null) return;
        if (!(p.level() instanceof ClientLevel level)) return;

        // Hard proof this handler is running
        System.out.println("[Determinant] onCombo(step=" + step + ")");

        // ✅ Shows above hotbar (actionbar-style overlay)
        mc.gui.setOverlayMessage(Component.literal("COMBO: " + step), false);

        // Spawn the slash VFX (style per step)
        Vec3 base = p.getEyePosition()
                .add(p.getLookAngle().scale(1.4))
                .add(0, -0.05, 0);

        float roll;
        float scale;

        switch (step) {
            case 1 -> { roll = 25f;  scale = 2.6f; }
            case 2 -> { roll = -15f; scale = 2.8f; }
            case 3 -> { roll = 45f;  scale = 3.0f; }
            case 4 -> { roll = 0f;   scale = 3.6f; } // “finisher”
            default -> { roll = 0f;  scale = 2.6f; }
        }

        KnifeSlashVfxEntity e = new KnifeSlashVfxEntity(
                ModEntities.KNIFE_SLASH_VFX.get(),
                level,
                base.x, base.y, base.z,
                roll, scale
        );

        e.setId(localId++);
        KnifeSlashClientAdd.forceAdd(level, e.getId(), e);
    }
}
