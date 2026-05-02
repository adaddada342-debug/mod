package com.example.examplemod.common.character;

import java.util.Locale;

public enum DeterminantCharacter {
    NONE("none", "None", false),
    CHARA("chara", "Chara", true),
    MOB("mob", "Mob", false);

    private final String id;
    private final String displayName;
    private final boolean enabled;

    DeterminantCharacter(String id, String displayName, boolean enabled) {
        this.id = id;
        this.displayName = displayName;
        this.enabled = enabled;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public static DeterminantCharacter byId(String id) {
        if (id == null || id.isBlank()) return NONE;
        String normalized = id.toLowerCase(Locale.ROOT);
        for (DeterminantCharacter character : values()) {
            if (character.id.equals(normalized)) return character;
        }
        return NONE;
    }
}
