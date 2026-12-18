package com.frostcity.city;

/**
 * План старого города, который стоит в кратере с самого создания мира «Город Стужи»: генератор в центре,
 * первые два кольца клеток застроены. Один и тот же план читают генерация мира (world/CityGen) и основание
 * города ({@link City#found}), поэтому всё здесь детерминировано и не зависит от сида.
 */
public final class CityPlan {
    private CityPlan() {}

    /** Центр города в мире «Город Стужи». */
    public static final int X = 0, Z = 0;
    /** Радиус города (колец клеток) и сколько колец уже застроено при создании мира. */
    public static final int RADIUS = 5, PREBUILT = 3;

    /** Тип района клетки старого города; null — пустая площадь (CLEAR) или клетка вне старого города. */
    public static DType type(int q, int r) {
        int d = Hex.dist(q, r);
        if (d == 0) return DType.GENERATOR;
        if (d == 1) return RING1[ring1(q, r)];
        if (d == 2) return RING2[ring2(q, r)];
        if (d == 3) return RING3[rank(q, r, 3)];
        return null;
    }

    /** Застроена ли клетка при создании мира (иначе — лёд или пустая площадь). */
    public static boolean built(int q, int r) {
        int d = Hex.dist(q, r);
        return d <= PREBUILT && type(q, r) != null;
    }

    public static boolean inOld(int q, int r) { return Hex.dist(q, r) <= PREBUILT; }

    /** Вариант постройки (вид + зеркало) — от координат, не от случая. */
    public static int variant(int q, int r) {
        long h = (q * 0x9E3779B97F4A7C15L) ^ (r * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return (int) (h & 0xFFF);
    }

    private static final DType[] RING1 = {DType.HOUSING, DType.HOUSING, DType.FOOD, DType.EXTRACTION, DType.HOUSING, null};
    // второе кольцо (12 клеток по кругу): жильё вперемешку с промышленностью, теплицами и складами
    private static final DType[] RING2 = {DType.HOUSING, DType.INDUSTRIAL, DType.HOUSING, DType.FOOD, DType.HOUSING, DType.LOGISTICS,
            DType.HOUSING, DType.HOUSING, DType.INDUSTRIAL, DType.FOOD, DType.HOUSING, DType.HOUSING};

    // третье кольцо (18 клеток): ещё жильё, цеха, теплицы, две шахты и депо
    private static final DType[] RING3 = {DType.HOUSING, DType.INDUSTRIAL, DType.HOUSING, DType.FOOD, DType.HOUSING, DType.HOUSING,
            DType.EXTRACTION, DType.HOUSING, DType.FOOD, DType.HOUSING, DType.INDUSTRIAL, DType.HOUSING, DType.LOGISTICS, DType.HOUSING,
            DType.FOOD, DType.HOUSING, DType.INDUSTRIAL, DType.EXTRACTION};

    /** Порядковый номер клетки кольца d по углу её центра (0..6d−1). */
    static int rank(int q, int r, int d) {
        double a = Math.atan2(Hex.cz(q, r), Hex.cx(q, r));
        int n = 0;
        for (int qq = -d; qq <= d; qq++)
            for (int rr = -d; rr <= d; rr++)
                if (Hex.dist(qq, rr) == d && Math.atan2(Hex.cz(qq, rr), Hex.cx(qq, rr)) < a) n++;
        return n;
    }

    static int ring1(int q, int r) {
        for (int i = 0; i < 6; i++) if (Hex.NEIGH[i][0] == q && Hex.NEIGH[i][1] == r) return i;
        return 5;
    }

    /** Номер клетки второго кольца по кругу (0..11) — по углу её центра. */
    static int ring2(int q, int r) {
        double a = Math.atan2(Hex.cz(q, r), Hex.cx(q, r));
        int i = (int) Math.floor((a + Math.PI) / (2 * Math.PI) * 12 + 0.5);
        return Math.floorMod(i, 12);
    }
}
