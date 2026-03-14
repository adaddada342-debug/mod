package com.example.examplemod.mob.command;

import com.example.examplemod.Determinant;
import com.example.examplemod.mob.server.MobPercentageSystem;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MobPercentCommands {

    private MobPercentCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

        dispatcher.register(
                Commands.literal("mob_percent")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("set")
                                .then(Commands.argument("value", IntegerArgumentType.integer(0, 100))
                                        .executes(ctx -> {
                                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                                            int value = IntegerArgumentType.getInteger(ctx, "value");
                                            MobPercentageSystem.setPercent(player, value);
                                            ctx.getSource().sendSuccess(() -> Component.literal("Mob percent set to " + value + "%"), true);
                                            return value;
                                        })))
                        .then(Commands.literal("add")
                                .then(Commands.argument("value", IntegerArgumentType.integer(-100, 100))
                                        .executes(ctx -> {
                                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                                            int value = IntegerArgumentType.getInteger(ctx, "value");
                                            MobPercentageSystem.addPercent(player, value);
                                            ctx.getSource().sendSuccess(() -> Component.literal("Mob percent changed by " + value), true);
                                            return 1;
                                        })))
                        .then(Commands.literal("reset")
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    MobPercentageSystem.reset(player);
                                    ctx.getSource().sendSuccess(() -> Component.literal("Mob percent reset"), true);
                                    return 1;
                                }))
                        .then(Commands.literal("100")
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    MobPercentageSystem.forceHundred(player);
                                    ctx.getSource().sendSuccess(() -> Component.literal("Mob forced to 100%"), true);
                                    return 1;
                                }))
                        .then(Commands.literal("question")
                                .executes(ctx -> {
                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                    MobPercentageSystem.enterQuestionMode(player);
                                    ctx.getSource().sendSuccess(() -> Component.literal("Mob forced into ??? mode"), true);
                                    return 1;
                                }))
        );
    }
}
