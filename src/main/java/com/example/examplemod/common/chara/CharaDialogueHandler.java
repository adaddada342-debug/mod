package com.example.examplemod.common.chara;

import com.example.examplemod.common.character.PlayerCharacterState;
import com.example.examplemod.common.chara.presence.CharaPresenceArbiter;
import com.example.examplemod.common.chara.presence.CharaPresenceCategory;
import com.example.examplemod.network.CharaDialogueS2CPacket;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;

public final class CharaDialogueHandler {

    private static final String TAG_GLOBAL_UNTIL = "det_chara_dialogue_global_until";
    private static final String TAG_RECENT = "det_chara_dialogue_recent";
    private static final int GLOBAL_COOLDOWN_TICKS = 80;
    private static final int TRIGGER_COOLDOWN_TICKS = 400;
    private static final int RECENT_LIMIT = 12;

    private static final EnumMap<CharaDialogueTrigger, List<String>> LINES = new EnumMap<>(CharaDialogueTrigger.class);

    static {
        add(CharaDialogueTrigger.SELECT_INTRO,
                "There. A proper answer.",
                "The knife remembers the hand.",
                "You chose the quiet door.",
                "Good. We can begin cleanly.",
                "A name is not a costume.",
                "Keep your hands steady.",
                "I will count what matters.",
                "Do not waste the body.",
                "The world heard you.",
                "Now it will measure you.",
                "This path does not forgive hesitation.",
                "Everything after this is evidence.");
        add(CharaDialogueTrigger.REAL_KNIFE_HELD,
                "Hold it level.",
                "That edge is not decoration.",
                "Precision first. Violence second.",
                "The blade is listening.",
                "Do not point it unless you mean it.",
                "A clean line solves many arguments.",
                "Your grip is improving.",
                "The metal is calm.",
                "It wants certainty.",
                "Try not to tremble.");
        add(CharaDialogueTrigger.REAL_KNIFE_STOWED,
                "Away, for now.",
                "Mercy by distance is still distance.",
                "The edge can wait.",
                "Nothing is undone by hiding it.",
                "A sheathed knife still counts.",
                "The room relaxes. Briefly.",
                "Interesting restraint.",
                "We will see how long that lasts.",
                "You put it away. You did not refuse it.",
                "The choice remains warm.");
        add(CharaDialogueTrigger.COMBAT_HIT,
                "Clean.",
                "Again.",
                "That one landed.",
                "Less noise. More result.",
                "Good angle.",
                "The body understood.",
                "Your timing sharpened.",
                "A correct incision.",
                "Small mistakes bleed enough.",
                "Continue the proof.",
                "Pressure applied.",
                "They noticed.");
        add(CharaDialogueTrigger.COMBAT_MISS,
                "You missed.",
                "The air is unharmed.",
                "Do not perform. Execute.",
                "Your hand arrived late.",
                "Correct that.",
                "The target moved. You did not adapt.",
                "A warning, not a failure. Yet.",
                "Try with intent.",
                "That swing had no conclusion.",
                "Waste is ugly.");
        add(CharaDialogueTrigger.KILL,
                "Recorded.",
                "One less variable.",
                "The count advances.",
                "A short argument.",
                "They ended where they stood.",
                "The room is simpler now.",
                "Evidence collected.",
                "No need to look back.",
                "Their resistance was temporary.",
                "The number matters.",
                "You are learning economy.",
                "That was decisive.",
                "The silence after is useful.",
                "Another answer removed.");
        add(CharaDialogueTrigger.PASSIVE_KILL,
                "It did not fight.",
                "That was still a choice.",
                "Harmless is not the same as irrelevant.",
                "Soft things leave marks too.",
                "You saw it. You proceeded.",
                "Do not pretend it was accidental.",
                "A quiet entry in the ledger.",
                "Even small lives weigh something.",
                "The world adjusts for that.",
                "A passive thing can still teach you.");
        add(CharaDialogueTrigger.VILLAGER_KILL,
                "Witnesses become records.",
                "Trade concluded.",
                "Their doors will remember that sound.",
                "Civilization is fragile on purpose.",
                "No receipt required.",
                "A village is only a pattern.",
                "You interrupted the pattern.",
                "They were counting emeralds. I counted faster.",
                "The bells will not help.",
                "Social animals panic beautifully.");
        add(CharaDialogueTrigger.BOSS_KILL,
                "Large things fall loudly.",
                "A title did not save it.",
                "Authority is just health with music.",
                "The bigger the body, the clearer the proof.",
                "That one believed the room belonged to it.",
                "Now it belongs to the count.",
                "Power is temporary unless recorded.",
                "A useful collapse.",
                "Even monuments can be opened.",
                "Do not confuse size with permanence.");
        add(CharaDialogueTrigger.LV_GAIN,
                "LOVE increased.",
                "The number accepted you.",
                "A cleaner shape.",
                "You are easier to define now.",
                "That much distance changes a person.",
                "The scale moved.",
                "No ceremony. Only measurement.",
                "You became more efficient.",
                "The world filed the correction.",
                "Your outline is sharper.",
                "A higher number. A lower hesitation.",
                "Progress is rarely kind.");
        add(CharaDialogueTrigger.STYLE_HIGH,
                "Determination is near overflow.",
                "The red line is awake.",
                "Your intent is hardening.",
                "Almost complete.",
                "The body is keeping pace.",
                "This is the useful kind of focus.",
                "The meter is not decoration.",
                "Hold the pressure.",
                "Do not break rhythm.",
                "Make the next movement final.");
        add(CharaDialogueTrigger.ABILITY_SELECT,
                "Choose the method.",
                "A tool for every refusal.",
                "Selection is intent.",
                "Do not cycle to admire them.",
                "Pick the answer.",
                "The menu is only a knife with labels.",
                "That option has a cost.",
                "Use the correct violence.",
                "You know what each name means.",
                "The next motion is already waiting.");
        add(CharaDialogueTrigger.ERASURE_STEP,
                "Step through the doubt.",
                "Erase the distance.",
                "Fast. Exact. Quiet.",
                "You moved where the world forgot to stop you.",
                "Good. They saw the afterimage too late.",
                "No flourish. Just arrival.",
                "A line between two decisions.",
                "The gap was temporary.",
                "Speed is mercy only when it ends quickly.",
                "Again, before they understand.");
        add(CharaDialogueTrigger.SOUL_REAVER,
                "Hold them still.",
                "There. The thread catches.",
                "Pull the center, not the skin.",
                "A soul is just a handle with consequences.",
                "Do not let go early.",
                "Their weight belongs to you for a moment.",
                "The line is clean.",
                "A small extraction.",
                "They are learning helplessness.",
                "Finish before sympathy invents itself.");
        add(CharaDialogueTrigger.SOUL_REAVER_FAIL,
                "Too far.",
                "No thread. No result.",
                "Reach with the blade, not hope.",
                "The target denied your angle.",
                "Close the distance.",
                "You cannot pull what you did not catch.",
                "That was empty intent.",
                "Try again with geometry.",
                "The hand was ready. The range was not.",
                "I dislike wasted focus.");
        add(CharaDialogueTrigger.VOID_LINE_CAST,
                "Draw the sentence.",
                "The line is not finished yet.",
                "Let it arm.",
                "Space has a weak seam here.",
                "A cut can wait before it opens.",
                "Stand clear of your own correction.",
                "The world is reading the mark.",
                "This one needs patience.",
                "A delayed answer is still an answer.",
                "They have time to understand. Briefly.");
        add(CharaDialogueTrigger.VOID_LINE_DETONATE,
                "Now.",
                "The line resolved.",
                "Space opened exactly where told.",
                "Delayed pain is still punctual.",
                "The seam kept its promise.",
                "A clean detonation.",
                "They stood on the proof.",
                "Correction along the axis.",
                "The cut became a verdict.",
                "That is how distance dies.");
        add(CharaDialogueTrigger.SPECIAL_HELL_START,
                "Begin the enclosure.",
                "Draw the circle. Remove the exits.",
                "This room is smaller than they think.",
                "Keep them inside the answer.",
                "Pressure first.",
                "Let the shape teach fear.",
                "A private correction.",
                "The circle has teeth.",
                "They will look for walls.",
                "There are none. Only intent.");
        add(CharaDialogueTrigger.SPECIAL_HELL_ERUPT,
                "Up.",
                "The circle closes.",
                "Pressure released.",
                "A vertical conclusion.",
                "The floor has spoken.",
                "Do not blink at your own work.",
                "That was the center opening.",
                "Everything inside became evidence.",
                "A contained disaster.",
                "Good. The radius obeyed.");
        add(CharaDialogueTrigger.DEATH_REFUSAL_START,
                "No.",
                "That result is rejected.",
                "Death made an assumption.",
                "Incorrect.",
                "The verdict arrived early.",
                "I will not sign that.",
                "A fatal event can be amended.",
                "Stay still.",
                "The world overreached.",
                "We correct it now.",
                "Do not move. Do not beg.",
                "I am taking the sentence back.");
        add(CharaDialogueTrigger.DEATH_REFUSAL_RISE,
                "Everything returns to the point.",
                "Watch the world inhale.",
                "The pressure is honest.",
                "Hold the center.",
                "Reality is compressing nicely.",
                "A mistake this large needs ceremony.",
                "They will feel the correction soon.",
                "You were not permitted to end.",
                "The balance is being rewritten.",
                "The next second belongs to us.");
        add(CharaDialogueTrigger.DEATH_REFUSAL_BOOM,
                "Corrected.",
                "The refusal stands.",
                "Let the punishment propagate.",
                "The world heard the denial.",
                "Return the damage with interest.",
                "A dead end has been removed.",
                "Now they understand consequence.",
                "This is the shape of no.",
                "The sentence has changed.",
                "Rise.");
        add(CharaDialogueTrigger.DEATH_REFUSAL_AFTERMATH,
                "The window closes.",
                "Override does not mean endless.",
                "Remember how it felt.",
                "The body returns to arithmetic.",
                "You borrowed a god's posture.",
                "The correction is complete.",
                "Do not waste the exhaustion.",
                "Aftermath is still data.",
                "You survived a rejected ending.",
                "Next time, make them fear the premise.");
        add(CharaDialogueTrigger.DIMENSION_CHANGE,
                "A different room. Same count.",
                "The sky changed. The ledger did not.",
                "Coordinates are temporary.",
                "This place has its own weak points.",
                "New rules. Old edge.",
                "Do not let the scenery distract you.",
                "Another layer of the world.",
                "It will break like the first.",
                "The boundary accepted us.",
                "Proceed.");
        add(CharaDialogueTrigger.WEATHER,
                "Rain makes the red easier to see.",
                "Thunder is only noise.",
                "The weather is trying to feel important.",
                "Wet ground carries panic well.",
                "Clouds gather for witnesses.",
                "Let it fall.",
                "Storms understand pressure.",
                "The sky is unsettled too.",
                "Good. The world can shiver.",
                "Weather does not change the math.");
        add(CharaDialogueTrigger.NIGHT,
                "Night simplifies silhouettes.",
                "Fewer witnesses. Clearer sounds.",
                "Darkness is cooperative.",
                "The hostile things are awake.",
                "Good. Let them come closer.",
                "The moon is a cold lamp.",
                "At night, hesitation is louder.",
                "The shadows make useful margins.",
                "The world lowers its voice.",
                "Work cleanly.");
        add(CharaDialogueTrigger.IDLE,
                "You are waiting.",
                "Indecision has a texture.",
                "The blade is patient. I am less so.",
                "Movement would be more informative.",
                "There are still variables nearby.",
                "Do not confuse quiet with peace.",
                "Your pulse is counting for me.",
                "A pause is acceptable. A retreat is not.",
                "The world keeps offering targets.",
                "Stillness can sharpen. Or rot.",
                "Choose which.",
                "I can hear the delay.");
        add(CharaDialogueTrigger.LOW_HEALTH,
                "Careful.",
                "The body is making poor arguments.",
                "Pain is information. Use it.",
                "Do not collapse before the result.",
                "You are close to an ugly edge.",
                "Stand anyway.",
                "Bleeding is not permission to fail.",
                "Correct your position.",
                "Survival is a discipline.",
                "Do not make me repeat myself.");
        add(CharaDialogueTrigger.RARE_META,
                "Some choices leave fingerprints outside the world.",
                "I notice repetition.",
                "You came back to the same shape.",
                "The pattern thinks it is hidden.",
                "Even resets have a smell.",
                "A system is just another body.",
                "Nothing here is as private as it feels.",
                "The quiet parts are watching too.",
                "You test limits because you expect them.",
                "Good. Limits disappoint.");
        add(CharaDialogueTrigger.DEV_DEBUG,
                "A controlled disaster.",
                "Test the shape. Respect the radius.",
                "The explosion is only rehearsal.",
                "Observe the correction.",
                "No casualties required. This time.",
                "Geometry first. Damage later.",
                "A useful prototype of denial.",
                "The flash should arrive before fear.");
    }

    private CharaDialogueHandler() {}

    public static void trySpeak(ServerPlayer player, CharaDialogueTrigger trigger) {
        trySpeak(player, trigger, false);
    }

    public static void trySpeak(ServerPlayer player, CharaDialogueTrigger trigger, boolean force) {
        if (player == null || trigger == null || !PlayerCharacterState.isChara(player)) return;
        if (force || CharaPresenceCategory.isStoryClass(trigger)) {
            deliverDirect(player, trigger);
            return;
        }
        CharaPresenceArbiter.enqueue(player, trigger);
    }

    /**
     * Bypass-the-arbiter delivery path used by STORY-class / cinematic /
     * forced triggers. Keeps the original cooldown + recent ring behavior so
     * legacy callers (refusal sequence, intro) behave exactly as before.
     */
    public static void deliverDirect(ServerPlayer player, CharaDialogueTrigger trigger) {
        if (player == null || trigger == null || !PlayerCharacterState.isChara(player)) return;
        CompoundTag data = player.getPersistentData();
        long now = player.level().getGameTime();

        String seenKey = seenKey(trigger);
        if (isOneShot(trigger) && data.getBoolean(seenKey)) return;

        String line = chooseLine(player, trigger);
        if (line == null || line.isEmpty()) return;

        data.putLong(TAG_GLOBAL_UNTIL, now + GLOBAL_COOLDOWN_TICKS);
        data.putLong(cooldownKey(trigger), now + triggerCooldown(trigger));
        if (isOneShot(trigger)) data.putBoolean(seenKey, true);
        remember(data, line);

        int mode = modeFor(trigger);
        int duration = durationFor(line, mode);
        ModNetworking.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new CharaDialogueS2CPacket(line, 1, duration, mode));
    }

    /** Read-only accessor for the presence selector. */
    public static java.util.List<String> poolFor(CharaDialogueTrigger trigger) {
        return LINES.get(trigger);
    }

    public static void speakCutscene(ServerPlayer player, CharaDialogueTrigger trigger, String fallback, int durationTicks) {
        if (player == null || !PlayerCharacterState.isChara(player)) return;
        String line = chooseLine(player, trigger);
        if (line == null || line.isEmpty()) line = fallback;
        if (line == null || line.isEmpty()) return;
        remember(player.getPersistentData(), line);
        ModNetworking.sendCinematicSubtitle(player, line, 1, Math.max(20, durationTicks));
    }

    public static int totalLineCount() {
        int count = 0;
        for (List<String> lines : LINES.values()) count += lines.size();
        return count;
    }

    private static String chooseLine(ServerPlayer player, CharaDialogueTrigger trigger) {
        List<String> lines = LINES.get(trigger);
        if (lines == null || lines.isEmpty()) return null;
        CompoundTag data = player.getPersistentData();
        List<String> candidates = new ArrayList<>(lines.size());
        String recent = data.getString(TAG_RECENT);
        for (String line : lines) {
            if (!recent.contains(hash(line))) candidates.add(line);
        }
        if (candidates.isEmpty()) candidates.addAll(lines);
        int index = player.getRandom().nextInt(candidates.size());
        return candidates.get(index);
    }

    private static int modeFor(CharaDialogueTrigger trigger) {
        return switch (trigger) {
            case DEATH_REFUSAL_START, DEATH_REFUSAL_RISE, DEATH_REFUSAL_BOOM, SPECIAL_HELL_ERUPT ->
                    CharaDialogueS2CPacket.MODE_TITLE_CARD;
            case ABILITY_SELECT, COMBAT_MISS, SOUL_REAVER_FAIL ->
                    CharaDialogueS2CPacket.MODE_ACTIONBAR;
            default -> CharaDialogueS2CPacket.MODE_SUBTITLE_BOX;
        };
    }

    private static int durationFor(String line, int mode) {
        int base = Math.max(50, line.length() + 35);
        if (mode == CharaDialogueS2CPacket.MODE_TITLE_CARD) return Math.max(70, base + 20);
        if (mode == CharaDialogueS2CPacket.MODE_ACTIONBAR) return Math.max(35, base - 20);
        return base;
    }

    private static int triggerCooldown(CharaDialogueTrigger trigger) {
        return switch (trigger) {
            case LOW_HEALTH -> 220;
            case COMBAT_HIT -> 160;
            case KILL -> 120;
            case IDLE -> 700;
            case DEATH_REFUSAL_START, DEATH_REFUSAL_RISE, DEATH_REFUSAL_BOOM -> 0;
            default -> TRIGGER_COOLDOWN_TICKS;
        };
    }

    private static boolean isOneShot(CharaDialogueTrigger trigger) {
        return trigger == CharaDialogueTrigger.SELECT_INTRO;
    }

    private static String cooldownKey(CharaDialogueTrigger trigger) {
        return "det_chara_dialogue_cd_" + trigger.name().toLowerCase(Locale.ROOT);
    }

    private static String seenKey(CharaDialogueTrigger trigger) {
        return "det_chara_dialogue_seen_" + trigger.name().toLowerCase(Locale.ROOT);
    }

    private static void remember(CompoundTag data, String line) {
        String[] parts = data.getString(TAG_RECENT).split(",");
        List<String> hashes = new ArrayList<>();
        for (String part : parts) {
            if (!part.isBlank()) hashes.add(part);
        }
        hashes.add(hash(line));
        while (hashes.size() > RECENT_LIMIT) hashes.remove(0);
        data.putString(TAG_RECENT, String.join(",", hashes));
    }

    private static String hash(String line) {
        return Integer.toHexString(line.hashCode());
    }

    private static void add(CharaDialogueTrigger trigger, String... lines) {
        List<String> list = LINES.computeIfAbsent(trigger, ignored -> new ArrayList<>());
        for (String line : lines) {
            if (line != null && !line.isBlank()) list.add(line);
        }
    }
}
