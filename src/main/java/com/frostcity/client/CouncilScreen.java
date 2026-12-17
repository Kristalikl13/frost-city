package com.frostcity.client;

import com.frostcity.city.Faction;
import com.frostcity.city.Law;
import com.frostcity.net.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Зал Совета: слева фракции с эмблемами и доверием, по центру полукруг из 100 мест, заседание, сюжетное решение и выборы,
 * справа — вкладки «Законы» и «Квартал» (глава, ворота, пропуска).
 */
public class CouncilScreen extends Screen {
    private int built = -1, page;
    private boolean quarterTab;

    public CouncilScreen() { super(Component.literal("Зал Совета")); }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void tick() {
        if (ClientState.council != null && built != ClientState.councilVersion) { built = ClientState.councilVersion; buttons(); }
    }

    private void send(int kind, int a, int b, String s) { Net.CH.sendToServer(new Net.CouncilAct(kind, a, b, s)); }

    private Ui.FButton add(int x, int y, int w, int h, String s, boolean on, Runnable r) {
        Ui.FButton b = new Ui.FButton(x, y, w, h, s, bb -> r.run());
        b.active = on;
        addRenderableWidget(b);
        return b;
    }

    int colW() { return Math.min(158, width / 3 - 8); }

    int top() { return 50; }

    private void buttons() {
        clearWidgets();
        Net.CouncilData d = ClientState.council;
        if (d == null) return;
        int lx = 8, rx = width - colW() - 8, cx = width / 2;
        // фракции
        int y = top() + 18;
        for (Faction f : Faction.values()) {
            int i = f.ordinal();
            if (!d.active[i]) continue;
            if (d.myFaction != i) add(lx + colW() - 54, y + 2, 46, 12, "Вступить", true, () -> send(Net.C_JOIN, i, 0, ""));
            else add(lx + colW() - 54, y + 2, 46, 12, "Выйти", true, () -> send(Net.C_LEAVE, 0, 0, ""));
            if (d.session >= 0 && d.canAct && !d.bribed[i]) {
                add(lx + 8, y + 26, colW() / 2 - 10, 11, "Подкуп " + Math.max(5, d.seats[i] * 3), true, () -> send(Net.C_NEGOTIATE, i, 0, ""));
                add(lx + colW() / 2 + 1, y + 26, colW() / 2 - 9, 11, "Обещать", !d.promise[i], () -> send(Net.C_NEGOTIATE, i, 1, ""));
                y += 12;
            }
            y += 28;
        }
        // заседание
        if (d.session >= 0) {
            int by = height / 2 + 33;
            add(cx - 62, by, 60, 16, (d.myVote == 1 ? "✔ " : "") + "За", true, () -> send(Net.C_VOTE, 1, 0, ""));
            add(cx + 2, by, 60, 16, (d.myVote == 0 ? "✔ " : "") + "Против", true, () -> send(Net.C_VOTE, 0, 0, ""));
        }
        if (d.dilemma >= 0) {
            var dl = com.frostcity.city.Story.DILEMMAS[d.dilemma];
            int dy = height / 2 + 75, w = Math.min(150, (rx - lx - colW() - 30) / 2);
            add(cx - w - 2, dy, w, 14, "1) " + dl.a(), d.canAct, () -> send(Net.C_DILEMMA, 0, 0, ""));
            add(cx + 2, dy, w, 14, "2) " + dl.b(), d.canAct, () -> send(Net.C_DILEMMA, 1, 0, ""));
        }
        // выборы
        int ey = height - 26;
        add(lx + colW() + 14, ey, 80, 14, "Выдвинуться", true, () -> send(Net.C_RUN, 0, 0, ""));
        if (d.election) {
            int x = lx + colW() + 98;
            for (String[] c : d.candidates) {
                if (x > rx - 70) break;
                String id = c[0];
                add(x, ey, 66, 14, (id.equals(d.myBallot) ? "✔ " : "") + c[1] + " (" + c[2] + ")", true, () -> send(Net.C_ELECT, 0, 0, id));
                x += 68;
            }
        }
        // вкладки справа
        int tw = (colW() - 16) / 2;
        add(rx + 8, top() + 6, tw, 13, "Законы", quarterTab, () -> { quarterTab = false; buttons(); });
        add(rx + 8 + tw + 1, top() + 6, tw, 13, "Квартал", !quarterTab, () -> { quarterTab = true; buttons(); });
        if (!quarterTab) lawButtons(d, rx);
        else quarterButtons(d, rx);
    }

    void lawButtons(Net.CouncilData d, int rx) {
        if (!d.canAct || d.session >= 0) return;
        List<Law> list = new ArrayList<>();
        for (Law l : Law.values()) if (!d.laws.contains(l.ordinal())) list.add(l);
        int ly = top() + 34 + Math.max(1, d.laws.size()) * 9 + 12;
        int per = Math.max(3, (height - ly - 30) / 14);
        int pages = (list.size() + per - 1) / per;
        page = Math.min(page, Math.max(0, pages - 1));
        for (int k = page * per; k < Math.min(list.size(), (page + 1) * per); k++) {
            Law l = list.get(k);
            Ui.FButton b = add(rx + 8, ly, colW() - 16, 12, l.ru, d.nextSession <= 0, () -> send(Net.C_PROPOSE, l.ordinal(), 0, ""));
            b.setTooltip(Tooltip.create(Component.literal(l.group + ": " + l.desc + "\n" + axes(l))));
            ly += 13;
        }
        if (pages > 1) {
            int w = (colW() - 18) / 2;
            add(rx + 8, ly + 2, w, 12, "◀", page > 0, () -> { page--; buttons(); });
            add(rx + 10 + w, ly + 2, w, 12, "▶", page < pages - 1, () -> { page++; buttons(); });
        }
    }

    void quarterButtons(Net.CouncilData d, int rx) {
        if (d.myFaction < 0) return;
        int y = top() + 60;
        if (d.iAmLeader) {
            add(rx + 8, y, colW() - 16, 13, d.gatesOpen ? "Закрыть ворота" : "Открыть ворота для всех", true, () -> send(Net.C_GATES, d.gatesOpen ? 0 : 1, 0, ""));
            y += 16;
        }
        // пропуска — отозвать
        for (String[] p : d.passes) {
            if (y > height - 80) break;
            if (d.iAmLeader) add(rx + colW() - 40, y, 32, 10, "отозв.", true, () -> send(Net.C_UNPASS, 0, 0, p[0]));
            y += 11;
        }
        y += 14;
        // игроки онлайн: выдать пропуск / голос за главу
        if (minecraft.getConnection() == null) return;
        for (var info : minecraft.getConnection().getOnlinePlayers()) {
            if (y > height - 30) break;
            var id = info.getProfile().getId();
            if (minecraft.player != null && id.equals(minecraft.player.getUUID())) continue;
            if (d.iAmLeader) {
                add(rx + colW() - 74, y, 32, 10, "1 ч", true, () -> send(Net.C_PASS, 60, 0, id.toString()));
                add(rx + colW() - 40, y, 32, 10, "навсегда", true, () -> send(Net.C_PASS, 0, 0, id.toString()));
            } else add(rx + colW() - 50, y, 42, 10, "в главы", true, () -> send(Net.C_LEADER, 0, 0, id.toString()));
            y += 11;
        }
    }

    static String axes(Law l) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 3; i++) if (l.axes[i] != 0) s.append(Faction.AXIS[i][l.axes[i] > 0 ? 0 : 1]).append(' ');
        return s.length() == 0 ? "дух времени не меняет" : "дух времени: " + s.toString().trim();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Ui.backdrop(g, width, height);
        Net.CouncilData d = ClientState.council;
        Ui.panel(g, width / 2 - 120, 4, 240, 42);
        Ui.icon(g, Ui.I_COUNCIL, width / 2 - 112, 10, 16);
        Ui.title(g, font, "ЗАЛ СОВЕТА", width / 2, 10, 1.2F);
        if (d == null) {
            g.drawCenteredString(font, "Созываю Совет…", width / 2, height / 2, Ui.CREAM);
            return;
        }
        Ui.icon(g, Ui.I_TENSION, width / 2 - 106, 28, 11);
        Ui.bar(g, width / 2 - 93, 32, 80, 4, d.tension / 100F, d.tension > 60 ? 0xD84A36 : 0xD89A3A);
        Ui.small(g, font, "напряжение " + Math.round(d.tension) + "%", width / 2 - 93, 37, Ui.DIM, 0.5F);
        Ui.icon(g, Ui.I_TRUST, width / 2 + 8, 28, 11);
        Ui.bar(g, width / 2 + 21, 32, 80, 4, d.avgTrust / 100F, d.avgTrust < 30 ? 0xD84A36 : 0x5EB06A);
        Ui.small(g, font, "доверие Совета " + Math.round(d.avgTrust) + "%", width / 2 + 21, 37, Ui.DIM, 0.5F);
        int lx = 8, rx = width - colW() - 8;
        // ----- фракции
        Ui.panel(g, lx, top(), colW(), height - top() - 6);
        Ui.small(g, font, "ФРАКЦИИ", lx + 10, top() + 7, Ui.GOLD, 0.75F);
        int y = top() + 18;
        for (Faction f : Faction.values()) {
            int i = f.ordinal();
            if (!d.active[i]) continue;
            Ui.icon(g, Ui.I_EMBLEM + i, lx + 8, y + 2, 16);
            Ui.small(g, font, f.ru + (d.myFaction == i ? " · вы" : ""), lx + 27, y + 2, 0xFF000000 | f.color, 0.72F);
            Ui.small(g, font, d.seats[i] + " мест · " + d.members[i] + " игр." + (d.leaders[i].isEmpty() ? "" : " · глава " + d.leaders[i]), lx + 27, y + 10, Ui.DIM, 0.52F);
            Ui.bar(g, lx + 27, y + 18, colW() - 90, 3, d.trust[i] / 100F, d.trust[i] < 30 ? 0xD84A36 : 0x5EB06A);
            if (d.promise[i]) Ui.small(g, font, "ждёт обещанного", lx + colW() - 60, y + 17, 0xFFFFB070, 0.45F);
            if (d.event[i] == 1) { g.fill(lx + colW() - 52, y + 2, lx + colW() - 10, y + 10, 0xFFB0301E); Ui.small(g, font, "ПРОТЕСТ", lx + colW() - 49, y + 3.5F, 0xFFFFFFFF, 0.55F); }
            if (d.event[i] == 2) { g.fill(lx + colW() - 52, y + 2, lx + colW() - 10, y + 10, 0xFF3C8A40); Ui.small(g, font, "МИТИНГ", lx + colW() - 48, y + 3.5F, 0xFFFFFFFF, 0.55F); }
            if (mx >= lx && mx < lx + colW() - 56 && my >= y && my < y + 24)
                g.renderTooltip(font, font.split(Component.literal(f.about + "\n" + f.axesText() + "\nДоверие " + Math.round(d.trust[i]) + "%"), 200), mx, my);
            y += 28 + (d.session >= 0 && d.canAct && !d.bribed[i] ? 12 : 0);
        }
        // ----- центр
        int cx0 = lx + colW() + 6, cx1 = rx - 6;
        Ui.panel(g, cx0, top(), cx1 - cx0, height - top() - 6);
        Ui.inset(g, cx0 + 8, top() + 8, cx1 - cx0 - 16, 76);
        int zx = width / 2 - 78, zy = top() + 12;
        for (int i = 0; i < 3; i++) {
            int x = zx + i * 53;
            Ui.small(g, font, Faction.AXIS[i][0] + " — " + Faction.AXIS[i][1], x, zy, Ui.DIM, 0.42F);
            g.fill(x, zy + 6, x + 48, zy + 8, 0xFF403830);
            int p = x + 24 - (int) (d.zeit[i] / 100F * 24);
            g.fill(p - 1, zy + 4, p + 2, zy + 10, 0xFFFFE070);
        }
        hemicycle(g, d);
        int cy = height / 2 - 6;
        if (d.session >= 0) {
            Law l = Law.values()[d.session];
            Ui.title(g, font, "«" + l.ru + "»", width / 2, cy, 0.95F);
            Ui.small(g, font, "вносит " + d.proposer + " · итог через " + CityHud.time(d.msLeft), width / 2 - font.width("вносит " + d.proposer + " · итог через " + CityHud.time(d.msLeft)) * 0.3F, cy + 10, Ui.DIM, 0.6F);
            var desc = font.split(Component.literal(l.desc), (int) ((cx1 - cx0 - 24) / 0.65F));
            float ty = cy + 18;
            for (int k = 0; k < Math.min(2, desc.size()); k++) {
                g.pose().pushPose(); g.pose().translate(width / 2F - font.width(desc.get(k)) * 0.325F, ty, 0); g.pose().scale(0.65F, 0.65F, 1);
                g.drawString(font, desc.get(k), 0, 0, Ui.CREAM, true); g.pose().popPose();
                ty += 7;
            }
            String tal = "за " + d.yes + " · против " + d.no + " · сомневаются " + d.und;
            Ui.small(g, font, tal, width / 2F - font.width(tal) * 0.3F, cy + 52, Ui.GOLD, 0.6F);
        } else Ui.small(g, font, "Совет не заседает", width / 2F - font.width("Совет не заседает") * 0.35F, cy + 4, Ui.DIM, 0.7F);
        if (d.dilemma >= 0) {
            var dl = com.frostcity.city.Story.DILEMMAS[d.dilemma];
            Ui.title(g, font, "РЕШЕНИЕ: «" + dl.title() + "»", width / 2, height / 2 + 54, 0.75F);
            var tx = font.split(Component.literal(dl.text() + " (" + CityHud.time(d.dilemmaLeft) + ")"), (int) ((cx1 - cx0 - 20) / 0.55F));
            if (!tx.isEmpty()) {
                g.pose().pushPose(); g.pose().translate(width / 2F - font.width(tx.get(0)) * 0.275F, height / 2F + 65, 0); g.pose().scale(0.55F, 0.55F, 1);
                g.drawString(font, tx.get(0), 0, 0, Ui.CREAM, true); g.pose().popPose();
            }
        }
        Ui.small(g, font, d.election ? "ВЫБОРЫ РАСПОРЯДИТЕЛЯ — итог через " + CityHud.time(d.electionLeft) : "Выборы — раз в 14 дней или при недоверии Совета",
                cx0 + 14, height - 36, d.election ? 0xFFFFE070 : Ui.DIM, 0.6F);
        // ----- справа
        Ui.panel(g, rx, top(), colW(), height - top() - 6);
        int ly = top() + 24;
        if (!quarterTab) {
            Ui.small(g, font, "Действующие законы", rx + 10, ly, Ui.GOLD, 0.65F);
            ly += 9;
            if (d.laws.isEmpty()) { Ui.small(g, font, "пока нет", rx + 12, ly, Ui.DIM, 0.6F); ly += 9; }
            for (int l : d.laws) { Ui.small(g, font, "• " + Law.values()[l].ru, rx + 12, ly, Ui.CREAM, 0.6F); ly += 9; }
            if (d.canAct && d.session < 0)
                Ui.small(g, font, d.nextSession > 0 ? "Совет соберётся через " + CityHud.time(d.nextSession) : "Внести закон:", rx + 10, ly + 3, Ui.GOLD, 0.6F);
        } else {
            if (d.myFaction < 0) {
                Ui.small(g, font, "Вступите во фракцию,", rx + 10, ly, Ui.CREAM, 0.6F);
                Ui.small(g, font, "чтобы видеть свой квартал.", rx + 10, ly + 8, Ui.CREAM, 0.6F);
            } else {
                Faction f = Faction.values()[d.myFaction];
                Ui.icon(g, Ui.I_EMBLEM + f.ordinal(), rx + 10, ly - 2, 14);
                Ui.small(g, font, "Квартал «" + f.ru + "»", rx + 27, ly, 0xFF000000 | f.color, 0.65F);
                Ui.small(g, font, "глава: " + (d.leaders[f.ordinal()].isEmpty() ? "нет" : d.leaders[f.ordinal()]) + (d.iAmLeader ? " (вы)" : ""), rx + 27, ly + 8, Ui.DIM, 0.55F);
                int y2 = top() + 60 + (d.iAmLeader ? 16 : 0);
                Ui.small(g, font, "Пропуска" + (d.passes.isEmpty() ? ": нет" : ":"), rx + 10, y2 - 9, Ui.GOLD, 0.58F);
                for (String[] p : d.passes) {
                    if (y2 > height - 80) break;
                    Ui.small(g, font, p[1] + " — " + (p[2].equals("-1") ? "навсегда" : p[2] + " мин"), rx + 12, y2 + 1, Ui.CREAM, 0.55F);
                    y2 += 11;
                }
                y2 += 3;
                Ui.small(g, font, d.iAmLeader ? "Выдать пропуск:" : "Голос за главу:", rx + 10, y2, Ui.GOLD, 0.58F);
                y2 += 11;
                if (minecraft.getConnection() != null)
                    for (var info : minecraft.getConnection().getOnlinePlayers()) {
                        if (y2 > height - 30) break;
                        if (minecraft.player != null && info.getProfile().getId().equals(minecraft.player.getUUID())) continue;
                        Ui.small(g, font, info.getProfile().getName(), rx + 12, y2 + 1, Ui.CREAM, 0.55F);
                        y2 += 11;
                    }
            }
        }
        super.render(g, mx, my, pt);
    }

    /** 100 мест полукругом: цвет фракции; на заседании — светлые «за», тёмные «против», серые — сомневаются. */
    void hemicycle(GuiGraphics g, Net.CouncilData d) {
        int cx = width / 2, cy = top() + 80;
        int[] perRow = {14, 17, 20, 23, 26};
        double sx = Math.max(0.9, Math.min(1.5, (width - 2 * colW() - 40) / 2.0 / 50.0));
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
        List<double[]> pos = new ArrayList<>();
        for (int r = 0; r < perRow.length; r++) {
            double rad = 22 + r * 7;
            for (int k = 0; k < perRow[r]; k++) {
                double a = Math.PI - Math.PI * (k + 0.5) / perRow[r];
                pos.add(new double[]{a, cx + Math.cos(a) * rad * sx, cy - Math.sin(a) * rad * 1.05});
            }
        }
        pos.sort((p, q) -> Double.compare(q[0], p[0]));
        for (int k = 0; k < Math.min(pos.size(), seats.size()); k++) {
            int[] s = seats.get(k);
            double[] p = pos.get(k);
            int c = s[0];
            if (s[1] == 0) c = dark(c);
            else if (s[1] == 2) c = 0x707070;
            int x = (int) p[1], y = (int) p[2];
            g.fill(x - 2, y - 2, x + 2, y + 2, 0xFF101010);
            g.fill(x - 1, y - 1, x + 2, y + 2, 0xFF000000 | c);
            if (s[1] == 1) g.fill(x, y, x + 1, y + 1, 0xFFFFFFFF);
        }
        Ui.icon(g, Ui.I_STEWARD, cx - 7, cy - 14, 14);
    }

    static int dark(int c) { return ((c >> 17 & 0x7F) << 16) | ((c >> 9 & 0x7F) << 8) | (c >> 1 & 0x7F); }

    @Override
    public boolean keyPressed(int key, int sc, int mods) {
        if (ClientSetup.COUNCIL_KEY.matches(key, sc)) { onClose(); return true; }
        return super.keyPressed(key, sc, mods);
    }
}
