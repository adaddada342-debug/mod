package com.example.examplemod.common.combat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import com.example.examplemod.Determinant;


@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DeterminantIFrames {

    private static final String TAG_IFRAMES_UNTIL = "determinant_iframes_until";

    private DeterminantIFrames() {}

    public static void grant(ServerPlayer player, int ticks) {
        long until = player.level().getGameTime() + Math.max(1, ticks);
        player.getPersistentData().putLong(TAG_IFRAMES_UNTIL, until);
    }

    private static boolean active(ServerPlayer player) {
        long until = player.getPersistentData().getLong(TAG_IFRAMES_UNTIL);
        return player.level().getGameTime() < until;
    }

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer player)) return;
        if (!active(player)) return;

        // allow void/out-of-world if you want
        if (e.getSource().is(DamageTypes.OUTSIDE_BORDER)) return;

        e.setCanceled(true);
    }
}
