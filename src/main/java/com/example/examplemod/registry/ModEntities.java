package com.example.examplemod.registry;

import com.example.examplemod.Determinant;
import com.example.examplemod.entity.*;
import com.example.examplemod.entity.vfx.DeathRefusalVfxEntity;
import com.example.examplemod.mob.entity.MobDebrisEntity;
import com.example.examplemod.mob.entity.MobMacroChunkEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModEntities {

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Determinant.MODID);

    public static final RegistryObject<EntityType<SpecialHellZoneEntity>> SPECIAL_HELL_ZONE =
            ENTITY_TYPES.register("special_hell_zone",
                    () -> EntityType.Builder
                            .<SpecialHellZoneEntity>of(SpecialHellZoneEntity::new, MobCategory.MISC)
                            .sized(16.0F, 1.0F)
                            .clientTrackingRange(128)
                            .updateInterval(1)
                            .build(new ResourceLocation(Determinant.MODID, "special_hell_zone").toString())
            );

    public static final RegistryObject<EntityType<RiftSeamEntity>> RIFT_SEAM =
            ENTITY_TYPES.register("rift_seam",
                    () -> EntityType.Builder
                            .<RiftSeamEntity>of(RiftSeamEntity::new, MobCategory.MISC)
                            .sized(0.1F, 0.1F)
                            .clientTrackingRange(128)
                            .updateInterval(1)
                            .build(new ResourceLocation(Determinant.MODID, "rift_seam").toString())
            );

    public static final RegistryObject<EntityType<VoidRingEntity>> VOID_RING =
            ENTITY_TYPES.register("void_ring",
                    () -> EntityType.Builder
                            .<VoidRingEntity>of(VoidRingEntity::new, MobCategory.MISC)
                            .sized(0.1F, 0.1F)
                            .clientTrackingRange(128)
                            .updateInterval(1)
                            .build(new ResourceLocation(Determinant.MODID, "void_ring").toString())
            );

    public static final RegistryObject<EntityType<KnifeActorEntity>> KNIFE_ACTOR =
            ENTITY_TYPES.register("knife_actor",
                    () -> EntityType.Builder
                            .<KnifeActorEntity>of(KnifeActorEntity::new, MobCategory.MISC)
                            .sized(1.0F, 1.0F)
                            .clientTrackingRange(64)
                            .updateInterval(1)
                            .build(new ResourceLocation(Determinant.MODID, "knife_actor").toString())
            );

    public static final RegistryObject<EntityType<GrabAnchorEntity>> GRAB_ANCHOR =
            ENTITY_TYPES.register("grab_anchor",
                    () -> EntityType.Builder
                            .<GrabAnchorEntity>of(GrabAnchorEntity::new, MobCategory.MISC)
                            .sized(0.1F, 0.1F)
                            .clientTrackingRange(64)
                            .updateInterval(1)
                            .build(new ResourceLocation(Determinant.MODID, "grab_anchor").toString())
            );

    public static final RegistryObject<EntityType<KnifeSlashVfxEntity>> KNIFE_SLASH_VFX =
            ENTITY_TYPES.register("knife_slash_vfx",
                    () -> EntityType.Builder
                            .<KnifeSlashVfxEntity>of(KnifeSlashVfxEntity::new, MobCategory.MISC)
                            .sized(1.5F, 1.5F)
                            .clientTrackingRange(128)
                            .updateInterval(1)
                            .build(new ResourceLocation(Determinant.MODID, "knife_slash_vfx").toString())
            );

    public static final RegistryObject<EntityType<DeathRefusalVfxEntity>> DEATH_REFUSAL_VFX =
            ENTITY_TYPES.register("death_refusal_vfx",
                    () -> EntityType.Builder
                            .<DeathRefusalVfxEntity>of(DeathRefusalVfxEntity::new, MobCategory.MISC)
                            .sized(0.1F, 0.1F)
                            .clientTrackingRange(128)
                            .updateInterval(1)
                            .build(new ResourceLocation(Determinant.MODID, "death_refusal_vfx").toString())
            );

    public static final RegistryObject<EntityType<MobDebrisEntity>> MOB_DEBRIS =
            ENTITY_TYPES.register("mob_debris",
                    () -> EntityType.Builder
                            .<MobDebrisEntity>of(MobDebrisEntity::new, MobCategory.MISC)
                            .sized(0.98F, 0.98F)
                            .clientTrackingRange(320)
                            .updateInterval(1)
                            .build(new ResourceLocation(Determinant.MODID, "mob_debris").toString())
            );

    public static final RegistryObject<EntityType<MobMacroChunkEntity>> MOB_MACRO_CHUNK =
            ENTITY_TYPES.register("mob_macro_chunk",
                    () -> EntityType.Builder
                            .<MobMacroChunkEntity>of(MobMacroChunkEntity::new, MobCategory.MISC)
                            .sized(2.5F, 2.5F)
                            .clientTrackingRange(640)
                            .updateInterval(1)
                            .build(new ResourceLocation(Determinant.MODID, "mob_macro_chunk").toString())
            );

    public static void register(IEventBus modEventBus) {
        ENTITY_TYPES.register(modEventBus);
    }
}
