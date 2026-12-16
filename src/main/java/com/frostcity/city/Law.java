package com.frostcity.city;

/**
 * Законы. В каждой группе действует не больше одного закона: новый заменяет старый.
 * axes — куда закон сдвигает дух времени (и как к нему относятся фракции), по осям Прогресс/Равенство/Разум.
 */
public enum Law {
    // смены
    OVERTIME("Смены", "Сверхурочные смены", "Рабочих рук +15%. Люди устают: преступность и напряжение растут.", 1, -1, 1,
            e -> { e.workMul *= 1.15; e.crimeAdd += 8; e.tension += 6; }),
    SHORT_DAY("Смены", "Короткий день", "Рабочих рук −10%, зато люди спокойнее.", -1, 1, 0,
            e -> { e.workMul *= 0.90; e.tension -= 8; }),
    // пайки
    GRUEL("Пайки", "Похлёбка", "Еды уходит на 25% меньше, но болезней больше.", 0, 0, -1,
            e -> { e.foodMul *= 0.75; e.diseaseAdd += 10; }),
    FULL_RATION("Пайки", "Сытный паёк", "Еды уходит на 20% больше, люди довольнее.", 0, 1, 0,
            e -> { e.foodMul *= 1.20; e.tension -= 6; }),
    // медицина
    INFIRMARY("Медицина", "Общий лазарет", "Болезней на 30% меньше; лазарет стоит 12 теплоталонов в неделю.", 1, 1, 1,
            e -> { e.diseaseMul *= 0.7; e.stampsAdd -= 12; }),
    PAID_DOCTORS("Медицина", "Платные врачи", "Болезней на 15% меньше, врачи приносят 15 теплоталонов в неделю.", 1, -1, 0,
            e -> { e.diseaseMul *= 0.85; e.stampsAdd += 15; e.tension += 3; }),
    // налоги
    HIGH_TAX("Налоги", "Высокий налог", "Теплоталонов +40%, недовольство растёт.", 0, 1, 1,
            e -> { e.stampsMul *= 1.4; e.tension += 8; e.crimeAdd += 5; }),
    LOW_TAX("Налоги", "Низкий налог", "Теплоталонов −30%, торговля и заслуги в почёте.", 0, -1, -1,
            e -> { e.stampsMul *= 0.7; e.tension -= 5; }),
    // похороны
    PITS("Похороны", "Общие могилы", "Быстро и без церемоний: смерти сильнее злят людей.", 1, 0, 1,
            e -> { e.deathTension *= 1.5; }),
    FIRE_RITE("Похороны", "Обряд у огня", "Прощание у генератора: смерти злят меньше, уходит немного топлива.", -1, 0, -1,
            e -> { e.deathTension *= 0.5; e.fuelAdd -= 40; }),
    // порядок
    WATCH("Порядок", "Городская стража", "Преступность −40%, стража ест 20 материалов в неделю.", -1, -1, 1,
            e -> { e.crimeMul *= 0.6; e.matAdd -= 20; }),
    MILITIA("Порядок", "Народные дружины", "Преступность −25%, рабочих рук −3%.", 0, 1, -1,
            e -> { e.crimeMul *= 0.75; e.workMul *= 0.97; }),
    // тепло
    FUEL_NORMS("Тепло", "Нормы на топливо", "Тепла районам нужно на 10% меньше, но людям холоднее.", 1, 0, 1,
            e -> { e.heatMul *= 0.9; e.coldAdd += 8; }),
    HARDENING("Тепло", "Закалка", "Холод донимает на 15% меньше, но болезней больше.", -1, 0, -1,
            e -> { e.coldMul *= 0.85; e.diseaseAdd += 6; }),
    // жильё
    CROWDING("Жильё", "Уплотнение", "В жилых кварталах на 20% больше мест, нищеты больше.", 1, 1, 1,
            e -> { e.shelterMul *= 1.2; e.squalorAdd += 10; }),
    OWN_HOME("Жильё", "Своё жильё", "Мест на 10% меньше, но люди держатся за дом и спокойнее.", -1, -1, 0,
            e -> { e.shelterMul *= 0.9; e.tension -= 6; }),
    // власть
    PROPAGANDA("Власть", "Бюро вестей", "Напряжение ниже на 10, фракции легче прощают.", 1, -1, 1,
            e -> { e.tension -= 10; e.trustLossMul *= 0.7; }),
    OPEN_COUNCIL("Власть", "Открытый Совет", "Голоса игроков весят вдвое больше, напряжение ниже.", 0, 1, 0,
            e -> { e.playerWeight *= 2; e.tension -= 4; });

    public final String group, ru, desc;
    public final int[] axes;
    public final java.util.function.Consumer<Effects> fx;

    Law(String group, String ru, String desc, int a, int b, int c, java.util.function.Consumer<Effects> fx) {
        this.group = group; this.ru = ru; this.desc = desc; this.axes = new int[]{a, b, c}; this.fx = fx;
    }

    /** Насколько фракции по душе закон: −3..3. */
    public int fit(Faction f) { return axes[0] * f.axes[0] + axes[1] * f.axes[1] + axes[2] * f.axes[2]; }

    /** Сводные множители всех действующих законов. */
    public static final class Effects {
        public double workMul = 1, foodMul = 1, diseaseMul = 1, diseaseAdd, stampsMul = 1, stampsAdd, crimeMul = 1, crimeAdd,
                heatMul = 1, coldMul = 1, coldAdd, shelterMul = 1, squalorAdd, matAdd, fuelAdd, tension, deathTension = 1,
                trustLossMul = 1, playerWeight = 1;
    }
}
