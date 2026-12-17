package com.frostcity.film;

import com.frostcity.city.Builder;
import com.frostcity.city.City;
import com.frostcity.city.DType;
import com.frostcity.city.Dep;
import com.frostcity.city.Hex;
import com.frostcity.client.ClientState;
import com.frostcity.client.MapScreen;
import com.frostcity.net.Net;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import static com.frostcity.film.Film.Api.*;

/** Сценарии автосъёмки. pack1 — основание города, ледолом, стройка районов, холод, склад, неделя. */
final class Scenes {
    private Scenes() {}

    static void build(String m) {
        switch (m) {
            case "pack2" -> pack34();
            case "pack5" -> pack5();
            case "pack6" -> pack6();
            case "pack7" -> pack7();
            case "pack8" -> pack8();
            case "pack9" -> pack9();
            case "pack10" -> pack10();
            default -> pack1();
        }
    }

    // ------------------------------------------------------------------ помощники
    static City city() { return onServer(() -> City.get(sp().server)); }

    static BlockPos C = BlockPos.ZERO;

    static Vec3 tileC(int q, int r, double up) { return v(C.getX() + Hex.cx(q, r) + 0.5, C.getY() + up, C.getZ() + Hex.cz(q, r) + 0.5); }

    static int[] T_HOUSE = {-1, 2}, T_DEP = {0, -2}, T_FREE = {-1, 1};

    /** Найти ледяную клетку рядом с расчищенной: с залежью или без. */
    static int[] pickIce(City c, boolean deposit) {
        for (City.Tile t : c.tiles.values()) {
            if (t.state != City.TState.ICE || (t.dep != Dep.NONE) != deposit) continue;
            if (deposit && t.dep != Dep.COAL && t.dep != Dep.MATERIALS && t.dep != Dep.PREFABS) continue;
            for (int[] n : Hex.NEIGH) {
                City.Tile o = c.tile(t.q + n[0], t.r + n[1]);
                if (o != null && o.state != City.TState.ICE && Hex.dist(t.q, t.r) == 2) return new int[]{t.q, t.r};
            }
        }
        return null;
    }

    static City.TState state(int[] qr) {
        return onServer(() -> { City.Tile t = City.get(sp().server).tile(qr[0], qr[1]); return t == null ? City.TState.ICE : t.state; });
    }

    static void order(String what, Runnable r) { run(what, () -> onServer(() -> { r.run(); return true; })); }

    static void rcmd(java.util.function.Supplier<String> c) { run("rcmd", () -> mc().player.connection.sendCommand(c.get())); }

    /** Телепорт в точку, известную только во время съёмки. */
    static void tpR(java.util.function.Supplier<Vec3> at, float yaw, float pitch) {
        run("tpR", () -> {
            Vec3 p = at.get();
            mark("HIDE_START");
            mc().player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.2f %.2f %.2f %.1f %.1f", p.x, p.y, p.z, yaw, pitch));
        });
        pause(3);
        run("unhide", () -> mark("HIDE_END"));
    }

    static void useOn(java.util.function.Supplier<BlockPos> at) {
        run("use", () -> {
            BlockPos b = at.get();
            var hit = new net.minecraft.world.phys.BlockHitResult(v(b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.99), net.minecraft.core.Direction.SOUTH, b, false);
            mc().gameMode.useItemOn(mc().player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        });
    }

    static com.frostcity.city.Society soc() { return City.get(sp().server).soc; }

    // ================================================================== пакет 1 + 2
    static void pack1() {
        mode("creative");
        tough();
        cmd("time set 5000", "weather clear", "city budget 40000", "city weeklength 1440", "city coldrate 10", "city sessionminutes 1.5");
        pause(1);
        run("found", () -> mc().player.connection.sendCommand("city found 3"));
        until("prep", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).founded && !Builder.busy())), 120);
        run("center", () -> {
            City c = city();
            if (c != null) {
                C = c.center;
                int[] a = pickIce(c, false), b = pickIce(c, true);
                if (a != null) T_HOUSE = a;
                if (b != null) T_DEP = b;
                mark("CENTER " + C + " house " + T_HOUSE[0] + ":" + T_HOUSE[1] + " dep " + T_DEP[0] + ":" + T_DEP[1]);
            }
        });
        pause(4);
        run("main", () -> { slow(); mark("MAIN_START|" + Film.SLOW); });

        // 1. Пролог — облёт всего города
        cap("Пролог", "Город Стужи", "Вечная зима. Посреди векового льда горит генератор — последнее тепло. Вокруг него — город на гексах.");
        orbit(() -> tileC(0, 0, 0), 105, 70, 200, 290, 16);
        cap("Генератор", "Сердце города", "Угольная башня: четыре пандуса подачи угля, огненный барабан, тепломагистрали к районам.");
        orbit(() -> tileC(0, 0, 16), 62, 34, 20, 130, 14);
        cap("Стартовый город", "Первое кольцо", "Три жилых квартала, теплицы, угольная шахта и одна расчищенная клетка. Дальше — лёд и залежи под ним.");
        move(() -> tileC(1, -1, 55).add(40, 0, 30), () -> tileC(-1, 1, 45).add(-20, 0, 30), () -> tileC(0, 0, 6), 14);

        // 2. Над крышами жилого квартала
        cap("Жилой район", "Доходные дома", "Кирпич, тёплый свет окон, дым из труб, переходы между домами. Клетка — 30×34 метра, у каждой своя мостовая.");
        move(() -> tileC(1, 0, 30).add(-28, 0, -22), () -> tileC(1, 0, 26).add(22, 0, 18), () -> tileC(1, 0, 8), 12);
        cap("Пищевой район", "Теплицы", "Арочные теплицы на медных рёбрах, грядки, котельная с трубой.");
        orbit(() -> tileC(Hex.NEIGH[2][0], Hex.NEIGH[2][1], 4), 34, 22, 0, 80, 10);

        // 3. Карта
        cap("Карта", "Стол распорядителя", "Карта города (клавиша M): лёд, залежи, районы, стройки. Приказы отдаёт распорядитель — его выбирают игроки.");
        run("map", ClientState::openMap);
        pause(3);
        run("sel", () -> { if (mc().screen instanceof MapScreen s) s.select(T_HOUSE[0], T_HOUSE[1]); });
        pause(4);
        run("sel2", () -> { if (mc().screen instanceof MapScreen s) s.select(T_DEP[0], T_DEP[1]); });
        pause(4);
        cmd("city speed 400");
        order("break", () -> {
            City c = City.get(sp().server);
            c.frostbreak(sp(), c.tile(T_HOUSE[0], T_HOUSE[1]));
            c.frostbreak(sp(), c.tile(T_DEP[0], T_DEP[1]));
        });
        pause(4);
        closeScreen();

        // 4. Ледолом
        cap("Ледолом", "Вековой лёд отступает", "Бригады снимают панцирь от города наружу. Ледолом стоит теплоталонов и префабов и занимает рабочие руки.");
        add("watch break", () -> pose(tileC(T_HOUSE[0], T_HOUSE[1], 34).add(26, 0, 26), tileC(T_HOUSE[0], T_HOUSE[1], 0)),
                t -> state(T_HOUSE) == City.TState.CLEAR && state(T_DEP) == City.TState.CLEAR, 90);
        pause(2);
        cap("Ледолом", "Открыта залежь", "Под льдом нашли залежь — на неё ставят добывающий район.");
        move(() -> tileC(T_DEP[0], T_DEP[1], 30).add(24, 0, 20), () -> tileC(T_DEP[0], T_DEP[1], 22).add(-20, 0, 24), () -> tileC(T_DEP[0], T_DEP[1], 0), 8);

        // 5. Стройка районов
        order("build", () -> {
            City c = City.get(sp().server);
            c.build(sp(), c.tile(T_HOUSE[0], T_HOUSE[1]), DType.HOUSING);
            c.build(sp(), c.tile(T_DEP[0], T_DEP[1]), DType.EXTRACTION);
            c.build(sp(), c.tile(T_FREE[0], T_FREE[1]), DType.INDUSTRIAL);
        });
        cap("Стройка", "Районы растут на глазах", "Новый жилой квартал, добыча на залежи и завод. Постройка поднимается снизу вверх; клетка рядом с таким же районом — расширение за полцены.");
        add("watch build", () -> pose(tileC(T_HOUSE[0], T_HOUSE[1], 34).add(36, 0, 24), tileC(T_HOUSE[0], T_HOUSE[1], 6)),
                t -> state(T_HOUSE) == City.TState.BUILT, 120);
        cap("Стройка", "Завод", "Промышленный район делает товары или префабы — переключается на карте.");
        add("watch build2", () -> pose(tileC(T_FREE[0], T_FREE[1], 30).add(32, 0, 28), tileC(T_FREE[0], T_FREE[1], 6)),
                t -> state(T_FREE) == City.TState.BUILT && state(T_DEP) == City.TState.BUILT, 120);
        cap("Стройка", "Добывающий район", "Шахта, нефтяные вышки, лесопилка или разбор руин — смотря что под льдом.");
        orbit(() -> tileC(T_DEP[0], T_DEP[1], 6), 40, 26, 0, 90, 10);
        cmd("city speed 1");

        // 6. Холод
        cap("Холод", "Мороз убивает", "На льду за пределами районов тело быстро остывает: иней на экране, замедление, урон. Греют огонь, дома, генератор и одежда.");
        free();
        mode("survival");
        tpR(() -> tileC(3, 0, 12).add(0, 0, 0), 90, 10);
        add("freeze", () -> {}, t -> {
            var h = ClientState.hud;
            if (h != null && t % 20 == 0) sub("Тело остывает: " + Math.round(h.body) + "%, ощущается " + Math.round(h.feel) + "°.");
            return h != null && h.body < 5 || t > 20 * 50;
        }, 55);
        pause(3);
        tpR(() -> tileC(0, 0, 1).add(5, 0, 17), 180, -25);
        cap("Холод", "У генератора тепло", "Рядом с генератором и в отапливаемых районах тело согревается.");
        add("warm", () -> {}, t -> {
            var h = ClientState.hud;
            if (h != null && t % 20 == 0) sub("Тело согревается: " + Math.round(h.body) + "%, ощущается " + Math.round(h.feel) + "°.");
            return h != null && h.body > 90 || t > 20 * 30;
        }, 35);

        // 7. Склад
        cap("Склад", "Работа для игроков", "Игроки сдают на городской склад уголь, лес, металл, еду — это идёт в общий запас, а за работу платят теплоталонами.");
        mode("creative");
        rcmd(() -> "setblock " + (C.getX() + 3) + " " + (C.getY() + 1) + " " + (C.getZ() + 15) + " frostcity:city_depot");
        rcmd(() -> "setblock " + (C.getX() + 6) + " " + (C.getY() + 1) + " " + (C.getZ() + 15) + " frostcity:steward_desk");
        hold("minecraft:coal 64");
        run("pose depot", () -> pose(v(C.getX() + 4.5, C.getY() + 1, C.getZ() + 18.5), v(C.getX() + 4.5, C.getY() + 1.5, C.getZ() + 15.5)));
        pause(2);
        useOn(() -> new BlockPos(C.getX() + 3, C.getY() + 1, C.getZ() + 15));
        pause(5);
        hold("minecraft:oak_log 64");
        useOn(() -> new BlockPos(C.getX() + 3, C.getY() + 1, C.getZ() + 15));
        pause(5);

        pack2();

        // Ночь
        cmd("time set 13200", "weather rain");
        cap("Ночь", "Метель над городом", "Ночью город светится окнами и огнём генератора. Впереди — древо идей, хабы, экспедиции в Пустошь и Белая мгла.");
        orbit(() -> tileC(0, 0, 0), 80, 48, 0, 100, 18);
        orbit(() -> tileC(0, 0, 20), 58, 24, 100, 200, 14);
        run("end", () -> mark("END_SCRIPT"));
    }

    // ================================================================== пакет 2: общество
    static void pack2() {
        run("pose hall", () -> pose(tileC(0, 0, 40).add(50, 0, 50), tileC(0, 0, 10)));
        cap("Совет", "Фракции города", "Восемь фракций по трём осям: Прогресс—Традиция, Равенство—Заслуги, Разум—Приспособление. Игроки вступают во фракции (клавиша K).");
        order("join", () -> { City c = City.get(sp().server); c.soc.join(c, sp(), com.frostcity.city.Faction.ENGINEERS); });
        run("council", ClientState::openCouncil);
        pause(8);
        cap("Совет", "Закон на голосовании", "Распорядитель вносит закон. Делегаты голосуют по убеждениям и доверию, сомневающихся ведут голоса игроков фракции.");
        order("propose", () -> { City c = City.get(sp().server); c.soc.propose(c, sp(), com.frostcity.city.Law.OVERTIME, null); });
        pause(3);
        order("vote", () -> { City c = City.get(sp().server); c.soc.vote(c, sp(), true); });
        pause(4);
        cap("Совет", "Переговоры", "Распорядитель может заплатить фракции теплоталонами или пообещать угодный ей закон. Не сдержишь обещание — доверие рухнет.");
        order("bribe", () -> {
            City c = City.get(sp().server);
            for (var f : com.frostcity.city.Faction.values()) if (c.soc.active.get(f) && c.soc.session != null && c.soc.session.fit(f) < 0) { c.soc.negotiate(c, sp(), f, 1); break; }
        });
        until("session", () -> Boolean.TRUE.equals(onServer(() -> soc().session == null)), 60);
        pause(5);
        cap("Совет", "Фракции вносят свои законы", "Раз в неделю самая недовольная фракция сама выносит закон на голосование.");
        cmd("city nextweek");
        pause(4);
        order("voteNo", () -> { City c = City.get(sp().server); if (c.soc.session != null) c.soc.vote(c, sp(), false); });
        until("session2", () -> Boolean.TRUE.equals(onServer(() -> soc().session == null)), 60);
        pause(4);
        cap("Выборы", "Распорядителя выбирают игроки", "Выборы — раз в 14 дней или когда Совет выражает недоверие. Выдвинуться — /city run, голосовать — в зале Совета.");
        order("run", () -> { City c = City.get(sp().server); c.soc.run(c, sp()); c.soc.startElection(c, "показ."); c.soc.elect(c, sp(), sp().getUUID()); });
        until("election", () -> Boolean.TRUE.equals(onServer(() -> !soc().election)), 90);
        pause(4);
        closeScreen();
    }

    // ================================================================== пакеты 3–4: идеи, хабы, Пустошь, бури, главы
    static int[] T_A = {-1, 2}, T_B = {0, -2};
    static int SITE = 2;

    static City.TState st(int[] t) { return state(t); }

    static void pack34() {
        mode("creative");
        tough();
        cmd("time set 6000", "weather clear", "city budget 40000", "city coldrate 1", "city sessionminutes 0.5");
        pause(1);
        run("found", () -> mc().player.connection.sendCommand("city found 3"));
        until("prep", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).founded && !Builder.busy())), 120);
        cmd("city give heatstamps 3000", "city give prefabs 4000", "city give fuel 30000", "city give food 20000", "city give materials 8000");
        run("center", () -> {
            City c = city();
            if (c == null) return;
            C = c.center;
            int[] a = pickIce(c, false);
            if (a != null) T_A = a;
            for (City.Tile t : c.tiles.values()) {
                if (t.state != City.TState.ICE || t.dep != Dep.NONE || (t.q == T_A[0] && t.r == T_A[1])) continue;
                boolean near = false;
                for (int[] n : Hex.NEIGH) { City.Tile o = c.tile(t.q + n[0], t.r + n[1]); if (o != null && o.state != City.TState.ICE) near = true; }
                if (near) { T_B = new int[]{t.q, t.r}; break; }
            }
            for (var site : c.wastes.sites) if (site.known && site.kind.yield != null) { SITE = site.id; break; }
            mark("P34 A " + T_A[0] + ":" + T_A[1] + " B " + T_B[0] + ":" + T_B[1] + " site " + SITE);
        });
        pause(4);
        run("main", () -> { slow(); mark("MAIN_START|" + Film.SLOW); });

        cap("Сюжет", "Главы сезона", "Справа — глава и её задачи. Пролог: расчистить лёд, дать крышу всем, выбрать распорядителя. Глава кончается, когда задачи выполнены.");
        orbit(() -> tileC(0, 0, 0), 95, 60, 30, 80, 12);

        // идеи
        cap("Древо идей", "Два пути у каждой идеи", "Генератор II: паровые котлы (Прогресс, Разум) или угольные топки (Традиция). Фракции радуются или злятся выбору.");
        run("ideas", () -> mc().setScreen(new com.frostcity.client.IdeasScreen()));
        pause(3);
        order("research", () -> { City c = City.get(sp().server); c.startResearch(sp(), com.frostcity.city.Idea.GEN2, 0); });
        pause(6);
        closeScreen();

        // хабы и логистика
        cmd("city speed 1500");
        order("break", () -> {
            City c = City.get(sp().server);
            c.frostbreak(sp(), c.tile(T_A[0], T_A[1]));
            c.frostbreak(sp(), c.tile(T_B[0], T_B[1]));
            c.buildHub(sp(), c.tile(T_FREE[0], T_FREE[1]), com.frostcity.city.Hub.HEATING);
        });
        cap("Хабы", "Отопительный хаб", "Хаб ставят на клетку между районами: соседям нужно на 30% меньше тепла. Ещё — институт, лазарет, караульня, ремонтный, топливный склад, дом вестей.");
        add("watch hub", () -> pose(tileC(T_FREE[0], T_FREE[1], 28).add(30, 0, 24), tileC(T_FREE[0], T_FREE[1], 6)),
                t -> st(T_FREE) == City.TState.BUILT && st(T_A) == City.TState.CLEAR && st(T_B) == City.TState.CLEAR, 60);
        order("build2", () -> {
            City c = City.get(sp().server);
            c.build(sp(), c.tile(T_A[0], T_A[1]), DType.LOGISTICS);
            c.buildHub(sp(), c.tile(T_B[0], T_B[1]), com.frostcity.city.Hub.INSTITUTE);
        });
        cap("Логистика", "Депо и дирижабль", "Логистический район даёт отряды Пустоши — без них нет экспедиций и аванпостов.");
        add("watch logi", () -> pose(tileC(T_A[0], T_A[1], 36).add(34, 0, 26), tileC(T_A[0], T_A[1], 10)),
                t -> st(T_A) == City.TState.BUILT, 60);
        cap("Хабы", "Институт", "Институт ускоряет исследования вдвое: купол обсерватории, колоннада.");
        add("watch inst", () -> pose(tileC(T_B[0], T_B[1], 30).add(-30, 0, 26), tileC(T_B[0], T_B[1], 8)),
                t -> st(T_B) == City.TState.BUILT, 60);

        // Пустошь
        cap("Пустошь", "Карта Пустоши", "Места вокруг города — на настоящей карте мира. Экспедиции разведывают их и открывают новые.");
        run("wastes", com.frostcity.client.ClientState::openWastes);
        pause(3);
        run("selsite", () -> { if (mc().screen instanceof com.frostcity.client.WastesScreen w) w.select(SITE); });
        order("exp", () -> { City c = City.get(sp().server); c.compute(); c.wastes.expedition(c, sp(), c.wastes.site(SITE)); });
        until("trip", () -> Boolean.TRUE.equals(onServer(() -> { var x = City.get(sp().server).wastes.site(SITE); return x != null && x.explored; })), 90);
        pause(3);
        cap("Пустошь", "Аванпост и тропа", "На разведанной шахте ставят аванпост: тропа к городу, уголь каждую неделю. Небесные пути возят вдвое больше.");
        order("outpost", () -> { City c = City.get(sp().server); c.compute(); c.wastes.outpost(c, sp(), c.wastes.site(SITE)); });
        pause(6);
        closeScreen();
        cap("Пустошь", "Место в мире", "До места можно дойти самому: постройка, сигнальный дым и ящик с добычей. Но на морозе тело остывает.");
        run("tp site", () -> {
            var x = onServer(() -> { var z = City.get(sp().server).wastes.site(SITE); return z == null ? null : new int[]{z.x, z.z}; });
            if (x != null) { mark("HIDE_START"); mc().player.connection.sendCommand("tp @s " + (x[0] + 20) + " 60 " + (x[1] + 20)); SX = x[0]; SZ = x[1]; }
        });
        pause(4);
        run("unhide", () -> mark("HIDE_END"));
        orbit(() -> v(SX + 0.5, groundAt(SX, SZ) + 2, SZ + 0.5), 22, 12, 0, 120, 12);

        // решение
        tpR(() -> tileC(0, 0, 50).add(40, 0, 40), 135, 30);
        cap("Сюжет", "Решение распорядителя", "Сюжетные выборы: мёртвые у стен, беженцы у ворот, угольный бунт, ультиматум… Каждый ответ сдвигает дух времени и доверие фракций.");
        run("council", com.frostcity.client.ClientState::openCouncil);
        until("dilemma", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).story.dilemma >= 0)), 30);
        pause(5);
        order("choose", () -> { City c = City.get(sp().server); c.story.choose(c, sp(), 1); });
        pause(4);
        closeScreen();

        // бури
        cap("Буря", "Лютая буря", "По сюжету приходят бури: мороз крепче, генератору нужно больше топлива, белый туман закрывает горизонт.");
        cmd("city speed 1", "city storm 2 1");
        orbit(() -> tileC(0, 0, 0), 70, 40, 80, 150, 12);
        cap("Глава 5", "Белая мгла", "Финал сезона: −65° и стена снега на неделю. Город живёт запасами и доверием.");
        cmd("city chapter 5");
        pause(3);
        orbit(() -> tileC(0, 0, 12), 40, 14, 150, 230, 14);
        cmd("city storm 0 0", "city chapter 6");
        cap("Эпилог", "После мглы", "Концовка зависит от людей, доверия и напряжения: выстоял вместе, выстоял, но раскололся, или исход.");
        orbit(() -> tileC(0, 0, 0), 90, 55, 230, 300, 12);
        run("end", () -> mark("END_SCRIPT"));
    }

    static int SX, SZ;

    static double groundAt(int x, int z) {
        Double y = onServer(() -> (double) sp().serverLevel().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z));
        return y == null ? 0 : y;
    }

    // ================================================================== пакет 5: мир, пролог, интерфейс, кварталы
    static int[] T_Q = {2, -1};

    static void pack5() {
        run("main", () -> mark("MAIN_START|1"));
        cmd("city budget 60000", "city coldrate 6", "time set 13000");
        run("scene", () -> mark("SCENE|Пролог|Первый вход в город"));
        until("intro", () -> mc().screen instanceof com.frostcity.client.IntroScreen, 20);
        until("intro end", () -> !(mc().screen instanceof com.frostcity.client.IntroScreen i) || i.phase() == 2, 140);
        pause(7);
        run("close final", () -> { if (mc().screen != null) mc().setScreen(null); });
        until("prep", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).founded && !Builder.busy())), 240);
        run("center", () -> { City c = city(); if (c != null) C = c.center; mark("CENTER " + C); });
        mode("creative");
        tough();
        cmd("time set 6000");
        cap("Мир", "Вечная зима", "Тип мира «Город Стужи»: только снежные биомы, замёрзшие моря и реки. Город основывается сам у точки появления.");
        orbit(() -> tileC(0, 0, 0), 120, 80, 0, 90, 14);
        cap("Интерфейс", "Панель города", "Латунный манометр-термометр, неделя, запасы с иконками, беды, тепло, люди. Справа — глава и задачи.");
        run("pose hud", () -> pose(tileC(1, 0, 30).add(-30, 0, -20), tileC(1, 0, 8)));
        pause(7);
        cap("Интерфейс", "Карта на синьке", "Иконки районов и залежей, стройки, кварталы фракций. Справа — латунная панель и приказы.");
        run("map", ClientState::openMap);
        pause(3);
        run("sel", () -> { if (mc().screen instanceof MapScreen s) s.select(1, 0); });
        pause(5);
        closeScreen();
        cap("Интерфейс", "Зал Совета", "Эмблемы фракций, полукруг Совета, законы и вкладка квартала с пропусками.");
        order("join", () -> { City c = City.get(sp().server); c.soc.join(c, sp(), com.frostcity.city.Faction.HEARTH); });
        run("council", ClientState::openCouncil);
        pause(6);
        run("ideas", () -> mc().setScreen(new com.frostcity.client.IdeasScreen()));
        pause(5);
        run("wastes", ClientState::openWastes);
        pause(5);
        closeScreen();
        // квартал фракции: расчистить и застроить клетку второго кольца, отдать «Блюстителям»
        cmd("city speed 2500");
        order("quarter prep", () -> {
            City c = City.get(sp().server);
            int[] a = pickIce(c, false);
            if (a != null) T_Q = a;
            c.frostbreak(sp(), c.tile(T_Q[0], T_Q[1]));
        });
        until("q clear", () -> state(T_Q) == City.TState.CLEAR, 60);
        order("q build", () -> { City c = City.get(sp().server); c.build(sp(), c.tile(T_Q[0], T_Q[1]), DType.HOUSING); });
        until("q built", () -> state(T_Q) == City.TState.BUILT, 60);
        cmd("city speed 1");
        order("q assign", () -> { City c = City.get(sp().server); c.quarters.assign(c, sp(), c.tile(T_Q[0], T_Q[1]), com.frostcity.city.Faction.WARDENS); });
        cap("Кварталы", "Чужим вход по пропуску", "Квартал «Блюстителей». Игрок из «Очага» без пропуска: предупреждение, отталкивание, через 3 секунды — на улицу.");
        mode("survival");
        free();
        tpR(() -> tileC(T_Q[0], T_Q[1], 2).add(3, 0, 3), 0, 10);
        add("pushed", () -> {}, t -> {
            if (t % 20 == 0) {
                var p = mc().player;
                mark("Q pos " + Math.round(p.getX() - C.getX()) + " " + Math.round(p.getZ() - C.getZ()));
            }
            return t > 20 * 8;
        }, 10);
        mode("creative");
        cap("Город", "Таблички над районами", "Над каждым районом и хабом — название и чей это квартал. Видно издалека.");
        orbit(() -> tileC(0, 0, 4), 48, 18, 0, 120, 14);
        cap("Книга", "Устав Предела", "Памятка новичку: холод, работа, город, районы, власть, кварталы, Пустошь, бури, клавиши.");
        run("book", () -> mc().setScreen(new net.minecraft.client.gui.screens.inventory.BookViewScreen(
                net.minecraft.client.gui.screens.inventory.BookViewScreen.BookAccess.fromItem(com.frostcity.city.Guide.book()))));
        pause(4);
        run("page", () -> { if (mc().screen instanceof net.minecraft.client.gui.screens.inventory.BookViewScreen b) b.setPage(1); });
        pause(4);
        closeScreen();
        cmd("city storm 2 1", "time set 15000");
        cap("Буря", "Иней на интерфейсе", "В бурю меню и экран зарастают инеем, снег падает гуще.");
        run("map2", ClientState::openMap);
        pause(5);
        closeScreen();
        run("end", () -> mark("END_SCRIPT"));
    }

    // ================================================================== пакет 6–7: снег, мороз, обморожение, живые движения
    static void keys(boolean up, boolean sprint, boolean jump, boolean shift) {
        run("keys", () -> {
            var o = mc().options;
            o.keyUp.setDown(up);
            o.keyJump.setDown(jump);
            o.keyShift.setDown(shift);
            mc().player.setSprinting(sprint);
            if (sprint) o.keySprint.setDown(true); else o.keySprint.setDown(false);
        });
    }

    static void turn(float yaw) { run("turn", () -> { mc().player.setYRot(yaw); mc().player.setYHeadRot(yaw); mc().player.yBodyRot = yaw; mc().player.setXRot(8); }); }

    static void swingFor(double sec) {
        add("swing", () -> {}, t -> {
            if (t % 9 == 0) mc().player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            return t >= sec * 20;
        }, sec + 1);
    }

    static void pack6() {
        mode("creative");
        tough();
        cmd("time set 5000", "weather clear", "city budget 40000", "city coldrate 1", "gamerule doDaylightCycle false");
        pause(1);
        until("prep", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).founded && !Builder.busy())), 240);
        run("no intro", () -> { if (mc().screen != null) mc().setScreen(null); });
        cmd("city give fuel 30000", "city give food 20000");
        run("center", () -> { City c = city(); if (c != null) C = c.center; mark("CENTER " + C); });
        pause(2);
        run("main", () -> { slow(); mark("MAIN_START|" + Film.SLOW); });

        // --- снегопад за городом, тихий день
        tpR(Scenes::landSpot, 0, 10);
        until("chunk1", () -> { var p = mc().player; return mc().level.hasChunk(p.getBlockX() >> 4, p.getBlockZ() >> 4); }, 20);
        pause(6);
        mode("survival");
        free();
        cam(net.minecraft.client.CameraType.FIRST_PERSON);
        cap("Снег", "Вечный снегопад", "Снежинки падают и кружатся, ветер сносит их порывами. Тише или гуще — погода меняется сама.");
        pause(9);
        cap("Мороз", "Пар изо рта", "На морозе у каждого игрока идёт пар при дыхании, у бегущих — чаще.");
        cam(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        pause(8);
        // --- живые движения
        cam(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        cap("Движение", "Шаг и бег", "Колени и локти сгибаются, при беге корпус наклоняется, руки работают. Это слой под Emotecraft — эмоции его перекрывают.");
        turn(0);
        keys(true, false, false, false);
        pause(5);
        keys(true, true, false, false);
        pause(5);
        keys(false, false, false, false);
        cap("Движение", "Прыжок и приземление", "В прыжке ноги поджаты, при приземлении — присед.");
        keys(true, false, true, false);
        pause(5);
        keys(false, false, false, false);
        cap("Движение", "Удар и работа киркой", "Замах идёт всем корпусом, шаг опорной ногой.");
        hold("iron_pickaxe");
        swingFor(5);
        hold("air");
        cap("Движение", "Присед", "На корточках колени согнуты.");
        keys(true, false, false, true);
        pause(4);
        keys(false, false, false, false);
        // --- озноб и обморожение
        cmd("city coldrate 40");
        cam(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        cap("Мороз", "Озноб", "Когда тело остывает, игрок обхватывает себя руками и дрожит, камера мелко трясётся, экран зарастает инеем.");
        pause(10);
        cam(net.minecraft.client.CameraType.FIRST_PERSON);
        hand(true);
        hud(true);
        cap("Мороз", "Обморожение", "Три стадии: пальцы немеют, руки не слушаются, тело замерзает. Медленнее ходьба, копание и удары, раны не заживают.");
        pause(10);
        hand(false);
        hud(false);
        cmd("city coldrate 1", "effect clear @s frostcity:frostbite");
        alive();
        tough();
        run("warm", () -> onServer(() -> { sp().getPersistentData().putFloat("frostcity_body", 100F); return true; }));
        cap("Одежда", "Ушанка, тулуп, ватники, валенки", "Зимняя одежда греет: вместе +40 °C к ощущаемой температуре.");
        cmd("item replace entity @s armor.head with frostcity:ushanka", "item replace entity @s armor.chest with frostcity:tulup",
                "item replace entity @s armor.legs with frostcity:vatniki", "item replace entity @s armor.feet with frostcity:valenki");
        cam(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        pause(7);
        // --- буря
        cam(net.minecraft.client.CameraType.FIRST_PERSON);
        alive();
        cmd("city storm 1 1", "city snowrate 60");
        cap("Буря", "Буря", "Снег гуще и крупнее, понизу метёт позёмка, ветер воет громче.");
        pause(9);
        cmd("city storm 2 1");
        cap("Буря", "Лютая буря", "Видно на сорок шагов, ветер сносит с ног, на открытом месте выдувает тепло.");
        pause(9);
        cmd("city storm 3 1");
        cap("Буря", "Белая мгла", "Ничего не видно дальше вытянутой руки.");
        pause(9);
        cam(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        cap("Буря", "Идти против ветра", "Игрок с трудом идёт, его сносит.");
        keys(true, false, false, false);
        pause(6);
        keys(false, false, false, false);
        cmd("city storm 0 1");
        cam(net.minecraft.client.CameraType.FIRST_PERSON);
        mode("creative");
        cap("Снег", "Сугробы", "Снег копится слоями, в бурю — сугробы до колена, у стен выше. Протоптанные тропы проседают.");
        run("look", () -> { var p = mc().player.position(); pose(p.add(6, 7, 6), p.add(0, -1, 0)); });
        pause(8);
        cap("Снег", "В городе снега почти нет", "За стенами метёт густо, а над тёплым городом снег тает в воздухе: у генератора его нет совсем. Лежащий снег в обогретых районах тоже тает.");
        orbit(() -> tileC(0, 0, 0), 60, 40, 0, 120, 14);
        free();
        // --- проверка кварталов (оператор тоже не проходит)
        cmd("city opsbypass false", "city speed 2500");
        order("no steward", () -> { City c = City.get(sp().server); c.steward = null; });
        order("join2", () -> { City c = City.get(sp().server); c.soc.join(c, sp(), com.frostcity.city.Faction.HEARTH); });
        order("q2 prep", () -> {
            City c = City.get(sp().server);
            int[] a = pickIce(c, false);
            if (a != null) T_Q = a;
            c.frostbreak(sp(), c.tile(T_Q[0], T_Q[1]));
        });
        until("q2 clear", () -> state(T_Q) == City.TState.CLEAR, 60);
        order("q2 build", () -> { City c = City.get(sp().server); c.build(sp(), c.tile(T_Q[0], T_Q[1]), DType.HOUSING); });
        until("q2 built", () -> state(T_Q) == City.TState.BUILT, 60);
        cmd("city speed 1");
        order("q2 assign", () -> { City c = City.get(sp().server); c.quarters.assign(c, sp(), c.tile(T_Q[0], T_Q[1]), com.frostcity.city.Faction.WARDENS); });
        alive();
        cap("Кварталы", "Чужой квартал", "Игрок «Очага» без пропуска входит в квартал «Блюстителей»: предупреждение, отталкивание, потом — на улицу.");
        mode("survival");
        cam(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        tpR(() -> v(C.getX() + Hex.cx(T_Q[0], T_Q[1]) + 0.5, groundAt(C.getX() + Hex.cx(T_Q[0], T_Q[1]), C.getZ() + Hex.cz(T_Q[0], T_Q[1]) + 9) + 0.2, C.getZ() + Hex.cz(T_Q[0], T_Q[1]) + 9.5), 180, 10);
        add("pushed", () -> {}, t -> {
            if (t % 20 == 0) {
                var p = mc().player;
                mark("Q pos " + Math.round(p.getX() - C.getX()) + " " + Math.round(p.getZ() - C.getZ()) + " tile " + T_Q[0] + ":" + T_Q[1]);
            }
            return t > 20 * 8;
        }, 10);
        cam(net.minecraft.client.CameraType.FIRST_PERSON);
        cmd("city opsbypass true");
        scouts();
        run("end", () -> mark("END_SCRIPT"));
    }

    // ================================================================== разведчики
    static int SCOUT_SITE = 3;   // шахта: котёл, два вентиля, проба

    /** Сухое место на суше за городом (не лёд над водой): ищем по кругу на сервере. */
    static Vec3 landSpot() {
        Vec3 r = onServer(() -> {
            var l = sp().serverLevel();
            City c = City.get(sp().server);
            for (int rad = 200; rad < 420; rad += 20)
                for (int a = 0; a < 16; a++) {
                    int x = c.center.getX() + (int) (Math.cos(a * 0.3927) * rad), z = c.center.getZ() + (int) (Math.sin(a * 0.3927) * rad);
                    l.getChunk(x >> 4, z >> 4);
                    int y = l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    boolean dry = true;
                    for (int dx = -4; dx <= 4 && dry; dx += 4)
                        for (int dz = -4; dz <= 28 && dry; dz += 4) {   // впереди (на юг) ровно — есть где пройти
                            var below = new net.minecraft.core.BlockPos(x + dx, y - 1, z + dz);
                            for (int k = 0; k < 4; k++) if (!l.getFluidState(below.below(k)).isEmpty()) dry = false;
                            if (Math.abs(l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + dx, z + dz) - y) > 2) dry = false;
                        }
                    if (dry && y > l.getMinBuildHeight() + 5) { mark("LAND " + x + " " + y + " " + z + " r" + rad); return new Vec3(x + 0.5, y + 0.2, z + 0.5); }
                }
            return null;
        });
        return r != null ? r : tileC(0, 0, 0).add(150, 3, 40);
    }

    /** Если игрок погиб на съёмке — поднять. */
    static void alive() {
        run("alive", () -> { if (mc().player != null && (mc().player.isDeadOrDying() || mc().screen instanceof net.minecraft.client.gui.screens.DeathScreen)) { mc().player.respawn(); mc().setScreen(null); } });
    }

    /** Высота земли — с сервера (на клиенте чанк может быть ещё не загружен). */
    static int srvGround(int x, int z) {
        Integer h = onServer(() -> { var l = sp().serverLevel(); l.getChunk(x >> 4, z >> 4); return l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z); });
        return h == null ? 80 : h;
    }

    static net.minecraft.world.phys.Vec3 siteV(double dx, double dy, double dz) {
        var s = city().wastes.site(SCOUT_SITE);
        return v(s.x + dx, s.y + dy, s.z + dz);
    }

    static void useRelic(String n, com.frostcity.block.RelicBlock.Kind k, int idx) {
        order(n, () -> {
            City c = City.get(sp().server);
            var s = c.wastes.site(SCOUT_SITE);
            int seen = 0;
            for (int i = 0; i < s.relics.size(); i++) {
                if (s.relicKind.get(i) != k) continue;
                if (seen++ != idx) continue;
                var pos = net.minecraft.core.BlockPos.of(s.relics.get(i));
                var l = sp().serverLevel();
                com.frostcity.city.Scouts.use(l, pos, l.getBlockState(pos), sp());
                return;
            }
        });
    }

    static void scouts() {
        mode("creative");
        order("site", () -> { City c = City.get(sp().server); for (var s : c.wastes.sites) if (s.kind == com.frostcity.city.Wastes.Kind.MINE) { SCOUT_SITE = s.id; s.known = true; break; } c.setDirty(); });
        until("placed", () -> Boolean.TRUE.equals(onServer(() -> { var s = City.get(sp().server).wastes.site(SCOUT_SITE); return s.placed && !s.relics.isEmpty() && !Builder.busy(); })), 120);
        run("hud on", () -> hud(true));
        run("no screen", () -> { if (mc().screen != null) mc().setScreen(null); });
        cmd("give @s coal 16");
        cap("Разведчики", "Город зовёт в разведку", "Распорядитель отправил экспедицию — город выбрал случайного жителя. Приглашение с кнопками «Иду» / «Не могу».");
        order("force", () -> { City c = City.get(sp().server); var s = c.wastes.site(SCOUT_SITE); var t = new com.frostcity.city.Wastes.Trip(); t.site = s.id; t.days = 3; c.wastes.trips.add(t); t.want = 1; t.deadline = System.currentTimeMillis() + 3600000; com.frostcity.city.Scouts.invite(c, t, sp()); });
        pause(5);
        cmd("city scout accept");
        pause(4);
        cap("Разведчики", "Старая шахта", "Компас и задание на панели справа. Цели светятся искрами — видно даже в метель.");
        alive();
        tpR(() -> { var st = city().wastes.site(SCOUT_SITE); return v(st.x - 1.5, st.y + 1.1, st.z + 9.5); }, 180, 15);
        until("chunk2", () -> { var p = mc().player; return mc().level.hasChunk(p.getBlockX() >> 4, p.getBlockZ() >> 4); }, 20);
        run("sy", () -> { var st = city().wastes.site(SCOUT_SITE); mark("SITE " + st.x + " " + st.y + " " + st.z + " ground " + srvGround(st.x, st.z) + " me " + mc().player.blockPosition()); });
        hold("coal");
        cmd("give @s coal 16");
        pause(14);
        cap("Разведчики", "Шаг 1: растопить подъёмник", "8 угля в топку парового котла — топка загорается, из трубы идёт дым.");
        run("look1", () -> { var s = city().wastes.site(SCOUT_SITE); pose(siteV(3.5, 3, -5), siteV(6.5, 1.2, -2)); });
        pause(3);
        useRelic("engine", com.frostcity.block.RelicBlock.Kind.ENGINE, 0);
        pause(6);
        cap("Разведчики", "Шаг 2: два вентиля", "Маховик поворачивается, лёд с трубы сходит, идёт пар.");
        run("look2", () -> pose(siteV(-5, 3, 4.5), siteV(-5, 1.2, 1)));
        pause(3);
        useRelic("valve1", com.frostcity.block.RelicBlock.Kind.VALVE, 0);
        pause(3);
        run("look3", () -> pose(siteV(5, 3, 5), siteV(5, 1.2, 2)));
        pause(2);
        useRelic("valve2", com.frostcity.block.RelicBlock.Kind.VALVE, 1);
        pause(4);
        cap("Разведчики", "Шаг 3: проба угля", "Из стойки забирают керн — задание выполнено, награда и полная добыча экспедиции.");
        run("look4", () -> pose(siteV(1, 2.6, 0.5), siteV(1, 1.2, -3)));
        pause(3);
        useRelic("sample", com.frostcity.block.RelicBlock.Kind.SAMPLE, 0);
        pause(7);
        cap("Разведчики", "Все находки", "Котёл, вентили, жаровня, колокол, стойка с керном, журнал, вмёрзший ящик — свои модели, не кубы.");
        orbit(() -> siteV(0, 1, 0), 12, 7, 0, 200, 12);
        free();
        run("hud off", () -> hud(false));
    }

    // ================================================================== планшет
    static void tabletTab(int t) { run("tab" + t, () -> { TabletScreenAccess.tab(t); }); }

    static void pack7() {
        mode("creative");
        tough();
        cmd("time set 5000", "weather clear", "gamerule doDaylightCycle false");
        until("prep", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).founded && !Builder.busy())), 240);
        run("no intro", () -> { if (mc().screen != null) mc().setScreen(null); });
        run("center", () -> { City c = city(); if (c != null) C = c.center; mark("CENTER " + C); });
        run("main", () -> { slow(); mark("MAIN_START|" + Film.SLOW); });
        hud(true);
        hand(true);
        mode("survival");
        tpR(() -> tileC(0, 0, 0).add(0, 0, 26).add(0, srvGround((int) tileC(0, 0, 0).x, (int) tileC(0, 0, 26).z) - C.getY() + 0.2, 0), 180, 8);
        cap("Планшет", "Свой слот", "Справа от хотбара — планшет. Это не предмет: его нельзя выбросить, потерять при смерти или украсть. Клавиша B.");
        pause(6);
        cap("Планшет", "Сообщения вместо чата", "Всё, что город раньше писал в чат, приходит в планшет. Новое всплывает слева и через несколько секунд уходит.");
        order("n1", () -> City.get(sp().server).broadcast("Склад пополнен: пришёл караван угля с шахты.", net.minecraft.ChatFormatting.GOLD));
        pause(2);
        order("n2", () -> City.get(sp().server).broadcast("Совет собирается: фракция «Очаг» предлагает закон «Горячие обеды».", net.minecraft.ChatFormatting.LIGHT_PURPLE));
        pause(2);
        order("n3", () -> City.get(sp().server).broadcast("Надвигается буря: через сутки мороз опустится на 18 градусов.", net.minecraft.ChatFormatting.AQUA));
        pause(6);
        cap("Разведка", "Приглашение с кнопками", "Город выбрал тебя разведчиком — ответить можно прямо в планшете.");
        order("site", () -> { City c = City.get(sp().server); for (var s : c.wastes.sites) if (s.kind == com.frostcity.city.Wastes.Kind.MINE) { SCOUT_SITE = s.id; s.known = true; break; } });
        order("invite", () -> { City c = City.get(sp().server); var s = c.wastes.site(SCOUT_SITE); var t = new com.frostcity.city.Wastes.Trip(); t.site = s.id; t.days = 3; c.wastes.trips.add(t); t.want = 1; t.deadline = System.currentTimeMillis() + 3600000; com.frostcity.city.Scouts.invite(c, t, sp()); });
        pause(4);
        run("open", com.frostcity.client.Tablet::open);
        tabletTab(0);
        pause(6);
        cap("Планшет", "Ответ кнопкой", "Нажал «Иду» — получил компас и задание, ответ записан в сообщении.");
        run("accept", () -> TabletScreenAccess.clickFirstAction());
        pause(5);
        cap("Планшет", "Город", "Мороз, неделя, глава, все запасы с приростом, беды, люди, тепло.");
        tabletTab(1);
        pause(6);
        cap("Планшет", "Я", "Роль, фракция, глава квартала, тепло тела и личная статистика: часы в городе, сданное на склад, теплоталоны, разведки, голоса. Лучшие по заслугам.");
        tabletTab(2);
        pause(7);
        cap("Планшет", "Задачи", "Задачи главы, решение распорядителя и задание разведчика.");
        tabletTab(3);
        pause(6);
        cap("Планшет", "Приложения", "Карта, Совет, Идеи, Пустошь, Устав, панель — и настройки уведомлений.");
        tabletTab(4);
        pause(6);
        closeScreen();
        cap("Планшет", "Слот в инвентаре", "В инвентаре слева — тот же планшет. Клик открывает его.");
        run("inv", () -> mc().setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc().player)));
        pause(6);
        closeScreen();
        run("end", () -> mark("END_SCRIPT"));
    }

    // ================================================================== архитектура
    static Vec3 SHOW = Vec3.ZERO;

    static void put(net.minecraft.server.level.ServerLevel l, int dx, int dy, int dz, String state) {
        var pos = net.minecraft.core.BlockPos.containing(SHOW.x + dx, SHOW.y + dy, SHOW.z + dz);
        try {
            var st = net.minecraft.commands.arguments.blocks.BlockStateParser.parseForBlock(l.holderLookup(net.minecraft.core.registries.Registries.BLOCK), state, false).blockState();
            l.setBlock(pos, st, 2);
        } catch (Exception e) { mark("PUT FAIL " + state + " " + e); }
    }

    static void settle(net.minecraft.server.level.ServerLevel l, int x0, int x1, int y0, int y1, int z0, int z1) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) {
            var pos = net.minecraft.core.BlockPos.containing(SHOW.x + x, SHOW.y + y, SHOW.z + z);
            var st = l.getBlockState(pos);
            var nw = net.minecraft.world.level.block.Block.updateFromNeighbourShapes(st, l, pos);
            if (nw != st) l.setBlock(pos, nw, 2);
        }
    }

    static void showcase() {
        order("showcase", () -> {
            var l = sp().serverLevel();
            for (int x = -2; x <= 18; x++) for (int y = 0; y <= 12; y++) for (int z = -2; z <= 6; z++) put(l, x, y, z, y == 0 ? "minecraft:snow_block" : "minecraft:air");
            for (int x = 0; x <= 8; x++) for (int y = 1; y <= 5; y++) put(l, x, y, 0, y == 5 ? "frostcity:frost_bricks" : "frostcity:soot_bricks");
            for (int y = 2; y <= 3; y++) { put(l, 2, y, 0, "frostcity:warm_window[facing=south]"); put(l, 6, y, 0, "frostcity:warm_window[facing=south]"); }
            for (int x = 0; x <= 8; x++) put(l, x, 5, 1, "frostcity:cornice[facing=south]");
            for (int x : new int[]{0, 3, 4, 7}) put(l, x, 4, 1, "frostcity:icicles");
            put(l, 4, 3, 1, "frostcity:gear_ornament[facing=south]");
            for (int x = 0; x <= 8; x++) put(l, x, 6, 0, "frostcity:corrugated_slab[type=bottom]");
            for (int y = 6; y <= 9; y++) put(l, 7, y, -1, "frostcity:chimney");
            for (int x = 0; x <= 8; x++) put(l, x, 5, -1, "frostcity:soot_bricks");
            for (int z = 1; z <= 3; z++) put(l, 1, 1, z, "frostcity:steam_pipe");
            for (int x = 2; x <= 5; x++) put(l, x, 1, 3, "frostcity:steam_pipe");
            put(l, 6, 1, 3, "frostcity:boiler_tank[facing=east]");
            put(l, 8, 1, 3, "frostcity:heat_vent");
            put(l, 9, 1, 3, "frostcity:heat_vent");
            for (int y = 1; y <= 4; y++) put(l, 11, y, 2, "frostcity:lamp_post");
            put(l, 11, 5, 2, "frostcity:gas_lamp");
            for (int y = 1; y <= 9; y++) put(l, 15, y, 0, "frostcity:smokestack");
            settle(l, -1, 17, 1, 11, -2, 5);
        });
    }

    static void pack8() {
        mode("creative");
        tough();
        cmd("time set 6000", "weather clear", "gamerule doDaylightCycle false");
        until("prep", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).founded && !Builder.busy())), 240);
        run("no intro", () -> { if (mc().screen != null) mc().setScreen(null); });
        run("center", () -> { City c = city(); if (c != null) C = c.center; mark("CENTER " + C); });
        run("spot", () -> { SHOW = landSpot().add(0, -0.2, 0); mark("SHOW " + SHOW); });
        showcase();
        run("main", () -> { slow(); mark("MAIN_START|" + Film.SLOW); });
        tpR(() -> SHOW.add(7, 2, 12), 180, 10);
        cap("Архитектура", "Свои блоки — не коробки", "Круглые дымоходы с дымом, заводские трубы, паропроводы с фланцами, котёл, тёплые окна, карнизы, сосульки, газовые фонари.");
        run("pose1", () -> pose(SHOW.add(7, 4, 11), SHOW.add(7, 3, 0)));
        pause(7);
        cap("Архитектура", "Тёплые окна и карниз", "Окно — рама с переплётом, жёлтый свет изнутри, иней в углах. Под карнизом — сосульки, на стене — шестерня.");
        run("pose2", () -> pose(SHOW.add(3, 3.5, 4.5), SHOW.add(3.5, 3, 0)));
        pause(6);
        cap("Архитектура", "Паропровод и котёл", "Трубы сами соединяются друг с другом и со стенами, на стыках — латунные фланцы.");
        run("pose3", () -> pose(SHOW.add(4, 3.5, 7), SHOW.add(4, 1, 3)));
        pause(6);
        cap("Архитектура", "Дымоход и заводская труба", "Круглые, с оголовком и копотью, дым идёт сам.");
        run("pose4", () -> pose(SHOW.add(11, 9, 8), SHOW.add(12, 7, 0)));
        pause(7);
        cmd("time set 13200");
        cap("Архитектура", "Вечером", "Окна, фонари и решётки тепловодов светятся.");
        run("pose5", () -> pose(SHOW.add(9, 4, 10), SHOW.add(7, 2, 1)));
        pause(7);
        cap("Город", "Город из новых блоков", "Дома с круглыми дымоходами, тёплыми окнами и карнизами, генератор с трубами и шестернями, фонари на улицах.");
        orbit(() -> tileC(0, 0, 0), 70, 45, 0, 140, 16);
        cap("Город", "Улица", "Газовые фонари, сосульки, дым из труб.");
        move(() -> tileC(1, 0, 0).add(-6, 6, 14), () -> tileC(1, 0, 0).add(14, 6, 14), () -> tileC(1, 0, 0).add(4, 6, 0), 10);
        cmd("time set 6000");
        cap("Город", "Днём", "");
        orbit(() -> tileC(0, 0, 0), 45, 30, 140, 260, 12);
        free();
        quarterWalk();
        run("end", () -> mark("END_SCRIPT"));
    }

    /** Кварталы: игрок сам идёт с улицы в чужой квартал — его останавливает и выталкивает. */
    static void quarterWalk() {
        cmd("city opsbypass false", "city speed 2500");
        order("no steward", () -> { City c = City.get(sp().server); c.steward = null; c.soc.join(c, sp(), com.frostcity.city.Faction.HEARTH); });
        order("q prep", () -> {
            City c = City.get(sp().server);
            int[] a = pickIce(c, false);
            if (a != null) T_Q = a;
            c.frostbreak(sp(), c.tile(T_Q[0], T_Q[1]));
        });
        until("q clear", () -> state(T_Q) == City.TState.CLEAR, 60);
        order("q build", () -> { City c = City.get(sp().server); c.build(sp(), c.tile(T_Q[0], T_Q[1]), DType.HOUSING); });
        until("q built", () -> state(T_Q) == City.TState.BUILT, 60);
        cmd("city speed 1");
        order("q assign", () -> { City c = City.get(sp().server); c.quarters.assign(c, sp(), c.tile(T_Q[0], T_Q[1]), com.frostcity.city.Faction.WARDENS); });
        mode("survival");
        alive();
        tough();
        // встать на улице между центром и кварталом, лицом к кварталу
        run("walk tp", () -> {
            double qx = C.getX() + Hex.cx(T_Q[0], T_Q[1]) + 0.5, qz = C.getZ() + Hex.cz(T_Q[0], T_Q[1]) + 0.5;
            double dx = C.getX() + 0.5 - qx, dz = C.getZ() + 0.5 - qz, d = Math.hypot(dx, dz);
            double sx = qx + dx / d * 19, sz = qz + dz / d * 19;
            float yaw = (float) Math.toDegrees(Math.atan2(-(qx - sx), qz - sz));
            int y = srvGround((int) Math.floor(sx), (int) Math.floor(sz));
            mark("HIDE_START");
            mc().player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.2f %d %.2f %.1f 10", sx, y, sz, yaw));
        });
        pause(3);
        run("unhide", () -> mark("HIDE_END"));
        cam(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        cap("Кварталы", "Чужой квартал", "Игрок «Очага» без пропуска идёт в квартал «Блюстителей»: предупреждение, его отталкивает, упорствует — выносит на улицу.");
        keys(true, false, false, false);
        add("walk", () -> {}, t -> {
            if (t % 20 == 0) {
                var p = mc().player;
                mark("QW " + Math.round(p.getX() - C.getX()) + " " + Math.round(p.getZ() - C.getZ()));
            }
            return t > 20 * 10;
        }, 12);
        keys(false, false, false, false);
        cap("Кварталы", "С пропуском — можно", "Глава квартала выдал пропуск на час — теперь проходит свободно.");
        order("pass", () -> { City c = City.get(sp().server); c.quarters.passes.computeIfAbsent(com.frostcity.city.Faction.WARDENS, k -> new java.util.HashMap<>()).put(sp().getUUID(), System.currentTimeMillis() + 3600000); });
        keys(true, false, false, false);
        pause(6);
        keys(false, false, false, false);
        cam(net.minecraft.client.CameraType.FIRST_PERSON);
        cmd("city opsbypass true");
    }

    // ================================================================== живой город
    static int[] T_F = {1, 0};

    static net.minecraft.world.entity.Entity nearestCitizen() {
        return onServer(() -> {
            var l = sp().serverLevel();
            var list = l.getEntities(com.frostcity.Reg.CITIZEN.get(), sp().getBoundingBox().inflate(40), e -> e.role() == com.frostcity.people.Citizen.WALKER);
            net.minecraft.world.entity.Entity best = null;
            for (var e : list) if (best == null || e.distanceToSqr(sp()) < best.distanceToSqr(sp())) best = e;
            return best;
        });
    }

    /** Камера смотрит на точку с первого свободного от блоков места из нескольких вариантов (выше и дальше). */
    static void airPose(Vec3 at, double dist) {
        var l = mc().level;
        for (double h = 1.5; h <= 14; h += 1.5)
            for (int k = 0; k < 8; k++) {
                double a = k * Math.PI / 4;
                Vec3 p = at.add(Math.cos(a) * dist, h, Math.sin(a) * dist);
                boolean free = true;
                for (int i = 1; i <= 10 && free; i++) {
                    Vec3 q = at.add(0, 1, 0).add(p.subtract(at.add(0, 1, 0)).scale(i / 10.0));
                    if (!l.getBlockState(BlockPos.containing(q)).getCollisionShape(l, BlockPos.containing(q)).isEmpty()) free = false;
                }
                if (free) { pose(p, at.add(0, 1.2, 0)); return; }
            }
        pose(at.add(0, 12, 0.1), at);
    }

    static void pack9() {
        mode("creative");
        tough();
        cmd("time set 5000", "weather clear", "gamerule doDaylightCycle false", "city budget 60000");
        until("prep", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).founded && !Builder.busy())), 240);
        run("no intro", () -> { if (mc().screen != null) mc().setScreen(null); });
        run("center", () -> { City c = city(); if (c != null) C = c.center; mark("CENTER " + C); });
        order("steward", () -> { City c = City.get(sp().server); c.steward = sp().getUUID(); c.pop = Math.max(c.pop, 7000); });
        run("main", () -> { slow(); mark("MAIN_START|" + Film.SLOW); });
        hud(true);
        // --- горожане
        run("tp street", () -> {
            BlockPos b = onServer(() -> com.frostcity.people.People.street(sp().serverLevel(), City.get(sp().server), tileC(0, 0, 0), 22, 45));
            if (b == null) b = BlockPos.containing(tileC(0, 0, 0).add(30, 0, 0));
            mark("HIDE_START STREET " + b);
            mc().player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.1f %d %.1f 90 15", b.getX() + 0.5, b.getY(), b.getZ() + 0.5));
        });
        pause(12);
        run("unhide", () -> mark("HIDE_END"));
        cap("Живой город", "Горожане на улицах", "Сколько людей на улицах — зависит от населения. Ночью и в бурю их меньше, в Белую мглу улицы пустеют. У всех пар изо рта.");
        cam(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        pause(4);
        cam(net.minecraft.client.CameraType.FIRST_PERSON);
        run("look citizens", () -> { var e = nearestCitizen(); if (e != null) airPose(e.position(), 6); });
        pause(8);
        free();
        cap("Живой город", "Можно поговорить", "ПКМ по горожанину — он скажет, чем живёт город: холод, пайки, болезни, бури, политика.");
        run("talk", () -> { var e = nearestCitizen(); if (e != null) { airPose(e.position(), 2.5); onServer(() -> { sp().displayClientMessage(net.minecraft.network.chat.Component.literal("Горожанин: «" + com.frostcity.people.People.say(City.get(sp().server), (com.frostcity.people.Citizen) e) + "»"), true); return true; }); } });
        pause(6);
        free();
        // --- постройки района
        cmd("city speed 2500");
        order("district", () -> {
            City c = City.get(sp().server);
            for (City.Tile t : c.tiles.values()) {
                City.District d = c.districtOf(t);
                if (t.state == City.TState.BUILT && t.hub == null && d != null && d.type == DType.FOOD) { T_F = new int[]{t.q, t.r}; break; }
            }
        });
        cap("Районы", "Постройки внутри районов", "Как во Frostpunk 2: район можно специализировать. Слотов — по числу его клеток. У построек есть фракции, которым они по душе.");
        run("map", ClientState::openMap);
        pause(3);
        run("sel", () -> { if (mc().screen instanceof MapScreen s) s.select(T_F[0], T_F[1]); });
        pause(3);
        run("bscreen", () -> { var m = ClientState.map; if (m != null) for (var t : m.tiles) if (t.q == T_F[0] && t.r == T_F[1]) mc().setScreen(new com.frostcity.client.BuildingsScreen(mc().screen, t)); });
        pause(6);
        order("order hot", () -> { City c = City.get(sp().server); c.addBuilding(sp(), c.tile(T_F[0], T_F[1]), com.frostcity.city.Building.HOTHOUSE); });
        run("refresh", () -> Net.CH.sendToServer(new Net.MapReq()));
        pause(4);
        until("hot built", () -> Boolean.TRUE.equals(onServer(() -> { City c = City.get(sp().server); var d = c.districtOf(c.tile(T_F[0], T_F[1])); return d != null && d.buildings.contains("HOTHOUSE"); })), 60);
        run("refresh2", () -> Net.CH.sendToServer(new Net.MapReq()));
        cmd("city speed 1");
        cap("Районы", "Теплица готова", "Еды в районе +40%, но тепла нужно больше. Инженеры довольны, Очаг ворчит. Название постройки — на табличке района.");
        pause(6);
        closeScreen();
        closeScreen();
        // --- протест
        cap("Фракции", "Протест", "Доверие фракции упало ниже 30 — её люди выходят на площадь у генератора с флагами. Напряжение растёт, часть рабочих бросает смены.");
        cmd("city protest start hearth 1");
        run("tp plaza", () -> {
            Vec3 a = tileC(0, 0, 0);
            mark("HIDE_START");
            mc().player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.1f %d %.1f 0 10", a.x + 8, srvGround((int) a.x + 8, (int) a.z + 30) + 6, a.z + 30));
        });
        pause(10);
        run("unhide", () -> mark("HIDE_END"));
        run("protest cam", () -> airPose(tileC(0, 0, 0).add(Math.cos(com.frostcity.city.Faction.HEARTH.ordinal() * Math.PI / 4) * 17, srvGround((int) (C.getX() + Math.cos(com.frostcity.city.Faction.HEARTH.ordinal() * Math.PI / 4) * 17), (int) (C.getZ() + Math.sin(com.frostcity.city.Faction.HEARTH.ordinal() * Math.PI / 4) * 17)) - C.getY(), Math.sin(com.frostcity.city.Faction.HEARTH.ordinal() * Math.PI / 4) * 17), 9));
        pause(12);
        cap("Фракции", "Ответ распорядителя", "В планшет приходит: «Выслушать» (40 теплоталонов, доверие +10) или «Разогнать» (протест кончится, но доверие −12 и напряжение выше).");
        run("tab", com.frostcity.client.Tablet::open);
        pause(6);
        run("council", () -> { closeScreen(); ClientState.openCouncil(); });
        pause(6);
        closeScreen();
        cmd("city protest hear hearth");
        pause(3);
        cap("Фракции", "Митинг", "Когда фракция довольна (доверие выше 82), её люди выходят поддержать распорядителя: напряжение ниже, работают охотнее.");
        cmd("city protest start wardens 2");
        pause(10);
        run("rally cam", () -> airPose(tileC(0, 0, 0).add(Math.cos(com.frostcity.city.Faction.WARDENS.ordinal() * Math.PI / 4) * 17, srvGround((int) (C.getX() + Math.cos(com.frostcity.city.Faction.WARDENS.ordinal() * Math.PI / 4) * 17), (int) (C.getZ() + Math.sin(com.frostcity.city.Faction.WARDENS.ordinal() * Math.PI / 4) * 17)) - C.getY(), Math.sin(com.frostcity.city.Faction.WARDENS.ordinal() * Math.PI / 4) * 17), 9));
        pause(11);
        free();
        run("end", () -> mark("END_SCRIPT"));
    }

    // ================================================================== пакет 10: старт сезона и машинный зал
    static Vec3 G(double x, double y, double z) { return v(C.getX() + x + 0.5, C.getY() + y, C.getZ() + z + 0.5); }

    static BlockPos GB(int x, int y, int z) { return new BlockPos(C.getX() + x, C.getY() + y, C.getZ() + z); }

    static void pack10() {
        mode("creative");
        tough();
        cmd("time set 5000", "weather clear", "gamerule doDaylightCycle false", "city budget 60000");
        until("prep", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).founded && !Builder.busy())), 240);
        run("no screen", () -> { if (mc().screen != null) mc().setScreen(null); });
        run("center", () -> { City c = city(); if (c != null) C = c.center; mark("CENTER " + C); });
        order("steward", () -> { City c = City.get(sp().server); c.steward = sp().getUUID(); c.stewardName = sp().getGameProfile().getName(); c.season.lobby(c); });
        run("main", () -> { slow(); mark("MAIN_START|" + Film.SLOW); });
        hud(true);
        // --- ожидание
        tpR(() -> G(6, 1, 34), 170, 8);
        cap("Сезон", "Ожидание игроков", "Пока админ не дал старт, время города стоит, бурь нет, мороз не ранит. Внизу — плашка ожидания.");
        pause(7);
        cap("Сезон", "Админ-панель (F6)", "Большая кнопка «Начать сезон», отсчёт 0/10/30/60 с, сбор всех у генератора. Справа — кто онлайн.");
        run("admin", com.frostcity.client.AdminScreen::open);
        pause(6);
        run("start", () -> { if (mc().screen instanceof com.frostcity.client.AdminScreen s) s.click(Net.AD_START, 10); });
        pause(1.5);
        closeScreen();
        cap("Сезон", "Общий отсчёт", "У всех онлайн на экране одни и те же цифры. На нуле — гудок генератора, все собираются на площади.");
        pause(10.5);
        cap("Сезон", "Старт", "Гудок, сбор у генератора, пролог — и первая глава. Кто зайдёт позже, увидит пролог при входе.");
        pause(5);
        closeScreen();
        pause(2);
        // --- машинный зал
        cap("Генератор", "Машинный зал", "Генератор теперь можно пройти насквозь: вход по южной рампе, внутри огненное ядро за решёткой.");
        tpR(() -> G(0, 6, 15), 180, 5);
        pause(2);
        move(() -> G(0, 6.6, 15), () -> G(0, 5.6, 6.5), () -> G(0, 9, 0), 4);
        pause(1);
        run("hall pose", () -> pose(G(3.5, 9.5, 5.5), G(0, 7, -3)));
        pause(6);
        free();
        cap("Генератор", "Топочные люки", "Уголь можно бросать прямо в топку: ПКМ — кусок, Shift — стопка. Кочегары получают заслуги.");
        tpR(() -> G(0, 5, 6.2), 180, 25);
        hold("coal_block");
        cmd("give @s coal 32");
        pause(2);
        run("look stoker", () -> pose(G(1.8, 6.4, 7.4), G(0, 5.5, 4)));
        useOn(() -> GB(0, 5, 4));
        pause(1.5);
        useOn(() -> GB(0, 5, 4));
        pause(4);
        free();
        // --- пульт
        cap("Генератор", "Пульт", "Манометр износа, рычаги режимов, паровые ядра, резервный котёл и гудок. Режим меняет распорядитель.");
        tpR(() -> G(0, 5, -4.6), 180, 12);
        run("gen", com.frostcity.client.GeneratorScreen::open);
        pause(5);
        cap("Генератор", "Перегрузка", "Режим 4 даёт больше тепла, но стрелка износа ползёт к красной зоне. На 100% — авария.");
        run("overdrive", () -> { if (mc().screen instanceof com.frostcity.client.GeneratorScreen s) s.press(103); });
        cmd("city speed 4000");
        pause(8);
        cmd("city speed 1");
        closeScreen();
        // --- авария и ремонт
        cmd("city generator accident");
        pause(1);
        cap("Генератор", "Авария", "Сорвало вентили — свистит пар, тепла втрое меньше. Вентили подсвечены искрами у всех на экране.");
        run("valve pose", () -> pose(G(2.5, 8, 6.5), G(5, 6.3, 5)));
        pause(7);
        free();
        cap("Генератор", "Ремонт", "Железный слиток в руку и ПКМ по вентилю. Последний вентиль — и тепло возвращается.");
        tpR(() -> G(5, 5, 3.3), 0, 20);
        hold("iron_ingot");
        pause(1.5);
        useOn(() -> GB(5, 6, 5));
        pause(3);
        order("fix rest", () -> {
            City c = City.get(sp().server);
            var l = sp().serverLevel();
            for (long v : new java.util.ArrayList<>(c.gen.valves)) {
                BlockPos b = BlockPos.of(v);
                var st = l.getBlockState(b);
                if (st.hasProperty(com.frostcity.block.GenBlocks.Valve.BROKEN) && st.getValue(com.frostcity.block.GenBlocks.Valve.BROKEN)) {
                    c.gen.fix(l, c, sp(), b);
                    l.setBlock(b, st.setValue(com.frostcity.block.GenBlocks.Valve.BROKEN, false), 3);
                }
            }
        });
        pause(4);
        // --- гудок
        cap("Генератор", "Гудок", "Сам гудит в 6:00 и 18:00 на смену, трижды — перед бурей. Можно дать гудок с пульта (раз в минуту).");
        run("top", () -> pose(G(30, 30, 40), G(0, 40, 0)));
        cmd("city generator horn");
        pause(6);
        free();
        // --- слой тепла
        cap("Карта", "Слой тепла", "На карте города переключатель «Слой: тепло»: синие районы мёрзнут, оранжевые в тепле.");
        run("map", ClientState::openMap);
        pause(2);
        run("heat", () -> com.frostcity.client.MapScreen.heatLayer = true);
        pause(6);
        closeScreen();
        // --- пауза
        cap("Сезон", "Пауза", "Если нужно — админ останавливает время для всех и потом продолжает.");
        cmd("city season pause");
        pause(5);
        cmd("city season resume");
        pause(3);
        run("end", () -> mark("END_SCRIPT"));
    }
}
