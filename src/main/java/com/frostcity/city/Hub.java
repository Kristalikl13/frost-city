package com.frostcity.city;

/**
 * Хабы — постройка на одну клетку, усиливает соседние районы или весь город.
 * Цена (талоны, префабы), дни стройки, руки, тепло, материалы; открывается идеей (null — сразу).
 */
public enum Hub {
    HEATING("Отопительный хаб", "ОХ", 60, 150, 2, 100, 20, 20, null, "Соседним районам нужно на 30% меньше тепла."),
    INSTITUTE("Институт", "ИН", 80, 200, 3, 200, 30, 30, null, "Исследования идей вдвое быстрее."),
    MEDICAL("Лазарет", "ЛЗ", 60, 150, 2, 200, 30, 25, Idea.MEDICAL, "Болезней в городе меньше (−10 за лазарет)."),
    WATCH("Караульня", "КР", 50, 120, 2, 150, 20, 20, Idea.WATCH, "Преступности меньше (−12 за караульню)."),
    MAINTENANCE("Ремонтный хаб", "РМ", 50, 120, 2, 100, 20, 10, Idea.MAINTENANCE, "Соседним районам нужно на 40% меньше материалов."),
    FUEL("Топливный склад", "ТС", 50, 150, 2, 100, 10, 20, Idea.FUEL_DEPOT, "Соседние добывающие районы дают на 20% больше."),
    COMM("Дом вестей", "ДВ", 60, 120, 2, 100, 20, 15, Idea.COMMS, "Напряжение в городе ниже на 6."),
    SHELTER("Убежище от мглы", "УБ", 70, 160, 3, 80, 25, 10, null, "Бункер под землёй: в бурю смертей от холода на 25% меньше (до двух убежищ)."),
    WINDBREAK("Ветролом", "ВЛ", 40, 100, 2, 60, 0, 10, null, "Ледяная стена на окраине: городу нужно на 5% меньше тепла (до трёх ветроломов).");

    public final String ru, tag, about;
    public final int stamps, prefabs, days, workers, heat, upkeep;
    public final Idea need;

    Hub(String ru, String tag, int stamps, int prefabs, int days, int workers, int heat, int upkeep, Idea need, String about) {
        this.ru = ru; this.tag = tag; this.stamps = stamps; this.prefabs = prefabs; this.days = days; this.workers = workers;
        this.heat = heat; this.upkeep = upkeep; this.need = need; this.about = about;
    }

    public static final int COLOR = 0xB08A3C;
}
