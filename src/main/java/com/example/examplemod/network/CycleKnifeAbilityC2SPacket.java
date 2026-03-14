package com.example.examplemod.network;

import com.example.examplemod.common.item.RealKnifeItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class CycleKnifeAbilityC2SPacket {

    public CycleKnifeAbilityC2SPacket() {}

    public static void encode(CycleKnifeAbilityC2SPacket msg, net.minecraft.network.FriendlyByteBuf buf) {
        // no payload
    }

    public static CycleKnifeAbilityC2SPacket decode(net.minecraft.network.FriendlyByteBuf buf) {
        return new CycleKnifeAbilityC2SPacket();
    }

    public static void handle(CycleKnifeAbilityC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer p = context.getSender();
            if (p == null) return;

            var data = p.getPersistentData();
            int lv = data.getInt(RealKnifeItem.TAG_LV);

            int maxUnlocked = getMaxUnlockedAbility(lv);
            if (maxUnlocked < 0) return;

            int current = data.getInt(RealKnifeItem.TAG_SELECTED_ABILITY);
            if (current < 0 || current > maxUnlocked) current = 0;

            int next = current + 1;
            if (next > maxUnlocked) next = 0;

            data.putInt(RealKnifeItem.TAG_SELECTED_ABILITY, next);

            // Show actionbar (server tells client)
            RealKnifeItem.showAbilityActionBarStatic(p, next, lv);

            // Click feedback
            p.serverLevel().playSound(
                    null,
                    p.getX(), p.getY(), p.getZ(),
                    SoundEvents.UI_BUTTON_CLICK.value(),
                    SoundSource.PLAYERS,
                    0.7f,
                    1.5f
            );
        });

        context.setPacketHandled(true);
    }

    private static int getMaxUnlockedAbility(int lv) {
        if (lv >= 20) return RealKnifeItem.ABILITY_SPECIAL_HELL;
        if (lv >= 15) return RealKnifeItem.ABILITY_VOID_LINE;
        if (lv >= 10) return RealKnifeItem.ABILITY_SOUL_REAVER;
        if (lv >= 5) return RealKnifeItem.ABILITY_DASH;
        return -1;
    }
}
