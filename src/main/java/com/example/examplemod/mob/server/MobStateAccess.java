package com.example.examplemod.mob.server;

import com.example.examplemod.Determinant;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobCapabilities;
import com.example.examplemod.mob.server.audio.MobAudioSyncController;
import com.example.examplemod.mob.server.transform.MobTransformationController;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.Optional;

public final class MobStateAccess {

    private MobStateAccess() {}

    public static Optional<IMobPlayerData> get(Player player) {
        return player.getCapability(MobCapabilities.MOB_PLAYER_DATA).resolve();
    }

    public static void copyPersistent(Player from, Player to) {
        get(from).ifPresent(source ->
                get(to).ifPresent(target -> target.copyPersistentFrom(source))
        );
    }

    public static void sync(ServerPlayer player) {
        get(player).ifPresent(data -> {
            data.clearDirty();
            ModNetworking.sendMobState(player, data.isMobActive(), data.getPercent(), data.getMode(), data.getQualityPreset());
            Determinant.LOGGER.debug(
                    "Synced Mob state to {}: active={}, percent={}, mode={}, quality={}",
                    player.getScoreboardName(),
                    data.isMobActive(),
                    data.getPercent(),
                    data.getMode().getSerializedName(),
                    data.getQualityPreset().getSerializedName()
            );
        });
    }

    public static void syncFull(ServerPlayer player) {
        sync(player);
        get(player).ifPresent(data -> {
            MobTransformationController.syncPlayerState(player, data);
            MobAudioSyncController.syncPlayerState(player, data);
        });
    }
}