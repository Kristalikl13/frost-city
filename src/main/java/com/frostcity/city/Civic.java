package com.frostcity.city;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Гражданская жизнь Предела (идеи 22–30): требования фракций со сроком, подполье обиженных фракций, суд и тюрьма,
 * еженедельная газета «Вести Предела», трибуна и урна на площади во время выборов, власть Капитана,
 * личная репутация каждого игрока у каждой фракции.
 */
public final class Civic {
    static final Random R = new Random();

    // ------------------------------------------------------------------ 22. требования фракций
    public static final class Demand {
        public Faction f;
        public int kind, target, until;
        public String text = "";

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("f", f.ordinal()); t.putInt("k", kind); t.putInt("t", target); t.putInt("u", until); t.putString("x", text);
            return t;
        }

        static Demand load(CompoundTag t) {
            Demand d = new Demand();
            d.f = Faction.values()[t.getInt("f")]; d.kind = t.getInt("k"); d.target = t.getInt("t"); d.until = t.getInt("u"); d.text = t.getString("x");
            return d;
        }
    }

    public final List<Demand> demands = new ArrayList<>();
    // 23. подполье
    public final EnumMap<Faction, Integer> low = new EnumMap<>(Faction.class);
    public final EnumSet<Faction> under = EnumSet.noneOf(Faction.class);
    // 24. тюрьма: игрок → [до (мс), x, y, z куда вернуть]
    public final Map<UUID, long[]> jail = new HashMap<>();
    public final Map<UUID, String> jailWhy = new HashMap<>();
    // 25. газета: номер недели и строки (первая — заголовок)
    public final List<List<String>> issues = new ArrayList<>();
    // 29. Капитан
    public boolean captain;
    public int captainUntil;
    // 30. репутация
    public final Map<UUID, EnumMap<Faction, Double>> rep = new HashMap<>();
    // 26. речи на трибуне за эти выборы
    public final Map<UUID, Integer> speeches = new HashMap<>();

    // ================================================================== репутация
    public double rep(UUID u, Faction f) {
        var m = rep.get(u);
        return m == null ? 0 : m.getOrDefault(f, 0.0);
    }

    public void addRep(UUID u, Faction f, double v) {
        if (u == null || f == null) return;
        rep.computeIfAbsent(u, k -> new EnumMap<>(Faction.class)).merge(f, v, (a, b) -> Math.max(-100, Math.min(100, a + b)));
    }

    /** Голос игрока: фракции, которым закон по душе, ценят «за», остальные — «против». */
    public void voted(ServerPlayer p, Law l, boolean yes) {
        for (Faction f : Faction.values()) {
            int fit = l.fit(f);
            if (fit == 0) continue;
            addRep(p.getUUID(), f, (fit > 0) == yes ? 2 : -2);
        }
    }

    /** Вес голоса игрока внутри своей фракции: уважаемых слушают больше. */
    public double weight(UUID u, Faction f) { return 1 + Math.max(0, rep(u, f)) / 50.0; }

    // ================================================================== еженедельно
    public void weekly(City c, MinecraftServer s) {
        demands(c, s);
        underground(c, s);
        captainWeek(c, s);
        newspaper(c);
        speeches.clear();
    }

    // ------------------------------------------------------------------ 22
    static final String[] KIND = {"построить район", "построить хаб", "дать городу тепло", "запасти еды", "успокоить город", "принять закон"};

    void demands(City c, MinecraftServer s) {
        // итоги
        for (var it = demands.iterator(); it.hasNext(); ) {
            Demand d = it.next();
            boolean met = met(c, d);
            if (!met && c.week < d.until) continue;
            it.remove();
            if (met) {
                c.soc.trust.merge(d.f, 12.0, (a, b) -> Math.min(100, a + b));
                for (var e : c.soc.member.entrySet()) if (e.getValue() == d.f) addRep(e.getKey(), d.f, 5);
                c.broadcast("Требование выполнено: «" + d.f.ru + "» довольна — " + d.text + ". Доверие +12.", ChatFormatting.GREEN);
                Life.log(c, "Выполнено требование фракции «" + d.f.ru + "»: " + d.text + ".");
            } else {
                c.soc.trust.merge(d.f, -15.0, (a, b) -> Math.max(0, a + b));
                c.broadcast("Требование сорвано: «" + d.f.ru + "» не дождалась — " + d.text + ". Доверие −15, фракция выходит на протест.", ChatFormatting.RED);
                Life.log(c, "Сорвано требование фракции «" + d.f.ru + "»: " + d.text + ".");
                ServerLevel l = s.overworld();
                com.frostcity.people.People.forceStart(l, c, d.f, 1);
            }
            c.setDirty();
        }
        // новые
        if (c.week < 2 || demands.size() >= 2 || R.nextFloat() > 0.6F) return;
        List<Faction> can = new ArrayList<>();
        for (Faction f : Faction.values()) if (c.soc.active.getOrDefault(f, false) && demands.stream().noneMatch(d -> d.f == f)) can.add(f);
        if (can.isEmpty()) return;
        Faction f = can.get(R.nextInt(can.size()));
        Demand d = make(c, f);
        if (d == null) return;
        demands.add(d);
        c.broadcast("Требование фракции «" + f.ru + "»: " + d.text + " — до " + d.until + "-й недели. Выполнит город — доверие вырастет, сорвёт — будет протест.", ChatFormatting.GOLD);
        c.setDirty();
    }

    Demand make(City c, Faction f) {
        Demand d = new Demand();
        d.f = f;
        d.until = c.week + 2;
        // по духу фракции: прогрессисты хотят построек и тепла, традиционалисты — еды и покоя, «разум» — законов
        int[] pool = f.axes[0] > 0 ? new int[]{0, 1, 2, 5} : new int[]{0, 3, 4, 5};
        d.kind = pool[R.nextInt(pool.length)];
        switch (d.kind) {
            case 0 -> {
                DType[] types = {DType.HOUSING, DType.FOOD, DType.INDUSTRIAL, DType.EXTRACTION};
                DType t = types[R.nextInt(types.length)];
                d.target = t.ordinal() * 1000 + countDistrictTiles(c, t) + 1;
                d.text = "новая клетка района «" + t.ru + "»";
            }
            case 1 -> {
                Hub[] want = f.axes[2] > 0 ? new Hub[]{Hub.INSTITUTE, Hub.MEDICAL, Hub.HEATING} : new Hub[]{Hub.MEDICAL, Hub.WATCH, Hub.COMM};
                Hub h = want[R.nextInt(want.length)];
                d.target = h.ordinal() * 1000 + c.hubCount(h) + 1;
                d.text = "построить «" + h.ru + "»";
            }
            case 2 -> { d.target = 100; d.text = "чтобы тепла хватало всем районам"; }
            case 3 -> {
                int now = (int) c.stock[Res.FOOD.ordinal()];
                d.target = Math.max(2000, (int) (now * 1.3));
                d.text = "запас еды не меньше " + d.target;
            }
            case 4 -> { d.target = 35; d.text = "напряжение в городе ниже 35%"; }
            case 5 -> {
                List<Law> liked = new ArrayList<>();
                for (Law l : Law.values()) if (l.fit(f) >= 2 && c.soc.laws.get(l.group) != l) liked.add(l);
                if (liked.isEmpty()) return null;
                Law l = liked.get(R.nextInt(liked.size()));
                d.target = l.ordinal();
                d.text = "принять закон «" + l.ru + "»";
            }
            default -> { return null; }
        }
        return d;
    }

    static int countDistrictTiles(City c, DType t) {
        int n = 0;
        for (City.District d : c.districts.values()) if (d.type == t) n += d.tiles.size();
        return n;
    }

    public boolean met(City c, Demand d) {
        return switch (d.kind) {
            case 0 -> countDistrictTiles(c, DType.values()[d.target / 1000]) >= d.target % 1000;
            case 1 -> c.hubCount(Hub.values()[d.target / 1000]) >= d.target % 1000;
            case 2 -> c.heatRatio >= 0.999;
            case 3 -> c.stock[Res.FOOD.ordinal()] >= d.target;
            case 4 -> c.soc.tension < d.target;
            case 5 -> { Law l = Law.values()[d.target]; yield c.soc.laws.get(l.group) == l; }
            default -> false;
        };
    }

    // ------------------------------------------------------------------ 23
    void underground(City c, MinecraftServer s) {
        for (Faction f : Faction.values()) {
            if (!c.soc.active.getOrDefault(f, false)) { under.remove(f); low.remove(f); continue; }
            double tr = c.soc.trust.getOrDefault(f, 50.0);
            if (tr <= 8) low.merge(f, 1, Integer::sum); else low.remove(f);
            if (!under.contains(f) && low.getOrDefault(f, 0) >= 2) {
                under.add(f);
                c.broadcast("Фракция «" + f.ru + "» ушла в подполье: доверия нет совсем. Ждите листовок, поджогов и пропаж со складов.", ChatFormatting.DARK_RED);
                Life.log(c, "Фракция «" + f.ru + "» ушла в подполье.");
            } else if (under.contains(f) && tr >= 25) {
                under.remove(f);
                c.broadcast("Подполье «" + f.ru + "» сложило оружие: доверие вернулось.", ChatFormatting.GREEN);
                Life.log(c, "Подполье фракции «" + f.ru + "» распущено.");
            }
        }
        for (Faction f : under) {
            int act = R.nextInt(3);
            if (act == 0) {
                Res r = R.nextBoolean() ? Res.FUEL : Res.FOOD;
                double lost = c.stock[r.ordinal()] * 0.06;
                c.stock[r.ordinal()] -= lost;
                c.broadcast("Саботаж: подполье «" + f.ru + "» разграбило склад — пропало " + Math.round(lost) + " (" + r.ru.toLowerCase() + ").", ChatFormatting.RED);
            } else if (act == 1) {
                c.happen.start(s.overworld(), c, Happen.Kind.FIRE);
                c.broadcast("Поджог! Подполье «" + f.ru + "» подожгло барак.", ChatFormatting.RED);
            } else {
                c.soc.tension = Math.min(100, c.soc.tension + 6);
                for (Faction o : Faction.values()) if (o != f) c.soc.trust.merge(o, -2.0, (a, b) -> Math.max(0, a + b));
                c.broadcast("Ночью город засыпали листовки подполья «" + f.ru + "»: «Распорядитель нас предал!» Напряжение растёт.", ChatFormatting.GOLD);
            }
        }
    }

    // ------------------------------------------------------------------ 29
    void captainWeek(City c, MinecraftServer s) {
        if (captain) {
            c.soc.tension = Math.max(0, c.soc.tension - 4);
            for (Faction f : new Faction[]{Faction.COMMUNE, Faction.HEARTH, Faction.REBORN}) c.soc.trust.merge(f, -4.0, (a, b) -> Math.max(0, a + b));
            if (c.week >= captainUntil) {
                captain = false;
                c.broadcast("Капитан стражи слагает полномочия: город снова выбирает распорядителя.", ChatFormatting.AQUA);
                Life.log(c, "Власть Капитана кончилась, назначены выборы.");
                c.soc.startElection(c, "после власти Капитана");
            }
            return;
        }
        boolean order = c.soc.laws.get("Порядок") == Law.WATCH;
        if (order && c.soc.tension >= 92 && c.soc.active.getOrDefault(Faction.WARDENS, false) && c.soc.trust.getOrDefault(Faction.WARDENS, 0.0) >= 45) {
            captain = true;
            captainUntil = c.week + 4;
            c.steward = null;
            c.broadcast("Город на грани бунта. Капитан городской стражи берёт власть: Совет распущен на четыре недели, законы вносит только стража, выборов не будет.", ChatFormatting.DARK_AQUA);
            Life.log(c, "Капитан стражи взял власть в Пределе.");
        }
    }

    // ------------------------------------------------------------------ 25
    void newspaper(City c) {
        int w = c.week - 1;
        List<String> lines = new ArrayList<>();
        lines.add(String.valueOf(w));
        List<String> heads = new ArrayList<>();
        for (var e : c.life.journal) if (e.week() == w) heads.add(e.text());
        String lead = heads.isEmpty() ? "Тихая неделя в Пределе" : heads.get(heads.size() - 1);
        lines.add(lead);
        for (int i = heads.size() - 2, n = 0; i >= 0 && n < 4; i--, n++) lines.add("• " + heads.get(i));
        lines.add("Жителей " + Math.round(c.pop) + ", тепла " + Math.round(c.heatRatio * 100) + "%, напряжение " + Math.round(c.soc.tension) + "%.");
        Faction top = null;
        for (Faction f : Faction.values()) if (c.soc.active.getOrDefault(f, false) && (top == null || c.soc.share.get(f) > c.soc.share.get(top))) top = f;
        if (top != null) lines.add("Слово фракции «" + top.ru + "»: " + top.about);
        for (Demand d : demands) lines.add("Требуют: «" + d.f.ru + "» — " + d.text + " (до " + d.until + "-й нед.)");
        for (Faction f : under) lines.add("Слухи: в подвалах собирается подполье «" + f.ru + "».");
        if (captain) lines.add("Приказ Капитана: соблюдать порядок, сборища запрещены.");
        issues.add(lines);
        while (issues.size() > 6) issues.remove(0);
    }

    // ------------------------------------------------------------------ 24. суд и тюрьма
    /** Камера: под площадью у генератора (пустая клетка первого кольца). */
    public static BlockPos cell(City c) {
        int x = c.center.getX() + Hex.cx(-1, 1), z = c.center.getZ() + Hex.cz(-1, 1);
        return new BlockPos(x + 9, c.center.getY() - 6, z);
    }

    static void buildCell(ServerLevel l, City c) {
        BlockPos o = cell(c);
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++)
                for (int dy = -1; dy <= 4; dy++) {
                    boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 3 || dy == -1 || dy == 4;
                    var st = wall ? (dy == 1 || dy == 2) && Math.abs(dx) == 3 && dz == 0 ? Blocks.IRON_BARS.defaultBlockState() : Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState()
                            : Blocks.AIR.defaultBlockState();
                    l.setBlock(o.offset(dx, dy, dz), st, 2);
                }
        l.setBlock(o.offset(0, 3, 0), com.frostcity.Reg.GAS_LAMP.get().defaultBlockState(), 2);
        l.setBlock(o.offset(-2, 0, -2), Blocks.WHITE_BED.defaultBlockState(), 2);
        l.setBlock(o.offset(2, 0, 2), Blocks.BARREL.defaultBlockState(), 2);
    }

    /** Право сажать: оператор; распорядитель — при законе «Трибунал» (до 30 мин) или «Народный суд» (до 10 мин). */
    public static int maxJail(City c, ServerPlayer judge) {
        if (judge.hasPermissions(2)) return 120;
        if (c.steward == null || !c.steward.equals(judge.getUUID())) return 0;
        Law l = c.soc.laws.get("Суд");
        return l == Law.TRIBUNAL ? 30 : l == Law.COURT ? 10 : 0;
    }

    public void imprison(City c, ServerPlayer judge, ServerPlayer who, int minutes, String why) {
        int max = maxJail(c, judge);
        if (max <= 0) { City.say(judge, "Сажать в камеру может распорядитель при законе «Народный суд» или «Трибунал».", ChatFormatting.RED); return; }
        minutes = Math.max(1, Math.min(max, minutes));
        ServerLevel l = who.serverLevel();
        buildCell(l, c);
        BlockPos o = cell(c);
        jail.put(who.getUUID(), new long[]{System.currentTimeMillis() + minutes * 60_000L, c.center.getX() + Hex.cx(-1, 1), c.center.getY() + 1, c.center.getZ() + Hex.cz(-1, 1)});
        jailWhy.put(who.getUUID(), why);
        who.teleportTo(l, o.getX() + 0.5, o.getY(), o.getZ() + 0.5, who.getYRot(), 0);
        Law law = c.soc.laws.get("Суд");
        c.broadcast((law == Law.COURT ? "Народный суд" : law == Law.TRIBUNAL ? "Трибунал" : "Суд") + ": " + who.getGameProfile().getName() + " — " + minutes + " мин в камере" + (why.isEmpty() ? "." : " за «" + why + "»."), ChatFormatting.GOLD);
        if (law == Law.TRIBUNAL) c.soc.tension = Math.min(100, c.soc.tension + 1.5);
        Life.log(c, who.getGameProfile().getName() + " осуждён" + (why.isEmpty() ? "" : " за «" + why + "»") + ".");
        c.setDirty();
    }

    public void release(City c, MinecraftServer s, UUID u) {
        long[] j = jail.remove(u);
        jailWhy.remove(u);
        ServerPlayer p = s.getPlayerList().getPlayer(u);
        if (p != null && j != null) {
            p.teleportTo(s.overworld(), j[1] + 0.5, j[2], j[3] + 0.5, p.getYRot(), 0);
            City.say(p, "Срок вышел — вы свободны.", ChatFormatting.GREEN);
        }
        c.setDirty();
    }

    /** Раз в секунду: заключённые сидят в камере, вышедший срок — на свободу. */
    public void tick(City c, MinecraftServer s) {
        if (jail.isEmpty()) return;
        long now = System.currentTimeMillis();
        BlockPos o = cell(c);
        for (UUID u : new ArrayList<>(jail.keySet())) {
            long[] j = jail.get(u);
            if (now >= j[0]) { release(c, s, u); continue; }
            ServerPlayer p = s.getPlayerList().getPlayer(u);
            if (p == null || p.isSpectator()) continue;
            if (p.distanceToSqr(o.getX() + 0.5, o.getY(), o.getZ() + 0.5) > 9) p.teleportTo(s.overworld(), o.getX() + 0.5, o.getY(), o.getZ() + 0.5, p.getYRot(), 0);
        }
    }

    // ------------------------------------------------------------------ 26. трибуна
    public static BlockPos tribune(City c) {
        int x = c.center.getX() + Hex.cx(-1, 1), z = c.center.getZ() + Hex.cz(-1, 1);
        return new BlockPos(x + 4, c.center.getY() + 1, z);
    }

    /** Во время выборов на площади стоят трибуна (кафедра) и урна; после — убираются. */
    public static void stage(ServerLevel l, City c, boolean up) {
        BlockPos t = tribune(c), urn = t.offset(0, 0, 3);
        if (up) {
            l.setBlock(t, Blocks.LECTERN.defaultBlockState(), 3);
            l.setBlock(urn, Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, net.minecraft.core.Direction.UP), 3);
            l.setBlock(urn.above(), com.frostcity.Reg.GAS_LAMP.get().defaultBlockState(), 3);
        } else {
            for (BlockPos p : new BlockPos[]{urn.above(), urn, t}) if (!l.getBlockState(p).isAir()) l.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        }
    }

    /** Кандидат говорит у трибуны — слышит весь город. */
    public boolean speech(City c, ServerPlayer p, String msg) {
        if (!c.soc.election || !c.soc.candidates.containsKey(p.getUUID())) return false;
        BlockPos t = tribune(c);
        if (p.distanceToSqr(t.getX() + 0.5, t.getY(), t.getZ() + 0.5) > 36) return false;
        int n = speeches.merge(p.getUUID(), 1, Integer::sum);
        for (ServerPlayer o : p.server.getPlayerList().getPlayers())
            o.sendSystemMessage(net.minecraft.network.chat.Component.literal("[Трибуна] " + p.getGameProfile().getName() + ": " + msg).withStyle(ChatFormatting.GOLD));
        if (n == 3) City.say(p, "Ваши речи слышал весь город. Кто голосует у урны, увидит вас первым в списке.", ChatFormatting.GOLD);
        return true;
    }

    /** Урна: бюллетень со всеми кандидатами (самые речистые — первыми). */
    public void ballot(City c, ServerPlayer p) {
        if (!c.soc.election) { City.say(p, "Выборы сейчас не идут.", ChatFormatting.GRAY); return; }
        List<UUID> list = new ArrayList<>(c.soc.candidates.keySet());
        list.sort((a, b) -> Integer.compare(speeches.getOrDefault(b, 0), speeches.getOrDefault(a, 0)));
        List<String> acts = new ArrayList<>();
        for (UUID u : list) {
            ServerPlayer cand = p.server.getPlayerList().getPlayer(u);
            if (cand != null) acts.add(c.soc.candidates.get(u) + "|/city elect " + cand.getGameProfile().getName());
        }
        Notes.send(p, Notes.Cat.COUNCIL, "Урна для голосования. За кого вы отдаёте голос?", ChatFormatting.GOLD, acts.toArray(new String[0]));
    }

    // ================================================================== сохранение
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        ListTag dl = new ListTag();
        for (Demand d : demands) dl.add(d.save());
        t.put("dem", dl);
        CompoundTag lw = new CompoundTag();
        for (var e : low.entrySet()) lw.putInt(e.getKey().name(), e.getValue());
        t.put("low", lw);
        ListTag ul = new ListTag();
        for (Faction f : under) ul.add(StringTag.valueOf(f.name()));
        t.put("under", ul);
        CompoundTag jl = new CompoundTag();
        for (var e : jail.entrySet()) jl.putLongArray(e.getKey().toString(), e.getValue());
        t.put("jail", jl);
        ListTag il = new ListTag();
        for (List<String> is : issues) { ListTag x = new ListTag(); for (String s : is) x.add(StringTag.valueOf(s)); il.add(x); }
        t.put("issues", il);
        t.putBoolean("captain", captain);
        t.putInt("captainUntil", captainUntil);
        CompoundTag rp = new CompoundTag();
        for (var e : rep.entrySet()) {
            CompoundTag x = new CompoundTag();
            for (var r : e.getValue().entrySet()) x.putDouble(r.getKey().name(), r.getValue());
            rp.put(e.getKey().toString(), x);
        }
        t.put("rep", rp);
        return t;
    }

    public void load(CompoundTag t) {
        demands.clear(); low.clear(); under.clear(); jail.clear(); issues.clear(); rep.clear();
        for (Tag x : t.getList("dem", Tag.TAG_COMPOUND)) demands.add(Demand.load((CompoundTag) x));
        CompoundTag lw = t.getCompound("low");
        for (String k : lw.getAllKeys()) try { low.put(Faction.valueOf(k), lw.getInt(k)); } catch (Exception ignored) {}
        for (Tag x : t.getList("under", Tag.TAG_STRING)) try { under.add(Faction.valueOf(x.getAsString())); } catch (Exception ignored) {}
        CompoundTag jl = t.getCompound("jail");
        for (String k : jl.getAllKeys()) jail.put(UUID.fromString(k), jl.getLongArray(k));
        for (Tag x : t.getList("issues", Tag.TAG_LIST)) {
            List<String> is = new ArrayList<>();
            for (Tag y : (ListTag) x) is.add(y.getAsString());
            issues.add(is);
        }
        captain = t.getBoolean("captain");
        captainUntil = t.getInt("captainUntil");
        CompoundTag rp = t.getCompound("rep");
        for (String k : rp.getAllKeys()) {
            CompoundTag x = rp.getCompound(k);
            EnumMap<Faction, Double> m = new EnumMap<>(Faction.class);
            for (String f : x.getAllKeys()) try { m.put(Faction.valueOf(f), x.getDouble(f)); } catch (Exception ignored) {}
            rep.put(UUID.fromString(k), m);
        }
    }
}
