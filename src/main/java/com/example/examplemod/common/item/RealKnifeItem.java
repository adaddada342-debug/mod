package com.example.examplemod.common.item;

import com.example.examplemod.Determinant;
import com.example.examplemod.abilities.KnifeFinishers;
import com.example.examplemod.abilities.SpecialHellAbility;
import com.example.examplemod.common.character.PlayerCharacterState;
import com.example.examplemod.common.chara.CharaAbsoluteMode;
import com.example.examplemod.common.chara.CharaDialogueHandler;
import com.example.examplemod.common.chara.CharaDialogueTrigger;
import com.example.examplemod.common.chara.CharaStyleHandler;
import com.example.examplemod.common.combat.DeterminantIFrames;
import com.example.examplemod.common.combat.ImpactFlashRules;
import com.example.examplemod.common.combat.UndertaleRuntimeCleanup;
import com.example.examplemod.entity.VoidRingEntity;
import com.example.examplemod.network.KnifeSlashComboS2CPacket;
import com.example.examplemod.network.ModNetworking;
import com.example.examplemod.registry.ModEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.network.PacketDistributor;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.function.Consumer;

public class RealKnifeItem extends SwordItem implements GeoItem {

    // ===== GeckoLib =====
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // no item anim yet
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = createRenderer();
                }
                return renderer;
            }

            private BlockEntityWithoutLevelRenderer createRenderer() {
                try {
                    return (BlockEntityWithoutLevelRenderer) Class
                            .forName("com.example.examplemod.client.render.RealKnifeItemRenderer")
                            .getDeclaredConstructor()
                            .newInstance();
                } catch (ReflectiveOperationException e) {
                    // If the renderer can't be constructed (should only happen in broken dev envs),
                    // fall back to vanilla (null means default renderer).
                    Determinant.LOGGER.error("Failed to construct RealKnifeItemRenderer", e);
                    return null;
                }
            }
        });
    }

    public static void showAbilityActionBarStatic(ServerPlayer player, int index, int lv) {
        String[] names = {
                "LV 5 - ERASURE STEP",
                "LV 10 - SOUL REAVER",
                "LV 15 - VOID LINE",
                "LV 20 - SPECIAL HELL"
        };

        boolean unlocked =
                (index == 0 && lv >= 5) ||
                        (index == 1 && lv >= 10) ||
                        (index == 2 && lv >= 15) ||
                        (index == 3 && lv >= 20);

        Component msg = unlocked
                ? Component.literal("Selected: " + names[index]).withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                : Component.literal("Locked: " + names[index]).withStyle(ChatFormatting.DARK_GRAY);

        player.displayClientMessage(msg, true);
    }

    private static void spawnVoidRingLine(ServerLevel level, ServerPlayer player, Vec3 start, Vec3 dir, double lengthBlocks) {
        dir = dir.normalize();

        // --- tuning ---
        int lifetimeTicks = 100;      // 5 seconds
        double spacing = 1.25;        // distance between ring centers
        int rings = Math.max(1, (int) Math.floor(lengthBlocks / spacing));

        // Put rings slightly above ground to avoid z-fighting
        double yLift = 0.20;

        for (int i = 0; i <= rings; i++) {
            double dist = i * spacing;
            Vec3 p = start.add(dir.scale(dist));

            // ground clamp (simple): use player feet Y as reference
            Vec3 ground = new Vec3(p.x, player.getY(), p.z).add(0, yLift, 0);

            VoidRingEntity ring = ModEntities.VOID_RING.get().create(level);
            if (ring != null) {
                ring.init(ground, lifetimeTicks);
                level.addFreshEntity(ring);
            }
        }
    }

    // ===== NBT =====
    public static final String TAG_LV = "determinant_lv";
    private static final String TAG_ABILITY_CD = "real_knife_ability_cd";
    public static final String TAG_SELECTED_ABILITY = "real_knife_selected_ability";

    // Grab system tags (used by GrabReleaseTicker)
    private static final String TAG_GRAB_TICKS = "det_grab_ticks";
    private static final String TAG_GRAB_ANCHOR = "det_grab_anchor_uuid";
    private static final String TAG_GRAB_TARGET = "det_grab_target_uuid";

    // ===== Combo system (per ItemStack) =====
    private static final String TAG_COMBO_STEP = "det_combo_step";
    private static final String TAG_COMBO_TIME = "det_combo_time";
    private static final int COMBO_MAX = 4;             // 4-hit combo
    private static final int COMBO_WINDOW_TICKS = 14;   // ~0.7s window between hits

    private static int getComboStep(ItemStack stack) {
        return stack.getOrCreateTag().getInt(TAG_COMBO_STEP);
    }

    private static void setComboStep(ItemStack stack, int step) {
        stack.getOrCreateTag().putInt(TAG_COMBO_STEP, step);
    }

    private static long getComboTime(ItemStack stack) {
        return stack.getOrCreateTag().getLong(TAG_COMBO_TIME);
    }

    private static void setComboTime(ItemStack stack, long time) {
        stack.getOrCreateTag().putLong(TAG_COMBO_TIME, time);
    }

    /**
     * Advances combo step based on server game time.
     * Returns step in range 1..COMBO_MAX.
     */
    private static int advanceCombo(ItemStack stack, long gameTime) {
        long last = getComboTime(stack);
        int step = getComboStep(stack);

        if (step < 0) step = 0;

        // Reset if window expired
        if (gameTime - last > COMBO_WINDOW_TICKS) {
            step = 0;
        }

        // 0->1->2->...->COMBO_MAX then wrap to 1
        step++;
        if (step > COMBO_MAX) step = 1;

        setComboStep(stack, step);
        setComboTime(stack, gameTime);
        return step;
    }

    // ===== Abilities =====
    public static final int ABILITY_DASH = 0;
    public static final int ABILITY_SOUL_REAVER = 1;
    public static final int ABILITY_VOID_LINE = 2;
    public static final int ABILITY_SPECIAL_HELL = 3;

    public RealKnifeItem(Properties props) {
        super(Tiers.NETHERITE, 3, -2.4F, props);
    }

    // =========================================================
    // HIT EFFECTS + COMBO
    // =========================================================
    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        boolean base = super.hurtEnemy(stack, target, attacker);

        // Server-side only (client shouldn't decide kills/big hits)
        if (!attacker.level().isClientSide && attacker instanceof ServerPlayer player && target.isAlive()) {
            if (!PlayerCharacterState.isChara(player)) return base;
            ServerLevel sl = player.serverLevel();

            // ✅ Combo step advances on hit; client uses it for VFX only
            int comboStep = advanceCombo(stack, attacker.level().getGameTime());
            ModNetworking.CHANNEL.send(
                    PacketDistributor.PLAYER.with(() -> player),
                    new KnifeSlashComboS2CPacket(comboStep)
            );
            CharaStyleHandler.addStyle(player, comboStep >= COMBO_MAX ? 8 : 3,
                    comboStep >= COMBO_MAX ? "FINISHER" : "HIT");
            CharaDialogueHandler.trySpeak(player, CharaDialogueTrigger.COMBAT_HIT);

            int lv = player.getPersistentData().getInt(TAG_LV);

            if (lv > 0) {
                float extraDamage = lv;
                if (lv >= 10) extraDamage += 5.0f;
                if (lv >= 15) extraDamage += 8.0f;

                DamageSource src = sl.damageSources().playerAttack(player);

                // Apply your extra damage hit
                target.hurt(src, extraDamage);

                // ✅ Only flash on kill/big/milestone (your chosen rules)
                ImpactFlashRules.maybeSend(player, target, extraDamage, comboStep);

                // Your existing effects
                player.heal(extraDamage * 0.25f);

                if (lv >= 10) {
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, true));
                }
            }
        }

        return base;
    }


    // =========================================================
    // CLIENT AURA
    // =========================================================
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);

        if (!level.isClientSide) return;
        if (!(entity instanceof Player player)) return;

        boolean holdingThis = selected || player.getOffhandItem() == stack;
        if (!holdingThis) return;

        int lv = (int) Math.max(0, Math.round((player.getMaxHealth() - 20.0D) / 2.0D));
        if (lv < 10) return;

        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();

        int count = Math.min(6 + lv / 2, 20);

        for (int i = 0; i < count; i++) {
            double angle = level.random.nextDouble() * Math.PI * 2.0;
            double radius = 0.6 + level.random.nextDouble() * 0.2;
            double px = x + Math.cos(angle) * radius;
            double pz = z + Math.sin(angle) * radius;
            double py = y + 0.9 + (level.random.nextDouble() * 0.4 - 0.2);

            level.addParticle(ParticleTypes.FLAME, px, py, pz, 0.0, 0.01, 0.0);
        }

        Vec3 look = player.getLookAngle();
        double kx = x + look.x * 0.6;
        double ky = y + 1.2;
        double kz = z + look.z * 0.6;

        for (int i = 0; i < 4; i++) {
            double s = 0.08;
            level.addParticle(
                    ParticleTypes.CRIT,
                    kx + (level.random.nextDouble() - 0.5) * s,
                    ky + (level.random.nextDouble() - 0.5) * s,
                    kz + (level.random.nextDouble() - 0.5) * s,
                    0.0, 0.02, 0.0
            );
        }
    }

    // =========================================================
    // USE (ABILITIES)
    // =========================================================
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) return InteractionResultHolder.pass(stack);
        if (!(player instanceof ServerPlayer sPlayer)) return InteractionResultHolder.pass(stack);
        if (!(level instanceof ServerLevel sLevel)) return InteractionResultHolder.pass(stack);

        if (!PlayerCharacterState.isChara(sPlayer)) {
            sPlayer.displayClientMessage(Component.literal("Choose first.").withStyle(ChatFormatting.DARK_RED), true);
            if (!PlayerCharacterState.hasSelected(sPlayer)) {
                PlayerCharacterState.requestSelection(sPlayer);
            }
            return InteractionResultHolder.sidedSuccess(stack, false);
        }

        CompoundTag data = sPlayer.getPersistentData();
        int lv = data.getInt(TAG_LV);

        if (lv < 5) return InteractionResultHolder.pass(stack);

        int maxUnlocked = getMaxUnlockedAbility(lv);
        if (maxUnlocked < 0) return InteractionResultHolder.pass(stack);

        long now = sLevel.getGameTime();
        long cdUntil = data.getLong(TAG_ABILITY_CD);
        if (now < cdUntil) {
            long ticksLeft = cdUntil - now;
            if (ticksLeft % 20 == 0) {
                sPlayer.displayClientMessage(
                        Component.literal("Ability on cooldown (" + (ticksLeft / 20) + "s)")
                                .withStyle(ChatFormatting.GRAY),
                        true
                );
            }
            return InteractionResultHolder.pass(stack);
        }

        int selectedAbility = data.getInt(TAG_SELECTED_ABILITY);
        if (selectedAbility < 0 || selectedAbility > maxUnlocked) selectedAbility = 0;

        switch (selectedAbility) {
            case ABILITY_DASH -> {
                // Try finishers first (Dash Slash LV5 variants)
                LivingEntity target = findBestTarget(sLevel, sPlayer, 3.3);
                boolean didFinisher = KnifeFinishers.tryExecute(sLevel, sPlayer, target, lv);


                if (!didFinisher) {
                    doDashSlashStart(sLevel, sPlayer, lv);
                }

                data.putLong(TAG_ABILITY_CD, now + scaledCooldown(sPlayer, 20 * 4));
                CharaStyleHandler.addStyle(sPlayer, 8, "ERASURE");
                CharaDialogueHandler.trySpeak(sPlayer, CharaDialogueTrigger.ERASURE_STEP);
            }

            case ABILITY_SOUL_REAVER -> {
                LivingEntity target = findBestTarget(sLevel, sPlayer, 2.2);
                if (target == null) {
                    sPlayer.displayClientMessage(
                            Component.literal("Get closer.").withStyle(ChatFormatting.DARK_RED),
                            true
                    );
                    CharaDialogueHandler.trySpeak(sPlayer, CharaDialogueTrigger.SOUL_REAVER_FAIL);
                    return InteractionResultHolder.sidedSuccess(stack, false);
                }

                // If you haven't added this yet, comment it out:
                ModNetworking.sendHideLeftArm(sPlayer, 25);

                DeterminantIFrames.grant(sPlayer, 25);
                data.putLong("det_soulreaver_lock_until", now + 25);

                // Spawn anchor and attach target
                var anchor = ModEntities.GRAB_ANCHOR.get().create(sLevel);
                if (anchor != null) {
                    anchor.setOwner(sPlayer);
                    anchor.setPos(sPlayer.getX(), sPlayer.getY(), sPlayer.getZ());
                    sLevel.addFreshEntity(anchor);

                    target.stopRiding();
                    UndertaleRuntimeCleanup.markGrabbed(target);
                    target.setNoGravity(true);
                    target.startRiding(anchor, true);

                    // --- GRAB START VFX ---
                    ServerLevel sl = sLevel;
                    Vec3 tp = target.position().add(0, target.getBbHeight() * 0.6, 0);

                    sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, tp.x, tp.y, tp.z,
                            25, 0.25, 0.25, 0.25, 0.02);
                    sl.sendParticles(ParticleTypes.SMOKE, tp.x, tp.y, tp.z,
                            12, 0.20, 0.20, 0.20, 0.01);
                    sl.sendParticles(ParticleTypes.CRIT, tp.x, tp.y, tp.z,
                            14, 0.20, 0.20, 0.20, 0.25);

                    sl.playSound(null, tp.x, tp.y, tp.z,
                            SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.7f, 1.8f);

                    // mild screen feedback
                    ModNetworking.sendImpactFxToTracking(sl, tp, 0.6f, 6, 2);

                    data.putInt(TAG_GRAB_TICKS, 18);
                    data.putUUID(TAG_GRAB_ANCHOR, anchor.getUUID());
                    data.putUUID(TAG_GRAB_TARGET, target.getUUID());
                }

                // Keep your knife actor visual
                var actor = ModEntities.KNIFE_ACTOR.get().create(sLevel);
                if (actor != null) {
                    actor.setOwner(sPlayer);
                    actor.setTarget(target);
                    sLevel.addFreshEntity(actor);
                }

                data.putLong(TAG_ABILITY_CD, now + scaledCooldown(sPlayer, 20 * 8));
                CharaStyleHandler.addStyle(sPlayer, 12, "REAVER");
                CharaDialogueHandler.trySpeak(sPlayer, CharaDialogueTrigger.SOUL_REAVER);
            }

            case ABILITY_VOID_LINE -> {
                doVoidLineSlash(sLevel, sPlayer, lv);
                data.putLong(TAG_ABILITY_CD, now + scaledCooldown(sPlayer, 20 * 10));
                CharaStyleHandler.addStyle(sPlayer, 12, "VOID LINE");
                CharaDialogueHandler.trySpeak(sPlayer, CharaDialogueTrigger.VOID_LINE_CAST);
            }

            case ABILITY_SPECIAL_HELL -> {
                if (lv >= 20) {
                    SpecialHellAbility.start(sLevel, sPlayer, lv);
                    data.putLong(TAG_ABILITY_CD, now + scaledCooldown(sPlayer, 20 * 25));
                    CharaStyleHandler.addStyle(sPlayer, 25, "SPECIAL HELL");
                }
            }
        }

        showAbilityActionBar(sPlayer, selectedAbility, lv);
        return InteractionResultHolder.sidedSuccess(stack, false);
    }

    // =========================================================
    // HELPERS
    // =========================================================
    private int getMaxUnlockedAbility(int lv) {
        if (lv >= 20) return ABILITY_SPECIAL_HELL;
        if (lv >= 15) return ABILITY_VOID_LINE;
        if (lv >= 10) return ABILITY_SOUL_REAVER;
        if (lv >= 5) return ABILITY_DASH;
        return -1;
    }

    private void showAbilityActionBar(ServerPlayer player, int index, int lv) {
        String[] names = {
                "LV 5 - ERASURE STEP",
                "LV 10 - SOUL REAVER",
                "LV 15 - VOID LINE",
                "LV 20 - SPECIAL HELL"
        };

        boolean unlocked =
                (index == 0 && lv >= 5) ||
                        (index == 1 && lv >= 10) ||
                        (index == 2 && lv >= 15) ||
                        (index == 3 && lv >= 20);

        Component msg = unlocked
                ? Component.literal("Selected: " + names[index]).withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                : Component.literal("Locked: " + names[index]).withStyle(ChatFormatting.DARK_GRAY);

        player.displayClientMessage(msg, true);
    }

    private static LivingEntity findBestTarget(ServerLevel level, ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        AABB box = player.getBoundingBox().inflate(range);

        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;

        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && e != player)) {
            Vec3 to = e.getEyePosition().subtract(eye);
            double dist = to.length();
            if (dist < 0.001) continue;

            Vec3 dir = to.scale(1.0 / dist);
            double dot = dir.dot(look);

            // cone check
            if (dot < 0.35) continue;

            if (dist < bestDist) {
                bestDist = dist;
                best = e;
            }
        }
        return best;
    }

    private void doDashSlashStart(ServerLevel level, ServerPlayer player, int lv) {
        if (level.isClientSide) return;
        Vec3 look = player.getLookAngle().normalize();
        double speed = 1.5D + 0.05D * lv;

        player.setDeltaMovement(look.x * speed, 0.0D, look.z * speed);
        player.hurtMarked = true;

        double px = player.getX();
        double py = player.getY() + 1.0;
        double pz = player.getZ();

        level.sendParticles(ParticleTypes.CRIT, px, py, pz, 80, 1.0, 0.6, 1.0, 0.35);
        level.sendParticles(ParticleTypes.FLAME, px, py, pz, 120, 1.0, 0.6, 1.0, 0.02);

        level.playSound(null, px, player.getY(), pz,
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.2f, 1.6f);
    }

    private void doVoidLineSlash(ServerLevel level, ServerPlayer player, int lv) {
        if (level.isClientSide) return;

        Vec3 look = player.getLookAngle().normalize();

        Vec3 start = player.position()
                .add(0.0, player.getEyeHeight(), 0.0)
                .add(look.scale(0.5));

        double maxLength = 18.0 + lv * 1.5;
        Vec3 end = start.add(look.scale(maxLength));

        // ===== IMMEDIATE: medium line damage (slice) =====
        double lineRadius = 1.2;                 // medium thickness
        float lineDamage = 10.0f + 1.5f * lv;    // medium damage
        applyLineDamage(level, player, start, end, lineRadius, lineDamage);

        // ===== Carve blocks (NO VFX in here) =====
        BlockPos playerBlock = player.blockPosition();
        double step = 0.5D;

        for (double d = 1.0D; d <= maxLength; d += step) {
            Vec3 pos = start.add(look.scale(d));
            BlockPos bPos = BlockPos.containing(pos);

            if (bPos.equals(playerBlock)) continue;
            if (level.isEmptyBlock(bPos)) continue;

            level.destroyBlock(bPos, false);
        }

        // ===== Spawn seam ONCE =====
        var seam = ModEntities.RIFT_SEAM.get().create(level);
        if (seam != null) {
            int life = 16;
            double seamWidth = 0.35 + Math.min(0.25, lv * 0.01);
            seam.init(start, end, life, seamWidth);
            level.addFreshEntity(seam);
        }

        // ===== Schedule delayed detonation (deadly) =====
        CompoundTag data = player.getPersistentData();
        int delayTicks = 40; // 2 seconds

        data.putDouble("det_voidline_ax", start.x);
        data.putDouble("det_voidline_ay", start.y);
        data.putDouble("det_voidline_az", start.z);

        data.putDouble("det_voidline_bx", end.x);
        data.putDouble("det_voidline_by", end.y);
        data.putDouble("det_voidline_bz", end.z);

        // visuals width
        double width = 0.25 + Math.min(0.35, lv * 0.01);
        data.putDouble("det_voidline_width", width);

        // IMPORTANT: trail must outlive delay + explosion anim
        data.putInt("det_voidline_trail_ticks", delayTicks + 18);

        // detonation schedule
        data.putInt("det_voidline_detonate_delay", delayTicks);
        data.putInt("det_voidline_detonate_fired", 0);

        // DEADLY explosion stats (your ticker reads these)
        data.putDouble("det_voidline_detonate_radius", 4.5 * 3.0);           // big tube (SCALE 3)
        data.putFloat("det_voidline_detonate_damage", 45.0f + 6.0f * lv);     // deadly
        data.putFloat("det_voidline_detonate_power", 2.8f);                   // bigger VFX + shake
        data.putInt("det_voidline_damage_done", 0);

        ModNetworking.sendCharaVoidLineFxToTracking(level, start, end, (float) width, delayTicks, 18, 2.8f);

        // “promise” sound now, payoff later
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 1.6f, 0.65f);
    }

    /** A clean circular ring of red dust points (anime impact frame). */
    private static void spawnRedShockRing(ServerLevel level, Vec3 center, Vec3 forward,
                                          double radius, int points,
                                          net.minecraft.core.particles.DustParticleOptions dust) {

        // Build a stable basis: forward (dir), right, up
        Vec3 dir = forward.normalize();
        Vec3 up = new Vec3(0, 1, 0);

        // If looking almost straight up/down, pick another up to avoid degeneracy
        if (Math.abs(dir.dot(up)) > 0.95) up = new Vec3(1, 0, 0);

        Vec3 right = dir.cross(up).normalize();
        Vec3 realUp = right.cross(dir).normalize();

        for (int i = 0; i < points; i++) {
            double ang = (Math.PI * 2.0) * (i / (double) points);

            // Ring in the plane perpendicular to forward (so it reads as an impact plane)
            Vec3 offset = right.scale(Math.cos(ang) * radius).add(realUp.scale(Math.sin(ang) * radius));
            Vec3 p = center.add(offset);

            level.sendParticles(
                    dust,
                    p.x, p.y, p.z,
                    1,
                    0.02, 0.02, 0.02,
                    0.0
            );
        }
    }

    /** Thin, directional “slash sparks” (red-only, minimal). */
    private static void spawnDirectionalSparks(ServerLevel level, Vec3 center, Vec3 forward,
                                               int count,
                                               net.minecraft.core.particles.DustParticleOptions core,
                                               net.minecraft.core.particles.DustParticleOptions soft) {

        Vec3 dir = forward.normalize();
        Vec3 up = new Vec3(0, 1, 0);
        if (Math.abs(dir.dot(up)) > 0.95) up = new Vec3(1, 0, 0);

        Vec3 right = dir.cross(up).normalize();
        Vec3 realUp = right.cross(dir).normalize();

        // Emit in a thin sheet perpendicular to dir
        for (int i = 0; i < count; i++) {
            double r1 = (level.random.nextDouble() - 0.5) * 1.2;
            double r2 = (level.random.nextDouble() - 0.5) * 0.35;

            Vec3 p = center
                    .add(right.scale(r1))
                    .add(realUp.scale(r2));

            net.minecraft.core.particles.DustParticleOptions d = (level.random.nextFloat() < 0.65f) ? core : soft;

            level.sendParticles(
                    d,
                    p.x, p.y, p.z,
                    1,
                    0.02, 0.02, 0.02,
                    0.0
            );
        }
    }

    private static void applyLineDamage(ServerLevel level, ServerPlayer owner,
                                        Vec3 a, Vec3 b, double radius, float damage) {

        var box = new net.minecraft.world.phys.AABB(a, b).inflate(radius + 1.0);
        var src = level.damageSources().playerAttack(owner);

        for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, box,
                ent -> ent != owner && ent.isAlive())) {

            double distSq = distanceSqPointToSegment(
                    e.position().add(0, e.getBbHeight() * 0.5, 0), a, b
            );
            if (distSq > radius * radius) continue;

            e.hurt(src, damage);

            // small shove only (keeps it "slice" not "boom")
            Vec3 closest = closestPointOnSegment(e.position(), a, b);
            Vec3 pushDir = e.position().subtract(closest);
            if (pushDir.lengthSqr() < 1e-6) pushDir = e.position().subtract(owner.position());
            pushDir = pushDir.normalize();

            e.push(pushDir.x * 0.25, 0.10, pushDir.z * 0.25);
        }
    }

    private static double distanceSqPointToSegment(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double abLenSq = ab.lengthSqr();
        if (abLenSq < 1e-9) return p.distanceToSqr(a);

        double t = (p.subtract(a)).dot(ab) / abLenSq;
        if (t < 0.0) t = 0.0;
        if (t > 1.0) t = 1.0;

        Vec3 proj = a.add(ab.scale(t));
        return p.distanceToSqr(proj);
    }

    private static Vec3 closestPointOnSegment(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double abLenSq = ab.lengthSqr();
        if (abLenSq < 1e-9) return a;

        double t = (p.subtract(a)).dot(ab) / abLenSq;
        if (t < 0.0) t = 0.0;
        if (t > 1.0) t = 1.0;

        return a.add(ab.scale(t));
    }

    private static void playImpactFrame(ServerLevel level, Vec3 center, double radius) {
        AABB box = new AABB(
                center.x - radius, center.y - radius, center.z - radius,
                center.x + radius, center.y + radius, center.z + radius
        );

        List<LivingEntity> affected = level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive);
        for (LivingEntity e : affected) {
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 4, 4, false, false));
        }

        level.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y, center.z, 1, 0, 0, 0, 0);
        level.playSound(null, center.x, center.y, center.z,
                SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.0f, 0.7f);
    }

    private static long scaledCooldown(ServerPlayer player, int ticks) {
        if (CharaAbsoluteMode.isActive(player)) {
            return Math.max(10, Math.round(ticks * 0.35f));
        }
        return ticks;
    }
}



