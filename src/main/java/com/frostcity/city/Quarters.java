package com.frostcity.city;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Кварталы фракций. Центр города (генератор и первое кольцо) и все улицы между гексами — нейтральные.
 * Распорядитель отдаёт клетки фракциям. Чужак без пропуска главы фракции в квартал не войдёт: предупреждение,
 * отталкивание, через 3 с — на ближайшую улицу. Глава выдаёт пропуска (на время или навсегда) и может открыть ворота для всех.
 */
public final class Quarters {
    public final EnumMap<Faction, UUID> leader = new EnumMap<>(Faction.class);
    public final Map<UUID, UUID> leaderVotes = new HashMap<>();             // член фракции → за кого
    public final EnumMap<Faction, Map<UUID, Long>> passes = new EnumMap<>(Faction.class);   // до какого времени (мс), Long.MAX — навсегда
    public final EnumMap<Faction, Boolean> open = new EnumMap<>(Faction.class);
    final Map<UUID, Integer> inside = new HashMap<>();                       // сколько тиков чужак внутри

    public static final double STREET = 3.0;

    // ------------------------------------------------------------------ правила
    public static boolean neutral(City.Tile t) { return t == null || t.owner == null || Hex.dist(t.q, t.r) <= 1; }

    /** Операторы ходят везде (выключается для проверки: /city opsbypass false). */
    public static boolean OPS_BYPASS = true;

    public boolean mayEnter(City c, ServerPlayer p, Faction f) {
        if (p.isCreative() || p.isSpectator() || (OPS_BYPASS && p.hasPermissions(2))) return true;
        if (c.steward != null && c.steward.equals(p.getUUID())) return true;
        if (c.soc.member.get(p.getUUID()) == f) return true;
        if (open.getOrDefault(f, false)) return true;
        Long until = passes.getOrDefault(f, Map.of()).get(p.getUUID());
        return until != null && until > System.currentTimeMillis();
    }

    /** Сколько действующих пропусков у игрока. */
    public int passesOf(UUID u) {
        long now = System.currentTimeMillis();
        int n = 0;
        for (var m : passes.values()) { Long until = m.get(u); if (until != null && until > now) n++; }
        return n;
    }

    public String leaderName(City c, Faction f) {
        UUID u = leader.get(f);
        return u == null ? "нет" : c.soc.names.getOrDefault(u, "?");
    }

    // ------------------------------------------------------------------ действия
    public void assign(City c, ServerPlayer p, City.Tile t, Faction f) {
        if (t == null || Hex.dist(t.q, t.r) <= 1) { City.say(p, "Центр города нейтральный.", ChatFormatting.RED); return; }
        if (f != null && !c.soc.active.get(f)) { City.say(p, "Такой фракции сейчас нет.", ChatFormatting.RED); return; }
        t.owner = f;
        c.setDirty();
        if (p != null) Signs.update(p.serverLevel(), c, t);
        c.broadcast(f == null ? "Клетка " + t.q + ":" + t.r + " снова общая." : "Клетка " + t.q + ":" + t.r + " отдана под квартал фракции «" + f.ru + "».", ChatFormatting.LIGHT_PURPLE);
    }

    /** Голос члена фракции за главу. Глава — у кого больше голосов среди членов. */
    public void voteLeader(City c, ServerPlayer p, ServerPlayer who) {
        Faction f = c.soc.member.get(p.getUUID());
        if (f == null) { City.say(p, "Сначала вступите во фракцию.", ChatFormatting.RED); return; }
        if (c.soc.member.get(who.getUUID()) != f) { City.say(p, who.getGameProfile().getName() + " не из вашей фракции.", ChatFormatting.RED); return; }
        leaderVotes.put(p.getUUID(), who.getUUID());
        c.soc.names.put(who.getUUID(), who.getGameProfile().getName());
        recount(c, f);
    }

    void recount(City c, Faction f) {
        Map<UUID, Integer> n = new HashMap<>();
        for (var e : leaderVotes.entrySet())
            if (c.soc.member.get(e.getKey()) == f && c.soc.member.get(e.getValue()) == f) n.merge(e.getValue(), 1, Integer::sum);
        UUID best = null;
        int bv = 0;
        for (var e : n.entrySet()) if (e.getValue() > bv) { bv = e.getValue(); best = e.getKey(); }
        if (best == null) {   // без голосов глава — первый, кто вступил и ещё во фракции
            for (var e : c.soc.member.entrySet()) if (e.getValue() == f) { best = e.getKey(); break; }
        }
        UUID old = leader.get(f);
        if (best == null) leader.remove(f); else leader.put(f, best);
        if (best != null && !best.equals(old))
            c.broadcast("Глава фракции «" + f.ru + "» — " + c.soc.names.getOrDefault(best, "?") + ".", ChatFormatting.LIGHT_PURPLE);
        c.setDirty();
    }

    boolean isLeader(City c, ServerPlayer p, Faction f) { return f != null && p.getUUID().equals(leader.get(f)); }

    public void pass(City c, ServerPlayer p, ServerPlayer who, double minutes) {
        Faction f = c.soc.member.get(p.getUUID());
        if (!isLeader(c, p, f)) { City.say(p, "Пропуска выдаёт глава фракции.", ChatFormatting.RED); return; }
        long until = minutes <= 0 ? Long.MAX_VALUE : System.currentTimeMillis() + (long) (minutes * 60_000);
        passes.computeIfAbsent(f, k -> new HashMap<>()).put(who.getUUID(), until);
        c.soc.names.put(who.getUUID(), who.getGameProfile().getName());
        c.setDirty();
        String how = minutes <= 0 ? "постоянный" : "на " + CityCmd.fmtMs((long) (minutes * 60_000));
        City.say(p, "Пропуск в квартал выдан: " + who.getGameProfile().getName() + " (" + how + ").", ChatFormatting.GREEN);
        City.say(who, "Глава фракции «" + f.ru + "» выдал вам пропуск в квартал (" + how + ").", ChatFormatting.GREEN);
    }

    public void unpass(City c, ServerPlayer p, UUID who) {
        Faction f = c.soc.member.get(p.getUUID());
        if (!isLeader(c, p, f)) { City.say(p, "Пропуска отзывает глава фракции.", ChatFormatting.RED); return; }
        var m = passes.get(f);
        if (m != null && m.remove(who) != null) { City.say(p, "Пропуск отозван.", ChatFormatting.YELLOW); c.setDirty(); }
    }

    public void gates(City c, ServerPlayer p, boolean on) {
        Faction f = c.soc.member.get(p.getUUID());
        if (!isLeader(c, p, f)) { City.say(p, "Ворота открывает глава фракции.", ChatFormatting.RED); return; }
        open.put(f, on);
        c.setDirty();
        c.broadcast("Квартал фракции «" + f.ru + "» " + (on ? "открыт для всех" : "закрыт для чужих") + ".", ChatFormatting.LIGHT_PURPLE);
        if (on && c.story.stormLevel >= 2) {
            c.soc.trust.put(f, Society.clamp(c.soc.trust.get(f) + 5));
            c.soc.tension = Society.clamp(c.soc.tension - 2);
            c.broadcast("В бурю «" + f.ru + "» пустили чужих греться — город это запомнит.", ChatFormatting.GREEN);
        }
    }

    // ------------------------------------------------------------------ охрана (каждые 10 тиков)
    public void guard(City c, MinecraftServer s) {
        if (!c.founded) return;
        for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            if (p.level() != s.overworld()) continue;
            int ox = p.getBlockX() - c.center.getX(), oz = p.getBlockZ() - c.center.getZ();
            long k = Hex.at(ox, oz);
            City.Tile t = c.tiles.get(k);
            boolean bad = false;
            if (!neutral(t)) {
                int lx = ox - Hex.cx(t.q, t.r), lz = oz - Hex.cz(t.q, t.r);
                bad = Hex.edge(lx, lz) >= STREET && !mayEnter(c, p, t.owner);
            }
            if (!bad) { inside.remove(p.getUUID()); continue; }
            int n = inside.merge(p.getUUID(), 10, Integer::sum);
            if (n == 10) p.displayClientMessage(Component.literal("Квартал фракции «" + t.owner.ru + "» — вход по пропуску главы (" + leaderName(c, t.owner) + ")").withStyle(ChatFormatting.RED), true);
            double cx = c.center.getX() + Hex.cx(t.q, t.r) + 0.5, cz = c.center.getZ() + Hex.cz(t.q, t.r) + 0.5;
            Vec3 out = new Vec3(p.getX() - cx, 0, p.getZ() - cz);
            if (out.lengthSqr() < 0.01) out = new Vec3(1, 0, 0);
            out = out.normalize();
            p.push(out.x * 0.35, 0.05, out.z * 0.35);
            p.hurtMarked = true;
            if (n >= 60) {   // на ближайшую улицу
                for (double r = 0; r < 30; r += 0.5) {
                    double x = p.getX() + out.x * r, z = p.getZ() + out.z * r;
                    int lx = (int) Math.floor(x) - c.center.getX() - Hex.cx(t.q, t.r), lz = (int) Math.floor(z) - c.center.getZ() - Hex.cz(t.q, t.r);
                    if (Hex.at((int) Math.floor(x) - c.center.getX(), (int) Math.floor(z) - c.center.getZ()) != k || Hex.edge(lx, lz) < STREET - 1.2) {
                        int y = p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
                        p.teleportTo(x, y, z);
                        break;
                    }
                }
                inside.remove(p.getUUID());
            }
        }
    }

    // ------------------------------------------------------------------ сохранение
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        CompoundTag l = new CompoundTag();
        leader.forEach((f, u) -> l.putUUID(f.name(), u));
        t.put("leader", l);
        CompoundTag v = new CompoundTag();
        leaderVotes.forEach((a, b) -> v.putUUID(a.toString(), b));
        t.put("votes", v);
        CompoundTag ps = new CompoundTag();
        passes.forEach((f, m) -> { CompoundTag x = new CompoundTag(); m.forEach((u, until) -> x.putLong(u.toString(), until)); ps.put(f.name(), x); });
        t.put("passes", ps);
        CompoundTag o = new CompoundTag();
        open.forEach((f, b) -> o.putBoolean(f.name(), b));
        t.put("open", o);
        return t;
    }

    public void load(CompoundTag t) {
        leader.clear(); leaderVotes.clear(); passes.clear(); open.clear();
        CompoundTag l = t.getCompound("leader");
        for (Faction f : Faction.values()) if (l.hasUUID(f.name())) leader.put(f, l.getUUID(f.name()));
        CompoundTag v = t.getCompound("votes");
        for (String k : v.getAllKeys()) try { leaderVotes.put(UUID.fromString(k), v.getUUID(k)); } catch (Exception ignored) {}
        CompoundTag ps = t.getCompound("passes");
        for (Faction f : Faction.values()) {
            if (!ps.contains(f.name())) continue;
            CompoundTag x = ps.getCompound(f.name());
            Map<UUID, Long> m = new HashMap<>();
            for (String k : x.getAllKeys()) try { m.put(UUID.fromString(k), x.getLong(k)); } catch (Exception ignored) {}
            passes.put(f, m);
        }
        CompoundTag o = t.getCompound("open");
        for (Faction f : Faction.values()) if (o.contains(f.name())) open.put(f, o.getBoolean(f.name()));
    }
}
