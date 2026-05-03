package com.example.examplemod.common.chara.presence;

import com.example.examplemod.common.chara.CharaDialogueTrigger;

import java.util.EnumMap;
import java.util.Map;

/**
 * Maps the existing flat trigger enum into broad presence categories with
 * static importance / debounce / cooldown configuration. Used by the Arbiter
 * and Gate to compute scores and suppression scopes.
 */
public enum CharaPresenceCategory {
    STORY,
    COMBAT_LIGHT,
    ABILITY,
    INTERACT,
    WORLD,
    AFTERMATH,
    VITALS,
    TIME,
    ENVIRONMENT,
    META,
    DEV;

    public static final class Config {
        public final int importance;
        public final int sensorDebounceTicks;
        public final int suppressionFromHighImpactTicks;

        Config(int importance, int sensorDebounceTicks, int suppressionFromHighImpactTicks) {
            this.importance = importance;
            this.sensorDebounceTicks = sensorDebounceTicks;
            this.suppressionFromHighImpactTicks = suppressionFromHighImpactTicks;
        }
    }

    private static final EnumMap<CharaPresenceCategory, Config> CONFIGS = new EnumMap<>(CharaPresenceCategory.class);
    private static final Map<CharaDialogueTrigger, CharaPresenceCategory> TRIGGER_MAP =
            new EnumMap<>(CharaDialogueTrigger.class);
    private static final EnumMap<CharaDialogueTrigger, Integer> TRIGGER_IMPORTANCE_OVERRIDE =
            new EnumMap<>(CharaDialogueTrigger.class);

    static {
        // importance, debounce, suppression-on-impact
        CONFIGS.put(STORY,        new Config(100, 0,   0));
        CONFIGS.put(COMBAT_LIGHT, new Config(40,  20,  0));
        CONFIGS.put(ABILITY,      new Config(30,  20,  0));
        CONFIGS.put(INTERACT,     new Config(15,  40,  600));
        CONFIGS.put(WORLD,        new Config(10,  60,  600));
        CONFIGS.put(AFTERMATH,    new Config(50,  100, 0));
        CONFIGS.put(VITALS,       new Config(70,  60,  0));
        CONFIGS.put(TIME,         new Config(8,   200, 600));
        CONFIGS.put(ENVIRONMENT,  new Config(8,   200, 600));
        CONFIGS.put(META,         new Config(45,  400, 0));
        CONFIGS.put(DEV,          new Config(20,  20,  0));

        // STORY-class triggers
        TRIGGER_MAP.put(CharaDialogueTrigger.SELECT_INTRO, STORY);
        TRIGGER_MAP.put(CharaDialogueTrigger.DEATH_REFUSAL_START, STORY);
        TRIGGER_MAP.put(CharaDialogueTrigger.DEATH_REFUSAL_RISE, STORY);
        TRIGGER_MAP.put(CharaDialogueTrigger.DEATH_REFUSAL_BOOM, STORY);
        TRIGGER_MAP.put(CharaDialogueTrigger.DEATH_REFUSAL_AFTERMATH, STORY);
        TRIGGER_MAP.put(CharaDialogueTrigger.SPECIAL_HELL_START, STORY);
        TRIGGER_MAP.put(CharaDialogueTrigger.SPECIAL_HELL_ERUPT, STORY);
        TRIGGER_MAP.put(CharaDialogueTrigger.BOSS_KILL, STORY);

        // Combat-light
        TRIGGER_MAP.put(CharaDialogueTrigger.COMBAT_HIT, COMBAT_LIGHT);
        TRIGGER_MAP.put(CharaDialogueTrigger.COMBAT_MISS, COMBAT_LIGHT);
        TRIGGER_MAP.put(CharaDialogueTrigger.KILL, COMBAT_LIGHT);
        TRIGGER_MAP.put(CharaDialogueTrigger.PASSIVE_KILL, COMBAT_LIGHT);
        TRIGGER_MAP.put(CharaDialogueTrigger.VILLAGER_KILL, COMBAT_LIGHT);
        TRIGGER_IMPORTANCE_OVERRIDE.put(CharaDialogueTrigger.VILLAGER_KILL, 55);
        TRIGGER_IMPORTANCE_OVERRIDE.put(CharaDialogueTrigger.COMBAT_MISS, 12);

        // Ability
        TRIGGER_MAP.put(CharaDialogueTrigger.ABILITY_SELECT, ABILITY);
        TRIGGER_MAP.put(CharaDialogueTrigger.ERASURE_STEP, ABILITY);
        TRIGGER_MAP.put(CharaDialogueTrigger.SOUL_REAVER, ABILITY);
        TRIGGER_MAP.put(CharaDialogueTrigger.SOUL_REAVER_FAIL, ABILITY);
        TRIGGER_MAP.put(CharaDialogueTrigger.VOID_LINE_CAST, ABILITY);
        TRIGGER_MAP.put(CharaDialogueTrigger.VOID_LINE_DETONATE, ABILITY);

        // Interact
        TRIGGER_MAP.put(CharaDialogueTrigger.REAL_KNIFE_HELD, INTERACT);
        TRIGGER_MAP.put(CharaDialogueTrigger.REAL_KNIFE_STOWED, INTERACT);

        // Vitals
        TRIGGER_MAP.put(CharaDialogueTrigger.LOW_HEALTH, VITALS);
        TRIGGER_MAP.put(CharaDialogueTrigger.STYLE_HIGH, VITALS);
        TRIGGER_MAP.put(CharaDialogueTrigger.LV_GAIN, VITALS);
        TRIGGER_IMPORTANCE_OVERRIDE.put(CharaDialogueTrigger.LV_GAIN, 60);

        // Time / environment
        TRIGGER_MAP.put(CharaDialogueTrigger.IDLE, TIME);
        TRIGGER_MAP.put(CharaDialogueTrigger.WEATHER, ENVIRONMENT);
        TRIGGER_MAP.put(CharaDialogueTrigger.NIGHT, ENVIRONMENT);
        TRIGGER_MAP.put(CharaDialogueTrigger.DIMENSION_CHANGE, ENVIRONMENT);
        TRIGGER_IMPORTANCE_OVERRIDE.put(CharaDialogueTrigger.DIMENSION_CHANGE, 25);

        // Meta
        TRIGGER_MAP.put(CharaDialogueTrigger.RARE_META, META);

        // Dev
        TRIGGER_MAP.put(CharaDialogueTrigger.DEV_DEBUG, DEV);
    }

    public static CharaPresenceCategory of(CharaDialogueTrigger trigger) {
        CharaPresenceCategory c = TRIGGER_MAP.get(trigger);
        return c != null ? c : TIME;
    }

    public static Config config(CharaPresenceCategory category) {
        return CONFIGS.get(category);
    }

    public static int importanceOf(CharaDialogueTrigger trigger) {
        Integer override = TRIGGER_IMPORTANCE_OVERRIDE.get(trigger);
        if (override != null) return override;
        return CONFIGS.get(of(trigger)).importance;
    }

    /**
     * STORY-class triggers always bypass the normal arbitration and run
     * through the existing direct/forced path. The existing handler already
     * flags refusal/cinematic triggers as forced; we mirror the classification
     * here for clarity.
     */
    public static boolean isStoryClass(CharaDialogueTrigger trigger) {
        return of(trigger) == STORY;
    }
}
