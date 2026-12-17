package com.frostcity.city;

import com.frostcity.Reg;
import com.frostcity.block.RelicBlock;
import com.frostcity.block.RelicBlock.Kind;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PickaxeItem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Разведчики. Когда распорядитель отправляет экспедицию, город выбирает случайных жителей онлайн и зовёт их в разведку.
 * Согласившиеся получают компас и сами идут к месту. На каждом типе места — своё задание из нескольких шагов
 * (найти журнал, вскрыть ящики, разжечь жаровню, запустить котёл, открыть вентили в верном порядке…).
 * Выполнили — экспедиция возвращается с полной добычей и наградой разведчикам. Не дошли до срока — отряды вернутся сами, но с малым.
 */
public final class Scouts {
    private Scouts() {}

    public enum Need {
        NONE(""), PICKAXE("нужна кирка"), COAL("нужно 8 угля"), FIRE("нужен уголь или огниво"), FOOD("нужно 8 еды");

        final String ru;

        Need(String ru) { this.ru = ru; }
    }

    public record Step(Kind kind, int count, Need need, String text, boolean ordered) {
        Step(Kind k, int n, Need need, String text) { this(k, n, need, text, false); }
    }

    /** Задания по типу места. */
    public static Step[] quest(Wastes.Kind k) {
        return switch (k) {
            case WRECK -> new Step[]{
                    new Step(Kind.JOURNAL, 1, Need.NONE, "Найди бортовой журнал каравана — в нём маршрут"),
                    new Step(Kind.CACHE, 2, Need.PICKAXE, "Вскрой киркой два вмёрзших ящика с грузом")};
            case AIRSHIP -> new Step[]{
                    new Step(Kind.JOURNAL, 1, Need.NONE, "Заберись к гондоле и забери навигационный журнал"),
                    new Step(Kind.BEACON, 1, Need.FIRE, "Разожги сигнальную жаровню — пусть город увидит дым")};
            case SETTLEMENT -> new Step[]{
                    new Step(Kind.BELL, 1, Need.NONE, "Ударь в колокол — выжившие прячутся по домам"),
                    new Step(Kind.CACHE, 1, Need.FOOD, "Положи в общий котёл 8 еды — докажи, что город накормит"),
                    new Step(Kind.BEACON, 1, Need.FIRE, "Разожги жаровню на площади — люди выйдут к огню")};
            case MINE -> new Step[]{
                    new Step(Kind.ENGINE, 1, Need.COAL, "Растопи паровой подъёмник: 8 угля в топку"),
                    new Step(Kind.VALVE, 2, Need.NONE, "Открой оба вентиля — пар пойдёт на лебёдку"),
                    new Step(Kind.SAMPLE, 1, Need.NONE, "Забери пробу угля из забоя")};
            case OIL -> new Step[]{
                    new Step(Kind.VALVE, 3, Need.NONE, "Открой три вентиля в порядке, указанном на табличке. Ошибёшься — сорвёт пар", true),
                    new Step(Kind.SAMPLE, 1, Need.NONE, "Набери пробу нефти у вышки")};
            case RUINS -> new Step[]{
                    new Step(Kind.JOURNAL, 3, Need.NONE, "Найди в руинах три листа городского архива"),
                    new Step(Kind.CACHE, 1, Need.PICKAXE, "Вскрой киркой вмёрзший сейф архива")};
            case DEPOT -> new Step[]{
                    new Step(Kind.ENGINE, 1, Need.COAL, "Запусти старый генератор склада: 8 угля в топку"),
                    new Step(Kind.JOURNAL, 1, Need.NONE, "Сверь опись запасов на складе")};
            case ICE_CAVE -> new Step[]{
                    new Step(Kind.JOURNAL, 1, Need.NONE, "Найди дневник замёрзшего путника в глубине грота"),
                    new Step(Kind.CACHE, 2, Need.PICKAXE, "Вырубь киркой два вмёрзших в лёд ящика")};
        };
    }

    /** Порядок вентилей на месте (по номеру n) — свой для каждого места. */
    public static int[] order(Wastes.Site s) {
        int[][] all = {{0, 1, 2}, {0, 2, 1}, {1, 0, 2}, {1, 2, 0}, {2, 0, 1}, {2, 1, 0}};
        return all[Math.floorMod(s.id * 7 + s.x, 6)];
    }

    static final long INVITE_MS = 60_000;

    static long deadline(City c, Wastes.Site s) { return System.currentTimeMillis() + (40 + s.dist(c) / 40L) * 60_000L; }

    // ================================================================== набор разведчиков
    /** Позвать разведчиков на новую экспедицию. Возвращает false, если звать некого — тогда экспедиция идёт по-старому. */
    public static boolean recruit(MinecraftServer srv, City c, Wastes.Trip t) {
        List<ServerPlayer> pool = candidates(srv, c, t);
        if (pool.isEmpty()) return false;
        int want = Math.max(1, Math.min(3, srv.getPlayerList().getPlayerCount() / 4));
        t.want = want;
        t.deadline = deadline(c, c.wastes.site(t.site));
        for (int i = 0; i < want && i < pool.size(); i++) invite(c, t, pool.get(i));
        return true;
    }

    static List<ServerPlayer> candidates(MinecraftServer srv, City c, Wastes.Trip t) {
        List<ServerPlayer> l = new ArrayList<>();
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
            if (p.isSpectator() || t.scouts.contains(p.getUUID()) || t.invites.containsKey(p.getUUID()) || t.declined.contains(p.getUUID())) continue;
            if (busy(c, p.getUUID())) continue;
            if (c.steward != null && c.steward.equals(p.getUUID()) && srv.getPlayerList().getPlayerCount() > 1) continue;
            l.add(p);
        }
        Collections.shuffle(l);
        return l;
    }

    static boolean busy(City c, UUID u) {
        for (Wastes.Trip t : c.wastes.trips) if (t.scouts.contains(u) || t.invites.containsKey(u)) return true;
        return false;
    }

    public static void invite(City c, Wastes.Trip t, ServerPlayer p) {
        Wastes.Site s = c.wastes.site(t.site);
        t.invites.put(p.getUUID(), System.currentTimeMillis() + INVITE_MS);
        p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
        p.connection.send(new ClientboundSetTitleTextPacket(Component.literal("Тебя зовут в разведку").withStyle(ChatFormatting.GOLD)));
        p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(s.kind.ru + " · " + s.dist(c) + " м от города")));
        p.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.MASTER, 1F, 0.8F);
        Notes.send(p, Notes.Cat.SCOUT, "Экспедиция к месту «" + s.kind.ru + "» (" + s.dist(c) + " м). Город выбрал тебя разведчиком. Ответь в течение минуты.",
                ChatFormatting.AQUA, "Иду|/city scout accept", "Не могу|/city scout decline");
        c.setDirty();
    }

    static MutableComponent button(String text, String cmd, ChatFormatting col, String hover) {
        return Component.literal(text).withStyle(st -> st.withColor(col).withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, cmd))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(hover))));
    }

    static Wastes.Trip invitedTrip(City c, UUID u) {
        for (Wastes.Trip t : c.wastes.trips) if (t.invites.containsKey(u)) return t;
        return null;
    }

    public static Wastes.Trip scoutTrip(City c, UUID u) {
        for (Wastes.Trip t : c.wastes.trips) if (t.scouts.contains(u)) return t;
        return null;
    }

    public static void accept(City c, ServerPlayer p) {
        Wastes.Trip t = invitedTrip(c, p.getUUID());
        if (t == null) { City.say(p, "Тебя сейчас никто не зовёт в разведку.", ChatFormatting.GRAY); return; }
        t.invites.remove(p.getUUID());
        t.scouts.add(p.getUUID());
        Wastes.Site s = c.wastes.site(t.site);
        p.getInventory().add(compass(s));
        Step st = quest(s.kind)[0];
        City.say(p, "Ты — разведчик. Компас ведёт к месту «" + s.kind.ru + "». На месте: " + st.text() + ". Одевайся теплее — в Пустоши холоднее, чем в городе.", ChatFormatting.GOLD);
        c.broadcast(p.getGameProfile().getName() + " ушёл разведчиком к месту «" + s.kind.ru + "».", ChatFormatting.AQUA);
        c.setDirty();
    }

    public static void decline(City c, ServerPlayer p) {
        Wastes.Trip t = invitedTrip(c, p.getUUID());
        if (t == null) return;
        t.invites.remove(p.getUUID());
        t.declined.add(p.getUUID());
        City.say(p, "Хорошо, город позовёт другого.", ChatFormatting.GRAY);
        refill(p.server, c, t);
        c.setDirty();
    }

    public static void quit(City c, ServerPlayer p) {
        Wastes.Trip t = scoutTrip(c, p.getUUID());
        if (t == null) return;
        t.scouts.remove(p.getUUID());
        t.declined.add(p.getUUID());
        City.say(p, "Ты вернулся из разведки. Город позовёт другого.", ChatFormatting.GRAY);
        refill(p.server, c, t);
        c.setDirty();
    }

    static void refill(MinecraftServer srv, City c, Wastes.Trip t) {
        if (t.questDone) return;
        int missing = t.want - t.scouts.size() - t.invites.size();
        if (missing <= 0) return;
        List<ServerPlayer> pool = candidates(srv, c, t);
        for (int i = 0; i < missing && i < pool.size(); i++) invite(c, t, pool.get(i));
    }

    static ItemStack compass(Wastes.Site s) {
        ItemStack it = new ItemStack(Items.COMPASS);
        CompoundTag tag = it.getOrCreateTag();
        tag.putBoolean("LodestoneTracked", false);
        tag.putString("LodestoneDimension", "minecraft:overworld");
        tag.put("LodestonePos", NbtUtils.writeBlockPos(new BlockPos(s.x, 64, s.z)));
        tag.putInt("frostcity_site", s.id);
        it.setHoverName(Component.literal("Компас разведчика: " + s.kind.ru).withStyle(st -> st.withItalic(false).withColor(ChatFormatting.GOLD)));
        return it;
    }

    // ================================================================== раз в секунду
    public static void tick(MinecraftServer srv, City c) {
        long now = System.currentTimeMillis();
        for (Wastes.Trip t : c.wastes.trips) {
            if (t.want == 0) continue;
            boolean changed = t.invites.entrySet().removeIf(e -> {
                if (e.getValue() > now) return false;
                t.declined.add(e.getKey());
                ServerPlayer p = srv.getPlayerList().getPlayer(e.getKey());
                if (p != null) City.say(p, "Приглашение в разведку истекло.", ChatFormatting.GRAY);
                return true;
            });
            if (changed) refill(srv, c, t);
            Wastes.Site s = c.wastes.site(t.site);
            for (UUID u : t.scouts) {
                ServerPlayer p = srv.getPlayerList().getPlayer(u);
                if (p == null) continue;
                double d = Math.hypot(p.getX() - s.x, p.getZ() - s.z);
                if (d < 40 && t.arrived.add(u)) {
                    Step[] q = quest(s.kind);
                    p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
                    p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(s.kind.ru).withStyle(ChatFormatting.GOLD)));
                    p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(t.stage < q.length ? q[t.stage].text() : "")));
                    if (s.kind == Wastes.Kind.OIL) City.say(p, "На табличке у вышки нацарапано: вентили по номерам " + orderText(s) + ".", ChatFormatting.YELLOW);
                }
            }
        }
    }

    public static String orderText(Wastes.Site s) {
        int[] o = order(s);
        return (o[0] + 1) + " → " + (o[1] + 1) + " → " + (o[2] + 1);
    }

    /** Экспедицию с разведчиками держим, пока они не выполнят задание или не выйдет срок. */
    public static boolean hold(City c, Wastes.Trip t) {
        if (t.want == 0 || t.questDone) return false;
        if (System.currentTimeMillis() > t.deadline) {
            t.failed = true;
            return false;
        }
        return true;
    }

    // ================================================================== действие с находкой
    public static void use(ServerLevel l, BlockPos pos, net.minecraft.world.level.block.state.BlockState st, ServerPlayer p) {
        City c = City.get(l.getServer());
        Wastes.Site s = null;
        for (Wastes.Site x : c.wastes.sites) if (Math.abs(x.x - pos.getX()) < 40 && Math.abs(x.z - pos.getZ()) < 40) s = x;
        Kind kind = st.getValue(RelicBlock.KIND);
        if (s == null) { City.say(p, "Это " + kind.ru + ".", ChatFormatting.GRAY); return; }
        if (st.getValue(RelicBlock.DONE)) { City.say(p, "Здесь уже побывали разведчики города.", ChatFormatting.GRAY); return; }
        Wastes.Trip t = null;
        for (Wastes.Trip x : c.wastes.trips) if (x.site == s.id) t = x;
        if (t == null || !t.scouts.contains(p.getUUID())) {
            City.say(p, s.explored ? "Место уже разведано." : "Это задание разведчиков. Распорядитель отправляет экспедицию с карты Пустоши (L), город выбирает разведчиков.", ChatFormatting.GRAY);
            return;
        }
        Step[] q = quest(s.kind);
        if (t.stage >= q.length) return;
        Step step = q[t.stage];
        if (step.kind() != kind) {
            City.say(p, "Не сейчас. Сначала: " + step.text() + ".", ChatFormatting.YELLOW);
            return;
        }
        if (!pay(p, step.need())) { City.say(p, "Не выходит — " + step.need().ru + ".", ChatFormatting.RED); return; }
        if (step.ordered()) {
            int[] o = order(s);
            int n = st.getValue(RelicBlock.N);
            if (o[t.seq] != n) {
                // сорвало пар: вентили закрываются, обжигает
                t.seq = 0;
                for (long lp : new ArrayList<>(t.done)) {
                    BlockPos bp = BlockPos.of(lp);
                    var bs = l.getBlockState(bp);
                    if (bs.getBlock() instanceof RelicBlock) l.setBlockAndUpdate(bp, bs.setValue(RelicBlock.DONE, false));
                }
                t.done.clear();
                l.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 40, 0.4, 0.6, 0.4, 0.08);
                l.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.2F, 0.6F);
                p.hurt(l.damageSources().hotFloor(), 3F);
                City.say(p, "Не тот вентиль! Сорвало пар, все вентили закрылись. Порядок: " + orderText(s) + ".", ChatFormatting.RED);
                c.setDirty();
                return;
            }
            t.seq++;
        }
        t.done.add(pos.asLong());
        l.setBlockAndUpdate(pos, st.setValue(RelicBlock.DONE, true));
        effect(l, pos, kind);
        String who = p.getGameProfile().getName();
        if (t.done.size() >= step.count()) {
            t.stage++;
            t.done.clear();
            t.seq = 0;
            if (t.stage >= q.length) { complete(l, c, s, t); return; }
            tell(l.getServer(), t, "Разведка «" + s.kind.ru + "»: " + who + " — готово. Дальше: " + q[t.stage].text() + ".", ChatFormatting.GREEN);
        } else tell(l.getServer(), t, "Разведка «" + s.kind.ru + "»: " + who + " — " + kind.ru + " (" + t.done.size() + "/" + step.count() + ").", ChatFormatting.GREEN);
        c.setDirty();
    }

    static boolean pay(ServerPlayer p, Need n) {
        var inv = p.getInventory();
        ItemStack hand = p.getMainHandItem();
        switch (n) {
            case NONE -> { return true; }
            case PICKAXE -> {
                if (!(hand.getItem() instanceof PickaxeItem)) return false;
                hand.hurtAndBreak(4, p, x -> {});
                return true;
            }
            case FIRE -> {
                if (hand.is(Items.FLINT_AND_STEEL)) { hand.hurtAndBreak(1, p, x -> {}); return true; }
                return take(p, s -> s.is(Items.COAL) || s.is(Items.CHARCOAL), 1);
            }
            case COAL -> { return take(p, s -> s.is(Items.COAL) || s.is(Items.CHARCOAL), 8); }
            case FOOD -> { return take(p, s -> s.isEdible(), 8); }
        }
        return false;
    }

    static boolean take(ServerPlayer p, java.util.function.Predicate<ItemStack> f, int n) {
        var inv = p.getInventory();
        int have = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) if (f.test(inv.getItem(i))) have += inv.getItem(i).getCount();
        if (have < n) return false;
        for (int i = 0; i < inv.getContainerSize() && n > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (!f.test(s)) continue;
            int k = Math.min(n, s.getCount());
            s.shrink(k);
            n -= k;
        }
        return true;
    }

    static void effect(ServerLevel l, BlockPos p, Kind k) {
        double x = p.getX() + 0.5, y = p.getY() + 1, z = p.getZ() + 0.5;
        switch (k) {
            case JOURNAL, SAMPLE -> { l.playSound(null, p, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1F, 1F); l.sendParticles(ParticleTypes.ENCHANT, x, y, z, 30, 0.3, 0.3, 0.3, 0.5); }
            case CACHE -> { l.playSound(null, p, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 1F, 0.8F); l.sendParticles(ParticleTypes.SNOWFLAKE, x, y - 0.3, z, 40, 0.4, 0.4, 0.4, 0.05); }
            case VALVE -> { l.playSound(null, p, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 1F, 0.6F); l.sendParticles(ParticleTypes.CLOUD, x, y, z, 12, 0.2, 0.4, 0.2, 0.03); }
            case ENGINE -> { l.playSound(null, p, SoundEvents.BLASTFURNACE_FIRE_CRACKLE, SoundSource.BLOCKS, 1.5F, 0.7F); l.sendParticles(ParticleTypes.LARGE_SMOKE, x, y + 0.5, z, 25, 0.2, 0.5, 0.2, 0.03); }
            case BEACON -> { l.playSound(null, p, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 1F, 0.8F); l.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, x, y, z, 10, 0.2, 0.3, 0.2, 0.02); }
            case BELL -> l.playSound(null, p, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2F, 0.9F);
        }
    }

    static void tell(MinecraftServer srv, Wastes.Trip t, String msg, ChatFormatting col) {
        for (UUID u : t.scouts) {
            ServerPlayer p = srv.getPlayerList().getPlayer(u);
            if (p != null) Notes.send(p, Notes.Cat.SCOUT, msg.replaceFirst("^Разведка «[^»]*»: ", ""), col);
        }
    }

    static void complete(ServerLevel l, City c, Wastes.Site s, Wastes.Trip t) {
        t.questDone = true;
        int reward = 8 + s.kind.danger * 4;
        List<String> names = new ArrayList<>();
        for (UUID u : t.scouts) {
            ServerPlayer p = l.getServer().getPlayerList().getPlayer(u);
            names.add(c.soc.names.getOrDefault(u, p != null ? p.getGameProfile().getName() : "?"));
            if (p == null) continue;
            p.getInventory().add(new ItemStack(Reg.HEATSTAMP.get(), reward));
            c.stat(u, City.ST_SCOUT, 1);
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.literal("Разведка выполнена").withStyle(ChatFormatting.GOLD)));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("Награда: " + reward + " теплоталонов. Отряды вернутся с полной добычей.")));
            p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 0.8F, 1F);
            Faction f = c.soc.member.get(u);
            if (f != null) c.soc.trust.merge(f, 3.0, (a, b) -> Math.min(100, a + b));
        }
        t.progress = Math.max(t.progress, 0.97);   // отряды выходят назад — пара часов, и добыча в городе
        c.broadcast("Разведчики " + String.join(", ", names) + " выполнили задание у места «" + s.kind.ru + "». Экспедиция возвращается с полной добычей.", ChatFormatting.GOLD);
        c.setDirty();
    }

    /** Для съёмки и админов: сделать игрока разведчиком места сразу. */
    public static void force(City c, ServerPlayer p, Wastes.Site s) {
        Wastes.Trip t = null;
        for (Wastes.Trip x : c.wastes.trips) if (x.site == s.id) t = x;
        if (t == null) {
            t = new Wastes.Trip();
            t.site = s.id;
            t.teams = 0;
            t.days = Wastes.days(c, s) * 2;
            c.wastes.trips.add(t);
        }
        t.want = Math.max(1, t.want);
        t.deadline = deadline(c, s);
        t.invites.put(p.getUUID(), System.currentTimeMillis() + INVITE_MS);
        accept(c, p);
    }

    /** Цели текущего шага рядом с игроком (для искр на клиенте). */
    public static List<BlockPos> targets(City c, ServerPlayer p) {
        Wastes.Trip t = scoutTrip(c, p.getUUID());
        if (t == null) return List.of();
        Wastes.Site s = c.wastes.site(t.site);
        Step[] q = quest(s.kind);
        if (t.stage >= q.length || Math.hypot(p.getX() - s.x, p.getZ() - s.z) > 80) return List.of();
        List<BlockPos> out = new ArrayList<>();
        for (int i = 0; i < s.relics.size(); i++) {
            if (s.relicKind.get(i) != q[t.stage].kind()) continue;
            if (!t.done.contains(s.relics.get(i))) out.add(BlockPos.of(s.relics.get(i)));
        }
        return out;
    }

    /** Строка для панели: задание разведчика. */
    public static String line(City c, ServerPlayer p) {
        Wastes.Trip t = scoutTrip(c, p.getUUID());
        if (t == null) {
            Wastes.Trip inv = invitedTrip(c, p.getUUID());
            return inv == null ? "" : "Зовут в разведку: /city scout accept";
        }
        Wastes.Site s = c.wastes.site(t.site);
        Step[] q = quest(s.kind);
        if (t.questDone || t.stage >= q.length) return "Разведка выполнена — возвращайся в город";
        int d = (int) Math.hypot(p.getX() - s.x, p.getZ() - s.z);
        String where = d > 40 ? s.kind.ru + " · " + d + " м " + dir(s.x - p.getX(), s.z - p.getZ()) : s.kind.ru;
        Step st = q[t.stage];
        String cnt = st.count() > 1 ? " (" + t.done.size() + "/" + st.count() + ")" : "";
        long left = Math.max(0, (t.deadline - System.currentTimeMillis()) / 60000);
        return "Разведка: " + where + "|" + st.text() + cnt + "|Срок: " + left + " мин";
    }

    static String dir(double dx, double dz) {
        String[] n = {"к югу", "к юго-западу", "к западу", "к северо-западу", "к северу", "к северо-востоку", "к востоку", "к юго-востоку"};
        double a = Math.toDegrees(Math.atan2(-dx, dz));
        return n[Math.floorMod((int) Math.round(a / 45), 8)];
    }
}
