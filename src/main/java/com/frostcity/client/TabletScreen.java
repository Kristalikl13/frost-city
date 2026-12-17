package com.frostcity.client;

import com.frostcity.city.City;
import com.frostcity.city.Notes;
import com.frostcity.city.Res;
import com.frostcity.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Экран планшета: уведомления, город, я, задачи, приложения. Корпус — латунь и вороненое железо, экран светится. */
public class TabletScreen extends Screen {
    static final String[] TABS = {"Сообщения", "Город", "Я", "Задачи", "Карта", "Рейтинг", "Рынок", "Чат", "Летопись", "Приложения"};
    static final int[] TAB_ICON = {Ui.I_COMPASS, Ui.I_GEN, Ui.I_PEOPLE, Ui.I_IDEA, Ui.I_HOUSE, Ui.I_TRUST, Ui.I_STAMP, Ui.I_COUNCIL, Ui.I_CLOCK, Ui.I_HUB};
    static final int T_APPS = 9, T_CHAT = 7, T_MARKET = 6, T_MAP = 4;
    net.minecraft.client.gui.components.EditBox chatBox, priceBox;
    static String chatTo = "";
    static int tab;
    static int filter = -1;   // -1 — все категории
    double scroll;
    int x, y, w, h, sx, sy, sw, sh;
    float open;
    final List<int[]> hot = new ArrayList<>();      // кнопки-ответы: x, y, w, h, индекс уведомления, индекс действия
    final List<Notes.Note> shown = new ArrayList<>();

    public TabletScreen() {
        super(Component.literal("Планшет"));
        Tablet.unread = 0;
        Net.CH.sendToServer(new Net.TabReq());
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        w = Math.min(width - 16, 470);
        h = w * 640 / 1024;
        if (h > height - 16) { h = height - 16; w = h * 1024 / 640; }
        x = (width - w) / 2;
        y = (height - h) / 2;
        float k = w / 1024F;
        sx = x + (int) (64 * k); sy = y + (int) (58 * k); sw = (int) (896 * k); sh = (int) (524 * k);
        int cx = sx + 80;
        chatBox = new net.minecraft.client.gui.components.EditBox(font, cx, sy + sh - 18, sw - 80 - 56, 13, Component.literal("Сообщение"));
        chatBox.setMaxLength(240);
        chatBox.setHint(Component.literal("Сообщение…").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        addRenderableWidget(chatBox);
        priceBox = new net.minecraft.client.gui.components.EditBox(font, cx + 150, sy + sh - 18, 40, 13, Component.literal("Цена"));
        priceBox.setMaxLength(4);
        priceBox.setFilter(s -> s.matches("\\d*"));
        priceBox.setValue("10");
        addRenderableWidget(priceBox);
        boxes();
    }

    void boxes() {
        if (chatBox != null) chatBox.visible = tab == T_CHAT;
        if (priceBox != null) priceBox.visible = tab == T_MARKET;
    }

    int tabH() { return Math.min(22, (sh - 18) / TABS.length); }

    @Override
    public void tick() {
        if (open < 1) open = Math.min(1, open + 0.25F);
        if (++tick2 % 40 == 0 && (tab >= 1 && tab <= 8)) Net.CH.sendToServer(new Net.TabReq());
        if (tab == T_MAP && tick2 % 40 == 1) Net.CH.sendToServer(new Net.MapReq());
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        Ui.blend();
        float a = Math.min(1, open + pt * 0.25F);
        g.pose().pushPose();
        g.pose().translate(0, (1 - Tablet.ease(a)) * 30, 0);
        g.blit(Tablet.BODY, x, y, w, h, 0, 0, 1024, 640, 1024, 640);
        Font f = font;
        // строка состояния
        var hud = ClientState.hud;
        int top = sy + 3;
        Ui.small(g, f, "ПРЕДЕЛ · СВЯЗЬ", sx + 6, top, 0xFF7FD6D0, 0.6F);
        String st = new SimpleDateFormat("HH:mm").format(new Date());
        if (hud != null) st = "Нед. " + hud.week + "   " + Math.round(hud.temp) + "°   " + st;
        Ui.small(g, f, st, sx + sw - f.width(st) * 0.6F - 6, top, 0xFF7FD6D0, 0.6F);
        g.fill(sx + 4, top + 7, sx + sw - 4, top + 8, 0x407FD6D0);
        // вкладки слева
        int ty = sy + 16, tw = 70, th = tabH();
        for (int i = 0; i < TABS.length; i++) {
            int yy = ty + i * th;
            boolean on = tab == i, hov = mx >= sx + 3 && mx < sx + 3 + tw && my >= yy && my < yy + th - 2;
            g.fill(sx + 3, yy, sx + 3 + tw, yy + th - 2, on ? 0x5536A0A0 : hov ? 0x3036A0A0 : 0x18000000);
            if (on) g.fill(sx + 3, yy, sx + 5, yy + th - 2, 0xFF7FE6E0);
            Ui.icon(g, TAB_ICON[i], sx + 8, yy + (th - 2 - 11) / 2, 11);
            Ui.small(g, f, TABS[i], sx + 23, yy + (th - 2) / 2F - 2.5F, on ? 0xFFE6FFFC : 0xFF9CC8C4, 0.64F);
            if (i == 0 && Tablet.unread > 0) g.fill(sx + tw - 3, yy + 3, sx + tw + 1, yy + 7, 0xFFE0553E);
        }
        int cx = sx + tw + 10, cy = sy + 16, cw = sw - tw - 16, ch = sh - 20;
        g.enableScissor(cx, cy, cx + cw, cy + ch);
        hot.clear();
        switch (tab) {
            case 0 -> notes(g, f, cx, cy, cw, ch, mx, my);
            case 1 -> city(g, f, cx, cy, cw);
            case 2 -> me(g, f, cx, cy, cw);
            case 3 -> tasks(g, f, cx, cy, cw);
            case 4 -> TabletPages.map(this, g, f, cx, cy, cw, ch, mx, my);
            case 5 -> TabletPages.boards(this, g, f, cx, cy, cw, ch);
            case 6 -> TabletPages.market(this, g, f, cx, cy, cw, ch, mx, my);
            case 7 -> TabletPages.chat(this, g, f, cx, cy, cw, ch, mx, my);
            case 8 -> TabletPages.journal(this, g, f, cx, cy, cw, ch);
            default -> apps(g, f, cx, cy, cw, mx, my);
        }
        g.disableScissor();
        g.pose().popPose();
        boxes();
        super.render(g, mx, my, pt);
    }

    int tick2;

    // ------------------------------------------------------------------ сообщения
    static final String[] FILTERS = {"Все", "Город", "Совет", "Пустошь", "Разведка", "Погода", "Лично"};

    void notes(GuiGraphics g, Font f, int cx, int cy, int cw, int ch, int mx, int my) {
        int fx = cx;
        for (int i = 0; i < FILTERS.length; i++) {
            int fw = (int) (f.width(FILTERS[i]) * 0.6F) + 8;
            boolean on = filter == i - 1;
            g.fill(fx, cy, fx + fw, cy + 10, on ? 0x6036A0A0 : 0x22000000);
            Ui.small(g, f, FILTERS[i], fx + 4, cy + 2, on ? 0xFFE6FFFC : 0xFF9CC8C4, 0.6F);
            hot.add(new int[]{fx, cy, fw, 10, -100 - i, 0});
            fx += fw + 3;
        }
        shown.clear();
        for (Notes.Note n : Tablet.NOTES) if (filter < 0 || n.cat().ordinal() == filter) shown.add(n);
        int yy = cy + 14 - (int) scroll;
        if (shown.isEmpty()) Ui.small(g, f, "Сообщений пока нет. Сюда приходит всё, что раньше писали в чат.", cx + 4, cy + 20, 0xFF6E9A96, 0.62F);
        for (int i = 0; i < shown.size(); i++) {
            Notes.Note n = shown.get(i);
            List<FormattedCharSequence> lines = f.split(Component.literal(n.text()), (int) ((cw - 30) / 0.64F));
            int bh = 12 + lines.size() * 7 + (n.actions().isEmpty() ? 0 : 13);
            if (yy + bh > cy && yy < cy + ch) {
                g.fill(cx, yy, cx + cw, yy + bh, 0x26000000);
                g.fill(cx, yy, cx + 2, yy + bh, 0xFF000000 | n.color());
                Ui.icon(g, Tablet.catIcon(n.cat()), cx + 5, yy + 3, 10);
                Ui.small(g, f, n.cat().ru.toUpperCase(), cx + 18, yy + 3, Ui.GOLD, 0.55F);
                String when = "нед. " + n.week() + " · " + new SimpleDateFormat("HH:mm").format(new Date(n.time()));
                Ui.small(g, f, when, cx + cw - f.width(when) * 0.5F - 4, yy + 3, 0xFF6E9A96, 0.5F);
                for (int l = 0; l < lines.size(); l++) {
                    g.pose().pushPose();
                    g.pose().translate(cx + 18, yy + 10 + l * 7, 0);
                    g.pose().scale(0.64F, 0.64F, 1);
                    g.drawString(f, lines.get(l), 0, 0, 0xFFE6F2F0, false);
                    g.pose().popPose();
                }
                int bx = cx + 18;
                for (int k = 0; k < n.actions().size(); k++) {
                    String lab = n.actions().get(k).split("\\|")[0];
                    int bw = (int) (f.width(lab) * 0.68F) + 12, by = yy + 10 + lines.size() * 7 + 1;
                    boolean hov = mx >= bx && mx < bx + bw && my >= by && my < by + 11;
                    g.fill(bx, by, bx + bw, by + 11, hov ? 0xFFB8893A : 0xFF6B4A1E);
                    g.fill(bx, by, bx + bw, by + 1, 0x60FFFFFF);
                    Ui.small(g, f, lab, bx + 6, by + 2.5F, 0xFFFFF4DC, 0.68F);
                    hot.add(new int[]{bx, by, bw, 11, Tablet.NOTES.indexOf(n), k});
                    bx += bw + 4;
                }
            }
            yy += bh + 3;
        }
        maxScroll = Math.max(0, yy + (int) scroll - cy - ch);
    }

    int maxScroll;

    // ------------------------------------------------------------------ город
    void city(GuiGraphics g, Font f, int cx, int cy, int cw) {
        var d = ClientState.hud;
        if (d == null || !d.founded) { Ui.small(g, f, "Город ещё не основан.", cx + 4, cy + 4, Ui.CREAM, 0.7F); return; }
        Ui.gauge(g, cx, cy, 40, d.temp);
        Ui.small(g, f, Math.round(d.temp) + "°", cx + 44, cy + 4, Ui.ICE, 1.1F);
        Ui.small(g, f, "Неделя " + d.week + (d.storm > 0 ? " · буря " + d.storm : ""), cx + 44, cy + 17, Ui.CREAM, 0.65F);
        Ui.small(g, f, d.chapter, cx + 44, cy + 26, Ui.GOLD, 0.62F);
        int yy = cy + 46;
        int col = (cw - 6) / 2;
        for (Res r : Res.values()) {
            int i = r.ordinal(), xx = cx + (i % 2) * (col + 6), y2 = yy + (i / 2) * 15;
            Ui.icon(g, Ui.RES_ICON[i], xx, y2, 12);
            Ui.small(g, f, r.ru, xx + 15, y2 + 1, 0xFF9CC8C4, 0.55F);
            Ui.small(g, f, Ui.num(d.stock[i]), xx + 15, y2 + 7, 0xFFFFFFFF, 0.6F);
            double rt = d.rate[i];
            if (Math.abs(rt) >= 0.5) Ui.small(g, f, (rt > 0 ? "▲" : "▼") + Ui.num(Math.abs(rt)) + "/нед", xx + col - 40, y2 + 4, rt > 0 ? Ui.GREEN : Ui.RED, 0.55F);
        }
        yy += 4 * 15 + 4;
        String[] tr = {"Холод", "Голод", "Убожество", "Болезни", "Преступность"};
        for (int i = 0; i < 5; i++) {
            int xx = cx + (i % 2) * (col + 6), y2 = yy + (i / 2) * 12;
            float v = d.trouble[i];
            Ui.icon(g, Ui.TROUBLE_ICON[i], xx, y2, 10);
            Ui.small(g, f, tr[i], xx + 13, y2 + 2, 0xFF9CC8C4, 0.55F);
            Ui.bar(g, xx + 60, y2 + 3, col - 66, 4, v / 100F, v < 20 ? 0x5E9E6A : v < 50 ? 0xD8A84A : 0xE0553E);
        }
        yy += 3 * 12 + 4;
        Ui.small(g, f, "Люди " + Ui.num(d.pop) + " · кров " + Ui.num(d.shelter) + " · работа " + Ui.num(d.workforce) + "/" + Ui.num(d.workNeed)
                + " · тепло " + Ui.num(d.heatSupply) + "/" + Ui.num(d.heatDemand), cx, yy, Ui.CREAM, 0.6F);
        TabletPages.vote(this, g, f, cx, yy + 10, cw);
    }

    // ------------------------------------------------------------------ я
    void me(GuiGraphics g, Font f, int cx, int cy, int cw) {
        var d = Tablet.data;
        var hud = ClientState.hud;
        var p = Minecraft.getInstance().player;
        Ui.small(g, f, p == null ? "" : p.getGameProfile().getName(), cx, cy, 0xFFFFFFFF, 1.0F);
        if (d == null) { Ui.small(g, f, "Загрузка…", cx, cy + 14, 0xFF9CC8C4, 0.6F); return; }
        Ui.small(g, f, d.role + (d.faction.isEmpty() ? " · без фракции" : " · " + d.faction), cx, cy + 11, Ui.GOLD, 0.62F);
        if (!d.faction.isEmpty()) Ui.small(g, f, "Глава квартала: " + d.leader + " · в фракции " + d.members, cx, cy + 19, 0xFF9CC8C4, 0.55F);
        if (hud != null) {
            Ui.small(g, f, "Тепло тела", cx, cy + 30, 0xFF9CC8C4, 0.55F);
            Ui.bar(g, cx + 44, cy + 31, 90, 4, hud.body / 100F, hud.body > 50 ? 0xE0A040 : hud.body > 25 ? 0xD06A30 : 0x5A8AD0);
            Ui.small(g, f, Math.round(hud.body) + "% · ощущается " + Math.round(hud.feel) + "°", cx + 140, cy + 30, Ui.CREAM, 0.55F);
        }
        int[] s = d.stats;
        String[][] rows = {
                {"В городе", s[City.ST_MIN] / 60 + " ч " + s[City.ST_MIN] % 60 + " мин"},
                {"Заслуги на складе", Ui.num(d.merit)},
                {"Сдано на склад", Ui.num(s[City.ST_DELIVER])},
                {"Заработано теплоталонов", String.valueOf(s[City.ST_STAMPS])},
                {"Разведок выполнено", String.valueOf(s[City.ST_SCOUT])},
                {"Голосов в Совете", String.valueOf(s[City.ST_VOTE])},
                {"Обморожений", String.valueOf(s[City.ST_FROST])},
                {"Пропусков в кварталы", String.valueOf(d.passes)}};
        int yy = cy + 42;
        int half = Math.min(150, cw / 2);
        for (String[] r : rows) {
            g.fill(cx, yy, cx + half, yy + 10, 0x1E000000);
            Ui.small(g, f, r[0], cx + 3, yy + 2.5F, 0xFF9CC8C4, 0.58F);
            Ui.small(g, f, r[1], cx + half - f.width(r[1]) * 0.62F - 3, yy + 2.5F, 0xFFFFFFFF, 0.62F);
            yy += 11;
        }
        int tx = cx + half + 10;
        TabletPages.achievements(this, g, f, tx, cy + 30, cw - half - 10);
        TabletPages.work(this, g, f, cx, yy + 4, half);
    }

    // ------------------------------------------------------------------ задачи
    void tasks(GuiGraphics g, Font f, int cx, int cy, int cw) {
        var d = ClientState.hud;
        if (d == null) return;
        int yy = TabletPages.daily(this, g, f, cx, cy, cw);
        yy = TabletPages.contracts(this, g, f, cx, yy, cw);
        Ui.small(g, f, d.chapter, cx, yy, Ui.GOLD, 0.75F);
        yy += 12;
        for (String gl : d.goals) {
            boolean ok = gl.startsWith("✔");
            g.fill(cx, yy + 1, cx + 5, yy + 6, ok ? 0xFF6FCF6A : 0xFF6B4A1E);
            yy = wrap(g, f, gl.length() > 2 ? gl.substring(2) : gl, cx + 9, yy, cw - 12, ok ? 0xFF9FE08F : 0xFFE6F2F0) + 2;
        }
        if (!d.dilemma.isEmpty()) { yy += 4; yy = wrap(g, f, "⚑ Решение распорядителя: " + d.dilemma + " — в Совете (K)", cx, yy, cw, 0xFFFFD060) + 2; }
        if (!d.scout.isEmpty()) {
            yy += 6;
            Ui.small(g, f, "РАЗВЕДКА", cx, yy, Ui.GOLD, 0.62F);
            yy += 9;
            for (String part : d.scout.split("\\|")) yy = wrap(g, f, part, cx + 4, yy, cw - 6, 0xFFE6F2F0) + 1;
        }
    }

    int wrap(GuiGraphics g, Font f, String s, int x, int y, int w, int col) {
        for (FormattedCharSequence l : f.split(Component.literal(s), (int) (w / 0.64F))) {
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(0.64F, 0.64F, 1);
            g.drawString(f, l, 0, 0, col, false);
            g.pose().popPose();
            y += 7;
        }
        return y;
    }

    // ------------------------------------------------------------------ приложения
    static final String[] APPS = {"Карта", "Совет", "Идеи", "Пустошь", "Устав", "Настройки", "Генератор", "Админ"};
    static final int[] APP_ICON = {Ui.I_ICE, Ui.I_COUNCIL, Ui.I_IDEA, Ui.I_COMPASS, Ui.I_STEWARD, Ui.I_THERMO, Ui.I_GEN, Ui.I_CLOCK};
    static final String[] APP_KEY = {"M", "K", "J", "L", "", "", "", "F6"};

    void apps(GuiGraphics g, Font f, int cx, int cy, int cw, int mx, int my) {
        int bs = 46, gap = 10, cols = Math.max(1, (cw + gap) / (bs + gap));
        int napps = Minecraft.getInstance().player != null && Minecraft.getInstance().player.hasPermissions(2) ? APPS.length : APPS.length - 1;
        for (int i = 0; i < napps; i++) {
            int bx = cx + (i % cols) * (bs + gap), by = cy + (i / cols) * (bs + 16);
            boolean hov = mx >= bx && mx < bx + bs && my >= by && my < by + bs;
            g.fill(bx, by, bx + bs, by + bs, hov ? 0x5036A0A0 : 0x26000000);
            g.fill(bx, by, bx + bs, by + 1, 0x407FE6E0);
            Ui.icon(g, APP_ICON[i], bx + 9, by + 7, 28);
            String lab = APPS[i] + (APP_KEY[i].isEmpty() ? "" : " (" + APP_KEY[i] + ")");
            Ui.small(g, f, lab, bx + bs / 2F - f.width(lab) * 0.3F, by + bs + 3, 0xFFE6F2F0, 0.6F);
            hot.add(new int[]{bx, by, bs, bs, -200 - i, 0});
        }
        int yy = cy + 2 * (bs + 16) + 6;
        Ui.small(g, f, "Всплывающие уведомления: " + (Tablet.toastsOn ? "вкл" : "выкл"), cx, yy, 0xFF9CC8C4, 0.6F);
        hot.add(new int[]{cx, yy - 2, 150, 10, -300, 0});
        Ui.small(g, f, "Звук уведомлений: " + (Tablet.soundOn ? "вкл" : "выкл"), cx, yy + 11, 0xFF9CC8C4, 0.6F);
        hot.add(new int[]{cx, yy + 9, 150, 10, -301, 0});
    }

    // ------------------------------------------------------------------ ввод
    @Override
    public boolean mouseClicked(double mx, double my, int b) {
        int tw = 70, ty = sy + 16, th = tabH();
        for (int i = 0; i < TABS.length; i++) {
            int yy = ty + i * th;
            if (mx >= sx + 3 && mx < sx + 3 + tw && my >= yy && my < yy + th - 2) {
                tab = i; scroll = 0; click(); boxes();
                Net.CH.sendToServer(new Net.TabReq());
                if (i == T_MAP) Net.CH.sendToServer(new Net.MapReq());
                return true;
            }
        }
        if (chatBox != null && chatBox.visible && chatBox.mouseClicked(mx, my, b)) { setFocused(chatBox); return true; }
        if (priceBox != null && priceBox.visible && priceBox.mouseClicked(mx, my, b)) { setFocused(priceBox); return true; }
        for (int[] h : hot) {
            if (mx < h[0] || mx >= h[0] + h[2] || my < h[1] || my >= h[1] + h[3]) continue;
            click();
            int id = h[4];
            if (id >= 0) {
                Notes.Note n = Tablet.NOTES.get(id);
                String act = n.actions().get(h[5]);
                String cmd = act.substring(act.indexOf('|') + 1);
                if (cmd.startsWith("/")) cmd = cmd.substring(1);
                Minecraft.getInstance().player.connection.sendCommand(cmd);
                // ответ дан — кнопки больше не нужны
                Tablet.NOTES.set(id, new Notes.Note(n.cat(), n.text() + "  [ответ: " + act.substring(0, act.indexOf('|')) + "]", n.color(), n.week(), n.time(), List.of()));
            } else if (id <= -100 && id > -200) { filter = -100 - id - 1; scroll = 0; }
            else if (id <= -200 && id > -300) app(-200 - id);
            else if (id >= 1000) TabletPages.click(this, id);
            else if (id == -300) Tablet.toastsOn = !Tablet.toastsOn;
            else if (id == -301) Tablet.soundOn = !Tablet.soundOn;
            return true;
        }
        return super.mouseClicked(mx, my, b);
    }

    /** Для съёмки: вкладка или нажатие первой кнопки-ответа. */
    public void film(int t, int action) {
        if (t >= 0) { tab = t; scroll = 0; }
        if (action >= 0) for (int[] h : hot) if (h[4] >= 0) { mouseClicked(h[0] + 2, h[1] + 2, 0); return; }
    }

    void app(int i) {
        Minecraft mc = Minecraft.getInstance();
        switch (i) {
            case 0 -> { mc.setScreen(null); ClientState.openMap(); }
            case 1 -> { mc.setScreen(null); ClientState.openCouncil(); }
            case 2 -> mc.setScreen(new IdeasScreen());
            case 3 -> { mc.setScreen(null); ClientState.openWastes(); }
            case 4 -> mc.player.connection.sendCommand("city guide");
            case 6 -> { mc.setScreen(null); GeneratorScreen.open(); }
            case 7 -> { mc.setScreen(null); AdminScreen.open(); }
            case 5 -> mc.setScreen(new SettingsScreen(this));
            default -> CityHud.shown = !CityHud.shown;
        }
    }

    void click() {
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1.4F, 0.4F));
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double d) {
        scroll = Math.max(0, Math.min(maxScroll, scroll - d * 18));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int sc, int mod) {
        if (getFocused() instanceof net.minecraft.client.gui.components.EditBox eb && eb.visible) {
            if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER && eb == chatBox) { TabletPages.sendChat(this); return true; }
            if (key != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) return super.keyPressed(key, sc, mod);
        }
        if (ClientSetup.TABLET_KEY.matches(key, sc)) { onClose(); return true; }
        return super.keyPressed(key, sc, mod);
    }
}
