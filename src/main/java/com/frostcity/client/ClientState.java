package com.frostcity.client;

import com.frostcity.net.Net;
import net.minecraft.client.Minecraft;

/** Последние данные с сервера для HUD и карты. */
public final class ClientState {
    private ClientState() {}

    public static Net.Hud hud;
    public static Net.MapData map;
    public static int mapVersion;

    public static void hud(Net.Hud h) { hud = h; }

    public static void map(Net.MapData m) { map = m; mapVersion++; }

    public static void openMap() {
        Minecraft.getInstance().setScreen(new MapScreen());
        Net.CH.sendToServer(new Net.MapReq());
    }
}
