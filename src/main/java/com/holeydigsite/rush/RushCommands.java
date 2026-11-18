package com.holeydigsite.rush;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** {@code /holeydigsite rush start <minutes>}, {@code rush stop} and {@code rush status} (op level 2). */
public final class RushCommands {
    private RushCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("holeydigsite")
                .then(Commands.literal("rush").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("start")
                                .then(Commands.argument("minutes", IntegerArgumentType.integer(1, 10080))
                                        .executes(c -> start(c, IntegerArgumentType.getInteger(c, "minutes")))))
                        .then(Commands.literal("stop").executes(RushCommands::stop))
                        .then(Commands.literal("status").executes(RushCommands::status))));
    }

    private static int start(CommandContext<CommandSourceStack> c, int minutes) {
        GoldRush.start(c.getSource().getServer(), minutes);
        c.getSource().sendSuccess(() -> Component.translatable("command.holeydigsite.rush.started", minutes), true);
        return minutes;
    }

    private static int stop(CommandContext<CommandSourceStack> c) {
        boolean was = GoldRush.active(c.getSource().getServer());
        GoldRush.stop(c.getSource().getServer());
        c.getSource().sendSuccess(() -> Component.translatable(was ? "command.holeydigsite.rush.stopped" : "command.holeydigsite.rush.none"), true);
        return was ? 1 : 0;
    }

    private static int status(CommandContext<CommandSourceStack> c) {
        long left = GoldRush.remainingMillis(c.getSource().getServer(), GoldRush.now());
        if (left <= 0) {
            c.getSource().sendSuccess(() -> Component.translatable("command.holeydigsite.rush.none"), false);
            return 0;
        }
        long minutes = Math.max(1, (left + 59_999) / 60_000);
        c.getSource().sendSuccess(() -> Component.translatable("command.holeydigsite.rush.running", minutes), false);
        return (int) minutes;
    }
}
