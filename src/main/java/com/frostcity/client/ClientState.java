package com.frostcity.client;

import com.frostcity.net.Net;
import net.minecraft.client.Minecraft;

/** Последние данные с сервера для HUD и карты. */
public final class ClientState {
    private ClientState() {}

    public static Net.Hud hud;
    public static Net.MapData map;
    public static int mapVersion;
    public static Net.CouncilData council;
    public static Net.WastesData wastes;
    public static int wastesVersion;

    public static void wastes(Net.WastesData d) { wastes = d; wastesVersion++; }

    public static void openWastes() {
        Minecraft.getInstance().setScreen(new WastesScreen());
        Net.CH.sendToServer(new Net.WastesReq());
    }
    public static int councilVersion;

    public static void council(Net.CouncilData d) { council = d; councilVersion++; }

    public static void openCouncil() {
        Minecraft.getInstance().setScreen(new CouncilScreen());
        Net.CH.sendToServer(new Net.CouncilReq());
    }

    public static long hudAt;

    public static void hud(Net.Hud h) {
        hud = h;
        hudAt = System.currentTimeMillis();
        com.frostcity.arch.HeatState.ratio = h.heatDemand <= 0 ? 1F : (float) Math.min(1.2, h.heatSupply / h.heatDemand);
        com.frostcity.arch.HeatState.broken = h.broken;
    }

    public static void intro(Net.Intro d) { Minecraft.getInstance().setScreen(new IntroScreen(d)); }

    public static void map(Net.MapData m) { map = m; mapVersion++; }

    public static void openMap() {
        Minecraft.getInstance().setScreen(new MapScreen());
        Net.CH.sendToServer(new Net.MapReq());
    }
}
