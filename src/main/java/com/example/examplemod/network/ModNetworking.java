package com.example.examplemod.network;

import com.example.examplemod.Determinant;
import com.example.examplemod.mob.audio.MobAudioCue;
import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.quality.MobQualityPreset;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public class ModNetworking {

    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(Determinant.MODID, "main"),
            () -> PROTOCOL,
            PROTOCOL::equals,
            PROTOCOL::equals
    );

    private static int id = 0;

    public static void register() {
        id = 0;

        CHANNEL.messageBuilder(ImpactFXS2CPacket.class, id++)
                .encoder(ImpactFXS2CPacket::encode)
                .decoder(ImpactFXS2CPacket::decode)
                .consumerMainThread(ImpactFXS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(ImpactFlashS2CPacket.class, id++)
                .encoder(ImpactFlashS2CPacket::encode)
                .decoder(ImpactFlashS2CPacket::decode)
                .consumerMainThread(ImpactFlashS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(KnifeSlashComboS2CPacket.class, id++)
                .encoder(KnifeSlashComboS2CPacket::encode)
                .decoder(KnifeSlashComboS2CPacket::decode)
                .consumerMainThread(KnifeSlashComboS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(RealKnifeStyleS2CPacket.class, id++)
                .encoder(RealKnifeStyleS2CPacket::encode)
                .decoder(RealKnifeStyleS2CPacket::decode)
                .consumerMainThread(RealKnifeStyleS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(RealKnifeKillsS2CPacket.class, id++)
                .encoder(RealKnifeKillsS2CPacket::encode)
                .decoder(RealKnifeKillsS2CPacket::decode)
                .consumerMainThread(RealKnifeKillsS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(ForceLookS2CPacket.class, id++)
                .encoder(ForceLookS2CPacket::encode)
                .decoder(ForceLookS2CPacket::decode)
                .consumerMainThread(ForceLookS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(CutsceneS2CPacket.class, id++)
                .encoder(CutsceneS2CPacket::encode)
                .decoder(CutsceneS2CPacket::decode)
                .consumerMainThread(CutsceneS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(CinematicBarsS2CPacket.class, id++)
                .encoder(CinematicBarsS2CPacket::encode)
                .decoder(CinematicBarsS2CPacket::decode)
                .consumerMainThread(CinematicBarsS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(CinematicInputLockS2CPacket.class, id++)
                .encoder(CinematicInputLockS2CPacket::encode)
                .decoder(CinematicInputLockS2CPacket::decode)
                .consumerMainThread(CinematicInputLockS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(OverheadDialogueS2CPacket.class, id++)
                .encoder(OverheadDialogueS2CPacket::encode)
                .decoder(OverheadDialogueS2CPacket::decode)
                .consumerMainThread(OverheadDialogueS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(CinematicSubtitleS2CPacket.class, id++)
                .encoder(CinematicSubtitleS2CPacket::encode)
                .decoder(CinematicSubtitleS2CPacket::decode)
                .consumerMainThread(CinematicSubtitleS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(HideLeftArmS2CPacket.class, id++)
                .encoder(HideLeftArmS2CPacket::encode)
                .decoder(HideLeftArmS2CPacket::decode)
                .consumerMainThread(HideLeftArmS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(MobStateS2CPacket.class, id++)
                .encoder(MobStateS2CPacket::encode)
                .decoder(MobStateS2CPacket::decode)
                .consumerMainThread(MobStateS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(MobHundredBurstS2CPacket.class, id++)
                .encoder(MobHundredBurstS2CPacket::encode)
                .decoder(MobHundredBurstS2CPacket::decode)
                .consumerMainThread(MobHundredBurstS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(MobQuestionFxS2CPacket.class, id++)
                .encoder(MobQuestionFxS2CPacket::encode)
                .decoder(MobQuestionFxS2CPacket::decode)
                .consumerMainThread(MobQuestionFxS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(MobAudioCueS2CPacket.class, id++)
                .encoder(MobAudioCueS2CPacket::encode)
                .decoder(MobAudioCueS2CPacket::decode)
                .consumerMainThread(MobAudioCueS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(MobAbilityInputC2SPacket.class, id++)
                .encoder(MobAbilityInputC2SPacket::encode)
                .decoder(MobAbilityInputC2SPacket::decode)
                .consumerMainThread(MobAbilityInputC2SPacket::handle)
                .add();

        CHANNEL.messageBuilder(CycleKnifeAbilityC2SPacket.class, id++)
                .encoder(CycleKnifeAbilityC2SPacket::encode)
                .decoder(CycleKnifeAbilityC2SPacket::decode)
                .consumerMainThread(CycleKnifeAbilityC2SPacket::handle)
                .add();
    }

    public static void sendImpactFxToTracking(ServerLevel level, Vec3 pos,
                                              float strength, int shakeTicks, int flashTicks) {
        ImpactFXS2CPacket pkt = new ImpactFXS2CPacket(strength, shakeTicks, flashTicks);

        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(pos.x, pos.y, pos.z) <= (128.0 * 128.0)) {
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), pkt);
            }
        }
    }

    public static void sendImpactFlash(ServerPlayer player, float baseStrength, int flashTicks) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new ImpactFlashS2CPacket(baseStrength, flashTicks));
    }

    public static void sendHideLeftArm(ServerPlayer player, int ticks) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new HideLeftArmS2CPacket(ticks));
    }

    public static void sendCinematicInputLock(ServerPlayer player, int durationTicks) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new CinematicInputLockS2CPacket(durationTicks));
    }

    public static void sendCutscene(ServerPlayer player, String id, int durationTicks) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new CutsceneS2CPacket(id, durationTicks));
    }

    public static void sendCinematicBars(ServerPlayer player, int durationTicks) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new CinematicBarsS2CPacket(durationTicks));
    }

    public static void sendForceLook(ServerPlayer player, boolean enable, float yaw, float pitch) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new ForceLookS2CPacket(enable, yaw, pitch));
    }

    public static void sendCinematicSubtitle(ServerPlayer player, String text, int ticksPerChar, int durationTicks) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new CinematicSubtitleS2CPacket(text, ticksPerChar, durationTicks));
    }

    public static void sendMobState(ServerPlayer player, boolean mobActive, int percent, MobPowerMode mode, MobQualityPreset qualityPreset) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new MobStateS2CPacket(mobActive, percent, mode, qualityPreset));
    }

    public static void sendMobHundredBurst(ServerPlayer player, int durationTicks) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new MobHundredBurstS2CPacket(durationTicks));
    }

    public static void sendMobQuestionFx(ServerPlayer player, boolean active, int entryTicks) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new MobQuestionFxS2CPacket(active, entryTicks));
    }

    public static void sendMobAudioCue(ServerPlayer player, MobAudioCue cue, boolean active) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new MobAudioCueS2CPacket(cue, active));
    }
}