package com.frostcity.client;

import com.frostcity.city.City;
import com.frostcity.city.DType;
import com.frostcity.city.Dep;
import com.frostcity.city.Faction;
import com.frostcity.city.Hex;
import com.frostcity.city.Hub;
import com.frostcity.net.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Карта города на синьке: гексы льда и залежей, районы с иконками, стройки с полосой готовности, кварталы фракций
 * (цветная кайма и эмблема). Справа — латунная панель клетки и приказы распорядителя.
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

    int panelW() { return 158; }

    int top() { return 50; }

    int mapX0() { return 6; }

    int mapX1() { return width - panelW() - 6; }

    int mapCx() { return (mapX0() + mapX1()) / 2 + panX; }

    int mapCy() { return (top() + height - 6) / 2 + panY; }

    float scale() {
        Net.MapData m = ClientState.map;
        int rad = m == null ? 4 : m.radius;
        float fw = (mapX1() - mapX0() - 16) / (float) ((2 * rad + 1) * Hex.DX + 12);
        float fh = (height - top() - 18) / (float) ((2 * rad + 1) * Hex.DZ * 0.87F + 12);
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

    private void act(int a, int arg) { Net.CH.sendToServer(new Net.MapAct(a, selQ, selR, arg)); }

    private Ui.FButton add(int x, int y, int w, int h, String s, boolean active, int icon, Runnable r) {
        Ui.FButton b = new Ui.FButton(x, y, w, h, s, bb -> r.run());
        if (icon >= 0) b.icon(icon);
        b.active = active;
        addRenderableWidget(b);
        return b;
    }

    private void buttons() {
        clearWidgets();
        Net.MapData m = ClientState.map;
        if (m == null) return;
        int px = width - panelW() - 2, bw = (panelW() - 16) / 3;
        add(px + 8, height - 24, bw, 16, "Идеи", true, Ui.I_IDEA, () -> minecraft.setScreen(new IdeasScreen()));
        add(px + 8 + bw + 1, height - 24, bw, 16, "Совет", true, Ui.I_COUNCIL, ClientState::openCouncil);
        add(px + 8 + 2 * (bw + 1), height - 24, bw, 16, "Пустошь", true, Ui.I_COMPASS, ClientState::openWastes);
        Net.TileInfo t = selected();
        if (t == null) return;
        int x = px + 8, w = panelW() - 16;
        int y = 150;
        City.TState st = City.TState.values()[t.state];
        boolean can = m.canAct;
        if (st == City.TState.ICE) {
            add(x, y, w, 16, "Ледолом · " + City.BREAK_STAMPS + " тал. · " + City.BREAK_PREFABS + " преф.", can, Ui.I_ICE, () -> act(Net.A_BREAK, 0));
        } else if (st == City.TState.CLEAR) {
            boolean dep = t.dep != Dep.NONE.ordinal();
            for (DType d : DType.values()) {
                if (d == DType.GENERATOR || dep != (d == DType.EXTRACTION)) continue;
                boolean expand = adjacentType(t, d);
                int stp = expand ? d.stamps / 2 : d.stamps, pf = expand ? d.prefabs / 2 : d.prefabs;
                add(x, y, w, 14, (expand ? "+ " : "") + d.ru + " · " + stp + "/" + pf, can, Ui.DISTRICT_ICON[d.ordinal()], () -> act(Net.A_BUILD, d.ordinal()));
                y += 15;
            }
            if (!dep) {
                y += 3;
                for (Hub h : Hub.values()) {
                    if (h.need != null && m.ideas[h.need.ordinal()] < 0) continue;
                    if (y > height - 46) break;
                    add(x, y, w, 14, h.ru + " · " + h.stamps + "/" + h.prefabs, can, Ui.I_HUB, () -> act(Net.A_HUB, h.ordinal()));
                    y += 15;
                }
            }
        } else if (t.dtype == DType.GENERATOR.ordinal()) {
            add(x, y, w / 2 - 1, 16, "Слабее", can, -1, () -> act(Net.A_POWER, -1));
            add(x + w / 2 + 1, y, w / 2 - 1, 16, "Сильнее", can, Ui.I_HEAT, () -> act(Net.A_POWER, 1));
        } else if (st == City.TState.BUILT || st == City.TState.BUILDING) {
            if (t.hub < 0 && st == City.TState.BUILT && t.dtype > DType.GENERATOR.ordinal()) {
                int have = t.buildings.isEmpty() ? 0 : t.buildings.split(",").length;
                add(x, y, w, 16, "Постройки района · " + have + "/" + t.slots + (t.queued.isEmpty() ? "" : " · стройка"), true, Ui.I_HOUSE,
                        () -> minecraft.setScreen(new BuildingsScreen(this, t)));
                y += 18;
            }
            if (t.hub < 0 && t.dtype == DType.INDUSTRIAL.ordinal()) {
                add(x, y, w, 16, "Делать: " + (t.mode == 0 ? "префабы" : "товары"), can, t.mode == 0 ? Ui.I_PREFAB : Ui.I_GOODS, () -> act(Net.A_MODE, 0));
                y += 18;
            }
            if (Hex.dist(t.q, t.r) > 1) {
                Faction cur = t.owner >= 0 ? Faction.values()[t.owner] : null;
                Faction nx = nextFaction(cur);
                add(x, y, w, 16, "Квартал: " + (nx == null ? "общий" : nx.ru), can, nx == null ? Ui.I_PEOPLE : Ui.I_EMBLEM + nx.ordinal(), () -> act(Net.A_OWNER, nx == null ? -1 : nx.ordinal()));
                y += 18;
            }
            add(x, y, w, 16, "Снести клетку", can, -1, () -> act(Net.A_DEMOLISH, 0));
        }
    }

    Faction nextFaction(Faction cur) {
        Faction[] all = Faction.values();
        int i = cur == null ? -1 : cur.ordinal();
        for (int j = i + 1; j < all.length; j++) if (ClientState.council == null || ClientState.council.active[j]) return all[j];
        return null;
    }

    boolean adjacentType(Net.TileInfo t, DType d) {
        for (int[] n : Hex.NEIGH) {
            Net.TileInfo o = byKey.get(Hex.key(t.q + n[0], t.r + n[1]));
            if (o != null && o.dtype == d.ordinal() && o.hub < 0 && (o.state == City.TState.BUILT.ordinal() || o.state == City.TState.BUILDING.ordinal())) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ рисование
    static int fillColor(Net.TileInfo t, long time) {
        City.TState st = City.TState.values()[t.state];
        return switch (st) {
            case ICE -> t.dep != Dep.NONE.ordinal() ? 0xE07A9CC2 : 0xE0A9C6E2;
            case BREAKING -> ((time / 8) % 2 == 0) ? 0xE09FC0E0 : 0xE0C8DCEC;
            case CLEAR -> 0xE0D8D2C2;
            case DEMOLISH -> 0xE0606468;
            default -> {
                int c = t.hub >= 0 ? Hub.COLOR : t.dtype >= 0 ? DType.values()[t.dtype].color : 0x888888;
                if (st == City.TState.BUILDING) c = mix(c, 0x203040, 0.5F);
                yield 0xF0000000 | c;
            }
        };
    }

    /** Слой тепла: синее — мёрзнут, оранжевое — тепло, светлое — с запасом. */
    public static boolean heatLayer;

    static int heatColor(Net.TileInfo t) {
        if (t.heat < 0) return t.state == City.TState.ICE.ordinal() ? 0xC0405468 : 0xC0605A54;
        float h = t.heat;
        int c = h < 0.5F ? mix(0x2A4E9A, 0x6A9AD8, h / 0.5F) : h < 1F ? mix(0x6A9AD8, 0xE07A2A, (h - 0.5F) / 0.5F) : mix(0xE07A2A, 0xFFD27A, Math.min(1, (h - 1) / 0.3F));
        return 0xF0000000 | c;
    }

    static int mix(int a, int b, float k) {
        int r = (int) (((a >> 16) & 255) * (1 - k) + ((b >> 16) & 255) * k);
        int g = (int) (((a >> 8) & 255) * (1 - k) + ((b >> 8) & 255) * k);
        int bl = (int) ((a & 255) * (1 - k) + (b & 255) * k);
        return (r << 16) | (g << 8) | bl;
    }

    long hovered(double mx, double my) {
        if (mx < mapX0() || mx > mapX1() || my < top()) return Long.MIN_VALUE;
        float f = scale();
        int x = (int) Math.floor((mx - mapCx()) / f), z = (int) Math.floor((my - mapCy()) / f);
        long k = Hex.at(x, z);
        return byKey.containsKey(k) ? k : Long.MIN_VALUE;
    }

    int tileIcon(Net.TileInfo t) {
        City.TState st = City.TState.values()[t.state];
        if (t.hub >= 0) return Ui.I_HUB;
        if (st == City.TState.ICE || st == City.TState.BREAKING || (st == City.TState.CLEAR && t.dep != Dep.NONE.ordinal())) {
            return switch (Dep.values()[t.dep]) {
                case COAL, OIL -> Ui.I_FUEL;
                case MATERIALS -> Ui.I_MAT;
                case PREFABS -> Ui.I_PREFAB;
                case CORES -> Ui.I_CORE;
                default -> -1;
            };
        }
        if (t.dtype >= 0) return Ui.DISTRICT_ICON[t.dtype];
        return -1;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Ui.backdrop(g, width, height);
        Net.Hud d = ClientState.hud;
        if (d != null && d.founded) CityHud.panel(g, font, width, 2, d);
        Net.MapData m = ClientState.map;
        Ui.panel(g, mapX0() - 4, top() - 4, mapX1() - mapX0() + 8, height - top());
        Ui.tile(g, Ui.BLUEPRINT, mapX0() + 6, top() + 6, mapX1() - mapX0() - 12, height - top() - 16, 96);
        if (m == null) {
            g.drawCenteredString(font, "Разворачиваю карту…", (mapX0() + mapX1()) / 2, height / 2, Ui.CREAM);
            super.render(g, mx, my, pt);
            return;
        }
        g.enableScissor(mapX0() + 6, top() + 6, mapX1() - 6, height - 10);
        float f = scale();
        long time = minecraft.level == null ? 0 : minecraft.level.getGameTime();
        long hov = hovered(mx, my);
        for (Net.TileInfo t : m.tiles) {
            int cx = Hex.cx(t.q, t.r), cz = Hex.cz(t.q, t.r);
            long k = Hex.key(t.q, t.r);
            boolean isSel = sel && t.q == selQ && t.r == selR;
            int fill = heatLayer ? heatColor(t) : fillColor(t, time);
            int border = isSel ? 0xFFFFD36A : k == hov ? 0xFFFFFFFF : t.owner >= 0 ? 0xFF000000 | Faction.values()[t.owner].color : 0xFF1A2E4A;
            g.pose().pushPose();
            g.pose().translate(mapCx() + cx * f, mapCy() + cz * f, 0);
            g.pose().scale(f, f, 1);
            for (int z = Hex.ZMIN; z <= Hex.ZMAX; z++) {
                int[] row = Hex.ROWS[z - Hex.ZMIN];
                if (row[0] > row[1]) continue;
                g.fill(row[0], z, row[1] + 1, z + 1, border);
                if (row[2] <= row[3]) g.fill(row[2], z, row[3] + 1, z + 1, fill);
            }
            City.TState st = City.TState.values()[t.state];
            if (st == City.TState.BREAKING || st == City.TState.BUILDING || st == City.TState.DEMOLISH) {
                g.fill(-13, 9, 13, 13, 0xFF101820);
                g.fill(-12, 10, -12 + (int) (24 * t.progress), 12, 0xFF7FE07A);
            }
            g.pose().popPose();
            int ic = tileIcon(t);
            if (ic >= 0) {
                int sz = Math.max(8, Math.min(24, (int) (f * 18)));
                Ui.icon(g, ic, (int) (mapCx() + cx * f) - sz / 2, (int) (mapCy() + cz * f) - sz / 2 - 1, sz);
            }
            if (t.owner >= 0 && f > 0.35F) {
                int sz = Math.max(6, (int) (f * 9));
                Ui.icon(g, Ui.I_EMBLEM + t.owner, (int) (mapCx() + cx * f) + sz / 2, (int) (mapCy() + cz * f) - sz - 2, sz);
            }
        }
        g.disableScissor();
        Ui.icon(g, Ui.I_COMPASS, mapX0() + 10, top() + 10, 20);
        // переключатель слоя тепла и легенда
        int lx = mapX0() + 36, ly = top() + 12;
        boolean lh = mx >= lx && mx < lx + 74 && my >= ly && my < ly + 13;
        g.fill(lx - 1, ly - 1, lx + 75, ly + 14, 0xFF6B4A1E);
        g.fill(lx, ly, lx + 74, ly + 13, heatLayer ? 0xFF8A4A1A : lh ? 0xFF3A3430 : 0xFF221C18);
        Ui.icon(g, Ui.I_HEAT, lx + 2, ly + 1, 11);
        Ui.small(g, font, heatLayer ? "Слой: тепло" : "Слой: районы", lx + 15, ly + 3.5F, 0xFFFFF0D8, 0.62F);
        heatBtn = new int[]{lx, ly, 74, 13};
        if (heatLayer) {
            int gx = lx + 80;
            for (int i = 0; i < 60; i++) {
                float hv = i / 60F * 1.3F;
                Net.TileInfo tmp = new Net.TileInfo();
                tmp.heat = hv;
                g.fill(gx + i, ly + 3, gx + i + 1, ly + 9, heatColor(tmp));
            }
            Ui.small(g, font, "мёрзнут", gx, ly + 10, 0xFF9CC8F0, 0.5F);
            Ui.small(g, font, "тепло", gx + 40, ly + 10, 0xFFFFC080, 0.5F);
        }
        Ui.small(g, font, "колесо — масштаб · ПКМ — сдвиг · M — закрыть", mapX0() + 10, height - 18, 0xC0BFD6F0, 0.6F);
        sidePanel(g, m);
        super.render(g, mx, my, pt);
        if (hov != Long.MIN_VALUE) {
            Net.TileInfo t = byKey.get(hov);
            if (t != null) g.renderTooltip(font, Component.literal(tileName(t)), mx, my);
        }
    }

    int[] heatBtn;

    @Override
    public boolean mouseClicked(double mx, double my, int b) {
        if (heatBtn != null && mx >= heatBtn[0] && mx < heatBtn[0] + heatBtn[2] && my >= heatBtn[1] && my < heatBtn[1] + heatBtn[3]) {
            heatLayer = !heatLayer;
            minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1.2F, 0.4F));
            return true;
        }
        return mouseClickedMap(mx, my, b);
    }

    String tileName(Net.TileInfo t) {
        City.TState st = City.TState.values()[t.state];
        if (t.hub >= 0) return Hub.values()[t.hub].ru;
        if (!t.dname.isEmpty()) return t.dname + (t.owner >= 0 ? " · квартал «" + Faction.values()[t.owner].ru + "»" : "");
        if (st == City.TState.ICE) return t.dep != Dep.NONE.ordinal() ? "Лёд · под ним " + Dep.values()[t.dep].ru.toLowerCase() : "Вековой лёд";
        return st == City.TState.CLEAR ? "Расчищено" : "Клетка " + t.q + ":" + t.r;
    }

    void sidePanel(GuiGraphics g, Net.MapData m) {
        int px = width - panelW() - 2, pw = panelW();
        Ui.panel(g, px, top() - 4, pw, height - top());
        Net.TileInfo t = selected();
        int y = top() + 8, x = px + 10;
        if (!m.canAct) {
            Ui.small(g, font, "Только просмотр — приказы у распорядителя", x, y, 0xFFC8B080, 0.55F);
            y += 9;
        }
        if (t == null) {
            Ui.title(g, font, "Город Предел", px + pw / 2, y + 2, 1F);
            y += 16;
            Object[][] l = {{Ui.I_ICE, "лёд (снимают ледоломом)"}, {Ui.I_FUEL, "уголь и нефть подо льдом"}, {Ui.I_MAT, "лом и лес"}, {Ui.I_PREFAB, "руины — префабы"},
                    {Ui.I_CORE, "старые машины — ядра"}, {Ui.I_HOUSE, "жилой район"}, {Ui.I_FOODD, "пищевой"}, {Ui.I_EXTR, "добывающий"},
                    {Ui.I_INDUS, "промышленный"}, {Ui.I_LOGI, "логистический"}, {Ui.I_HUB, "хаб"}};
            for (Object[] o : l) {
                Ui.icon(g, (Integer) o[0], x, y, 11);
                Ui.small(g, font, (String) o[1], x + 14, y + 2, Ui.CREAM, 0.65F);
                y += 12;
            }
            Ui.small(g, font, "Выберите клетку на карте", x, y + 4, Ui.GOLD, 0.65F);
            return;
        }
        City.TState st = City.TState.values()[t.state];
        int ic = tileIcon(t);
        if (ic >= 0) Ui.icon(g, ic, x, y, 22);
        String name = t.hub >= 0 ? Hub.values()[t.hub].ru : !t.dname.isEmpty() ? t.dname : st == City.TState.ICE ? "Вековой лёд" : "Клетка";
        float ny = y + 1;
        for (var line : font.split(Component.literal(name), (int) ((pw - 44) / 0.8F))) {
            g.pose().pushPose(); g.pose().translate(x + 26, ny, 0); g.pose().scale(0.8F, 0.8F, 1); g.drawString(font, line, 0, 0, Ui.GOLD, true); g.pose().popPose();
            ny += 8;
        }
        Ui.small(g, font, "клетка " + t.q + ":" + t.r, x + 26, Math.max(ny, y + 14), Ui.DIM, 0.55F);
        y += 28;
        String state = switch (st) {
            case ICE -> "Вековой лёд";
            case BREAKING -> "Ледолом: " + Math.round(t.progress * 100) + "%";
            case CLEAR -> "Расчищено";
            case BUILDING -> "Стройка: " + Math.round(t.progress * 100) + "%";
            case BUILT -> "Работает";
            case DEMOLISH -> "Снос: " + Math.round(t.progress * 100) + "%";
        };
        Ui.inset(g, x - 2, y - 2, pw - 16, 50);
        Ui.small(g, font, state, x + 2, y + 2, Ui.CREAM, 0.7F);
        y += 11;
        if (t.dep != Dep.NONE.ordinal()) {
            Dep dp = Dep.values()[t.dep];
            Ui.small(g, font, "Залежь: " + dp.ru + " · осталось " + CityHud.num(t.depLeft), x + 2, y, 0xFFD8C090, 0.6F);
            y += 8;
            Ui.small(g, font, CityHud.num(dp.perWeek) + " в неделю", x + 2, y, Ui.DIM, 0.6F);
            y += 8;
        }
        if (t.hub >= 0) {
            for (var line : font.split(Component.literal(Hub.values()[t.hub].about), (int) ((pw - 24) / 0.6F))) {
                g.pose().pushPose(); g.pose().translate(x + 2, y, 0); g.pose().scale(0.6F, 0.6F, 1); g.drawString(font, line, 0, 0, Ui.DIM, true); g.pose().popPose();
                y += 7;
            }
        } else if (t.dtype >= 0 && t.dtype != DType.GENERATOR.ordinal()) {
            DType dt = DType.values()[t.dtype];
            Ui.icon(g, Ui.I_WORK, x + 2, y, 8); Ui.small(g, font, String.valueOf(dt.workers), x + 11, y + 1, Ui.CREAM, 0.6F);
            Ui.icon(g, Ui.I_HEAT, x + 40, y, 8); Ui.small(g, font, String.valueOf(dt.heat), x + 49, y + 1, Ui.CREAM, 0.6F);
            Ui.icon(g, Ui.I_MAT, x + 72, y, 8); Ui.small(g, font, String.valueOf(dt.upkeep), x + 81, y + 1, Ui.CREAM, 0.6F);
            y += 10;
        } else if (t.dtype == DType.GENERATOR.ordinal() && ClientState.hud != null) {
            Ui.small(g, font, "Режим " + ClientState.hud.genPower + "/4 · тепло " + CityHud.num(ClientState.hud.heatSupply), x + 2, y, Ui.EMBER, 0.62F);
            y += 9;
        }
        if (t.owner >= 0) {
            Faction fo = Faction.values()[t.owner];
            Ui.icon(g, Ui.I_EMBLEM + fo.ordinal(), x + 2, y, 9);
            Ui.small(g, font, "Квартал «" + fo.ru + "»", x + 13, y + 1, 0xFF000000 | fo.color, 0.6F);
        }
    }

    boolean mouseClickedMap(double mx, double my, int b) {
        if (super.mouseClicked(mx, my, b)) return true;
        if (b == 0) {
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
