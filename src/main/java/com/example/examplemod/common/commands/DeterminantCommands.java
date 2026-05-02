package com.example.examplemod.common.commands;

import com.example.examplemod.Determinant;
import com.example.examplemod.common.character.DeterminantCharacter;
import com.example.examplemod.common.character.PlayerCharacterState;
import com.example.examplemod.common.chara.CharaDialogueHandler;
import com.example.examplemod.common.chara.CharaDialogueTrigger;
import com.example.examplemod.common.chara.CharaExplosionService;
import com.example.examplemod.common.chara.CharaStyleHandler;
import com.example.examplemod.common.combat.PlayerLVHandler;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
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

        dispatcher.register(
                Commands.literal("det")
                        .then(Commands.literal("character")
                                .then(Commands.literal("get")
                                        .requires(source -> source.hasPermission(0))
                                        .executes(ctx -> {
                                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                                            ctx.getSource().sendSuccess(() -> Component.literal(
                                                    "Character: " + PlayerCharacterState.getSelected(player).id()
                                                            + (PlayerCharacterState.hasSelected(player) ? "" : " (not selected)")
                                            ), false);
                                            return 1;
                                        }))
                                .then(Commands.literal("reset")
                                        .requires(source -> source.hasPermission(2))
                                        .executes(ctx -> {
                                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                                            PlayerCharacterState.clearSelected(player);
                                            ctx.getSource().sendSuccess(() -> Component.literal("Character selection reset."), true);
                                            return 1;
                                        }))
                                .then(Commands.literal("set")
                                        .requires(source -> source.hasPermission(2))
                                        .then(Commands.argument("character", StringArgumentType.word())
                                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(new String[]{"chara", "none"}, builder))
                                                .executes(ctx -> {
                                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                                    DeterminantCharacter character = DeterminantCharacter.byId(StringArgumentType.getString(ctx, "character"));
                                                    if (character == DeterminantCharacter.MOB) {
                                                        ctx.getSource().sendFailure(Component.literal("Mob is locked."));
                                                        return 0;
                                                    }
                                                    PlayerCharacterState.setSelected(player, character);
                                                    PlayerCharacterState.applySelectionEffects(player);
                                                    ctx.getSource().sendSuccess(() -> Component.literal("Character set to " + character.id()), true);
                                                    return 1;
                                                }))))
                        .then(Commands.literal("explosion")
                                .requires(source -> source.hasPermission(2))
                                .then(Commands.literal("test")
                                        .then(Commands.argument("radius", IntegerArgumentType.integer(4, 32))
                                                .executes(ctx -> {
                                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                                    int radius = IntegerArgumentType.getInteger(ctx, "radius");
                                                    Vec3 center = player.getEyePosition().add(player.getLookAngle().scale(8.0D));
                                                    CharaExplosionService.fireGenericTest(player.serverLevel(), player, center, radius);
                                                    ctx.getSource().sendSuccess(() -> Component.literal("Spawned test explosion radius " + radius), false);
                                                    return radius;
                                                }))))
                        .then(Commands.literal("style")
                                .requires(source -> source.hasPermission(2))
                                .then(Commands.literal("set")
                                        .then(Commands.argument("value", IntegerArgumentType.integer(0, 100))
                                                .executes(ctx -> {
                                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                                    int value = IntegerArgumentType.getInteger(ctx, "value");
                                                    CharaStyleHandler.setStyle(player, value, "DEBUG");
                                                    ctx.getSource().sendSuccess(() -> Component.literal("Determination set to " + value), false);
                                                    return value;
                                                })))
                                .then(Commands.literal("add")
                                        .then(Commands.argument("value", IntegerArgumentType.integer(0, 100))
                                                .executes(ctx -> {
                                                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                                                    int value = IntegerArgumentType.getInteger(ctx, "value");
                                                    CharaStyleHandler.addStyle(player, value, "DEBUG");
                                                    ctx.getSource().sendSuccess(() -> Component.literal("Determination changed by " + value), false);
                                                    return value;
                                                }))))
                        .then(Commands.literal("dialogue")
                                .requires(source -> source.hasPermission(2))
                                .then(Commands.literal("debug")
                                        .executes(ctx -> {
                                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                                            CharaDialogueHandler.trySpeak(player, CharaDialogueTrigger.DEV_DEBUG, true);
                                            ctx.getSource().sendSuccess(() -> Component.literal("Sent debug Chara dialogue."), false);
                                            return 1;
                                        })))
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
