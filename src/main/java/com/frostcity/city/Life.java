package com.frostcity.city;

import com.frostcity.Reg;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Жизнь игрока в планшете: задания дня, достижения, летопись сезона, рынок теплоталонов между игроками,
 * личные сообщения и выплаты тем, кто был не в сети.
 */
public final class Life {
    // ------------------------------------------------------------------ задания дня
    public record Task(String text, int stat, int need, int reward) {}

    public static final List<Task> TASKS = List.of(
            new Task("Сдай на склад 200 единиц ресурсов", City.ST_DELIVER, 200, 6),
            new Task("Подбрось в топку генератора 64 топлива", City.ST_STOKE, 64, 5),
            new Task("Помоги двум горожанам (поручение или больной)", City.ST_HELP, 2, 6),
            new Task("Проведи в городе 30 минут", City.ST_MIN, 30, 4),
            new Task("Вскрой вмёрзший ящик в Пустоши", City.ST_FIND, 1, 5),
            new Task("Поймай карманника", City.ST_THIEF, 1, 8),
            new Task("Отбейся от зверей Пустоши: 3 зверя", City.ST_KILL, 3, 8),
            new Task("Проголосуй в Совете", City.ST_VOTE, 1, 4),
            new Task("Прокатись по канатной дороге", City.ST_ZIP, 1, 3));

    public static final class Daily {
        public String day = "";
        public int[] ids = new int[3], base = new int[3];
        public boolean[] done = new boolean[3];
    }

    public final Map<UUID, Daily> daily = new HashMap<>();

    public Daily daily(City c, UUID u) {
        Daily d = daily.computeIfAbsent(u, k -> new Daily());
        String today = LocalDate.now().toString();
        if (!today.equals(d.day)) {
            d.day = today;
            java.util.Random r = new java.util.Random(u.getLeastSignificantBits() ^ today.hashCode());
            List<Integer> pool = new ArrayList<>();
            for (int i = 0; i < TASKS.size(); i++) pool.add(i);
            java.util.Collections.shuffle(pool, r);
            int[] s = c.stats.getOrDefault(u, new int[City.ST_N]);
            for (int i = 0; i < 3; i++) { d.ids[i] = pool.get(i); d.base[i] = s[TASKS.get(pool.get(i)).stat()]; d.done[i] = false; }
            c.setDirty();
        }
        return d;
    }

    public int progress(City c, UUID u, Daily d, int i) {
        int[] s = c.stats.getOrDefault(u, new int[City.ST_N]);
        return Math.max(0, s[TASKS.get(d.ids[i]).stat()] - d.base[i]);
    }

    // ------------------------------------------------------------------ достижения
    public record Ach(String id, String title, String text, int stat, int need) {}

    public static final List<Ach> ACH = List.of(
            new Ach("first", "Первые шаги", "Провести в городе 10 минут", City.ST_MIN, 10),
            new Ach("veteran", "Старожил", "Провести в городе 10 часов", City.ST_MIN, 600),
            new Ach("porter", "Носильщик", "Сдать на склад 2000 единиц", City.ST_DELIVER, 2000),
            new Ach("stoker", "Кочегар", "Подбросить в топки 500 топлива", City.ST_STOKE, 500),
            new Ach("mechanic", "Механик", "Починить вентиль после аварии", City.ST_FIX, 1),
            new Ach("scout", "Разведчик", "Выполнить задание разведки", City.ST_SCOUT, 1),
            new Ach("treasure", "Кладоискатель", "Вскрыть 5 вмёрзших ящиков", City.ST_FIND, 5),
            new Ach("frost", "Обмороженный", "Пережить обморожение", City.ST_FROST, 1),
            new Ach("kind", "Добрая душа", "Помочь 10 горожанам", City.ST_HELP, 10),
            new Ach("thief", "Гроза карманников", "Поймать 3 карманников", City.ST_THIEF, 3),
            new Ach("hunter", "Охотник", "Победить 10 зверей Пустоши", City.ST_KILL, 10),
            new Ach("zip", "Над снегом", "Проехать по канатной дороге", City.ST_ZIP, 1),
            new Ach("citizen", "Гражданин", "Проголосовать в Совете 5 раз", City.ST_VOTE, 5),
            new Ach("rich", "Богач", "Заработать 200 теплоталонов", City.ST_STAMPS, 200));

    public final Map<UUID, Set<String>> ach = new HashMap<>();

    /** Раз в минуту: задания и достижения. */
    public void check(MinecraftServer s, City c) {
        for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            UUID u = p.getUUID();
            int[] st = c.stats.getOrDefault(u, new int[City.ST_N]);
            Daily d = daily(c, u);
            for (int i = 0; i < 3; i++) {
                Task t = TASKS.get(d.ids[i]);
                if (!d.done[i] && progress(c, u, d, i) >= t.need()) {
                    d.done[i] = true;
                    give(p, t.reward());
                    Notes.send(p, Notes.Cat.PERSONAL, "Задание дня выполнено: «" + t.text() + "». +" + t.reward() + " теплоталонов.", ChatFormatting.GREEN);
                    p.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5F, 1.5F);
                    c.setDirty();
                }
            }
            Set<String> have = ach.computeIfAbsent(u, k -> new HashSet<>());
            for (Ach a : ACH) {
                if (have.contains(a.id()) || st[a.stat()] < a.need()) continue;
                have.add(a.id());
                Notes.send(p, Notes.Cat.PERSONAL, "🏅 Достижение: «" + a.title() + "» — " + a.text().toLowerCase() + ".", ChatFormatting.GOLD);
                p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.6F, 1F);
                if (have.size() % 5 == 0) c.broadcast(p.getGameProfile().getName() + " собрал уже " + have.size() + " достижений.", ChatFormatting.GOLD);
                c.setDirty();
            }
            if (c.steward != null && c.steward.equals(u) && have.add("steward")) {
                Notes.send(p, Notes.Cat.PERSONAL, "🏅 Достижение: «Распорядитель» — город доверил тебе огонь.", ChatFormatting.GOLD);
                c.setDirty();
            }
        }
    }

    static void give(ServerPlayer p, int stamps) {
        ItemStack s = new ItemStack(Reg.HEATSTAMP.get(), stamps);
        if (!p.getInventory().add(s)) p.drop(s, false);
    }

    // ------------------------------------------------------------------ летопись сезона
    public record Entry(int week, long time, String text) {}

    public final List<Entry> journal = new ArrayList<>();

    public static void log(City c, String text) {
        c.life.journal.add(new Entry(c.week, System.currentTimeMillis(), text));
        while (c.life.journal.size() > 400) c.life.journal.remove(0);
        c.setDirty();
    }

    // ------------------------------------------------------------------ рынок теплоталонов
    public static final class Offer {
        public int id, price;
        public UUID seller;
        public String name = "";
        public ItemStack item = ItemStack.EMPTY;
    }

    public final List<Offer> market = new ArrayList<>();
    public final Map<UUID, Integer> payouts = new HashMap<>();
    int nextOffer = 1;

    public void sell(City c, ServerPlayer p, int price) {
        ItemStack hand = p.getMainHandItem();
        if (hand.isEmpty() || hand.is(Reg.HEATSTAMP.get())) { City.say(p, "Возьми в руку то, что хочешь продать.", ChatFormatting.RED); return; }
        long mine = market.stream().filter(o -> o.seller.equals(p.getUUID())).count();
        if (mine >= 6) { City.say(p, "У тебя уже 6 лотов на рынке.", ChatFormatting.RED); return; }
        Offer o = new Offer();
        o.id = nextOffer++;
        o.price = Math.max(1, Math.min(9999, price));
        o.seller = p.getUUID();
        o.name = p.getGameProfile().getName();
        o.item = hand.copy();
        hand.setCount(0);
        market.add(o);
        c.setDirty();
        Notes.all(p.server, c, Notes.Cat.CITY, "Рынок: " + o.name + " продаёт " + o.item.getHoverName().getString() + " ×" + o.item.getCount() + " за " + o.price + " теплоталонов.", ChatFormatting.YELLOW);
    }

    public void buy(City c, ServerPlayer p, int id) {
        Offer o = market.stream().filter(x -> x.id == id).findFirst().orElse(null);
        if (o == null) { City.say(p, "Этот лот уже купили.", ChatFormatting.GRAY); return; }
        if (o.seller.equals(p.getUUID())) {      // снять свой лот
            market.remove(o);
            if (!p.getInventory().add(o.item.copy())) p.drop(o.item.copy(), false);
            City.say(p, "Лот снят с рынка.", ChatFormatting.GRAY);
            c.setDirty();
            return;
        }
        if (p.getInventory().countItem(Reg.HEATSTAMP.get()) < o.price) { City.say(p, "Нужно " + o.price + " теплоталонов.", ChatFormatting.RED); return; }
        int left = o.price;
        for (int k = 0; k < p.getInventory().getContainerSize() && left > 0; k++) {
            ItemStack s = p.getInventory().getItem(k);
            if (s.is(Reg.HEATSTAMP.get())) { int t = Math.min(left, s.getCount()); s.shrink(t); left -= t; }
        }
        market.remove(o);
        if (!p.getInventory().add(o.item.copy())) p.drop(o.item.copy(), false);
        ServerPlayer seller = p.server.getPlayerList().getPlayer(o.seller);
        int net = c.eco.taxed(c, o.price);
        if (seller != null) { give(seller, net); Notes.send(seller, Notes.Cat.PERSONAL, p.getGameProfile().getName() + " купил твой лот: " + o.item.getHoverName().getString() + ". +" + o.price + " теплоталонов.", ChatFormatting.GREEN); }
        else payouts.merge(o.seller, net, Integer::sum);
        c.stat(o.seller, City.ST_STAMPS, o.price);
        City.say(p, "Куплено: " + o.item.getHoverName().getString() + " ×" + o.item.getCount() + ".", ChatFormatting.GREEN);
        c.setDirty();
    }

    /** Вход в игру: выплаты за проданное, пока был не в сети. */
    public void login(City c, ServerPlayer p) {
        Integer v = payouts.remove(p.getUUID());
        if (v != null && v > 0) { give(p, v); Notes.send(p, Notes.Cat.PERSONAL, "Пока тебя не было, на рынке продались твои лоты: +" + v + " теплоталонов.", ChatFormatting.GREEN); c.setDirty(); }
    }

    // ------------------------------------------------------------------ личные сообщения
    public static void message(ServerPlayer from, String to, String text) {
        ServerPlayer t = from.server.getPlayerList().getPlayerByName(to);
        if (t == null) { City.say(from, "Игрок «" + to + "» не в сети.", ChatFormatting.RED); return; }
        String clean = text.length() > 240 ? text.substring(0, 240) : text;
        Notes.send(t, Notes.Cat.PERSONAL, "✉ " + from.getGameProfile().getName() + ": " + clean, ChatFormatting.WHITE);
        Notes.send(from, Notes.Cat.PERSONAL, "✉ → " + t.getGameProfile().getName() + ": " + clean, ChatFormatting.GRAY);
        t.playNotifySound(SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.6F, 1.6F);
    }

    // ------------------------------------------------------------------ сохранение
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        CompoundTag dl = new CompoundTag();
        daily.forEach((u, d) -> {
            CompoundTag x = new CompoundTag();
            x.putString("day", d.day); x.putIntArray("ids", d.ids); x.putIntArray("base", d.base);
            x.putByteArray("done", new byte[]{(byte) (d.done[0] ? 1 : 0), (byte) (d.done[1] ? 1 : 0), (byte) (d.done[2] ? 1 : 0)});
            dl.put(u.toString(), x);
        });
        t.put("daily", dl);
        CompoundTag ac = new CompoundTag();
        ach.forEach((u, s) -> ac.putString(u.toString(), String.join(",", s)));
        t.put("ach", ac);
        ListTag jl = new ListTag();
        for (Entry e : journal) { CompoundTag x = new CompoundTag(); x.putInt("w", e.week()); x.putLong("t", e.time()); x.putString("s", e.text()); jl.add(x); }
        t.put("journal", jl);
        ListTag ml = new ListTag();
        for (Offer o : market) {
            CompoundTag x = new CompoundTag();
            x.putInt("id", o.id); x.putInt("p", o.price); x.putUUID("s", o.seller); x.putString("n", o.name); x.put("it", o.item.save(new CompoundTag()));
            ml.add(x);
        }
        t.put("market", ml);
        t.putInt("next", nextOffer);
        CompoundTag po = new CompoundTag();
        payouts.forEach((u, v) -> po.putInt(u.toString(), v));
        t.put("payouts", po);
        return t;
    }

    public void load(CompoundTag t) {
        CompoundTag dl = t.getCompound("daily");
        for (String k : dl.getAllKeys()) try {
            CompoundTag x = dl.getCompound(k);
            Daily d = new Daily();
            d.day = x.getString("day"); d.ids = java.util.Arrays.copyOf(x.getIntArray("ids"), 3); d.base = java.util.Arrays.copyOf(x.getIntArray("base"), 3);
            byte[] b = x.getByteArray("done");
            for (int i = 0; i < 3 && i < b.length; i++) d.done[i] = b[i] != 0;
            for (int i = 0; i < 3; i++) d.ids[i] = Math.floorMod(d.ids[i], TASKS.size());
            daily.put(UUID.fromString(k), d);
        } catch (Exception ignored) {}
        CompoundTag ac = t.getCompound("ach");
        for (String k : ac.getAllKeys()) try {
            Set<String> s = new HashSet<>();
            for (String x : ac.getString(k).split(",")) if (!x.isEmpty()) s.add(x);
            ach.put(UUID.fromString(k), s);
        } catch (Exception ignored) {}
        for (Tag x : t.getList("journal", Tag.TAG_COMPOUND)) { CompoundTag e = (CompoundTag) x; journal.add(new Entry(e.getInt("w"), e.getLong("t"), e.getString("s"))); }
        for (Tag x : t.getList("market", Tag.TAG_COMPOUND)) try {
            CompoundTag e = (CompoundTag) x;
            Offer o = new Offer();
            o.id = e.getInt("id"); o.price = e.getInt("p"); o.seller = e.getUUID("s"); o.name = e.getString("n"); o.item = ItemStack.of(e.getCompound("it"));
            market.add(o);
        } catch (Exception ignored) {}
        nextOffer = Math.max(1, t.getInt("next"));
        CompoundTag po = t.getCompound("payouts");
        for (String k : po.getAllKeys()) try { payouts.put(UUID.fromString(k), po.getInt(k)); } catch (Exception ignored) {}
    }
}
