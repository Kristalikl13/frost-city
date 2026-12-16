package com.frostcity.client;

import com.frostcity.city.City;
import com.frostcity.city.DType;
import com.frostcity.city.Dep;
import com.frostcity.city.Hex;
import com.frostcity.city.Hub;
import com.frostcity.net.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Карта города: гексы, лёд, залежи, районы, стройки. Справа — выбранная клетка и приказы
 * (ледолом, новый район или расширение, снос, режим завода, режим генератора).
 */
public class MapScreen extends Screen {
    private int selQ = 0, selR = 0;
    private boolean sel;
    private int builtFor = -1;
    private float zoom = 1F;
    private int panX, panY;
    private final Map<Long, Net.TileInfo> byKey = new HashMap<>();

    public MapScreen() { super(Component.literal("Карта города")); }

    @Override
    public boolean isPauseScreen() { return false; }

    int panelW() { return 150; }

    int mapCx() { return (width - panelW()) / 2 + panX; }

    int mapCy() { return (height + 30) / 2 + panY; }

    float scale() {
        Net.MapData m = ClientState.map;
        int rad = m == null ? 4 : m.radius;
        float fw = (width - panelW() - 20) / (float) ((2 * rad + 1) * Hex.DX + 12);
        float fh = (height - 50) / (float) ((2 * rad + 1) * Hex.DZ * 0.87F + 12);
        return Math.min(fw, fh) * zoom;
    }

    @Override
    public void tick() {
        Net.MapData m = ClientState.map;
        if (m == null) return;
        byKey.clear();
        for (Net.TileInfo t : m.tiles) byKey.put(Hex.key(t.q, t.r), t);
        if (builtFor != ClientState.mapVersion) {
            builtFor = ClientState.mapVersion;
            buttons();
        }
    }

    Net.TileInfo selected() { return sel ? byKey.get(Hex.key(selQ, selR)) : null; }

    private void act(int a, int arg) {
        Net.CH.sendToServer(new Net.MapAct(a, selQ, selR, arg));
    }

    private void buttons() {
        clearWidgets();
        Net.MapData m = ClientState.map;
        Net.TileInfo t = selected();
        if (m == null) return;
        addRenderableWidget(Button.builder(Component.literal("Идеи (J)"), bb -> minecraft.setScreen(new IdeasScreen())).bounds(width - panelW() + 6, height - 24, 70, 18).build());
        addRenderableWidget(Button.builder(Component.literal("Совет (K)"), bb -> ClientState.openCouncil()).bounds(width - 74, height - 24, 68, 18).build());
        addRenderableWidget(Button.builder(Component.literal("Пустошь (L)"), bb -> ClientState.openWastes()).bounds(width - panelW() + 6, height - 44, panelW() - 12, 18).build());
        if (t == null) return;
        int x = width - panelW() + 6, w = panelW() - 12;
        int y = 118;
        City.TState st = City.TState.values()[t.state];
        boolean can = m.canAct;
        if (st == City.TState.ICE) {
            add(x, y, w, "Ледолом (" + City.BREAK_STAMPS + " тал., " + City.BREAK_PREFABS + " преф.)", can, () -> act(Net.A_BREAK, 0));
        } else if (st == City.TState.CLEAR) {
            boolean dep = t.dep != Dep.NONE.ordinal();
            for (DType d : DType.values()) {
                if (d == DType.GENERATOR) continue;
                if (dep != (d == DType.EXTRACTION)) continue;
                boolean expand = adjacentType(t, d);
                int stp = expand ? d.stamps / 2 : d.stamps, pf = expand ? d.prefabs / 2 : d.prefabs;
                add(x, y, w, (expand ? "Расширить: " : "") + d.ru + " (" + stp + "/" + pf + ")", can, () -> act(Net.A_BUILD, d.ordinal()), 14);
                y += 15;
            }
            if (!dep) {
                y += 3;
                for (Hub h : Hub.values()) {
                    if (h.need != null && m.ideas[h.need.ordinal()] < 0) continue;
                    add(x, y, w, "Хаб: " + h.ru + " (" + h.stamps + "/" + h.prefabs + ")", can, () -> act(Net.A_HUB, h.ordinal()), 14);
                    y += 15;
                }
            }
        } else if (t.dtype == DType.GENERATOR.ordinal()) {
            add(x, y, w / 2 - 2, "Слабее", can, () -> act(Net.A_POWER, -1));
            add(x + w / 2 + 2, y, w / 2 - 2, "Сильнее", can, () -> act(Net.A_POWER, 1));
        } else if (st == City.TState.BUILT || st == City.TState.BUILDING) {
            if (t.hub < 0 && t.dtype == DType.INDUSTRIAL.ordinal()) {
                add(x, y, w, "Делать: " + (t.mode == 0 ? "префабы" : "товары"), can, () -> act(Net.A_MODE, 0));
                y += 22;
            }
            add(x, y, w, "Снести клетку", can, () -> act(Net.A_DEMOLISH, 0));
        }
    }

    boolean adjacentType(Net.TileInfo t, DType d) {
        for (int[] n : Hex.NEIGH) {
            Net.TileInfo o = byKey.get(Hex.key(t.q + n[0], t.r + n[1]));
            if (o != null && o.dtype == d.ordinal() && (o.state == City.TState.BUILT.ordinal() || o.state == City.TState.BUILDING.ordinal())) return true;
        }
        return false;
    }

    private int hubRow;

    private void add(int x, int y, int w, String s, boolean active, Runnable r) { add(x, y, w, s, active, r, 20); }

    private void add(int x, int y, int w, String s, boolean active, Runnable r, int h) {
        Button b = Button.builder(Component.literal(s), bb -> r.run()).bounds(x, y, w, h).build();
        b.active = active;
        addRenderableWidget(b);
    }

    // ------------------------------------------------------------------ рисование
    static int stateColor(Net.TileInfo t, long time) {
        City.TState st = City.TState.values()[t.state];
        switch (st) {
            case ICE: return t.dep != Dep.NONE.ordinal() ? 0xFF8FA8C0 : 0xFFAFC4D8;
            case BREAKING: return ((time / 8) % 2 == 0) ? 0xFF9FC0E0 : 0xFFC8D8E8;
            case CLEAR: return t.dep != Dep.NONE.ordinal() ? 0xFFB8A890 : 0xFFD8D0C0;
            case DEMOLISH: return 0xFF707070;
            default: {
                int c = t.hub >= 0 ? Hub.COLOR : t.dtype >= 0 ? DType.values()[t.dtype].color : 0x888888;
                if (st == City.TState.BUILDING) c = mix(c, 0x404040, 0.45F);
                return 0xFF000000 | c;
            }
        }
    }

    static int mix(int a, int b, float k) {
        int r = (int) (((a >> 16) & 255) * (1 - k) + ((b >> 16) & 255) * k);
        int g = (int) (((a >> 8) & 255) * (1 - k) + ((b >> 8) & 255) * k);
        int bl = (int) ((a & 255) * (1 - k) + (b & 255) * k);
        return (r << 16) | (g << 8) | bl;
    }

    long hovered(double mx, double my) {
        float f = scale();
        int x = (int) Math.floor((mx - mapCx()) / f), z = (int) Math.floor((my - mapCy()) / f);
        long k = Hex.at(x, z);
        return byKey.containsKey(k) ? k : Long.MIN_VALUE;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0xF0181C22);
        Net.Hud d = ClientState.hud;
        if (d != null && d.founded) CityHud.panel(g, font, width, 1, d);
        Net.MapData m = ClientState.map;
        if (m == null) {
            g.drawCenteredString(font, "Загрузка карты…", width / 2, height / 2, 0xFFFFFF);
            return;
        }
        float f = scale();
        long time = minecraft.level == null ? 0 : minecraft.level.getGameTime();
        long hov = hovered(mx, my);
        // гексы
        for (Net.TileInfo t : m.tiles) {
            int cx = Hex.cx(t.q, t.r), cz = Hex.cz(t.q, t.r);
            int fill = stateColor(t, time);
            long k = Hex.key(t.q, t.r);
            boolean isSel = sel && t.q == selQ && t.r == selR;
            int border = isSel ? 0xFFFFE070 : k == hov ? 0xFFFFFFFF : 0xFF2A3038;
            g.pose().pushPose();
            g.pose().translate(mapCx() + cx * f, mapCy() + cz * f, 0);
            g.pose().scale(f, f, 1);
            for (int z = Hex.ZMIN; z <= Hex.ZMAX; z++) {
                int[] row = Hex.ROWS[z - Hex.ZMIN];
                if (row[0] > row[1]) continue;
                g.fill(row[0], z, row[1] + 1, z + 1, border);
                if (row[2] <= row[3]) g.fill(row[2], z, row[3] + 1, z + 1, fill);
            }
            // полоса готовности
            City.TState st = City.TState.values()[t.state];
            if (st == City.TState.BREAKING || st == City.TState.BUILDING || st == City.TState.DEMOLISH) {
                g.fill(-12, 8, 12, 11, 0xFF202020);
                g.fill(-12, 8, -12 + (int) (24 * t.progress), 11, 0xFF60E060);
            }
            g.pose().popPose();
            // подпись
            String lbl = "";
            int lc = 0xFFFFFF;
            if (t.dtype >= 0 && st != City.TState.ICE) lbl = DType.values()[t.dtype].letter;
            if (t.hub >= 0) lbl = Hub.values()[t.hub].tag;
            if (t.dep != Dep.NONE.ordinal() && (st == City.TState.ICE || st == City.TState.CLEAR || st == City.TState.BREAKING)) { lbl = Dep.values()[t.dep].tag; lc = 0x202020; }
            if (st == City.TState.ICE && t.dep == Dep.NONE.ordinal()) lbl = "";
            if (!lbl.isEmpty()) {
                float ts = Math.max(0.6F, Math.min(1.6F, f * 2.2F));
                g.pose().pushPose();
                g.pose().translate(mapCx() + cx * f, mapCy() + cz * f - 4 * ts, 0);
                g.pose().scale(ts, ts, 1);
                g.drawString(font, lbl, -font.width(lbl) / 2, 0, 0xFF000000 | lc, lc == 0xFFFFFF);
                g.pose().popPose();
            }
        }
        // панель справа
        int px = width - panelW();
        g.fill(px, 34, width, height, 0xC0101418);
        g.fill(px, 34, px + 1, height, 0xFFE0A040);
        Net.TileInfo t = selected();
        int y = 40;
        if (!m.canAct) { g.drawString(font, "Только просмотр:", px + 6, y, 0xFFB0A080); y += 10; g.drawString(font, "приказы — у распорядителя", px + 6, y, 0xFFB0A080); y += 14; }
        if (t == null) {
            g.drawString(font, "Выберите клетку", px + 6, y, 0xFFE8E4D8);
            y += 14;
            legend(g, px + 6, y);
        } else {
            City.TState st = City.TState.values()[t.state];
            g.drawString(font, "Клетка " + t.q + ":" + t.r, px + 6, y, 0xFFFFE070);
            y += 12;
            String state = switch (st) {
                case ICE -> "Вековой лёд";
                case BREAKING -> "Ледолом: " + Math.round(t.progress * 100) + "%";
                case CLEAR -> "Расчищено";
                case BUILDING -> "Стройка: " + Math.round(t.progress * 100) + "%";
                case BUILT -> "Работает";
                case DEMOLISH -> "Снос: " + Math.round(t.progress * 100) + "%";
            };
            g.drawString(font, state, px + 6, y, 0xFFE8E4D8);
            y += 12;
            if (t.dep != Dep.NONE.ordinal()) {
                Dep dp = Dep.values()[t.dep];
                g.drawString(font, "Залежь: " + dp.ru, px + 6, y, 0xFFC0B090);
                y += 10;
                g.drawString(font, "Осталось " + CityHud.num(t.depLeft) + ", " + CityHud.num(dp.perWeek) + "/нед", px + 6, y, 0xFFA09880);
                y += 12;
            }
            if (t.hub >= 0) {
                Hub h = Hub.values()[t.hub];
                g.drawString(font, h.ru, px + 6, y, 0xFFE0A040);
                y += 10;
                for (var line : font.split(Component.literal(h.about), panelW() - 12)) { g.drawString(font, line, px + 6, y, 0xFFA0A0A0); y += 10; }
            }
            if (!t.dname.isEmpty() && t.hub < 0) {
                for (var line : font.split(Component.literal(t.dname), panelW() - 12)) { g.drawString(font, line, px + 6, y, 0xFFE0A040); y += 10; }
                if (t.dtype >= 0) {
                    DType dt = DType.values()[t.dtype];
                    if (dt != DType.GENERATOR) {
                        g.drawString(font, "Руки " + dt.workers + " · тепло " + dt.heat + " · мат. " + dt.upkeep, px + 6, y, 0xFFA0A0A0);
                        y += 10;
                    } else if (ClientState.hud != null) {
                        g.drawString(font, "Режим " + ClientState.hud.genPower + "/4, тепло " + CityHud.num(ClientState.hud.heatSupply), px + 6, y, 0xFFE07020);
                        y += 10;
                    }
                }
            }
        }
        super.render(g, mx, my, pt);
        g.drawString(font, "Колесо — масштаб, ПКМ+тянуть — сдвиг, M/Esc — закрыть", 6, height - 11, 0xFF808890);
    }

    void legend(GuiGraphics g, int x, int y) {
        Object[][] l = {{0xAFC4D8, "лёд"}, {0x8FA8C0, "лёд над залежью"}, {0xD8D0C0, "расчищено"}};
        for (Object[] o : l) { g.fill(x, y + 1, x + 7, y + 8, 0xFF000000 | (Integer) o[0]); g.drawString(font, (String) o[1], x + 10, y, 0xFFC0C0C0); y += 10; }
        for (DType d : DType.values()) { g.fill(x, y + 1, x + 7, y + 8, 0xFF000000 | d.color); g.drawString(font, d.letter + " — " + d.ru, x + 10, y, 0xFFC0C0C0); y += 10; }
        y += 4;
        for (Dep d : Dep.values()) { if (d == Dep.NONE) continue; g.drawString(font, d.tag + " — " + d.ru, x, y, 0xFFA09880); y += 10; }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int b) {
        if (super.mouseClicked(mx, my, b)) return true;
        if (mx < width - panelW() && b == 0) {
            long k = hovered(mx, my);
            if (k != Long.MIN_VALUE) {
                sel = true;
                selQ = Hex.q(k);
                selR = Hex.r(k);
                buttons();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int b, double dx, double dy) {
        if (b == 1) { panX += (int) dx; panY += (int) dy; return true; }
        return super.mouseDragged(mx, my, b, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double d) {
        zoom = Math.max(0.6F, Math.min(3F, zoom * (d > 0 ? 1.15F : 1 / 1.15F)));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int sc, int mods) {
        if (ClientSetup.MAP_KEY.matches(key, sc)) { onClose(); return true; }
        return super.keyPressed(key, sc, mods);
    }

    /** Для автосъёмки: выбрать клетку программно. */
    public void select(int q, int r) { sel = true; selQ = q; selR = r; buttons(); }
}
