package com.example.examplemod.mob.client.fx;

import com.example.examplemod.Determinant;
import com.example.examplemod.client.fx.ClientImpactFX;
import com.example.examplemod.mob.fx.MobCinematicEvent;
import com.example.examplemod.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class MobCinematicEffects {

    private static float previousYawKick;
    private static float yawKick;
    private static float previousPitchKick;
    private static float pitchKick;
    private static float previousRollKick;
    private static float rollKick;
    private static float previousOverlayShock;
    private static float overlayShock;
    private static float previousHudShock;
    private static float hudShock;
    private static float previousAudioAccent;
    private static float audioAccent;
    private static QuestionPhaseView questionPhaseView = QuestionPhaseView.NONE;
    private static float previousQuestionPhasePulse;
    private static float questionPhasePulse;
    private static long lastAccentMs;

    private MobCinematicEffects() {}

    public static void trigger(MobCinematicEvent event, float intensity) {
        float clamped = Mth.clamp(intensity, 0.12F, 1.45F);
        switch (event) {
            case GRAB_CATCH -> {
                addImpulse(0.16F, -0.12F, 0.04F, 0.18F, 0.12F, 0.16F);
                playAccent(ModSounds.MOB_TELEKINETIC_GRAB.get(), 0.38F + (clamped * 0.16F), 1.08F - (clamped * 0.08F));
            }
            case GRAB_THROW -> {
                addImpulse(0.24F, -0.16F, 0.06F, 0.20F, 0.16F, 0.18F);
                ClientImpactFX.trigger(0.26F + (clamped * 0.18F), 3, 0);
                playAccent(ModSounds.MOB_TELEKINETIC_GRAB.get(), 0.34F + (clamped * 0.18F), 0.88F - (clamped * 0.10F));
            }
            case GRAB_SLAM -> {
                addImpulse(0.18F, 0.22F, 0.12F, 0.24F, 0.22F, 0.16F);
                playAccent(ModSounds.MOB_PSYCHIC_SHOCKWAVE.get(), 0.32F + (clamped * 0.16F), 0.88F - (clamped * 0.12F));
            }
            case GRAB_SLAM_IMPACT -> {
                addImpulse(0.40F, 0.52F, 0.18F, 0.46F, 0.34F, 0.30F);
                ClientImpactFX.trigger(0.48F + (clamped * 0.34F), 5, 1);
                playAccent(ModSounds.MOB_PSYCHIC_SHOCKWAVE.get(), 0.48F + (clamped * 0.24F), 0.82F - (clamped * 0.10F));
            }
            case CRUSH_WINDUP -> {
                addImpulse(0.08F, 0.12F, 0.02F, 0.18F, 0.12F, 0.12F);
                playAccent(ModSounds.MOB_TELEKINETIC_GRAB.get(), 0.28F + (clamped * 0.14F), 0.72F - (clamped * 0.12F));
            }
            case CRUSH_SNAP -> {
                addImpulse(0.34F, 0.32F, 0.10F, 0.34F, 0.24F, 0.22F);
                ClientImpactFX.trigger(0.36F + (clamped * 0.30F), 4, 1);
                playAccent(ModSounds.MOB_PSYCHIC_SHOCKWAVE.get(), 0.40F + (clamped * 0.22F), 0.72F - (clamped * 0.10F));
            }
            case REPULSION_CHARGE -> {
                addImpulse(0.10F, -0.08F, 0.04F, 0.20F, 0.16F, 0.14F);
                playAccent(ModSounds.MOB_REALITY_DIMMING.get(), 0.24F + (clamped * 0.12F), 1.06F - (clamped * 0.08F));
            }
            case REPULSION_RELEASE -> {
                addImpulse(0.56F, -0.24F, 0.16F, 0.42F, 0.34F, 0.26F);
                ClientImpactFX.trigger(0.55F + (clamped * 0.34F), 6, 1);
                playAccent(ModSounds.MOB_PSYCHIC_SHOCKWAVE.get(), 0.56F + (clamped * 0.26F), 0.96F - (clamped * 0.08F));
            }
            case IMPLOSION_START -> {
                addImpulse(0.12F, 0.08F, 0.08F, 0.26F, 0.20F, 0.22F);
                playAccent(ModSounds.MOB_PSYCHIC_IMPLOSION.get(), 0.42F + (clamped * 0.18F), 0.94F - (clamped * 0.06F));
            }
            case IMPLOSION_CLIMAX -> {
                addImpulse(0.44F, 0.18F, 0.20F, 0.46F, 0.32F, 0.28F);
                ClientImpactFX.trigger(0.52F + (clamped * 0.34F), 6, 1);
                playAccent(ModSounds.MOB_PSYCHIC_IMPLOSION.get(), 0.54F + (clamped * 0.22F), 0.76F - (clamped * 0.08F));
            }
            case BARRAGE_HIT -> {
                addImpulse(0.10F, 0.08F, 0.04F, 0.12F, 0.10F, 0.08F);
                playAccent(ModSounds.MOB_TELEKINETIC_GRAB.get(), 0.16F + (clamped * 0.08F), 1.16F - (clamped * 0.04F));
            }
            case BARRAGE_FINISH -> {
                addImpulse(0.32F, 0.18F, 0.12F, 0.32F, 0.24F, 0.18F);
                ClientImpactFX.trigger(0.34F + (clamped * 0.20F), 4, 1);
                playAccent(ModSounds.MOB_PSYCHIC_SHOCKWAVE.get(), 0.28F + (clamped * 0.16F), 1.06F - (clamped * 0.10F));
            }
            case TERRAIN_TEAR -> {
                addImpulse(0.38F, 0.26F, 0.14F, 0.34F, 0.24F, 0.22F);
                ClientImpactFX.trigger(0.34F + (clamped * 0.22F), 5, 0);
                playAccent(ModSounds.MOB_TELEKINETIC_GRAB.get(), 0.50F + (clamped * 0.22F), 0.70F - (clamped * 0.10F));
            }
            case TERRAIN_LAUNCH -> {
                addImpulse(0.44F, -0.18F, 0.12F, 0.28F, 0.22F, 0.20F);
                ClientImpactFX.trigger(0.32F + (clamped * 0.20F), 4, 0);
                playAccent(ModSounds.MOB_PSYCHIC_SHOCKWAVE.get(), 0.40F + (clamped * 0.22F), 0.92F - (clamped * 0.08F));
            }
            case TERRAIN_IMPACT -> {
                addImpulse(0.62F, 0.40F, 0.22F, 0.54F, 0.42F, 0.34F);
                ClientImpactFX.trigger(0.72F + (clamped * 0.28F), 8, 1);
                playAccent(ModSounds.MOB_PSYCHIC_SHOCKWAVE.get(), 0.62F + (clamped * 0.28F), 0.76F - (clamped * 0.08F));
            }
            case HUNDRED_ENTRY -> addImpulse(0.58F, -0.22F, 0.18F, 0.52F, 0.40F, 0.30F);
            case HUNDRED_STILLNESS -> {
                addImpulse(0.18F, -0.06F, 0.12F, 0.36F, 0.28F, 0.26F);
                playAccent(ModSounds.MOB_REALITY_DIMMING.get(), 0.46F + (clamped * 0.12F), 0.74F - (clamped * 0.06F));
            }
            case HUNDRED_SURGE -> {
                addImpulse(0.62F, -0.18F, 0.22F, 0.64F, 0.50F, 0.42F);
                ClientImpactFX.trigger(0.62F + (clamped * 0.24F), 7, 1);
                playAccent(ModSounds.MOB_TELEKINETIC_GRAB.get(), 0.62F + (clamped * 0.18F), 0.64F - (clamped * 0.08F));
            }
            case HUNDRED_REVEAL -> {
                addImpulse(0.74F, -0.12F, 0.28F, 0.78F, 0.60F, 0.52F);
                ClientImpactFX.trigger(0.80F + (clamped * 0.24F), 10, 1);
                playAccent(ModSounds.MOB_PSYCHIC_SHOCKWAVE.get(), 0.72F + (clamped * 0.20F), 0.70F - (clamped * 0.08F));
            }
            case QUESTION_ENTRY -> {
                setQuestionPhase(QuestionPhaseView.PRESSURE, 1.0F);
                addImpulse(0.36F, 0.08F, 0.24F, 0.54F, 0.42F, 0.38F);
                playAccent(ModSounds.MOB_REALITY_DIMMING.get(), 0.60F + (clamped * 0.18F), 0.78F - (clamped * 0.08F));
            }
            case QUESTION_STILLNESS -> {
                setQuestionPhase(QuestionPhaseView.PRESSURE, clamped);
                addImpulse(0.26F, 0.02F, 0.28F, 0.50F, 0.36F, 0.40F);
                playAccent(ModSounds.MOB_REALITY_DIMMING.get(), 0.54F + (clamped * 0.14F), 0.62F - (clamped * 0.06F));
            }
            case QUESTION_PRESSURE -> {
                setQuestionPhase(QuestionPhaseView.PRESSURE, clamped);
                addImpulse(0.20F, 0.04F, 0.16F, 0.26F, 0.18F, 0.24F);
                playAccent(ModSounds.MOB_REALITY_DIMMING.get(), 0.28F + (clamped * 0.10F), 0.86F - (clamped * 0.06F));
            }
            case QUESTION_GRAVITY_FAIL -> {
                setQuestionPhase(QuestionPhaseView.EXTRACTION_SURGE, clamped);
                addImpulse(0.38F, 0.12F, 0.30F, 0.58F, 0.42F, 0.46F);
                ClientImpactFX.trigger(0.52F + (clamped * 0.18F), 7, 1);
                playAccent(ModSounds.MOB_PSYCHIC_IMPLOSION.get(), 0.56F + (clamped * 0.14F), 0.62F - (clamped * 0.06F));
            }
            case QUESTION_EXTRACTION_SURGE -> {
                setQuestionPhase(QuestionPhaseView.EXTRACTION_SURGE, clamped);
                addImpulse(0.32F, 0.14F, 0.20F, 0.36F, 0.26F, 0.28F);
                playAccent(ModSounds.MOB_TELEKINETIC_GRAB.get(), 0.34F + (clamped * 0.12F), 0.74F - (clamped * 0.10F));
            }
            case QUESTION_CATASTROPHIC_CONTROL -> {
                setQuestionPhase(QuestionPhaseView.CATASTROPHIC_CONTROL, clamped);
                addImpulse(0.48F, 0.18F, 0.26F, 0.52F, 0.40F, 0.40F);
                ClientImpactFX.trigger(0.46F + (clamped * 0.22F), 6, 1);
                playAccent(ModSounds.MOB_PSYCHIC_SHOCKWAVE.get(), 0.52F + (clamped * 0.18F), 0.70F - (clamped * 0.08F));
            }
            case QUESTION_REVEAL -> {
                setQuestionPhase(QuestionPhaseView.CATASTROPHIC_CONTROL, clamped);
                addImpulse(0.76F, 0.20F, 0.34F, 0.84F, 0.64F, 0.58F);
                ClientImpactFX.trigger(0.82F + (clamped * 0.22F), 10, 1);
                playAccent(ModSounds.MOB_PSYCHIC_SHOCKWAVE.get(), 0.78F + (clamped * 0.18F), 0.60F - (clamped * 0.06F));
            }
            case QUESTION_AFTERMATH -> {
                setQuestionPhase(QuestionPhaseView.AFTERMATH, clamped);
                addImpulse(0.18F, -0.06F, 0.10F, 0.24F, 0.16F, 0.20F);
                playAccent(ModSounds.MOB_PSYCHIC_IMPLOSION.get(), 0.24F + (clamped * 0.10F), 0.72F - (clamped * 0.06F));
            }
            case QUESTION_END -> resetQuestionPhase();
        }
    }

    public static float getCameraYawKick(float partialTick) {
        return Mth.lerp(partialTick, previousYawKick, yawKick);
    }

    public static float getCameraPitchKick(float partialTick) {
        return Mth.lerp(partialTick, previousPitchKick, pitchKick);
    }

    public static float getCameraRollKick(float partialTick) {
        return Mth.lerp(partialTick, previousRollKick, rollKick);
    }

    public static float getOverlayShock(float partialTick) {
        return Mth.lerp(partialTick, previousOverlayShock, overlayShock);
    }

    public static float getHudShock(float partialTick) {
        return Mth.lerp(partialTick, previousHudShock, hudShock);
    }

    public static float getAudioAccent(float partialTick) {
        return Mth.lerp(partialTick, previousAudioAccent, audioAccent);
    }

    public static QuestionPhaseView getQuestionPhaseView() {
        return questionPhaseView;
    }

    public static float getQuestionPhasePulse(float partialTick) {
        return Mth.lerp(partialTick, previousQuestionPhasePulse, questionPhasePulse);
    }

    public static void clearQuestionPhase() {
        resetQuestionPhase();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            reset();
            return;
        }

        previousYawKick = yawKick;
        previousPitchKick = pitchKick;
        previousRollKick = rollKick;
        previousOverlayShock = overlayShock;
        previousHudShock = hudShock;
        previousAudioAccent = audioAccent;
        previousQuestionPhasePulse = questionPhasePulse;

        yawKick *= 0.70F;
        pitchKick *= 0.70F;
        rollKick *= 0.72F;
        overlayShock *= 0.88F;
        hudShock *= 0.86F;
        audioAccent *= 0.88F;
        questionPhasePulse *= 0.92F;

        if (Math.abs(yawKick) < 0.002F) {
            yawKick = 0.0F;
        }
        if (Math.abs(pitchKick) < 0.002F) {
            pitchKick = 0.0F;
        }
        if (Math.abs(rollKick) < 0.002F) {
            rollKick = 0.0F;
        }
        if (overlayShock < 0.01F) {
            overlayShock = 0.0F;
        }
        if (hudShock < 0.01F) {
            hudShock = 0.0F;
        }
        if (audioAccent < 0.01F) {
            audioAccent = 0.0F;
        }
        if (questionPhasePulse < 0.01F) {
            questionPhasePulse = 0.0F;
        }
    }

    private static void addImpulse(float yaw, float pitch, float roll, float overlay, float hud, float audio) {
        yawKick += yaw;
        pitchKick += pitch;
        rollKick += roll;
        overlayShock = Math.max(overlayShock, overlay);
        hudShock = Math.max(hudShock, hud);
        audioAccent = Math.max(audioAccent, audio);
    }

    private static void setQuestionPhase(QuestionPhaseView phaseView, float strength) {
        questionPhaseView = phaseView;
        questionPhasePulse = Math.max(questionPhasePulse, Mth.clamp(0.42F + (strength * 0.36F), 0.0F, 1.0F));
        overlayShock = Math.max(overlayShock, 0.18F + (strength * 0.18F));
        hudShock = Math.max(hudShock, 0.14F + (strength * 0.12F));
        audioAccent = Math.max(audioAccent, 0.18F + (strength * 0.16F));
    }

    private static void resetQuestionPhase() {
        questionPhaseView = QuestionPhaseView.NONE;
        questionPhasePulse = 0.0F;
        previousQuestionPhasePulse = 0.0F;
    }

    private static void playAccent(SoundEvent soundEvent, float volume, float pitch) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || soundEvent == null) {
            return;
        }

        long now = System.currentTimeMillis();
        if ((now - lastAccentMs) < 55L) {
            return;
        }
        lastAccentMs = now;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(soundEvent, Mth.clamp(pitch, 0.55F, 1.30F), Mth.clamp(volume, 0.0F, 1.0F)));
    }

    private static void reset() {
        previousYawKick = 0.0F;
        yawKick = 0.0F;
        previousPitchKick = 0.0F;
        pitchKick = 0.0F;
        previousRollKick = 0.0F;
        rollKick = 0.0F;
        previousOverlayShock = 0.0F;
        overlayShock = 0.0F;
        previousHudShock = 0.0F;
        hudShock = 0.0F;
        previousAudioAccent = 0.0F;
        audioAccent = 0.0F;
        resetQuestionPhase();
        lastAccentMs = 0L;
    }

    public enum QuestionPhaseView {
        NONE,
        PRESSURE,
        EXTRACTION_SURGE,
        CATASTROPHIC_CONTROL,
        AFTERMATH
    }
}