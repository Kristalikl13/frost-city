package com.frostcity.client;

import com.frostcity.city.Faction;
import com.frostcity.city.Idea;
import com.frostcity.net.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Древо идей: латунные колонки по разделам, у каждой идеи два пути со своим духом времени. */
public class IdeasScreen extends Screen {
    private int built = -1;
    static final String[] GROUPS = {"Тепло", "Ресурсы", "Город", "Общество", "Пустошь"};
    static final int[] GROUP_ICON = {Ui.I_HEAT, Ui.I_EXTR, Ui.I_HOUSE, Ui.I_COUNCIL, Ui.I_COMPASS};

    public IdeasScreen() { super(Component.literal("Древо идей")); }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    protected void init() { Net.CH.sendToServer(new Net.MapReq()); built = -1; }

    @Override
    public void tick() {
        if (ClientState.map != null && built != ClientState.mapVersion) { built = ClientState.mapVersion; buttons(); }
    }

    int top() { return 50; }

    int colW() { return (width - 16) / GROUPS.length; }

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
            int x = 8 + col * cw + 6, y = top() + 26;
            for (Idea i : e.getValue()) {
                boolean done = m.ideas[i.ordinal()] >= 0, busy = m.research >= 0;
                boolean open = i.need == null || m.ideas[i.need.ordinal()] >= 0;
                if (!done && open) {
                    for (int w = 0; w < 2; w++) {
                        int way = w;
                        Ui.FButton b = new Ui.FButton(x + 4, y + 18 + w * 13, cw - 20, 12, i.ways[w][0], bb -> Net.CH.sendToServer(new Net.MapAct(Net.A_RESEARCH, i.ordinal(), way, 0)));
                        b.active = m.canAct && !busy;
                        b.setTooltip(Tooltip.create(Component.literal(i.ways[w][1] + "\nДух времени: " + axes(i.axes[w]) + "\nЦена " + i.stamps + " теплоталонов, " + i.weeks + " нед.")));
                        addRenderableWidget(b);
                    }
                }
                y += 48;
            }
            col++;
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Ui.backdrop(g, width, height);
        Ui.panel(g, width / 2 - 120, 4, 240, 42);
        Ui.icon(g, Ui.I_IDEA, width / 2 - 112, 10, 16);
        Ui.title(g, font, "ДРЕВО ИДЕЙ", width / 2, 10, 1.2F);
        Net.MapData m = ClientState.map;
        if (m == null) { g.drawCenteredString(font, "Разворачиваю чертежи…", width / 2, height / 2, Ui.CREAM); return; }
        String top = m.research >= 0
                ? "Исследуется: «" + Idea.values()[m.research].ru + "» (" + Idea.values()[m.research].ways[m.researchWay][0] + ")"
                : m.canAct ? "Выберите идею и путь" : "Исследования запускает распорядитель";
        Ui.small(g, font, top + (m.institute ? " · институт ускоряет вдвое" : ""), width / 2F - font.width(top + (m.institute ? " · институт ускоряет вдвое" : "")) * 0.3F, 28, Ui.CREAM, 0.6F);
        if (m.research >= 0) Ui.bar(g, width / 2 - 60, 36, 120, 4, m.researchProg, 0x6FB8E0);
        int cw = colW(), col = 0;
        for (var e : groups().entrySet()) {
            int x0 = 8 + col * cw;
            Ui.panel(g, x0, top(), cw - 2, height - top() - 6);
            Ui.icon(g, GROUP_ICON[col], x0 + 9, top() + 7, 13);
            Ui.small(g, font, e.getKey().toUpperCase(), x0 + 25, top() + 10, Ui.GOLD, 0.7F);
            int x = x0 + 6, y = top() + 26;
            Idea prev = null;
            for (Idea i : e.getValue()) {
                int st = m.ideas[i.ordinal()];
                boolean open = i.need == null || m.ideas[i.need.ordinal()] >= 0;
                boolean now = m.research == i.ordinal();
                if (i.need != null && i.need == prev) g.fill(x + cw / 2 - 8, y - 4, x + cw / 2 - 6, y, 0xFFB8893A);   // связь со старшей идеей
                Ui.inset(g, x, y, cw - 14, 44);
                if (st >= 0) g.fill(x + 2, y + 2, x + 4, y + 42, 0xFF6FCF6A);
                else if (now) g.fill(x + 2, y + 2, x + 4, y + 42, 0xFFE0A040);
                Ui.small(g, font, i.ru, x + 7, y + 4, st >= 0 ? 0xFF9FE08F : open ? Ui.CREAM : 0xFF7A7670, 0.72F);
                String s = st >= 0 ? "✔ " + i.ways[st][0] : now ? "идёт: " + Math.round(m.researchProg * 100) + "%" : !open ? "нужно: " + i.need.ru : i.stamps + " тал. · " + i.weeks + " нед.";
                Ui.small(g, font, s, x + 7, y + 12, st >= 0 ? Ui.GREEN : now ? Ui.EMBER : Ui.DIM, 0.55F);
                prev = i;
                y += 48;
            }
            col++;
        }
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean keyPressed(int key, int sc, int mods) {
        if (ClientSetup.IDEAS_KEY.matches(key, sc)) { onClose(); return true; }
        return super.keyPressed(key, sc, mods);
    }
}
