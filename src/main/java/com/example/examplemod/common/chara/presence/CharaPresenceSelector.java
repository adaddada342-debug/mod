package com.example.examplemod.common.chara.presence;

import com.example.examplemod.common.chara.CharaDialogueHandler;
import com.example.examplemod.common.chara.CharaDialogueTrigger;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Picks a line for a given trigger using novelty, starvation, anti-cluster
 * and softmax-over-top-3 logic. Lines themselves still come from
 * {@link CharaDialogueHandler#poolFor}; this class only filters and weights.
 *
 * Fallback chain: trigger pool -> any sibling trigger in same category -> silence.
 */
public final class CharaPresenceSelector {

    private static final Random RNG = new Random();

    /** Anti-cluster history of recent (subtype, hash) pairs across the session. */
    private static final int CLUSTER_HISTORY = 5;

    private CharaPresenceSelector() {}

    public static String choose(ServerPlayer player, CharaDialogueTrigger trigger,
                                CharaPresenceCategory category, CharaLoveBand band) {
        List<String> base = CharaDialogueHandler.poolFor(trigger);
        if (base == null || base.isEmpty()) {
            base = fallbackToCategoryPool(trigger, category);
            if (base == null || base.isEmpty()) return null;
        }

        // Apply LOVE band max-words filter (best-effort; pools are not band-tagged yet).
        List<Scored> scored = new ArrayList<>(base.size());
        String recentHashes = CharaPresenceMemory.recentCategoriesCsv(player);
        String recentLineHashes = CharaPresenceMemory.recentLineHashesCsv(player);

        for (String line : base) {
            if (line == null || line.isBlank()) continue;
            int words = countWords(line);
            if (words > band.maxWords + 4) continue; // hard skip; +4 grace as pools aren't band-tagged
            float w = 1.0f;
            // recent-line exclusion (immediate ring buffer)
            if (recentLineHashes.contains(CharaPresenceMemory.hash(line))) {
                w *= 0.05f;
            }
            // long-horizon novelty
            w *= CharaPresenceMemory.lineNoveltyMultiplier(player, line);
            // micro-jitter
            w *= 1.0f + (float) (RNG.nextGaussian() * 0.05);
            // band soft preference: shorter is better at higher bands
            if (band == CharaLoveBand.ABSOLUTE && words > band.maxWords) w *= 0.3f;
            if (band == CharaLoveBand.DETACHED && words > band.maxWords + 1) w *= 0.6f;

            scored.add(new Scored(line, w));
        }
        if (scored.isEmpty()) {
            // Fallback: ignore band hard filter and pick any non-recent line.
            for (String line : base) {
                if (line == null || line.isBlank()) continue;
                if (recentLineHashes.contains(CharaPresenceMemory.hash(line))) continue;
                scored.add(new Scored(line, 1.0f));
            }
        }
        if (scored.isEmpty()) return null;

        // Anti-cluster: forbid two lines from same trigger within 5-line history.
        // Soft enforcement — already covered by recent-line ring; add a tiny global
        // penalty if the recent categories CSV ends with the same category.
        if (recentHashes.endsWith(category.name())) {
            for (Scored sc : scored) sc.weight *= 0.6f;
        }

        // Softmax-over-top-3 with low temperature for bounded unpredictability.
        scored.sort((a, b) -> Float.compare(b.weight, a.weight));
        int top = Math.min(3, scored.size());
        float[] exps = new float[top];
        float sum = 0f;
        float tau = 0.6f;
        for (int i = 0; i < top; i++) {
            exps[i] = (float) Math.exp(scored.get(i).weight / tau);
            sum += exps[i];
        }
        float r = RNG.nextFloat() * sum;
        float acc = 0f;
        for (int i = 0; i < top; i++) {
            acc += exps[i];
            if (r <= acc) return scored.get(i).line;
        }
        return scored.get(0).line;
    }

    private static List<String> fallbackToCategoryPool(CharaDialogueTrigger trigger,
                                                       CharaPresenceCategory category) {
        // Walk all triggers; collect any non-empty pool sharing the category.
        List<String> merged = new ArrayList<>();
        for (CharaDialogueTrigger t : CharaDialogueTrigger.values()) {
            if (t == trigger) continue;
            if (CharaPresenceCategory.of(t) != category) continue;
            List<String> pool = CharaDialogueHandler.poolFor(t);
            if (pool != null) merged.addAll(pool);
        }
        return merged;
    }

    private static int countWords(String s) {
        if (s == null || s.isBlank()) return 0;
        return s.trim().split("\\s+").length;
    }

    private static final class Scored {
        final String line;
        float weight;

        Scored(String line, float weight) {
            this.line = line;
            this.weight = weight;
        }
    }
}
