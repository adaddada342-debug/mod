package com.example.examplemod.common.chara.presence;

import com.example.examplemod.common.character.PlayerCharacterState;
import com.example.examplemod.common.chara.CharaDialogueHandler;
import com.example.examplemod.common.chara.CharaDialogueTrigger;
import com.example.examplemod.common.combat.PlayerLVHandler;
import com.example.examplemod.network.CharaDialogueS2CPacket;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Per-player Arbiter + Gate + Selector + Timing pipeline.
 *
 * Flow:
 *   trySpeak -> enqueue signal (volatile per-player state)
 *     |-> sensor debounce
 *     |-> batch window (~6-10 ticks, set by signal arrival)
 *   tick   -> if window expired:
 *     |-> resolve highest scoring signal (or silence)
 *     |-> Gate: score vs LOVE-shifted threshold + silence weight S
 *     |-> Selector: novelty/starvation/anti-cluster/softmax-over-top-3 + fallback
 *     |-> Timing: reaction + reflection + jitter delay
 *     |-> queued delivery; preempted by higher-importance new signal
 */
public final class CharaPresenceArbiter {

    private static final int BATCH_WINDOW_TICKS = 8;
    private static final int GATE_THRESHOLD_BASE = 25;       // base score required to pass
    private static final int RARE_OVERRIDE_INV_PROB = 400;   // ~1/400 force-pass
    private static final int RARE_OVERRIDE_LOCK_TICKS = 1200;

    private static final int FX_GLOBAL_COOLDOWN_TICKS = 60;
    private static final int CATEGORY_BASE_COOLDOWN_TICKS = 400;

    private static final Random RNG = new Random();
    private static final Map<UUID, PlayerState> STATES = new HashMap<>();

    private CharaPresenceArbiter() {}

    /* ===== public API ===== */

    /**
     * Enqueue a non-forced signal. Story-class / forced flow goes through the
     * direct path in {@link CharaDialogueHandler} unchanged.
     */
    public static void enqueue(ServerPlayer player, CharaDialogueTrigger trigger) {
        if (player == null || trigger == null || !PlayerCharacterState.isChara(player)) return;
        CharaPresenceCategory cat = CharaPresenceCategory.of(trigger);
        if (cat == CharaPresenceCategory.STORY) {
            // STORY-class triggers must be delivered via the forced path, not arbitrated.
            CharaDialogueHandler.deliverDirect(player, trigger);
            return;
        }
        if (CharaPresenceMemory.isSuppressed(player, cat)) return;
        if (!CharaPresenceMemory.debouncePass(player, cat)) return;

        PlayerState state = stateFor(player);
        long now = player.level().getGameTime();

        if (now < state.globalCooldownUntil) return;
        if (now < state.rareOverrideLockUntil) return;

        Signal s = new Signal();
        s.trigger = trigger;
        s.category = cat;
        s.queuedAt = now;
        s.importance = CharaPresenceCategory.importanceOf(trigger);
        s.urgency = computeUrgency(player, trigger);
        state.pending.add(s);
        if (state.windowOpensAt == 0L) {
            state.windowOpensAt = now + BATCH_WINDOW_TICKS;
        }
    }

    public static void tick(ServerPlayer player) {
        if (player == null || !PlayerCharacterState.isChara(player)) return;
        PlayerState state = stateFor(player);
        long now = player.level().getGameTime();

        // 1) Deliver any queued line whose delay has elapsed.
        if (state.queued != null && now >= state.queued.deliverAt) {
            actuallyDeliver(player, state.queued);
            state.queued = null;
        }

        // 2) Resolve a closed batch window if any signals are waiting.
        if (state.windowOpensAt != 0L && now >= state.windowOpensAt) {
            resolveWindow(player, state, now);
            state.pending.clear();
            state.windowOpensAt = 0L;
        }
    }

    public static void onWorldUnload() {
        STATES.clear();
    }

    /* ===== resolution ===== */

    private static void resolveWindow(ServerPlayer player, PlayerState state, long now) {
        if (state.pending.isEmpty()) return;

        // STORY/Verdict suppression: highest importance >=80 wipes others (already routed
        // separately, but defend here for any combat boss kill that is queued).
        Signal best = null;
        float bestScore = -1f;
        for (Signal s : state.pending) {
            float score = scoreOf(player, s);
            if (score > bestScore || (best != null && Math.abs(score - bestScore) < 0.10f * bestScore
                    && tieBreakPrefers(player, s, best))) {
                best = s;
                bestScore = score;
            }
        }
        if (best == null) return;

        CharaLoveBand band = CharaLoveBand.of(loveOf(player));
        float silence = silenceWeight(player, best, band);
        float threshold = GATE_THRESHOLD_BASE * band.gateThresholdMult;

        boolean rareOverride = RNG.nextInt(RARE_OVERRIDE_INV_PROB) == 0;
        boolean pass = bestScore >= threshold && bestScore >= silence;

        if (!pass && rareOverride && bestScore > silence * 0.5f) {
            pass = true;
            state.rareOverrideLockUntil = now + RARE_OVERRIDE_LOCK_TICKS;
        }
        if (!pass) return;

        // Selector
        String line = CharaPresenceSelector.choose(player, best.trigger, best.category, band);
        if (line == null || line.isEmpty()) return;

        // Schedule delivery with jittered delay.
        int delay = computeDelay(best.category, band);
        Queued q = new Queued();
        q.line = line;
        q.trigger = best.trigger;
        q.category = best.category;
        q.deliverAt = now + delay;
        q.mode = pickMode(best, band);
        state.queued = q;
        state.globalCooldownUntil = now + FX_GLOBAL_COOLDOWN_TICKS + delay;
    }

    private static boolean tieBreakPrefers(ServerPlayer player, Signal candidate, Signal incumbent) {
        // Prefer signals tied to memory sites or rarer (long-unfired) categories.
        float a = CharaPresenceMemory.starvationBonus(player, candidate.category);
        float b = CharaPresenceMemory.starvationBonus(player, incumbent.category);
        return a > b;
    }

    /* ===== scoring ===== */

    private static float scoreOf(ServerPlayer p, Signal s) {
        float base = s.importance + s.urgency;
        float starvation = CharaPresenceMemory.starvationBonus(p, s.category);
        float jitter = 1.0f + (float) (RNG.nextGaussian() * 0.05);
        return base * starvation * Math.max(0.85f, Math.min(1.15f, jitter));
    }

    private static int computeUrgency(ServerPlayer p, CharaDialogueTrigger trigger) {
        switch (trigger) {
            case LOW_HEALTH:
                return 30;
            case BOSS_KILL:
                return 40;
            case DEATH_REFUSAL_AFTERMATH:
                return 30;
            case VILLAGER_KILL:
                return 20;
            case STYLE_HIGH:
                return 15;
            default:
                return 0;
        }
    }

    /* ===== silence weight S ===== */

    private static float silenceWeight(ServerPlayer p, Signal s, CharaLoveBand band) {
        // Base silence weight competes with the candidate score. Higher = less likely to speak.
        float base = GATE_THRESHOLD_BASE * 0.7f;
        base *= CharaPresenceMemory.silenceWeightMultiplier(p, s.category);
        // LOVE escalation: Absolute speaks even less.
        switch (band) {
            case DETACHED:  base *= 1.1f; break;
            case ABSOLUTE:  base *= 1.4f; break;
            default: break;
        }
        // Long unbroken silence lowers S to prevent permanent mute.
        long sinceSpeak = p.level().getGameTime() - CharaPresenceMemory.lastSpeakTick(p);
        if (sinceSpeak > 12000L) base *= 0.7f;
        if (sinceSpeak > 36000L) base *= 0.5f;
        return base;
    }

    /* ===== timing ===== */

    private static int computeDelay(CharaPresenceCategory cat, CharaLoveBand band) {
        int reactionMs;
        switch (cat) {
            case COMBAT_LIGHT:
            case ABILITY:
            case VITALS:
                reactionMs = 200 + RNG.nextInt(300);
                break;
            default:
                reactionMs = 350 + RNG.nextInt(400);
                break;
        }
        int reflectionMs = 0;
        switch (cat) {
            case AFTERMATH:
            case META:
                reflectionMs = 800 + RNG.nextInt(1400);
                break;
            case INTERACT:
            case TIME:
            case ENVIRONMENT:
                reflectionMs = 400 + RNG.nextInt(700);
                break;
            default:
                reflectionMs = 0;
        }
        reflectionMs = Math.max(0, reflectionMs - band.reflectionShrinkMs);
        int jitterMs = (int) (RNG.nextGaussian() * 150);
        int totalMs = Math.max(50, reactionMs + reflectionMs + jitterMs);
        return Math.max(1, totalMs / 50); // ~50ms per tick
    }

    /* ===== delivery ===== */

    private static int pickMode(Signal s, CharaLoveBand band) {
        // Verdict variant for high-importance + Absolute band.
        if (band == CharaLoveBand.ABSOLUTE && s.importance >= 40) {
            return CharaDialogueS2CPacket.MODE_VERDICT;
        }
        // Title-card retired except for STORY (which routes via deliverDirect).
        return CharaDialogueS2CPacket.MODE_AMBIENT;
    }

    private static void actuallyDeliver(ServerPlayer player, Queued q) {
        // Pre-flight: any new higher-importance signal dropped during delay
        // would have replaced state.queued; we re-check global cooldown only.
        long now = player.level().getGameTime();
        if (now < CharaPresenceMemory.lastSpeakTick(player) + 5L) return; // de-dupe

        int duration = Math.max(50, q.line.length() + 35);
        if (q.mode == CharaDialogueS2CPacket.MODE_VERDICT) duration += 20;
        ModNetworking.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new CharaDialogueS2CPacket(q.line, 1, duration, q.mode));

        CharaPresenceMemory.markSpoken(player, q.category, q.line);
        CharaPresenceMemory.applySuppressionFor(player, q.category);
        // High-importance speech opens charged silence afterwards.
        CharaPresenceCategory.Config cfg = CharaPresenceCategory.config(q.category);
        if (cfg != null && cfg.importance >= 50) {
            CharaPresenceMemory.openChargedSilence(player);
        }
        // per-category cooldown
        PlayerState s = stateFor(player);
        s.globalCooldownUntil = Math.max(s.globalCooldownUntil, now + FX_GLOBAL_COOLDOWN_TICKS);
        s.categoryCooldownUntil.put(q.category, now + CATEGORY_BASE_COOLDOWN_TICKS);
    }

    /* ===== sensors / outside hooks ===== */

    public static void noteHighImpactEvent(ServerPlayer p, int ticks) {
        if (p == null || !PlayerCharacterState.isChara(p)) return;
        CharaPresenceMemory.noteHighImpact(p, ticks);
    }

    public static void noteMovementActive(ServerPlayer p) {
        if (p == null || !PlayerCharacterState.isChara(p)) return;
        CharaPresenceMemory.clearIdle(p);
    }

    public static void noteIdle(ServerPlayer p) {
        if (p == null || !PlayerCharacterState.isChara(p)) return;
        CharaPresenceMemory.noteIdleStartIfNeeded(p);
    }

    /* ===== state ===== */

    private static int loveOf(ServerPlayer p) {
        try { return PlayerLVHandler.getLV(p); } catch (Throwable t) { return 1; }
    }

    private static PlayerState stateFor(ServerPlayer p) {
        return STATES.computeIfAbsent(p.getUUID(), id -> new PlayerState());
    }

    private static final class Signal {
        CharaDialogueTrigger trigger;
        CharaPresenceCategory category;
        long queuedAt;
        int importance;
        int urgency;
    }

    private static final class Queued {
        String line;
        CharaDialogueTrigger trigger;
        CharaPresenceCategory category;
        long deliverAt;
        int mode;
    }

    private static final class PlayerState {
        final List<Signal> pending = new ArrayList<>();
        final Map<CharaPresenceCategory, Long> categoryCooldownUntil = new HashMap<>();
        long windowOpensAt = 0L;
        long globalCooldownUntil = 0L;
        long rareOverrideLockUntil = 0L;
        Queued queued = null;
    }
}
