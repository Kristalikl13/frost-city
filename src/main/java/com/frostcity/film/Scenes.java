package com.frostcity.film;

import com.frostcity.city.Builder;
import com.frostcity.city.City;
import com.frostcity.city.DType;
import com.frostcity.city.Dep;
import com.frostcity.city.Hex;
import com.frostcity.client.ClientState;
import com.frostcity.client.MapScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import static com.frostcity.film.Film.Api.*;

/** Сценарии автосъёмки. pack1 — основание города, ледолом, стройка районов, холод, склад, неделя. */
final class Scenes {
    private Scenes() {}

    static void build(String m) {
        switch (m) {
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

    // ================================================================== пакет 1
    static void pack1() {
        mode("creative");
        tough();
        cmd("time set 5000", "weather clear", "city budget 40000", "city weeklength 1440");
        pause(1);
        run("found", () -> {
            var p = mc().player;
            mc().player.connection.sendCommand("city found 3");
        });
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
        run("main", () -> { slow(); mark("MAIN_START|" + Film.SLOW); });

        // 1. Пролог — облёт всего города
        cap("Пролог", "Город Стужи", "Вечная зима. Посреди векового льда горит генератор — последнее тепло. Вокруг него — город на гексах.");
        orbit(() -> tileC(0, 0, 0), 150, 95, 200, 280, 16);
        cap("Генератор", "Сердце города", "Угольная башня: четыре пандуса подачи угля, огненный барабан, тепломагистрали к районам.");
        orbit(() -> tileC(0, 0, 14), 46, 16, 20, 120, 14);
        cap("Стартовый город", "Первое кольцо", "Три жилых квартала, теплицы, угольная шахта и одна расчищенная клетка. Дальше — лёд и залежи под ним.");
        move(() -> tileC(1, -1, 40).add(30, 0, 30), () -> tileC(-1, 1, 30).add(-10, 0, 20), () -> tileC(0, 0, 6), 14);

        // 2. Улицы жилого квартала
        cap("Жилой район", "Доходные дома", "Кирпич, тёплый свет окон, дым из труб, переходы между домами. Клетка — 30×34 метра, у каждой своя мостовая.");
        move(() -> tileC(1, 0, 3).add(-16, 0, -12), () -> tileC(1, 0, 3).add(12, 0, 8), () -> tileC(1, 0, 10), 12);

        // 3. Карта
        cap("Карта", "Стол распорядителя", "Карта города (клавиша M): лёд, залежи, районы, стройки. Приказы отдаёт распорядитель — его выбирают игроки.");
        run("map", () -> { ClientState.openMap(); });
        pause(3);
        run("sel", () -> { if (mc().screen instanceof MapScreen s) s.select(T_HOUSE[0], T_HOUSE[1]); });
        pause(4);
        run("sel2", () -> { if (mc().screen instanceof MapScreen s) s.select(T_DEP[0], T_DEP[1]); });
        pause(4);
        // ледолом сразу двух клеток, время ускорено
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
        cap("Стройка", "Районы растут на глазах", "Жилой квартал (расширение соседнего района), добыча на залежи и завод. Постройка поднимается снизу вверх.");
        add("watch build", () -> pose(tileC(T_HOUSE[0], T_HOUSE[1], 30).add(34, 0, 20), tileC(T_HOUSE[0], T_HOUSE[1], 6)),
                t -> state(T_HOUSE) == City.TState.BUILT, 120);
        cap("Стройка", "Завод", "Промышленный район делает товары или префабы — переключается на карте.");
        add("watch build2", () -> pose(tileC(T_FREE[0], T_FREE[1], 28).add(30, 0, 26), tileC(T_FREE[0], T_FREE[1], 6)),
                t -> state(T_FREE) == City.TState.BUILT && state(T_DEP) == City.TState.BUILT, 120);
        cap("Стройка", "Добывающий район", "Шахта, нефтяные вышки, лесопилка или разбор руин — смотря что под льдом.");
        orbit(() -> tileC(T_DEP[0], T_DEP[1], 6), 36, 22, 0, 90, 10);
        cmd("city speed 1");

        // 6. Холод
        cap("Холод", "Мороз убивает", "На льду за пределами районов тело быстро остывает: иней на экране, замедление, урон. Греют огонь, дома, генератор и одежда.");
        mode("survival");
        run("free", () -> {});
        free();
        tp(C.getX() + 120.5, C.getY() + 12, C.getZ() + 0.5, 90, 10, 3);
        add("freeze", () -> {}, t -> {
            var h = ClientState.hud;
            if (h != null && t % 20 == 0) sub("Тело остывает: " + Math.round(h.body) + "%, ощущается " + Math.round(h.feel) + "°.");
            return h != null && h.body < 8 || t > 20 * 40;
        }, 45);
        pause(4);
        tp(C.getX() + 8.5, C.getY() + 1, C.getZ() + 14.5, 180, -20, 3);
        cap("Холод", "У генератора тепло", "Рядом с генератором и в отапливаемых районах тело согревается.");
        add("warm", () -> {}, t -> {
            var h = ClientState.hud;
            if (h != null && t % 20 == 0) sub("Тело согревается: " + Math.round(h.body) + "%, ощущается " + Math.round(h.feel) + "°.");
            return h != null && h.body > 90 || t > 20 * 25;
        }, 30);

        // 7. Склад
        cap("Склад", "Работа для игроков", "Игроки сдают на городской склад уголь, лес, металл, еду — это идёт в общий запас, а за работу платят теплоталонами.");
        mode("creative");
        cmd("setblock " + (C.getX() + 6) + " " + (C.getY() + 1) + " " + (C.getZ() + 16) + " frostcity:city_depot",
                "setblock " + (C.getX() + 8) + " " + (C.getY() + 1) + " " + (C.getZ() + 17) + " frostcity:steward_desk");
        hold("minecraft:coal 64");
        run("pose depot", () -> pose(v(C.getX() + 6.5, C.getY() + 1, C.getZ() + 19.5), v(C.getX() + 6.5, C.getY() + 1.5, C.getZ() + 16.5)));
        pause(2);
        run("use depot", () -> {
            var hit = new net.minecraft.world.phys.BlockHitResult(v(C.getX() + 6.5, C.getY() + 1.5, C.getZ() + 16.9), net.minecraft.core.Direction.SOUTH,
                    new BlockPos(C.getX() + 6, C.getY() + 1, C.getZ() + 16), false);
            mc().gameMode.useItemOn(mc().player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        });
        pause(5);
        hold("minecraft:oak_log 64");
        run("use depot2", () -> {
            var hit = new net.minecraft.world.phys.BlockHitResult(v(C.getX() + 6.5, C.getY() + 1.5, C.getZ() + 16.9), net.minecraft.core.Direction.SOUTH,
                    new BlockPos(C.getX() + 6, C.getY() + 1, C.getZ() + 16), false);
            mc().gameMode.useItemOn(mc().player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        });
        pause(5);

        // 8. Неделя
        cap("Неделя", "Время идёт по-настоящему", "Неделя города — реальные сутки. Раз в неделю — отчёт и похолодание. Беды города: холод, голод, нищета, болезни, преступность.");
        cmd("city nextweek");
        pause(8);

        // 9. Ночь
        cmd("time set 14500", "weather rain");
        cap("Ночь", "Метель над городом", "Ночью город светится окнами и огнём генератора. Впереди — Совет, фракции, древо идей, экспедиции в Пустошь и Белая мгла.");
        orbit(() -> tileC(0, 0, 0), 120, 70, 0, 100, 18);
        orbit(() -> tileC(0, 0, 20), 50, 12, 100, 200, 14);
        run("end", () -> mark("END_SCRIPT"));
    }
}
