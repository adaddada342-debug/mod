package com.example.examplemod.registry;

import com.example.examplemod.Determinant;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public class ModItems {

    // Main item registry for this mod
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(Registries.ITEM, Determinant.MODID);

    // ============================
    //          ITEMS
    // ============================

    // Real Knife item – basic version (we can swap to a custom class later)
    public static final RegistryObject<Item> REAL_KNIFE =
            ITEMS.register("real_knife", () ->
                    new Item(new Item.Properties()
                            .stacksTo(1)    // only 1 per stack
                            .durability(250) // has durability; change/remove if you want
                    )
            );

    // ============================
    //      REGISTER HOOK
    // ============================

    /**
     * Call this from your main mod class constructor:
     *
     * public Determinant() {
     *     IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
     *     ModItems.register(modEventBus);
     * }
     */
    public static void register(IEventBus eventBus) {
        ITEMS.register(eventBus);
    }
}
