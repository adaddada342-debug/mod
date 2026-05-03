package com.example.examplemod.network;

import com.example.examplemod.Determinant;
import com.example.examplemod.mob.audio.MobAudioCue;
import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.fx.MobCinematicEvent;
import com.example.examplemod.mob.quality.MobQualityPreset;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public class ModNetworking {

    private static final String PROTOCOL = "2";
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

        CHANNEL.messageBuilder(MobCinematicEventS2CPacket.class, id++)
                .encoder(MobCinematicEventS2CPacket::encode)
                .decoder(MobCinematicEventS2CPacket::decode)
                .consumerMainThread(MobCinematicEventS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(CharacterSelectC2SPacket.class, id++)
                .encoder(CharacterSelectC2SPacket::encode)
                .decoder(CharacterSelectC2SPacket::decode)
                .consumerMainThread(CharacterSelectC2SPacket::handle)
                .add();

        CHANNEL.messageBuilder(CharacterStateS2CPacket.class, id++)
                .encoder(CharacterStateS2CPacket::encode)
                .decoder(CharacterStateS2CPacket::decode)
                .consumerMainThread(CharacterStateS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(CharaDeterminationS2CPacket.class, id++)
                .encoder(CharaDeterminationS2CPacket::encode)
                .decoder(CharaDeterminationS2CPacket::decode)
                .consumerMainThread(CharaDeterminationS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(CharaDialogueS2CPacket.class, id++)
                .encoder(CharaDialogueS2CPacket::encode)
                .decoder(CharaDialogueS2CPacket::decode)
                .consumerMainThread(CharaDialogueS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(CharaExplosionS2CPacket.class, id++)
                .encoder(CharaExplosionS2CPacket::encode)
                .decoder(CharaExplosionS2CPacket::decode)
                .consumerMainThread(CharaExplosionS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(DeathRefusalSequenceS2CPacket.class, id++)
                .encoder(DeathRefusalSequenceS2CPacket::encode)
                .decoder(DeathRefusalSequenceS2CPacket::decode)
                .consumerMainThread(DeathRefusalSequenceS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(CharaVoidLineFxS2CPacket.class, id++)
                .encoder(CharaVoidLineFxS2CPacket::encode)
                .decoder(CharaVoidLineFxS2CPacket::decode)
                .consumerMainThread(CharaVoidLineFxS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(CharaSpecialHellFxS2CPacket.class, id++)
                .encoder(CharaSpecialHellFxS2CPacket::encode)
                .decoder(CharaSpecialHellFxS2CPacket::decode)
                .consumerMainThread(CharaSpecialHellFxS2CPacket::handle)
                .add();

        CHANNEL.messageBuilder(CharaDevExplosionC2SPacket.class, id++)
                .encoder(CharaDevExplosionC2SPacket::encode)
                .decoder(CharaDevExplosionC2SPacket::decode)
                .consumerMainThread(CharaDevExplosionC2SPacket::handle)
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

    public static void sendMobCinematicEvent(ServerPlayer player, MobCinematicEvent event, float intensity) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new MobCinematicEventS2CPacket(event, intensity));
    }

    public static void sendCharacterState(ServerPlayer player, boolean openSelect) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new CharacterStateS2CPacket(player, openSelect));
    }

    public static void sendDeathRefusalSequence(ServerPlayer player, int durationTicks, long seed) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new DeathRefusalSequenceS2CPacket(durationTicks, seed));
    }

    public static void sendCharaDetermination(ServerPlayer player, int value, String reason) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new CharaDeterminationS2CPacket(value, reason));
    }

    public static void sendCharaVoidLineFxToTracking(ServerLevel level, Vec3 a, Vec3 b,
                                                     float width, int chargeTicks, int burstTicks, float power) {
        CharaVoidLineFxS2CPacket packet = new CharaVoidLineFxS2CPacket(
                a.x, a.y, a.z, b.x, b.y, b.z, width, chargeTicks, burstTicks, power, level.random.nextLong()
        );
        for (ServerPlayer player : level.players()) {
            Vec3 mid = a.add(b).scale(0.5D);
            if (player.distanceToSqr(mid) <= (160.0D * 160.0D)) {
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
            }
        }
    }

    public static void sendCharaSpecialHellFxToTracking(ServerLevel level, Vec3 center,
                                                        float radius, int durationTicks, int detonationTick) {
        CharaSpecialHellFxS2CPacket packet = new CharaSpecialHellFxS2CPacket(
                center.x, center.y, center.z, radius, durationTicks, detonationTick, level.random.nextLong()
        );
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(center) <= (192.0D * 192.0D)) {
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
            }
        }
    }
}
