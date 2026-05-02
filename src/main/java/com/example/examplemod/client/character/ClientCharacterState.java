package com.example.examplemod.client.character;

import com.example.examplemod.common.character.DeterminantCharacter;
import com.example.examplemod.network.CharacterStateS2CPacket;

public final class ClientCharacterState {

    private static DeterminantCharacter selected = DeterminantCharacter.NONE;
    private static boolean hasSelected = false;
    private static int love = 0;
    private static int xp = 0;
    private static int determination = 0;
    private static String lastDeterminationReason = "";
    private static int reasonTicks = 0;
    private static boolean deathRefusalUsed = false;
    private static int absoluteTicks = 0;
    private static int absoluteIntroTicks = 0;

    private ClientCharacterState() {}

    public static void update(CharacterStateS2CPacket packet) {
        selected = DeterminantCharacter.byId(packet.characterId());
        hasSelected = packet.hasSelected();
        love = Math.max(0, packet.love());
        xp = Math.max(0, packet.xp());
        determination = clamp(packet.determination());
        deathRefusalUsed = packet.deathRefusalUsed();

        int previousAbsolute = absoluteTicks;
        absoluteTicks = Math.max(0, packet.absoluteTicks());
        if (previousAbsolute <= 0 && absoluteTicks > 0) {
            absoluteIntroTicks = 44;
        }
    }

    public static void updateDetermination(int value, String reason) {
        determination = clamp(value);
        lastDeterminationReason = reason == null ? "" : reason;
        reasonTicks = lastDeterminationReason.isEmpty() ? 0 : 45;
    }

    public static void tick() {
        if (reasonTicks > 0) reasonTicks--;
        if (absoluteIntroTicks > 0) absoluteIntroTicks--;
        if (absoluteTicks > 0) absoluteTicks--;
    }

    public static boolean hasSelected() {
        return hasSelected;
    }

    public static DeterminantCharacter selected() {
        return selected;
    }

    public static boolean isChara() {
        return selected == DeterminantCharacter.CHARA;
    }

    public static int love() {
        return love;
    }

    public static int xp() {
        return xp;
    }

    public static int determination() {
        return determination;
    }

    public static String lastDeterminationReason() {
        return reasonTicks > 0 ? lastDeterminationReason : "";
    }

    public static boolean deathRefusalUsed() {
        return deathRefusalUsed;
    }

    public static int absoluteTicks() {
        return absoluteTicks;
    }

    public static int absoluteIntroTicks() {
        return absoluteIntroTicks;
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(100, value));
    }
}
