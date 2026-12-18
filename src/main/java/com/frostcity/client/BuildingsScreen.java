package com.frostcity.client;

import com.frostcity.city.Building;
import com.frostcity.city.DType;
import com.frostcity.net.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Постройки района: что стоит, что строится, что можно заложить (цена, действие, кому из фракций по душе). */
public class BuildingsScreen extends Screen {
    final Screen back;
    final int q, r;
    int x, y, w, h;
    double scroll;
    int maxScroll;

    public BuildingsScreen(Screen back, Net.TileInfo t) {
        super(Component.literal("Постройки района"));
        this.back = back;
        this.q = t.q;
        this.r = t.r;
    }

    Net.TileInfo tile() {
        var m = ClientState.map;
        if (m == null) return null;
        for (var t : m.tiles) if (t.q == q && t.r == r) return t;
        return null;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        w = Math.min(width - 20, 360);
        h = Math.min(height - 20, 260);
        x = (width - w) / 2;
        y = (height - h) / 2;
        rebuild();
    }

    int seenVersion = -1;

    @Override
    public void tick() {
        if (seenVersion != ClientState.mapVersion) { seenVersion = ClientState.mapVersion; rebuild(); }
    }

    final List<int[]> cards = new ArrayList<>();

    void rebuild() {
        clearWidgets();
        addRenderableWidget(new Ui.FButton(x + w - 64, y + h - 22, 56, 16, "Назад", b -> minecraft.setScreen(back)));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Ui.backdrop(g, width, height);
        Ui.panel(g, x, y, w, h);
        var t = tile();
        if (t == null) { super.render(g, mx, my, pt); return; }
        DType type = DType.values()[t.dtype];
        Ui.title(g, font, "ПОСТРОЙКИ · " + t.dname.toUpperCase(), x + w / 2, y + 8, 1F);
        List<String> have = t.buildings.isEmpty() ? List.of() : Arrays.asList(t.buildings.split(","));
        Ui.small(g, font, "Слотов: " + have.size() + " из " + t.slots + " — каждая клетка района даёт слот", x + 12, y + 22, Ui.DIM, 0.62F);
        boolean can = ClientState.map != null && ClientState.map.canAct;
        cards.clear();
        int cy = y + 32 - (int) scroll, cx = x + 10, cw = w - 20;
        g.enableScissor(x + 6, y + 30, x + w - 6, y + h - 26);
        for (Building b : Building.values()) {
            if (b.type != type) continue;
            boolean built = have.contains(b.name()), building = t.queued.equals(b.name());
            List<FormattedCharSequence> lines = font.split(Component.literal(b.desc), (int) ((cw - 110) / 0.62F));
            int ch = Math.max(30, 16 + lines.size() * 7);
            Ui.inset(g, cx, cy, cw, ch);
            Ui.icon(g, Ui.DISTRICT_ICON[type.ordinal()], cx + 5, cy + 5, 16);
            Ui.small(g, font, b.ru, cx + 26, cy + 5, built ? Ui.GREEN : Ui.GOLD, 0.8F);
            for (int i = 0; i < lines.size(); i++) {
                g.pose().pushPose();
                g.pose().translate(cx + 26, cy + 15 + i * 7, 0);
                g.pose().scale(0.62F, 0.62F, 1);
                g.drawString(font, lines.get(i), 0, 0, Ui.CREAM, false);
                g.pose().popPose();
            }
            int rx = cx + cw - 82;
            if (b.likes != null) {
                Ui.icon(g, Ui.I_EMBLEM + b.likes.ordinal(), rx - 26, cy + 4, 10);
                if (b.dislikes != null) Ui.icon(g, Ui.I_EMBLEM + b.dislikes.ordinal(), rx - 14, cy + 4, 10);
            }
            if (built) {
                Ui.small(g, font, "✔ стоит", rx, cy + 5, Ui.GREEN, 0.7F);
                if (can) button(g, rx, cy + 15, 74, "Снести", mx, my, 0xFF6B3A2E, -2 - b.ordinal());
            } else if (building) {
                Ui.small(g, font, "Строится " + Math.round(t.qProgress * 100) + "%", rx, cy + 5, Ui.ICE, 0.65F);
                Ui.bar(g, rx, cy + 16, 74, 4, t.qProgress, 0x7FB2FF);
            } else {
                Ui.icon(g, Ui.I_STAMP, rx, cy + 3, 9);
                Ui.small(g, font, String.valueOf(b.stamps), rx + 11, cy + 5, Ui.CREAM, 0.6F);
                Ui.icon(g, Ui.I_PREFAB, rx + 34, cy + 3, 9);
                Ui.small(g, font, String.valueOf(b.prefabs), rx + 45, cy + 5, Ui.CREAM, 0.6F);
                Ui.small(g, font, b.days + " дн.", rx + 60, cy + 5, Ui.DIM, 0.55F);
                boolean ok = can && t.queued.isEmpty() && have.size() < t.slots;
                button(g, rx, cy + 15, 74, ok ? "Заложить" : have.size() >= t.slots ? "Нет слота" : !t.queued.isEmpty() ? "Идёт стройка" : "Распорядитель", mx, my, ok ? 0xFF8C5A1E : 0xFF3A3630, ok ? b.ordinal() : -1000);
            }
            cy += ch + 4;
        }
        g.disableScissor();
        maxScroll = Math.max(0, cy + (int) scroll - (y + h - 26));
        Ui.small(g, font, "Эмблемы справа: кому из фракций постройка по душе и кому нет", x + 12, y + h - 18, Ui.DIM, 0.55F);
        super.render(g, mx, my, pt);
    }

    void button(GuiGraphics g, int bx, int by, int bw, String s, int mx, int my, int col, int id) {
        boolean hov = mx >= bx && mx < bx + bw && my >= by && my < by + 11 && id > -1000;
        g.fill(bx, by, bx + bw, by + 11, hov ? (col | 0x00202020) : col);
        g.fill(bx, by, bx + bw, by + 1, 0x50FFFFFF);
        Ui.small(g, font, s, bx + bw / 2F - font.width(s) * 0.33F, by + 2.5F, 0xFFFFF4DC, 0.66F);
        cards.add(new int[]{bx, by, bw, 11, id});
    }

    @Override
    public boolean mouseClicked(double mx, double my, int b) {
        for (int[] c : cards) {
            if (mx < c[0] || mx >= c[0] + c[2] || my < c[1] || my >= c[1] + c[3] || c[4] <= -1000) continue;
            int id = c[4];
            if (id >= 0) Net.CH.sendToServer(new Net.MapAct(Net.A_BUILDING, q, r, id));
            else if (id <= -2) Net.CH.sendToServer(new Net.MapAct(Net.A_UNBUILD, q, r, -2 - id));
            Net.CH.sendToServer(new Net.MapReq());
            return true;
        }
        return super.mouseClicked(mx, my, b);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double d) {
        scroll = Math.max(0, Math.min(maxScroll, scroll - d * 16));
        return true;
    }

    @Override
    public void onClose() { minecraft.setScreen(back); }
}
