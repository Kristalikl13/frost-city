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
            case "pack11" -> pack11();
            case "pack12" -> pack12();
            case "pack13" -> pack13();
            case "pack14" -> pack14();
            case "pack15" -> pack15();
            case "pack16" -> pack16();
            case "pack17" -> pack17();
            case "pack18" -> pack18();
            case "pack19" -> pack19();
            case "pack20" -> pack20();
            case "pack21" -> pack21();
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

    /** Пакет 21: идеи 1–10 и 22–30 — трамвай, стройка в лесах, завал, рост района ввысь, гаснущие окна, стража, суд, газета. */
    static void pack21() {
        mode("survival");
        tough();
        cmd("time set 13000", "weather clear", "gamerule doDaylightCycle false", "city weather 0");
        until("prep", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).founded && !Builder.busy())), 240);
        until("tram", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).urb.tram && !Builder.busy())), 120);
        run("no screen", () -> { if (mc().screen != null) mc().setScreen(null); });
        run("center", () -> { City c = city(); if (c != null) C = c.center; mark("CENTER " + C); });
        run("main", () -> { slow(); mark("MAIN_START|" + Film.SLOW); });
        mode("spectator");
        cap("Город", "Надземный трамвай", "Кольцо над крышами между первым и вторым кругом, шесть станций с лестницами.");
        move(() -> G(70, 40, 0), () -> G(0, 40, 70), () -> G(0, 26, 0), 12);
        run("tram close", () -> pose(G(51 * Math.cos(0.4) + 6, 30, 51 * Math.sin(0.4) + 6), G(51 * Math.cos(0.7), 26, 51 * Math.sin(0.7))));
        pause(6);
        // стройка в лесах на клетке четвёртого кольца
        final int[] tq = new int[2];
        run("build", () -> onServer(() -> {
            City c = City.get(sp().server);
            for (City.Tile t : c.tiles.values()) if (Hex.dist(t.q, t.r) == 4 && t.state == City.TState.ICE && t.dep == com.frostcity.city.Dep.NONE) {
                t.state = City.TState.CLEAR; t.prepared = true;
                Builder.breakNow(sp().serverLevel(), c, t);
                c.stock[com.frostcity.city.Res.HEATSTAMPS.ordinal()] += 500; c.stock[com.frostcity.city.Res.PREFABS.ordinal()] += 500;
                c.build(sp(), t, com.frostcity.city.DType.HOUSING);
                tq[0] = t.q; tq[1] = t.r;
                mark("BUILD " + t.q + ":" + t.r);
                break;
            }
            return null;
        }));
        until("scaf", () -> Boolean.TRUE.equals(onServer(() -> !Builder.busy())), 60);
        cap("Город", "Живая стройка", "Леса, башенный кран, строители у лесов.");
        run("look build", () -> { double x = 30 * tq[0], z = 34 * tq[1] + 17 * tq[0]; pose(G(x + 26, 22, z + 26), G(x, 8, z)); });
        pause(8);
        // завал на соседней клетке
        run("rubble", () -> onServer(() -> {
            City c = City.get(sp().server);
            for (City.Tile t : c.tiles.values()) if (Hex.dist(t.q, t.r) == 4 && t.state == City.TState.ICE && t.dep == com.frostcity.city.Dep.NONE && Hex.dist(t.q - tq[0], t.r - tq[1]) == 1) {
                Builder.breakNow(sp().serverLevel(), c, t);
                t.state = City.TState.CLEAR;
                com.frostcity.city.Urban.rubble(c, sp().serverLevel(), t);
                tq[0] = t.q; tq[1] = t.r;
                break;
            }
            return null;
        }));
        cap("Город", "Завал после сноса", "Новая стройка разберёт его и вернёт префабы.");
        run("look rubble", () -> { double x = 30 * tq[0], z = 34 * tq[1] + 17 * tq[0]; pose(G(x + 20, 14, z + 20), G(x, 1, z)); });
        pause(6);
        // рост района ввысь
        run("grow", () -> onServer(() -> { City c = City.get(sp().server); c.urb.weekly(c, sp().serverLevel()); return null; }));
        until("grown", () -> Boolean.TRUE.equals(onServer(() -> !Builder.busy())), 90);
        cap("Город", "Район растёт ввысь", "Большой жилой район перестраивает старые дома в высокие.");
        run("look tall", () -> onServer(() -> {
            City c = City.get(sp().server);
            for (City.Tile t : c.tiles.values()) if (t.tall) { mark("TALL " + t.q + ":" + t.r); tq[0] = t.q; tq[1] = t.r; break; }
            return null;
        }));
        run("pose tall", () -> { double x = 30 * tq[0], z = 34 * tq[1] + 17 * tq[0]; pose(G(x + 40, 30, z + 40), G(x, 18, z)); });
        pause(8);
        // гаснущие окна
        cap("Город", "Гаснут окна", "Угля нет — окна кварталов гаснут, город темнеет на глазах.");
        run("dark", () -> onServer(() -> { City c = City.get(sp().server); c.stock[com.frostcity.city.Res.FUEL.ordinal()] = 0; return null; }));
        cmd("time set 16000");
        run("over", () -> pose(G(90, 50, 60), G(0, 15, 0)));
        pause(16);
        run("light", () -> onServer(() -> { City c = City.get(sp().server); c.stock[com.frostcity.city.Res.FUEL.ordinal()] = 20000; return null; }));
        pause(10);
        // стража и комендантский час
        mode("survival");
        run("laws", () -> onServer(() -> {
            City c = City.get(sp().server);
            c.soc.laws.put("Порядок", com.frostcity.city.Law.WATCH);
            c.soc.laws.put("Суд", com.frostcity.city.Law.TRIBUNAL);
            c.civ.weekly(c, sp().server);
            c.civ.weekly(c, sp().server);
            return null;
        }));
        cmd("time set 6000");
        tpR(() -> G(4, 1, 20), 200, 5);
        cap("Общество", "Городская стража", "При законе «Городская стража» по улицам ходят патрули и ловят карманников.");
        pause(14);
        cap("Общество", "Газета и требования", "В планшете: «Вести Предела», требования фракций со сроком, моя репутация.");
        run("tablet", com.frostcity.client.Tablet::open);
        pause(2);
        tabletTab(8);
        pause(8);
        closeScreen();
        cap("Общество", "Трибунал", "Распорядитель сажает нарушителя в камеру под площадью.");
        cmd("city jail " + "@s" + " 1 нарушение порядка");
        pause(8);
        free();
    }

    /** Пакет 20: места Пустоши вблизи (для съёмки каждое переносим поближе к кратеру). */
    static void pack20() {
        mode("spectator");
        tough();
        cmd("time set 5000", "weather clear", "gamerule doDaylightCycle false", "city weather 1");
        until("prep", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).founded && !Builder.busy())), 240);
        run("no screen", () -> { if (mc().screen != null) mc().setScreen(null); });
        run("center", () -> { City c = city(); if (c != null) C = c.center; mark("CENTER " + C); });
        run("main", () -> { slow(); mark("MAIN_START|" + Film.SLOW); });
        hud(false);
        run("hide", () -> mc().options.hideGui = true);
        com.frostcity.city.Wastes.Kind[] kinds = com.frostcity.city.Wastes.Kind.values();
        final int[][] at = new int[kinds.length][];
        for (int k = 0; k < kinds.length; k++) {
            final int kk = k;
            final double a = Math.toRadians(20 + k * 45);
            final int sx = (int) (Math.cos(a) * 330), sz = (int) (Math.sin(a) * 330);
            tpR(() -> G(sx * 0.85, 60, sz * 0.85), 0, 30);
            run("place" + k, () -> onServer(() -> {
                City c = City.get(sp().server);
                for (com.frostcity.city.Wastes.Site st : c.wastes.sites)
                    if (st.kind == kinds[kk]) {
                        st.x = c.center.getX() + sx; st.z = c.center.getZ() + sz; st.y = 0;
                        Builder.placeSite(sp().serverLevel(), c, st, false);
                        mark("SITE " + st.kind + " " + st.x + " " + st.z);
                        break;
                    }
                return null;
            }));
            until("built" + k, () -> Boolean.TRUE.equals(onServer(() -> !Builder.busy())), 60);
            run("where" + k, () -> onServer(() -> {
                for (com.frostcity.city.Wastes.Site st : City.get(sp().server).wastes.sites)
                    if (st.kind == kinds[kk]) { at[kk] = new int[]{st.x, st.y, st.z}; break; }
                return null;
            }));
            cap("Пустошь", kinds[k].ru, "");
            run("look" + k, () -> {
                int[] w = at[kk];
                double ca = Math.cos(a + 0.6), sa = Math.sin(a + 0.6);
                pose(v(w[0] + ca * 30, w[1] + 17, w[2] + sa * 30), v(w[0], w[1] + 3, w[2]));
            });
            pause(6);
        }
        run("show", () -> mc().options.hideGui = false);
        free();
    }

    /** Пакет 19: облёт большого города (три кольца) — орбита в сумерках, проспекты с теплотрассами, ночь, вид из пустоши. */
    static void pack19() {
        mode("spectator");
        tough();
        cmd("time set 12700", "weather clear", "gamerule doDaylightCycle false", "city weather 0");
        until("prep", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).founded && !Builder.busy())), 240);
        run("no screen", () -> { if (mc().screen != null) mc().setScreen(null); });
        run("center", () -> { City c = city(); if (c != null) C = c.center; mark("CENTER " + C); });
        run("main", () -> { slow(); mark("MAIN_START|" + Film.SLOW); });
        hud(false);
        run("hide", () -> mc().options.hideGui = true);
        tpR(() -> G(0, 60, 110), 180, 25);
        pause(10);
        cap("Город", "Предел", "");
        for (int k = 0; k < 4; k++) {
            final double a0 = Math.PI / 2 + k * Math.PI / 2, a1 = a0 + Math.PI / 2;
            move(() -> G(Math.cos(a0) * 110, 58, Math.sin(a0) * 110), () -> G(Math.cos(a1) * 110, 58, Math.sin(a1) * 110), () -> G(0, 25, 0), 9);
        }
        cap("Город", "Проспекты", "");
        move(() -> G(10, 30, 125), () -> G(5, 24, 38), () -> G(0, 30, 0), 14);
        move(() -> G(105, 32, 60), () -> G(38, 24, 22), () -> G(0, 35, 0), 14);
        cap("Город", "Генератор", "");
        move(() -> G(30, 40, 30), () -> G(-30, 75, 20), () -> G(0, 60, 0), 10);
        cap("Город", "Ночь", "");
        cmd("time set 17500");
        pause(2);
        move(() -> G(-110, 50, -20), () -> G(-60, 30, 80), () -> G(0, 20, 0), 12);
        cmd("city weather 3", "weather rain");
        run("snow", () -> pose(G(12, 2, 50), G(0, 40, 0)));
        pause(8);
        cmd("city weather 0", "weather clear", "time set 13000");
        cap("Пустошь", "Вид с гребня", "");
        run("rim", () -> {
            double a = Math.atan2(17, 30) + Math.PI, r = 250;
            int x = C.getX() + (int) (Math.cos(a) * r), z = C.getZ() + (int) (Math.sin(a) * r);
            int gy = srvGround(x, z);
            pose(v(x, gy + 14, z), v(C.getX(), C.getY() + 20, C.getZ()));
        });
        pause(9);
        run("show", () -> mc().options.hideGui = false);
        free();
    }

    /** Пакет 18: тон картинки — пасмурный день, ясный день, сумерки, ночь; улица, кратер, пустошь. */
    static void pack18() {
        mode("spectator");
        tough();
        cmd("time set 6000", "weather clear", "gamerule doDaylightCycle false", "city weather 1");
        until("prep", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).founded && !Builder.busy())), 240);
        run("no screen", () -> { if (mc().screen != null) mc().setScreen(null); });
        run("center", () -> { City c = city(); if (c != null) C = c.center; mark("CENTER " + C); });
        run("main", () -> { slow(); mark("MAIN_START|" + Film.SLOW); });
        hud(false);
        run("hide", () -> mc().options.hideGui = true);
        String[][] looks = {{"6000", "1", "Пасмурный день"}, {"6000", "0", "Ясный день"}, {"12900", "0", "Сумерки"}, {"18000", "3", "Ночь, снегопад"}};
        for (String[] lk : looks) {
            cmd("time set " + lk[0], "city weather " + lk[1], lk[1].equals("3") ? "weather rain" : "weather clear");
            cap("Тон", lk[2], "");
            run("street", () -> pose(G(14, 2, 32), G(40, 10, 20)));
            pause(5);
            run("over", () -> pose(G(60, 45, 90), G(0, 20, 0)));
            pause(5);
            run("ramp", () -> {
                double a = Math.atan2(17, 30), r = 250;
                int x = C.getX() + (int) (Math.cos(a) * r), z = C.getZ() + (int) (Math.sin(a) * r);
                int gy = srvGround(x, z);
                pose(v(x, gy + 6, z), v(x + Math.cos(a) * 60, gy + 4, z + Math.sin(a) * 60));
            });
            pause(5);
        }
        run("show", () -> mc().options.hideGui = false);
        free();
    }

    /** Пакет 17: находки пустоши вблизи — летим над землёй вдоль съезда, потом смотрим на три разные находки. */
    static void pack17() {
        mode("spectator");
        tough();
        cmd("time set 6500", "weather clear", "gamerule doDaylightCycle false", "city weather 1");
        until("prep", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).founded && !Builder.busy())), 240);
        run("no screen", () -> { if (mc().screen != null) mc().setScreen(null); });
        run("center", () -> { City c = city(); if (c != null) C = c.center; mark("CENTER " + C); });
        run("main", () -> { slow(); mark("MAIN_START|" + Film.SLOW); });
        cap("Пустошь", "Съезд из кратера", "Мощёная колея с фонарями ведёт наверх, в пустошь.");
        for (int k = 0; k < 6; k++) {
            final int kk = k;
            run("road" + k, () -> {
                double r = 190 + kk * 45, a = Math.atan2(17, 30);
                int x = C.getX() + (int) (Math.cos(a) * r), z = C.getZ() + (int) (Math.sin(a) * r);
                int gy = srvGround(x, z);
                pose(v(x - Math.cos(a) * 14, gy + 7, z - Math.sin(a) * 14 + 6), v(x + Math.cos(a) * 30, gy + 2, z + Math.sin(a) * 30));
            });
            pause(4);
        }
        cap("Пустошь", "Находки", "Руины, упавшие трубы, мёртвые деревья, повозки, мачты, гондолы.");
        for (int k = 0; k < 5; k++) {
            final int kk = k;
            run("find" + k, () -> {
                var list = new java.util.ArrayList<>(com.frostcity.world.WildGen.PLACED);
                java.util.Set<Integer> seen = new java.util.HashSet<>();
                int n = 0;
                for (int[] f : list) {
                    if (!seen.add(f[3])) continue;
                    if (n++ == kk) {
                        mark("FIND " + f[3] + " " + f[0] + " " + f[1] + " " + f[2]);
                        pose(v(f[0] + 11, f[1] + 7, f[2] + 11), v(f[0], f[1] + 1, f[2]));
                        return;
                    }
                }
                mark("FIND none " + kk + " of " + list.size());
            });
            pause(6);
        }
        free();
    }

    /** Пакет 16: панорама главного меню — сумерки над кварталами у генератора, и ещё одна ночью в снегопад. */
    static void pack16() {
        mode("spectator");
        tough();
        cmd("time set 12900", "weather clear", "gamerule doDaylightCycle false", "city weather 0");
        until("prep", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).founded && !Builder.busy())), 240);
        run("no screen", () -> { if (mc().screen != null) mc().setScreen(null); });
        run("center", () -> { City c = city(); if (c != null) C = c.center; mark("CENTER " + C); });
        run("main", () -> { slow(); mark("MAIN_START|" + Film.SLOW); });
        hud(false);
        run("hide", () -> mc().options.hideGui = true);
        tpR(() -> G(26, 30, 44), 200, 0);
        pause(14);
        run("pano1", () -> mark("PANO " + mc().grabPanoramixScreenshot(mc().gameDirectory, 1024, 1024).getString()));
        pause(3);
        run("mv", () -> new java.io.File(mc().gameDirectory, "screenshots").renameTo(new java.io.File(mc().gameDirectory, "screenshots_dusk")));
        cmd("time set 18000", "city weather 3", "weather rain");
        tpR(() -> G(-22, 14, 40), 160, -4);
        pause(14);
        run("pano2", () -> mark("PANO " + mc().grabPanoramixScreenshot(mc().gameDirectory, 1024, 1024).getString()));
        pause(3);
        run("mv2", () -> {
            java.io.File a = new java.io.File(mc().gameDirectory, "screenshots"), b = new java.io.File(mc().gameDirectory, "screenshots_dusk");
            java.io.File n = new java.io.File(a, "night"); n.mkdirs();
            for (java.io.File f : a.listFiles()) if (f.isFile()) f.renameTo(new java.io.File(n, f.getName()));
            java.io.File d = new java.io.File(a, "dusk"); d.mkdirs();
            if (b.listFiles() != null) for (java.io.File f : b.listFiles()) f.renameTo(new java.io.File(d, f.getName()));
        });
        run("show", () -> mc().options.hideGui = false);
        free();
    }

    /** Пакет 15: новый интерфейс (HUD, карта, совет, генератор, планшет, панель админа, карта пустоши), находки пустоши. */
    static void pack15() {
        mode("survival");
        tough();
        cmd("time set 13200", "weather clear", "gamerule doDaylightCycle false", "city weather 0");
        until("prep", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).founded && !Builder.busy())), 240);
        run("no screen", () -> { if (mc().screen != null) mc().setScreen(null); });
        run("center", () -> { City c = city(); if (c != null) C = c.center; mark("CENTER " + C); });
        run("main", () -> { slow(); mark("MAIN_START|" + Film.SLOW); });
        tpR(() -> G(4, 1, 19), 180, 5);
        cap("Интерфейс", "Панель города", "Тёмное стекло и сталь, тонкие линии, янтарные акценты.");
        pause(5);
        cap("Интерфейс", "Карта города", "");
        run("map", com.frostcity.client.ClientState::openMap);
        pause(6);
        closeScreen();
        cap("Интерфейс", "Совет", "");
        run("council", com.frostcity.client.ClientState::openCouncil);
        pause(6);
        closeScreen();
        cap("Интерфейс", "Идеи", "");
        run("ideas", () -> mc().setScreen(new com.frostcity.client.IdeasScreen()));
        pause(5);
        closeScreen();
        cap("Интерфейс", "Генератор", "");
        run("gen", com.frostcity.client.GeneratorScreen::open);
        pause(6);
        closeScreen();
        cap("Интерфейс", "Планшет", "");
        run("tablet", com.frostcity.client.Tablet::open);
        pause(5);
        tabletTab(2);
        pause(4);
        closeScreen();
        cap("Интерфейс", "Пустошь", "");
        run("wastes", com.frostcity.client.ClientState::openWastes);
        pause(6);
        closeScreen();
        cap("Интерфейс", "Панель администратора", "");
        run("admin", com.frostcity.client.AdminScreen::open);
        pause(6);
        closeScreen();
        mode("spectator");
        cap("Пустошь", "Находки", "Руины, упавшие трубы, мёртвые деревья, повозки, мачты, гондолы.");
        tpR(() -> G(260, 40, 150), 60, 25);
        move(() -> G(260, 40, 150), () -> G(420, 45, 245), () -> G(560, 20, 330), 25);
        move(() -> G(420, 45, 245), () -> G(400, 45, 420), () -> G(380, 20, 560), 25);
        free();
    }

    /** Пакет 14: пролог-кино (ближние кадры), пустошь низко над землёй, буря в пустоши. */
    static void pack14() {
        mode("spectator");
        tough();
        cmd("time set 12800", "weather clear", "gamerule doDaylightCycle false", "city weather 0");
        until("prep", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).founded && !Builder.busy())), 240);
        run("no screen", () -> { if (mc().screen != null) mc().setScreen(null); });
        run("center", () -> { City c = city(); if (c != null) C = c.center; mark("CENTER " + C); });
        run("main", () -> { slow(); mark("MAIN_START|" + Film.SLOW); });
        tpR(() -> G(4, 1, 17), 180, 0);
        pause(4);
        cap("Пролог", "Кино", "Сюжетные кадры кратера с крупными титрами.");
        cmd("city intro");
        pause(40);
        closeScreen();
        cap("Пустошь", "Низко над снегом", "Застругии, низины, трещины, хребты — вдоль съезда наружу.");
        tpR(() -> G(150, 80, 85), 60, 10);
        move(() -> G(150, 80, 85), () -> G(300, 100, 170), () -> G(500, 80, 290), 25);
        move(() -> G(300, 100, 170), () -> G(420, 105, 240), () -> G(600, 70, 340), 25);
        run("hill", () -> pose(G(420, 105, 240), G(380, 85, 420)));
        pause(6);
        cap("Пустошь", "Буря", "За городом метёт сильнее всего.");
        cmd("city storm 2 1");
        pause(10);
        cmd("city storm 0 0", "city weather 2");
        cap("Пустошь", "Туман в пустоши", "");
        pause(8);
        cmd("city weather 0");
        free();
    }

    /** Пакет 13: пролог-кино, карта Пустоши с рельефом, облёт кратера вблизи, вылет в пустошь. */
    static void pack13() {
        mode("spectator");
        tough();
        cmd("time set 13000", "weather clear", "gamerule doDaylightCycle false", "city weather 0");
        until("prep", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).founded && !Builder.busy())), 240);
        run("no screen", () -> { if (mc().screen != null) mc().setScreen(null); });
        run("center", () -> { City c = city(); if (c != null) C = c.center; mark("CENTER " + C); });
        run("main", () -> { slow(); mark("MAIN_START|" + Film.SLOW); });
        hud(false);
        tpR(() -> G(4, 1, 17), 180, 0);
        cap("Пролог", "Кино вместо картинок", "Пролог снят прямо в мире: кратер, генератор, улицы — крупные титры поверх живых кадров.");
        cmd("city intro");
        pause(80);
        closeScreen();
        cap("Пустошь", "Карта Пустоши", "Рельеф с горизонталями, области с именами, изморозь над неразведанным.");
        run("wastes", com.frostcity.client.ClientState::openWastes);
        pause(8);
        closeScreen();
        cap("Город", "Облёт", "Кратер сверху, ближе к домам.");
        tpR(() -> G(90, 70, 60), 230, 25);
        move(() -> G(90, 70, 60), () -> G(-70, 62, 85), () -> G(0, 20, 0), 12);
        move(() -> G(-70, 62, 85), () -> G(-95, 55, -50), () -> G(0, 20, 0), 10);
        cap("Пустошь", "Вылет из кратера", "Медленно над съездом наружу: стена кратера, застругии, хребты.");
        tpR(() -> G(120, 90, 68), 60, 10);
        move(() -> G(120, 90, 68), () -> G(330, 120, 187), () -> G(700, 100, 400), 30);
        move(() -> G(330, 120, 187), () -> G(560, 135, 318), () -> G(900, 90, 500), 30);
        run("look back", () -> pose(G(560, 135, 318), G(0, 40, 0)));
        pause(8);
        free();
    }

    /** Пакет 12: большой город в кратере при создании мира, рельеф пустоши, погода. */
    static void pack12() {
        mode("spectator");
        tough();
        cmd("time set 12600", "weather clear", "gamerule doDaylightCycle false", "city weather 0");
        until("prep", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).founded && !Builder.busy())), 240);
        run("no screen", () -> { if (mc().screen != null) mc().setScreen(null); });
        run("center", () -> { City c = city(); if (c != null) C = c.center; mark("CENTER " + C); });
        run("main", () -> { slow(); mark("MAIN_START|" + Film.SLOW); });
        hud(false);
        cap("Город", "Кратер", "Старый город стоит сразу при создании мира: генератор в центре, два кольца районов, дальше лёд.");
        tpR(() -> G(150, 95, 150), 135, 30);
        pause(4);
        move(() -> G(150, 95, 150), () -> G(-60, 80, 190), () -> G(0, 30, 0), 10);
        cap("Город", "Генератор", "Корона генератора со светящимся ядром видна из любой точки кратера.");
        move(() -> G(40, 70, 40), () -> G(28, 52, -30), () -> G(0, 55, 0), 8);
        cap("Город", "Улицы", "Плотные кварталы: доходные дома, каре со двором, высотки с переходами, теплицы, цеха.");
        run("street1", () -> pose(G(14, 1, 32), G(40, 10, 20)));
        pause(6);
        run("street2", () -> pose(G(-15, 1, -30), G(-40, 12, -20)));
        pause(6);
        run("street3", () -> pose(G(45, 1, 0), G(60, 14, 40)));
        pause(6);
        cap("Город", "Сумерки", "Вечером окна загораются, улицы — в цепочках фонарей.");
        cmd("time set 13800");
        move(() -> G(-90, 40, 90), () -> G(90, 40, 90), () -> G(0, 10, 0), 10);
        cap("Погода", "Снегопад", "Густой снег: видимость падает, цвета глохнут.");
        cmd("city weather 3", "weather rain");
        run("snow pose", () -> pose(G(10, 2, 60), G(0, 30, 0)));
        pause(7);
        cap("Погода", "Туман", "Туман: видно на пару кварталов.");
        cmd("city weather 2", "weather clear");
        pause(7);
        cap("Погода", "Пасмурно", "Пасмурный день — серо и холодно, но далеко видно.");
        cmd("city weather 1", "time set 6000");
        run("over pose", () -> pose(G(-40, 30, 70), G(0, 20, 0)));
        pause(6);
        cmd("city weather 0");
        cap("Пустошь", "Край кратера", "Террасная стена кратера и съезды вдоль главных проспектов.");
        tpR(() -> G(200, 112, 140), 230, 20);
        run("rim pose", () -> pose(G(200, 112, 140), G(0, 40, 0)));
        pause(7);
        cap("Пустошь", "Снежная пустыня", "За кратером — застругии, низины, хребты и трещины.");
        tpR(() -> G(420, 140, 300), 45, 15);
        run("waste1", () -> pose(G(420, 140, 300), G(700, 90, 500)));
        pause(9);
        tpR(() -> G(-380, 150, -260), 225, 15);
        run("waste2", () -> pose(G(-380, 150, -260), G(-650, 90, -480)));
        pause(9);
        tpR(() -> G(300, 160, -400), 135, 20);
        run("waste3", () -> pose(G(300, 160, -400), G(520, 80, -650)));
        pause(9);
        free();
    }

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

    // ================================================================== пакет 11: жизнь улиц, выживание, Пустошь
    static Vec3 V3;
    static BlockPos B1, B2;
    static int CAVE = -1;

    static com.frostcity.people.Citizen first(int role) {
        var l = mc().level;
        com.frostcity.people.Citizen best = null;
        double bd = 1e18;
        for (var e : l.getEntitiesOfClass(com.frostcity.people.Citizen.class, mc().player.getBoundingBox().inflate(80))) {
            if (e.role() != role) continue;
            double d = e.distanceToSqr(mc().player);
            if (d < bd) { bd = d; best = e; }
        }
        return best;
    }

    static void look(int role, double dist) {
        run("look " + role, () -> { var e = first(role); if (e != null) airPose(e.position(), dist); else mark("NO ROLE " + role); });
    }

    static void pack11() {
        mode("creative");
        tough();
        cmd("time set 23400", "weather clear", "gamerule doDaylightCycle true", "city budget 60000");
        until("prep", () -> Boolean.TRUE.equals(onServer(() -> City.get(sp().server).founded && !Builder.busy() && City.get(sp().server).season.live())), 240);
        run("no screen", () -> { if (mc().screen != null) mc().setScreen(null); });
        run("center", () -> { City c = city(); if (c != null) C = c.center; mark("CENTER " + C); });
        order("steward", () -> { City c = City.get(sp().server); c.steward = sp().getUUID(); c.stewardName = sp().getGameProfile().getName(); c.pop = Math.max(c.pop, 9000); });
        run("main", () -> { slow(); mark("MAIN_START|" + Film.SLOW); });
        hud(true);
        // --- смена
        tpR(() -> G(10, 1, 28), 160, 10);
        cap("Улицы", "Утренняя смена", "На рассвете гудит генератор — рабочие с кирками, лопатами и вёдрами идут в цеха. Вечером — обратно домой.");
        pause(10);
        look(com.frostcity.people.Citizen.WORKER, 7);
        pause(6);
        free();
        // --- очередь
        cmd("time set 5200");
        cap("Улицы", "Очередь за пайком", "В обед и вечером у площади выстраивается очередь. Чем сильнее голод — тем она длиннее. Первый получает хлеб и уходит.");
        tpR(() -> G(Math.cos(3.6) * 27, 1, Math.sin(3.6) * 27), (float) Math.toDegrees(Math.atan2(Math.cos(3.6), -Math.sin(3.6))), 10);
        pause(8);
        look(com.frostcity.people.Citizen.QUEUE, 6);
        pause(7);
        free();
        // --- жители с поручениями
        cap("Улицы", "Жители с поручениями", "У площади стоят люди со своей бедой: Мирон-кочегар, вдова Агата, мальчишка Тимоша… Каждую неделю — новое поручение.");
        look(com.frostcity.people.Citizen.NAMED, 4);
        pause(6);
        hold("coal");
        cmd("give @s coal 64");
        order("talk", () -> {
            var l = sp().serverLevel();
            City c = City.get(sp().server);
            for (var e : l.getEntitiesOfClass(com.frostcity.people.Citizen.class, sp().getBoundingBox().inflate(120))) if (e.role() == com.frostcity.people.Citizen.NAMED && e.named == 0) {
                sp().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL, 40));
                com.frostcity.people.Named.talk(c, e, sp());
            }
        });
        pause(3);
        run("tab", com.frostcity.client.Tablet::open);
        pause(5);
        closeScreen();
        free();
        // --- больные, дети, старики
        order("sick", () -> { City c = City.get(sp().server); c.trouble[3] = 70; });
        cap("Улицы", "Дети, старики и больные", "Дети ниже ростом и бегают, старики сутулятся. Когда в городе болезни — больные кутаются и кашляют. Еда или шерсть — и он дойдёт до лазарета.");
        tpR(() -> G(14, 1, -26), 20, 10);
        pause(10);
        look(com.frostcity.people.Citizen.SICK, 3.5);
        pause(6);
        free();
        // --- похороны
        cap("Улицы", "Похороны", "Если за неделю умерли люди — процессия с фонарями и свечами идёт от генератора к краю льда. Гудит генератор.");
        order("funeral", () -> com.frostcity.people.People.funeral(sp().serverLevel(), City.get(sp().server), 14));
        pause(4);
        look(com.frostcity.people.Citizen.MOURNER, 7);
        pause(8);
        free();
        // --- карманник
        order("crime", () -> { City c = City.get(sp().server); c.trouble[4] = 80; });
        mode("survival");
        tough();
        cmd("give @s frostcity:heatstamp 12");
        cap("Улицы", "Карманник", "Когда растёт преступность, к игроку со спины подкрадывается вор и тащит теплоталоны. Догони и ударь — украденное вернётся.");
        order("thief", () -> com.frostcity.people.People.thief(sp().serverLevel(), City.get(sp().server), sp()));
        cam(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        pause(9);
        order("catch", () -> { var l = sp().serverLevel(); for (var e : l.getEntitiesOfClass(com.frostcity.people.Citizen.class, sp().getBoundingBox().inflate(40))) if (e.role() == com.frostcity.people.Citizen.THIEF) com.frostcity.people.People.caught(e, sp()); });
        pause(4);
        cam(net.minecraft.client.CameraType.FIRST_PERSON);
        // --- у огня ночью
        cmd("time set 15000");
        cap("Улицы", "У огня", "Ночью и в бурю люди сбиваются у костров и жаровен, тянут ладони к огню.");
        order("fire", () -> {
            var l = sp().serverLevel();
            BlockPos b = sp().blockPosition().offset(4, 0, 0);
            B1 = b;
            l.setBlock(b.below(), net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState(), 3);
            l.setBlock(b, net.minecraft.world.level.block.Blocks.CAMPFIRE.defaultBlockState(), 3);
            com.frostcity.people.People.SCANNED.clear();
        });
        until("huddle", () -> first(com.frostcity.people.Citizen.HUDDLE) != null, 40);
        run("fire cam", () -> airPose(Vec3.atBottomCenterOf(B1), 4.5));
        pause(8);
        free();
        // --- снаряжение
        mode("creative");
        cmd("time set 3000");
        cap("Выживание", "Снаряжение", "Ушанка с очками (снег не слепит), валенки с кошками, снегоступы, лыжи, ледоруб, грелка, горячий чай и похлёбка, бинты и мазь.");
        cmd("item replace entity @s armor.head with frostcity:ushanka_goggles", "item replace entity @s armor.chest with frostcity:tulup",
                "item replace entity @s armor.legs with frostcity:vatniki", "item replace entity @s armor.feet with frostcity:skis");
        cmd("give @s frostcity:hot_stew 4", "give @s frostcity:handwarmer", "give @s frostcity:bandage 8", "give @s frostcity:frost_ointment 2", "give @s frostcity:ice_axe", "give @s frostcity:brazier", "give @s frostcity:tent");
        run("inv", () -> mc().setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc().player)));
        pause(6);
        closeScreen();
        cam(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        pause(4);
        cam(net.minecraft.client.CameraType.FIRST_PERSON);
        cap("Выживание", "Горячая похлёбка", "Еда с огня сразу греет тело и даёт «Согрет» на несколько минут.");
        order("eat", () -> { var s = new net.minecraft.world.item.ItemStack(com.frostcity.Reg.HOT_STEW.get()); s.getItem().finishUsingItem(s, sp().level(), sp()); });
        pause(5);
        // --- Пустошь
        cap("Пустошь", "Лагерь", "Палатка — убежище от ветра и точка возрождения. Переносная жаровня греет как костёр, Shift+ПКМ — сложить.");
        tpR(() -> G(170, 1, 120), 200, 10);
        order("camp", () -> {
            var l = sp().serverLevel();
            BlockPos b = sp().blockPosition();
            int y = srvGround(b.getX() + 3, b.getZ() - 3);
            l.setBlock(new BlockPos(b.getX() + 3, y, b.getZ() - 3), com.frostcity.Reg.TENT.get().defaultBlockState(), 3);
            int y2 = srvGround(b.getX() + 1, b.getZ() - 5);
            l.setBlock(new BlockPos(b.getX() + 1, y2, b.getZ() - 5), com.frostcity.Reg.BRAZIER.get().defaultBlockState().setValue(com.frostcity.survival.Camp.Brazier.LIT, true), 3);
            B2 = new BlockPos(b.getX() + 2, y, b.getZ() - 4);
        });
        pause(2);
        run("camp cam", () -> airPose(Vec3.atBottomCenterOf(B2), 5));
        pause(7);
        free();
        cap("Пустошь", "Находки под снегом", "За городом из-под снега торчат вмёрзшие ящики: уголь, еда, железо, бинты, теплоталоны.");
        order("crate", () -> { sp().getPersistentData().remove("fc_find"); B1 = com.frostcity.city.Wilds.find(sp().serverLevel(), sp()); });
        pause(2);
        run("crate cam", () -> { if (B1 != null) airPose(Vec3.atBottomCenterOf(B1), 3.5); });
        pause(6);
        free();
        cap("Пустошь", "Волки", "Ночью и в бурю на Пустоши охотятся стаи голодных волков и белые медведи.");
        order("wolves", () -> com.frostcity.city.Wilds.pack(sp().serverLevel(), sp(), false));
        cam(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        pause(7);
        cam(net.minecraft.client.CameraType.FIRST_PERSON);
        order("kill", () -> { for (var m : sp().serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, sp().getBoundingBox().inflate(60), e -> e.getTags().contains("frostcity_wild"))) m.discard(); });
        // --- нарты
        cap("Пустошь", "Нарты", "Сани на полозьях: по снегу и льду летят как лодка по льду, по камню — еле ползут. Двое седоков.");
        order("sled", () -> {
            var s = com.frostcity.Reg.SLED.get().create(sp().serverLevel());
            s.moveTo(sp().getX() + 2, sp().getY() + 0.5, sp().getZ(), sp().getYRot(), 0);
            sp().serverLevel().addFreshEntity(s);
            sp().startRiding(s, true);
        });
        cam(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        for (int i = 0; i < 12; i++) {
            run("push", () -> { var v = mc().player.getVehicle(); if (v != null) { Vec3 f = Vec3.directionFromRotation(0, v.getYRot()); v.setDeltaMovement(f.scale(0.55).add(0, v.getDeltaMovement().y, 0)); } });
            pause(0.5);
        }
        run("off", () -> { if (mc().player.getVehicle() != null) mc().player.stopRiding(); });
        cam(net.minecraft.client.CameraType.FIRST_PERSON);
        // --- канатная дорога
        cap("Пустошь", "Канатная дорога", "Стальной трос между опорами (до 160 блоков). ПКМ по опоре пустой рукой — и едешь в люльке над снегом.");
        order("pylons", () -> {
            var l = sp().serverLevel();
            BlockPos o = sp().blockPosition();
            int y1 = srvGround(o.getX(), o.getZ() + 4) + 10, y2 = srvGround(o.getX() + 60, o.getZ() + 4) + 4;
            B1 = new BlockPos(o.getX(), y1, o.getZ() + 4);
            B2 = new BlockPos(o.getX() + 60, y2, o.getZ() + 4);
            for (int y = srvGround(o.getX(), o.getZ() + 4); y < y1; y++) l.setBlock(new BlockPos(o.getX(), y, o.getZ() + 4), net.minecraft.world.level.block.Blocks.SPRUCE_LOG.defaultBlockState(), 3);
            for (int y = srvGround(o.getX() + 60, o.getZ() + 4); y < y2; y++) l.setBlock(new BlockPos(o.getX() + 60, y, o.getZ() + 4), net.minecraft.world.level.block.Blocks.SPRUCE_LOG.defaultBlockState(), 3);
            l.setBlock(B1, com.frostcity.Reg.PYLON.get().defaultBlockState(), 3);
            l.setBlock(B2, com.frostcity.Reg.PYLON.get().defaultBlockState(), 3);
            City c = City.get(sp().server);
            c.ropes.add(new long[]{B1.asLong(), B2.asLong()});
            com.frostcity.wild.Zip.sync(sp().server);
            sp().teleportTo(B1.getX() + 0.5, B1.getY() + 1, B1.getZ() - 0.5);
        });
        pause(2);
        run("rope cam", () -> pose(Vec3.atCenterOf(B1).add(-8, 4, -14), Vec3.atCenterOf(B1).add(30, -3, 0)));
        pause(4);
        order("ride", () -> { sp().setYRot(-90); com.frostcity.wild.Zip.ride(sp(), B1); });
        free();
        cam(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        pause(9);
        cam(net.minecraft.client.CameraType.FIRST_PERSON);
        // --- ледяная пещера
        cap("Пустошь", "Ледяная пещера", "Новое место Пустоши: грот из голубого льда, сосульки, вмёрзшие ящики и дневник путника. Даёт паровые ядра.");
        order("cave", () -> {
            City c = City.get(sp().server);
            for (var s : c.wastes.sites) if (s.kind == com.frostcity.city.Wastes.Kind.ICE_CAVE) { s.known = true; CAVE = s.id; break; }
            c.setDirty();
        });
        until("cave placed", () -> Boolean.TRUE.equals(onServer(() -> { var s = City.get(sp().server).wastes.site(CAVE); return s != null && s.placed && !Builder.busy(); })), 120);
        tpR(() -> { var s = city().wastes.site(CAVE); return v(s.x + 0.5, s.y + 1.2, s.z + 9.5); }, 180, 5);
        pause(3);
        run("cave cam", () -> { var s = city().wastes.site(CAVE); pose(v(s.x + 4.5, s.y + 4.5, s.z + 4), v(s.x - 3, s.y + 1.5, s.z - 3)); });
        pause(7);
        free();
        // --- огни второго города
        cmd("time set 17000");
        cap("Пустошь", "Огни на горизонте", "Далеко от города ночью на северо-востоке видно зарево. Там, во льдах, горит чужой генератор…");
        tpR(() -> G(40, 1, -320), 165, -2);
        pause(8);
        // --- караван и метеостанция
        cmd("time set 6000");
        cap("Город", "Караван Гильдии", "Раз в несколько дней на площадь приходит караван с ламами. Торговец меняет уголь, железо, хлеб, кожу и шерсть на теплоталоны.");
        cmd("city caravan come");
        tpR(() -> G(Math.cos(0.8) * 30, 1, Math.sin(0.8) * 30), (float) Math.toDegrees(Math.atan2(Math.cos(0.8), -Math.sin(0.8))), 10);
        until("trader", () -> first(com.frostcity.people.Citizen.TRADER) != null, 30);
        look(com.frostcity.people.Citizen.TRADER, 5);
        pause(6);
        free();
        order("trade", () -> com.frostcity.city.Wilds.trade(City.get(sp().server), sp(), -1));
        run("tab2", com.frostcity.client.Tablet::open);
        pause(5);
        closeScreen();
        cap("Город", "Метеостанция", "Поставь метеостанцию в городе — на панели появится прогноз бурь по барометру.");
        order("station", () -> { var l = sp().serverLevel(); BlockPos b = sp().blockPosition().offset(2, 0, 2); l.setBlock(b, com.frostcity.Reg.STATION.get().defaultBlockState(), 3); City c = City.get(sp().server); c.stations.add(b.asLong()); B1 = b; });
        pause(2);
        run("st cam", () -> airPose(Vec3.atBottomCenterOf(B1), 3));
        pause(6);
        free();
        run("end", () -> mark("END_SCRIPT"));
    }
}
