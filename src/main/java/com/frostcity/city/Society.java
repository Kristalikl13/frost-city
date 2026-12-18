package com.frostcity.city;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Общество города: дух времени (три оси), фракции (доля в Совете и доверие к распорядителю), законы, заседания Совета,
 * обещания, напряжение, выборы распорядителя. Игроки вступают во фракции и голосуют; сомневающихся делегатов
 * фракции ведут голоса её игроков.
 */
public final class Society {
    public final double[] zeit = new double[3];
    public final EnumMap<Faction, Double> share = new EnumMap<>(Faction.class), trust = new EnumMap<>(Faction.class);
    public final EnumMap<Faction, Boolean> active = new EnumMap<>(Faction.class);
    public final Map<String, Law> laws = new LinkedHashMap<>();
    public final Map<UUID, Faction> member = new HashMap<>();
    public final Map<UUID, String> names = new HashMap<>();
    public double tension;
    /** Добавка к напряжению от идущих протестов (ставит Protests). */
    public double protestTension;
    double deathBuf;

    // заседание
    public Law session;
    public String proposer = "";
    public Faction proposerFaction;
    public long sessionEnd, nextSession;
    public final Map<UUID, Boolean> votes = new HashMap<>();
    public final EnumMap<Faction, Integer> bonus = new EnumMap<>(Faction.class);
    public long sessionMs = 10 * 60_000L;

    // обещания: фракция → неделя-срок
    public final EnumMap<Faction, Integer> promises = new EnumMap<>(Faction.class);
    /** Когда закон в последний раз отклоняли (неделя) — фракции не вносят его снова раньше чем через 5 недель. */
    public final java.util.EnumMap<Law, Integer> rejected = new java.util.EnumMap<>(Law.class);

    // выборы
    public boolean election;
    public long electionEnd;
    public long electionMs = 30 * 60_000L;
    public final Map<UUID, String> candidates = new LinkedHashMap<>();
    public final Map<UUID, UUID> ballots = new HashMap<>();
    public int lastElectionWeek;

    static final EnumMap<Faction, Double> BASE = new EnumMap<>(Faction.class);

    static {
        for (Faction f : Faction.values()) BASE.put(f, 0.5);
        BASE.put(Faction.ENGINEERS, 3.0); BASE.put(Faction.HEARTH, 3.0); BASE.put(Faction.WARDENS, 2.0); BASE.put(Faction.REBORN, 2.0);
    }

    public Society() { reset(); }

    public void reset() {
        java.util.Arrays.fill(zeit, 0);
        double sum = BASE.values().stream().mapToDouble(Double::doubleValue).sum();
        for (Faction f : Faction.values()) {
            double s = BASE.get(f) >= 2 ? BASE.get(f) / 10.0 : 0;
            share.put(f, s);
            trust.put(f, 55.0);
            active.put(f, s > 0);
        }
        laws.clear();
        session = null;
        votes.clear();
        bonus.clear();
        promises.clear();
        tension = 10;
        election = false;
        candidates.clear();
        ballots.clear();
    }

    // ================================================================== законы → эффекты
    public Law.Effects effects() {
        Law.Effects e = new Law.Effects();
        for (Law l : laws.values()) l.fx.accept(e);
        return e;
    }

    public double avgTrust() {
        double s = 0, w = 0;
        for (Faction f : Faction.values()) if (active.get(f)) { s += share.get(f) * trust.get(f); w += share.get(f); }
        return w <= 0 ? 50 : s / w;
    }

    public int seats(Faction f) { return active.get(f) ? (int) Math.round(share.get(f) * 100) : 0; }

    // ================================================================== подсчёт голосов
    public static final class Tally {
        public final EnumMap<Faction, int[]> by = new EnumMap<>(Faction.class);   // да, нет, сомневаются
        public int yes, no, undecided, people;
    }

    public int stance(Faction f) {
        if (session == null) return 0;
        return session.fit(f) * 14 + (int) ((trust.get(f) - 50) * 0.4) + bonus.getOrDefault(f, 0);
    }

    public Tally tally(Law.Effects e) {
        Tally t = new Tally();
        for (Faction f : Faction.values()) {
            int n = seats(f);
            if (n <= 0) continue;
            int st = stance(f);
            int y = 0, no = 0, u = 0;
            if (st >= 12) y = n;
            else if (st <= -12) no = n;
            else {
                double py = 0, pn = 0;
                City cc = City.current();
                for (var v : votes.entrySet()) if (member.get(v.getKey()) == f) {
                    double w = cc == null ? 1 : cc.civ.weight(v.getKey(), f);   // уважаемых во фракции слушают больше
                    if (v.getValue()) py += w; else pn += w;
                }
                if (py + pn > 0) { y = (int) Math.round(n * py / (py + pn)); no = n - y; }
                else {
                    // без игроков сомневающиеся решают по доверию к распорядителю и по тому, насколько закон им близок
                    double lean = Math.max(0, Math.min(1, trust.get(f) / 100.0 + st / 40.0));
                    y = (int) Math.round(n * lean * 0.7);
                    no = (int) Math.round(n * (1 - lean) * 0.7);
                    u = n - y - no;
                }
            }
            t.by.put(f, new int[]{y, no, u});
            t.yes += y; t.no += no; t.undecided += u;
        }
        // голоса игроков без фракции — «народные места»
        for (var v : votes.entrySet()) {
            if (member.containsKey(v.getKey())) continue;
            int w = (int) Math.round(e.playerWeight);
            if (v.getValue()) t.yes += w; else t.no += w;
            t.people += w;
        }
        return t;
    }

    // ================================================================== действия
    public boolean propose(City c, ServerPlayer p, Law l, Faction by) {
        long now = System.currentTimeMillis();
        if (c.civ.captain && by != Faction.WARDENS && (p == null || !p.hasPermissions(2))) {
            if (p != null) City.say(p, "Совет распущен: законы вносит только Капитан стражи.", ChatFormatting.RED);
            return false;
        }
        if (session != null) { City.say(p, "Совет уже заседает.", ChatFormatting.RED); return false; }
        if (laws.get(l.group) == l) { City.say(p, "Этот закон уже действует.", ChatFormatting.RED); return false; }
        if (by == null && now < nextSession) { City.say(p, "Совет соберётся снова через " + CityCmd.fmtMs(nextSession - now) + ".", ChatFormatting.RED); return false; }
        session = l;
        proposerFaction = by;
        proposer = by != null ? by.ru : (p != null ? p.getGameProfile().getName() : "распорядитель");
        sessionEnd = now + sessionMs;
        votes.clear();
        bonus.clear();
        c.broadcast("Совет: " + proposer + " вносит закон «" + l.ru + "» (" + l.group.toLowerCase() + "). " + l.desc + " Голосуйте: /city vote yes|no или в зале Совета (K).", ChatFormatting.LIGHT_PURPLE);
        return true;
    }

    public void vote(City c, ServerPlayer p, boolean yes) {
        if (session == null) { City.say(p, "Сейчас нет заседания.", ChatFormatting.RED); return; }
        if (!votes.containsKey(p.getUUID())) c.stat(p.getUUID(), City.ST_VOTE, 1);
        votes.put(p.getUUID(), yes);
        names.put(p.getUUID(), p.getGameProfile().getName());
        c.civ.voted(p, session, yes);
        City.say(p, "Ваш голос: " + (yes ? "за" : "против") + " «" + session.ru + "».", ChatFormatting.LIGHT_PURPLE);
    }

    /** Переговоры распорядителя: 0 — подкуп, 1 — обещание. */
    public void negotiate(City c, ServerPlayer p, Faction f, int kind) {
        if (session == null || !active.get(f)) return;
        if (bonus.containsKey(f)) { City.say(p, f.ru + ": с нами уже договорились.", ChatFormatting.RED); return; }
        if (kind == 0) {
            int cost = Math.max(5, seats(f) * 3);
            if (c.stock[Res.HEATSTAMPS.ordinal()] < cost) { City.say(p, "Нужно " + cost + " теплоталонов.", ChatFormatting.RED); return; }
            c.stock[Res.HEATSTAMPS.ordinal()] -= cost;
            bonus.put(f, 25);
            tension += 2;
            c.broadcast("Распорядитель заплатил фракции «" + f.ru + "» " + cost + " теплоталонов за голоса.", ChatFormatting.GRAY);
        } else {
            if (promises.containsKey(f)) { City.say(p, f.ru + " ещё ждут исполнения прошлого обещания.", ChatFormatting.RED); return; }
            bonus.put(f, 30);
            promises.put(f, c.week + 2);
            c.broadcast("Распорядитель обещал фракции «" + f.ru + "» принять угодный ей закон до " + (c.week + 2) + "-й недели.", ChatFormatting.GRAY);
        }
    }

    public void join(City c, ServerPlayer p, Faction f) {
        if (!active.get(f)) { City.say(p, "Фракции «" + f.ru + "» сейчас нет в городе.", ChatFormatting.RED); return; }
        Faction old = member.put(p.getUUID(), f);
        names.put(p.getUUID(), p.getGameProfile().getName());
        c.broadcast(p.getGameProfile().getName() + " вступает во фракцию «" + f.ru + "».", ChatFormatting.LIGHT_PURPLE);
        if (old != null && old != f) c.quarters.recount(c, old);
        c.quarters.recount(c, f);
    }

    public void leave(City c, ServerPlayer p) {
        Faction old = member.remove(p.getUUID());
        City.say(p, "Вы вышли из фракции.", ChatFormatting.GRAY);
        if (old != null) c.quarters.recount(c, old);
    }

    public void run(City c, ServerPlayer p) {
        candidates.put(p.getUUID(), p.getGameProfile().getName());
        c.broadcast(p.getGameProfile().getName() + " выдвигается в распорядители." + (election ? "" : " Выборы — раз в 14 дней или при недоверии Совета."), ChatFormatting.GOLD);
    }

    public void elect(City c, ServerPlayer p, UUID who) {
        if (!election) { City.say(p, "Выборы сейчас не идут.", ChatFormatting.RED); return; }
        if (!candidates.containsKey(who)) return;
        ballots.put(p.getUUID(), who);
        City.say(p, "Ваш голос — за " + candidates.get(who) + ".", ChatFormatting.GOLD);
    }

    public void startElection(City c, String why) {
        if (election || c.civ.captain) return;
        election = true;
        electionEnd = System.currentTimeMillis() + electionMs;
        ballots.clear();
        lastElectionWeek = c.week;
        c.broadcast("Выборы распорядителя: " + why + " Выдвинуться — /city run, голосовать — /city elect <ник>, в зале Совета (K) или у урны на площади. Кандидаты говорят с трибуны — их слышит весь город. Итог через " + CityCmd.fmtMs(electionMs) + ".", ChatFormatting.GOLD);
        var srv = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (srv != null) Civic.stage(srv.overworld(), c, true);
    }

    // ================================================================== время
    /** Раз в секунду. */
    public void tick(City c, MinecraftServer s, double dw) {
        long now = System.currentTimeMillis();
        Law.Effects e = effects();
        if (session != null && now >= sessionEnd) resolve(c, e);
        if (election && now >= electionEnd) finishElection(c, s);
        // напряжение
        double tr = 0;
        for (double v : c.trouble) tr += v;
        tr /= 5;
        deathBuf *= Math.max(0, 1 - dw * 2);
        double target = tr * 0.6 + (100 - avgTrust()) * 0.25 + e.tension + deathBuf * e.deathTension + promises.size() * 2
                - 6 * Math.min(3, c.hubCount(Hub.COMM)) - (c.way(Idea.MAINTENANCE) == 1 ? 2 : 0)
                - 2 * Building.count(c, Building.WORKSHOPS) + protestTension;
        target = Math.max(0, Math.min(100, target));
        tension += (target - tension) * Math.min(1, dw * 4);
        // недоверие Совета
        if (c.steward != null && avgTrust() < 22 && !election) {
            c.broadcast("Совет выразил недоверие распорядителю " + c.stewardName + ". Он снят с должности.", ChatFormatting.RED);
            c.steward = null;
            c.stewardName = "";
            for (Faction f : Faction.values()) trust.put(f, Math.max(trust.get(f), 40.0));
            startElection(c, "недоверие Совета.");
        }
    }

    void deaths(double people) { deathBuf += people / 40.0; }

    void resolve(City c, Law.Effects e) {
        Tally t = tally(e);
        int total = t.yes + t.no + t.undecided;
        boolean pass = t.yes * 2 > total;
        Law l = session;
        session = null;
        nextSession = System.currentTimeMillis() + Math.max(60_000L, (long) (c.weekMs / Math.max(0.0001, c.speed) / 7));
        if (pass) Life.log(c, "Совет принял закон «" + l.ru + "».");
        c.broadcast("Совет: «" + l.ru + "» — " + (pass ? "ПРИНЯТ" : "отклонён") + " (за " + t.yes + ", против " + t.no + ", воздержались " + t.undecided + ").",
                pass ? ChatFormatting.GREEN : ChatFormatting.RED);
        if (pass) {
            laws.put(l.group, l);
            for (int i = 0; i < 3; i++) zeit[i] = Math.max(-100, Math.min(100, zeit[i] + l.axes[i] * 8));
            for (Faction f : Faction.values()) {
                int fit = l.fit(f);
                double d = fit * 6.0;
                if (d < 0) d *= e.trustLossMul;
                trust.put(f, clamp(trust.get(f) + d));
                if (fit >= 2 && promises.remove(f) != null) {
                    trust.put(f, clamp(trust.get(f) + 5));
                    c.broadcast("Обещание фракции «" + f.ru + "» исполнено.", ChatFormatting.GREEN);
                }
            }
        } else {
            rejected.put(l, c.week);
            if (proposerFaction != null) trust.put(proposerFaction, clamp(trust.get(proposerFaction) - 5));
        }
        votes.clear();
        bonus.clear();
        proposerFaction = null;
    }

    void finishElection(City c, MinecraftServer s) {
        election = false;
        Civic.stage(s.overworld(), c, false);
        Map<UUID, Integer> count = new HashMap<>();
        for (UUID who : ballots.values()) count.merge(who, 1, Integer::sum);
        UUID best = null;
        int bv = -1;
        for (UUID cand : candidates.keySet()) {
            int v = count.getOrDefault(cand, 0);
            double m = c.merit.getOrDefault(cand, 0.0);
            if (v > bv || (v == bv && best != null && m > c.merit.getOrDefault(best, 0.0))) { bv = v; best = cand; }
        }
        if (best == null) { c.broadcast("Выборы не состоялись: нет кандидатов.", ChatFormatting.GRAY); return; }
        c.steward = best;
        c.stewardName = candidates.get(best);
        c.broadcast("Новый распорядитель города — " + c.stewardName + " (" + bv + " голосов).", ChatFormatting.GOLD);
        candidates.clear();
        ballots.clear();
    }

    /** Раз в неделю: сдвиг фракций к духу времени, дрейф доверия, обещания, предложения фракций, плановые выборы. */
    public void weekly(City c, MinecraftServer s) {
        // доли
        Map<Faction, Double> target = new EnumMap<>(Faction.class);
        double sum = 0;
        Map<Faction, Integer> mem = new EnumMap<>(Faction.class);
        for (Faction f : member.values()) mem.merge(f, 1, Integer::sum);
        for (Faction f : Faction.values()) {
            double dot = (f.axes[0] * zeit[0] + f.axes[1] * zeit[1] + f.axes[2] * zeit[2]) / 100.0;
            double v = BASE.get(f) * Math.exp(dot * 1.6) * (1 + 0.15 * mem.getOrDefault(f, 0));
            target.put(f, v);
            sum += v;
        }
        for (Faction f : Faction.values()) {
            double t = target.get(f) / sum;
            double sh = share.get(f) + (t - share.get(f)) * 0.35;
            share.put(f, sh);
            boolean was = active.get(f);
            if (!was && sh >= 0.07) { active.put(f, true); c.broadcast("В городе появилась новая фракция: «" + f.ru + "» — " + f.about, ChatFormatting.LIGHT_PURPLE); }
            if (was && sh < 0.04 && !mem.containsKey(f)) { active.put(f, false); c.broadcast("Фракция «" + f.ru + "» растворилась в других.", ChatFormatting.GRAY); }
        }
        // доверие
        double tr = 0;
        for (double v : c.trouble) tr += v;
        tr /= 5;
        double bonusTrust = c.way(Idea.COMMS) == 1 ? 2 : 0;
        for (Faction f : Faction.values()) trust.put(f, clamp(trust.get(f) + (55 - trust.get(f)) * 0.12 - tr * 0.12 - tension * 0.05 + bonusTrust));
        // обещания
        for (var it = promises.entrySet().iterator(); it.hasNext(); ) {
            var p = it.next();
            if (c.week > p.getValue()) {
                trust.put(p.getKey(), clamp(trust.get(p.getKey()) - 20));
                tension += 8;
                c.broadcast("Распорядитель не сдержал обещание фракции «" + p.getKey().ru + "». Доверие рухнуло.", ChatFormatting.RED);
                it.remove();
            }
        }
        // фракция с наименьшим доверием сама вносит закон
        if (session == null) {
            Faction worst = null;
            for (Faction f : Faction.values()) if (active.get(f) && (worst == null || trust.get(f) < trust.get(worst))) worst = f;
            if (worst != null) {
                Law best = null;
                for (Law l : Law.values()) {
                    if (laws.get(l.group) == l || c.week - rejected.getOrDefault(l, -100) < 5) continue;
                    if (best == null || l.fit(worst) > best.fit(worst)) best = l;
                }
                if (best != null && best.fit(worst) >= 2) propose(c, null, best, worst);
            }
        }
        if (!election && c.week - lastElectionWeek >= 14 && !s.getPlayerList().getPlayers().isEmpty()) startElection(c, "плановые, раз в две недели (14 дней).");
    }

    static double clamp(double v) { return Math.max(0, Math.min(100, v)); }

    // ================================================================== сохранение
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        for (int i = 0; i < 3; i++) t.putDouble("z" + i, zeit[i]);
        CompoundTag fs = new CompoundTag();
        for (Faction f : Faction.values()) {
            CompoundTag x = new CompoundTag();
            x.putDouble("s", share.get(f)); x.putDouble("t", trust.get(f)); x.putBoolean("a", active.get(f));
            if (promises.containsKey(f)) x.putInt("p", promises.get(f));
            fs.put(f.name(), x);
        }
        t.put("f", fs);
        ListTag ls = new ListTag();
        for (Law l : laws.values()) { CompoundTag x = new CompoundTag(); x.putString("l", l.name()); ls.add(x); }
        t.put("laws", ls);
        CompoundTag m = new CompoundTag();
        member.forEach((k, v) -> m.putString(k.toString(), v.name()));
        t.put("mem", m);
        CompoundTag nm = new CompoundTag();
        names.forEach((k, v) -> nm.putString(k.toString(), v));
        t.put("names", nm);
        CompoundTag cand = new CompoundTag();
        candidates.forEach((k, v) -> cand.putString(k.toString(), v));
        t.put("cand", cand);
        t.putDouble("tension", tension);
        t.putInt("lastEl", lastElectionWeek);
        t.putLong("sessMs", sessionMs);
        t.putLong("elMs", electionMs);
        if (session != null) { t.putString("sess", session.name()); t.putLong("sessEnd", sessionEnd); t.putString("prop", proposer); if (proposerFaction != null) t.putString("propF", proposerFaction.name()); }
        if (election) t.putLong("elEnd", electionEnd);
        return t;
    }

    public void load(CompoundTag t) {
        reset();
        if (t.isEmpty()) return;
        for (int i = 0; i < 3; i++) zeit[i] = t.getDouble("z" + i);
        CompoundTag fs = t.getCompound("f");
        for (Faction f : Faction.values()) {
            if (!fs.contains(f.name())) continue;
            CompoundTag x = fs.getCompound(f.name());
            share.put(f, x.getDouble("s")); trust.put(f, x.getDouble("t")); active.put(f, x.getBoolean("a"));
            if (x.contains("p")) promises.put(f, x.getInt("p"));
        }
        for (Tag x : t.getList("laws", Tag.TAG_COMPOUND)) {
            try { Law l = Law.valueOf(((CompoundTag) x).getString("l")); laws.put(l.group, l); } catch (Exception ignored) {}
        }
        CompoundTag m = t.getCompound("mem");
        for (String k : m.getAllKeys()) try { member.put(UUID.fromString(k), Faction.valueOf(m.getString(k))); } catch (Exception ignored) {}
        CompoundTag nm = t.getCompound("names");
        for (String k : nm.getAllKeys()) try { names.put(UUID.fromString(k), nm.getString(k)); } catch (Exception ignored) {}
        CompoundTag cand = t.getCompound("cand");
        for (String k : cand.getAllKeys()) try { candidates.put(UUID.fromString(k), cand.getString(k)); } catch (Exception ignored) {}
        tension = t.getDouble("tension");
        lastElectionWeek = t.getInt("lastEl");
        if (t.contains("sessMs")) sessionMs = t.getLong("sessMs");
        if (t.contains("elMs")) electionMs = t.getLong("elMs");
        if (t.contains("sess")) {
            try {
                session = Law.valueOf(t.getString("sess"));
                sessionEnd = t.getLong("sessEnd");
                proposer = t.getString("prop");
                if (t.contains("propF")) proposerFaction = Faction.valueOf(t.getString("propF"));
            } catch (Exception ignored) { session = null; }
        }
        if (t.contains("elEnd")) { election = true; electionEnd = t.getLong("elEnd"); }
    }

    public List<Law> proposable() {
        List<Law> out = new ArrayList<>();
        for (Law l : Law.values()) if (laws.get(l.group) != l) out.add(l);
        return out;
    }
}
