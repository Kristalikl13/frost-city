package com.frostcity.city;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Сюжет первого сезона: главы с задачами, бури по расписанию, решения распорядителя (дилеммы) и концовки.
 * Глава кончается, когда выполнены все её задачи (или админ листает: /city chapter next).
 */
public final class Story {
    public int chapter;              // 0..5, 6 — эпилог
    public double chapterWeeks;      // сколько недель идёт глава
    public int stormLevel;           // 0 — нет, 1 буря, 2 лютая буря, 3 Белая мгла
    /** Погода без бури: 0 ясный мороз, 1 пасмурно, 2 туман, 3 снегопад. Меняется раз в несколько часов игры. */
    public int weather = 1;
    public double weatherLeft;
    public static final String[] WEATHER = {"Ясный мороз", "Пасмурно", "Туман", "Снегопад"};
    public double stormLeft;         // недель до конца бури
    public boolean stormDone1, stormDone2, stormDone3;
    public int dilemma = -1;         // текущее решение
    public long dilemmaEnd;
    public final java.util.Set<Integer> dilemmasDone = new java.util.HashSet<>();
    public String ending = "";

    public static final double[] STORM_DROP = {0, -10, -18, -25};
    /** Сезон ~3 месяца: сколько недель (= реальных суток) длится каждая глава как минимум. Пролог, 1..5. */
    public static final double[] MIN_WEEKS = {7, 14, 19, 20, 20, 7};
    public double nextRandomStorm = 10;
    public static final String[] STORM = {"", "Буря", "Лютая буря", "Белая мгла"};

    public static final String[][] CHAPTERS = {
            {"Пролог", "Последний огонь", "Старый распорядитель умер у генератора. Город Предел должен сам выбрать, кто поведёт его дальше, — и пережить первую неделю."},
            {"Глава 1", "Угольный голод", "Угольные ямы у стен пустеют. Нужен новый уголь — под льдом и в Пустоши."},
            {"Глава 2", "Раскол", "Люди больше не согласны друг с другом. Фракции требуют законов, Совет шумит. Генератору нужна новая ступень."},
            {"Глава 3", "Пустошь зовёт", "За горизонтом — посёлки, шахты и нефть. Городу не выжить в одних стенах."},
            {"Глава 4", "Перед мглой", "Метеостанция ловит страшное давление: идёт Белая мгла. Запасите топливо и еду, утеплите город."},
            {"Глава 5", "Белая мгла", "Мороз −65 и стена снега. Неделю город живёт только запасами и верой друг в друга."},
            {"Эпилог", "После мглы", "Буря ушла. Каким вышел из неё Предел — решили вы."},
    };

    // ------------------------------------------------------------------ задачи глав
    public record Goal(String text, double have, double need) {
        public boolean done() { return have >= need; }
    }

    public List<Goal> goals(City c) {
        List<Goal> g = new ArrayList<>();
        int open = 0, coal = 0;
        for (City.Tile t : c.tiles.values()) {
            if (t.state != City.TState.ICE && t.state != City.TState.BREAKING) open++;
            City.District d = c.districtOf(t);
            if (t.state == City.TState.BUILT && d != null && d.type == DType.EXTRACTION && t.dep == Dep.COAL) coal++;
        }
        int hubs = 0;
        for (Hub h : Hub.values()) hubs += c.hubCount(h);
        switch (chapter) {
            case 0 -> {
                g.add(new Goal("Расчистить клеток льда", open - 7, 3));
                g.add(new Goal("Крыша для всех (жильё/жители, %)", Math.min(100, c.shelter / Math.max(1, c.pop) * 100), 100));
                g.add(new Goal("Выбрать распорядителя", c.steward != null ? 1 : 0, 1));
            }
            case 1 -> {
                g.add(new Goal("Угольных шахт", coal, 2));
                g.add(new Goal("Разведать мест в Пустоши", c.wastes.explored(), 3));
                g.add(new Goal("Запас топлива", c.stock[Res.FUEL.ordinal()], 20000));
            }
            case 2 -> {
                g.add(new Goal("Принять законов", c.soc.laws.size(), 3));
                g.add(new Goal("Идея «Генератор II»", c.ideas.containsKey(Idea.GEN2) ? 1 : 0, 1));
                g.add(new Goal("Хабов", hubs, 1));
                g.add(new Goal("Напряжение ниже 50 (сейчас " + Math.round(c.soc.tension) + ")", c.soc.tension < 50 ? 1 : 0, 1));
            }
            case 3 -> {
                g.add(new Goal("Аванпостов", c.wastes.outposts(), 3));
                g.add(new Goal("Жителей", c.pop, 11000));
                g.add(new Goal("Хабов", hubs, 3));
                g.add(new Goal("Идея «Генератор III»", c.ideas.containsKey(Idea.GEN3) ? 1 : 0, 1));
            }
            case 4 -> {
                g.add(new Goal("Топливо", c.stock[Res.FUEL.ordinal()], 60000));
                g.add(new Goal("Еда", c.stock[Res.FOOD.ordinal()], 40000));
                g.add(new Goal("Тепло ≥ спроса (%)", Math.min(100, c.heatRatio * 100), 100));
            }
            case 5 -> g.add(new Goal("Пережить Белую мглу (осталось суток: " + Math.max(0, Math.round(stormLeft * 10) / 10.0) + ")", stormDone3 ? 1 : 0, 1));
            default -> {}
        }
        return g;
    }

    // ------------------------------------------------------------------ решения распорядителя
    public record Dilemma(int chapter, double atWeek, String title, String text, String a, String b) {}

    public static final Dilemma[] DILEMMAS = {
            new Dilemma(0, 0.3, "Мёртвые у стен", "Ночью у стен замёрзли люди. Что делать с телами?", "Общая яма за стеной", "Проводы у огня генератора"),
            new Dilemma(1, 0.2, "Беженцы у ворот", "600 человек из павшего посёлка просят впустить их. Еды и так мало.", "Впустить всех", "Закрыть ворота"),
            new Dilemma(1, 0.7, "Угольный бунт", "Шахтёры бросили кирки: требуют двойной паёк за смену во льду.", "Дать двойной паёк", "Вернуть силой"),
            new Dilemma(2, 0.4, "Сердце старой машины", "В руинах нашли паровую машину прежнего мира. Инженеры хотят её разобрать, верующие — сохранить.", "Разобрать на ядра", "Сохранить как святыню"),
            new Dilemma(3, 0.5, "Пропавшая экспедиция", "Отряд не вернулся из Пустоши. Сигнальный дым ещё виден.", "Послать спасателей", "Ждать — людей нельзя терять"),
            new Dilemma(4, 0.4, "Ультиматум", "Самая сильная фракция требует её закон до бури — иначе выйдет на улицы.", "Уступить", "Отказать"),
            new Dilemma(2, 0.15, "Сироты генератора", "После бурь в городе сотни сирот. Кто их вырастит?", "Приют при Очаге", "Школа при Инженерном союзе"),
            new Dilemma(2, 0.75, "Самогон из пайка", "Люди гонят спирт из зерна. Пьяные драки, но и тепло в душе.", "Запретить", "Разрешить в трактирах"),
            new Dilemma(3, 0.2, "Чужой караван", "Торговцы из Пустоши предлагают два паровых ядра за 2000 пайков.", "Обменять", "Отказать"),
            new Dilemma(3, 0.8, "Мор в лазарете", "В жилых кварталах лихорадка. Врачи просят решения.", "Карантин кварталов", "Лечить всех вместе"),
            new Dilemma(4, 0.75, "Последняя экспедиция", "До мглы можно успеть за углём к дальней шахте. Вернутся не все.", "Отправить", "Всех за стены"),
    };

    void applyDilemma(City c, int id, int choice) {
        Society s = c.soc;
        switch (id * 2 + choice) {
            case 0 -> { s.tension += 5; shift(c, 0, 4); }
            case 1 -> { c.stock[Res.FUEL.ordinal()] = Math.max(0, c.stock[Res.FUEL.ordinal()] - 300); s.tension -= 5; shift(c, 0, -4); }
            case 2 -> { c.pop += 600; c.stock[Res.FOOD.ordinal()] = Math.max(0, c.stock[Res.FOOD.ordinal()] - 1500); shift(c, 1, 6); }
            case 3 -> { shift(c, 1, -6); s.tension += 6; }
            case 4 -> { c.stock[Res.FOOD.ordinal()] = Math.max(0, c.stock[Res.FOOD.ordinal()] - 1000); c.trouble[4] = Math.max(0, c.trouble[4] - 10); shift(c, 1, 3); }
            case 5 -> { s.tension += 10; shift(c, 1, -3); shift(c, 2, 3); }
            case 6 -> { c.stock[Res.CORES.ordinal()] += 2; shift(c, 0, 6); }
            case 7 -> { s.tension -= 8; shift(c, 0, -6); }
            case 8 -> { c.pop += 80; c.stock[Res.FOOD.ordinal()] = Math.max(0, c.stock[Res.FOOD.ordinal()] - 300); shift(c, 1, 3); }
            case 9 -> { s.tension += 8; shift(c, 1, -3); }
            case 10 -> {
                Faction top = null;
                for (Faction f : Faction.values()) if (s.active.get(f) && (top == null || s.share.get(f) > s.share.get(top))) top = f;
                if (top != null) {
                    Law best = null;
                    for (Law l : Law.values()) if (s.laws.get(l.group) != l && (best == null || l.fit(top) > best.fit(top))) best = l;
                    if (best != null) { s.laws.put(best.group, best); c.broadcast("По ультиматуму принят закон «" + best.ru + "».", ChatFormatting.YELLOW); }
                    s.trust.put(top, Society.clamp(s.trust.get(top) + 15));
                }
            }
            case 11 -> {
                Faction top = null;
                for (Faction f : Faction.values()) if (s.active.get(f) && (top == null || s.share.get(f) > s.share.get(top))) top = f;
                if (top != null) s.trust.put(top, Society.clamp(s.trust.get(top) - 25));
                s.tension += 10;
            }
            case 12 -> { c.stock[Res.GOODS.ordinal()] = Math.max(0, c.stock[Res.GOODS.ordinal()] - 200); s.tension -= 4; shift(c, 0, -4); }
            case 13 -> { shift(c, 0, 4); shift(c, 1, -3); }
            case 14 -> { c.trouble[4] = Math.max(0, c.trouble[4] - 8); s.tension += 6; shift(c, 2, 3); }
            case 15 -> { c.stock[Res.FOOD.ordinal()] = Math.max(0, c.stock[Res.FOOD.ordinal()] - 500); s.tension -= 6; c.trouble[4] = Math.min(100, c.trouble[4] + 5); shift(c, 2, -3); }
            case 16 -> { c.stock[Res.FOOD.ordinal()] = Math.max(0, c.stock[Res.FOOD.ordinal()] - 2000); c.stock[Res.CORES.ordinal()] += 2; shift(c, 1, -3); }
            case 17 -> shift(c, 0, -2);
            case 18 -> { c.trouble[3] = Math.max(0, c.trouble[3] - 20); s.tension += 8; shift(c, 2, 4); }
            case 19 -> { c.trouble[3] = Math.min(100, c.trouble[3] + 10); s.tension -= 5; shift(c, 1, 4); }
            case 20 -> { c.stock[Res.FUEL.ordinal()] += 3000; c.pop = Math.max(0, c.pop - 40); s.deaths(40); shift(c, 1, -3); }
            case 21 -> s.tension -= 3;
            default -> {}
        }
        s.tension = Society.clamp(s.tension);
        // фракции судят выбор по своим осям
        int[][] axesOf = {{1, 0, 1}, {-1, 0, -1}, {0, 1, 0}, {0, -1, 1}, {0, 1, 0}, {0, -1, 1}, {1, -1, 1}, {-1, 1, -1}, {0, 1, -1}, {0, -1, 1}, {0, 0, 0}, {0, 0, 0},
                {-1, 1, -1}, {1, -1, 1}, {-1, -1, 1}, {0, 1, -1}, {1, -1, -1}, {-1, 0, 0}, {0, -1, 1}, {0, 1, -1}, {0, -1, -1}, {0, 1, 0}};
        int[] ax = axesOf[id * 2 + choice];
        for (Faction f : Faction.values()) s.trust.put(f, Society.clamp(s.trust.get(f) + (ax[0] * f.axes[0] + ax[1] * f.axes[1] + ax[2] * f.axes[2]) * 3.0));
    }

    static void shift(City c, int axis, double v) { c.soc.zeit[axis] = Math.max(-100, Math.min(100, c.soc.zeit[axis] + v)); }

    public void choose(City c, ServerPlayer p, int choice) {
        if (dilemma < 0) return;
        if (p != null && !c.canAct(p)) { City.say(p, "Решает распорядитель.", ChatFormatting.RED); return; }
        Dilemma d = DILEMMAS[dilemma];
        c.broadcast("Решение распорядителя: «" + d.title() + "» — " + (choice == 0 ? d.a() : d.b()) + ".", ChatFormatting.GOLD);
        applyDilemma(c, dilemma, choice);
        dilemmasDone.add(dilemma);
        dilemma = -1;
        c.setDirty();
    }

    // ------------------------------------------------------------------ ход сюжета
    public void tick(ServerLevel l, City c, double dw) {
        MinecraftServer s = l.getServer();
        chapterWeeks += dw;
        // обычная погода между бурями: ясно → пасмурно → снегопад / туман
        weatherLeft -= dw;
        if (weatherLeft <= 0) {
            double r = Math.random();
            int next = weather == 0 ? (r < 0.6 ? 1 : 2) : weather == 1 ? (r < 0.35 ? 0 : r < 0.75 ? 3 : 2) : weather == 2 ? (r < 0.6 ? 1 : 0) : (r < 0.65 ? 1 : 2);
            weather = next;
            weatherLeft = 0.08 + Math.random() * 0.18;     // от ~13 до ~45 минут при неделе = сутки
            c.setDirty();
        }
        // бури
        if (stormLevel > 0) {
            stormLeft -= dw;
            if (stormLeft <= 0) {
                if (stormLevel == 3) stormDone3 = true;
                c.broadcast(STORM[stormLevel] + " стихает.", ChatFormatting.AQUA);
                storm(l, c, 0, 0);
            }
        }
        double min = MIN_WEEKS[Math.min(chapter, MIN_WEEKS.length - 1)];
        if (chapter == 1 && !stormDone1 && chapterWeeks > 0.5 * min) { stormDone1 = true; storm(l, c, 1, 1.0); }
        if (chapter == 3 && !stormDone2 && stormLevel == 0 && chapterWeeks > 0.6 * min) { stormDone2 = true; storm(l, c, 2, 2.0); }
        // случайные бури между сюжетными: примерно раз в 10 недель (суток), на сутки
        if (chapter >= 1 && chapter <= 4 && stormLevel == 0) {
            nextRandomStorm -= dw;
            if (nextRandomStorm <= 0) { nextRandomStorm = 8 + Math.random() * 6; storm(l, c, 1, 0.6 + Math.random() * 0.8); }
        }
        // решения
        if (dilemma < 0) {
            for (int i = 0; i < DILEMMAS.length; i++) {
                Dilemma d = DILEMMAS[i];
                if (d.chapter() == chapter && chapterWeeks >= d.atWeek() * min && !dilemmasDone.contains(i)) {
                    dilemma = i;
                    dilemmaEnd = System.currentTimeMillis() + Math.max(120_000L, (long) (c.weekMs / Math.max(0.0001, c.speed) / 7));
                    c.broadcast("РЕШЕНИЕ: «" + d.title() + "». " + d.text() + " Варианты: 1) " + d.a() + "; 2) " + d.b() + ". Решает распорядитель в зале Совета (K).", ChatFormatting.GOLD);
                    break;
                }
            }
        } else if (System.currentTimeMillis() > dilemmaEnd) {
            c.broadcast("Распорядитель промолчал — город решил сам.", ChatFormatting.GRAY);
            choose(c, null, 1);
        }
        // переход глав
        if (chapter < 6) {
            List<Goal> g = goals(c);
            boolean all = !g.isEmpty() && g.stream().allMatch(Goal::done);
            // глава длится не меньше своего срока; если задачи не сделаны — ещё до половины срока; глава 4 (перед мглой) кончается в срок
            boolean time = chapterWeeks >= min && (all || chapterWeeks >= min * 1.5 || chapter == 4);
            if (chapter == 5) time = stormDone3;
            if (time && dilemma < 0) next(l, c);
        }
    }

    public void next(ServerLevel l, City c) {
        if (chapter >= 6) return;
        chapter++;
        chapterWeeks = 0;
        if (chapter == 5) storm(l, c, 3, MIN_WEEKS[5]);
        if (chapter == 6) ending = ending(c);
        announce(l.getServer(), c);
        if (chapter == 6) Happen.ending(l, c);
        c.setDirty();
    }

    String ending(City c) {
        double t = c.soc.avgTrust();
        if (c.pop < 4000) return "Исход: город не удержал людей — уцелевшие уходят в Пустошь искать новый огонь.";
        if (t >= 50 && c.soc.tension < 50) return "Город выстоял: Предел пережил мглу вместе. Огонь горит, и люди верят друг другу.";
        return "Город выстоял, но раскололся: мгла прошла, а фракции готовы к новой борьбе.";
    }

    public void announce(MinecraftServer s, City c) {
        String[] ch = CHAPTERS[Math.min(chapter, CHAPTERS.length - 1)];
        for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 80, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(ch[1]).withStyle(ChatFormatting.GOLD)));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(ch[0]).withStyle(ChatFormatting.WHITE)));
        }
        Life.log(c, ch[0] + ": «" + ch[1] + "».");
        c.broadcast(ch[0] + ". «" + ch[1] + "». " + ch[2] + (chapter == 6 ? " " + ending : ""), ChatFormatting.GOLD);
    }

    public void storm(ServerLevel l, City c, int level, double weeks) {
        stormLevel = level;
        stormLeft = weeks;
        c.tempStorm = STORM_DROP[level];
        if (level > 0) {
            c.gen.horn(l, c, 3, null);
            Life.log(c, STORM[level] + ": на улице " + Math.round(c.temperature()) + "°.");
            l.setWeatherParameters(0, 24000 * 7, true, level >= 2);
            c.broadcast(STORM[level] + "! На улице " + Math.round(c.temperature()) + "°. Генератору нужно больше топлива, на улице не выжить без огня.", ChatFormatting.AQUA);
        } else l.setWeatherParameters(24000, 0, false, false);
        c.setDirty();
    }

    // ------------------------------------------------------------------ сохранение
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("ch", chapter); t.putDouble("cw", chapterWeeks); t.putInt("sl", stormLevel); t.putDouble("sleft", stormLeft);
        t.putInt("wea", weather); t.putDouble("weaL", weatherLeft);
        t.putBoolean("s1", stormDone1); t.putBoolean("s2", stormDone2); t.putDouble("nrs", nextRandomStorm); t.putBoolean("s3", stormDone3); t.putInt("dil", dilemma); t.putLong("dilEnd", dilemmaEnd);
        t.putIntArray("dd", dilemmasDone.stream().mapToInt(Integer::intValue).toArray()); t.putString("end", ending);
        return t;
    }

    public void load(CompoundTag t) {
        chapter = t.getInt("ch"); chapterWeeks = t.getDouble("cw"); stormLevel = t.getInt("sl"); stormLeft = t.getDouble("sleft");
        weather = t.contains("wea") ? t.getInt("wea") : 1; weatherLeft = t.getDouble("weaL");
        stormDone1 = t.getBoolean("s1"); stormDone2 = t.getBoolean("s2"); if (t.contains("nrs")) nextRandomStorm = t.getDouble("nrs"); stormDone3 = t.getBoolean("s3"); dilemma = t.contains("dil") ? t.getInt("dil") : -1; dilemmaEnd = t.getLong("dilEnd");
        dilemmasDone.clear();
        for (int i : t.getIntArray("dd")) dilemmasDone.add(i);
        ending = t.getString("end");
    }

    public void reset() { nextRandomStorm = 10; chapter = 0; chapterWeeks = 0; stormLevel = 0; stormLeft = 0; stormDone1 = stormDone2 = stormDone3 = false; dilemma = -1; dilemmasDone.clear(); ending = ""; }
}
