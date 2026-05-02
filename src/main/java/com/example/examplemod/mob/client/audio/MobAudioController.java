package com.example.examplemod.mob.client.audio;

import com.example.examplemod.Determinant;
import com.example.examplemod.mob.audio.MobAudioCue;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobCapabilities;
import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.client.fx.MobCinematicEffects;
import com.example.examplemod.mob.client.hud.MobPresenceOverlay;
import com.example.examplemod.mob.client.hud.MobTransformationOverlay;
import com.example.examplemod.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.EnumMap;
import java.util.Map;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class MobAudioController {

    private static final Map<MobAudioCue, MobLoopSound> ACTIVE_LOOPS = new EnumMap<>(MobAudioCue.class);
    private static final EnumMap<SoundSource, Float> APPLIED_CATEGORY_VOLUMES = new EnumMap<>(SoundSource.class);

    private MobAudioController() {}

    public static void handleCue(MobAudioCue cue, boolean active) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            restoreCategoryVolumes(minecraft);
            stopAll();
            return;
        }

        switch (cue) {
            case QUESTION_PRIMARY_LOOP -> toggleLoop(cue, ModSounds.MOB_QUESTION_PRIMARY.get(), active, 0.68F, 1.0F);
            case QUESTION_REALITY_BEND_LOOP -> toggleLoop(cue, ModSounds.MOB_QUESTION_REALITY_BEND.get(), active, 0.28F, 1.0F);
            case DEBRIS_ORBIT_LOOP -> toggleLoop(cue, ModSounds.MOB_DEBRIS_ORBIT_LOOP.get(), active, 0.28F, 0.98F);
            case PERCEPTUAL_DAMPEN_LOOP -> toggleLoop(cue, ModSounds.MOB_PERCEPTUAL_DAMPENING.get(), active, 0.18F, 0.96F);
            case TELEKINETIC_GRAB -> playOneShot(ModSounds.MOB_TELEKINETIC_GRAB.get(), 0.72F, 1.0F);
            case PSYCHIC_IMPLOSION -> playOneShot(ModSounds.MOB_PSYCHIC_IMPLOSION.get(), 0.98F, 0.98F);
            case REALITY_DIM -> playOneShot(ModSounds.MOB_REALITY_DIMMING.get(), 0.90F, 0.94F);
            case PSYCHIC_SHOCKWAVE -> playOneShot(ModSounds.MOB_PSYCHIC_SHOCKWAVE.get(), 1.00F, 0.98F);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            restoreCategoryVolumes(minecraft);
            stopAll();
            return;
        }

        updateMix(minecraft);
    }

    private static void updateMix(Minecraft minecraft) {
        AudioMixState mix = readMixState(minecraft);
        float burst = mix.hundredBurst();
        float questionLayer = mix.questionLayer();
        float pressure = mix.pressure();
        float accent = mix.cinematicAccent();

        for (Map.Entry<MobAudioCue, MobLoopSound> entry : ACTIVE_LOOPS.entrySet()) {
            MobLoopSound loop = entry.getValue();
            if (loop == null || loop.isStopped()) {
                continue;
            }
            float volume = getLoopVolume(entry.getKey(), pressure, burst, questionLayer, accent, mix.question());
            float pitch = getLoopPitch(entry.getKey(), burst, questionLayer, accent, mix.question());
            loop.setTarget(volume, pitch);
        }

        if (mix.mobActive() || burst > 0.01F || questionLayer > 0.01F || accent > 0.01F) {
            float ambientFactor = Mth.clamp(1.0F - (pressure * 0.22F) - (burst * 0.18F) - (questionLayer * 0.42F) - (accent * 0.20F), 0.16F, 1.0F);
            float weatherFactor = Mth.clamp(1.0F - (pressure * 0.16F) - (burst * 0.14F) - (questionLayer * 0.48F) - (accent * 0.24F), 0.14F, 1.0F);
            float blocksFactor = Mth.clamp(1.0F - (pressure * 0.08F) - (burst * 0.10F) - (questionLayer * 0.22F) - (accent * 0.16F), 0.42F, 1.0F);
            applyCategoryDuck(minecraft, SoundSource.AMBIENT, ambientFactor);
            applyCategoryDuck(minecraft, SoundSource.WEATHER, weatherFactor);
            applyCategoryDuck(minecraft, SoundSource.BLOCKS, blocksFactor);
        } else {
            restoreCategoryVolumes(minecraft);
        }
    }

    private static AudioMixState readMixState(Minecraft minecraft) {
        boolean mobActive = false;
        boolean question = false;
        boolean hundred = false;
        float pressure = 0.0F;

        LazyOptional<IMobPlayerData> optional = minecraft.player.getCapability(MobCapabilities.MOB_PLAYER_DATA);
        if (optional.isPresent()) {
            final boolean[] activeRef = {false};
            final boolean[] questionRef = {false};
            final boolean[] hundredRef = {false};
            final float[] pressureRef = {0.0F};
            optional.ifPresent(data -> {
                activeRef[0] = data.isMobActive();
                questionRef[0] = data.getMode() == MobPowerMode.QUESTION;
                hundredRef[0] = data.getMode() == MobPowerMode.HUNDRED;
                if (data.getMode() == MobPowerMode.QUESTION) {
                    pressureRef[0] = 1.0F;
                } else if (data.getMode() == MobPowerMode.HUNDRED) {
                    pressureRef[0] = 0.92F;
                } else {
                    pressureRef[0] = Mth.clamp((data.getPercent() - 4.0F) / 96.0F, 0.0F, 0.86F);
                }
            });
            mobActive = activeRef[0];
            question = questionRef[0];
            hundred = hundredRef[0];
            pressure = pressureRef[0];
        }

        pressure = Math.max(pressure, MobPresenceOverlay.getCurrentPressure(0.0F));
        return new AudioMixState(
                mobActive,
                question,
                hundred,
                pressure,
                MobTransformationOverlay.getHundredBurstStrength(0.0F),
                MobTransformationOverlay.getQuestionLayerStrength(0.0F),
                MobCinematicEffects.getAudioAccent(0.0F)
        );
    }

    private static float getLoopVolume(MobAudioCue cue, float pressure, float burst, float questionLayer, float accent, boolean question) {
        return switch (cue) {
            case QUESTION_PRIMARY_LOOP -> 0.60F + (questionLayer * 0.28F) + (accent * 0.06F);
            case QUESTION_REALITY_BEND_LOOP -> 0.18F + (questionLayer * 0.18F) + (accent * 0.05F);
            case PERCEPTUAL_DAMPEN_LOOP -> 0.12F + (questionLayer * 0.14F) + (accent * 0.04F);
            case DEBRIS_ORBIT_LOOP -> {
                float value = 0.18F + (pressure * 0.14F) + (burst * 0.20F) + (accent * 0.12F);
                if (question) {
                    value -= 0.02F;
                }
                yield Mth.clamp(value, 0.14F, 0.42F);
            }
            default -> 0.25F;
        };
    }

    private static float getLoopPitch(MobAudioCue cue, float burst, float questionLayer, float accent, boolean question) {
        return switch (cue) {
            case QUESTION_PRIMARY_LOOP -> question ? 0.92F - (accent * 0.02F) : 1.0F;
            case QUESTION_REALITY_BEND_LOOP -> 0.94F - (questionLayer * 0.05F) - (accent * 0.02F);
            case PERCEPTUAL_DAMPEN_LOOP -> 0.92F - (questionLayer * 0.04F) - (accent * 0.02F);
            case DEBRIS_ORBIT_LOOP -> 0.98F - (questionLayer * 0.03F) + (burst * 0.02F) - (accent * 0.02F);
            default -> 1.0F;
        };
    }

    private static void applyCategoryDuck(Minecraft minecraft, SoundSource source, float factor) {
        float base = minecraft.options.getSoundSourceVolume(source);
        float desired = Mth.clamp(base * factor, 0.0F, 1.0F);
        Float applied = APPLIED_CATEGORY_VOLUMES.get(source);
        if (applied != null && Math.abs(applied - desired) <= 0.01F) {
            return;
        }

        minecraft.getSoundManager().updateSourceVolume(source, desired);
        APPLIED_CATEGORY_VOLUMES.put(source, desired);
    }

    private static void restoreCategoryVolumes(Minecraft minecraft) {
        if (minecraft == null) {
            APPLIED_CATEGORY_VOLUMES.clear();
            return;
        }

        for (SoundSource source : APPLIED_CATEGORY_VOLUMES.keySet()) {
            minecraft.getSoundManager().updateSourceVolume(source, minecraft.options.getSoundSourceVolume(source));
        }
        APPLIED_CATEGORY_VOLUMES.clear();
    }

    private static void toggleLoop(MobAudioCue cue, SoundEvent soundEvent, boolean active, float volume, float pitch) {
        if (!active) {
            MobLoopSound loop = ACTIVE_LOOPS.remove(cue);
            if (loop != null) {
                loop.stopLoop();
            }
            return;
        }

        MobLoopSound existing = ACTIVE_LOOPS.get(cue);
        if (existing != null && !existing.isStopped()) {
            return;
        }

        MobLoopSound loop = new MobLoopSound(soundEvent, volume, pitch);
        ACTIVE_LOOPS.put(cue, loop);
        Minecraft.getInstance().getSoundManager().play(loop);
    }

    private static void playOneShot(SoundEvent soundEvent, float volume, float pitch) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(soundEvent, pitch, volume));
    }

    private static void stopAll() {
        for (MobLoopSound loop : ACTIVE_LOOPS.values()) {
            if (loop != null) {
                loop.stopLoop();
            }
        }
        ACTIVE_LOOPS.clear();
    }

    private record AudioMixState(boolean mobActive,
                                 boolean question,
                                 boolean hundred,
                                 float pressure,
                                 float hundredBurst,
                                 float questionLayer,
                                 float cinematicAccent) {}

    private static final class MobLoopSound extends AbstractTickableSoundInstance {

        private final float baseVolume;
        private final float basePitch;
        private float targetVolume;
        private float targetPitch;

        private MobLoopSound(SoundEvent soundEvent, float volume, float pitch) {
            super(soundEvent, SoundSource.PLAYERS, RandomSource.create());
            this.looping = true;
            this.delay = 0;
            this.baseVolume = volume;
            this.basePitch = pitch;
            this.targetVolume = volume;
            this.targetPitch = pitch;
            this.volume = volume;
            this.pitch = pitch;
            this.relative = true;
            this.attenuation = Attenuation.NONE;
        }

        @Override
        public void tick() {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player == null || minecraft.level == null) {
                stopLoop();
                return;
            }

            this.x = minecraft.player.getX();
            this.y = minecraft.player.getY();
            this.z = minecraft.player.getZ();
            this.volume = Mth.lerp(0.12F, this.volume, this.targetVolume);
            this.pitch = Mth.lerp(0.12F, this.pitch, this.targetPitch);
        }

        private void setTarget(float volume, float pitch) {
            this.targetVolume = Mth.clamp(volume, 0.0F, Math.max(1.0F, baseVolume + 0.4F));
            this.targetPitch = Mth.clamp(pitch, basePitch - 0.22F, basePitch + 0.12F);
        }

        private void stopLoop() {
            this.stop();
        }
    }
}