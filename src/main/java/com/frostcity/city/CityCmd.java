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
                .then(Commands.literal("vote")
                        .then(Commands.literal("yes").executes(c -> { City city = City.get(c.getSource().getServer()); city.soc.vote(city, c.getSource().getPlayerOrException(), true); return 1; }))
                        .then(Commands.literal("no").executes(c -> { City city = City.get(c.getSource().getServer()); city.soc.vote(city, c.getSource().getPlayerOrException(), false); return 1; })))
                .then(Commands.literal("join")
                        .then(Commands.argument("faction", StringArgumentType.word())
                                .suggests((c, b) -> { for (Faction f : Faction.values()) b.suggest(f.name().toLowerCase(Locale.ROOT)); return b.buildFuture(); })
                                .executes(c -> {
                                    City city = City.get(c.getSource().getServer());
                                    Faction f = parseFaction(StringArgumentType.getString(c, "faction"));
                                    if (f != null) city.soc.join(city, c.getSource().getPlayerOrException(), f);
                                    return 1;
                                })))
                .then(Commands.literal("leave").executes(c -> { City city = City.get(c.getSource().getServer()); city.soc.leave(city, c.getSource().getPlayerOrException()); return 1; }))
                .then(Commands.literal("run").executes(c -> { City city = City.get(c.getSource().getServer()); city.soc.run(city, c.getSource().getPlayerOrException()); return 1; }))
                .then(Commands.literal("elect")
                        .then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                            City city = City.get(c.getSource().getServer());
                            city.soc.elect(city, c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "player").getUUID());
                            return 1;
                        })))
                .then(Commands.literal("election").requires(s -> s.hasPermission(2)).executes(c -> {
                    City city = City.get(c.getSource().getServer());
                    city.soc.startElection(city, "объявлены администрацией.");
                    return 1;
                }))
                .then(Commands.literal("propose")
                        .then(Commands.argument("law", StringArgumentType.word())
                                .suggests((c, b) -> { for (Law l : Law.values()) b.suggest(l.name().toLowerCase(Locale.ROOT)); return b.buildFuture(); })
                                .executes(c -> {
                                    City city = City.get(c.getSource().getServer());
                                    ServerPlayer p = c.getSource().getPlayerOrException();
                                    if (!city.canAct(p)) { City.say(p, "Вносить законы может только распорядитель.", ChatFormatting.RED); return 0; }
                                    try { city.soc.propose(city, p, Law.valueOf(StringArgumentType.getString(c, "law").toUpperCase(Locale.ROOT)), null); }
                                    catch (IllegalArgumentException ex) { City.say(p, "Нет такого закона.", ChatFormatting.RED); }
                                    return 1;
                                })))
                .then(Commands.literal("council").executes(CityCmd::council))
                .then(Commands.literal("jail").then(Commands.argument("player", EntityArgument.player()).then(Commands.argument("minutes", IntegerArgumentType.integer(1, 120))
                        .executes(c -> { City city = City.get(c.getSource().getServer()); city.civ.imprison(city, c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "player"), IntegerArgumentType.getInteger(c, "minutes"), ""); return 1; })
                        .then(Commands.argument("why", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                                .executes(c -> { City city = City.get(c.getSource().getServer()); city.civ.imprison(city, c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "player"), IntegerArgumentType.getInteger(c, "minutes"), com.mojang.brigadier.arguments.StringArgumentType.getString(c, "why")); return 1; })))))
                .then(Commands.literal("release").then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                    City city = City.get(c.getSource().getServer());
                    if (Civic.maxJail(city, c.getSource().getPlayerOrException()) <= 0) return 0;
                    city.civ.release(city, c.getSource().getServer(), EntityArgument.getPlayer(c, "player").getUUID());
                    return 1;
                })))
                .then(Commands.literal("sessionminutes").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("m", DoubleArgumentType.doubleArg(0.2, 600)).executes(c -> {
                            City city = City.get(c.getSource().getServer());
                            city.soc.sessionMs = (long) (DoubleArgumentType.getDouble(c, "m") * 60_000);
                            city.soc.electionMs = city.soc.sessionMs * 3;
                            city.setDirty();
                            return 1;
                        })))
                .then(Commands.literal("protest")
                        .then(Commands.literal("hear").then(Commands.argument("f", StringArgumentType.word()).executes(c -> protest(c, true))))
                        .then(Commands.literal("disperse").then(Commands.argument("f", StringArgumentType.word()).executes(c -> protest(c, false))))
                        .then(Commands.literal("start").requires(s -> s.hasPermission(2)).then(Commands.argument("f", StringArgumentType.word()).then(Commands.argument("kind", IntegerArgumentType.integer(1, 2))
                                .executes(c -> { City city = City.get(c.getSource().getServer()); Faction f = fac(c); if (f != null) { com.frostcity.people.People.EVENT.remove(f); com.frostcity.people.People.forceStart(c.getSource().getLevel(), city, f, IntegerArgumentType.getInteger(c, "kind")); } return 1; })))))
                .then(Commands.literal("admin").requires(s -> s.hasPermission(2)).executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    var ad = com.frostcity.net.Net.AdminData.of(City.get(p.server), p.server);
                    ad.open = true;
                    com.frostcity.net.Net.CH.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p), ad);
                    return 1;
                }))
                .then(Commands.literal("season").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("start").executes(c -> { var sv = c.getSource().getServer(); City.get(sv).season.countdown(sv, City.get(sv), 30); return 1; })
                                .then(Commands.argument("sec", IntegerArgumentType.integer(0, 600)).executes(c -> { var sv = c.getSource().getServer(); City.get(sv).season.countdown(sv, City.get(sv), IntegerArgumentType.getInteger(c, "sec")); return 1; })))
                        .then(Commands.literal("cancel").executes(c -> { City.get(c.getSource().getServer()).season.cancel(City.get(c.getSource().getServer())); return 1; }))
                        .then(Commands.literal("pause").executes(c -> { var sv = c.getSource().getServer(); City.get(sv).season.pause(sv, City.get(sv), true); return 1; }))
                        .then(Commands.literal("resume").executes(c -> { var sv = c.getSource().getServer(); City.get(sv).season.pause(sv, City.get(sv), false); return 1; }))
                        .then(Commands.literal("end").executes(c -> { var sv = c.getSource().getServer(); City.get(sv).season.end(sv, City.get(sv)); return 1; }))
                        .then(Commands.literal("lobby").executes(c -> { City.get(c.getSource().getServer()).season.lobby(City.get(c.getSource().getServer())); return 1; })))
                .then(Commands.literal("generator").executes(c -> { com.frostcity.net.Net.genOpen(c.getSource().getPlayerOrException()); return 1; })
                        .then(Commands.literal("accident").requires(s -> s.hasPermission(2)).executes(c -> { City city = City.get(c.getSource().getServer()); city.gen.accident(c.getSource().getServer().overworld(), city); return 1; }))
                        .then(Commands.literal("horn").requires(s -> s.hasPermission(2)).executes(c -> { City city = City.get(c.getSource().getServer()); city.gen.horn(c.getSource().getServer().overworld(), city, 1, null); return 1; })))
                .then(Commands.literal("caravan").executes(c -> { Wilds.trade(City.get(c.getSource().getServer()), c.getSource().getPlayerOrException(), -1); return 1; })
                        .then(Commands.argument("i", IntegerArgumentType.integer(0, 20)).executes(c -> { Wilds.trade(City.get(c.getSource().getServer()), c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "i")); return 1; }))
                        .then(Commands.literal("come").requires(s -> s.hasPermission(2)).executes(c -> { City city = City.get(c.getSource().getServer()); city.wilds.nextCaravan = 1; city.wilds.caravanUntil = 0; return 1; })))
                .then(Commands.literal("wild").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("lost").executes(c -> { City city = City.get(c.getSource().getServer()); city.wilds.nextLost = 0; city.wilds.lostAt = null; return 1; }))
                        .then(Commands.literal("raid").executes(c -> { City city = City.get(c.getSource().getServer()); city.wilds.nextRaid = 0; return 1; })))
                .then(Commands.literal("market")
                        .then(Commands.literal("sell").then(Commands.argument("price", IntegerArgumentType.integer(1, 9999)).executes(c -> { City city = City.get(c.getSource().getServer()); city.life.sell(city, c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "price")); return 1; })))
                        .then(Commands.literal("buy").then(Commands.argument("id", IntegerArgumentType.integer(0)).executes(c -> { City city = City.get(c.getSource().getServer()); city.life.buy(city, c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "id")); return 1; }))))
                .then(Commands.literal("msg").then(Commands.argument("player", StringArgumentType.word()).then(Commands.argument("text", StringArgumentType.greedyString())
                        .executes(c -> { Life.message(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "player"), StringArgumentType.getString(c, "text")); return 1; }))))
                .then(Commands.literal("tg").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("reload").executes(c -> { Telegram.load(); c.getSource().sendSuccess(() -> Component.literal("Телеграм: " + (Telegram.on() ? "включён" : "выключен")), false); return 1; }))
                        .then(Commands.literal("test").executes(c -> { Telegram.send("Проверка связи из Города Стужи."); c.getSource().sendSuccess(() -> Component.literal(Telegram.on() ? "Отправлено" : "Телеграм выключен: config/frostcity-telegram.properties"), false); return 1; })))
                .then(Commands.literal("happen")
                        .then(Commands.literal("clash").then(Commands.argument("i", IntegerArgumentType.integer(0, 1)).executes(c -> { City city = City.get(c.getSource().getServer()); city.happen.clash(city, c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "i")); return 1; })))
                        .then(Commands.literal("riot").then(Commands.argument("i", IntegerArgumentType.integer(0, 1)).executes(c -> { City city = City.get(c.getSource().getServer()); city.happen.riotAnswer(city, c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "i")); return 1; })))
                        .then(Commands.literal("start").requires(s -> s.hasPermission(2)).then(Commands.argument("kind", StringArgumentType.word()).executes(c -> {
                            City city = City.get(c.getSource().getServer());
                            try { city.happen.start(c.getSource().getLevel(), city, Happen.Kind.valueOf(StringArgumentType.getString(c, "kind").toUpperCase(Locale.ROOT))); } catch (IllegalArgumentException ex) { c.getSource().sendFailure(Component.literal("Нет такого события")); }
                            return 1;
                        })))
                        .then(Commands.literal("stop").requires(s -> s.hasPermission(2)).executes(c -> { City city = City.get(c.getSource().getServer()); city.happen.end(c.getSource().getLevel(), city, false); return 1; })))
                .then(Commands.literal("chronicle").executes(c -> { var p = c.getSource().getPlayerOrException(); var b = Happen.chronicle(City.get(p.server)); if (!p.getInventory().add(b)) p.drop(b, false); return 1; }))
                .then(Commands.literal("ending").requires(s -> s.hasPermission(2)).executes(c -> { City city = City.get(c.getSource().getServer()); if (city.story.ending.isEmpty()) city.story.ending = "Город выстоял."; Happen.ending(c.getSource().getLevel(), city); return 1; }))
                .then(Commands.literal("job").then(Commands.argument("name", StringArgumentType.word()).executes(c -> {
                    City city = City.get(c.getSource().getServer());
                    try { city.eco.setJob(city, c.getSource().getPlayerOrException(), Economy.Job.valueOf(StringArgumentType.getString(c, "name").toUpperCase(Locale.ROOT))); }
                    catch (IllegalArgumentException ex) { c.getSource().sendFailure(Component.literal("Профессии: miner, stoker, medic, engineer, hunter, scout")); }
                    return 1;
                })))
                .then(Commands.literal("shop").executes(c -> { City city = City.get(c.getSource().getServer()); city.eco.shop(city, c.getSource().getPlayerOrException(), -1); return 1; })
                        .then(Commands.argument("i", IntegerArgumentType.integer(0, 30)).executes(c -> { City city = City.get(c.getSource().getServer()); city.eco.shop(city, c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "i")); return 1; })))
                .then(Commands.literal("contract").then(Commands.literal("take").then(Commands.argument("i", IntegerArgumentType.integer(0, 5)).executes(c -> { City city = City.get(c.getSource().getServer()); city.eco.take(city, c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "i")); return 1; }))))
                .then(Commands.literal("tax").then(Commands.argument("pct", IntegerArgumentType.integer(0, 30)).executes(c -> { City city = City.get(c.getSource().getServer()); city.eco.setTax(city, c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "pct")); return 1; })))
                .then(Commands.literal("bank").executes(c -> { City city = City.get(c.getSource().getServer()); city.eco.bankMenu(city, c.getSource().getPlayerOrException()); return 1; })
                        .then(Commands.literal("deposit").then(Commands.argument("n", IntegerArgumentType.integer(0)).executes(c -> { City city = City.get(c.getSource().getServer()); city.eco.deposit(city, c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "n")); return 1; })))
                        .then(Commands.literal("withdraw").then(Commands.argument("n", IntegerArgumentType.integer(0)).executes(c -> { City city = City.get(c.getSource().getServer()); city.eco.withdraw(city, c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "n")); return 1; }))))
                .then(Commands.literal("flat").then(Commands.literal("guest").then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                    City city = City.get(c.getSource().getServer());
                    var me = c.getSource().getPlayerOrException();
                    for (var f : city.eco.apartments) if (f.owner.equals(me.getUUID())) { f.guests.add(EntityArgument.getPlayer(c, "player").getUUID()); city.setDirty(); City.say(me, "Гость добавлен в квартиру.", ChatFormatting.GREEN); }
                    return 1;
                }))))
                .then(Commands.literal("radio").requires(s -> s.hasPermission(2)).then(Commands.argument("text", StringArgumentType.greedyString()).executes(c -> {
                    com.frostcity.tech.Radio.air(c.getSource().getServer(), City.get(c.getSource().getServer()), StringArgumentType.getString(c, "text")); return 1; })))
                .then(Commands.literal("webmap").requires(s -> s.hasPermission(2)).executes(c -> { com.frostcity.tech.WebMap.start(); c.getSource().sendSuccess(() -> Component.literal("Веб-карта перезапущена (config/frostcity-web.properties)"), false); return 1; }))
                .then(Commands.literal("guide").executes(c -> { Guide.give(c.getSource().getPlayerOrException()); return 1; }))
                .then(Commands.literal("scout")
                        .then(Commands.literal("accept").executes(c -> { Scouts.accept(City.get(c.getSource().getServer()), c.getSource().getPlayerOrException()); return 1; }))
                        .then(Commands.literal("decline").executes(c -> { Scouts.decline(City.get(c.getSource().getServer()), c.getSource().getPlayerOrException()); return 1; }))
                        .then(Commands.literal("quit").executes(c -> { Scouts.quit(City.get(c.getSource().getServer()), c.getSource().getPlayerOrException()); return 1; }))
                        .then(Commands.literal("force").requires(s -> s.hasPermission(2))
                                .then(Commands.argument("site", IntegerArgumentType.integer(0, 15)).executes(c -> {
                                    City city = City.get(c.getSource().getServer());
                                    Wastes.Site st = city.wastes.site(IntegerArgumentType.getInteger(c, "site"));
                                    if (st != null) { st.known = true; Scouts.force(city, c.getSource().getPlayerOrException(), st); }
                                    return 1;
                                }))))
                .then(Commands.literal("opsbypass").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("on", com.mojang.brigadier.arguments.BoolArgumentType.bool()).executes(c -> { Quarters.OPS_BYPASS = com.mojang.brigadier.arguments.BoolArgumentType.getBool(c, "on"); return 1; })))
                .then(Commands.literal("snowrate").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("x", IntegerArgumentType.integer(1, 200)).executes(c -> { com.frostcity.weather.Weather.RATE = IntegerArgumentType.getInteger(c, "x"); return 1; })))
                .then(Commands.literal("coldrate").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("x", DoubleArgumentType.doubleArg(0, 100)).executes(c -> { Body.RATE = (float) DoubleArgumentType.getDouble(c, "x"); return 1; })))
                .then(Commands.literal("chapter").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("next").executes(c -> { City city = City.get(c.getSource().getServer()); city.story.next(c.getSource().getServer().overworld(), city); return 1; }))
                        .then(Commands.argument("n", IntegerArgumentType.integer(0, 6)).executes(c -> {
                            City city = City.get(c.getSource().getServer());
                            city.story.chapter = IntegerArgumentType.getInteger(c, "n") - 1;
                            city.story.next(c.getSource().getServer().overworld(), city);
                            return 1;
                        })))
                .then(Commands.literal("weather").requires(s -> s.hasPermission(2)).then(Commands.argument("kind", IntegerArgumentType.integer(0, 3)).executes(c -> {
                    City city = City.get(c.getSource().getServer());
                    city.story.weather = IntegerArgumentType.getInteger(c, "kind");
                    city.story.weatherLeft = 0.3;
                    city.setDirty();
                    c.getSource().sendSuccess(() -> Component.literal("Погода: " + Story.WEATHER[city.story.weather]), false);
                    return 1;
                })))
                .then(Commands.literal("storm").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("level", IntegerArgumentType.integer(0, 3))
                                .then(Commands.argument("days", DoubleArgumentType.doubleArg(0, 60)).executes(c -> {
                                    City city = City.get(c.getSource().getServer());
                                    city.story.storm(c.getSource().getServer().overworld(), city, IntegerArgumentType.getInteger(c, "level"), DoubleArgumentType.getDouble(c, "days") / 7);
                                    return 1;
                                }))))
                .then(Commands.literal("decide")
                        .then(Commands.argument("choice", IntegerArgumentType.integer(1, 2)).executes(c -> {
                            City city = City.get(c.getSource().getServer());
                            city.story.choose(city, c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "choice") - 1);
                            return 1;
                        })))
                .then(Commands.literal("sites").executes(c -> {
                    City city = City.get(c.getSource().getServer());
                    StringBuilder sb = new StringBuilder("Пустошь:");
                    for (Wastes.Site st : city.wastes.sites) if (st.known)
                        sb.append("\n#").append(st.id).append(' ').append(st.kind.ru).append(" — ").append(st.x).append(", ").append(st.z).append(" (").append(st.dist(city)).append(" м)")
                                .append(st.explored ? ", разведано" : "").append(st.outpost ? ", аванпост" : "");
                    String out = sb.toString();
                    c.getSource().sendSuccess(() -> Component.literal(out), false);
                    return 1;
                }))
                .then(Commands.literal("leader")
                        .then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                            City city = City.get(c.getSource().getServer());
                            city.quarters.voteLeader(city, c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "player"));
                            return 1;
                        })))
                .then(Commands.literal("pass")
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(c -> { City city = City.get(c.getSource().getServer()); city.quarters.pass(city, c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "player"), 0); return 1; })
                                .then(Commands.argument("minutes", DoubleArgumentType.doubleArg(1, 60 * 24 * 30)).executes(c -> {
                                    City city = City.get(c.getSource().getServer());
                                    city.quarters.pass(city, c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "player"), DoubleArgumentType.getDouble(c, "minutes"));
                                    return 1;
                                }))))
                .then(Commands.literal("unpass")
                        .then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                            City city = City.get(c.getSource().getServer());
                            city.quarters.unpass(city, c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "player").getUUID());
                            return 1;
                        })))
                .then(Commands.literal("gates")
                        .then(Commands.literal("open").executes(c -> { City city = City.get(c.getSource().getServer()); city.quarters.gates(city, c.getSource().getPlayerOrException(), true); return 1; }))
                        .then(Commands.literal("close").executes(c -> { City city = City.get(c.getSource().getServer()); city.quarters.gates(city, c.getSource().getPlayerOrException(), false); return 1; })))
                .then(Commands.literal("quarter")
                        .then(Commands.argument("faction", StringArgumentType.word())
                                .suggests((c, b) -> { b.suggest("none"); for (Faction f : Faction.values()) b.suggest(f.name().toLowerCase(Locale.ROOT)); return b.buildFuture(); })
                                .executes(c -> {
                                    City city = City.get(c.getSource().getServer());
                                    ServerPlayer p = c.getSource().getPlayerOrException();
                                    if (!city.canAct(p)) { City.say(p, "Кварталы раздаёт распорядитель.", ChatFormatting.RED); return 0; }
                                    String a = StringArgumentType.getString(c, "faction");
                                    Faction f = a.equalsIgnoreCase("none") ? null : parseFaction(a);
                                    long k = Hex.at(p.getBlockX() - city.center.getX(), p.getBlockZ() - city.center.getZ());
                                    city.quarters.assign(city, p, city.tiles.get(k), f);
                                    return 1;
                                })))
                .then(Commands.literal("intro")
                        .executes(c -> { com.frostcity.net.Net.intro(c.getSource().getPlayerOrException()); return 1; })
                        .then(Commands.literal("reset").requires(s -> s.hasPermission(2))
                                .then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                                    EntityArgument.getPlayer(c, "player").getPersistentData().remove("frostcity_intro");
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

    static Faction parseFaction(String s) {
        for (Faction f : Faction.values()) if (f.name().equalsIgnoreCase(s) || f.ru.equalsIgnoreCase(s)) return f;
        return null;
    }

    static int council(CommandContext<CommandSourceStack> c) {
        City city = City.get(c.getSource().getServer());
        Society so = city.soc;
        StringBuilder s = new StringBuilder("Напряжение " + Math.round(so.tension) + "%, доверие Совета " + Math.round(so.avgTrust()) + "%\n");
        for (int i = 0; i < 3; i++) s.append(Faction.AXIS[i][so.zeit[i] >= 0 ? 0 : 1]).append(' ').append(Math.round(Math.abs(so.zeit[i]))).append("  ");
        s.append('\n');
        for (Faction f : Faction.values()) if (so.active.get(f))
            s.append(f.ru).append(": мест ").append(so.seats(f)).append(", доверие ").append(Math.round(so.trust.get(f))).append("%").append(so.promises.containsKey(f) ? ", ждёт обещанного" : "").append('\n');
        s.append("Законы: ");
        if (so.laws.isEmpty()) s.append("нет");
        for (Law l : so.laws.values()) s.append(l.ru).append("; ");
        if (so.session != null) {
            Society.Tally t = so.tally(so.effects());
            s.append("\nЗаседание: «").append(so.session.ru).append("» — за ").append(t.yes).append(", против ").append(t.no).append(", сомневаются ").append(t.undecided);
        }
        String out = s.toString();
        c.getSource().sendSuccess(() -> Component.literal(out), false);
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

    static Faction fac(com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> c) {
        String n = StringArgumentType.getString(c, "f");
        for (Faction f : Faction.values()) if (f.name().equalsIgnoreCase(n) || f.ru.equalsIgnoreCase(n)) return f;
        return null;
    }

    static int protest(com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> c, boolean hear) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        Faction f = fac(c);
        if (f != null) com.frostcity.people.People.answer(City.get(c.getSource().getServer()), c.getSource().getPlayerOrException(), f, hear);
        return 1;
    }
}
