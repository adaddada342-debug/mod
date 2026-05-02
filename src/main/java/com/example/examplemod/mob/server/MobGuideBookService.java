package com.example.examplemod.mob.server;

import com.example.examplemod.Determinant;
import com.example.examplemod.mob.capability.IMobPlayerData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MobGuideBookService {

    private MobGuideBookService() {}

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        MobStateAccess.get(player).ifPresent(data -> grantGuideBookIfNeeded(player, data));
    }

    private static void grantGuideBookIfNeeded(ServerPlayer player, IMobPlayerData data) {
        if (data.hasReceivedGuideBook()) {
            return;
        }

        ItemStack guideBook = createGuideBook();
        boolean added = player.addItem(guideBook);
        if (!added) {
            ItemEntity dropped = player.drop(guideBook, false);
            if (dropped != null) {
                dropped.setNoPickUpDelay();
            }
        }

        data.setReceivedGuideBook(true);
        data.markDirty();
        player.sendSystemMessage(Component.literal("A psychic field manual settles into your hands."));
    }

    private static ItemStack createGuideBook() {
        ItemStack stack = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = stack.getOrCreateTag();
        tag.putString("title", "Mob Psycho Field Notes");
        tag.putString("author", "Determinant");

        ListTag pages = new ListTag();
        addPage(pages,
                "Mob's power is emotion under pressure. Your percentage rises when survival gets dramatic: taking damage, huge hits, explosions, hostile pressure, and using psychic force all push it upward. When the danger fades, it slowly settles back down.");
        addPage(pages,
                "Controls:\n\nX - Cycle psychic ability\nG - Use selected ability\n\nMacro Telekinesis is the safest opener. Tap G for a quick lift, hold G to widen the tear, release to rip terrain free, then press G again to launch the suspended mass.");
        addPage(pages,
                "Ability rhythm:\n\nTelekinetic Grab seizes targets ahead of you. Press G again to throw, or look down to slam.\nPsychic Crush compresses a grabbed or nearby target.\nRepulsion Wave blasts threats away.\nPsychic Barrage hammers targets with rapid invisible hits.\nPsychic Implosion unlocks later and creates a gravity knot.");
        addPage(pages,
                "100% is not a buff icon. It is a release state. The moment your pressure peaks, the field bursts outward and the world becomes unstable around you. It is powerful, short-lived, and best reached in moments of real danger.");
        addPage(pages,
                "??? is something else entirely. It is calmer, darker, and far more absolute than 100%. Reality stops pushing back. The disaster builds in phases: pressure, extraction, catastrophic control, then a brief oppressive aftermath before the next surge.");
        addPage(pages,
                "Survival tips:\n\nDo not stand still when your percentage rises. Use terrain as ammunition, seize priority threats, and let pressure build before committing to Implosion or Barrage. If a use fails, read the action bar: it tells you whether the problem is range, cooldown, terrain, or unlock level.");
        addPage(pages,
                "Spectacle presets:\n\nUse /mob_quality low_device, /mob_quality medium, /mob_quality high_end, or /mob_quality full_mob_psycho_package. These presets keep the same Mob fantasy, but scale debris, macro terrain intensity, passive reactions, charge lift scale, particles, and screen pressure to match your hardware.");

        tag.put("pages", pages);
        tag.putInt("generation", 0);
        return stack;
    }

    private static void addPage(ListTag pages, String text) {
        pages.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(text))));
    }
}
