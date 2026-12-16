package com.frostcity.client;

import com.frostcity.city.Wastes;
import com.frostcity.net.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Карта Пустоши: места вокруг города (настоящие координаты), экспедиции, аванпосты, тропы и небесные пути. */
public class WastesScreen extends Screen {
    private int sel = -1, built = -1;

    public WastesScreen() { super(Component.literal("Пустошь")); }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void tick() {
        if (ClientState.wastes != null && built != ClientState.wastesVersion) { built = ClientState.wastesVersion; buttons(); }
    }

    int panel() { return 160; }

    int cx() { return (width - panel()) / 2; }

    int cy() { return height / 2 + 8; }

    float scale() {
        Net.WastesData d = ClientState.wastes;
        float max = 400;
        if (d != null) for (Net.SiteInfo s : d.sites) if (s.known) max = Math.max(max, s.dist);
        return Math.min((width - panel()) / 2F - 20, height / 2F - 26) / (max * 1.05F);
    }

    Net.SiteInfo site(int id) {
        Net.WastesData d = ClientState.wastes;
        if (d == null) return null;
        for (Net.SiteInfo s : d.sites) if (s.id == id) return s;
        return null;
    }

    private void buttons() {
        clearWidgets();
        Net.WastesData d = ClientState.wastes;
        Net.SiteInfo s = site(sel);
        if (d == null || s == null || !s.known) return;
        Wastes.Kind k = Wastes.Kind.values()[s.kind];
        int x = width - panel() + 6, w = panel() - 12, y = height - 70;
        if (!s.trip) add(x, y, w, (s.explored ? "Ещё экспедиция" : "Экспедиция") + " (" + s.need + " отр.)", d.canAct && d.free >= s.need, () -> send(Net.W_EXPEDITION));
        if (s.explored && !s.outpost && k.yield != null) add(x, y + 20, w, "Аванпост и тропа", d.canAct, () -> send(Net.W_OUTPOST));
        if (s.outpost && s.route < 2) add(x, y + 20, w, "Небесный путь", d.canAct && d.skyways, () -> send(Net.W_SKYWAY));
    }

    private void send(int kind) { Net.CH.sendToServer(new Net.WastesAct(kind, sel)); }

    private void add(int x, int y, int w, String s, boolean on, Runnable r) {
        Button b = Button.builder(Component.literal(s), bb -> r.run()).bounds(x, y, w, 18).build();
        b.active = on;
        addRenderableWidget(b);
    }

    static final int[] COL = {0xB08050, 0xE0E0E0, 0xC09060, 0x404040, 0x302018, 0xA05040, 0x80A0C0};

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0xF0E8ECF0);
        g.fill(0, 0, width, height, 0x40000000);
        Net.WastesData d = ClientState.wastes;
        g.drawCenteredString(font, "ПУСТОШЬ", cx(), 6, 0xFF203040);
        if (d == null) { g.drawCenteredString(font, "Загрузка…", cx(), height / 2, 0xFF203040); return; }
        g.drawCenteredString(font, "Отряды Пустоши: свободно " + d.free + " из " + d.teams + (d.teams == 0 ? " — стройте логистические районы" : ""), cx(), 18, 0xFF304050);
        float f = scale();
        int cx = cx(), cy = cy();
        // кольца расстояний
        for (int r = 500; r <= 2000; r += 500) {
            int rr = (int) (r * f);
            for (int a = 0; a < 120; a++) {
                double t = a / 120.0 * Math.PI * 2;
                int x = cx + (int) (Math.cos(t) * rr), y = cy + (int) (Math.sin(t) * rr);
                g.fill(x, y, x + 1, y + 1, 0x60405060);
            }
            g.drawString(font, r + " м", cx + rr + 2, cy - 4, 0x80405060, false);
        }
        // пути
        for (Net.SiteInfo s : d.sites) {
            if (!s.known) continue;
            int x = cx + (int) (s.dx * f), y = cy + (int) (s.dz * f);
            if (s.outpost) line(g, cx, cy, x, y, s.route >= 2 ? 0xFF3070C0 : 0xFF8A6030, s.route >= 2 ? 1 : 3);
            if (s.trip) {
                line(g, cx, cy, x, y, 0xFF208020, 2);
                double k = s.tripProgress < 0.5 ? s.tripProgress * 2 : 2 - s.tripProgress * 2;
                int px = cx + (int) ((x - cx) * k), py = cy + (int) ((y - cy) * k);
                g.fill(px - 2, py - 2, px + 3, py + 3, 0xFF20A020);
            }
        }
        // город
        g.fill(cx - 4, cy - 4, cx + 5, cy + 5, 0xFFE07020);
        g.drawCenteredString(font, "Город", cx, cy + 7, 0xFF603010);
        // места
        for (Net.SiteInfo s : d.sites) {
            if (!s.known) continue;
            Wastes.Kind k = Wastes.Kind.values()[s.kind];
            int x = cx + (int) (s.dx * f), y = cy + (int) (s.dz * f);
            boolean hov = Math.abs(mx - x) < 6 && Math.abs(my - y) < 6;
            int c = 0xFF000000 | COL[s.kind];
            g.fill(x - 4, y - 4, x + 5, y + 5, s.id == sel ? 0xFFFFD040 : hov ? 0xFFFFFFFF : 0xFF203040);
            g.fill(x - 3, y - 3, x + 4, y + 4, c);
            if (s.outpost) g.fill(x - 1, y - 1, x + 2, y + 2, 0xFFFFFFFF);
            if (!s.explored) g.drawString(font, "?", x + 6, y - 4, 0xFF304050, false);
            if (hov || s.id == sel) g.drawString(font, k.ru, x + 6, y + 4, 0xFF203040, false);
        }
        // панель
        int px = width - panel();
        g.fill(px, 0, width, height, 0xE0182028);
        Net.SiteInfo s = site(sel);
        int y = 10;
        if (s == null) {
            g.drawString(font, "Выберите место", px + 6, y, 0xFFE8E4D8);
            y += 14;
            for (var line : font.split(Component.literal("Экспедиции разведывают места и открывают новые. На местах с добычей ставят аванпост — он даёт ресурсы каждую неделю. Игроки могут дойти до места сами: там ящик с добычей и сигнальный дым."), panel() - 12)) {
                g.drawString(font, line, px + 6, y, 0xFFA0A8B0);
                y += 10;
            }
        } else {
            Wastes.Kind k = Wastes.Kind.values()[s.kind];
            g.drawString(font, k.ru, px + 6, y, 0xFFFFD060);
            y += 12;
            g.drawString(font, s.dist + " м от генератора", px + 6, y, 0xFFE8E4D8); y += 10;
            g.drawString(font, "Координаты: " + (d.cx + s.dx) + ", " + (d.cz + s.dz), px + 6, y, 0xFFE8E4D8); y += 10;
            g.drawString(font, "Опасность: " + "▲".repeat(k.danger), px + 6, y, 0xFFE07050); y += 10;
            g.drawString(font, s.explored ? "Разведано" : "Не разведано", px + 6, y, 0xFFA0A8B0); y += 10;
            if (k.yield != null) { g.drawString(font, "Аванпост: " + CityHud.num(k.perWeek) + " " + k.yield.ru.toLowerCase() + "/нед", px + 6, y, 0xFFA0C0A0); y += 10; }
            if (s.outpost) { g.drawString(font, s.route >= 2 ? "Небесный путь (×2)" : "Тропа", px + 6, y, 0xFF80B0E0); y += 10; }
            if (s.trip) { g.drawString(font, "Экспедиция в пути: " + Math.round(s.tripProgress * 100) + "%", px + 6, y, 0xFF80E080); y += 10; }
        }
        if (!d.canAct) g.drawString(font, "Приказы — у распорядителя", px + 6, height - 90, 0xFFB0A080);
        super.render(g, mx, my, pt);
    }

    void line(GuiGraphics g, int x0, int y0, int x1, int y1, int c, int dash) {
        int n = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int i = 0; i <= n; i++) {
            if (dash > 1 && (i / dash) % 2 == 1) continue;
            int x = x0 + (x1 - x0) * i / Math.max(1, n), y = y0 + (y1 - y0) * i / Math.max(1, n);
            g.fill(x, y, x + 1, y + 1, c);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int b) {
        if (super.mouseClicked(mx, my, b)) return true;
        Net.WastesData d = ClientState.wastes;
        if (d == null) return false;
        float f = scale();
        for (Net.SiteInfo s : d.sites) {
            if (!s.known) continue;
            int x = cx() + (int) (s.dx * f), y = cy() + (int) (s.dz * f);
            if (Math.abs(mx - x) < 6 && Math.abs(my - y) < 6) { sel = s.id; buttons(); return true; }
        }
        return false;
    }

    @Override
    public boolean keyPressed(int key, int sc, int mods) {
        if (ClientSetup.WASTES_KEY.matches(key, sc)) { onClose(); return true; }
        return super.keyPressed(key, sc, mods);
    }

    public void select(int id) { sel = id; buttons(); }
}
