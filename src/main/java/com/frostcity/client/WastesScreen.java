package com.frostcity.client;

import com.frostcity.city.Wastes;
import com.frostcity.net.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Карта Пустоши на заиндевевшем пергаменте: места с иконками, кольца расстояний, тропы и небесные пути, экспедиции. */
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

    int top() { return 50; }

    int mapX1() { return width - panel() - 10; }

    int cx() { return (8 + mapX1()) / 2; }

    int cy() { return (top() + height - 6) / 2; }

    float scale() {
        Net.WastesData d = ClientState.wastes;
        float max = 900;
        if (d != null) for (Net.SiteInfo s : d.sites) if (s.known) max = Math.max(max, s.dist);
        return Math.min((mapX1() - 8) / 2F - 24, (height - top()) / 2F - 22) / (max * 1.05F);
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
        int x = width - panel() + 4, w = panel() - 18, y = height - 64;
        if (!s.trip) add(x, y, w, (s.explored ? "Ещё экспедиция" : "Экспедиция") + " · " + s.need + " отр.", d.canAct && d.free >= s.need, Ui.I_COMPASS, () -> send(Net.W_EXPEDITION));
        if (s.explored && !s.outpost && k.yield != null) add(x, y + 18, w, "Аванпост и тропа", d.canAct, Ui.I_LOGI, () -> send(Net.W_OUTPOST));
        if (s.outpost && s.route < 2) add(x, y + 18, w, "Небесный путь", d.canAct && d.skyways, Ui.I_LOGI, () -> send(Net.W_SKYWAY));
        if (s.outpost && !s.colony) add(x, y - 18, w, "Колония · 250 преф. + 1 ядро", d.canAct, Ui.I_HOUSE, () -> send(Net.W_COLONY));
    }

    private void send(int kind) { Net.CH.sendToServer(new Net.WastesAct(kind, sel)); }

    private void add(int x, int y, int w, String s, boolean on, int icon, Runnable r) {
        Ui.FButton b = new Ui.FButton(x, y, w, 16, s, bb -> r.run());
        b.icon(icon);
        b.active = on;
        addRenderableWidget(b);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Ui.backdrop(g, width, height);
        Ui.panel(g, width / 2 - 120, 4, 240, 42);
        Ui.icon(g, Ui.I_COMPASS, width / 2 - 112, 10, 16);
        Ui.title(g, font, "ПУСТОШЬ", width / 2, 10, 1.2F);
        Net.WastesData d = ClientState.wastes;
        if (d == null) { g.drawCenteredString(font, "Разворачиваю карту…", width / 2, height / 2, Ui.CREAM); return; }
        String tm = "Отряды Пустоши: свободно " + d.free + " из " + d.teams + (d.teams == 0 ? " — стройте логистические районы" : "");
        Ui.icon(g, Ui.I_LOGI, width / 2 - 90, 27, 11);
        Ui.small(g, font, tm, width / 2 - 77, 30, Ui.CREAM, 0.6F);
        // пергамент
        Ui.panel(g, 4, top() - 4, mapX1() - 4 + 6, height - top());
        Ui.tile(g, Ui.PARCHMENT, 14, top() + 6, mapX1() - 18, height - top() - 16, 128);
        g.enableScissor(14, top() + 6, mapX1() - 4, height - 10);
        float f = scale();
        int cx = cx(), cy = cy();
        if (ReliefMap.ensure()) {
            int R = (int) (com.frostcity.city.Wastes.RELIEF_R * f);
            g.blit(ReliefMap.TEX, cx - R, cy - R, 2 * R, 2 * R, 0, 0, ReliefMap.SIZE, ReliefMap.SIZE, ReliefMap.SIZE, ReliefMap.SIZE);
            for (int i = 1; i < ReliefMap.REGIONS.size(); i++) {
                ReliefMap.Region rg = ReliefMap.REGIONS.get(i);
                if (!rg.known()) continue;
                int x = cx + (int) (rg.dx() * f), y = cy + (int) (rg.dz() * f);
                float sc = 0.55F;
                int w = (int) (font.width(rg.name()) * sc);
                Ui.small(g, font, rg.name(), x - w / 2, y + 10, 0xFF4A2A10, sc);
            }
        } else {
            Ui.small(g, font, "Картографы чертят рельеф…", 20, height - 22, 0xFF5A2E10, 0.6F);
        }
        for (int r = 500; r <= 2000; r += 500) {
            int rr = (int) (r * f);
            for (int a = 0; a < 160; a += 2) {
                double t = a / 160.0 * Math.PI * 2;
                int x = cx + (int) (Math.cos(t) * rr), y = cy + (int) (Math.sin(t) * rr);
                g.fill(x, y, x + 1, y + 1, 0x90604830);
            }
            Ui.small(g, font, r + " м", cx + rr + 2, cy - 4, 0xC0604830, 0.55F);
        }
        for (Net.SiteInfo s : d.sites) {
            if (!s.known) continue;
            int x = cx + (int) (s.dx * f), y = cy + (int) (s.dz * f);
            if (s.outpost) line(g, cx, cy, x, y, s.route >= 2 ? 0xFF2F6FB8 : 0xFF7A4A20, s.route >= 2 ? 1 : 3);
            if (s.trip) {
                line(g, cx, cy, x, y, 0xFF2F7F2F, 2);
                double k = s.tripProgress < 0.5 ? s.tripProgress * 2 : 2 - s.tripProgress * 2;
                Ui.icon(g, Ui.I_PEOPLE, cx + (int) ((x - cx) * k) - 5, cy + (int) ((y - cy) * k) - 5, 10);
            }
        }
        Ui.icon(g, Ui.I_GEN, cx - 10, cy - 12, 20);
        Ui.small(g, font, "Предел", cx - 12, cy + 9, 0xFF5A2E10, 0.6F);
        for (Net.SiteInfo s : d.sites) {
            if (!s.known) continue;
            Wastes.Kind k = Wastes.Kind.values()[s.kind];
            int x = cx + (int) (s.dx * f), y = cy + (int) (s.dz * f);
            boolean hov = Math.abs(mx - x) < 9 && Math.abs(my - y) < 9;
            if (s.id == sel || hov) g.fill(x - 10, y - 10, x + 10, y + 10, s.id == sel ? 0x60FFD040 : 0x40FFFFFF);
            Ui.icon(g, Ui.I_SITE + s.kind, x - 8, y - 8, 16);
            if (!s.explored) Ui.small(g, font, "?", x + 7, y - 9, 0xFF5A2E10, 0.8F);
            if (s.outpost) Ui.icon(g, Ui.I_HUB, x + 4, y + 2, 7);
            if (hov || s.id == sel) Ui.small(g, font, k.ru, x + 10, y + 3, 0xFF3A2008, 0.6F);
        }
        g.disableScissor();
        Ui.icon(g, Ui.I_COMPASS, 18, top() + 10, 24);
        // панель места
        int px = width - panel() - 4;
        Ui.panel(g, px, top() - 4, panel(), height - top());
        Net.SiteInfo s = site(sel);
        int y = top() + 8, x = px + 10;
        if (s == null) {
            Ui.small(g, font, "Выберите место на карте", x, y, Ui.GOLD, 0.68F);
            y += 12;
            for (var line : font.split(Component.literal("Экспедиции отрядов разведывают места и открывают новые. На местах с добычей ставят аванпост — он даёт ресурсы каждую неделю. "
                    + "Игроки могут дойти до места сами: там постройка, сигнальный дым и ящик с добычей. На морозе тело остывает!"), (int) ((panel() - 22) / 0.6F))) {
                g.pose().pushPose(); g.pose().translate(x, y, 0); g.pose().scale(0.6F, 0.6F, 1); g.drawString(font, line, 0, 0, Ui.CREAM, true); g.pose().popPose();
                y += 7;
            }
        } else {
            Wastes.Kind k = Wastes.Kind.values()[s.kind];
            Ui.icon(g, Ui.I_SITE + s.kind, x, y, 22);
            Ui.small(g, font, k.ru, x + 26, y + 2, Ui.GOLD, 0.75F);
            Ui.small(g, font, s.explored ? "разведано" : "не разведано", x + 26, y + 12, s.explored ? Ui.GREEN : Ui.DIM, 0.55F);
            y += 28;
            Ui.inset(g, x - 2, y - 2, panel() - 16, 60);
            Ui.small(g, font, s.dist + " м от генератора", x + 2, y + 2, Ui.CREAM, 0.6F);
            Ui.small(g, font, "координаты " + (d.cx + s.dx) + ", " + (d.cz + s.dz), x + 2, y + 10, Ui.CREAM, 0.6F);
            Ui.small(g, font, "опасность " + "▲".repeat(k.danger), x + 2, y + 18, Ui.RED, 0.6F);
            if (k.yield != null) {
                Ui.icon(g, Ui.RES_ICON[k.yield.ordinal()], x + 2, y + 26, 9);
                Ui.small(g, font, "аванпост: " + CityHud.num(k.perWeek) + " в неделю", x + 13, y + 27, 0xFFB8D8A0, 0.6F);
            }
            if (s.outpost) Ui.small(g, font, (s.route >= 2 ? "небесный путь (×2)" : "тропа") + (s.colony ? " · КОЛОНИЯ" : ""), x + 2, y + 36, 0xFF8FC0F0, 0.6F);
            if (s.trip) {
                Ui.small(g, font, "экспедиция в пути", x + 2, y + 44, Ui.GREEN, 0.6F);
                Ui.bar(g, x + 2, y + 51, panel() - 24, 3, s.tripProgress, 0x6FCF6A);
            }
        }
        if (!d.canAct) Ui.small(g, font, "Приказы — у распорядителя", x, height - 78, 0xFFC8B080, 0.58F);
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
            if (Math.abs(mx - x) < 9 && Math.abs(my - y) < 9) { sel = s.id; buttons(); return true; }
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
