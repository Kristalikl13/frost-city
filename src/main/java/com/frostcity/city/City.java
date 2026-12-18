package com.frostcity.city;

import com.frostcity.FrostCity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Состояние города: клетки, районы, запасы, люди, генератор, беды. Одно на сервер (в верхнем мире).
 * Время идёт реальное: неделя = weekMs (по умолчанию сутки), множитель speed — для тестов и ивентов.
 */
public final class City extends SavedData {
    public static final String NAME = "frostcity_city";

    public static City get(MinecraftServer s) { return s.overworld().getDataStorage().computeIfAbsent(City::load, City::new, NAME); }

    /** Город текущего сервера (или null вне сервера). */
    public static City current() {
        var s = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        return s == null ? null : get(s);
    }

    // ------------------------------------------------------------------ клетки и районы
    public enum TState { ICE, BREAKING, CLEAR, BUILDING, BUILT, DEMOLISH }

    public static final class Tile {
        public int q, r;
        public TState state = TState.ICE;
        public Dep dep = Dep.NONE;
        public double depLeft;
        public int district;          // 0 — нет
        public DType pending;         // что строится
        public double progress;       // 0..1 для ледолома/стройки/сноса
        public int variant;           // вариант постройки и зеркало
        public boolean prepared;      // мир под клеткой подготовлен (выровнен, заморожен)
        public Hub hub;               // хаб на клетке (вместо района)
        public Faction owner;         // квартал фракции (null — общая клетка)
        public UUID sign;             // табличка над клеткой
        public boolean tall;          // жильё перестроено в высокий вариант (район вырос)
        public int style;             // облик по фракции: 0 обычный, 1 инженеры, 2 Очаг, 3 Блюстители
        public boolean rubble;        // после сноса — завал

        public long key() { return Hex.key(q, r); }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("q", q); t.putInt("r", r); t.putString("s", state.name()); t.putString("d", dep.name());
            t.putDouble("dl", depLeft); t.putInt("di", district); t.putDouble("p", progress); t.putInt("v", variant);
            t.putBoolean("prep", prepared);
            if (pending != null) t.putString("pe", pending.name());
            if (hub != null) t.putString("hub", hub.name());
            if (owner != null) t.putString("own", owner.name());
            if (sign != null) t.putUUID("sign", sign);
            if (tall) t.putBoolean("tall", true);
            if (style != 0) t.putInt("sty", style);
            if (rubble) t.putBoolean("rub", true);
            return t;
        }

        static Tile load(CompoundTag t) {
            Tile x = new Tile();
            x.q = t.getInt("q"); x.r = t.getInt("r");
            x.state = TState.valueOf(t.getString("s")); x.dep = Dep.valueOf(t.getString("d"));
            x.depLeft = t.getDouble("dl"); x.district = t.getInt("di"); x.progress = t.getDouble("p"); x.variant = t.getInt("v");
            x.prepared = t.getBoolean("prep");
            if (t.contains("pe")) x.pending = DType.valueOf(t.getString("pe"));
            if (t.contains("hub")) try { x.hub = Hub.valueOf(t.getString("hub")); } catch (Exception ignored) {}
            if (t.contains("own")) try { x.owner = Faction.valueOf(t.getString("own")); } catch (Exception ignored) {}
            if (t.hasUUID("sign")) x.sign = t.getUUID("sign");
            x.tall = t.getBoolean("tall"); x.style = t.getInt("sty"); x.rubble = t.getBoolean("rub");
            return x;
        }
    }

    public static final class District {
        public int id;
        public DType type;
        public int mode;                // промышленный: 0 — товары, 1 — префабы
        public String name = "";
        public final List<Long> tiles = new ArrayList<>();
        /** Постройки района (имена Building) и та, что строится сейчас. */
        public final List<String> buildings = new ArrayList<>();
        public String queued = "";
        public double qProgress;

        /** Слотов под постройки: по одному на клетку района. */
        public int slots() { return Math.max(1, tiles.size()); }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("id", id); t.putString("t", type.name()); t.putInt("m", mode); t.putString("n", name);
            t.putLongArray("tl", tiles.stream().mapToLong(Long::longValue).toArray());
            t.putString("b", String.join(",", buildings)); t.putString("q", queued); t.putDouble("qp", qProgress);
            return t;
        }

        static District load(CompoundTag t) {
            District d = new District();
            d.id = t.getInt("id"); d.type = DType.valueOf(t.getString("t")); d.mode = t.getInt("m"); d.name = t.getString("n");
            for (long k : t.getLongArray("tl")) d.tiles.add(k);
            for (String b : t.getString("b").split(",")) if (!b.isEmpty()) d.buildings.add(b);
            d.queued = t.getString("q"); d.qProgress = t.getDouble("qp");
            return d;
        }
    }

    public boolean founded;
    /** Город поставлен генерацией мира (мир «Город Стужи»): старый город уже стоит, клетки готовы. */
    public boolean prebuilt;
    /** Во сколько раз генератор старого города мощнее обычного стартового (по числу кварталов при основании). */
    public double genScale = 1;
    public BlockPos center = BlockPos.ZERO;
    public int radius = 4;
    public final Map<Long, Tile> tiles = new LinkedHashMap<>();
    public final Map<Integer, District> districts = new LinkedHashMap<>();
    int nextDistrict = 1;

    // ------------------------------------------------------------------ экономика
    public final double[] stock = new double[Res.values().length];
    public double pop = 8000;
    public int week = 1;
    public double weekFrac;                 // доля текущей недели
    public long weekMs = 24L * 3600 * 1000;  // длина недели в реальном времени
    public double speed = 1;
    public double tempBase = -25;          // уличная температура (до погодных событий)
    public double tempStorm;               // добавка от бури (≤0)
    public int genPower = 2;               // 1..4 — режим генератора
    public int genLevel = 1;
    /** Беды города 0..100: холод, голод, нищета, болезни, преступность. */
    public final double[] trouble = new double[5];
    public static final String[] TROUBLE = {"Холод", "Голод", "Нищета", "Болезни", "Преступность"};
    public UUID steward;
    public String stewardName = "";
    public final Map<UUID, Double> merit = new HashMap<>();   // заслуги игроков (сдано на склад)
    long lastMs;
    /** Изученные идеи: идея → путь (0/1). Текущее исследование. */
    public final java.util.EnumMap<Idea, Integer> ideas = new java.util.EnumMap<>(Idea.class);
    public Idea research;
    public int researchWay;
    public double researchProg;
    public int teams;
    /** Пустошь вокруг города и сюжет сезона. */
    public final Wastes wastes = new Wastes();
    public final Story story = new Story();
    public final Season season = new Season();
    public final Generator gen = new Generator();
    public final Wilds.State wilds = new Wilds.State();
    public final Life life = new Life();
    public final Happen happen = new Happen();
    public final Economy eco = new Economy();
    /** Паровые автоматоны города (каждый — 60 рабочих рук). */
    public int automatons;
    /** Метеостанции в городе (позиции): с ними виден прогноз бурь. */
    public final java.util.Set<Long> stations = new java.util.HashSet<>();
    /** Канатная дорога: пары опор (позиции). */
    public final java.util.List<long[]> ropes = new java.util.ArrayList<>();
    /** Кварталы фракций: главы, пропуска, ворота. */
    public final Quarters quarters = new Quarters();
    /** Общество: фракции, законы, Совет, выборы. */
    public final Society soc = new Society();
    /** Гражданская жизнь: требования, подполье, суд, газета, трибуна, Капитан, репутация. */
    public final Civic civ = new Civic();
    /** Город и районы: рост ввысь, износ, гаснущие окна, стройки, трамвай, завалы, облик по фракциям. */
    public final Urban urb = new Urban();

    /** Мгновенные расчёты (не хранятся): потоки в неделю и показатели. */
    public final double[] rate = new double[Res.values().length];
    public double heatSupply, heatDemand, heatRatio = 1, workforce, workNeed, workEff = 1, shelter, fuelBurn;

    public double temperature() { return tempBase + tempStorm; }

    // ================================================================== основание
    public void found(ServerLevel l, BlockPos at, int radius) { found(l, at, radius, false); }

    /** prebuilt — мир «Город Стужи»: план старого города из {@link CityPlan}, постройки уже стоят. */
    public void found(ServerLevel l, BlockPos at, int radius, boolean prebuilt) {
        this.prebuilt = prebuilt;
        tiles.clear();
        districts.clear();
        nextDistrict = 1;
        this.radius = radius;
        center = at.immutable();
        founded = true;
        week = 1;
        weekFrac = 0;
        pop = 8000;
        genPower = 2;
        genLevel = 1;
        java.util.Arrays.fill(trouble, 0);
        soc.reset();
        ideas.clear();
        research = null;
        story.reset();
        tempStorm = 0;
        tempBase = -25;
        stock[Res.FUEL.ordinal()] = 6000;
        stock[Res.FOOD.ordinal()] = 5000;
        stock[Res.MATERIALS.ordinal()] = 2500;
        stock[Res.GOODS.ordinal()] = 600;
        stock[Res.PREFABS.ordinal()] = 1200;
        stock[Res.HEATSTAMPS.ordinal()] = 240;
        stock[Res.CORES.ordinal()] = 0;
        Random rnd = new Random(at.asLong() ^ 0x5EEDL);
        for (long[] qr : Hex.within(radius)) {
            Tile t = new Tile();
            t.q = (int) qr[0];
            t.r = (int) qr[1];
            t.variant = rnd.nextInt(1 << 12);
            int d = Hex.dist(t.q, t.r);
            if (d >= 2 && rnd.nextFloat() < 0.32F) {
                float f = rnd.nextFloat();
                t.dep = f < 0.30F ? Dep.COAL : f < 0.58F ? Dep.MATERIALS : f < 0.78F ? Dep.PREFABS : f < 0.92F ? Dep.OIL : Dep.CORES;
                t.depLeft = t.dep.amount * (0.7 + rnd.nextDouble() * 0.6);
            }
            tiles.put(t.key(), t);
        }
        // гарантированные залежи во втором кольце: уголь, лом, руины
        Dep[] must = {Dep.COAL, Dep.MATERIALS, Dep.PREFABS, Dep.COAL};
        int k = 0;
        for (long[] qr : Hex.within(2)) {
            if (k >= must.length) break;
            Tile t = tiles.get(Hex.key((int) qr[0], (int) qr[1]));
            if (Hex.dist(t.q, t.r) == 2 && (t.q + 2 * t.r) % 3 == 0) {
                t.dep = must[k++];
                t.depLeft = t.dep.amount;
            }
        }
        if (prebuilt) {
            foundOld(rnd);
            wastes.generate(this, rnd);
            lastMs = System.currentTimeMillis();
            Builder.foundWorld(l, this);
            story.announce(l.getServer(), this);
            setDirty();
            return;
        }
        // центр — генератор, первое кольцо — стартовый город
        Tile c = tiles.get(Hex.key(0, 0));
        c.state = TState.BUILT;
        newDistrict(c, DType.GENERATOR);
        DType[] ring = {DType.HOUSING, DType.HOUSING, DType.FOOD, DType.EXTRACTION, DType.HOUSING, null};
        for (int i = 0; i < 6; i++) {
            Tile t = tiles.get(Hex.key(Hex.NEIGH[i][0], Hex.NEIGH[i][1]));
            t.dep = ring[i] == DType.EXTRACTION ? Dep.COAL : Dep.NONE;
            t.depLeft = t.dep.amount;
            t.state = ring[i] == null ? TState.CLEAR : TState.BUILT;
            if (ring[i] != null) {
                District near = adjacentDistrict(t, ring[i]);
                if (near != null) { near.tiles.add(t.key()); t.district = near.id; }
                else newDistrict(t, ring[i]);
            }
        }
        wastes.generate(this, rnd);
        lastMs = System.currentTimeMillis();
        Builder.foundWorld(l, this);
        story.announce(l.getServer(), this);
        setDirty();
    }

    /** Старый город по плану: генератор, два застроенных кольца; залежи — только снаружи. */
    void foundOld(Random rnd) {
        int housing = 0, built = 0;
        java.util.List<Tile> order = new java.util.ArrayList<>(tiles.values());
        order.sort(java.util.Comparator.comparingInt((Tile t) -> Hex.dist(t.q, t.r)).thenComparingInt(t -> t.q * 31 + t.r));
        for (Tile t : order) {
            if (!CityPlan.inOld(t.q, t.r)) continue;
            DType type = CityPlan.type(t.q, t.r);
            t.variant = CityPlan.variant(t.q, t.r);
            t.dep = type == DType.EXTRACTION ? Dep.COAL : Dep.NONE;
            t.depLeft = t.dep.amount;
            if (type == null) { t.state = TState.CLEAR; continue; }
            t.state = TState.BUILT;
            built++;
            if (type == DType.HOUSING) housing++;
            if (type == DType.GENERATOR) { newDistrict(t, type); continue; }
            District near = adjacentDistrict(t, type);
            if (near != null) { near.tiles.add(t.key()); t.district = near.id; }
            else newDistrict(t, type);
        }
        // гарантированные залежи в четвёртом кольце
        Dep[] must = {Dep.COAL, Dep.MATERIALS, Dep.PREFABS, Dep.COAL, Dep.OIL};
        int k = 0;
        for (Tile t : order) {
            if (k >= must.length) break;
            if (Hex.dist(t.q, t.r) == 4 && (t.q + 2 * t.r) % 3 == 0) { t.dep = must[k++]; t.depLeft = t.dep.amount; }
        }
        // население под жильё старого города (как в обычном начале: жилья чуть меньше, чем людей)
        pop = (int) (housing * DType.SHELTER * 1.06);
        double m = pop / 8000.0;
        for (Res r : Res.values()) stock[r.ordinal()] *= m;
        genPower = 3;
        genScale = Math.max(1, built / 6.0);   // обычный старт — 6 кварталов вокруг генератора
    }

    District newDistrict(Tile t, DType type) {
        District d = new District();
        d.id = nextDistrict++;
        d.type = type;
        d.name = type.ru + " район №" + d.id;
        d.tiles.add(t.key());
        districts.put(d.id, d);
        t.district = d.id;
        return d;
    }

    public Tile tile(int q, int r) { return tiles.get(Hex.key(q, r)); }

    public District districtOf(Tile t) { return t == null ? null : districts.get(t.district); }

    District adjacentDistrict(Tile t, DType type) {
        for (int[] n : Hex.NEIGH) {
            Tile o = tile(t.q + n[0], t.r + n[1]);
            if (o == null) continue;
            District d = districts.get(o.district);
            if (d != null && d.type == type && (o.state == TState.BUILT || o.state == TState.BUILDING)) return d;
        }
        return null;
    }

    boolean nearOpen(Tile t) {
        for (int[] n : Hex.NEIGH) {
            Tile o = tile(t.q + n[0], t.r + n[1]);
            if (o != null && o.state != TState.ICE && o.state != TState.BREAKING) return true;
        }
        return false;
    }

    // ================================================================== приказы (карта)
    public static final int BREAK_STAMPS = 5, BREAK_PREFABS = 30, BREAK_WORKERS = 200, BUILD_WORKERS = 300;
    public static final double BREAK_DAYS = 1.0;

    /** Заказать постройку в районе клетки. */
    public void addBuilding(ServerPlayer p, Tile t, Building b) {
        if (!canAct(p)) { say(p, "Постройки заказывает распорядитель.", ChatFormatting.RED); return; }
        District d = districtOf(t);
        if (d == null || t.state != TState.BUILT) { say(p, "Выберите построенный район.", ChatFormatting.RED); return; }
        if (d.type != b.type) { say(p, b.ru + " ставится только в район «" + b.type.ru + "».", ChatFormatting.RED); return; }
        if (d.buildings.contains(b.name())) { say(p, "В этом районе уже есть: " + b.ru + ".", ChatFormatting.RED); return; }
        if (!d.queued.isEmpty()) { say(p, "В районе уже идёт стройка: " + Building.valueOf(d.queued).ru + ".", ChatFormatting.RED); return; }
        if (d.buildings.size() >= d.slots()) { say(p, "Все слоты района заняты (" + d.slots() + "). Расширьте район ещё на клетку — откроется слот.", ChatFormatting.RED); return; }
        if (!pay(p, b.stamps, b.prefabs)) return;
        d.queued = b.name();
        d.qProgress = 0;
        setDirty();
        broadcast("В районе «" + d.name + "» заложена постройка: " + b.ru + ". " + b.desc, ChatFormatting.AQUA);
    }

    public void removeBuilding(ServerPlayer p, Tile t, Building b) {
        if (!canAct(p)) return;
        District d = districtOf(t);
        if (d == null || !d.buildings.remove(b.name())) return;
        setDirty();
        broadcast("В районе «" + d.name + "» снесена постройка: " + b.ru + ".", ChatFormatting.GRAY);
    }

    public boolean canAct(ServerPlayer p) {
        if (civ.captain) return p.hasPermissions(2);   // при Капитане решает только он (и администрация)
        return p.hasPermissions(2) || (steward != null && steward.equals(p.getUUID()));
    }

    private boolean pay(ServerPlayer p, int stamps, int prefabs) {
        if (stock[Res.HEATSTAMPS.ordinal()] < stamps || stock[Res.PREFABS.ordinal()] < prefabs) {
            say(p, "Не хватает: нужно " + stamps + " теплоталонов и " + prefabs + " префабов.", ChatFormatting.RED);
            return false;
        }
        stock[Res.HEATSTAMPS.ordinal()] -= stamps;
        stock[Res.PREFABS.ordinal()] -= prefabs;
        return true;
    }

    public static void say(ServerPlayer p, String s, ChatFormatting c) { Notes.send(p, Notes.guess(s) == Notes.Cat.CITY ? Notes.Cat.PERSONAL : Notes.guess(s), s, c); }

    public void frostbreak(ServerPlayer p, Tile t) {
        if (t == null || t.state != TState.ICE) { say(p, "Эта клетка уже не во льду.", ChatFormatting.RED); return; }
        if (!nearOpen(t)) { say(p, "Ледолом идёт только от расчищенной земли: выберите клетку рядом с городом.", ChatFormatting.RED); return; }
        if (!pay(p, BREAK_STAMPS, BREAK_PREFABS)) return;
        t.state = TState.BREAKING;
        t.progress = 0;
        setDirty();
        broadcast("Ледолом: бригады вышли на клетку " + t.q + ":" + t.r + (t.dep != Dep.NONE ? " — под льдом " + t.dep.ru.toLowerCase() : ""), ChatFormatting.AQUA);
    }

    public void build(ServerPlayer p, Tile t, DType type) {
        if (t == null || t.state != TState.CLEAR) { say(p, "Строить можно только на расчищенной клетке.", ChatFormatting.RED); return; }
        if (type == DType.GENERATOR) return;
        if (type == DType.EXTRACTION && t.dep == Dep.NONE) { say(p, "Добывающий район ставят на залежь.", ChatFormatting.RED); return; }
        if (type != DType.EXTRACTION && t.dep != Dep.NONE) { say(p, "На залежи ставят только добывающий район.", ChatFormatting.RED); return; }
        District near = adjacentDistrict(t, type);
        int stamps = near != null ? type.stamps / 2 : type.stamps, prefabs = near != null ? type.prefabs / 2 : type.prefabs;
        if (way(Idea.PREFABS2) == 1) prefabs = (int) (prefabs * 0.7);
        if (!pay(p, stamps, prefabs)) return;
        if (near != null) { near.tiles.add(t.key()); t.district = near.id; }
        else newDistrict(t, type);
        t.pending = type;
        t.state = TState.BUILDING;
        if (type == DType.HOUSING) t.style = Urban.styleFor(this);
        Urban.startBuild(this, p.serverLevel(), t);
        t.progress = 0;
        setDirty();
        broadcast((near != null ? "Расширение: " + near.name : "Новый район: " + type.ru.toLowerCase()) + " — стройка на клетке " + t.q + ":" + t.r, ChatFormatting.GOLD);
    }

    public int way(Idea i) { Integer w = ideas.get(i); return w == null ? -1 : w; }

    public boolean hubOpen(Hub h) { return h.need == null || ideas.containsKey(h.need); }

    public void buildHub(ServerPlayer p, Tile t, Hub h) {
        if (t == null || t.state != TState.CLEAR || t.dep != Dep.NONE) { say(p, "Хаб ставят на расчищенную клетку без залежи.", ChatFormatting.RED); return; }
        if (!hubOpen(h)) { say(p, "Сначала нужна идея «" + h.need.ru + "».", ChatFormatting.RED); return; }
        if (!pay(p, h.stamps, h.prefabs)) return;
        t.hub = h;
        t.pending = null;
        t.state = TState.BUILDING;
        Urban.startBuild(this, p.serverLevel(), t);
        t.progress = 0;
        setDirty();
        broadcast("Стройка хаба: " + h.ru + " на клетке " + t.q + ":" + t.r, ChatFormatting.GOLD);
    }

    public void startResearch(ServerPlayer p, Idea i, int w) {
        if (research != null) { say(p, "Уже идёт исследование: " + research.ru, ChatFormatting.RED); return; }
        if (ideas.containsKey(i)) { say(p, "Идея уже воплощена.", ChatFormatting.RED); return; }
        if (i.need != null && !ideas.containsKey(i.need)) { say(p, "Сначала: «" + i.need.ru + "».", ChatFormatting.RED); return; }
        if (stock[Res.HEATSTAMPS.ordinal()] < i.stamps) { say(p, "Нужно " + i.stamps + " теплоталонов.", ChatFormatting.RED); return; }
        stock[Res.HEATSTAMPS.ordinal()] -= i.stamps;
        research = i;
        researchWay = w & 1;
        researchProg = 0;
        setDirty();
        broadcast("Исследование: «" + i.ru + "» — путь «" + i.ways[researchWay][0] + "».", ChatFormatting.AQUA);
    }

    void finishResearch() {
        Idea i = research;
        ideas.put(i, researchWay);
        for (Faction f : Faction.values()) soc.trust.put(f, Society.clamp(soc.trust.get(f) + i.fit(researchWay, f) * 3.0));
        for (int k = 0; k < 3; k++) soc.zeit[k] = Math.max(-100, Math.min(100, soc.zeit[k] + i.axes[researchWay][k] * 4));
        genLevel = 1 + (ideas.containsKey(Idea.GEN2) ? 1 : 0) + (ideas.containsKey(Idea.GEN3) ? 1 : 0);
        broadcast("Идея воплощена: «" + i.ru + "» (" + i.ways[researchWay][0] + "). " + i.ways[researchWay][1], ChatFormatting.AQUA);
        research = null;
    }

    public int hubCount(Hub h) {
        int n = 0;
        for (Tile t : tiles.values()) if (t.hub == h && t.state == TState.BUILT) n++;
        return n;
    }

    /** Сколько тепла доходит до клетки: общий запас тепла, рядом обогрев, генератор в центре, бани и теплицы в районе. */
    public double tileHeat(Tile t) {
        double k = heatRatio;
        if (nearHub(t, Hub.HEATING)) k *= 1.25;
        int dist = Hex.dist(t.q, t.r);
        k *= dist <= 1 ? 1.15 : dist >= 4 ? 0.9 : 1;
        District d = districtOf(t);
        if (d != null && (Building.in(d, Building.BATHS) || Building.in(d, Building.HOTHOUSE))) k *= 1.1;
        if (t.hub == null && d != null && d.type == DType.GENERATOR) k = Math.max(k, 1.2);
        return Math.max(0, Math.min(1.3, k));
    }

    boolean nearHub(Tile t, Hub h) {
        for (int[] n : Hex.NEIGH) {
            Tile o = tile(t.q + n[0], t.r + n[1]);
            if (o != null && o.hub == h && o.state == TState.BUILT) return true;
        }
        return false;
    }

    public void demolish(ServerPlayer p, Tile t) {
        if (t == null || (t.state != TState.BUILT && t.state != TState.BUILDING)) return;
        District d = districtOf(t);
        if (t.hub != null) {
            stock[Res.PREFABS.ordinal()] += t.hub.prefabs / 3.0;
            t.hub = null;
        } else {
            if (d == null || d.type == DType.GENERATOR) { say(p, "Генератор не сносят.", ChatFormatting.RED); return; }
            stock[Res.PREFABS.ordinal()] += d.type.prefabs / 3.0;
            d.tiles.remove((Long) t.key());
            if (d.tiles.isEmpty()) districts.remove(d.id);
        }
        t.district = 0;
        t.pending = null;
        t.state = TState.DEMOLISH;
        t.progress = 0;
        setDirty();
        broadcast("Снос клетки " + t.q + ":" + t.r + " — треть префабов вернётся на склад.", ChatFormatting.GRAY);
    }

    public void toggleMode(ServerPlayer p, Tile t) {
        District d = districtOf(t);
        if (d == null || d.type != DType.INDUSTRIAL) return;
        d.mode = 1 - d.mode;
        setDirty();
        broadcast(d.name + " теперь делает " + (d.mode == 0 ? "товары" : "префабы"), ChatFormatting.GOLD);
    }

    public void power(ServerPlayer p, int delta) {
        if (gen.broken && genPower + delta > 2) { if (p != null) Notes.send(p, Notes.Cat.CITY, "Генератор в аварии: выше режима 2 нельзя, пока не починят вентили.", ChatFormatting.RED); return; }
        genPower = Math.max(1, Math.min(4, genPower + delta));
        setDirty();
        broadcast("Генератор переведён в режим " + genPower + " из 4" + (genPower == 4 ? " — перегрузка!" : ""), ChatFormatting.GOLD);
    }

    public void broadcast(String s, ChatFormatting c) {
        MinecraftServer srv = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (srv != null) Notes.all(srv, this, Notes.guess(s), s, c);
    }

    /** Личная статистика: минуты в городе, разведки, голоса, сдано на склад, обморожения. */
    public static final int ST_MIN = 0, ST_SCOUT = 1, ST_VOTE = 2, ST_DELIVER = 3, ST_STAMPS = 4, ST_FROST = 5, ST_STOKE = 6, ST_THIEF = 7, ST_HELP = 8, ST_KILL = 9, ST_FIND = 10, ST_ZIP = 11, ST_FIX = 12, ST_N = 13;
    public final java.util.Map<java.util.UUID, int[]> stats = new java.util.HashMap<>();

    public void stat(java.util.UUID u, int k, int add) {
        stats.computeIfAbsent(u, x -> new int[ST_N])[k] += add;
        setDirty();
    }

    // ================================================================== расчёт недели
    public double coldFactor() { return 1 + Math.max(0, (-20 - temperature()) / 20.0); }

    public static double genHeat(int power, int level) { return 110.0 * power * (1 + 0.5 * (level - 1)); }

    public static double genBurn(int power, int level) { return 320.0 * Math.pow(power, 1.3) * (1 + 0.3 * (level - 1)); }

    /** Пересчитать потоки (в неделю) по текущему состоянию. */
    public void compute() {
        java.util.Arrays.fill(rate, 0);
        Law.Effects e = soc.effects();
        double sick = trouble[3] / 100.0;
        workforce = pop * 0.55 * (1 - 0.3 * sick) * e.workMul * (soc.tension > 80 ? 0.9 : 1)
                * (1 - 0.05 * com.frostcity.people.People.protests() + 0.03 * com.frostcity.people.People.rallies()) + automatons * 60;
        workNeed = 0;
        heatDemand = 0;
        shelter = 0;
        teams = 0;
        double upkeep = 0;
        double cf = coldFactor() * e.heatMul;
        int ins = way(Idea.INSULATION), gh = way(Idea.GREENHOUSE2), mn = way(Idea.MINES2), pf = way(Idea.PREFABS2), tm = way(Idea.TEAMS2);
        for (Tile t : tiles.values()) {
            if (t.state == TState.BREAKING) workNeed += BREAK_WORKERS;
            if (t.state == TState.BUILDING || t.state == TState.DEMOLISH) workNeed += BUILD_WORKERS;
            if (t.state != TState.BUILT) continue;
            if (t.hub != null) {
                workNeed += t.hub.workers * (t.hub == Hub.WATCH && way(Idea.WATCH) == 1 ? 0.6 : 1);
                heatDemand += t.hub.heat * cf;
                upkeep += t.hub.upkeep;
                continue;
            }
            District d = districtOf(t);
            if (d == null) continue;
            double heat = d.type.heat, up = d.type.upkeep, wk = d.type.workers;
            if (d.type == DType.HOUSING) { shelter += DType.SHELTER * (Building.in(d, Building.BARRACKS) ? 1.3 : 1); if (ins == 0) heat *= 0.75; if (ins == 1) { heat *= 0.8; up *= 0.8; } }
            if (Building.in(d, Building.BATHS)) heat += 10.0 / Math.max(1, d.tiles.size());
            if (Building.in(d, Building.HOTHOUSE)) heat += 20.0 / Math.max(1, d.tiles.size());
            if (Building.in(d, Building.SORTING)) wk *= 0.9;
            if (d.type == DType.LOGISTICS && Building.in(d, Building.DOGS)) teams += 8.0 / Math.max(1, d.tiles.size());
            if (d.type == DType.FOOD && gh == 1) heat *= 0.7;
            if (d.type == DType.EXTRACTION && mn == 1) wk *= 0.8;
            if (d.type == DType.LOGISTICS) teams += (int) (DType.TEAMS * (tm == 0 ? 1.5 : tm == 1 ? 1.3 : 1));
            if (nearHub(t, Hub.HEATING)) heat *= 0.7;
            if (nearHub(t, Hub.MAINTENANCE)) up *= 0.6;
            workNeed += wk;
            heatDemand += heat * cf;
            upkeep += up;
        }
        shelter *= e.shelterMul;
        heatDemand *= 1 - 0.05 * Math.min(3, hubCount(Hub.WINDBREAK));
        workEff = workNeed <= 0 ? 1 : Math.min(1, workforce / workNeed);
        workEff *= 1 - urb.avgWear(this) / 300;   // ветхие районы работают хуже
        boolean fuel = stock[Res.FUEL.ordinal()] > 0;
        int g2 = way(Idea.GEN2), g3 = way(Idea.GEN3);
        double heatK = (g2 == 0 ? 1.1 : 1) * (g3 == 0 ? 1.1 : 1), burnK = (g2 == 1 ? 0.9 : 1) * (g3 == 1 ? 0.9 : 1) * (hubCount(Hub.FUEL) > 0 ? 0.95 : 1);
        fuelBurn = genBurn(genPower, genLevel) * burnK * (1 + (genScale - 1) * 0.5);
        heatSupply = fuel ? genHeat(genPower, genLevel) * heatK * gen.heatMul() * genScale : 0;
        rate[Res.FUEL.ordinal()] -= fuel ? fuelBurn : 0;
        // резервный котёл: без топлива жжёт материалы и даёт треть тепла
        gen.boilerOn = !fuel && gen.boiler && stock[Res.MATERIALS.ordinal()] > 1;
        if (gen.boilerOn) {
            heatSupply = genHeat(Math.min(genPower, 2), genLevel) * heatK * 0.35 * genScale;
            rate[Res.MATERIALS.ordinal()] -= fuelBurn * 0.3;
        }
        heatRatio = heatDemand <= 0 ? 1 : Math.min(1, heatSupply / heatDemand);
        double warm = 0.4 + 0.6 * heatRatio;          // в холодных цехах работа идёт хуже
        for (Tile t : tiles.values()) {
            if (t.state != TState.BUILT || t.hub != null) continue;
            District d = districtOf(t);
            if (d == null) continue;
            double k = workEff * warm;
            switch (d.type) {
                case FOOD -> {
                    double bm = 1 + (Building.in(d, Building.COMPOST) ? 0.25 : 0) + (Building.in(d, Building.HOTHOUSE) ? 0.4 : 0) + (Building.in(d, Building.SMOKEHOUSE) ? 0.15 : 0);
                    rate[Res.FOOD.ordinal()] += DType.FOOD_OUT * k * (gh == 0 ? 1.3 : gh == 1 ? 1.2 : 1) * bm;
                }
                case EXTRACTION -> {
                    if (t.dep.res != null && t.depLeft > 0) {
                        double m = (mn == 0 ? 1.3 : mn == 1 ? 1.2 : 1) * (nearHub(t, Hub.FUEL) ? 1.2 : 1) * (t.dep == Dep.PREFABS && pf == 1 ? 1.5 : 1)
                                * (1 + (Building.in(d, Building.HAMMER) ? 0.3 : 0) + (Building.in(d, Building.SORTING) ? 0.15 : 0) + (Building.in(d, Building.SHAFTS) ? 0.1 : 0));
                        rate[t.dep.res.ordinal()] += t.dep.perWeek * k * m;
                    }
                }
                case INDUSTRIAL -> {
                    if (stock[Res.MATERIALS.ordinal()] > 0) {
                        if (d.mode == 0) rate[Res.GOODS.ordinal()] += DType.GOODS_OUT * k * (Building.in(d, Building.WORKSHOPS) ? 1.35 : 1);
                        else rate[Res.PREFABS.ordinal()] += DType.PREFAB_OUT * k * (pf == 0 ? 1.4 : 1) * (Building.in(d, Building.ASSEMBLY) ? 1.35 : 1);
                    }
                }
                default -> {}
            }
        }
        rate[Res.MATERIALS.ordinal()] -= upkeep - e.matAdd;
        // постройки с фиксированным доходом (раз на район)
        rate[Res.HEATSTAMPS.ordinal()] += 25 * Building.count(this, Building.RENT);
        rate[Res.GOODS.ordinal()] += 30 * Building.count(this, Building.SMOKEHOUSE);
        rate[Res.MATERIALS.ordinal()] += 200 * Building.count(this, Building.SMELTER);
        rate[Res.FOOD.ordinal()] -= pop * 0.12 * e.foodMul * (1 - 0.08 * Math.min(3, Building.count(this, Building.KITCHEN)));
        rate[Res.GOODS.ordinal()] -= pop * 0.015;
        rate[Res.FUEL.ordinal()] += e.fuelAdd;
        wastes.rates(this, rate);
        rate[Res.HEATSTAMPS.ordinal()] += pop * 0.008 * (1 - trouble[4] / 200.0) * e.stampsMul + e.stampsAdd;
    }

    // ================================================================== ход времени
    public void tick(ServerLevel l) {
        if (l.getGameTime() % 20 == 0) civ.tick(this, l.getServer());
        if (founded) urb.tick(this, l);
        long now = System.currentTimeMillis();
        if (lastMs == 0) lastMs = now;
        long dms = Math.min(60_000L, Math.max(0, now - lastMs));
        lastMs = now;
        if (!founded) return;
        season.tick(l.getServer(), this);
        if (!season.live()) { compute(); return; }
        double dw = dms * speed / weekMs;
        compute();
        // стройки и ледолом
        double daysPerWeek = 7.0;
        for (Tile t : tiles.values()) {
            switch (t.state) {
                case BREAKING -> {
                    t.progress += dw * daysPerWeek / BREAK_DAYS * workEff * (Building.count(this, Building.ICEBREAKER) > 0 ? 1.5 : 1);
                    if (t.progress >= 1) { t.progress = 1; if (Builder.breakDone(l, this, t)) { t.state = TState.CLEAR; t.progress = 0; broadcast("Клетка " + t.q + ":" + t.r + " расчищена" + (t.dep != Dep.NONE ? ": открыта залежь — " + t.dep.ru.toLowerCase() : ""), ChatFormatting.AQUA); } }
                }
                case BUILDING -> {
                    DType ty = t.pending == null ? DType.HOUSING : t.pending;
                    int days = t.hub != null ? t.hub.days : ty.days;
                    t.progress += dw * daysPerWeek / days * workEff;
                    if (t.progress >= 1) { t.progress = 1; if (Builder.buildDone(l, this, t)) { t.state = TState.BUILT; t.pending = null; Signs.update(l, this, t); District d = districtOf(t); broadcast("Построено: " + (t.hub != null ? t.hub.ru : d != null ? d.name : ty.ru) + " (клетка " + t.q + ":" + t.r + ")", ChatFormatting.GREEN); } }
                }
                case DEMOLISH -> {
                    t.progress += dw * daysPerWeek / 0.5;
                    if (t.sign != null) Signs.remove(l, t);
                    if (t.progress >= 1) { t.progress = 1; if (Builder.demolishDone(l, this, t)) { t.state = TState.CLEAR; t.progress = 0; Urban.rubble(this, l, t); } }
                }
                default -> {}
            }
        }
        // постройки в районах
        for (District d : districts.values()) {
            if (d.queued.isEmpty()) continue;
            Building b;
            try { b = Building.valueOf(d.queued); } catch (Exception ex) { d.queued = ""; continue; }
            d.qProgress += dw * daysPerWeek / b.days * workEff;
            if (d.qProgress >= 1) {
                d.buildings.add(b.name());
                d.queued = "";
                d.qProgress = 0;
                if (b.likes != null) soc.trust.merge(b.likes, 5.0, (a, x) -> Math.min(100, a + x));
                if (b.dislikes != null) soc.trust.merge(b.dislikes, -4.0, (a, x) -> Math.max(0, a + x));
                for (long k : d.tiles) { Tile tt = tiles.get(k); if (tt != null) Signs.update(l, this, tt); }
                broadcast("Готово: " + b.ru + " в районе «" + d.name + "»." + (b.likes != null ? " Довольна фракция «" + b.likes.ru + "»." : ""), ChatFormatting.GREEN);
                Life.log(this, "Построено: " + b.ru + " в районе «" + d.name + "».");
                setDirty();
            }
        }
        // запасы
        for (Res r : Res.values()) {
            int i = r.ordinal();
            stock[i] = Math.max(0, stock[i] + rate[i] * dw);
        }
        for (Tile t : tiles.values()) {
            District d = districtOf(t);
            if (t.state == TState.BUILT && d != null && d.type == DType.EXTRACTION && t.dep.res != null && t.depLeft > 0) {
                t.depLeft -= t.dep.perWeek * workEff * dw;
                if (t.depLeft <= 0) { t.depLeft = 0; broadcast("Залежь на клетке " + t.q + ":" + t.r + " выработана.", ChatFormatting.YELLOW); }
            }
        }
        if (research != null) {
            researchProg += dw / (research.weeks * (hubCount(Hub.INSTITUTE) > 0 ? 0.5 : 1));
            if (researchProg >= 1) finishResearch();
        }
        troubles(dw);
        soc.tick(this, l.getServer(), dw);
        wastes.tick(l, this, dw);
        story.tick(l, this, dw);
        gen.tick(l, this, dw);
        weekFrac += dw;
        if (weekFrac >= 1) {
            weekFrac -= 1;
            week++;
            weekly();
            soc.weekly(this, l.getServer());
            civ.weekly(this, l.getServer());
            urb.weekly(this, l);
        }
        setDirty();
    }

    private void troubles(double dw) {
        double homeless = pop <= 0 ? 0 : Math.max(0, pop - shelter) / pop;
        Law.Effects e = soc.effects();
        double food = stock[Res.FOOD.ordinal()] > 1 ? 1 : ratio(Res.FOOD, pop * 0.12 * e.foodMul);
        double goods = stock[Res.GOODS.ordinal()] > 1 ? 1 : ratio(Res.GOODS, pop * 0.015);
        double mats = stock[Res.MATERIALS.ordinal()] > 1 ? 1 : 0.3;
        double[] target = new double[5];
        target[0] = clamp((100 * (1 - heatRatio) * 1.2 + 100 * homeless * 0.8) * e.coldMul + e.coldAdd);
        target[1] = clamp(100 * (1 - food) * 1.3);
        target[2] = clamp(100 * (1 - goods) * 0.55 + 100 * (1 - mats) * 0.6 + 40 * homeless + e.squalorAdd + proximitySqualor()
                + 3 * (Building.count(this, Building.BARRACKS) + Building.count(this, Building.HAMMER) + Building.count(this, Building.SMELTER))
                + 2 * Building.count(this, Building.COMPOST) - 2 * Building.count(this, Building.RENT));
        target[3] = clamp((trouble[0] + trouble[2]) * 0.5 * e.diseaseMul * (way(Idea.MEDICAL) == 0 ? 0.95 : 1) + e.diseaseAdd - 10 * Math.min(3, hubCount(Hub.MEDICAL))
                - 6 * Building.count(this, Building.BATHS) - 4 * Building.count(this, Building.SHAFTS));
        target[4] = clamp(((trouble[1] + trouble[2]) * 0.55 + soc.tension * 0.2) * e.crimeMul * (way(Idea.WATCH) == 0 ? 0.95 : 1) + e.crimeAdd - 12 * Math.min(3, hubCount(Hub.WATCH)));
        double k = Math.min(1, dw * 3.5);
        for (int i = 0; i < 5; i++) trouble[i] += (target[i] - trouble[i]) * k;
        // люди: смерти от холода, голода, болезней; прирост, когда спокойно
        double die = 0;
        if (trouble[0] > 40) die += (trouble[0] - 40) / 60 * 0.03 * (story.stormLevel >= 2 ? 1 - 0.25 * Math.min(2, hubCount(Hub.SHELTER)) : 1);
        if (trouble[1] > 40) die += (trouble[1] - 40) / 60 * 0.04;
        if (trouble[3] > 50) die += (trouble[3] - 50) / 50 * 0.02;
        double grow = (trouble[0] < 25 && trouble[1] < 20 && homeless < 0.05) ? 0.012 : 0;
        soc.deaths(pop * die * dw);
        deadWeek += pop * die * dw;
        pop = Math.max(0, pop * (1 + (grow - die) * dw));
    }

    /** Соседство (как во Frostpunk 2): добыча и заводы рядом с жильём — грязь и шум. */
    public double proximitySqualor() {
        int pairs = 0;
        for (Tile t : tiles.values()) {
            if (t.state != TState.BUILT || t.hub != null) continue;
            District d = districtOf(t);
            if (d == null || d.type != DType.HOUSING) continue;
            for (int[] n : Hex.NEIGH) {
                Tile o = tile(t.q + n[0], t.r + n[1]);
                if (o == null || o.state != TState.BUILT || o.hub != null) continue;
                District od = districtOf(o);
                if (od != null && (od.type == DType.EXTRACTION || od.type == DType.INDUSTRIAL)) pairs++;
            }
        }
        return Math.min(18, pairs * 3);
    }

    private double ratio(Res r, double need) {
        double in = Math.max(0, rate[r.ordinal()] + need);   // производство = поток + потребление
        return need <= 0 ? 1 : Math.min(1, in / need);
    }

    private static double clamp(double v) { return Math.max(0, Math.min(100, v)); }

    /** Сколько умерло за текущую неделю (для похорон). */
    public double deadWeek;

    private void weekly() {
        compute();
        int dead = (int) Math.round(deadWeek);
        deadWeek = 0;
        MinecraftServer srv = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (dead >= 3 && srv != null) com.frostcity.people.People.funeral(srv.overworld(), this, dead);
        if (srv != null) eco.weekly(this, srv.overworld());
        wastes.colonyWeekly(this);
        StringBuilder s = new StringBuilder("Неделя " + week + ". На улице " + Math.round(temperature()) + "°. Жителей " + Math.round(pop) + ". ");
        for (Res r : Res.values()) s.append(r.ru).append(' ').append(Math.round(stock[r.ordinal()])).append("; ");
        broadcast(s.toString(), ChatFormatting.WHITE);
        // плановое похолодание сезона (~3 месяца): каждую неделю-сутки на 0.2° холоднее, до −40 (в мглу будет −65)
        tempBase = Math.max(-40, tempBase - 0.2);
    }

    // ================================================================== сохранение
    @Override
    public CompoundTag save(CompoundTag t) {
        t.putBoolean("founded", founded);
        t.putBoolean("prebuilt", prebuilt);
        t.putDouble("genScale", genScale);
        t.putLong("center", center.asLong());
        t.putInt("radius", radius);
        ListTag tl = new ListTag();
        for (Tile x : tiles.values()) tl.add(x.save());
        t.put("tiles", tl);
        ListTag dl = new ListTag();
        for (District d : districts.values()) dl.add(d.save());
        t.put("districts", dl);
        t.putInt("nextD", nextDistrict);
        for (Res r : Res.values()) t.putDouble("s_" + r.name(), stock[r.ordinal()]);
        t.putDouble("pop", pop);
        t.putInt("week", week);
        t.putDouble("wf", weekFrac);
        t.putLong("weekMs", weekMs);
        t.putDouble("speed", speed);
        t.putDouble("temp", tempBase);
        t.putDouble("storm", tempStorm);
        t.putInt("gp", genPower);
        t.putInt("gl", genLevel);
        for (int i = 0; i < 5; i++) t.putDouble("tr" + i, trouble[i]);
        if (steward != null) { t.putUUID("stew", steward); t.putString("stewN", stewardName); }
        CompoundTag m = new CompoundTag();
        merit.forEach((k, v) -> m.putDouble(k.toString(), v));
        t.put("merit", m);
        t.put("soc", soc.save());
        t.put("wastes", wastes.save());
        t.put("notes", Notes.save());
        CompoundTag st = new CompoundTag();
        for (var e : stats.entrySet()) st.putIntArray(e.getKey().toString(), e.getValue());
        t.put("stats", st);
        t.put("story", story.save());
        t.put("season", season.save());
        t.put("gen", gen.save());
        t.put("named", com.frostcity.people.Named.save());
        t.putDouble("deadW", deadWeek);
        t.put("wilds", wilds.save());
        t.put("life", life.save());
        t.put("happen", happen.save());
        t.put("civ", civ.save());
        t.put("urb", urb.save());
        t.put("eco", eco.save());
        t.putInt("auto", automatons);
        t.putLongArray("stations", stations.stream().mapToLong(Long::longValue).toArray());
        long[] rp = new long[ropes.size() * 2];
        for (int i = 0; i < ropes.size(); i++) { rp[2 * i] = ropes.get(i)[0]; rp[2 * i + 1] = ropes.get(i)[1]; }
        t.putLongArray("ropes", rp);
        t.put("quarters", quarters.save());
        CompoundTag id = new CompoundTag();
        ideas.forEach((k, v) -> id.putInt(k.name(), v));
        t.put("ideas", id);
        if (research != null) { t.putString("res", research.name()); t.putInt("resW", researchWay); t.putDouble("resP", researchProg); }
        return t;
    }

    public static City load(CompoundTag t) {
        City c = new City();
        c.founded = t.getBoolean("founded");
        c.prebuilt = t.getBoolean("prebuilt");
        c.genScale = t.contains("genScale") ? Math.max(1, t.getDouble("genScale")) : 1;
        c.center = BlockPos.of(t.getLong("center"));
        c.radius = t.getInt("radius");
        for (Tag x : t.getList("tiles", Tag.TAG_COMPOUND)) { Tile tl = Tile.load((CompoundTag) x); c.tiles.put(tl.key(), tl); }
        for (Tag x : t.getList("districts", Tag.TAG_COMPOUND)) { District d = District.load((CompoundTag) x); c.districts.put(d.id, d); }
        c.nextDistrict = Math.max(1, t.getInt("nextD"));
        for (Res r : Res.values()) c.stock[r.ordinal()] = t.getDouble("s_" + r.name());
        c.pop = t.getDouble("pop");
        c.week = Math.max(1, t.getInt("week"));
        c.weekFrac = t.getDouble("wf");
        if (t.contains("weekMs")) c.weekMs = t.getLong("weekMs");
        c.speed = t.contains("speed") ? t.getDouble("speed") : 1;
        c.tempBase = t.contains("temp") ? t.getDouble("temp") : -25;
        c.tempStorm = t.getDouble("storm");
        c.genPower = Math.max(1, t.getInt("gp"));
        c.genLevel = Math.max(1, t.getInt("gl"));
        for (int i = 0; i < 5; i++) c.trouble[i] = t.getDouble("tr" + i);
        if (t.hasUUID("stew")) { c.steward = t.getUUID("stew"); c.stewardName = t.getString("stewN"); }
        CompoundTag m = t.getCompound("merit");
        for (String k : m.getAllKeys()) {
            try { c.merit.put(UUID.fromString(k), m.getDouble(k)); } catch (Exception e) { FrostCity.LOG.warn("bad merit key {}", k); }
        }
        c.soc.load(t.getCompound("soc"));
        c.wastes.load(t.getCompound("wastes"));
        Notes.load(t.getList("notes", net.minecraft.nbt.Tag.TAG_COMPOUND));
        CompoundTag st = t.getCompound("stats");
        for (String k : st.getAllKeys()) try {
            int[] a = st.getIntArray(k);
            c.stats.put(java.util.UUID.fromString(k), java.util.Arrays.copyOf(a, ST_N));
        } catch (Exception ignored) {}
        c.story.load(t.getCompound("story"));
        c.season.load(t.getCompound("season"), c);
        c.gen.load(t.getCompound("gen"));
        com.frostcity.people.Named.load(t.getCompound("named"));
        c.deadWeek = t.getDouble("deadW");
        c.wilds.load(t.getCompound("wilds"));
        c.life.load(t.getCompound("life"));
        c.happen.load(t.getCompound("happen"));
        c.civ.load(t.getCompound("civ"));
        c.urb.load(t.getCompound("urb"));
        c.eco.load(c, t.getCompound("eco"));
        c.automatons = t.getInt("auto");
        for (long v : t.getLongArray("stations")) c.stations.add(v);
        long[] rp = t.getLongArray("ropes");
        for (int i = 0; i + 1 < rp.length; i += 2) c.ropes.add(new long[]{rp[i], rp[i + 1]});
        c.quarters.load(t.getCompound("quarters"));
        CompoundTag id = t.getCompound("ideas");
        for (String k : id.getAllKeys()) try { c.ideas.put(Idea.valueOf(k), id.getInt(k)); } catch (Exception ignored) {}
        if (t.contains("res")) try { c.research = Idea.valueOf(t.getString("res")); c.researchWay = t.getInt("resW"); c.researchProg = t.getDouble("resP"); } catch (Exception ignored) {}
        return c;
    }
}
