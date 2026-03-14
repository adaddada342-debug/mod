package com.example.examplemod.common.commands;

import com.example.examplemod.Determinant;
import com.example.examplemod.common.combat.PlayerLVHandler;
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
public class DeterminantCommands {

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

        // ==========================
        // /setlove <value>
        // ==========================
        dispatcher.register(
                Commands.literal("setlove")
                        .requires(source -> source.hasPermission(2)) // OP only
                        .then(Commands.argument("value", IntegerArgumentType.integer(0))
                                .executes(ctx -> {
                                    int value = IntegerArgumentType.getInteger(ctx, "value");
                                    ServerPlayer player = ctx.getSource().getPlayer();
                                    if (player == null) return 0;

                                    setLove(player, value);

                                    ctx.getSource().sendSuccess(
                                            () -> Component.literal("Set LOVE to " + value),
                                            true
                                    );
                                    return value;
                                }))
        );

        // ==========================
        // /addlove <delta>
        // ==========================
        dispatcher.register(
                Commands.literal("addlove")
                        .requires(source -> source.hasPermission(2)) // OP only
                        .then(Commands.argument("delta", IntegerArgumentType.integer(-1000, 1000))
                                .executes(ctx -> {
                                    int delta = IntegerArgumentType.getInteger(ctx, "delta");
                                    ServerPlayer player = ctx.getSource().getPlayer();
                                    if (player == null) return 0;

                                    int newLove = addLove(player, delta);

                                    ctx.getSource().sendSuccess(
                                            () -> Component.literal(
                                                    "Changed LOVE by " + delta + " → now " + newLove),
                                            true
                                    );
                                    return newLove;
                                }))
        );
    }

    // ==========================
    // LOVE helpers using LV API
    // ==========================

    private static void setLove(ServerPlayer player, int value) {
        if (value < 0) value = 0;
        PlayerLVHandler.setLV(player, value);
    }

    private static int addLove(ServerPlayer player, int delta) {
        int current = PlayerLVHandler.getLV(player);
        int updated = current + delta;
        if (updated < 0) updated = 0;

        PlayerLVHandler.setLV(player, updated);
        return updated;
    }
}
