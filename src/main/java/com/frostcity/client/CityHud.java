package com.frostcity.client;

import com.frostcity.city.City;
import com.frostcity.city.Res;
import com.frostcity.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/** Верхняя панель города: неделя, мороз, тепло, люди, запасы и беды; внизу — тепло тела. */
public final class CityHud {
    private CityHud() {}

    public static boolean shown = true;
    static final String[] SHORT = {"Топл", "Еда", "Мат", "Тов", "Преф", "Тал", "Ядра"};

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
        if (d == null || !d.founded || mc.options.hideGui || !shown) return;
        if (mc.screen instanceof MapScreen) return;
        int y = panel(g, mc.font, w, 2, d);
        story(g, mc.font, w, y + 4, d);
        body(g, mc.font, w, h, d);
    }

    /** Панель запасов (её же рисует карта). */
    public static int panel(GuiGraphics g, Font f, int w, int y, Net.Hud d) {
        float s = 0.75F;
        int iw = (int) (w / s);
        g.pose().pushPose();
        g.pose().scale(s, s, 1);
        int x0 = iw / 2 - 300, x1 = iw / 2 + 300, yy = (int) (y / s);
        g.fill(x0, yy, x1, yy + 40, 0xB0101418);
        g.fill(x0, yy + 40, x1, yy + 41, 0xFFE0A040);
        // строка 1
        int x = x0 + 6, r1 = yy + 4;
        x = text(g, f, "Неделя " + d.week + " · до след. " + time(d.msLeft), x, r1, 0xE8E4D8) + 12;
        int tc = d.temp > -25 ? 0xB0D8FF : d.temp > -40 ? 0x80B8FF : 0xFF7070;
        x = text(g, f, Math.round(d.temp) + "°", x, r1, tc) + 12;
        boolean warm = d.heatSupply >= d.heatDemand * 0.98;
        x = text(g, f, "Тепло " + num(d.heatSupply) + "/" + num(d.heatDemand), x, r1, warm ? 0xF0A050 : 0xFF6060) + 12;
        x = text(g, f, "Ген. " + d.genPower + "/4", x, r1, 0xE07020) + 12;
        x = text(g, f, "Жители " + num(d.pop) + (d.pop > d.shelter ? " (без крова " + num(d.pop - d.shelter) + ")" : ""), x, r1, d.pop > d.shelter ? 0xFFB070 : 0xE8E4D8) + 12;
        text(g, f, "Руки " + num(d.workforce) + "/" + num(d.workNeed), x, r1, d.workforce >= d.workNeed ? 0xE8E4D8 : 0xFFB070);
        // строка 2: запасы
        x = x0 + 6;
        int r2 = yy + 15;
        for (Res r : Res.values()) {
            double v = d.stock[r.ordinal()], rt = d.rate[r.ordinal()];
            x = text(g, f, SHORT[r.ordinal()] + " ", x, r2, r.color);
            x = text(g, f, num(v), x, r2, 0xFFFFFF);
            if (Math.abs(rt) >= 0.5) x = text(g, f, (rt > 0 ? " ▲" : " ▼") + num(Math.abs(rt)), x, r2, rt > 0 ? 0x80E080 : 0xFF7070);
            x += 10;
        }
        // строка 3: беды
        x = x0 + 6;
        int r3 = yy + 27;
        for (int i = 0; i < 5; i++) {
            float v = d.trouble[i];
            int c = v < 20 ? 0x90A890 : v < 50 ? 0xE0C060 : 0xFF6050;
            x = text(g, f, City.TROUBLE[i] + " ", x, r3, 0xB8B4A8);
            g.fill(x, r3 + 1, x + 40, r3 + 7, 0x80000000);
            g.fill(x, r3 + 1, x + (int) (40 * v / 100F), r3 + 7, 0xFF000000 | c);
            x += 44;
            x = text(g, f, Math.round(v) + "%", x, r3, c) + 10;
        }
        if (!d.steward.isEmpty()) text(g, f, "Распорядитель: " + d.steward, x + 6, r3, 0xD0C090);
        g.pose().popPose();
        return y + (int) (42 * s);
    }

    /** Глава и её задачи — справа под панелью. */
    static void story(GuiGraphics g, Font f, int w, int y, Net.Hud d) {
        if (d.chapter.isEmpty()) return;
        float s = 0.7F;
        int bw = 190;
        g.pose().pushPose();
        g.pose().translate(w - bw * s - 4, y, 0);
        g.pose().scale(s, s, 1);
        int lines = 1 + d.goals.size() + (d.dilemma.isEmpty() ? 0 : 1) + (d.storm > 0 ? 1 : 0);
        g.fill(0, 0, bw, 4 + lines * 10, 0x90101418);
        g.drawString(f, d.chapter, 4, 2, 0xFFE0A040, true);
        int yy = 12;
        if (d.storm > 0) { g.drawString(f, "❄ " + com.frostcity.city.Story.STORM[d.storm], 4, yy, 0xFF90C8FF, true); yy += 10; }
        for (String gl : d.goals) {
            String t = f.plainSubstrByWidth(gl, bw - 6);
            g.drawString(f, t, 4, yy, gl.startsWith("✔") ? 0xFF80D080 : 0xFFE8E4D8, true);
            yy += 10;
        }
        if (!d.dilemma.isEmpty()) g.drawString(f, "Решение: " + d.dilemma + " (K)", 4, yy, 0xFFFFD060, true);
        g.pose().popPose();
    }

    static int text(GuiGraphics g, Font f, String s, int x, int y, int c) {
        g.drawString(f, s, x, y, 0xFF000000 | c, true);
        return x + f.width(s);
    }

    static void body(GuiGraphics g, Font f, int w, int h, Net.Hud d) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isCreative() || mc.player.isSpectator()) return;
        int x = w / 2 - 91, y = h - 49 - (mc.player.getArmorValue() > 0 ? 10 : 0);
        float b = d.body;
        g.fill(x, y, x + 60, y + 5, 0xA0000000);
        int c = b > 60 ? 0xF0A050 : b > 30 ? 0xA0C0E0 : 0x60A0FF;
        g.fill(x, y, x + (int) (60 * b / 100F), y + 5, 0xFF000000 | c);
        String s = "Тело " + Math.round(b) + "% · ощущается " + Math.round(d.feel) + "°";
        g.pose().pushPose();
        g.pose().translate(x + 64, y - 1, 0);
        g.pose().scale(0.7F, 0.7F, 1);
        g.drawString(f, s, 0, 0, d.feel < 0 ? 0xFF90C0FF : 0xFFF0C080, true);
        g.pose().popPose();
    }
}
