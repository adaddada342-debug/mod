package com.example.examplemod.mob.command;

import com.example.examplemod.Determinant;
import com.example.examplemod.mob.quality.MobQualityPreset;
import com.example.examplemod.mob.server.MobStateAccess;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Arrays;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MobQualityCommands {

    private static final SuggestionProvider<CommandSourceStack> PRESET_SUGGESTIONS =
            (context, builder) -> SharedSuggestionProvider.suggest(
                    Arrays.stream(MobQualityPreset.values()).map(MobQualityPreset::getSerializedName),
                    builder
            );

    private MobQualityCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

        dispatcher.register(
                Commands.literal("mob_quality")
                        .requires(source -> source.getEntity() instanceof ServerPlayer)
                        .executes(ctx -> showCurrentPreset(ctx.getSource()))
                        .then(Commands.argument("preset", StringArgumentType.word())
                                .suggests(PRESET_SUGGESTIONS)
                                .executes(ctx -> setPreset(
                                        ctx.getSource(),
                                        MobQualityPreset.byName(StringArgumentType.getString(ctx, "preset"))
                                )))
        );
    }

    private static int showCurrentPreset(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        MobStateAccess.get(player).ifPresent(data ->
                source.sendSuccess(() -> Component.literal("Current Mob quality preset: " + data.getQualityPreset().getSerializedName()), false)
        );
        return 1;
    }

    private static int setPreset(CommandSourceStack source, MobQualityPreset preset) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        MobStateAccess.get(player).ifPresent(data -> {
            data.setQualityPreset(preset);
            data.markDirty();
            MobStateAccess.sync(player);
            source.sendSuccess(() -> Component.literal("Mob quality preset set to " + preset.getSerializedName()), false);
        });
        return 1;
    }
}