package com.frostcity.client;

import com.frostcity.city.City;
import com.frostcity.city.Hex;
import com.frostcity.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Страницы планшета: задания дня, достижения, голосование, живая карта, рейтинги, рынок, чат, летопись. */
final class TabletPages {
    private TabletPages() {}

    static final int TEXT = 0xFFE6F2F0, DIM = 0xFF9CC8C4, MUTE = 0xFF6E9A96, ACC = 0xFF7FE6E0;

    static void btn(TabletScreen s, GuiGraphics g, Font f, int x, int y, int w, String t, boolean on, int id, int mx, int my) {
        boolean hov = mx >= x && mx < x + w && my >= y && my < y + 11;
        g.fill(x, y, x + w, y + 11, on ? (hov ? 0xFFC8903E : 0xFF4E5A66) : 0xFF2A3432);
        g.fill(x, y, x + w, y + 1, 0x50FFFFFF);
        Ui.small(g, f, t, x + w / 2F - f.width(t) * 0.33F, y + 2.5F, on ? 0xFFFFF4DC : MUTE, 0.66F);
        if (on) s.hot.add(new int[]{x, y, w, 11, id, 0});
    }

    // ------------------------------------------------------------------ задания дня
    static int daily(TabletScreen s, GuiGraphics g, Font f, int cx, int cy, int cw) {
        var d = Tablet.data;
        Ui.small(g, f, "ЗАДАНИЯ ДНЯ · обновятся завтра", cx, cy, ACC, 0.62F);
        int yy = cy + 10;
        if (d == null || d.daily.isEmpty()) return yy + 4;
        for (String row : d.daily) {
            String[] a = row.split("\\|");
            boolean done = a[4].equals("1");
            int have = Integer.parseInt(a[1]), need = Integer.parseInt(a[2]);
            g.fill(cx, yy, cx + cw, yy + 15, done ? 0x2A3A6A3A : 0x22000000);
            Ui.small(g, f, (done ? "✔ " : "") + a[0], cx + 4, yy + 2, done ? 0xFF9FE08F : TEXT, 0.6F);
            Ui.bar(g, cx + 4, yy + 10, cw - 70, 2, have / (float) need, done ? 0x6FCF6A : 0x36A0A0);
            String r = have + "/" + need + "  +" + a[3];
            Ui.small(g, f, r, cx + cw - f.width(r) * 0.6F - 16, yy + 6, DIM, 0.6F);
            Ui.icon(g, Ui.I_STAMP, cx + cw - 13, yy + 3, 9);
            yy += 17;
        }
        return yy + 6;
    }

    // ------------------------------------------------------------------ контракты фракций
    static int contracts(TabletScreen s, GuiGraphics g, Font f, int cx, int cy, int cw) {
        var d = Tablet.data;
        if (d == null || d.contracts.isEmpty()) return cy;
        var mc = Minecraft.getInstance();
        int mx = (int) (mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth());
        int my = (int) (mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight());
        Ui.small(g, f, "КОНТРАКТЫ ФРАКЦИЙ · на неделю, один за раз", cx, cy, ACC, 0.62F);
        int yy = cy + 10, i = 0;
        for (String row : d.contracts) {
            String[] a = row.split("\\|");
            int fac = Integer.parseInt(a[0]), need = Integer.parseInt(a[2]), prog = Integer.parseInt(a[4]);
            boolean doneOne = a[5].equals("1");
            g.fill(cx, yy, cx + cw, yy + 15, prog >= 0 ? 0x3036A0A0 : 0x22000000);
            Ui.icon(g, Ui.I_EMBLEM + fac, cx + 2, yy + 2, 10);
            Ui.small(g, f, a[1], cx + 15, yy + 2, TEXT, 0.58F);
            if (prog >= 0) { Ui.bar(g, cx + 15, yy + 10, cw - 90, 2, prog / (float) need, 0x36A0A0); Ui.small(g, f, prog + "/" + need, cx + cw - 72, yy + 7, DIM, 0.55F); }
            else btn(s, g, f, cx + cw - 72, yy + 2, 40, doneOne ? "сделано" : "Взять", !doneOne, 4000 + i, mx, my);
            Ui.icon(g, Ui.I_STAMP, cx + cw - 28, yy + 3, 9);
            Ui.small(g, f, "+" + a[3], cx + cw - 18, yy + 4, Ui.GOLD, 0.55F);
            yy += 17;
            i++;
        }
        return yy + 6;
    }

    // ------------------------------------------------------------------ профессия, банк, квартира
    static final String[] JOBS = {"—", "Шахтёр", "Кочегар", "Лекарь", "Инженер", "Охотник", "Следопыт"};
    static final String[] JOB_ID = {"none", "miner", "stoker", "medic", "engineer", "hunter", "scout"};
    static final String[] PERK = {"", "копает на 25% быстрее", "топка +25%", "лечит вдвое и других", "чинит без железа", "вдвое шкур", "не слепнет, теплее в Пустоши"};

    static void work(TabletScreen s, GuiGraphics g, Font f, int cx, int cy, int w) {
        var d = Tablet.data;
        if (d == null) return;
        var mc = Minecraft.getInstance();
        int mx = (int) (mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth());
        int my = (int) (mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight());
        Ui.small(g, f, "ПРОФЕССИЯ: " + JOBS[Math.min(d.job, JOBS.length - 1)].toUpperCase() + (d.job > 0 ? " · " + PERK[d.job] : ""), cx, cy, Ui.GOLD, 0.56F);
        int bx = cx, by = cy + 9;
        for (int i = 1; i < JOBS.length; i++) {
            int bw = (int) (f.width(JOBS[i]) * 0.55F) + 6;
            if (bx + bw > cx + w) { bx = cx; by += 12; }
            boolean on = d.job == i;
            g.fill(bx, by, bx + bw, by + 10, on ? 0x6036A0A0 : 0x22000000);
            Ui.small(g, f, JOBS[i], bx + 3, by + 2.5F, on ? 0xFFE6FFFC : DIM, 0.55F);
            s.hot.add(new int[]{bx, by, bw, 10, 5000 + i, 0});
            bx += bw + 3;
        }
        by += 14;
        Ui.small(g, f, "Банк: " + d.bank + " тал. (+3%/нед)", cx, by, TEXT, 0.56F);
        btn(s, g, f, cx + w - 40, by - 2, 40, "Счёт", true, 6000, mx, my);
        by += 11;
        Ui.small(g, f, d.flatUntil >= 0 ? "Квартира: оплачена до недели " + d.flatUntil : "Квартиры нет — ключница в жилом районе", cx, by, d.flatUntil >= 0 ? TEXT : MUTE, 0.56F);
        by += 9;
        Ui.small(g, f, "Налог города: " + d.tax + "% со склада и рынка", cx, by, MUTE, 0.52F);
    }

    // ------------------------------------------------------------------ достижения
    static void achievements(TabletScreen s, GuiGraphics g, Font f, int x, int y, int w) {
        var d = Tablet.data;
        if (d == null) return;
        long got = d.ach.stream().filter(a -> a.endsWith("|1")).count();
        Ui.small(g, f, "ДОСТИЖЕНИЯ " + got + "/" + d.ach.size(), x, y, Ui.GOLD, 0.6F);
        int cols = Math.max(1, w / 62), i = 0;
        for (String row : d.ach) {
            String[] a = row.split("\\|");
            boolean on = a[2].equals("1");
            int bx = x + (i % cols) * 62, by = y + 10 + (i / cols) * 19;
            g.fill(bx, by, bx + 60, by + 17, on ? 0x40B8893A : 0x18000000);
            g.fill(bx, by, bx + 2, by + 17, on ? 0xFFF2C46B : 0xFF3A4442);
            Ui.small(g, f, a[0], bx + 4, by + 2, on ? 0xFFFFE8B0 : MUTE, 0.52F);
            String t = f.plainSubstrByWidth(a[1], (int) (54 / 0.42F));
            Ui.small(g, f, t, bx + 4, by + 10, on ? DIM : 0xFF4E6A66, 0.42F);
            i++;
        }
    }

    // ------------------------------------------------------------------ голосование в Совете
    static void vote(TabletScreen s, GuiGraphics g, Font f, int cx, int y, int cw) {
        var d = Tablet.data;
        if (d == null || d.law.isEmpty()) return;
        var mc = Minecraft.getInstance();
        int mx = (int) (mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth());
        int my = (int) (mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight());
        g.fill(cx, y, cx + cw, y + 26, 0x3036A0A0);
        Ui.small(g, f, "СОВЕТ ГОЛОСУЕТ: «" + d.law + "» · ещё " + CityHud.time(d.lawLeft), cx + 4, y + 3, Ui.GOLD, 0.6F);
        String mine = d.myVote < 0 ? "ты ещё не голосовал" : d.myVote == 1 ? "твой голос: ЗА" : "твой голос: ПРОТИВ";
        Ui.small(g, f, mine, cx + 4, y + 15, DIM, 0.55F);
        btn(s, g, f, cx + cw - 104, y + 12, 48, "За", true, 1001, mx, my);
        btn(s, g, f, cx + cw - 52, y + 12, 48, "Против", true, 1002, mx, my);
    }

    // ------------------------------------------------------------------ живая карта
    static void map(TabletScreen s, GuiGraphics g, Font f, int cx, int cy, int cw, int ch, int mx, int my) {
        var m = ClientState.map;
        var d = Tablet.data;
        if (m == null || d == null) { Ui.small(g, f, "Связь с картографом…", cx + 4, cy + 4, DIM, 0.65F); return; }
        double maxR = 40;
        for (var t : m.tiles) maxR = Math.max(maxR, Math.hypot(Hex.cx(t.q, t.r), Hex.cz(t.q, t.r)) + 20);
        float k = (float) (Math.min(cw, ch - 12) / 2.0 / maxR);
        int ox = cx + cw / 2, oy = cy + (ch - 12) / 2 + 2;
        long time = Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime();
        for (var t : m.tiles) {
            int tx = Hex.cx(t.q, t.r), tz = Hex.cz(t.q, t.r);
            int fill = MapScreen.heatLayer ? MapScreen.heatColor(t) : MapScreen.fillColor(t, time);
            g.pose().pushPose();
            g.pose().translate(ox + tx * k, oy + tz * k, 0);
            g.pose().scale(k, k, 1);
            for (int z = Hex.ZMIN; z <= Hex.ZMAX; z++) {
                int[] row = Hex.ROWS[z - Hex.ZMIN];
                if (row[0] > row[1]) continue;
                g.fill(row[0], z, row[1] + 1, z + 1, 0xFF1A2E4A);
                if (row[2] <= row[3]) g.fill(row[2], z, row[3] + 1, z + 1, fill);
            }
            g.pose().popPose();
        }
        // игроки
        var me = Minecraft.getInstance().player;
        for (String row : d.players) {
            String[] a = row.split("\\|");
            int px = Integer.parseInt(a[1]) - d.cityX, pz = Integer.parseInt(a[2]) - d.cityZ;
            float sx = ox + px * k, sz = oy + pz * k;
            boolean self = me != null && a[0].equals(me.getGameProfile().getName());
            sx = Math.max(cx + 2, Math.min(cx + cw - 3, sx));
            sz = Math.max(cy + 2, Math.min(cy + ch - 14, sz));
            g.fill((int) sx - 2, (int) sz - 2, (int) sx + 2, (int) sz + 2, 0xFF101010);
            g.fill((int) sx - 1, (int) sz - 1, (int) sx + 1, (int) sz + 1, self ? 0xFFFFE060 : 0xFF7FE6E0);
            if (Math.abs(mx - sx) < 8 && Math.abs(my - sz) < 8 || self) Ui.small(g, f, a[0], sx + 3, sz - 3, self ? 0xFFFFE060 : TEXT, 0.5F);
        }
        Ui.small(g, f, "N ↑", cx + 2, cy + 2, DIM, 0.6F);
        Ui.small(g, f, "Игроки онлайн: " + d.players.size() + " · слой: " + (MapScreen.heatLayer ? "тепло" : "районы") + " (переключить)", cx, cy + ch - 9, MUTE, 0.55F);
        s.hot.add(new int[]{cx, cy + ch - 10, cw, 10, 1010, 0});
    }

    // ------------------------------------------------------------------ рейтинги
    static void boards(TabletScreen s, GuiGraphics g, Font f, int cx, int cy, int cw, int ch) {
        var d = Tablet.data;
        if (d == null) return;
        Map<String, List<String[]>> by = new LinkedHashMap<>();
        for (String row : d.boards) { String[] a = row.split("\\|"); by.computeIfAbsent(a[0], k -> new ArrayList<>()).add(a); }
        by.put("Заслуги", new ArrayList<>());
        for (String t : d.top) { String[] a = t.split("\\|"); by.get("Заслуги").add(new String[]{"Заслуги", a[0], a.length > 1 ? a[1] : ""}); }
        int col = (cw - 8) / 2, i = 0;
        String me = Minecraft.getInstance().player == null ? "" : Minecraft.getInstance().player.getGameProfile().getName();
        for (var e : by.entrySet()) {
            int bx = cx + (i % 2) * (col + 8), byy = cy + (i / 2) * 66 - (int) s.scroll;
            g.fill(bx, byy, bx + col, byy + 62, 0x22000000);
            Ui.small(g, f, e.getKey().toUpperCase(), bx + 4, byy + 3, Ui.GOLD, 0.58F);
            int r = 0;
            for (String[] a : e.getValue()) {
                int yy = byy + 13 + r * 9;
                boolean self = a[1].equals(me);
                Ui.small(g, f, (r + 1) + ". " + a[1], bx + 4, yy, r == 0 ? 0xFFFFE08A : self ? ACC : TEXT, 0.58F);
                Ui.small(g, f, a[2], bx + col - 4 - f.width(a[2]) * 0.58F, yy, DIM, 0.58F);
                r++;
            }
            if (r == 0) Ui.small(g, f, "пока никого", bx + 4, byy + 13, MUTE, 0.55F);
            i++;
        }
        s.maxScroll = Math.max(0, ((by.size() + 1) / 2) * 66 - ch);
    }

    // ------------------------------------------------------------------ рынок
    static void market(TabletScreen s, GuiGraphics g, Font f, int cx, int cy, int cw, int ch, int mx, int my) {
        var d = Tablet.data;
        Ui.small(g, f, "РЫНОК ТЕПЛОТАЛОНОВ · игроки продают друг другу", cx, cy, ACC, 0.62F);
        if (d == null) return;
        int yy = cy + 12 - (int) s.scroll;
        if (d.offerId.isEmpty()) Ui.small(g, f, "Лотов нет. Возьми предмет в руку, впиши цену внизу и нажми «Выставить».", cx, yy + 4, MUTE, 0.58F);
        for (int i = 0; i < d.offerId.size(); i++) {
            if (yy > cy + ch - 30) break;
            var it = d.offerItem.get(i);
            g.fill(cx, yy, cx + cw, yy + 20, 0x22000000);
            g.renderItem(it, cx + 2, yy + 2);
            g.renderItemDecorations(f, it, cx + 2, yy + 2);
            Ui.small(g, f, it.getHoverName().getString(), cx + 22, yy + 3, TEXT, 0.62F);
            Ui.small(g, f, "продаёт " + d.offerSeller.get(i), cx + 22, yy + 11, MUTE, 0.52F);
            String p = String.valueOf(d.offerPrice.get(i));
            Ui.icon(g, Ui.I_STAMP, cx + cw - 84, yy + 5, 10);
            Ui.small(g, f, p, cx + cw - 72, yy + 6, Ui.GOLD, 0.7F);
            boolean mine = d.offerMine.get(i);
            btn(s, g, f, cx + cw - 46, yy + 5, 44, mine ? "Снять" : "Купить", true, 2000 + d.offerId.get(i), mx, my);
            yy += 22;
        }
        int by = s.sy + s.sh - 18;
        Ui.small(g, f, "В руке → цена:", cx, by + 3, DIM, 0.6F);
        btn(s, g, f, cx + 196, by + 1, 60, "Выставить", true, 1020, mx, my);
    }

    // ------------------------------------------------------------------ чат
    static void chat(TabletScreen s, GuiGraphics g, Font f, int cx, int cy, int cw, int ch, int mx, int my) {
        var d = Tablet.data;
        var me = Minecraft.getInstance().player;
        String self = me == null ? "" : me.getGameProfile().getName();
        Ui.small(g, f, "КОМУ:", cx, cy + 1, DIM, 0.6F);
        int bx = cx + 26;
        if (d != null) for (String row : d.players) {
            String n = row.split("\\|")[0];
            if (n.equals(self)) continue;
            int w = (int) (f.width(n) * 0.62F) + 8;
            if (bx + w > cx + cw) break;
            boolean on = n.equals(TabletScreen.chatTo);
            g.fill(bx, cy, bx + w, cy + 10, on ? 0x6036A0A0 : 0x22000000);
            Ui.small(g, f, n, bx + 4, cy + 2, on ? 0xFFE6FFFC : DIM, 0.62F);
            s.hot.add(new int[]{bx, cy, w, 10, 3000 + d.players.indexOf(row), 0});
            bx += w + 3;
        }
        List<com.frostcity.city.Notes.Note> msgs = new ArrayList<>();
        for (var n : Tablet.NOTES) if (n.text().startsWith("✉")) msgs.add(n);
        int yy = cy + ch - 24;
        for (int i = msgs.size() - 1; i >= 0 && yy > cy + 14; i--) {
            var n = msgs.get(i);
            boolean out = n.text().startsWith("✉ →");
            var lines = f.split(net.minecraft.network.chat.Component.literal(n.text().substring(2)), (int) ((cw - 40) / 0.62F));
            int h = lines.size() * 7 + 5;
            yy -= h + 2;
            int x0 = out ? cx + 36 : cx, w = cw - 36;
            g.fill(x0, yy, x0 + w, yy + h, out ? 0x3036A0A0 : 0x22000000);
            for (int l = 0; l < lines.size(); l++) {
                g.pose().pushPose();
                g.pose().translate(x0 + 4, yy + 3 + l * 7, 0);
                g.pose().scale(0.62F, 0.62F, 1);
                g.drawString(f, lines.get(l), 0, 0, out ? 0xFFCFF4F0 : TEXT, false);
                g.pose().popPose();
            }
        }
        if (msgs.isEmpty()) Ui.small(g, f, "Личных сообщений пока нет. Выбери игрока сверху и напиши внизу.", cx, cy + 20, MUTE, 0.58F);
        btn(s, g, f, s.sx + s.sw - 52, s.sy + s.sh - 18, 46, "Отправить", !TabletScreen.chatTo.isEmpty(), 1030, mx, my);
    }

    static void sendChat(TabletScreen s) {
        String t = s.chatBox.getValue().trim();
        if (t.isEmpty() || TabletScreen.chatTo.isEmpty()) return;
        Minecraft.getInstance().player.connection.sendCommand("city msg " + TabletScreen.chatTo + " " + t);
        s.chatBox.setValue("");
    }

    // ------------------------------------------------------------------ летопись
    static void journal(TabletScreen s, GuiGraphics g, Font f, int cx, int cy, int cw, int ch) {
        var d = Tablet.data;
        if (d == null) { Ui.small(g, f, "ЛЕТОПИСЬ СЕЗОНА", cx, cy, ACC, 0.62F); return; }
        int yy = cy - (int) s.scroll, last = -1;
        // газета «Вести Предела» — последний номер
        boolean first = true;
        for (String row : d.civic) {
            if (!row.startsWith("G|")) continue;
            String t = row.substring(2);
            if (first) {
                first = false;
                g.fill(cx, yy, cx + cw - 4, yy + 1, 0x80F5A842);
                Ui.small(g, f, "ВЕСТИ ПРЕДЕЛА · №" + t, cx, yy + 4, Ui.GOLD, 0.66F);
                yy += 15;
                continue;
            }
            boolean head = !t.startsWith("•") && !t.startsWith("Жителей") && !t.startsWith("Слово") && !t.startsWith("Требуют") && !t.startsWith("Слухи") && !t.startsWith("Приказ");
            yy = s.wrap(g, f, t, cx + 2, yy, cw - 6, head ? Ui.CREAM : TEXT) + (head ? 3 : 1);
        }
        if (!first) yy += 4;
        // требования фракций
        boolean anyD = false;
        for (String row : d.civic) {
            if (!row.startsWith("D|")) continue;
            String[] p = row.split("\\|", -1);
            if (!anyD) { anyD = true; Ui.small(g, f, "ТРЕБОВАНИЯ ФРАКЦИЙ", cx, yy, ACC, 0.6F); yy += 10; }
            var fc = com.frostcity.city.Faction.values()[Integer.parseInt(p[1])];
            boolean ok = "1".equals(p[4]);
            g.fill(cx, yy + 1, cx + 3, yy + 7, 0xFF000000 | fc.color);
            yy = s.wrap(g, f, fc.ru + ": " + p[2] + " · до " + p[3] + "-й нед." + (ok ? " ✔ выполнено" : ""), cx + 6, yy, cw - 10, ok ? 0xFF8FD08F : TEXT) + 2;
        }
        if (anyD) yy += 3;
        // моя репутация
        boolean anyR = false;
        int rx = cx;
        for (String row : d.civic) {
            if (!row.startsWith("R|")) continue;
            String[] p = row.split("\\|", -1);
            if (!anyR) { anyR = true; Ui.small(g, f, "МОЯ РЕПУТАЦИЯ У ФРАКЦИЙ", cx, yy, ACC, 0.6F); yy += 10; }
            var fc = com.frostcity.city.Faction.values()[Integer.parseInt(p[1])];
            int v = Integer.parseInt(p[2]);
            String t = fc.ru + " " + (v > 0 ? "+" : "") + v;
            int w = (int) (f.width(t) * 0.58F) + 10;
            if (rx + w > cx + cw - 4) { rx = cx; yy += 9; }
            g.fill(rx, yy + 1, rx + 3, yy + 6, 0xFF000000 | fc.color);
            Ui.small(g, f, t, rx + 5, yy, v > 10 ? 0xFF8FD08F : v < -10 ? 0xFFE08070 : TEXT, 0.58F);
            rx += w;
        }
        if (anyR) yy += 13;
        for (String row : d.civic) {
            if (row.startsWith("J|")) { String[] p = row.split("\\|", -1); Ui.small(g, f, "Вы в камере ещё " + (Long.parseLong(p[1]) / 60 + 1) + " мин" + (p[2].isEmpty() ? "" : " — " + p[2]), cx, yy, Ui.RED, 0.62F); yy += 11; }
            if (row.startsWith("C|")) { Ui.small(g, f, "Власть Капитана стражи — до " + row.substring(2) + "-й недели", cx, yy, 0xFF8FC8E0, 0.6F); yy += 11; }
        }
        Ui.small(g, f, "ЛЕТОПИСЬ СЕЗОНА · главное, что случилось с городом", cx, yy, ACC, 0.62F);
        yy += 12;
        for (String row : d.journal) {
            int i = row.indexOf('|');
            int w = Integer.parseInt(row.substring(0, i));
            if (w != last) { last = w; yy += 2; Ui.small(g, f, "НЕДЕЛЯ " + w, cx, yy, Ui.GOLD, 0.58F); yy += 9; }
            yy = s.wrap(g, f, "• " + row.substring(i + 1), cx + 4, yy, cw - 6, TEXT) + 1;
        }
        if (d.journal.isEmpty()) Ui.small(g, f, "Сезон ещё не начался — летопись пуста.", cx, yy + 4, MUTE, 0.6F);
        s.maxScroll = Math.max(0, yy + (int) s.scroll - cy - ch);
    }

    // ------------------------------------------------------------------ нажатия
    static void click(TabletScreen s, int id) {
        var mc = Minecraft.getInstance();
        var d = Tablet.data;
        if (id == 1001 || id == 1002) Net.CH.sendToServer(new Net.CouncilAct(Net.C_VOTE, id == 1001 ? 1 : 0, 0, ""));
        else if (id == 1010) MapScreen.heatLayer = !MapScreen.heatLayer;
        else if (id == 1020) {
            String v = s.priceBox.getValue();
            if (!v.isEmpty()) mc.player.connection.sendCommand("city market sell " + Integer.parseInt(v));
        } else if (id == 1030) sendChat(s);
        else if (id >= 2000 && id < 3000) mc.player.connection.sendCommand("city market buy " + (id - 2000));
        else if (id >= 3000 && id < 4000 && d != null && id - 3000 < d.players.size()) TabletScreen.chatTo = d.players.get(id - 3000).split("\\|")[0];
        else if (id >= 4000 && id < 5000) mc.player.connection.sendCommand("city contract take " + (id - 4000));
        else if (id >= 5000 && id < 6000) mc.player.connection.sendCommand("city job " + JOB_ID[id - 5000]);
        else if (id == 6000) mc.player.connection.sendCommand("city bank");
        Net.CH.sendToServer(new Net.TabReq());
    }
}
