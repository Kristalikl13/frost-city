package com.frostcity.client;

import com.frostcity.city.Faction;
import com.frostcity.city.Law;
import com.frostcity.net.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Зал Совета: полукруг из 100 мест по фракциям, текущее заседание и голоса, переговоры распорядителя,
 * фракции с доверием (вступить), законы (внести), выборы распорядителя.
 */
public class CouncilScreen extends Screen {
    private int built = -1, page;

    public CouncilScreen() { super(Component.literal("Зал Совета")); }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void tick() {
        if (ClientState.council != null && built != ClientState.councilVersion) { built = ClientState.councilVersion; buttons(); }
    }

    private void send(int kind, int a, int b, String s) { Net.CH.sendToServer(new Net.CouncilAct(kind, a, b, s)); }

    private Button add(int x, int y, int w, int h, String s, boolean on, Runnable r) {
        Button b = Button.builder(Component.literal(s), bb -> r.run()).bounds(x, y, w, h).build();
        b.active = on;
        addRenderableWidget(b);
        return b;
    }

    int colW() { return Math.min(170, width / 3 - 6); }

    private void buttons() {
        clearWidgets();
        Net.CouncilData d = ClientState.council;
        if (d == null) return;
        int lx = 6, rx = width - colW() - 6, cx = width / 2;
        // фракции (слева): вступить / переговоры
        int y = 44;
        for (Faction f : Faction.values()) {
            int i = f.ordinal();
            if (!d.active[i]) continue;
            if (d.myFaction != i) add(lx + colW() - 52, y + 1, 52, 12, "Вступить", true, () -> send(Net.C_JOIN, i, 0, ""));
            else add(lx + colW() - 52, y + 1, 52, 12, "Выйти", true, () -> send(Net.C_LEAVE, 0, 0, ""));
            if (d.session >= 0 && d.canAct && !d.bribed[i]) {
                add(lx, y + 24, colW() / 2 - 2, 12, "Подкуп " + Math.max(5, d.seats[i] * 3), true, () -> send(Net.C_NEGOTIATE, i, 0, ""));
                add(lx + colW() / 2, y + 24, colW() / 2, 12, "Обещать", !d.promise[i], () -> send(Net.C_NEGOTIATE, i, 1, ""));
                y += 14;
            }
            y += 26;
        }
        // заседание (по центру): за / против
        if (d.session >= 0) {
            int by = height / 2 + 33;
            add(cx - 62, by, 60, 18, (d.myVote == 1 ? "✔ " : "") + "За", true, () -> send(Net.C_VOTE, 1, 0, ""));
            add(cx + 2, by, 60, 18, (d.myVote == 0 ? "✔ " : "") + "Против", true, () -> send(Net.C_VOTE, 0, 0, ""));
        }
        // законы (справа): внести
        if (d.canAct && d.session < 0) {
            List<Law> list = new ArrayList<>();
            for (Law l : Law.values()) if (!d.laws.contains(l.ordinal())) list.add(l);
            int per = Math.max(3, (height - 120) / 16);
            int pages = (list.size() + per - 1) / per;
            page = Math.min(page, Math.max(0, pages - 1));
            int ly = 44 + 10 + d.laws.size() * 10 + 14;
            for (int k = page * per; k < Math.min(list.size(), (page + 1) * per); k++) {
                Law l = list.get(k);
                Button b = add(rx, ly, colW(), 14, l.group + ": " + l.ru, d.nextSession <= 0, () -> send(Net.C_PROPOSE, l.ordinal(), 0, ""));
                b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(l.desc + "\n" + axes(l))));
                ly += 16;
            }
            if (pages > 1) {
                add(rx, ly + 2, colW() / 2 - 2, 14, "◀", page > 0, () -> { page--; buttons(); });
                add(rx + colW() / 2, ly + 2, colW() / 2, 14, "▶", page < pages - 1, () -> { page++; buttons(); });
            }
        }
        // решение распорядителя (сюжет)
        if (d.dilemma >= 0) {
            var dl = com.frostcity.city.Story.DILEMMAS[d.dilemma];
            int dy = height / 2 + 75;
            add(cx - 150, dy, 148, 14, "1) " + dl.a(), d.canAct, () -> send(Net.C_DILEMMA, 0, 0, ""));
            add(cx + 2, dy, 148, 14, "2) " + dl.b(), d.canAct, () -> send(Net.C_DILEMMA, 1, 0, ""));
        }
        // выборы (внизу по центру)
        int ey = height - 34;
        add(cx - 150, ey, 90, 16, "Выдвинуться", true, () -> send(Net.C_RUN, 0, 0, ""));
        if (d.election) {
            int x = cx - 56;
            for (String[] c : d.candidates) {
                if (x > width - colW() - 70) break;
                String id = c[0];
                add(x, ey, 70, 16, (id.equals(d.myBallot) ? "✔ " : "") + c[1] + " (" + c[2] + ")", true, () -> send(Net.C_ELECT, 0, 0, id));
                x += 72;
            }
        }
    }

    static String axes(Law l) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 3; i++) if (l.axes[i] != 0) s.append(Faction.AXIS[i][l.axes[i] > 0 ? 0 : 1]).append(' ');
        return s.length() == 0 ? "дух времени не меняет" : "дух времени: " + s.toString().trim();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0xF01A1614);
        Net.CouncilData d = ClientState.council;
        g.drawCenteredString(font, "ЗАЛ СОВЕТА", width / 2, 6, 0xFFE0A040);
        if (d == null) { g.drawCenteredString(font, "Загрузка…", width / 2, height / 2, 0xFFFFFF); return; }
        // напряжение и доверие
        bar(g, width / 2 - 150, 20, 140, "Напряжение " + Math.round(d.tension) + "%", d.tension / 100F, d.tension > 60 ? 0xE05040 : 0xE0A040);
        bar(g, width / 2 + 10, 20, 140, "Доверие Совета " + Math.round(d.avgTrust) + "%", d.avgTrust / 100F, d.avgTrust < 30 ? 0xE05040 : 0x70C070);
        // дух времени — компактно между колонками
        int zy = 32, zx = width / 2 - 78;
        for (int i = 0; i < 3; i++) {
            int x = zx + i * 53;
            g.pose().pushPose();
            g.pose().translate(x, zy, 0);
            g.pose().scale(0.6F, 0.6F, 1);
            g.drawString(font, Faction.AXIS[i][0].substring(0, 4) + "–" + Faction.AXIS[i][1].substring(0, 4), 0, 0, 0xFF908878, false);
            g.pose().popPose();
            g.fill(x, zy + 7, x + 48, zy + 9, 0xFF403830);
            int p = x + 24 - (int) (d.zeit[i] / 100F * 24);
            g.fill(p - 1, zy + 5, p + 2, zy + 11, 0xFFFFE070);
        }
        hemicycle(g, d);
        // фракции
        int lx = 6, y = 44;
        g.drawString(font, "Фракции", lx, 32, 0xFFE0A040);
        for (Faction f : Faction.values()) {
            int i = f.ordinal();
            if (!d.active[i]) continue;
            g.fill(lx, y, lx + 4, y + 22, 0xFF000000 | f.color);
            g.drawString(font, f.ru + (d.myFaction == i ? " (вы)" : ""), lx + 7, y + 2, 0xFF000000 | f.color, false);
            g.drawString(font, "мест " + d.seats[i] + " · игроков " + d.members[i] + (d.promise[i] ? " · ждёт" : ""), lx + 7, y + 12, 0xFFA0A0A0, false);
            int tw = colW() - 60;
            g.fill(lx + 7, y + 21, lx + 7 + tw, y + 23, 0xFF302820);
            g.fill(lx + 7, y + 21, lx + 7 + (int) (tw * d.trust[i] / 100F), y + 23, d.trust[i] < 30 ? 0xFFE05040 : 0xFF70C070);
            if (mx >= lx && mx < lx + colW() - 56 && my >= y && my < y + 24)
                g.renderTooltip(font, font.split(Component.literal(f.about + "\n" + f.axesText() + "\nДоверие " + Math.round(d.trust[i]) + "%"), 200), mx, my);
            y += 26 + (d.session >= 0 && d.canAct && !d.bribed[i] ? 14 : 0);
        }
        // законы
        int rx = width - colW() - 6, ly = 44;
        g.drawString(font, "Действующие законы", rx, 32, 0xFFE0A040);
        if (d.laws.isEmpty()) { g.drawString(font, "пока нет", rx, ly, 0xFF808080); ly += 10; }
        for (int l : d.laws) { g.drawString(font, "• " + Law.values()[l].ru, rx, ly, 0xFFE8E4D8); ly += 10; }
        if (d.canAct && d.session < 0)
            g.drawString(font, d.nextSession > 0 ? "Совет соберётся через " + CityHud.time(d.nextSession) : "Внести закон:", rx, ly + 4, 0xFFE0A040);
        // заседание
        int cy = height / 2 - 6;
        if (d.session >= 0) {
            Law l = Law.values()[d.session];
            g.drawCenteredString(font, "«" + l.ru + "» — вносит " + d.proposer, width / 2, cy, 0xFFFFE070);
            int ty = cy + 11;
            var desc = font.split(Component.literal(l.desc), Math.min(320, width - 2 * colW() - 10));
            for (int k = 0; k < Math.min(2, desc.size()); k++) { g.drawCenteredString(font, desc.get(k), width / 2, ty, 0xFFD0C8B8); ty += 9; }
            g.drawCenteredString(font, "За " + d.yes + " · против " + d.no + " · сомневаются " + d.und + (d.people > 0 ? " (народных голосов " + d.people + ")" : "")
                    + " · итог через " + CityHud.time(d.msLeft), width / 2, cy + 29, 0xFFE8E4D8);
        } else g.drawCenteredString(font, "Совет не заседает", width / 2, cy, 0xFF808080);
        if (d.dilemma >= 0) {
            var dl = com.frostcity.city.Story.DILEMMAS[d.dilemma];
            g.drawCenteredString(font, "РЕШЕНИЕ: «" + dl.title() + "» — " + CityHud.time(d.dilemmaLeft), width / 2, height / 2 + 56, 0xFFFFD060);
            var tx = font.split(Component.literal(dl.text()), Math.min(360, width - 2 * colW() + 40));
            if (!tx.isEmpty()) g.drawCenteredString(font, tx.get(0), width / 2, height / 2 + 65, 0xFFD0C8B8);
        }
        // выборы
        g.drawString(font, d.election ? "ВЫБОРЫ РАСПОРЯДИТЕЛЯ — итог через " + CityHud.time(d.electionLeft) : "Выборы: раз в 4 недели или при недоверии Совета",
                width / 2 - 150, height - 44, d.election ? 0xFFFFE070 : 0xFF808080, false);
        super.render(g, mx, my, pt);
    }

    void bar(GuiGraphics g, int x, int y, int w, String s, float v, int c) {
        g.fill(x, y + 9, x + w, y + 12, 0xFF302820);
        g.fill(x, y + 9, x + (int) (w * Math.max(0, Math.min(1, v))), y + 12, 0xFF000000 | c);
        g.drawString(font, s, x, y, 0xFFE8E4D8, false);
    }

    /** 100 мест полукругом: цвет фракции; на заседании — яркие «за», тёмные «против», серые — сомневаются. */
    void hemicycle(GuiGraphics g, Net.CouncilData d) {
        int cx = width / 2, cy = height / 2 - 12;
        int rows = 5;
        int[] perRow = {14, 17, 20, 23, 26};
        double sx = Math.max(0.9, Math.min(1.5, (width - 2 * colW() - 24) / 2.0 / 50.0));
        // список мест по фракциям
        List<int[]> seats = new ArrayList<>();
        for (Faction f : Faction.values()) {
            int i = f.ordinal();
            if (!d.active[i]) continue;
            int[] t = d.tally[i];
            for (int k = 0; k < d.seats[i]; k++) {
                int vote = d.session < 0 ? -1 : k < t[0] ? 1 : k < t[0] + t[1] ? 0 : 2;
                seats.add(new int[]{f.color, vote});
            }
        }
        // сортировка по углу: заполняем по колонкам слева направо
        List<double[]> pos = new ArrayList<>();
        for (int r = 0; r < rows; r++) {
            double rad = 22 + r * 7;
            for (int k = 0; k < perRow[r]; k++) {
                double a = Math.PI - Math.PI * (k + 0.5) / perRow[r];
                pos.add(new double[]{a, cx + Math.cos(a) * rad * sx, cy - Math.sin(a) * rad});
            }
        }
        pos.sort((p, q) -> Double.compare(q[0], p[0]));
        for (int k = 0; k < Math.min(pos.size(), seats.size()); k++) {
            int[] s = seats.get(k);
            double[] p = pos.get(k);
            int c = s[0];
            if (s[1] == 0) c = CouncilScreen.dark(c);
            else if (s[1] == 2) c = 0x707070;
            int x = (int) p[1], y = (int) p[2];
            g.fill(x - 1, y - 1, x + 2, y + 2, 0xFF000000 | c);
            if (s[1] == 1) g.fill(x, y, x + 1, y + 1, 0xFFFFFFFF);
        }
    }

    static int dark(int c) { return ((c >> 17 & 0x7F) << 16) | ((c >> 9 & 0x7F) << 8) | (c >> 1 & 0x7F); }

    @Override
    public boolean keyPressed(int key, int sc, int mods) {
        if (ClientSetup.COUNCIL_KEY.matches(key, sc)) { onClose(); return true; }
        return super.keyPressed(key, sc, mods);
    }
}
