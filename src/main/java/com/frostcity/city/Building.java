package com.frostcity.city;

/**
 * Постройки внутри районов (как во Frostpunk 2): район специализируется. Слотов в районе — столько, сколько в нём клеток
 * (расширил район — открыл слот). У многих построек есть фракция-автор: ей нравится, её противникам — нет.
 */
public enum Building {
    // ---- жилые
    KITCHEN(DType.HOUSING, "Общая кухня", "Еды на жителя уходит на 8% меньше (до трёх кухонь в городе).", 40, 30, 2, Faction.HEARTH, Faction.GUILD),
    BARRACKS(DType.HOUSING, "Утеплённые бараки", "Жилья в районе +30%, но убожество +3.", 30, 60, 2, Faction.COMMUNE, Faction.WARDENS),
    BATHS(DType.HOUSING, "Паровые бани", "Болезней −6, району нужно на 10 тепла больше.", 50, 40, 2, Faction.REBORN, null),
    RENT(DType.HOUSING, "Доходный дом", "+25 теплоталонов в неделю, убожество −2.", 40, 50, 2, Faction.GUILD, Faction.COMMUNE),
    // ---- пищевые
    COMPOST(DType.FOOD, "Компостные чаны", "Еды в районе +25%, убожество +2.", 30, 40, 2, Faction.REBORN, Faction.ENGINEERS),
    HOTHOUSE(DType.FOOD, "Стеклянная теплица", "Еды в районе +40%, тепла району нужно +20.", 60, 60, 3, Faction.ENGINEERS, Faction.HEARTH),
    SMOKEHOUSE(DType.FOOD, "Коптильня", "Еды в районе +15% и товаров +30 в неделю.", 40, 40, 2, Faction.ICECLANS, null),
    // ---- добывающие
    HAMMER(DType.EXTRACTION, "Паровой молот", "Добыча района +30%, убожество +3.", 60, 60, 3, Faction.ENGINEERS, Faction.HEARTH),
    SORTING(DType.EXTRACTION, "Сортировочный двор", "Добыча +15%, рабочих району нужно на 10% меньше.", 40, 50, 2, Faction.ARTEL, null),
    SHAFTS(DType.EXTRACTION, "Вентиляционные штреки", "Болезней −4, добыча +10%.", 40, 40, 2, Faction.WARDENS, null),
    // ---- промышленные
    ASSEMBLY(DType.INDUSTRIAL, "Сборочный конвейер", "Префабов в районе +35%.", 70, 60, 3, Faction.ENGINEERS, Faction.ARTEL),
    WORKSHOPS(DType.INDUSTRIAL, "Мастерские артели", "Товаров в районе +35%, напряжение −2.", 50, 50, 2, Faction.ARTEL, Faction.ENGINEERS),
    SMELTER(DType.INDUSTRIAL, "Плавильня лома", "+200 материалов в неделю, убожество +3.", 50, 50, 2, Faction.GUILD, Faction.REBORN),
    // ---- логистические
    DOGS(DType.LOGISTICS, "Ездовая станция", "+8 отрядов Пустоши.", 40, 40, 2, Faction.ICECLANS, Faction.ENGINEERS),
    ICEBREAKER(DType.LOGISTICS, "Ледоходный парк", "Экспедиции идут на 25% быстрее.", 60, 70, 3, Faction.GUILD, null);

    public final DType type;
    public final String ru, desc;
    public final int stamps, prefabs, days;
    public final Faction likes, dislikes;

    Building(DType type, String ru, String desc, int stamps, int prefabs, int days, Faction likes, Faction dislikes) {
        this.type = type; this.ru = ru; this.desc = desc; this.stamps = stamps; this.prefabs = prefabs; this.days = days;
        this.likes = likes; this.dislikes = dislikes;
    }

    /** Есть ли постройка в районе (готовая). */
    public static boolean in(City.District d, Building b) { return d != null && d.buildings.contains(b.name()); }

    public static int count(City c, Building b) {
        int n = 0;
        for (City.District d : c.districts.values()) if (in(d, b)) n++;
        return n;
    }
}
