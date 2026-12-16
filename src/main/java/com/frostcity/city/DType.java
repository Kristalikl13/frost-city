package com.frostcity.city;

/**
 * Районы. Цена новой клетки района (талоны, префабы), дни стройки, рабочие руки, тепло и материалы на содержание (в неделю, на клетку).
 */
public enum DType {
    GENERATOR("Генератор", "Г", 0, 0, 0, 0, 0, 0, 0xE07020),
    HOUSING("Жилой", "Ж", 40, 150, 2, 0, 40, 10, 0xC06848),
    FOOD("Пищевой", "П", 40, 200, 3, 600, 40, 25, 0x70A040),
    EXTRACTION("Добывающий", "Д", 40, 200, 3, 400, 20, 25, 0x807060),
    INDUSTRIAL("Промышленный", "З", 40, 200, 3, 600, 20, 50, 0x8070A0),
    LOGISTICS("Логистический", "Л", 40, 100, 2, 400, 20, 25, 0x4080B0);

    public final String ru, letter;
    public final int stamps, prefabs, days, workers, heat, upkeep, color;

    DType(String ru, String letter, int stamps, int prefabs, int days, int workers, int heat, int upkeep, int color) {
        this.ru = ru; this.letter = letter; this.stamps = stamps; this.prefabs = prefabs; this.days = days;
        this.workers = workers; this.heat = heat; this.upkeep = upkeep; this.color = color;
    }

    /** Жильё на клетку, людей. */
    public static final int SHELTER = 2500;
    /** Пищевой район: еды в неделю на клетку. */
    public static final int FOOD_OUT = 1600;
    /** Промышленный: товаров или префабов в неделю на клетку. */
    public static final int GOODS_OUT = 160, PREFAB_OUT = 45;
    /** Логистика: отрядов Пустоши на клетку. */
    public static final int TEAMS = 15;
}
