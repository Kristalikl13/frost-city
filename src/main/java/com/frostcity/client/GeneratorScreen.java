package com.frostcity.client;

import com.frostcity.FrostCity;
import com.frostcity.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Пульт генератора: манометр износа, рычаги режимов 1–4 (4 — перегрузка), тепло и топливо,
 * гнёзда паровых ядер, резервный котёл, гудок, кто больше всех подбросил угля. При аварии — красный баннер.
 */
public class GeneratorScreen extends Screen {
    static final ResourceLocation GAUGE = FrostCity.id("textures/gui/gen_gauge.png");
    static Net.GenData data;
    static final String[] MODE = {"Экономия", "Норма", "Усиленный", "ПЕРЕГРУЗКА"};
    int x, y, w, h;
    final List<int[]> hot = new ArrayList<>();
    float needle = -1;

    public static void open() { Net.CH.sendToServer(new Net.GenAct(Net.G_OPEN, 0)); }

    public static void data(Net.GenData d) {
        data = d;
        Minecraft mc = Minecraft.getInstance();
        if (d.open && !(mc.screen instanceof GeneratorScreen)) mc.setScreen(new GeneratorScreen());
    }

    public GeneratorScreen() { super(Component.literal("Генератор")); }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        w = Math.min(width - 16, 420);
        h = Math.min(height - 16, 268);
        x = (width - w) / 2;
        y = (height - h) / 2;
    }

    int t;

    @Override
    public void tick() { if (++t % 20 == 0) Net.CH.sendToServer(new Net.GenAct(Net.G_REFRESH, 0)); }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Ui.backdrop(g, width, height);
        Ui.panel(g, x, y, w, h);
        hot.clear();
        Ui.title(g, font, "ГЕНЕРАТОР ПРЕДЕЛА", x + w / 2, y + 8, 1F);
        Net.GenData d = data;
        if (d == null) { super.render(g, mx, my, pt); return; }
        long now = System.currentTimeMillis();
        // ---------------------------------------------------------- манометр износа
        int gs = 96, gx = x + 12, gy = y + 24;
        Ui.blend();
        g.blit(GAUGE, gx, gy, gs, gs, 0, 0, 128, 128, 128, 128);
        float target = d.strain;
        needle = needle < 0 ? target : needle + (target - needle) * 0.08F;
        float shake = d.power == 4 || d.broken ? (float) Math.sin(now / 37.0) * 1.2F : 0;
        double a = Math.toRadians(135 + 270 * (Math.max(0, Math.min(100, needle + shake)) / 100.0));
        float cx = gx + gs / 2F, cy = gy + gs / 2F;
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotation((float) a));
        g.fill(-6, -1, (int) (gs * 0.38F), 1, 0xFFF5A842);
        g.fill(-6, -2, 0, 2, 0xFF151A21);
        g.pose().popPose();
        g.fill((int) cx - 3, (int) cy - 3, (int) cx + 3, (int) cy + 3, 0xFFC8903E);
        String sv = Math.round(d.strain) + "%";
        Ui.small(g, font, sv, cx - font.width(sv) * 0.45F, gy + gs - 26, d.strain >= 80 ? Ui.RED : 0xFF151A21, 0.9F);
        Ui.small(g, font, "ИЗНОС", gx + gs / 2F - font.width("ИЗНОС") * 0.3F, gy + gs + 3, Ui.DIM, 0.6F);
        String trend = d.broken ? "авария" : d.power == 4 ? "растёт быстро" : d.power == 3 ? "растёт медленно" : "спадает";
        Ui.small(g, font, trend, gx + gs / 2F - font.width(trend) * 0.3F, gy + gs + 11, d.power == 4 || d.broken ? Ui.RED : Ui.CREAM, 0.6F);
        // ---------------------------------------------------------- рычаги режимов
        int rx = gx + gs + 14, ry = y + 26, rw = x + w - 12 - rx;
        Ui.small(g, font, "РЕЖИМ" + (d.canAct ? "" : " · меняет распорядитель"), rx, ry, Ui.GOLD, 0.65F);
        int lw = (rw - 9) / 4;
        for (int i = 0; i < 4; i++) {
            int bx = rx + i * (lw + 3), by = ry + 10;
            boolean on = d.power == i + 1, locked = d.broken && i >= 2, hov = mx >= bx && mx < bx + lw && my >= by && my < by + 34;
            int col = on ? (i == 3 ? 0xFF8A2A14 : 0xFF8C5A1E) : locked ? 0xFF241E1A : hov && d.canAct ? 0xFF2E3742 : 0xFF1E242C;
            g.fill(bx - 1, by - 1, bx + lw + 1, by + 35, 0xFF4E5A66);
            g.fillGradient(bx, by, bx + lw, by + 34, col, 0xFF120C08);
            // рычаг
            int lx = bx + lw / 2, top = on ? by + 6 : by + 14;
            g.fill(lx - 1, top, lx + 1, by + 24, 0xFF9A9284);
            g.fill(lx - 3, top - 3, lx + 3, top + 1, on ? (i == 3 ? 0xFFFF6A3C : 0xFFF2C46B) : 0xFF6A645A);
            String n = String.valueOf(i + 1);
            Ui.small(g, font, n, bx + 4, by + 3, on ? 0xFFFFF4DC : Ui.DIM, 0.8F);
            String m = MODE[i];
            Ui.small(g, font, m, bx + lw / 2F - font.width(m) * 0.27F, by + 26, locked ? 0xFF6A645A : on ? 0xFFFFF4DC : Ui.CREAM, 0.54F);
            if (on && i == 3) g.fill(bx, by, bx + lw, by + 1, ((int) (150 + 100 * Math.sin(now / 150.0)) << 24) | 0xFF4020);
            hot.add(new int[]{bx, by, lw, 34, 100 + i});
        }
        // ---------------------------------------------------------- тепло и топливо
        int iy = ry + 50;
        Ui.small(g, font, "Тепло " + CityHud.num(d.heat) + " / нужно " + CityHud.num(d.demand), rx, iy, Ui.CREAM, 0.62F);
        Ui.bar(g, rx, iy + 8, rw, 5, (float) (d.demand <= 0 ? 1 : d.heat / d.demand), d.heat >= d.demand ? 0xE08A30 : 0xC04030);
        double weeks = d.burn <= 0 ? 99 : d.fuel / d.burn;
        Ui.icon(g, Ui.I_FUEL, rx, iy + 17, 9);
        Ui.small(g, font, "Топливо " + CityHud.num(d.fuel) + " · жжём " + CityHud.num(d.burn) + "/нед · хватит на " + (weeks >= 99 ? "долго" : String.format(java.util.Locale.ROOT, "%.1f нед", weeks)),
                rx + 11, iy + 19, weeks < 1 ? Ui.RED : Ui.CREAM, 0.6F);
        // ядра
        int cy2 = iy + 32;
        Ui.small(g, font, "Паровые ядра", rx, cy2, Ui.GOLD, 0.62F);
        for (int i = 0; i < 3; i++) {
            int sx = rx + 58 + i * 16;
            g.fill(sx, cy2 - 2, sx + 12, cy2 + 10, 0xFF4E5A66);
            g.fill(sx + 1, cy2 - 1, sx + 11, cy2 + 9, 0xFF0C1014);
            if (i < d.cores) Ui.icon(g, Ui.I_CORE, sx + 1, cy2 - 1, 10);
        }
        button(g, rx + 112, cy2 - 2, rw - 112, "Установить (2 ядра, есть " + (int) d.coreStock + ")", d.canAct && d.cores < 3 && d.coreStock >= 2, mx, my, 200);
        // котёл
        int by2 = cy2 + 16;
        Ui.small(g, font, "Резервный котёл: " + (d.boilerOn ? "ГОРИТ на материалах" : d.boiler ? "стоит, ждёт" : "нет"), rx, by2 + 1, d.boilerOn ? Ui.EMBER : Ui.CREAM, 0.62F);
        if (!d.boiler) button(g, rx + 112, by2 - 1, rw - 112, "Построить (3000 мат. + 150 преф.)", d.canAct, mx, my, 201);
        // автоматоны
        int ay2 = by2 + 14;
        Ui.small(g, font, "Автоматоны: " + d.automatons + "/8 · каждый — 60 рабочих", rx, ay2 + 1, Ui.CREAM, 0.62F);
        button(g, rx + 112, ay2 - 1, rw - 112, "Собрать (2 ядра + 400 мат.)", d.canAct && d.automatons < 8, mx, my, 203);
        // гудок
        int hy = ay2 + 16;
        button(g, rx, hy, 90, d.hornLeft > 0 ? "Гудок через " + (d.hornLeft / 1000 + 1) + " с" : "Дать гудок", d.hornLeft <= 0, mx, my, 202);
        Ui.small(g, font, "Сам гудит на смену: 6:00 и 18:00, и перед бурей", rx + 96, hy + 3, Ui.DIM, 0.55F);
        // ---------------------------------------------------------- кочегары
        int ky = gy + gs + 24;
        Ui.inset(g, gx, ky, gs, y + h - 14 - ky);
        Ui.small(g, font, "КОЧЕГАРЫ", gx + 5, ky + 4, Ui.GOLD, 0.6F);
        int yy = ky + 13;
        for (String s : d.top) {
            String[] p = s.split("\\|");
            Ui.small(g, font, p[0], gx + 5, yy, Ui.CREAM, 0.55F);
            Ui.small(g, font, p[1], gx + gs - 5 - font.width(p[1]) * 0.55F, yy, Ui.EMBER, 0.55F);
            yy += 7;
        }
        Ui.small(g, font, "ты: " + Math.round(d.myStoked), gx + 5, y + h - 22, Ui.DIM, 0.55F);
        // ---------------------------------------------------------- авария
        int ay = hy + 18;
        if (d.broken) {
            float p = (float) (0.6 + 0.4 * Math.sin(now / 200.0));
            g.fill(rx - 1, ay - 1, rx + rw + 1, ay + 31, 0xFF6B1E10);
            g.fill(rx, ay, rx + rw, ay + 30, ((int) (p * 200) << 24) | 0x3A0C06);
            Ui.small(g, font, "АВАРИЯ: сорваны вентили " + d.fixed + "/" + d.valves, rx + 6, ay + 4, 0xFFFFB090, 0.75F);
            Ui.small(g, font, "Тепла втрое меньше, режим не выше 2. Возьми железный слиток", rx + 6, ay + 14, Ui.CREAM, 0.56F);
            Ui.small(g, font, "и ПКМ по вентилю со свистящим паром (подсвечены искрами).", rx + 6, ay + 21, Ui.CREAM, 0.56F);
        } else {
            Ui.small(g, font, "Перегрузка (4) даёт больше тепла, но износ растёт: на 100% — авария.", rx, ay + 2, Ui.DIM, 0.55F);
            Ui.small(g, font, "Топки в зале принимают уголь прямо из рук: ПКМ, Shift — стопку.", rx, ay + 10, Ui.DIM, 0.55F);
        }
        super.render(g, mx, my, pt);
    }

    void button(GuiGraphics g, int bx, int by, int bw, String s, boolean ok, int mx, int my, int id) {
        boolean hov = ok && mx >= bx && mx < bx + bw && my >= by && my < by + 12;
        g.fill(bx - 1, by - 1, bx + bw + 1, by + 13, 0xFF4E5A66);
        g.fill(bx, by, bx + bw, by + 12, !ok ? 0xFF2A2622 : hov ? 0xFFA07028 : 0xFF8C5A1E);
        g.fill(bx, by, bx + bw, by + 1, 0x50FFFFFF);
        String t2 = s;
        while (font.width(t2) * 0.6F > bw - 4 && t2.length() > 3) t2 = t2.substring(0, t2.length() - 1);
        Ui.small(g, font, t2, bx + bw / 2F - font.width(t2) * 0.3F, by + 3, ok ? 0xFFFFF4DC : 0xFF7A7670, 0.6F);
        if (ok) hot.add(new int[]{bx, by, bw, 12, id});
    }

    @Override
    public boolean mouseClicked(double mx, double my, int b) {
        for (int[] c : hot) {
            if (mx < c[0] || mx >= c[0] + c[2] || my < c[1] || my >= c[1] + c[3]) continue;
            press(c[4]);
            return true;
        }
        return super.mouseClicked(mx, my, b);
    }

    /** Нажатие по номеру (и для съёмки): 100–103 — режимы, 200 — ядро, 201 — котёл, 202 — гудок. */
    public void press(int id) {
        Net.GenData d = data;
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                id >= 100 && id < 104 ? net.minecraft.sounds.SoundEvents.LEVER_CLICK : net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1F, 0.5F));
        if (id >= 100 && id < 104 && d != null) Net.CH.sendToServer(new Net.GenAct(Net.G_POWER, id - 100 + 1 - d.power));
        else if (id == 200) Net.CH.sendToServer(new Net.GenAct(Net.G_CORE, 0));
        else if (id == 201) Net.CH.sendToServer(new Net.GenAct(Net.G_BOILER, 0));
        else if (id == 202) Net.CH.sendToServer(new Net.GenAct(Net.G_HORN, 0));
        else if (id == 203) Net.CH.sendToServer(new Net.GenAct(Net.G_AUTOMATON, 0));
    }
}
