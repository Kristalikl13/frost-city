package com.frostcity.client;

import com.frostcity.city.Faction;
import com.frostcity.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Админ-панель сезона: большая кнопка «Начать сезон» с отсчётом, пауза, скорость времени, главы, бури, мороз,
 * события на площади и список игроков онлайн (кто видел пролог). Открывается F6, из планшета или /city admin.
 */
public class AdminScreen extends Screen {
    static Net.AdminData data;
    static long dataAt;
    static int countdownSec = 30, faction, event = 1;
    static final int[] CD = {0, 10, 30, 60};
    static final int[] SPEEDS = {1, 2, 5, 20, 100};
    static final int[] WEEKLEN = {1440, 60, 20, 5};
    static final String[] WEEKLEN_RU = {"сутки", "1 час", "20 мин", "5 мин"};
    static final String[] STORM_RU = {"Нет бури", "Буря", "Шторм", "Мгла"};
    static final String[] WEA_RU = {"Ясно", "Пасмурно", "Туман", "Снегопад"};

    int x, y, w, h;
    final List<int[]> hot = new ArrayList<>();
    int confirm = -1;
    long confirmAt;
    double scroll;

    public static void open() { Net.CH.sendToServer(new Net.AdminAct(Net.AD_OPEN, 0)); }

    public static void data(Net.AdminData d) {
        data = d;
        dataAt = System.currentTimeMillis();
        Minecraft mc = Minecraft.getInstance();
        if (d.open && !(mc.screen instanceof AdminScreen)) mc.setScreen(new AdminScreen());
    }

    public AdminScreen() { super(Component.literal("Админ-панель")); }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        // на низком экране панель целиком уменьшается, а не обрезается снизу
        k = Math.min(1F, (height - 12) / 340F);
        int vw = (int) (width / k), vh = (int) (height / k);
        w = Math.min(vw - 16, 440);
        h = 340;
        x = (vw - w) / 2;
        y = (vh - h) / 2;
    }

    float k = 1;

    int t;

    @Override
    public void tick() { if (++t % 20 == 0) Net.CH.sendToServer(new Net.AdminAct(Net.AD_REFRESH, 0)); }

    @Override
    public void render(GuiGraphics g, int mx0, int my0, float pt) {
        Ui.backdrop(g, width, height);
        g.pose().pushPose();
        g.pose().scale(k, k, 1);
        try { draw(g, (int) (mx0 / k), (int) (my0 / k)); } finally { g.pose().popPose(); }
    }

    void draw(GuiGraphics g, int mx, int my) {
        Ui.panel(g, x, y, w, h);
        hot.clear();
        Ui.title(g, font, "АДМИН-ПАНЕЛЬ СЕЗОНА", x + w / 2, y + 8, 1F);
        Net.AdminData d = data;
        if (d == null) { Ui.small(g, font, "Связь с сервером…", x + 14, y + 30, Ui.DIM, 0.8F); return; }
        if (confirm >= 0 && System.currentTimeMillis() - confirmAt > 4000) confirm = -1;
        int lw = w * 62 / 100, lx = x + 10, ly = y + 22;
        // ---------------------------------------------------------- состояние и главная кнопка
        int stH = 74;
        Ui.inset(g, lx, ly, lw, stH);
        int col = switch (d.state) { case 0 -> Ui.ICE; case 1 -> Ui.GOLD; case 2 -> Ui.GREEN; case 3 -> 0xFF7FD6D0; default -> Ui.DIM; };
        String st = com.frostcity.city.Season.RU[Math.min(d.state, 4)].toUpperCase();
        Ui.small(g, font, "СЕЗОН", lx + 8, ly + 6, Ui.DIM, 0.6F);
        Ui.small(g, font, st, lx + 8, ly + 13, col, 1.1F);
        Ui.small(g, font, "Онлайн: " + d.players.size(), lx + lw - 70, ly + 6, Ui.CREAM, 0.7F);
        String info = switch (d.state) {
            case 0 -> "Время стоит, мороз не ранит. Ждём, пока все зайдут.";
            case 1 -> "До старта " + Math.max(0, (d.countdown - (System.currentTimeMillis() - dataAt) + 999) / 1000) + " с — у всех на экране отсчёт.";
            case 2, 3 -> "Идёт с " + new SimpleDateFormat("dd.MM HH:mm").format(new Date(d.startedAt)) + " · нед. " + d.week + " · " + d.chapterName;
            default -> "Финал показан. Можно вернуть город в ожидание.";
        };
        Ui.small(g, font, info, lx + 8, ly + 26, Ui.CREAM, 0.62F);
        int by = ly + 38;
        switch (d.state) {
            case 0, 4 -> {
                if (d.state == 0) {
                    big(g, lx + 8, by, 150, 28, "НАЧАТЬ СЕЗОН", 0xFF9A5A14, mx, my, Net.AD_START, countdownSec);
                    Ui.small(g, font, "Отсчёт:", lx + 166, by + 1, Ui.DIM, 0.6F);
                    for (int i = 0; i < CD.length; i++)
                        chip(g, lx + 166 + i * 31, by + 9, 29, CD[i] == 0 ? "сразу" : CD[i] + " с", countdownSec == CD[i], mx, my, -10 - i);
                    chip(g, lx + 166, by + 22, 122, (d.gather ? "☑" : "☐") + " собрать всех у генератора", d.gather, mx, my, -20);
                } else big(g, lx + 8, by, 150, 28, "В ОЖИДАНИЕ", 0xFF3E4A58, mx, my, -30, 0);
            }
            case 1 -> big(g, lx + 8, by, 150, 28, "ОТМЕНИТЬ ОТСЧЁТ", 0xFF6B3A2E, mx, my, Net.AD_CANCEL, 0);
            case 2 -> big(g, lx + 8, by, 150, 28, "ПАУЗА", 0xFF2E5C66, mx, my, Net.AD_PAUSE, 0);
            default -> big(g, lx + 8, by, 150, 28, "ПРОДОЛЖИТЬ", 0xFF3E6A2E, mx, my, Net.AD_RESUME, 0);
        }
        if (d.state == 2 || d.state == 3) {
            chip(g, lx + 166, by + 4, 90, confirm == -31 ? "Точно? Ещё раз" : "Завершить сезон", confirm == -31, mx, my, -31);
            chip(g, lx + 166, by + 17, 90, confirm == -30 ? "Точно? Ещё раз" : "В ожидание", confirm == -30, mx, my, -30);
        }
        // ---------------------------------------------------------- время
        int sy = ly + stH + 6;
        section(g, lx, sy, lw, "ВРЕМЯ");
        Ui.small(g, font, "Скорость", lx + 6, sy + 13, Ui.DIM, 0.6F);
        for (int i = 0; i < SPEEDS.length; i++) chip(g, lx + 48 + i * 30, sy + 11, 28, "×" + SPEEDS[i], Math.abs(d.speed - SPEEDS[i]) < 0.01, mx, my, -40 - i);
        Ui.small(g, font, "Неделя =", lx + 6, sy + 26, Ui.DIM, 0.6F);
        for (int i = 0; i < WEEKLEN.length; i++) chip(g, lx + 48 + i * 38, sy + 24, 36, WEEKLEN_RU[i], d.weekMs == WEEKLEN[i] * 60_000L, mx, my, -50 - i);
        chip(g, lx + lw - 74, sy + 11, 68, "След. неделя ▸", false, mx, my, -60);
        // ---------------------------------------------------------- сюжет и погода
        sy += 42;
        Ui.inset(g, lx, sy, lw, 50);
        Ui.small(g, font, "СЮЖЕТ И ПОГОДА", lx + 6, sy + 3, Ui.GOLD, 0.58F);
        Ui.small(g, font, "Глава " + d.chapter, lx + 6, sy + 13, Ui.CREAM, 0.6F);
        chip(g, lx + 40, sy + 11, 14, "◂", false, mx, my, -61);
        chip(g, lx + 56, sy + 11, 14, "▸", false, mx, my, -62);
        Ui.small(g, font, d.chapterName, lx + 74, sy + 13, Ui.GOLD, 0.58F);
        Ui.small(g, font, "Погода", lx + 6, sy + 26, Ui.DIM, 0.6F);
        for (int i = 0; i < 4; i++) chip(g, lx + 40 + i * 34, sy + 24, 32, STORM_RU[i], d.storm == i, mx, my, -70 - i);
        int wea = ClientState.hud == null ? 1 : ClientState.hud.weather;
        for (int i = 0; i < 4; i++) chip(g, lx + 40 + i * 34, sy + 37, 32, WEA_RU[i], wea == i, mx, my, -100 - i);
        Ui.small(g, font, d.temp + "°", lx + 182, sy + 26, d.temp > -30 ? Ui.ICE : 0xFF7FB2FF, 0.7F);
        chip(g, lx + 200, sy + 24, 22, "−5", false, mx, my, -75);
        chip(g, lx + 224, sy + 24, 22, "+5", false, mx, my, -76);
        // ---------------------------------------------------------- площадь
        sy += 54;
        section(g, lx, sy, lw, "ПЛОЩАДЬ И ИГРОКИ");
        Faction f = Faction.values()[faction];
        chip(g, lx + 6, sy + 11, 92, "◂ " + f.ru + " ▸", false, mx, my, -80);
        chip(g, lx + 100, sy + 11, 50, "Протест", false, mx, my, -81);
        chip(g, lx + 152, sy + 11, 50, "Митинг", false, mx, my, -82);
        chip(g, lx + 6, sy + 24, 92, "Всех к генератору", false, mx, my, -83);
        chip(g, lx + 100, sy + 24, 70, "Пролог всем", false, mx, my, -84);
        chip(g, lx + 172, sy + 24, 92, (d.opsBypass ? "☑" : "☐") + " проход админам", d.opsBypass, mx, my, -85);
        // события
        sy += 42;
        section(g, lx, sy, lw, "СОБЫТИЯ" + (d.event.isEmpty() ? "" : " · идёт: " + d.event));
        var ek = com.frostcity.city.Happen.Kind.values();
        chip(g, lx + 6, sy + 11, 110, "◂ " + ek[event].ru + " ▸", false, mx, my, -90);
        chip(g, lx + 118, sy + 11, 60, "Начать", false, mx, my, -91);
        chip(g, lx + 180, sy + 11, 60, "Остановить", false, mx, my, -92);
        Ui.small(g, font, "Событие дня само выпадает раз в игровой день; бунт и праздник — по напряжению и доверию.", lx + 6, sy + 27, Ui.DIM, 0.5F);
        // ---------------------------------------------------------- игроки
        int px = lx + lw + 8, pw = x + w - 10 - px, py = ly;
        Ui.inset(g, px, py, pw, h - 32);
        Ui.small(g, font, "ИГРОКИ ОНЛАЙН", px + 6, py + 5, Ui.GOLD, 0.65F);
        sc(g, px + 2, py + 14, px + pw - 2, py + h - 34);
        int yy = py + 16 - (int) scroll;
        for (String s : d.players) {
            String[] a = s.split("\\|", -1);
            Ui.small(g, font, a[0], px + 6, yy, Ui.CREAM, 0.66F);
            if (a.length > 3 && a[3].equals("1")) Ui.small(g, font, "✔", px + pw - 12, yy, Ui.GREEN, 0.66F);
            String sub = (a.length > 1 ? a[1] : "") + (a.length > 2 && !a[2].isEmpty() ? (a[1].isEmpty() ? "" : " · ") + a[2] : "");
            if (!sub.isEmpty()) Ui.small(g, font, sub, px + 6, yy + 7, Ui.DIM, 0.52F);
            yy += 16;
        }
        g.disableScissor();
        Ui.small(g, font, "✔ — видел пролог этого сезона", px + 6, py + h - 42, Ui.DIM, 0.5F);
        Ui.small(g, font, "F6 — открыть панель · Esc — закрыть", x + 12, y + h - 10, Ui.DIM, 0.55F);
    }

    /** Ножницы в координатах панели (с учётом уменьшения). */
    void sc(GuiGraphics g, int x0, int y0, int x1, int y1) { g.enableScissor((int) (x0 * k), (int) (y0 * k), (int) Math.ceil(x1 * k), (int) Math.ceil(y1 * k)); }

    void section(GuiGraphics g, int sx, int sy, int sw, String s) {
        Ui.inset(g, sx, sy, sw, 38);
        Ui.small(g, font, s, sx + 6, sy + 3, Ui.GOLD, 0.58F);
    }

    void big(GuiGraphics g, int bx, int by, int bw, int bh, String s, int col, int mx, int my, int act, int arg) {
        boolean hov = mx >= bx && mx < bx + bw && my >= by && my < by + bh;
        float pulse = act == Net.AD_START ? (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 300.0)) : 0;
        g.fill(bx - 1, by - 1, bx + bw + 1, by + bh + 1, 0xFF4E5A66);
        g.fillGradient(bx, by, bx + bw, by + bh, hov ? (col | 0x00303030) : col, 0xFF0C1016);
        if (pulse > 0) g.fill(bx, by, bx + bw, by + 2, ((int) (pulse * 200) << 24) | 0xFFC060);
        g.fill(bx, by, bx + bw, by + 1, 0x60FFFFFF);
        g.pose().pushPose();
        g.pose().translate(bx + bw / 2F, by + bh / 2F - 5, 0);
        g.pose().scale(1.25F, 1.25F, 1);
        g.drawString(font, s, -font.width(s) / 2, 0, 0xFFFFF0D0, true);
        g.pose().popPose();
        hot.add(new int[]{bx, by, bw, bh, act, arg});
    }

    void chip(GuiGraphics g, int bx, int by, int bw, String s, boolean on, int mx, int my, int id) {
        boolean hov = mx >= bx && mx < bx + bw && my >= by && my < by + 11;
        g.fill(bx, by, bx + bw, by + 11, on ? 0xFF8C5A1E : hov ? 0xFF2E3742 : 0xFF1E242C);
        g.fill(bx, by, bx + bw, by + 1, on ? 0x80FFE0A0 : 0x40FFFFFF);
        String t = s;
        while (font.width(t) * 0.6F > bw - 4 && t.length() > 2) t = t.substring(0, t.length() - 1);
        Ui.small(g, font, t, bx + bw / 2F - font.width(t) * 0.3F, by + 2.5F, on ? 0xFFFFF4DC : 0xFFD8CCB8, 0.6F);
        hot.add(new int[]{bx, by, bw, 11, id, 0});
    }

    void send(int act, int arg) { Net.CH.sendToServer(new Net.AdminAct(act, arg)); }

    @Override
    public boolean mouseClicked(double mx0, double my0, int b) {
        double mx = mx0 / k, my = my0 / k;
        for (int[] c : hot) {
            if (mx < c[0] || mx >= c[0] + c[2] || my < c[1] || my >= c[1] + c[3]) continue;
            click(c[4], c[5]);
            Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1.2F, 0.4F));
            return true;
        }
        return super.mouseClicked(mx0, my0, b);
    }

    /** Нажатие кнопки по её номеру (и для съёмки). */
    public void click(int id, int arg) {
        Net.AdminData d = data;
        if (id >= 0) { send(id, arg); return; }
        if (id <= -10 && id > -10 - CD.length) { countdownSec = CD[-10 - id]; return; }
        if (id == -30 || id == -31) {
            if (confirm != id) { confirm = id; confirmAt = System.currentTimeMillis(); return; }
            confirm = -1;
            send(id == -30 ? Net.AD_LOBBY : Net.AD_END, 1);
            return;
        }
        if (id <= -40 && id > -40 - SPEEDS.length) { send(Net.AD_SPEED, SPEEDS[-40 - id]); return; }
        if (id <= -50 && id > -50 - WEEKLEN.length) { send(Net.AD_WEEKLEN, WEEKLEN[-50 - id]); return; }
        if (id <= -70 && id > -74) { send(Net.AD_STORM, -70 - id); return; }
        switch (id) {
            case -20 -> send(Net.AD_GATHER, 0);
            case -60 -> send(Net.AD_NEXTWEEK, 0);
            case -61 -> { if (d != null && d.chapter > 0) send(Net.AD_CHAPTER, d.chapter - 1); }
            case -62 -> send(Net.AD_CHAPTER, -1);
            case -75 -> send(Net.AD_TEMP, -5);
            case -76 -> send(Net.AD_TEMP, 5);
            case -80 -> faction = (faction + 1) % Faction.values().length;
            case -81 -> send(Net.AD_PROTEST, faction);
            case -82 -> send(Net.AD_RALLY, faction);
            case -83 -> send(Net.AD_TPALL, 0);
            case -84 -> send(Net.AD_INTRO, 0);
            case -85 -> send(Net.AD_OPSBYPASS, 0);
            case -100, -101, -102, -103 -> Minecraft.getInstance().player.connection.sendCommand("city weather " + (-100 - id));
            case -90 -> event = event % (com.frostcity.city.Happen.Kind.values().length - 1) + 1;
            case -91 -> send(Net.AD_EVENT, event);
            case -92 -> send(Net.AD_EVENT_STOP, 0);
            default -> {}
        }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dd) {
        scroll = Math.max(0, Math.min(Math.max(0, (data == null ? 0 : data.players.size()) * 16 - (h - 50)), scroll - dd * 16));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int sc, int mod) {
        if (ClientSetup.ADMIN_KEY.matches(key, sc)) { onClose(); return true; }
        return super.keyPressed(key, sc, mod);
    }
}
