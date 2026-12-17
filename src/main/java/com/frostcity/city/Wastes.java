package com.frostcity.city;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Пустошь вокруг города: места на настоящей карте мира (в сотнях метров от генератора). Отряды Пустоши
 * (логистические районы) ходят в экспедиции: разведка открывает соседние места и приносит добычу.
 * На разведанных местах ставят аванпосты, связанные тропой (или небесным путём) — они дают ресурсы каждую неделю.
 * Открытое место появляется в мире: обломки, дирижабль, посёлок… с ящиком добычи — игроки могут дойти пешком.
 */
public final class Wastes {
    public enum Kind {
        WRECK("Обломки каравана", "site_wreck", null, 0, 1),
        AIRSHIP("Вмёрзший дирижабль", "site_airship", null, 0, 2),
        SETTLEMENT("Брошенный посёлок", "site_settlement", Res.HEATSTAMPS, 25, 2),
        MINE("Старая шахта", "site_mine", Res.FUEL, 700, 1),
        OIL("Нефтяное поле", "site_oil", Res.FUEL, 1100, 2),
        RUINS("Руины города", "site_ruins", Res.PREFABS, 90, 3),
        DEPOT("Склад экспедиции", "site_depot", null, 0, 1),
        ICE_CAVE("Ледяная пещера", "site_icecave", Res.CORES, 1, 2);

        public final String ru, tile;
        public final Res yield;
        public final double perWeek;
        public final int danger;

        Kind(String ru, String tile, Res yield, double perWeek, int danger) {
            this.ru = ru; this.tile = tile; this.yield = yield; this.perWeek = perWeek; this.danger = danger;
        }
    }

    public static final class Site {
        public int id, x, y, z;
        public Kind kind;
        public boolean known, explored, outpost, placed, colony;
        public int route;                // 0 — нет, 1 — тропа, 2 — небесный путь
        /** Находки задания разведчиков: позиции и виды. */
        public final List<Long> relics = new ArrayList<>();
        public boolean relicsTried;
        public final List<com.frostcity.block.RelicBlock.Kind> relicKind = new ArrayList<>();

        public int dist(City c) { return (int) Math.hypot(x - c.center.getX(), z - c.center.getZ()); }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("id", id); t.putInt("x", x); t.putInt("z", z); t.putString("k", kind.name());
            t.putBoolean("kn", known); t.putBoolean("ex", explored); t.putBoolean("op", outpost); t.putBoolean("pl", placed); t.putInt("rt", route); t.putBoolean("col", colony);
            long[] rp = new long[relics.size()];
            int[] rk = new int[relics.size()];
            for (int i = 0; i < rp.length; i++) { rp[i] = relics.get(i); rk[i] = relicKind.get(i).ordinal(); }
            t.putLongArray("rp", rp);
            t.putInt("y", y);
            t.putIntArray("rk", rk);
            return t;
        }

        static Site load(CompoundTag t) {
            Site s = new Site();
            s.id = t.getInt("id"); s.x = t.getInt("x"); s.z = t.getInt("z"); s.kind = Kind.valueOf(t.getString("k"));
            s.known = t.getBoolean("kn"); s.explored = t.getBoolean("ex"); s.outpost = t.getBoolean("op"); s.placed = t.getBoolean("pl"); s.route = t.getInt("rt"); s.colony = t.getBoolean("col");
            s.y = t.getInt("y");
            long[] rp = t.getLongArray("rp");
            int[] rk = t.getIntArray("rk");
            for (int i = 0; i < rp.length && i < rk.length; i++) { s.relics.add(rp[i]); s.relicKind.add(com.frostcity.block.RelicBlock.Kind.values()[rk[i]]); }
            return s;
        }
    }

    public static final class Trip {
        public int site, teams;
        public double progress, days;
        // разведчики
        public int want, stage, seq;
        public long deadline;
        public boolean questDone, failed;
        public final List<java.util.UUID> scouts = new ArrayList<>();
        public final java.util.Map<java.util.UUID, Long> invites = new java.util.HashMap<>();
        public final java.util.Set<java.util.UUID> declined = new java.util.HashSet<>(), arrived = new java.util.HashSet<>();
        public final java.util.Set<Long> done = new java.util.HashSet<>();

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("s", site); t.putInt("t", teams); t.putDouble("p", progress); t.putDouble("d", days);
            t.putInt("w", want); t.putInt("st", stage); t.putInt("sq", seq); t.putLong("dl", deadline); t.putBoolean("qd", questDone); t.putBoolean("f", failed);
            ListTag sc = new ListTag();
            for (var u : scouts) sc.add(net.minecraft.nbt.NbtUtils.createUUID(u));
            t.put("sc", sc);
            ListTag de = new ListTag();
            for (var u : declined) de.add(net.minecraft.nbt.NbtUtils.createUUID(u));
            t.put("de", de);
            ListTag ar = new ListTag();
            for (var u : arrived) ar.add(net.minecraft.nbt.NbtUtils.createUUID(u));
            t.put("ar", ar);
            long[] dn = new long[done.size()];
            int i = 0;
            for (long x : done) dn[i++] = x;
            t.putLongArray("dn", dn);
            return t;
        }

        static Trip load(CompoundTag t) {
            Trip x = new Trip(); x.site = t.getInt("s"); x.teams = t.getInt("t"); x.progress = t.getDouble("p"); x.days = t.getDouble("d");
            x.want = t.getInt("w"); x.stage = t.getInt("st"); x.seq = t.getInt("sq"); x.deadline = t.getLong("dl"); x.questDone = t.getBoolean("qd"); x.failed = t.getBoolean("f");
            for (Tag u : t.getList("sc", Tag.TAG_INT_ARRAY)) x.scouts.add(net.minecraft.nbt.NbtUtils.loadUUID(u));
            for (Tag u : t.getList("de", Tag.TAG_INT_ARRAY)) x.declined.add(net.minecraft.nbt.NbtUtils.loadUUID(u));
            for (Tag u : t.getList("ar", Tag.TAG_INT_ARRAY)) x.arrived.add(net.minecraft.nbt.NbtUtils.loadUUID(u));
            for (long l : t.getLongArray("dn")) x.done.add(l);
            return x;
        }
    }

    public final List<Site> sites = new ArrayList<>();
    public final List<Trip> trips = new ArrayList<>();
    public static final int OUTPOST_TEAMS = 5;

    public void generate(City c, Random rnd) {
        sites.clear();
        trips.clear();
        Kind[] order = {Kind.WRECK, Kind.DEPOT, Kind.MINE, Kind.AIRSHIP, Kind.SETTLEMENT, Kind.RUINS, Kind.OIL, Kind.WRECK, Kind.MINE,
                Kind.SETTLEMENT, Kind.RUINS, Kind.OIL, Kind.AIRSHIP, Kind.DEPOT, Kind.ICE_CAVE, Kind.ICE_CAVE};
        double a0 = rnd.nextDouble() * Math.PI * 2;
        for (int i = 0; i < order.length; i++) {
            Site s = new Site();
            s.id = i;
            s.kind = order[i];
            double d = 330 + i * 95 + rnd.nextInt(60);
            double a = a0 + i * 2.399963 + rnd.nextGaussian() * 0.15;     // золотой угол — места разбросаны по кругу
            s.x = c.center.getX() + (int) (Math.cos(a) * d);
            s.z = c.center.getZ() + (int) (Math.sin(a) * d);
            s.known = i < 3 || (order[i] == Kind.ICE_CAVE && i == 14);
            sites.add(s);
        }
    }

    public int busy() {
        int n = 0;
        for (Trip t : trips) n += t.teams;
        for (Site s : sites) if (s.outpost) n += OUTPOST_TEAMS;
        return n;
    }

    public int free(City c) { return Math.max(0, c.teams - busy()); }

    public Site site(int id) { return id >= 0 && id < sites.size() ? sites.get(id) : null; }

    /** Сколько отрядов нужно на место (дальше и опаснее — больше). */
    public static int need(City c, Site s) { return 5 + s.kind.danger * 3 + s.dist(c) / 400 * 2; }

    public static double days(City c, Site s) { return (1 + s.dist(c) / 350.0) * (c.way(Idea.SKYWAYS) == 1 ? 0.7 : 1) * (Building.count(c, Building.ICEBREAKER) > 0 ? 0.75 : 1); }

    public void expedition(City c, ServerPlayer p, Site s) {
        if (s == null || !s.known) return;
        for (Trip t : trips) if (t.site == s.id) { City.say(p, "Туда уже идёт экспедиция.", ChatFormatting.RED); return; }
        int n = need(c, s);
        if (free(c) < n) { City.say(p, "Нужно " + n + " свободных отрядов Пустоши (есть " + free(c) + "). Отряды дают логистические районы.", ChatFormatting.RED); return; }
        Trip t = new Trip();
        t.site = s.id;
        t.teams = n;
        t.days = days(c, s) * 2;
        trips.add(t);
        c.setDirty();
        boolean scouts = !s.relics.isEmpty() && Scouts.recruit(p.server, c, t);
        if (scouts) c.broadcast("Экспедиция: " + n + " отрядов ждут у места «" + s.kind.ru + "» (" + s.dist(c) + " м). Город выбирает разведчиков — они пойдут первыми.", ChatFormatting.AQUA);
        else c.broadcast("Экспедиция: " + n + " отрядов ушли к месту «" + s.kind.ru + "» (" + s.dist(c) + " м). Вернутся через " + String.format(java.util.Locale.ROOT, "%.1f", t.days) + " дн.", ChatFormatting.AQUA);
    }

    public void outpost(City c, ServerPlayer p, Site s) {
        if (s == null || !s.explored || s.outpost || s.kind.yield == null) return;
        int prefabs = 40 + s.dist(c) / 10, stamps = 30;
        if (free(c) < OUTPOST_TEAMS) { City.say(p, "Для аванпоста нужно " + OUTPOST_TEAMS + " свободных отрядов.", ChatFormatting.RED); return; }
        if (c.stock[Res.PREFABS.ordinal()] < prefabs || c.stock[Res.HEATSTAMPS.ordinal()] < stamps) { City.say(p, "Нужно " + stamps + " теплоталонов и " + prefabs + " префабов.", ChatFormatting.RED); return; }
        c.stock[Res.PREFABS.ordinal()] -= prefabs;
        c.stock[Res.HEATSTAMPS.ordinal()] -= stamps;
        s.outpost = true;
        s.route = 1;
        c.setDirty();
        c.broadcast("Аванпост «" + s.kind.ru + "»: проложена тропа, " + Math.round(s.kind.perWeek) + " " + s.kind.yield.ru.toLowerCase() + " в неделю.", ChatFormatting.AQUA);
    }

    public void skyway(City c, ServerPlayer p, Site s) {
        if (s == null || !s.outpost || s.route >= 2) return;
        if (!c.ideas.containsKey(Idea.SKYWAYS)) { City.say(p, "Нужна идея «Небесные пути».", ChatFormatting.RED); return; }
        int prefabs = 60 + s.dist(c) / 8;
        if (c.stock[Res.PREFABS.ordinal()] < prefabs) { City.say(p, "Нужно " + prefabs + " префабов.", ChatFormatting.RED); return; }
        c.stock[Res.PREFABS.ordinal()] -= prefabs;
        s.route = 2;
        c.setDirty();
        c.broadcast("Небесный путь к аванпосту «" + s.kind.ru + "» построен: везёт вдвое больше.", ChatFormatting.AQUA);
    }

    /** Потоки аванпостов в неделю; колонии дают вдвое и жгут уголь на свой генератор. */
    public void rates(City c, double[] rate) {
        for (Site s : sites) {
            if (s.outpost && s.kind.yield != null) rate[s.kind.yield.ordinal()] += s.kind.perWeek * (s.route >= 2 ? 2 : 1) * (s.colony ? 2 : 1);
            if (s.colony) { rate[Res.FUEL.ordinal()] -= COLONY_FUEL; rate[Res.GOODS.ordinal()] += 60; }
        }
    }

    public static final double COLONY_FUEL = 180;
    public static final int COLONY_PREFABS = 250, COLONY_CORES = 1;

    /** Колония: на аванпосте ставят свой маленький генератор, дома и людей. */
    public void colony(City c, ServerPlayer p, Site s) {
        if (s == null || !s.outpost || s.colony) return;
        if (c.stock[Res.PREFABS.ordinal()] < COLONY_PREFABS || c.stock[Res.CORES.ordinal()] < COLONY_CORES) {
            City.say(p, "Колония: нужно " + COLONY_PREFABS + " префабов и " + COLONY_CORES + " паровое ядро.", ChatFormatting.RED);
            return;
        }
        c.stock[Res.PREFABS.ordinal()] -= COLONY_PREFABS;
        c.stock[Res.CORES.ordinal()] -= COLONY_CORES;
        s.colony = true;
        int people = Math.min((int) (c.pop * 0.05), 400);
        c.pop -= people;
        c.setDirty();
        double a = Math.atan2(s.z - c.center.getZ(), s.x - c.center.getX());
        Builder.placeNamed(p.serverLevel(), "colony", s.x - (int) (Math.cos(a) * 26), s.z - (int) (Math.sin(a) * 26));
        c.broadcast("Основана колония у места «" + s.kind.ru + "»: туда ушли " + people + " человек. Свой генератор — " + Math.round(COLONY_FUEL) + " угля в неделю, добыча вдвое.", ChatFormatting.GOLD);
        Life.log(c, "Основана колония у места «" + s.kind.ru + "».");
    }

    /** Без угля колонии замерзают. */
    public void colonyWeekly(City c) {
        if (c.stock[Res.FUEL.ordinal()] > 1) return;
        for (Site s : sites) if (s.colony) {
            s.colony = false;
            c.broadcast("Колония у места «" + s.kind.ru + "» замёрзла: в городе кончился уголь. Выжившие вернулись в Предел.", ChatFormatting.RED);
            Life.log(c, "Колония у места «" + s.kind.ru + "» замёрзла.");
        }
    }

    /** Ход экспедиций. */
    public void tick(ServerLevel l, City c, double dw) {
        for (var it = trips.iterator(); it.hasNext(); ) {
            Trip t = it.next();
            t.progress = Math.min(Scouts.hold(c, t) ? 0.97 : 1.5, t.progress + dw * 7 / t.days);
            if (t.progress >= 1) { it.remove(); finish(l, c, t); }
        }
        for (Site s : sites) if (s.known && !s.placed && !Builder.busy()) { Builder.placeSite(l, c, s, false); s.placed = true; c.setDirty(); }
        // места, поставленные до разведчиков: доставить находки
        for (Site s : sites) if (s.placed && s.relics.isEmpty() && !s.relicsTried && !Builder.busy()) { s.relicsTried = true; Builder.placeSite(l, c, s, true); }
        for (Site s : sites) if (s.placed && s.y != 0 && s.y <= l.getMinBuildHeight() + 2 && !Builder.busy()) {   // поставлено на дне мира — переставить
            s.y = 0; s.relics.clear(); s.relicKind.clear(); Builder.placeSite(l, c, s, false); c.setDirty();
        }
    }

    void finish(ServerLevel l, City c, Trip t) {
        Site s = site(t.site);
        if (s == null) return;
        Random rnd = new Random(s.id * 977L + c.week);
        boolean wasExplored = s.explored;
        s.explored = true;
        StringBuilder msg = new StringBuilder("Экспедиция вернулась из места «" + s.kind.ru + "»: ");
        if (t.failed) msg.append("разведчики не справились к сроку — отряды обшарили место наспех, добыча вдвое меньше; ");
        if (t.questDone) msg.append("разведчики всё нашли — добыча полная и с прибавкой; ");
        mul = t.failed ? 0.5 : t.questDone ? 1.3 : 1;
        // потери: опасность и мороз
        double risk = s.kind.danger * 0.06 + Math.max(0, -c.temperature() - 30) * 0.004 - (c.way(Idea.TEAMS2) == 1 ? 0.05 : 0);
        if (rnd.nextDouble() < risk) {
            int lost = 10 + rnd.nextInt(30);
            c.pop = Math.max(0, c.pop - lost);
            c.soc.deaths(lost);
            msg.append("погибли ").append(lost).append(" человек; ");
        }
        if (!wasExplored) {
            switch (s.kind) {
                case WRECK -> { add(c, msg, Res.PREFABS, 120 + rnd.nextInt(80)); add(c, msg, Res.MATERIALS, 300 + rnd.nextInt(200)); }
                case AIRSHIP -> { add(c, msg, Res.CORES, 1 + rnd.nextInt(2)); add(c, msg, Res.PREFABS, 80); }
                case SETTLEMENT -> { int people = 150 + rnd.nextInt(250); c.pop += people; msg.append("привели ").append(people).append(" выживших; "); add(c, msg, Res.GOODS, 150); }
                case MINE -> add(c, msg, Res.FUEL, 1500 + rnd.nextInt(1000));
                case OIL -> add(c, msg, Res.FUEL, 800);
                case RUINS -> { add(c, msg, Res.PREFABS, 250 + rnd.nextInt(150)); if (rnd.nextFloat() < 0.4F) add(c, msg, Res.CORES, 1); }
                case DEPOT -> { add(c, msg, Res.FOOD, 1500 + rnd.nextInt(1000)); add(c, msg, Res.FUEL, 600); }
                case ICE_CAVE -> { add(c, msg, Res.CORES, 1 + rnd.nextInt(2)); add(c, msg, Res.MATERIALS, 200); }
            }
            // открыть два ближайших неизвестных места
            int opened = 0;
            List<Site> rest = new ArrayList<>();
            for (Site o : sites) if (!o.known) rest.add(o);
            rest.sort((a, b) -> Double.compare(Math.hypot(a.x - s.x, a.z - s.z), Math.hypot(b.x - s.x, b.z - s.z)));
            for (Site o : rest) { if (opened >= 2) break; o.known = true; opened++; }
            if (opened > 0) msg.append("на карте Пустоши открыто мест: ").append(opened).append("; ");
            if (s.kind.yield != null) msg.append("здесь можно поставить аванпост.");
        } else msg.append("место уже разведано, добыча скромная; ").append(Math.round(add(c, null, Res.MATERIALS, 100))).append(" материалов.");
        mul = 1;
        c.setDirty();
        c.broadcast(msg.toString(), ChatFormatting.AQUA);
        Life.log(c, "Экспедиция вернулась из места «" + s.kind.ru + "».");
    }

    static double mul = 1;

    static double add(City c, StringBuilder m, Res r, double n) {
        n = Math.round(n * mul);
        c.stock[r.ordinal()] += n;
        if (m != null) m.append(r.ru.toLowerCase()).append(" +").append(Math.round(n)).append("; ");
        return n;
    }

    public int outposts() { int n = 0; for (Site s : sites) if (s.outpost) n++; return n; }

    // ------------------------------------------------------------------ рельеф для карты Пустоши
    /** Сетка высот RELIEF×RELIEF вокруг генератора (±RELIEF_R блоков), байт = высота поверхности. Считается один раз. */
    public static final int RELIEF = 128, RELIEF_R = 2048;
    public byte[] relief = new byte[0];
    public int reliefRows;

    public boolean reliefReady() { return relief.length == RELIEF * RELIEF && reliefRows >= RELIEF; }

    /** По строке за тик — без чанков, прямо из генератора рельефа (быстро, мир не грузится). */
    public void reliefTick(ServerLevel l, City c) {
        if (reliefReady() || !c.founded) return;
        if (relief.length != RELIEF * RELIEF) { relief = new byte[RELIEF * RELIEF]; reliefRows = 0; }
        var gen = l.getChunkSource().getGenerator();
        var rs = l.getChunkSource().randomState();
        int row = reliefRows++;
        int z = c.center.getZ() - RELIEF_R + (2 * RELIEF_R) * row / RELIEF;
        for (int i = 0; i < RELIEF; i++) {
            int x = c.center.getX() - RELIEF_R + (2 * RELIEF_R) * i / RELIEF;
            int h = gen.getBaseHeight(x, z, net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, l, rs);
            relief[row * RELIEF + i] = (byte) Math.max(0, Math.min(255, h));
        }
        if (reliefReady()) c.setDirty();
    }

    public int explored() { int n = 0; for (Site s : sites) if (s.explored) n++; return n; }

    // ------------------------------------------------------------------ сохранение
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        ListTag ss = new ListTag();
        for (Site s : sites) ss.add(s.save());
        t.put("sites", ss);
        ListTag tt = new ListTag();
        for (Trip x : trips) tt.add(x.save());
        t.put("trips", tt);
        if (reliefReady()) t.putByteArray("relief", relief);
        return t;
    }

    public void load(CompoundTag t) {
        sites.clear();
        trips.clear();
        for (Tag x : t.getList("sites", Tag.TAG_COMPOUND)) try { sites.add(Site.load((CompoundTag) x)); } catch (Exception ignored) {}
        for (Tag x : t.getList("trips", Tag.TAG_COMPOUND)) trips.add(Trip.load((CompoundTag) x));
        relief = t.getByteArray("relief");
        reliefRows = relief.length == RELIEF * RELIEF ? RELIEF : 0;
    }
}
