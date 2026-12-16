package com.frostcity.client;

import com.frostcity.city.Faction;
import com.frostcity.city.Idea;
import com.frostcity.net.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Древо идей: колонки по разделам, у каждой идеи два пути (у каждого — свой дух времени). */
public class IdeasScreen extends Screen {
    private int built = -1;
    static final String[] GROUPS = {"Тепло", "Ресурсы", "Город", "Общество", "Пустошь"};

    public IdeasScreen() { super(Component.literal("Древо идей")); }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    protected void init() { Net.CH.sendToServer(new Net.MapReq()); built = -1; }

    @Override
    public void tick() {
        if (ClientState.map != null && built != ClientState.mapVersion) { built = ClientState.mapVersion; buttons(); }
    }

    int colW() { return (width - 12) / GROUPS.length; }

    Map<String, List<Idea>> groups() {
        Map<String, List<Idea>> m = new LinkedHashMap<>();
        for (String g : GROUPS) m.put(g, new ArrayList<>());
        for (Idea i : Idea.values()) m.get(i.group).add(i);
        return m;
    }

    static String axes(int[] a) {
        StringBuilder s = new StringBuilder();
        for (int k = 0; k < 3; k++) if (a[k] != 0) s.append(Faction.AXIS[k][a[k] > 0 ? 0 : 1]).append(' ');
        return s.toString().trim();
    }

    private void buttons() {
        clearWidgets();
        Net.MapData m = ClientState.map;
        if (m == null) return;
        int cw = colW(), col = 0;
        for (var e : groups().entrySet()) {
            int x = 6 + col * cw, y = 40;
            for (Idea i : e.getValue()) {
                boolean done = m.ideas[i.ordinal()] >= 0, busy = m.research >= 0;
                boolean open = i.need == null || m.ideas[i.need.ordinal()] >= 0;
                if (!done && open) {
                    for (int w = 0; w < 2; w++) {
                        int way = w;
                        Button b = Button.builder(Component.literal(i.ways[w][0]), bb -> Net.CH.sendToServer(new Net.MapAct(Net.A_RESEARCH, i.ordinal(), way, 0)))
                                .bounds(x + w * (cw / 2), y + 20, cw / 2 - 3, 14).build();
                        b.active = m.canAct && !busy;
                        b.setTooltip(Tooltip.create(Component.literal(i.ways[w][1] + "\nДух времени: " + axes(i.axes[w]) + "\nЦена " + i.stamps + " теплоталонов, " + i.weeks + " нед.")));
                        addRenderableWidget(b);
                    }
                }
                y += 40;
            }
            col++;
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0xF0141A1E);
        g.drawCenteredString(font, "ДРЕВО ИДЕЙ", width / 2, 6, 0xFFE0A040);
        Net.MapData m = ClientState.map;
        if (m == null) { g.drawCenteredString(font, "Загрузка…", width / 2, height / 2, 0xFFFFFF); return; }
        String top = m.research >= 0
                ? "Исследуется: «" + Idea.values()[m.research].ru + "» (" + Idea.values()[m.research].ways[m.researchWay][0] + ") — " + Math.round(m.researchProg * 100) + "%"
                : m.canAct ? "Выберите идею и путь. Институт ускоряет исследования вдвое." : "Исследования запускает распорядитель.";
        g.drawCenteredString(font, top + (m.institute ? "  · институт работает" : ""), width / 2, 18, 0xFFD0C8B8);
        int cw = colW(), col = 0;
        for (var e : groups().entrySet()) {
            int x = 6 + col * cw, y = 40;
            g.drawString(font, e.getKey(), x, 30, 0xFFE0A040);
            for (Idea i : e.getValue()) {
                int st = m.ideas[i.ordinal()];
                boolean open = i.need == null || m.ideas[i.need.ordinal()] >= 0;
                boolean now = m.research == i.ordinal();
                int bg = st >= 0 ? 0xC0284028 : now ? 0xC0403818 : open ? 0xC0242830 : 0xC0201C1C;
                g.fill(x, y, x + cw - 4, y + 36, bg);
                g.drawString(font, i.ru, x + 3, y + 3, st >= 0 ? 0xFF90E090 : open ? 0xFFE8E4D8 : 0xFF707070, false);
                String s = st >= 0 ? "✔ " + i.ways[st][0] : now ? "идёт: " + Math.round(m.researchProg * 100) + "%" : !open ? "нужно: " + i.need.ru : i.stamps + " тал. · " + i.weeks + " нед.";
                g.drawString(font, s, x + 3, y + 11, 0xFFA0A0A0, false);
                y += 40;
            }
            col++;
        }
        super.render(g, mx, my, pt);
    }
}
