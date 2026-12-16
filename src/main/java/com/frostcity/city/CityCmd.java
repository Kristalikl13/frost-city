package com.frostcity.city;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Locale;

/** /city (и /город): основать город, назначить распорядителя, скорость времени, температура, сводка. */
public final class CityCmd {
    private CityCmd() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        LiteralCommandNode<CommandSourceStack> root = d.register(Commands.literal("city")
                .executes(CityCmd::info)
                .then(Commands.literal("info").executes(CityCmd::info))
                .then(Commands.literal("found").requires(s -> s.hasPermission(2))
                        .executes(c -> found(c, 4))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(2, 7)).executes(c -> found(c, IntegerArgumentType.getInteger(c, "radius")))))
                .then(Commands.literal("steward").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.player()).executes(CityCmd::steward)))
                .then(Commands.literal("speed").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("x", DoubleArgumentType.doubleArg(0, 100000)).executes(c -> {
                            City city = City.get(c.getSource().getServer());
                            city.speed = DoubleArgumentType.getDouble(c, "x");
                            city.setDirty();
                            c.getSource().sendSuccess(() -> Component.literal("Скорость времени ×" + city.speed + " (неделя = " + fmtMs((long) (city.weekMs / Math.max(0.0001, city.speed))) + ")"), true);
                            return 1;
                        })))
                .then(Commands.literal("weeklength").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("minutes", DoubleArgumentType.doubleArg(1, 60 * 24 * 14)).executes(c -> {
                            City city = City.get(c.getSource().getServer());
                            city.weekMs = (long) (DoubleArgumentType.getDouble(c, "minutes") * 60_000);
                            city.setDirty();
                            c.getSource().sendSuccess(() -> Component.literal("Неделя длится " + fmtMs(city.weekMs)), true);
                            return 1;
                        })))
                .then(Commands.literal("nextweek").requires(s -> s.hasPermission(2)).executes(c -> {
                    City city = City.get(c.getSource().getServer());
                    city.weekFrac = 0.9999;
                    return 1;
                }))
                .then(Commands.literal("temp").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("t", DoubleArgumentType.doubleArg(-90, 20)).executes(c -> {
                            City city = City.get(c.getSource().getServer());
                            city.tempBase = DoubleArgumentType.getDouble(c, "t");
                            city.setDirty();
                            city.broadcast("На улице " + Math.round(city.temperature()) + "°", ChatFormatting.AQUA);
                            return 1;
                        })))
                .then(Commands.literal("give").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("res", StringArgumentType.word())
                                .suggests((c, b) -> { for (Res r : Res.values()) b.suggest(r.name().toLowerCase(Locale.ROOT)); return b.buildFuture(); })
                                .then(Commands.argument("n", DoubleArgumentType.doubleArg(-1e9, 1e9)).executes(c -> {
                                    City city = City.get(c.getSource().getServer());
                                    Res r = Res.valueOf(StringArgumentType.getString(c, "res").toUpperCase(Locale.ROOT));
                                    city.stock[r.ordinal()] = Math.max(0, city.stock[r.ordinal()] + DoubleArgumentType.getDouble(c, "n"));
                                    city.setDirty();
                                    return 1;
                                }))))
                .then(Commands.literal("budget").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("blocks", IntegerArgumentType.integer(100, 200000)).executes(c -> {
                            Builder.BUDGET = IntegerArgumentType.getInteger(c, "blocks");
                            return 1;
                        }))));
        d.register(Commands.literal("город").executes(CityCmd::info).redirect(root));
    }

    static String fmtMs(long ms) {
        long m = ms / 60000;
        return m >= 120 ? (m / 60) + " ч " + (m % 60) + " мин" : m + " мин";
    }

    static int found(CommandContext<CommandSourceStack> c, int radius) {
        ServerPlayer p = c.getSource().getPlayer();
        BlockPos at = p != null ? p.blockPosition().below() : BlockPos.containing(c.getSource().getPosition()).below();
        City city = City.get(c.getSource().getServer());
        city.found(c.getSource().getServer().overworld(), at, radius);
        if (p != null && city.steward == null) { city.steward = p.getUUID(); city.stewardName = p.getGameProfile().getName(); }
        city.broadcast("Город основан. Генератор зажжён. Вокруг — " + (city.tiles.size() - 7) + " клеток векового льда.", ChatFormatting.GOLD);
        return 1;
    }

    static int steward(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        City city = City.get(c.getSource().getServer());
        city.steward = p.getUUID();
        city.stewardName = p.getGameProfile().getName();
        city.setDirty();
        city.broadcast("Распорядитель города — " + city.stewardName, ChatFormatting.GOLD);
        return 1;
    }

    static int info(CommandContext<CommandSourceStack> c) {
        City city = City.get(c.getSource().getServer());
        if (!city.founded) { c.getSource().sendSuccess(() -> Component.literal("Город ещё не основан (/city found)."), false); return 0; }
        city.compute();
        StringBuilder s = new StringBuilder();
        s.append("Неделя ").append(city.week).append(" (до следующей ").append(fmtMs((long) ((1 - city.weekFrac) * city.weekMs / Math.max(0.0001, city.speed)))).append("), ")
                .append(Math.round(city.temperature())).append("°. Распорядитель: ").append(city.stewardName.isEmpty() ? "нет" : city.stewardName).append('\n');
        s.append("Жители ").append(Math.round(city.pop)).append(", жильё на ").append(Math.round(city.shelter)).append(", руки ").append(Math.round(city.workforce)).append('/').append(Math.round(city.workNeed)).append('\n');
        s.append("Тепло ").append(Math.round(city.heatSupply)).append('/').append(Math.round(city.heatDemand)).append(", генератор: режим ").append(city.genPower).append(", расход топлива ").append(Math.round(city.fuelBurn)).append("/нед\n");
        for (Res r : Res.values())
            s.append(r.ru).append(": ").append(Math.round(city.stock[r.ordinal()])).append(" (").append(city.rate[r.ordinal()] >= 0 ? "+" : "").append(Math.round(city.rate[r.ordinal()])).append("/нед)  ");
        s.append('\n');
        for (int i = 0; i < 5; i++) s.append(City.TROUBLE[i]).append(' ').append(Math.round(city.trouble[i])).append("%  ");
        String out = s.toString();
        c.getSource().sendSuccess(() -> Component.literal(out), false);
        return 1;
    }
}
