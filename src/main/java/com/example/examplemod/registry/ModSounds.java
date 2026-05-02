package com.example.examplemod.registry;

import com.example.examplemod.Determinant;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModSounds {

    private ModSounds() {}

    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, Determinant.MODID);

    public static final RegistryObject<SoundEvent> SPECIAL_HELL_CHARGE =
            register("special_hell_charge");

    public static final RegistryObject<SoundEvent> SPECIAL_HELL_AMBIENCE =
            register("special_hell_ambience");

    public static final RegistryObject<SoundEvent> SPECIAL_HELL_EXPLOSION =
            register("special_hell_explosion");

    public static final RegistryObject<SoundEvent> SPECIAL_HELL =
            register("special_hell");

    public static final RegistryObject<SoundEvent> TALK_BEEP =
            register("talk.beep");

    public static final RegistryObject<SoundEvent> DEATH_REFUSAL_THEME =
            register("death_refusal_theme");

    public static final RegistryObject<SoundEvent> MOB_QUESTION_PRIMARY =
            register("mob_question_primary");

    public static final RegistryObject<SoundEvent> MOB_QUESTION_REALITY_BEND =
            register("mob_question_reality_bend");

    public static final RegistryObject<SoundEvent> MOB_DEBRIS_ORBIT_LOOP =
            register("mob_debris_orbit_loop");

    public static final RegistryObject<SoundEvent> MOB_PSYCHIC_IMPLOSION =
            register("mob_psychic_implosion");

    public static final RegistryObject<SoundEvent> MOB_TELEKINETIC_GRAB =
            register("mob_telekinetic_grab");

    public static final RegistryObject<SoundEvent> MOB_REALITY_DIMMING =
            register("mob_reality_dimming");

    public static final RegistryObject<SoundEvent> MOB_PSYCHIC_SHOCKWAVE =
            register("mob_psychic_shockwave");

    public static final RegistryObject<SoundEvent> MOB_PERCEPTUAL_DAMPENING =
            register("mob_perceptual_dampening");

    private static RegistryObject<SoundEvent> register(String id) {
        return SOUNDS.register(id, () ->
                SoundEvent.createVariableRangeEvent(new ResourceLocation(Determinant.MODID, id))
        );
    }

    public static void register(IEventBus bus) {
        SOUNDS.register(bus);
    }
}
