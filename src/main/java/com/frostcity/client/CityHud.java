package com.frostcity.client;

import com.frostcity.city.Res;
import com.frostcity.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/**
 * Панель города: латунный манометр-термометр, неделя, запасы с иконками и потоками, беды, тепло, люди.
 * Справа — глава сюжета и её задачи. Внизу — тепло тела. При обморожении — иней на экране.
 */
public final class CityHud {
    private CityHud() {}

    /** Большая панель (H). По умолчанию — маленький уголок, всё остальное в планшете (B). */
    public static boolean shown = false;
    static final String[] RU = {"Топливо", "Еда", "Материалы", "Товары", "Префабы", "Теплоталоны", "Ядра"};

    public static String num(double v) {
        double a = Math.abs(v);
        if (a >= 100000) return Math.round(v / 1000) + "к";
        if (a >= 10000) return String.format(java.util.Locale.ROOT, "%.1fк", v / 1000);
        return String.valueOf(Math.round(v));
    }

    static String time(long ms) {
        long m = ms / 60000;
        if (m >= 60) return (m / 60) + "ч " + (m % 60) + "м";
        return m + "м " + (ms / 1000 % 60) + "с";
    }

    public static void render(ForgeGui gui, GuiGraphics g, float pt, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        Net.Hud d = ClientState.hud;
        if (d == null || !d.founded || mc.options.hideGui) return;
        if (mc.screen instanceof MapScreen || mc.screen instanceof CouncilScreen || mc.screen instanceof IdeasScreen || mc.screen instanceof WastesScreen) return;
        // иней на экране — по теплу тела (живые игроки)
        if (mc.player != null && !mc.player.isCreative() && !mc.player.isSpectator()) Ui.frost(g, w, h, (60 - d.body) / 60F * 1.1F);
        SurvivalFx.overlay(g, w, h);
        Tablet.hud(g, w, h);
        season(g, mc.font, w, h, d);
        float k = Cfg.scale;
        if (!shown) {
            g.pose().pushPose();
            g.pose().scale(k, k, 1);
            compact(g, mc.font, (int) (w / k), d);
            if (Cfg.body) body(g, mc.font, (int) (w / k), (int) (h / k), d);
            g.pose().popPose();
            return;
        }
        int sw = (int) (w / k), shh = (int) (h / k);
        g.pose().pushPose();
        g.pose().scale(k, k, 1);
        int y = panel(g, mc.font, sw, 2, d);
        int sy = Cfg.story ? story(g, mc.font, sw, y + 2, d) : y + 2;
        if (Cfg.scout) scout(g, mc.font, sw, sy + 3, d);
        if (Cfg.body) body(g, mc.font, sw, shh, d);
        g.pose().popPose();
    }

    /** Ожидание старта, отсчёт на весь экран, пауза. */
    static void season(GuiGraphics g, Font f, int w, int h, Net.Hud d) {
        if (d.season == com.frostcity.city.Season.RUNNING) return;
        long now = System.currentTimeMillis();
        if (d.season == com.frostcity.city.Season.COUNTDOWN) {
            long left = Math.max(0, d.countdown - (now - ClientState.hudAt));
            int sec = (int) ((left + 999) / 1000);
            float frac = (left % 1000) / 1000F;          // 1 → 0 за секунду
            float k = 1 + 0.35F * frac * frac;
            int a = (int) (255 * Math.min(1, 0.35F + frac));
            g.fill(0, 0, w, h, ((int) (70 * (sec <= 3 ? 1.4F : 1)) << 24) | 0x05080C);
            String s = String.valueOf(sec);
            g.pose().pushPose();
            g.pose().translate(w / 2F, h / 2F - 30, 0);
            g.pose().scale(6 * k, 6 * k, 1);
            g.drawString(f, s, -f.width(s) / 2 + 1, -3, (a << 24) | 0x201408, false);
            g.drawString(f, s, -f.width(s) / 2, -4, (a << 24) | (sec <= 3 ? 0xFF9A3C : 0xF2C46B), false);
            g.pose().popPose();
            Ui.title(g, f, "СЕЗОН НАЧИНАЕТСЯ", w / 2, h / 2 + 4, 1.4F);
            String sub = "Генератор Предела вот-вот зажгут. Все онлайн увидят старт одновременно.";
            Ui.small(g, f, sub, w / 2F - f.width(sub) * 0.4F, h / 2F + 22, Ui.CREAM, 0.8F);
            return;
        }
        String s = switch (d.season) {
            case com.frostcity.city.Season.LOBBY -> "СЕЗОН ЕЩЁ НЕ НАЧАЛСЯ · онлайн " + d.online + " · ждём администратора";
            case com.frostcity.city.Season.PAUSED -> "ПАУЗА · время города остановлено администратором";
            default -> "СЕЗОН ЗАВЕРШЁН · спасибо, что держали огонь";
        };
        int bw = (int) (f.width(s) * 0.75F) + 24, bx = (w - bw) / 2, by = h - 92;
        float pulse = (float) (0.5 + 0.5 * Math.sin(now / 600.0));
        Ui.panel(g, bx, by, bw, 18);
        g.fill(bx + 6, by + 15, bx + 6 + (int) ((bw - 12) * pulse), by + 16, 0x80F2C46B);
        Ui.small(g, f, s, bx + 12, by + 6, d.season == com.frostcity.city.Season.LOBBY ? Ui.ICE : Ui.GOLD, 0.75F);
    }

    /** Маленький уголок слева сверху: мороз, погода, неделя; тревоги — только когда они есть; ближайшая задача. */
    static void compact(GuiGraphics g, Font f, int w, Net.Hud d) {
        int x = 4, y = 4;
        String weather = d.storm > 0 ? "буря " + d.storm : com.frostcity.city.Story.WEATHER[Math.min(3, Math.max(0, d.weather))].toLowerCase();
        String line1 = Math.round(d.temp) + "°", line2 = weather + " · нед. " + d.week + " · " + time(d.msLeft);
        String alarm = d.broken ? "АВАРИЯ ГЕНЕРАТОРА · вентилей " + d.valvesLeft
                : d.heatSupply < d.heatDemand * 0.98 ? "тепла не хватает: " + num(d.heatSupply) + "/" + num(d.heatDemand)
                : d.pop > d.shelter ? "без крова " + num(d.pop - d.shelter) : "";
        String goal = "";
        for (String gl : d.goals) if (!gl.startsWith("✔")) { goal = gl.substring(2); break; }
        if (!d.dilemma.isEmpty()) goal = "⚑ " + d.dilemma + " (K)";
        int bw = Math.max(118, (int) (Math.max(f.width(line2) * 0.55F, Math.max(f.width(alarm), f.width(goal)) * 0.55F)) + 36);
        bw = Math.min(bw, 190);
        int bh = 26 + (alarm.isEmpty() ? 0 : 8) + (goal.isEmpty() ? 0 : 8);
        g.fill(x, y, x + bw, y + bh, 0x99080C12);
        g.fill(x, y, x + 2, y + bh, 0xFFF5A842);
        g.fill(x + 2, y, x + bw, y + 1, 0x405D6B78);
        Ui.gauge(g, x + 4, y + 3, 20, d.temp);
        int tc = d.temp > -25 ? 0xFFBFE2FF : d.temp > -40 ? Ui.ICE : 0xFF7FB2FF;
        Ui.small(g, f, line1, x + 27, y + 4, tc, 0.9F);
        Ui.small(g, f, line2, x + 27, y + 14, 0xFF9FB8CC, 0.55F);
        int yy = y + 25;
        if (!alarm.isEmpty()) {
            boolean blink = !d.broken || (System.currentTimeMillis() / 400) % 2 == 0;
            if (blink) Ui.small(g, f, f.plainSubstrByWidth(alarm, (int) ((bw - 10) / 0.55F)), x + 6, yy, Ui.RED, 0.55F);
            yy += 8;
        }
        if (!goal.isEmpty()) Ui.small(g, f, "› " + f.plainSubstrByWidth(goal, (int) ((bw - 14) / 0.55F)), x + 6, yy, Ui.CREAM, 0.55F);
        Ui.small(g, f, "B", x + bw - 8, y + 4, 0x805D6B78, 0.5F);
    }

    /** Верхняя панель (её же рисуют экраны). Возвращает нижний край. */
    public static int panel(GuiGraphics g, Font f, int w, int y, Net.Hud d) {
        int W = Math.min(w - 6, 476), H = 44, x = (w - W) / 2;
        Ui.panel(g, x, y, W, H);
        // манометр и мороз
        Ui.gauge(g, x + 6, y + 5, 34, d.temp);
        int tc = d.temp > -25 ? 0xFFBFE2FF : d.temp > -40 ? Ui.ICE : 0xFF7FB2FF;
        Ui.small(g, f, Math.round(d.temp) + "°", x + 43, y + 7, tc, 1F);
        if (d.storm > 0) Ui.icon(g, Ui.I_STORM, x + 64, y + 4, 12);
        else Ui.small(g, f, com.frostcity.city.Story.WEATHER[Math.min(3, Math.max(0, d.weather))].toLowerCase(), x + 64, y + 8, 0xFF9FB8CC, 0.5F);
        Ui.icon(g, Ui.I_CLOCK, x + 42, y + 19, 9);
        Ui.small(g, f, "Нед. " + d.week, x + 53, y + 20, Ui.CREAM, 0.7F);
        Ui.small(g, f, time(d.msLeft), x + 43, y + 30, Ui.DIM, 0.6F);
        // запасы
        int rx = x + 88, cell = (W - 96) / 7;
        for (Res r : Res.values()) {
            int i = r.ordinal(), cx = rx + i * cell;
            Ui.icon(g, Ui.RES_ICON[i], cx, y + 5, 13);
            Ui.small(g, f, num(d.stock[i]), cx + 15, y + 6, 0xFFFFFFFF, 0.72F);
            double rt = d.rate[i];
            if (Math.abs(rt) >= 0.5) Ui.small(g, f, (rt > 0 ? "▲" : "▼") + num(Math.abs(rt)), cx + 15, y + 13, rt > 0 ? Ui.GREEN : Ui.RED, 0.55F);
        }
        // беды
        int by = y + 25;
        for (int i = 0; i < 5; i++) {
            int bx = rx + i * 38;
            float v = d.trouble[i];
            int col = v < 20 ? 0x5E9E6A : v < 50 ? 0xD8A84A : 0xE0553E;
            Ui.icon(g, Ui.TROUBLE_ICON[i], bx, by, 11);
            Ui.bar(g, bx + 13, by + 4, 21, 3, v / 100F, col);
        }
        // тепло, люди, руки
        int ox = rx + 5 * 38 + 4;
        boolean warm = d.heatSupply >= d.heatDemand * 0.98;
        Ui.icon(g, Ui.I_HEAT, ox, by - 1, 12);
        Ui.small(g, f, num(d.heatSupply) + "/" + num(d.heatDemand), ox + 13, by + 2, warm ? Ui.EMBER : Ui.RED, 0.62F);
        if (d.broken && (System.currentTimeMillis() / 400) % 2 == 0) Ui.small(g, f, "АВАРИЯ " + d.valvesLeft, ox + 13, by + 9, Ui.RED, 0.5F);
        else if (!d.broken) {
            Ui.small(g, f, (d.boilerOn ? "котёл" : "ген. " + d.genPower + "/4"), ox + 13, by + 9, d.genPower == 4 ? 0xFFFF9A3C : Ui.DIM, 0.5F);
            if (d.strain > 1) { int sc = d.strain >= 80 ? 0xE0553E : d.strain >= 50 ? 0xD8A84A : 0x8A8070; g.fill(ox + 13, by + 14, ox + 13 + (int) (28 * d.strain / 100), by + 15, 0xFF000000 | sc); }
        }
        ox += 56;
        Ui.icon(g, Ui.I_PEOPLE, ox, by - 1, 12);
        Ui.small(g, f, num(d.pop), ox + 13, by + 2, d.pop > d.shelter ? 0xFFFFB070 : Ui.CREAM, 0.62F);
        if (d.pop > d.shelter) Ui.small(g, f, "без крова " + num(d.pop - d.shelter), ox + 13, by + 9, 0xFFFFB070, 0.5F);
        ox += 52;
        Ui.icon(g, Ui.I_WORK, ox, by - 1, 12);
        Ui.small(g, f, num(d.workforce) + "/" + num(d.workNeed), ox + 13, by + 2, d.workforce >= d.workNeed ? Ui.CREAM : 0xFFFFB070, 0.62F);
        return y + H;
    }

    /** Глава и её задачи — справа под панелью. */
    static int story(GuiGraphics g, Font f, int w, int y, Net.Hud d) {
        if (d.chapter.isEmpty()) return y;
        float s = 0.62F;
        int bw = 150;
        int lines = d.goals.size() + (d.dilemma.isEmpty() ? 0 : 1) + (d.steward.isEmpty() ? 0 : 1) + (d.forecast.isEmpty() ? 0 : 1) + (d.event.isEmpty() ? 0 : 1);
        int bh = 18 + (int) (lines * 9 * s / 0.62F * 0.62F) + lines * 2;
        int x = w - bw - 4;
        int ph = Math.max(30, 20 + lines * 8);
        Ui.panel(g, x, y, bw, ph);
        Ui.icon(g, Ui.I_IDEA, x + 6, y + 5, 10);
        Ui.small(g, f, d.chapter, x + 18, y + 7, Ui.GOLD, 0.66F);
        float yy = y + 18;
        for (String gl : d.goals) {
            boolean ok = gl.startsWith("✔");
            String t = f.plainSubstrByWidth(gl.substring(2), (int) ((bw - 22) / s));
            g.fill(x + 8, (int) yy + 1, x + 12, (int) yy + 5, ok ? 0xFF6FCF6A : 0xFF4E5A66);
            Ui.small(g, f, t, x + 15, yy, ok ? 0xFF9FE08F : Ui.CREAM, s);
            yy += 8;
        }
        if (!d.steward.isEmpty()) { Ui.small(g, f, "Распорядитель: " + d.steward, x + 8, yy, Ui.DIM, 0.55F); yy += 8; }
        if (!d.dilemma.isEmpty()) { Ui.small(g, f, "⚑ Решение: " + d.dilemma + " (K)", x + 8, yy, 0xFFFFD060, 0.58F); yy += 8; }
        if (!d.forecast.isEmpty()) { Ui.small(g, f, "☁ " + d.forecast, x + 8, yy, 0xFFA8D4FF, 0.55F); yy += 8; }
        if (!d.event.isEmpty()) Ui.small(g, f, "★ " + d.event, x + 8, yy, 0xFFFFB070, 0.58F);
        return y + ph;
    }

    /** Задание разведчика — под главой: куда идти, что сделать, сколько осталось. */
    static void scout(GuiGraphics g, Font f, int w, int y, Net.Hud d) {
        if (d.scout.isEmpty()) return;
        String[] p = d.scout.split("\\|");
        int bw = 150, x = w - bw - 4;
        var lines = new java.util.ArrayList<net.minecraft.util.FormattedCharSequence>();
        float s = 0.6F;
        if (p.length > 1) lines.addAll(f.split(net.minecraft.network.chat.Component.literal(p[1]), (int) ((bw - 16) / s)));
        int ph = 22 + lines.size() * 7 + (p.length > 2 ? 8 : 0);
        Ui.panel(g, x, y, bw, ph);
        Ui.icon(g, Ui.I_SITE, x + 6, y + 5, 10);
        Ui.small(g, f, f.plainSubstrByWidth(p[0], (int) ((bw - 24) / 0.64F)), x + 18, y + 7, Ui.GOLD, 0.64F);
        float yy = y + 18;
        for (var l : lines) {
            g.pose().pushPose();
            g.pose().translate(x + 8, yy, 0);
            g.pose().scale(s, s, 1);
            g.drawString(f, l, 0, 0, Ui.CREAM, false);
            g.pose().popPose();
            yy += 7;
        }
        if (p.length > 2) Ui.small(g, f, p[2], x + 8, yy + 1, Ui.DIM, 0.55F);
    }

    static void body(GuiGraphics g, Font f, int w, int h, Net.Hud d) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isCreative() || mc.player.isSpectator()) return;
        int x = w / 2 - 91, y = h - 50 - (mc.player.getArmorValue() > 0 ? 10 : 0);
        float b = d.body;
        Ui.icon(g, Ui.I_THERMO, x - 2, y - 3, 10);
        int col = b > 60 ? 0xE08A3A : b > 30 ? 0x8FB8E0 : 0x4F86E8;
        Ui.bar(g, x + 9, y, 60, 4, b / 100F, col);
        Ui.small(g, f, Math.round(b) + "% · ощущается " + Math.round(d.feel) + "°", x + 73, y - 1, d.feel < 0 ? 0xFF9CCBFF : 0xFFF0C080, 0.6F);
    }
}
