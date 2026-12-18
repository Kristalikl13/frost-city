package com.frostcity.city;

import com.frostcity.Reg;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Работа и деньги: профессии, городская лавка, контракты фракций, налог, банк, мастерская, теплицы,
 * шахта под копром (пласты нарастают), шкуры с охоты, съёмные квартиры.
 */
public final class Economy {
    // ------------------------------------------------------------------ профессии
    public enum Job {
        NONE("Без профессии", ""), MINER("Шахтёр", "Копает уголь, камень и лёд на четверть быстрее"),
        STOKER("Кочегар", "Уголь в топке даёт на четверть больше топлива"), MEDIC("Лекарь", "Бинты и мазь лечат вдвое; лечит других (ПКМ бинтом по игроку)"),
        ENGINEER("Инженер", "Чинит вентили без железа; износ генератора растёт медленнее"), HUNTER("Охотник", "Со зверей Пустоши вдвое больше шкур, звери бьют слабее"),
        SCOUT("Следопыт", "Не слепнет от снега, на Пустоши теплее на 4 °C");
        public final String ru, perk;

        Job(String ru, String perk) { this.ru = ru; this.perk = perk; }
    }

    public final Map<UUID, Job> jobs = new HashMap<>();
    public final Map<UUID, Long> jobChanged = new HashMap<>();

    public static Job job(City c, UUID u) { return c.eco.jobs.getOrDefault(u, Job.NONE); }

    public void setJob(City c, ServerPlayer p, Job j) {
        long last = jobChanged.getOrDefault(p.getUUID(), 0L);
        long day = Math.max(60_000L, (long) (c.weekMs / Math.max(0.01, c.speed) / 7));
        if (job(c, p.getUUID()) != Job.NONE && System.currentTimeMillis() - last < day && !p.hasPermissions(2)) {
            City.say(p, "Профессию можно сменить раз в игровой день.", ChatFormatting.RED);
            return;
        }
        jobs.put(p.getUUID(), j);
        jobChanged.put(p.getUUID(), System.currentTimeMillis());
        c.setDirty();
        Notes.send(p, Notes.Cat.PERSONAL, "Твоя профессия: " + j.ru + ". " + j.perk + ".", ChatFormatting.GOLD);
    }

    // ------------------------------------------------------------------ налог
    /** Налог города, %: удерживается с выплат склада и с продаж на рынке. */
    public int tax = 10;

    public void setTax(City c, ServerPlayer p, int t) {
        if (!c.canAct(p)) { City.say(p, "Налог устанавливает распорядитель.", ChatFormatting.RED); return; }
        int old = tax;
        tax = Math.max(0, Math.min(30, t));
        int d = tax - old;
        if (d != 0) {
            c.soc.trust.merge(Faction.GUILD, -d * 0.4, (a, b) -> Math.max(0, Math.min(100, a + b)));
            c.soc.trust.merge(Faction.ICECLANS, -d * 0.3, (a, b) -> Math.max(0, Math.min(100, a + b)));
            c.soc.trust.merge(Faction.COMMUNE, d * 0.3, (a, b) -> Math.max(0, Math.min(100, a + b)));
            c.soc.trust.merge(Faction.WARDENS, d * 0.2, (a, b) -> Math.max(0, Math.min(100, a + b)));
        }
        c.setDirty();
        c.broadcast("Распорядитель установил налог " + tax + "%: столько город удерживает со склада и рынка.", ChatFormatting.GOLD);
    }

    /** Выплата за вычетом налога (налог идёт в казну). */
    public int taxed(City c, int pay) {
        int t = (int) Math.floor(pay * tax / 100.0);
        c.stock[Res.HEATSTAMPS.ordinal()] += t;
        return pay - t;
    }

    // ------------------------------------------------------------------ городская лавка
    public record Ware(String name, Item item, int count, int price, Res res, double units) {}

    public static final List<Ware> SHOP = List.of(
            new Ware("16 угля", Items.COAL, 16, 6, Res.FUEL, 64), new Ware("8 хлеба", Items.BREAD, 8, 5, Res.FOOD, 40),
            new Ware("8 железа", Items.IRON_INGOT, 8, 9, Res.MATERIALS, 40), new Ware("32 доски", Items.SPRUCE_PLANKS, 32, 4, Res.MATERIALS, 16),
            new Ware("Горячая похлёбка", Reg.HOT_STEW.get(), 2, 4, Res.FOOD, 16), new Ware("4 бинта", Reg.BANDAGE.get(), 4, 5, Res.GOODS, 8),
            new Ware("Грелка", Reg.HANDWARMER.get(), 1, 8, Res.GOODS, 10), new Ware("Ледоруб", Reg.ICE_AXE.get(), 1, 14, Res.MATERIALS, 20));

    public void shop(City c, ServerPlayer p, int i) {
        if (i < 0 || i >= SHOP.size()) {
            String[] acts = new String[SHOP.size()];
            for (int k = 0; k < SHOP.size(); k++) acts[k] = SHOP.get(k).name() + " · " + SHOP.get(k).price() + "|/city shop " + k;
            Notes.send(p, Notes.Cat.PERSONAL, "Городская лавка: товары со складов города за теплоталоны. Склад должен быть не пуст.", ChatFormatting.GOLD, acts);
            return;
        }
        Ware w = SHOP.get(i);
        if (c.stock[w.res().ordinal()] < w.units()) { City.say(p, "На складе города нет: " + w.res().ru.toLowerCase() + ".", ChatFormatting.RED); return; }
        if (!pay(p, w.price())) { City.say(p, "Нужно " + w.price() + " теплоталонов.", ChatFormatting.RED); return; }
        c.stock[w.res().ordinal()] -= w.units();
        c.stock[Res.HEATSTAMPS.ordinal()] += w.price();
        ItemStack s = new ItemStack(w.item(), w.count());
        if (!p.getInventory().add(s)) p.drop(s, false);
        p.playNotifySound(SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.8F, 1.1F);
        City.say(p, "Куплено в лавке: " + w.name() + ".", ChatFormatting.GREEN);
        c.setDirty();
    }

    public static boolean pay(ServerPlayer p, int n) {
        if (p.isCreative()) return true;
        if (p.getInventory().countItem(Reg.HEATSTAMP.get()) < n) return false;
        int left = n;
        for (int k = 0; k < p.getInventory().getContainerSize() && left > 0; k++) {
            ItemStack s = p.getInventory().getItem(k);
            if (s.is(Reg.HEATSTAMP.get())) { int t = Math.min(left, s.getCount()); s.shrink(t); left -= t; }
        }
        return true;
    }

    static void give(ServerPlayer p, int n) {
        if (n <= 0) return;
        ItemStack s = new ItemStack(Reg.HEATSTAMP.get(), n);
        if (!p.getInventory().add(s)) p.drop(s, false);
    }

    // ------------------------------------------------------------------ контракты фракций
    public record Contract(Faction f, String text, int stat, int need, int reward) {}

    public final List<Contract> contracts = new ArrayList<>();
    public final Map<UUID, int[]> taken = new HashMap<>();     // [индекс, база, неделя]
    int contractWeek = -1;

    static final Object[][] OFFERS = {
            {Faction.COMMUNE, "Сдать на склад 400 единиц — для общего котла", City.ST_DELIVER, 400, 14},
            {Faction.ENGINEERS, "Подбросить 150 топлива в топки — испытание режима", City.ST_STOKE, 150, 12},
            {Faction.GUILD, "Вскрыть 3 вмёрзших ящика в Пустоши", City.ST_FIND, 3, 15},
            {Faction.REBORN, "Провести 60 минут на улицах города", City.ST_MIN, 60, 10},
            {Faction.ARTEL, "Помочь 4 горожанам", City.ST_HELP, 4, 12},
            {Faction.HEARTH, "Помочь 3 больным или нуждающимся", City.ST_HELP, 3, 10},
            {Faction.WARDENS, "Поймать 2 карманников", City.ST_THIEF, 2, 16},
            {Faction.ICECLANS, "Добыть 6 зверей Пустоши", City.ST_KILL, 6, 18}};

    void refreshContracts(City c) {
        if (contractWeek == c.week && !contracts.isEmpty()) return;
        contractWeek = c.week;
        contracts.clear();
        java.util.Random r = new java.util.Random(c.week * 7919L);
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < OFFERS.length; i++) if (c.soc.active.getOrDefault((Faction) OFFERS[i][0], true)) idx.add(i);
        java.util.Collections.shuffle(idx, r);
        for (int i = 0; i < Math.min(3, idx.size()); i++) {
            Object[] o = OFFERS[idx.get(i)];
            contracts.add(new Contract((Faction) o[0], (String) o[1], (Integer) o[2], (Integer) o[3], (Integer) o[4]));
        }
        taken.clear();
        c.setDirty();
    }

    public void take(City c, ServerPlayer p, int i) {
        refreshContracts(c);
        if (i < 0 || i >= contracts.size()) return;
        int[] st = c.stats.getOrDefault(p.getUUID(), new int[City.ST_N]);
        taken.put(p.getUUID(), new int[]{i, st[contracts.get(i).stat()], c.week});
        c.setDirty();
        Notes.send(p, Notes.Cat.PERSONAL, "Контракт фракции «" + contracts.get(i).f().ru + "» взят: " + contracts.get(i).text() + ".", ChatFormatting.GOLD);
    }

    public void checkContracts(net.minecraft.server.MinecraftServer s, City c) {
        refreshContracts(c);
        for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            int[] t = taken.get(p.getUUID());
            if (t == null || t[0] < 0 || t[0] >= contracts.size()) continue;
            Contract k = contracts.get(t[0]);
            if (contractProgress(c, p.getUUID()) < k.need()) continue;
            give(p, k.reward());
            c.soc.trust.merge(k.f(), 2.0, (a, b) -> Math.min(100, a + b));
            c.merit.merge(p.getUUID(), k.reward() * 3.0, Double::sum);
            c.civ.addRep(p.getUUID(), k.f(), 6);
            taken.put(p.getUUID(), new int[]{-1, 0, c.week});
            Notes.send(p, Notes.Cat.PERSONAL, "Контракт фракции «" + k.f().ru + "» выполнен: +" + k.reward() + " теплоталонов, фракция довольна.", ChatFormatting.GREEN);
            c.setDirty();
        }
    }

    public int contractProgress(City c, UUID u) {
        int[] t = taken.get(u);
        if (t == null || t[0] >= contracts.size()) return -1;
        int[] st = c.stats.getOrDefault(u, new int[City.ST_N]);
        return Math.max(0, st[contracts.get(t[0]).stat()] - t[1]);
    }

    // ------------------------------------------------------------------ банк
    public final Map<UUID, Integer> bank = new HashMap<>();

    public void deposit(City c, ServerPlayer p, int n) {
        int have = p.getInventory().countItem(Reg.HEATSTAMP.get());
        n = n <= 0 ? have : Math.min(n, have);
        if (n <= 0) { City.say(p, "Нет теплоталонов при себе.", ChatFormatting.RED); return; }
        pay(p, n);
        bank.merge(p.getUUID(), n, Integer::sum);
        c.setDirty();
        City.say(p, "Внесено в банк: " + n + ". На счёте " + bank.get(p.getUUID()) + ". Каждую неделю +3%.", ChatFormatting.GREEN);
    }

    public void withdraw(City c, ServerPlayer p, int n) {
        int bal = bank.getOrDefault(p.getUUID(), 0);
        n = n <= 0 ? bal : Math.min(n, bal);
        if (n <= 0) { City.say(p, "На счёте пусто.", ChatFormatting.RED); return; }
        bank.put(p.getUUID(), bal - n);
        give(p, n);
        c.setDirty();
        City.say(p, "Снято со счёта: " + n + ". Осталось " + (bal - n) + ".", ChatFormatting.GREEN);
    }

    public void bankMenu(City c, ServerPlayer p) {
        Notes.send(p, Notes.Cat.PERSONAL, "Банк Предела. На счёте: " + bank.getOrDefault(p.getUUID(), 0) + " теплоталонов. Каждую неделю — +3%.", ChatFormatting.GOLD,
                "Внести всё|/city bank deposit 0", "Внести 10|/city bank deposit 10", "Снять 10|/city bank withdraw 10", "Снять всё|/city bank withdraw 0");
    }

    // ------------------------------------------------------------------ шахта: пласты нарастают
    public final java.util.Set<Long> ores = new java.util.HashSet<>();

    public void regrow(ServerLevel l) {
        int n = 0;
        for (long k : ores) {
            BlockPos p = BlockPos.of(k);
            if (!l.hasChunk(p.getX() >> 4, p.getZ() >> 4)) continue;
            if (l.getBlockState(p).isAir() && l.random.nextFloat() < 0.6F) {
                l.setBlock(p, l.random.nextFloat() < 0.12F ? Blocks.IRON_ORE.defaultBlockState() : Blocks.COAL_ORE.defaultBlockState(), 3);
                n++;
            }
        }
    }

    // ------------------------------------------------------------------ еженедельно
    public void weekly(City c, ServerLevel l) {
        for (var e : bank.entrySet()) e.setValue((int) Math.round(e.getValue() * 1.03));
        regrow(l);
        apartments.removeIf(a -> {
            if (a.paidUntil >= c.week) return false;
            ServerPlayer o = l.getServer().getPlayerList().getPlayer(a.owner);
            if (o != null) Notes.send(o, Notes.Cat.PERSONAL, "Аренда квартиры не оплачена — квартира освобождена.", ChatFormatting.RED);
            return true;
        });
        refreshContracts(c);
        c.setDirty();
    }

    // ------------------------------------------------------------------ квартиры
    public static final class Flat {
        public UUID owner;
        public String name = "";
        public BlockPos sign, min, max;
        public int paidUntil;
        public final java.util.Set<UUID> guests = new java.util.HashSet<>();

        public boolean contains(BlockPos p) {
            return p.getX() >= min.getX() && p.getX() <= max.getX() && p.getY() >= min.getY() && p.getY() <= max.getY() && p.getZ() >= min.getZ() && p.getZ() <= max.getZ();
        }
    }

    public final List<Flat> apartments = new ArrayList<>();
    public static final int RENT = 6;

    public Flat flatAt(BlockPos p) { for (Flat f : apartments) if (f.contains(p)) return f; return null; }

    /** ПКМ по табличке-ключнице: снять квартиру вокруг (7×5×7) или продлить аренду. */
    public void rent(City c, ServerPlayer p, BlockPos sign) {
        Flat f = null;
        for (Flat x : apartments) if (x.sign.equals(sign)) f = x;
        if (f != null && !f.owner.equals(p.getUUID())) {
            City.say(p, "Квартира занята: живёт " + f.name + ".", ChatFormatting.GRAY);
            return;
        }
        if (f == null) {
            int ox = sign.getX() - c.center.getX(), oz = sign.getZ() - c.center.getZ();
            City.Tile t = c.tiles.get(Hex.at(ox, oz));
            City.District d = t == null ? null : c.districtOf(t);
            if (d == null || d.type != DType.HOUSING) { City.say(p, "Квартиры сдаются только в жилых районах.", ChatFormatting.RED); return; }
            for (Flat x : apartments) if (x.owner.equals(p.getUUID())) { City.say(p, "У тебя уже есть квартира.", ChatFormatting.RED); return; }
            f = new Flat();
            f.owner = p.getUUID();
            f.name = p.getGameProfile().getName();
            f.sign = sign;
            f.min = sign.offset(-3, -2, -3);
            f.max = sign.offset(3, 3, 3);
            for (Flat x : apartments) if (overlap(x, f)) { City.say(p, "Слишком близко к чужой квартире.", ChatFormatting.RED); return; }
            f.paidUntil = c.week - 1;
        }
        if (!pay(p, RENT)) { City.say(p, "Аренда — " + RENT + " теплоталонов в неделю.", ChatFormatting.RED); return; }
        if (!apartments.contains(f)) apartments.add(f);
        f.paidUntil = Math.max(f.paidUntil, c.week - 1) + 1;
        c.stock[Res.HEATSTAMPS.ordinal()] += RENT;
        c.setDirty();
        p.setRespawnPosition(p.level().dimension(), sign, p.getYRot(), true, false);
        Notes.send(p, Notes.Cat.PERSONAL, "Квартира твоя до недели " + f.paidUntil + ". Здесь можешь строить только ты (и гости), тут теплее, здесь ты очнёшься. ПКМ по ключнице ещё раз — продлить.", ChatFormatting.GREEN);
    }

    static boolean overlap(Flat a, Flat b) {
        return a.min.getX() <= b.max.getX() && a.max.getX() >= b.min.getX() && a.min.getY() <= b.max.getY() && a.max.getY() >= b.min.getY() && a.min.getZ() <= b.max.getZ() && a.max.getZ() >= b.min.getZ();
    }

    /** Можно ли игроку менять блоки здесь. */
    public boolean canBuild(ServerPlayer p, BlockPos pos) {
        Flat f = flatAt(pos);
        return f == null || f.owner.equals(p.getUUID()) || f.guests.contains(p.getUUID()) || p.hasPermissions(2);
    }

    // ------------------------------------------------------------------ сохранение
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        CompoundTag j = new CompoundTag();
        jobs.forEach((u, v) -> j.putString(u.toString(), v.name()));
        t.put("jobs", j);
        CompoundTag jc = new CompoundTag();
        jobChanged.forEach((u, v) -> jc.putLong(u.toString(), v));
        t.put("jobC", jc);
        t.putInt("tax", tax);
        CompoundTag b = new CompoundTag();
        bank.forEach((u, v) -> b.putInt(u.toString(), v));
        t.put("bank", b);
        t.putLongArray("ores", ores.stream().mapToLong(Long::longValue).toArray());
        CompoundTag tk = new CompoundTag();
        taken.forEach((u, v) -> tk.putIntArray(u.toString(), v));
        t.put("taken", tk);
        t.putInt("cw", contractWeek);
        ListTag fl = new ListTag();
        for (Flat f : apartments) {
            CompoundTag x = new CompoundTag();
            x.putUUID("o", f.owner); x.putString("n", f.name); x.putLong("s", f.sign.asLong()); x.putLong("a", f.min.asLong()); x.putLong("b", f.max.asLong()); x.putInt("p", f.paidUntil);
            ListTag g = new ListTag();
            for (UUID u : f.guests) g.add(net.minecraft.nbt.NbtUtils.createUUID(u));
            x.put("g", g);
            fl.add(x);
        }
        t.put("flats", fl);
        return t;
    }

    public void load(City c, CompoundTag t) {
        CompoundTag j = t.getCompound("jobs");
        for (String k : j.getAllKeys()) try { jobs.put(UUID.fromString(k), Job.valueOf(j.getString(k))); } catch (Exception ignored) {}
        CompoundTag jc = t.getCompound("jobC");
        for (String k : jc.getAllKeys()) try { jobChanged.put(UUID.fromString(k), jc.getLong(k)); } catch (Exception ignored) {}
        if (t.contains("tax")) tax = t.getInt("tax");
        CompoundTag b = t.getCompound("bank");
        for (String k : b.getAllKeys()) try { bank.put(UUID.fromString(k), b.getInt(k)); } catch (Exception ignored) {}
        for (long v : t.getLongArray("ores")) ores.add(v);
        CompoundTag tk = t.getCompound("taken");
        for (String k : tk.getAllKeys()) try { taken.put(UUID.fromString(k), tk.getIntArray(k)); } catch (Exception ignored) {}
        contractWeek = t.contains("cw") ? t.getInt("cw") : -1;
        for (Tag x0 : t.getList("flats", Tag.TAG_COMPOUND)) try {
            CompoundTag x = (CompoundTag) x0;
            Flat f = new Flat();
            f.owner = x.getUUID("o"); f.name = x.getString("n"); f.sign = BlockPos.of(x.getLong("s")); f.min = BlockPos.of(x.getLong("a")); f.max = BlockPos.of(x.getLong("b")); f.paidUntil = x.getInt("p");
            for (Tag g : x.getList("g", Tag.TAG_INT_ARRAY)) f.guests.add(net.minecraft.nbt.NbtUtils.loadUUID(g));
            apartments.add(f);
        } catch (Exception ignored) {}
    }
}
