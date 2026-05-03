package com.example.examplemod.client;

import com.example.examplemod.client.character.ClientCharacterState;
import com.example.examplemod.client.dialogue.CharaDialogueOverlay;
import com.example.examplemod.client.fx.ClientCharaExplosionVfx;
import com.example.examplemod.client.fx.ClientCharaCinematicVfx;
import com.example.examplemod.client.fx.ClientCharaVoidLineFx;
import com.example.examplemod.client.gui.CharacterSelectScreen;
import com.example.examplemod.client.gui.FakeDeathRefusalScreen;
import com.example.examplemod.network.CharacterStateS2CPacket;
import com.example.examplemod.network.CharaDeterminationS2CPacket;
import com.example.examplemod.network.CharaDialogueS2CPacket;
import com.example.examplemod.network.CharaExplosionS2CPacket;
import com.example.examplemod.network.CharaSpecialHellFxS2CPacket;
import com.example.examplemod.network.CharaVoidLineFxS2CPacket;
import com.example.examplemod.network.DeathRefusalSequenceS2CPacket;
import net.minecraft.client.Minecraft;

public final class ClientCharaPacketHandlers {

    private ClientCharaPacketHandlers() {}

    public static void handleCharacterState(CharacterStateS2CPacket packet) {
        ClientCharacterState.update(packet);
        Minecraft minecraft = Minecraft.getInstance();
        if (packet.openSelect() && minecraft.player != null && minecraft.level != null
                && !(minecraft.screen instanceof CharacterSelectScreen)) {
            minecraft.setScreen(new CharacterSelectScreen());
        }
    }

    public static void handleDetermination(CharaDeterminationS2CPacket packet) {
        ClientCharacterState.updateDetermination(packet.value(), packet.reason());
    }

    public static void handleDialogue(CharaDialogueS2CPacket packet) {
        CharaDialogueOverlay.show(packet.text(), packet.ticksPerChar(), packet.durationTicks(), packet.mode());
    }

    public static void handleExplosion(CharaExplosionS2CPacket packet) {
        ClientCharaExplosionVfx.trigger(packet);
    }

    public static void handleDeathRefusalSequence(DeathRefusalSequenceS2CPacket packet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.level != null) {
            minecraft.setScreen(new FakeDeathRefusalScreen(packet.durationTicks(), packet.seed()));
        }
    }

    public static void handleVoidLine(CharaVoidLineFxS2CPacket packet) {
        ClientCharaVoidLineFx.trigger(packet);
    }

    public static void handleSpecialHell(CharaSpecialHellFxS2CPacket packet) {
        ClientCharaCinematicVfx.playSpecialHellField(
                new net.minecraft.world.phys.Vec3(packet.x(), packet.y(), packet.z()),
                packet.radius(), packet.durationTicks(), packet.detonationTick(), packet.seed()
        );
    }
}
