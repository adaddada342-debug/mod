package com.example.examplemod.common.chara.presence;

import com.example.examplemod.common.chara.CharaDialogueTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import java.util.Locale;

/**
 * NBT-backed memory subsystem for the Chara presence pipeline.
 *
 * Three layers:
 *   - Immediate: last-fired tick per category, recent-line ring (~32), idle/impact stamps.
 *   - Location:  per-(dimension, chunk) site list with kind + creation tick + weight.
 *   - Behavioral: rolling pattern fingerprint, session counters, per-line last-used ledger.
 *
 * Influence: see {@link #silenceWeightMultiplier(ServerPlayer, CharaPresenceCategory)},
 * {@link #starvationBonus(ServerPlayer, CharaPresenceCategory)} and
 * {@link #lineNoveltyMultiplier(ServerPlayer, String)}.
 */
public final class CharaPresenceMemory {

    private static final String ROOT = "det_chara_memory";

    // Immediate layer
    private static final String K_LAST_SPEAK = "last_speak_tick";
    private static final String K_LAST_CAT_PREFIX = "last_cat_";
    private static final String K_RECENT_HASHES = "recent_hashes";
    private static final String K_RECENT_CATS = "recent_cats";
    private static final String K_IDLE_SINCE = "idle_since";
    private static final String K_HIGH_IMPACT_UNTIL = "high_impact_until";
    private static final String K_CHARGED_UNTIL = "charged_silence_until";
    private static final String K_SUPPRESSION_PREFIX = "suppress_";

    // Location layer
    private static final String K_SITES = "sites";

    // Behavioral layer
    private static final String K_PATTERN = "pattern_fp";
    private static final String K_SESSION_KILLS = "session_kills";
    private static final String K_SESSION_BLOCKS = "session_blocks";
    private static final String K_LINE_LEDGER = "line_ledger";

    public static final int RECENT_HASH_LIMIT = 32;
    public static final int RECENT_CAT_LIMIT = 5;
    public static final int CHARGED_SILENCE_TICKS = 200;
    public static final int IDLE_THRESHOLD_TICKS = 600;

    private CharaPresenceMemory() {}

    public static CompoundTag root(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        if (!data.contains(ROOT)) data.put(ROOT, new CompoundTag());
        return data.getCompound(ROOT);
    }

    /* ===== immediate layer ===== */

    public static long lastSpeakTick(ServerPlayer p) { return root(p).getLong(K_LAST_SPEAK); }

    public static void markSpoken(ServerPlayer p, CharaPresenceCategory cat, String line) {
        CompoundTag m = root(p);
        long now = p.level().getGameTime();
        m.putLong(K_LAST_SPEAK, now);
        m.putLong(K_LAST_CAT_PREFIX + cat.name().toLowerCase(Locale.ROOT), now);
        appendCsv(m, K_RECENT_HASHES, hash(line), RECENT_HASH_LIMIT);
        appendCsv(m, K_RECENT_CATS, cat.name(), RECENT_CAT_LIMIT);
        // long-horizon ledger
        CompoundTag ledger = m.getCompound(K_LINE_LEDGER);
        ledger.putLong(hash(line), now);
        m.put(K_LINE_LEDGER, ledger);
    }

    public static long lastCategoryFireTick(ServerPlayer p, CharaPresenceCategory cat) {
        return root(p).getLong(K_LAST_CAT_PREFIX + cat.name().toLowerCase(Locale.ROOT));
    }

    public static boolean recentlyHeard(ServerPlayer p, String line) {
        return root(p).getString(K_RECENT_HASHES).contains(hash(line));
    }

    public static String recentCategoriesCsv(ServerPlayer p) {
        return root(p).getString(K_RECENT_CATS);
    }

    public static String recentLineHashesCsv(ServerPlayer p) {
        return root(p).getString(K_RECENT_HASHES);
    }

    public static void noteHighImpact(ServerPlayer p, int ticks) {
        long until = p.level().getGameTime() + Math.max(40, ticks);
        root(p).putLong(K_HIGH_IMPACT_UNTIL, until);
    }

    public static boolean inHighImpactWindow(ServerPlayer p) {
        return p.level().getGameTime() < root(p).getLong(K_HIGH_IMPACT_UNTIL);
    }

    public static void openChargedSilence(ServerPlayer p) {
        root(p).putLong(K_CHARGED_UNTIL, p.level().getGameTime() + CHARGED_SILENCE_TICKS);
    }

    public static boolean inChargedSilence(ServerPlayer p) {
        return p.level().getGameTime() < root(p).getLong(K_CHARGED_UNTIL);
    }

    public static void noteIdleStartIfNeeded(ServerPlayer p) {
        CompoundTag m = root(p);
        if (m.getLong(K_IDLE_SINCE) == 0L) {
            m.putLong(K_IDLE_SINCE, p.level().getGameTime());
        }
    }

    public static void clearIdle(ServerPlayer p) {
        root(p).putLong(K_IDLE_SINCE, 0L);
    }

    public static long idleTicks(ServerPlayer p) {
        long since = root(p).getLong(K_IDLE_SINCE);
        return since == 0L ? 0L : Math.max(0L, p.level().getGameTime() - since);
    }

    /* ===== suppression cones ===== */

    public static void suppressCategory(ServerPlayer p, CharaPresenceCategory cat, int ticks) {
        if (ticks <= 0) return;
        long until = p.level().getGameTime() + ticks;
        root(p).putLong(K_SUPPRESSION_PREFIX + cat.name().toLowerCase(Locale.ROOT), until);
    }

    public static boolean isSuppressed(ServerPlayer p, CharaPresenceCategory cat) {
        long until = root(p).getLong(K_SUPPRESSION_PREFIX + cat.name().toLowerCase(Locale.ROOT));
        return p.level().getGameTime() < until;
    }

    /**
     * Apply the post-impact suppression cone for the just-spoken category.
     * Mutes lower-tier categories (TIME / ENVIRONMENT / WORLD) for a window.
     */
    public static void applySuppressionFor(ServerPlayer p, CharaPresenceCategory spokenCat) {
        CharaPresenceCategory.Config cfg = CharaPresenceCategory.config(spokenCat);
        if (cfg == null || cfg.importance < 40) return;
        int t = 600;
        suppressCategory(p, CharaPresenceCategory.TIME, t);
        suppressCategory(p, CharaPresenceCategory.ENVIRONMENT, t);
        suppressCategory(p, CharaPresenceCategory.WORLD, t);
    }

    /* ===== location layer ===== */

    public enum SiteKind { EXPLOSION, DEATH, KILL, MASSACRE, REFUSAL, AFTERMATH_MIXED }

    public static void recordSite(ServerPlayer p, SiteKind kind, BlockPos pos, int weight) {
        CompoundTag m = root(p);
        ListTag sites = m.getList(K_SITES, Tag.TAG_COMPOUND);
        ResourceKey<Level> dim = p.level().dimension();
        String dimId = dim.location().toString();
        long chunkKey = chunkKey(pos);
        long now = p.level().getGameTime();

        // composite-merge: same dimension+chunk → escalate to AFTERMATH_MIXED
        for (int i = 0; i < sites.size(); i++) {
            CompoundTag s = sites.getCompound(i);
            if (s.getLong("c") == chunkKey && s.getString("d").equals(dimId)) {
                if (!s.getString("k").equals(kind.name())) s.putString("k", SiteKind.AFTERMATH_MIXED.name());
                s.putInt("w", Math.min(100, s.getInt("w") + weight));
                s.putLong("t", now);
                return;
            }
        }
        if (sites.size() >= 64) sites.remove(0);
        CompoundTag s = new CompoundTag();
        s.putString("d", dimId);
        s.putLong("c", chunkKey);
        s.putString("k", kind.name());
        s.putInt("w", Math.max(1, weight));
        s.putLong("t", now);
        sites.add(s);
        m.put(K_SITES, sites);
    }

    /**
     * Returns nearby site (same dimension + chunk) with decayed weight, or 0 if none.
     */
    public static int siteWeightAt(ServerPlayer p, BlockPos pos) {
        CompoundTag m = root(p);
        ListTag sites = m.getList(K_SITES, Tag.TAG_COMPOUND);
        ResourceKey<Level> dim = p.level().dimension();
        String dimId = dim.location().toString();
        long chunkKey = chunkKey(pos);
        long now = p.level().getGameTime();
        for (int i = 0; i < sites.size(); i++) {
            CompoundTag s = sites.getCompound(i);
            if (s.getLong("c") == chunkKey && s.getString("d").equals(dimId)) {
                return decayedWeight(s.getInt("w"), now - s.getLong("t"));
            }
        }
        return 0;
    }

    private static int decayedWeight(int initial, long ticksSince) {
        long days = ticksSince / (24000L);
        if (days <= 3) return initial;
        if (days <= 10) return Math.max(0, initial / 3); // faint
        return 0; // dropped
    }

    /* ===== behavioral layer ===== */

    public static void noteAction(ServerPlayer p, CharaPresenceCategory cat) {
        CompoundTag m = root(p);
        String fp = m.getString(K_PATTERN);
        String token = Character.toString((char) ('a' + (cat.ordinal() % 26)));
        fp = (fp + token);
        if (fp.length() > 24) fp = fp.substring(fp.length() - 24);
        m.putString(K_PATTERN, fp);
    }

    public static boolean isPatternRepetitive(ServerPlayer p) {
        String fp = root(p).getString(K_PATTERN);
        if (fp.length() < 8) return false;
        char last = fp.charAt(fp.length() - 1);
        int run = 0;
        for (int i = fp.length() - 1; i >= 0 && fp.charAt(i) == last; i--) run++;
        return run >= 6;
    }

    public static int sessionKills(ServerPlayer p) { return root(p).getInt(K_SESSION_KILLS); }
    public static int sessionBlocks(ServerPlayer p) { return root(p).getInt(K_SESSION_BLOCKS); }
    public static void incKills(ServerPlayer p) { root(p).putInt(K_SESSION_KILLS, sessionKills(p) + 1); }
    public static void incBlocks(ServerPlayer p) { root(p).putInt(K_SESSION_BLOCKS, sessionBlocks(p) + 1); }

    public static long lineLastUsedTick(ServerPlayer p, String line) {
        return root(p).getCompound(K_LINE_LEDGER).getLong(hash(line));
    }

    /* ===== composite influence helpers ===== */

    /**
     * Multiplicative silence weight contribution from memory layers.
     * Higher = silence is stronger / speaking less likely.
     * Combines: immediate repeat penalty * pattern repetition * high-impact window * idle stretch.
     */
    public static float silenceWeightMultiplier(ServerPlayer p, CharaPresenceCategory cat) {
        float m = 1.0f;
        long now = p.level().getGameTime();
        long lastCat = lastCategoryFireTick(p, cat);
        if (lastCat > 0 && now - lastCat < 200L) m *= 1.6f;
        if (isPatternRepetitive(p)) m *= 1.5f;
        if (inHighImpactWindow(p)) m *= 2.0f;
        if (inChargedSilence(p)) m *= 3.0f;
        long idle = idleTicks(p);
        if (idle > IDLE_THRESHOLD_TICKS) m *= 1.3f;
        return m;
    }

    /**
     * Category starvation bonus: long-unfired categories score slightly higher.
     * Capped to avoid forced speech.
     */
    public static float starvationBonus(ServerPlayer p, CharaPresenceCategory cat) {
        long last = lastCategoryFireTick(p, cat);
        if (last == 0L) return 1.05f;
        long elapsed = p.level().getGameTime() - last;
        if (elapsed < 2400L) return 1.0f;
        if (elapsed < 12000L) return 1.10f;
        return 1.20f;
    }

    /**
     * Long-horizon novelty multiplier per line. Lines unused for long get a
     * capped bonus. Newly-fired lines retain a recency penalty layered atop
     * the immediate ring buffer.
     */
    public static float lineNoveltyMultiplier(ServerPlayer p, String line) {
        long last = lineLastUsedTick(p, line);
        if (last == 0L) return 1.15f;
        long elapsed = p.level().getGameTime() - last;
        if (elapsed < 2400L) return 0.85f;
        if (elapsed > 36000L) return 1.10f;
        return 1.00f;
    }

    /* ===== utilities ===== */

    private static void appendCsv(CompoundTag m, String key, String value, int limit) {
        String csv = m.getString(key);
        StringBuilder sb = new StringBuilder();
        int items = 0;
        if (!csv.isEmpty()) {
            String[] parts = csv.split(",");
            int start = Math.max(0, parts.length + 1 - limit);
            for (int i = start; i < parts.length; i++) {
                if (parts[i].isBlank()) continue;
                if (sb.length() > 0) sb.append(',');
                sb.append(parts[i]);
                items++;
            }
        }
        if (sb.length() > 0) sb.append(',');
        sb.append(value);
        m.putString(key, sb.toString());
    }

    public static String hash(String line) {
        return Integer.toHexString(line.hashCode());
    }

    private static long chunkKey(BlockPos pos) {
        return ((long) (pos.getX() >> 4) & 0xFFFFFFFFL) | (((long) (pos.getZ() >> 4) & 0xFFFFFFFFL) << 32);
    }

    /**
     * Hook for sensor-debounce. Returns true if a fresh signal of this category
     * may pass; updates the last-debounce stamp on success.
     */
    public static boolean debouncePass(ServerPlayer p, CharaPresenceCategory cat) {
        CharaPresenceCategory.Config cfg = CharaPresenceCategory.config(cat);
        int debounce = cfg == null ? 0 : cfg.sensorDebounceTicks;
        if (debounce <= 0) return true;
        CompoundTag m = root(p);
        String key = "deb_" + cat.name().toLowerCase(Locale.ROOT);
        long now = p.level().getGameTime();
        long last = m.getLong(key);
        if (now - last < debounce) return false;
        m.putLong(key, now);
        return true;
    }

    @SuppressWarnings("unused")
    public static void onTriggerNoted(ServerPlayer p, CharaDialogueTrigger trigger) {
        noteAction(p, CharaPresenceCategory.of(trigger));
    }
}
