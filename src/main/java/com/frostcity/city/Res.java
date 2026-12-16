package com.frostcity.city;

/** Запасы города. Единицы условные, все потоки — «в неделю». */
public enum Res {
    FUEL("Топливо", 0xE0A060),
    FOOD("Еда", 0xB0D070),
    MATERIALS("Материалы", 0xC8A880),
    GOODS("Товары", 0xD0B0E0),
    PREFABS("Префабы", 0x90B8D8),
    HEATSTAMPS("Теплоталоны", 0xF0D060),
    CORES("Ядра", 0x70E0E0);

    public final String ru;
    public final int color;

    Res(String ru, int color) { this.ru = ru; this.color = color; }
}
