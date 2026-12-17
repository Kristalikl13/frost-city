package com.frostcity.city;

import com.frostcity.net.Net;
import net.minecraft.ChatFormatting;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Действия админ-панели сезона (только операторы). */
public final class Admin {
    private Admin() {}

    public static void act(ServerPlayer p, int act, int arg) {
        MinecraftServer s = p.server;
        ServerLevel l = s.overworld();
        City c = City.get(s);
        Season se = c.season;
        switch (act) {
            case Net.AD_START -> se.countdown(s, c, Math.max(0, Math.min(600, arg)));
            case Net.AD_CANCEL -> se.cancel(c);
            case Net.AD_PAUSE -> se.pause(s, c, true);
            case Net.AD_RESUME -> se.pause(s, c, false);
            case Net.AD_END -> { if (arg == 1) se.end(s, c); }
            case Net.AD_LOBBY -> { if (arg == 1) se.lobby(c); }
            case Net.AD_SPEED -> { c.speed = Math.max(0.1, Math.min(10000, arg)); c.setDirty(); }
            case Net.AD_WEEKLEN -> { c.weekMs = Math.max(1, arg) * 60_000L; c.setDirty(); }
            case Net.AD_NEXTWEEK -> { if (se.live()) c.weekFrac = 0.9999; }
            case Net.AD_CHAPTER -> {
                if (arg < 0) c.story.next(l, c);
                else { c.story.chapter = Math.max(0, Math.min(6, arg)) - 1; c.story.next(l, c); }
            }
            case Net.AD_STORM -> c.story.storm(l, c, Math.max(0, Math.min(3, arg)), arg == 0 ? 0 : arg == 3 ? 4.0 / 7 : 2.0 / 7);
            case Net.AD_TEMP -> { c.tempBase = Math.max(-90, Math.min(20, c.tempBase + arg)); c.setDirty(); c.broadcast("На улице " + Math.round(c.temperature()) + "°", ChatFormatting.AQUA); }
            case Net.AD_PROTEST, Net.AD_RALLY -> {
                Faction f = Faction.values()[Math.floorMod(arg, Faction.values().length)];
                com.frostcity.people.People.EVENT.remove(f);
                com.frostcity.people.People.forceStart(l, c, f, act == Net.AD_PROTEST ? 1 : 2);
            }
            case Net.AD_GATHER -> { se.gather = !se.gather; c.setDirty(); }
            case Net.AD_TPALL -> {
                int i = 0, n = Math.max(1, s.getPlayerCount());
                for (ServerPlayer pl : s.getPlayerList().getPlayers()) {
                    double a = Math.PI * 2 * i++ / n, r = 13;
                    double x = c.center.getX() + 0.5 + Math.cos(a) * r, z = c.center.getZ() + 0.5 + Math.sin(a) * r;
                    pl.teleportTo(l, x, Season.groundY(l, (int) Math.floor(x), (int) Math.floor(z)), z, pl.getYRot(), 0);
                }
            }
            case Net.AD_INTRO -> { for (ServerPlayer pl : s.getPlayerList().getPlayers()) Net.intro(pl); }
            case Net.AD_OPSBYPASS -> Quarters.OPS_BYPASS = !Quarters.OPS_BYPASS;
            case Net.AD_EVENT -> { var k = Happen.Kind.values(); if (arg > 0 && arg < k.length) c.happen.start(l, c, k[arg]); }
            case Net.AD_EVENT_STOP -> c.happen.end(l, c, false);
            default -> {}
        }
    }
}
