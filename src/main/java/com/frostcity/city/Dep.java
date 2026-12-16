package com.frostcity.city;

/** Залежь под льдом клетки: что даёт добывающий район на ней (в неделю) и сколько всего. */
public enum Dep {
    NONE("—", "", null, 0, 0, 0x888888),
    COAL("Уголь", "уг", Res.FUEL, 1200, 40000, 0x303030),
    OIL("Нефть", "нф", Res.FUEL, 1600, 30000, 0x402818),
    MATERIALS("Лом и лес", "мт", Res.MATERIALS, 450, 15000, 0xA07840),
    PREFABS("Руины", "пф", Res.PREFABS, 140, 4000, 0x7090B0),
    CORES("Старая машина", "яд", Res.CORES, 2, 12, 0x30C0C0);

    public final String ru, tag;
    public final Res res;
    public final double perWeek, amount;
    public final int color;

    Dep(String ru, String tag, Res res, double perWeek, double amount, int color) {
        this.ru = ru; this.tag = tag; this.res = res; this.perWeek = perWeek; this.amount = amount; this.color = color;
    }
}
