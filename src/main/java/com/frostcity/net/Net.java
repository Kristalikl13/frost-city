package com.frostcity.net;

import com.frostcity.FrostCity;
import com.frostcity.city.City;
import com.frostcity.city.DType;
import com.frostcity.city.Hex;
import com.frostcity.city.Res;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

public final class Net {
    private Net() {}

    static final String V = "1";
    public static final SimpleChannel CH = NetworkRegistry.newSimpleChannel(FrostCity.id("main"), () -> V, V::equals, V::equals);

    // ------------------------------------------------------------------ сводка для HUD (сервер → клиент)
    public static final class Hud {
        public boolean founded;
        public int week, genPower, genLevel;
        public float weekFrac, temp, feel, body;
        public long msLeft;
        public final double[] stock = new double[Res.values().length], rate = new double[Res.values().length];
        public double pop, workforce, workNeed, heatSupply, heatDemand, shelter;
        public final float[] trouble = new float[5];
        public String steward = "";
        public String chapter = "", dilemma = "";
        public int storm, weather = 1;
        public final List<String> goals = new ArrayList<>();
        /** Задание разведчика ("где|что|срок") и цели рядом. */
        public String scout = "";
        /** Центр и радиус застроенного города: там тепло генератора, снег почти не идёт. */
        public int cityX, cityZ, cityR;
        public long[] targets = new long[0];
        /** Сезон: состояние, остаток отсчёта, сколько людей онлайн. */
        public int season, online;
        public long countdown;
        /** Генератор: износ, авария, ядра, резервный котёл. */
        public float strain;
        public boolean broken, boilerOn;
        public int cores, valvesLeft;
        /** Прогноз метеостанции (пусто — станции нет). */
        public String forecast = "";
        /** Событие дня и северное сияние. */
        public String event = "";
        public boolean aurora;

        public static Hud of(City c, float feel, float body) {
            Hud h = new Hud();
            h.founded = c.founded;
            h.season = c.season.state;
            h.countdown = c.season.countdownLeft();
            h.strain = (float) c.gen.strain; h.broken = c.gen.broken; h.boilerOn = c.gen.boilerOn; h.cores = c.gen.cores;
            h.valvesLeft = c.gen.valves.size() - c.gen.fixed.size();
            h.forecast = c.stations.isEmpty() ? "" : com.frostcity.wild.WildBlocks.forecast(c);
            h.event = c.happen.kind == com.frostcity.city.Happen.Kind.NONE ? "" : c.happen.kind.ru + (c.happen.need > 0 && c.happen.kind != com.frostcity.city.Happen.Kind.CRACK && c.happen.kind != com.frostcity.city.Happen.Kind.FIRE ? " " + c.happen.progress + "/" + c.happen.need : c.happen.kind == com.frostcity.city.Happen.Kind.FIRE || c.happen.kind == com.frostcity.city.Happen.Kind.CRACK ? " · осталось " + c.happen.points.size() : "");
            h.aurora = c.happen.kind == com.frostcity.city.Happen.Kind.AURORA || c.happen.kind == com.frostcity.city.Happen.Kind.FESTIVAL;
            h.week = c.week;
            h.weekFrac = (float) c.weekFrac;
            h.msLeft = (long) ((1 - c.weekFrac) * c.weekMs / Math.max(0.0001, c.speed));
            h.temp = (float) c.temperature();
            h.feel = feel;
            h.body = body;
            h.genPower = c.genPower;
            h.genLevel = c.genLevel;
            System.arraycopy(c.stock, 0, h.stock, 0, h.stock.length);
            System.arraycopy(c.rate, 0, h.rate, 0, h.rate.length);
            h.pop = c.pop; h.workforce = c.workforce; h.workNeed = c.workNeed; h.heatSupply = c.heatSupply; h.heatDemand = c.heatDemand; h.shelter = c.shelter;
            for (int i = 0; i < 5; i++) h.trouble[i] = (float) c.trouble[i];
            h.steward = c.stewardName == null ? "" : c.stewardName;
            String[] ch = com.frostcity.city.Story.CHAPTERS[Math.min(c.story.chapter, com.frostcity.city.Story.CHAPTERS.length - 1)];
            h.chapter = ch[0] + ": " + ch[1];
            h.storm = c.story.stormLevel;
            h.weather = c.story.weather;
            h.dilemma = c.story.dilemma >= 0 ? com.frostcity.city.Story.DILEMMAS[c.story.dilemma].title() : "";
            for (var g : c.story.goals(c)) {
                String need = g.need() >= 100 ? CityNum.n(g.need()) : String.valueOf(Math.round(g.need()));
                h.goals.add((g.done() ? "✔ " : "• ") + g.text() + (g.need() > 1 ? " " + CityNum.n(Math.min(g.have(), g.need())) + "/" + need : ""));
            }
            if (c.story.chapter >= 6 && !c.story.ending.isEmpty()) h.goals.add(c.story.ending);
            if (c.founded && c.heatSupply > 0) {
                h.cityX = c.center.getX();
                h.cityZ = c.center.getZ();
                double r = 0;
                for (var t : c.tiles.values())
                    if (t.state == com.frostcity.city.City.TState.BUILT || t.state == com.frostcity.city.City.TState.BUILDING)
                        r = Math.max(r, Math.hypot(com.frostcity.city.Hex.cx(t.q, t.r), com.frostcity.city.Hex.cz(t.q, t.r)));
                h.cityR = (int) r + 22;
            }
            return h;
        }

        void write(FriendlyByteBuf b) {
            b.writeBoolean(founded); b.writeVarInt(week); b.writeVarInt(genPower); b.writeVarInt(genLevel);
            b.writeFloat(weekFrac); b.writeFloat(temp); b.writeFloat(feel); b.writeFloat(body); b.writeLong(msLeft);
            for (double d : stock) b.writeDouble(d);
            for (double d : rate) b.writeDouble(d);
            b.writeDouble(pop); b.writeDouble(workforce); b.writeDouble(workNeed); b.writeDouble(heatSupply); b.writeDouble(heatDemand); b.writeDouble(shelter);
            for (float f : trouble) b.writeFloat(f);
            b.writeUtf(steward);
            b.writeUtf(chapter); b.writeUtf(dilemma); b.writeVarInt(storm); b.writeVarInt(weather);
            b.writeVarInt(goals.size()); for (String g : goals) b.writeUtf(g);
            b.writeUtf(scout); b.writeLongArray(targets);
            b.writeVarInt(cityX); b.writeVarInt(cityZ); b.writeVarInt(cityR);
            b.writeVarInt(season); b.writeVarInt(online); b.writeLong(countdown);
            b.writeFloat(strain); b.writeBoolean(broken); b.writeBoolean(boilerOn); b.writeVarInt(cores); b.writeVarInt(valvesLeft);
            b.writeUtf(forecast); b.writeUtf(event); b.writeBoolean(aurora);
        }

        static Hud read(FriendlyByteBuf b) {
            Hud h = new Hud();
            h.founded = b.readBoolean(); h.week = b.readVarInt(); h.genPower = b.readVarInt(); h.genLevel = b.readVarInt();
            h.weekFrac = b.readFloat(); h.temp = b.readFloat(); h.feel = b.readFloat(); h.body = b.readFloat(); h.msLeft = b.readLong();
            for (int i = 0; i < h.stock.length; i++) h.stock[i] = b.readDouble();
            for (int i = 0; i < h.rate.length; i++) h.rate[i] = b.readDouble();
            h.pop = b.readDouble(); h.workforce = b.readDouble(); h.workNeed = b.readDouble(); h.heatSupply = b.readDouble(); h.heatDemand = b.readDouble(); h.shelter = b.readDouble();
            for (int i = 0; i < 5; i++) h.trouble[i] = b.readFloat();
            h.steward = b.readUtf();
            h.chapter = b.readUtf(); h.dilemma = b.readUtf(); h.storm = b.readVarInt(); h.weather = b.readVarInt();
            int n = b.readVarInt(); for (int i = 0; i < n; i++) h.goals.add(b.readUtf());
            h.scout = b.readUtf(); h.targets = b.readLongArray();
            h.cityX = b.readVarInt(); h.cityZ = b.readVarInt(); h.cityR = b.readVarInt();
            h.season = b.readVarInt(); h.online = b.readVarInt(); h.countdown = b.readLong();
            h.strain = b.readFloat(); h.broken = b.readBoolean(); h.boilerOn = b.readBoolean(); h.cores = b.readVarInt(); h.valvesLeft = b.readVarInt();
            h.forecast = b.readUtf(); h.event = b.readUtf(); h.aurora = b.readBoolean();
            return h;
        }

        void handle(Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.frostcity.client.ClientState.hud(this)));
            c.get().setPacketHandled(true);
        }
    }

    // ------------------------------------------------------------------ карта (клиент просит → сервер шлёт)
    public record MapReq() {
        void write(FriendlyByteBuf b) {}

        static MapReq read(FriendlyByteBuf b) { return new MapReq(); }

        void handle(Supplier<NetworkEvent.Context> c) {
            ServerPlayer p = c.get().getSender();
            c.get().enqueueWork(() -> { if (p != null) sendMap(p); });
            c.get().setPacketHandled(true);
        }
    }

    public static final class TileInfo {
        public int q, r, state, dep, district, dtype, mode, hub = -1, owner = -1, slots;
        public float progress, depLeft, qProgress;
        /** Сколько тепла доходит до клетки (1 — тепло, <0.5 — мёрзнут); −1 — не жилая/лёд. */
        public float heat = -1;
        public String dname = "", buildings = "", queued = "";
    }

    public static final class MapData {
        public int radius;
        public boolean canAct;
        public final List<TileInfo> tiles = new ArrayList<>();
        public final int[] ideas = new int[com.frostcity.city.Idea.values().length];   // −1 — нет, иначе путь
        public int research = -1, researchWay, teams;
        public float researchProg;
        public boolean institute;

        void write(FriendlyByteBuf b) {
            for (int v : ideas) b.writeByte(v);
            b.writeVarInt(research); b.writeVarInt(researchWay); b.writeFloat(researchProg); b.writeVarInt(teams); b.writeBoolean(institute);
            b.writeVarInt(radius); b.writeBoolean(canAct); b.writeVarInt(tiles.size());
            for (TileInfo t : tiles) {
                b.writeVarInt(t.q); b.writeVarInt(t.r); b.writeByte(t.state); b.writeByte(t.dep); b.writeVarInt(t.district);
                b.writeByte(t.dtype); b.writeByte(t.mode); b.writeFloat(t.progress); b.writeFloat(t.depLeft); b.writeUtf(t.dname); b.writeByte(t.hub); b.writeByte(t.owner);
                b.writeVarInt(t.slots); b.writeUtf(t.buildings); b.writeUtf(t.queued); b.writeFloat(t.qProgress); b.writeFloat(t.heat);
            }
        }

        static MapData read(FriendlyByteBuf b) {
            MapData m = new MapData();
            for (int i = 0; i < m.ideas.length; i++) m.ideas[i] = b.readByte();
            m.research = b.readVarInt(); m.researchWay = b.readVarInt(); m.researchProg = b.readFloat(); m.teams = b.readVarInt(); m.institute = b.readBoolean();
            m.radius = b.readVarInt(); m.canAct = b.readBoolean();
            int n = b.readVarInt();
            for (int i = 0; i < n; i++) {
                TileInfo t = new TileInfo();
                t.q = b.readVarInt(); t.r = b.readVarInt(); t.state = b.readByte(); t.dep = b.readByte(); t.district = b.readVarInt();
                t.dtype = b.readByte(); t.mode = b.readByte(); t.progress = b.readFloat(); t.depLeft = b.readFloat(); t.dname = b.readUtf(); t.hub = b.readByte(); t.owner = b.readByte();
                t.slots = b.readVarInt(); t.buildings = b.readUtf(); t.queued = b.readUtf(); t.qProgress = b.readFloat(); t.heat = b.readFloat();
                m.tiles.add(t);
            }
            return m;
        }

        void handle(Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.frostcity.client.ClientState.map(this)));
            c.get().setPacketHandled(true);
        }
    }

    public static void sendMap(ServerPlayer p) {
        City c = City.get(p.server);
        MapData m = new MapData();
        m.radius = c.radius;
        m.canAct = c.canAct(p);
        java.util.Arrays.fill(m.ideas, -1);
        c.ideas.forEach((k, v) -> m.ideas[k.ordinal()] = v);
        m.research = c.research == null ? -1 : c.research.ordinal();
        m.researchWay = c.researchWay;
        m.researchProg = (float) c.researchProg;
        c.compute();
        m.teams = c.teams;
        m.institute = c.hubCount(com.frostcity.city.Hub.INSTITUTE) > 0;
        for (City.Tile t : c.tiles.values()) {
            TileInfo i = new TileInfo();
            i.q = t.q; i.r = t.r; i.state = t.state.ordinal(); i.dep = t.dep.ordinal(); i.district = t.district;
            City.District d = c.districtOf(t);
            DType ty = t.state == City.TState.BUILDING && t.pending != null ? t.pending : d != null ? d.type : null;
            i.dtype = ty == null ? -1 : ty.ordinal();
            i.mode = d == null ? 0 : d.mode;
            i.dname = d == null ? "" : d.name;
            i.progress = (float) t.progress;
            i.depLeft = (float) t.depLeft;
            i.hub = t.hub == null ? -1 : t.hub.ordinal();
            i.owner = t.owner == null ? -1 : t.owner.ordinal();
            if (d != null) { i.slots = d.slots(); i.buildings = String.join(",", d.buildings); i.queued = d.queued; i.qProgress = (float) d.qProgress; }
            if (t.state == City.TState.BUILT || t.state == City.TState.BUILDING) i.heat = (float) c.tileHeat(t);
            m.tiles.add(i);
        }
        CH.send(PacketDistributor.PLAYER.with(() -> p), m);
    }

    // ------------------------------------------------------------------ приказ с карты (клиент → сервер)
    public static final int A_BREAK = 1, A_BUILD = 2, A_DEMOLISH = 3, A_MODE = 4, A_POWER = 5, A_HUB = 6, A_RESEARCH = 7, A_OWNER = 8, A_BUILDING = 9, A_UNBUILD = 10;

    public record MapAct(int action, int q, int r, int arg) {
        void write(FriendlyByteBuf b) { b.writeVarInt(action); b.writeVarInt(q); b.writeVarInt(r); b.writeVarInt(arg); }

        static MapAct read(FriendlyByteBuf b) { return new MapAct(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt()); }

        void handle(Supplier<NetworkEvent.Context> c) {
            ServerPlayer p = c.get().getSender();
            c.get().enqueueWork(() -> {
                if (p == null) return;
                City city = City.get(p.server);
                if (!city.founded) return;
                if (!city.canAct(p)) {
                    com.frostcity.city.City.say(p, "Приказы отдаёт только распорядитель города.", net.minecraft.ChatFormatting.RED);
                    return;
                }
                City.Tile t = city.tile(q, r);
                switch (action) {
                    case A_BREAK -> city.frostbreak(p, t);
                    case A_BUILD -> { if (arg >= 0 && arg < DType.values().length) city.build(p, t, DType.values()[arg]); }
                    case A_DEMOLISH -> city.demolish(p, t);
                    case A_MODE -> city.toggleMode(p, t);
                    case A_POWER -> city.power(p, arg);
                    case A_HUB -> { if (arg >= 0 && arg < com.frostcity.city.Hub.values().length) city.buildHub(p, t, com.frostcity.city.Hub.values()[arg]); }
                    case A_BUILDING -> { if (arg >= 0 && arg < com.frostcity.city.Building.values().length) city.addBuilding(p, t, com.frostcity.city.Building.values()[arg]); }
                    case A_UNBUILD -> { if (arg >= 0 && arg < com.frostcity.city.Building.values().length) city.removeBuilding(p, t, com.frostcity.city.Building.values()[arg]); }
                    case A_OWNER -> city.quarters.assign(city, p, t, arg >= 0 && arg < com.frostcity.city.Faction.values().length ? com.frostcity.city.Faction.values()[arg] : null);
                    case A_RESEARCH -> { if (q >= 0 && q < com.frostcity.city.Idea.values().length) city.startResearch(p, com.frostcity.city.Idea.values()[q], r); }
                    default -> {}
                }
                sendMap(p);
            });
            c.get().setPacketHandled(true);
        }
    }


    // ------------------------------------------------------------------ Совет (клиент просит → сервер шлёт; действия)
    public record CouncilReq() {
        void write(FriendlyByteBuf b) {}

        static CouncilReq read(FriendlyByteBuf b) { return new CouncilReq(); }

        void handle(Supplier<NetworkEvent.Context> c) {
            ServerPlayer p = c.get().getSender();
            c.get().enqueueWork(() -> { if (p != null) sendCouncil(p); });
            c.get().setPacketHandled(true);
        }
    }

    public static final class CouncilData {
        public float tension, avgTrust;
        public final float[] zeit = new float[3];
        public final boolean[] active = new boolean[8], promise = new boolean[8];
        public final float[] share = new float[8], trust = new float[8];
        public final int[] seats = new int[8], members = new int[8];
        public final int[][] tally = new int[8][3];
        public final List<Integer> laws = new ArrayList<>();
        public int session = -1, yes, no, und, people, myVote = -1, myFaction = -1;
        public String proposer = "";
        public long msLeft, nextSession, electionLeft;
        public boolean canAct, election;
        /** Протест (1) / митинг (2) фракции. */
        public final int[] event = new int[8];
        public final boolean[] bribed = new boolean[8];
        public final List<String[]> candidates = new ArrayList<>();   // uuid, имя, голоса
        public String myBallot = "";
        public int dilemma = -1;
        public long dilemmaLeft;
        public final String[] leaders = new String[8];
        public boolean iAmLeader, gatesOpen;
        public final List<String[]> passes = new ArrayList<>();   // uuid, имя, осталось мин (−1 навсегда)

        void write(FriendlyByteBuf b) {
            b.writeVarInt(dilemma); b.writeLong(dilemmaLeft);
            for (String l : leaders) b.writeUtf(l == null ? "" : l);
            b.writeBoolean(iAmLeader); b.writeBoolean(gatesOpen);
            b.writeVarInt(passes.size()); for (String[] x : passes) { b.writeUtf(x[0]); b.writeUtf(x[1]); b.writeUtf(x[2]); }
            b.writeFloat(tension); b.writeFloat(avgTrust);
            for (float z : zeit) b.writeFloat(z);
            for (int i = 0; i < 8; i++) {
                b.writeBoolean(active[i]); b.writeBoolean(promise[i]); b.writeBoolean(bribed[i]); b.writeFloat(share[i]); b.writeFloat(trust[i]);
                b.writeVarInt(seats[i]); b.writeVarInt(members[i]); for (int k = 0; k < 3; k++) b.writeVarInt(tally[i][k]);
            }
            b.writeVarInt(laws.size()); for (int l : laws) b.writeVarInt(l);
            b.writeVarInt(session); b.writeVarInt(yes); b.writeVarInt(no); b.writeVarInt(und); b.writeVarInt(people); b.writeVarInt(myVote); b.writeVarInt(myFaction);
            b.writeUtf(proposer); b.writeLong(msLeft); b.writeLong(nextSession); b.writeLong(electionLeft);
            b.writeBoolean(canAct); b.writeBoolean(election);
            for (int i = 0; i < 8; i++) b.writeByte(event[i]);
            b.writeVarInt(candidates.size()); for (String[] c : candidates) { b.writeUtf(c[0]); b.writeUtf(c[1]); b.writeUtf(c[2]); }
            b.writeUtf(myBallot);
        }

        static CouncilData read(FriendlyByteBuf b) {
            CouncilData d = new CouncilData();
            d.dilemma = b.readVarInt(); d.dilemmaLeft = b.readLong();
            for (int i = 0; i < 8; i++) d.leaders[i] = b.readUtf();
            d.iAmLeader = b.readBoolean(); d.gatesOpen = b.readBoolean();
            int np = b.readVarInt(); for (int i = 0; i < np; i++) d.passes.add(new String[]{b.readUtf(), b.readUtf(), b.readUtf()});
            d.tension = b.readFloat(); d.avgTrust = b.readFloat();
            for (int i = 0; i < 3; i++) d.zeit[i] = b.readFloat();
            for (int i = 0; i < 8; i++) {
                d.active[i] = b.readBoolean(); d.promise[i] = b.readBoolean(); d.bribed[i] = b.readBoolean(); d.share[i] = b.readFloat(); d.trust[i] = b.readFloat();
                d.seats[i] = b.readVarInt(); d.members[i] = b.readVarInt(); for (int k = 0; k < 3; k++) d.tally[i][k] = b.readVarInt();
            }
            int n = b.readVarInt(); for (int i = 0; i < n; i++) d.laws.add(b.readVarInt());
            d.session = b.readVarInt(); d.yes = b.readVarInt(); d.no = b.readVarInt(); d.und = b.readVarInt(); d.people = b.readVarInt(); d.myVote = b.readVarInt(); d.myFaction = b.readVarInt();
            d.proposer = b.readUtf(); d.msLeft = b.readLong(); d.nextSession = b.readLong(); d.electionLeft = b.readLong();
            d.canAct = b.readBoolean(); d.election = b.readBoolean();
            for (int i = 0; i < 8; i++) d.event[i] = b.readByte();
            n = b.readVarInt(); for (int i = 0; i < n; i++) d.candidates.add(new String[]{b.readUtf(), b.readUtf(), b.readUtf()});
            d.myBallot = b.readUtf();
            return d;
        }

        void handle(Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.frostcity.client.ClientState.council(this)));
            c.get().setPacketHandled(true);
        }
    }

    public static void sendCouncil(ServerPlayer p) {
        City c = City.get(p.server);
        com.frostcity.city.Society s = c.soc;
        CouncilData d = new CouncilData();
        d.tension = (float) s.tension; d.avgTrust = (float) s.avgTrust();
        for (int i = 0; i < 3; i++) d.zeit[i] = (float) s.zeit[i];
        com.frostcity.city.Society.Tally t = s.session != null ? s.tally(s.effects()) : null;
        for (com.frostcity.city.Faction f : com.frostcity.city.Faction.values()) {
            int i = f.ordinal();
            d.active[i] = s.active.get(f); d.promise[i] = s.promises.containsKey(f); d.bribed[i] = s.bonus.containsKey(f);
            d.share[i] = (float) (double) s.share.get(f); d.trust[i] = (float) (double) s.trust.get(f); d.seats[i] = s.seats(f);
            for (var m : s.member.values()) if (m == f) d.members[i]++;
            if (t != null && t.by.containsKey(f)) d.tally[i] = t.by.get(f);
        }
        for (com.frostcity.city.Law l : s.laws.values()) d.laws.add(l.ordinal());
        long now = System.currentTimeMillis();
        if (s.session != null) {
            d.session = s.session.ordinal(); d.proposer = s.proposer; d.msLeft = Math.max(0, s.sessionEnd - now);
            d.yes = t.yes; d.no = t.no; d.und = t.undecided; d.people = t.people;
            Boolean v = s.votes.get(p.getUUID());
            d.myVote = v == null ? -1 : v ? 1 : 0;
        }
        var mf = s.member.get(p.getUUID());
        d.myFaction = mf == null ? -1 : mf.ordinal();
        d.nextSession = Math.max(0, s.nextSession - now);
        d.canAct = c.canAct(p);
        d.election = s.election;
        d.electionLeft = Math.max(0, s.electionEnd - now);
        java.util.Map<java.util.UUID, Integer> cnt = new java.util.HashMap<>();
        for (var w : s.ballots.values()) cnt.merge(w, 1, Integer::sum);
        for (var e : s.candidates.entrySet()) d.candidates.add(new String[]{e.getKey().toString(), e.getValue(), String.valueOf(cnt.getOrDefault(e.getKey(), 0))});
        var mb = s.ballots.get(p.getUUID());
        d.myBallot = mb == null ? "" : mb.toString();
        d.dilemma = c.story.dilemma;
        d.dilemmaLeft = Math.max(0, c.story.dilemmaEnd - now);
        for (var f : com.frostcity.city.Faction.values()) d.leaders[f.ordinal()] = c.quarters.leader.containsKey(f) ? c.quarters.leaderName(c, f) : "";
        for (var f : com.frostcity.city.Faction.values()) d.event[f.ordinal()] = com.frostcity.people.People.state(f);
        if (mf != null) {
            d.iAmLeader = p.getUUID().equals(c.quarters.leader.get(mf));
            d.gatesOpen = c.quarters.open.getOrDefault(mf, false);
            for (var e : c.quarters.passes.getOrDefault(mf, java.util.Map.of()).entrySet()) {
                long left = e.getValue() == Long.MAX_VALUE ? -1 : (e.getValue() - now) / 60000;
                if (e.getValue() != Long.MAX_VALUE && e.getValue() < now) continue;
                d.passes.add(new String[]{e.getKey().toString(), s.names.getOrDefault(e.getKey(), "?"), String.valueOf(left)});
            }
        }
        CH.send(PacketDistributor.PLAYER.with(() -> p), d);
    }

    public static final int C_PROPOSE = 0, C_VOTE = 1, C_NEGOTIATE = 2, C_JOIN = 3, C_LEAVE = 4, C_RUN = 5, C_ELECT = 6, C_DILEMMA = 7,
            C_PASS = 8, C_UNPASS = 9, C_GATES = 10, C_LEADER = 11;

    public record CouncilAct(int kind, int a, int b, String s) {
        void write(FriendlyByteBuf buf) { buf.writeVarInt(kind); buf.writeVarInt(a); buf.writeVarInt(b); buf.writeUtf(s); }

        static CouncilAct read(FriendlyByteBuf buf) { return new CouncilAct(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readUtf()); }

        void handle(Supplier<NetworkEvent.Context> c) {
            ServerPlayer p = c.get().getSender();
            c.get().enqueueWork(() -> {
                if (p == null) return;
                City city = City.get(p.server);
                if (!city.founded) return;
                var so = city.soc;
                var F = com.frostcity.city.Faction.values();
                var L = com.frostcity.city.Law.values();
                switch (kind) {
                    case C_PROPOSE -> { if (city.canAct(p) && a >= 0 && a < L.length) so.propose(city, p, L[a], null); }
                    case C_VOTE -> so.vote(city, p, a == 1);
                    case C_NEGOTIATE -> { if (city.canAct(p) && a >= 0 && a < F.length) so.negotiate(city, p, F[a], b); }
                    case C_JOIN -> { if (a >= 0 && a < F.length) so.join(city, p, F[a]); }
                    case C_LEAVE -> so.leave(city, p);
                    case C_RUN -> so.run(city, p);
                    case C_ELECT -> { try { so.elect(city, p, java.util.UUID.fromString(s)); } catch (Exception ignored) {} }
                    case C_DILEMMA -> city.story.choose(city, p, a);
                    case C_PASS, C_UNPASS, C_LEADER -> {
                        try {
                            var who = java.util.UUID.fromString(s);
                            ServerPlayer target = p.server.getPlayerList().getPlayer(who);
                            if (kind == C_UNPASS) city.quarters.unpass(city, p, who);
                            else if (target != null && kind == C_PASS) city.quarters.pass(city, p, target, a);
                            else if (target != null) city.quarters.voteLeader(city, p, target);
                        } catch (Exception ignored) {}
                    }
                    case C_GATES -> city.quarters.gates(city, p, a == 1);
                    default -> {}
                }
                city.setDirty();
                sendCouncil(p);
            });
            c.get().setPacketHandled(true);
        }
    }


    // ------------------------------------------------------------------ Пустошь
    public record WastesReq() {
        void write(FriendlyByteBuf b) {}

        static WastesReq read(FriendlyByteBuf b) { return new WastesReq(); }

        void handle(Supplier<NetworkEvent.Context> c) {
            ServerPlayer p = c.get().getSender();
            c.get().enqueueWork(() -> { if (p != null) sendWastes(p); });
            c.get().setPacketHandled(true);
        }
    }

    public static final class SiteInfo {
        public int id, kind, dx, dz, dist, need, route;
        public boolean known, explored, outpost, trip, colony;
        public float tripProgress;
    }

    public static final class WastesData {
        public int teams, free, cx, cz;
        public boolean canAct, skyways;
        public final List<SiteInfo> sites = new ArrayList<>();
        /** Рельеф для карты (пусто, пока не посчитан): RELIEF×RELIEF байт высот на ±RELIEF_R блоков. */
        public byte[] relief = new byte[0];

        void write(FriendlyByteBuf b) {
            b.writeVarInt(cx); b.writeVarInt(cz);
            b.writeVarInt(teams); b.writeVarInt(free); b.writeBoolean(canAct); b.writeBoolean(skyways); b.writeVarInt(sites.size());
            for (SiteInfo s : sites) {
                b.writeVarInt(s.id); b.writeVarInt(s.kind); b.writeVarInt(s.dx); b.writeVarInt(s.dz); b.writeVarInt(s.dist); b.writeVarInt(s.need); b.writeVarInt(s.route);
                b.writeBoolean(s.known); b.writeBoolean(s.explored); b.writeBoolean(s.outpost); b.writeBoolean(s.trip); b.writeFloat(s.tripProgress); b.writeBoolean(s.colony);
            }
            b.writeByteArray(relief);
        }

        static WastesData read(FriendlyByteBuf b) {
            WastesData d = new WastesData();
            d.cx = b.readVarInt(); d.cz = b.readVarInt();
            d.teams = b.readVarInt(); d.free = b.readVarInt(); d.canAct = b.readBoolean(); d.skyways = b.readBoolean();
            int n = b.readVarInt();
            for (int i = 0; i < n; i++) {
                SiteInfo s = new SiteInfo();
                s.id = b.readVarInt(); s.kind = b.readVarInt(); s.dx = b.readVarInt(); s.dz = b.readVarInt(); s.dist = b.readVarInt(); s.need = b.readVarInt(); s.route = b.readVarInt();
                s.known = b.readBoolean(); s.explored = b.readBoolean(); s.outpost = b.readBoolean(); s.trip = b.readBoolean(); s.tripProgress = b.readFloat(); s.colony = b.readBoolean();
                d.sites.add(s);
            }
            d.relief = b.readByteArray(1 << 16);
            return d;
        }

        void handle(Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.frostcity.client.ClientState.wastes(this)));
            c.get().setPacketHandled(true);
        }
    }

    public static void sendWastes(ServerPlayer p) {
        City c = City.get(p.server);
        c.compute();
        WastesData d = new WastesData();
        d.teams = c.teams;
        d.cx = c.center.getX();
        d.cz = c.center.getZ();
        d.free = c.wastes.free(c);
        d.canAct = c.canAct(p);
        d.skyways = c.ideas.containsKey(com.frostcity.city.Idea.SKYWAYS);
        for (var s : c.wastes.sites) {
            SiteInfo i = new SiteInfo();
            i.id = s.id; i.kind = s.kind.ordinal(); i.dx = s.x - c.center.getX(); i.dz = s.z - c.center.getZ(); i.dist = s.dist(c);
            i.need = com.frostcity.city.Wastes.need(c, s); i.route = s.route;
            i.known = s.known; i.explored = s.explored; i.outpost = s.outpost; i.colony = s.colony;
            for (var t : c.wastes.trips) if (t.site == s.id) { i.trip = true; i.tripProgress = (float) t.progress; }
            d.sites.add(i);
        }
        if (c.wastes.reliefReady()) d.relief = c.wastes.relief;
        CH.send(PacketDistributor.PLAYER.with(() -> p), d);
    }

    public static final int W_EXPEDITION = 0, W_OUTPOST = 1, W_SKYWAY = 2, W_COLONY = 3;

    public record WastesAct(int kind, int site) {
        void write(FriendlyByteBuf b) { b.writeVarInt(kind); b.writeVarInt(site); }

        static WastesAct read(FriendlyByteBuf b) { return new WastesAct(b.readVarInt(), b.readVarInt()); }

        void handle(Supplier<NetworkEvent.Context> c) {
            ServerPlayer p = c.get().getSender();
            c.get().enqueueWork(() -> {
                if (p == null) return;
                City city = City.get(p.server);
                if (!city.founded) return;
                if (!city.canAct(p)) { com.frostcity.city.City.say(p, "Экспедиции и аванпосты — приказы распорядителя.", net.minecraft.ChatFormatting.RED); return; }
                var s = city.wastes.site(site);
                city.compute();
                switch (kind) {
                    case W_EXPEDITION -> city.wastes.expedition(city, p, s);
                    case W_OUTPOST -> city.wastes.outpost(city, p, s);
                    case W_SKYWAY -> city.wastes.skyway(city, p, s);
                    case W_COLONY -> city.wastes.colony(city, p, s);
                    default -> {}
                }
                sendWastes(p);
            });
            c.get().setPacketHandled(true);
        }
    }


    // ------------------------------------------------------------------ пролог для новичка (сервер → клиент)
    public static final class Shot {
        public double ax, ay, az, bx, by, bz, lx, ly, lz;
        public int icon;
        public String title = "", text = "";
    }

    public static final class Intro {
        public final List<Shot> shots = new ArrayList<>();
        /** Свои слайды (концовка сезона); пусто — пролог. */
        public final List<String[]> slides = new ArrayList<>();
        public String endTitle = "", endText = "";

        void write(FriendlyByteBuf b) {
            b.writeVarInt(slides.size()); for (String[] s : slides) { b.writeUtf(s[0]); b.writeUtf(s[1], 2000); }
            b.writeUtf(endTitle); b.writeUtf(endText, 4000);
            b.writeVarInt(shots.size());
            for (Shot s : shots) {
                for (double v : new double[]{s.ax, s.ay, s.az, s.bx, s.by, s.bz, s.lx, s.ly, s.lz}) b.writeDouble(v);
                b.writeVarInt(s.icon); b.writeUtf(s.title); b.writeUtf(s.text);
            }
        }

        static Intro read(FriendlyByteBuf b) {
            Intro in = new Intro();
            int ns = b.readVarInt(); for (int i = 0; i < ns; i++) in.slides.add(new String[]{b.readUtf(), b.readUtf(2000)});
            in.endTitle = b.readUtf(); in.endText = b.readUtf(4000);
            int n = b.readVarInt();
            for (int i = 0; i < n; i++) {
                Shot s = new Shot();
                s.ax = b.readDouble(); s.ay = b.readDouble(); s.az = b.readDouble(); s.bx = b.readDouble(); s.by = b.readDouble(); s.bz = b.readDouble();
                s.lx = b.readDouble(); s.ly = b.readDouble(); s.lz = b.readDouble();
                s.icon = b.readVarInt(); s.title = b.readUtf(); s.text = b.readUtf();
                in.shots.add(s);
            }
            return in;
        }

        void handle(Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.frostcity.client.ClientState.intro(this)));
            c.get().setPacketHandled(true);
        }
    }

    public static Shot shotOf(double[] a, double[] b, double[] l, int icon, String title, String text) { return shot(a, b, l, icon, title, text); }

    static Shot shot(double[] a, double[] b, double[] l, int icon, String title, String text) {
        Shot s = new Shot();
        s.ax = a[0]; s.ay = a[1]; s.az = a[2]; s.bx = b[0]; s.by = b[1]; s.bz = b[2]; s.lx = l[0]; s.ly = l[1]; s.lz = l[2];
        s.icon = icon; s.title = title; s.text = text;
        return s;
    }

    /** Показать игроку пролог: заставка, пролёт по городу, «что делать». */
    public static void intro(ServerPlayer p) {
        City c = City.get(p.server);
        if (!c.founded) return;
        Intro in = new Intro();
        double x = c.center.getX() + 0.5, y = c.center.getY(), z = c.center.getZ() + 0.5;
        java.util.function.Function<City.Tile, double[]> tc = t -> new double[]{x + Hex.cx(t.q, t.r), y, z + Hex.cz(t.q, t.r)};
        City.Tile house = null, ice = null, extr = null;
        for (City.Tile t : c.tiles.values()) {
            City.District d = c.districtOf(t);
            if (house == null && t.state == City.TState.BUILT && d != null && d.type == DType.HOUSING) house = t;
            if (extr == null && t.state == City.TState.BUILT && d != null && d.type == DType.EXTRACTION) extr = t;
            if (t.state == City.TState.ICE && (ice == null || (ice.dep == com.frostcity.city.Dep.NONE && t.dep != com.frostcity.city.Dep.NONE && Hex.dist(t.q, t.r) == 2))) ice = t;
        }
        // пролог-кино: живые кадры кратера вместо картинок (значок −1 — «сюжетный» кадр: крупный титр по центру)
        in.shots.add(shot(new double[]{x + 105, y + 66, z - 78}, new double[]{x + 80, y + 56, z - 52}, new double[]{x, y + 30, z}, -1, "Великая Стужа",
                "Тридцать лет назад небо затянуло пеплом, и зима больше не ушла. Мороз держится у −30, бури приносят −60. Старые города вымерли."));
        in.shots.add(shot(new double[]{x + 70, y + 76, z + 40}, new double[]{x + 18, y + 62, z + 72}, new double[]{x, y + 55, z}, -1, "Предел",
                "Те, кто выжил, собрались в кратере вокруг огромного угольного генератора. Так появился Предел — последний город."));
        in.shots.add(shot(new double[]{x + 14, y + 2.2, z + 46}, new double[]{x + 5, y + 2.2, z + 24}, new double[]{x, y + 40, z}, -1, "Ты — житель Предела",
                "Старый распорядитель умер у генератора. Город впервые сам выбирает, кто его поведёт. А метеостанция пишет: давление падает…"));
        in.shots.add(shot(new double[]{x + 62, y + 40, z + 38}, new double[]{x - 44, y + 34, z + 58}, new double[]{x, y + 18, z}, 18, "Генератор",
                "Сердце Предела. Он жжёт уголь и греет весь город. Пока горит генератор — город жив."));
        if (house != null) {
            double[] t = tc.apply(house);
            in.shots.add(shot(new double[]{t[0] - 30, y + 30, t[2] - 22}, new double[]{t[0] + 24, y + 26, t[2] + 20}, new double[]{t[0], y + 8, t[2]}, 19, "Жилые кварталы",
                    "Здесь живут люди. Город — это гексы: каждая клетка — свой квартал, со своей мостовой."));
        }
        if (ice != null) {
            double[] t = tc.apply(ice);
            in.shots.add(shot(new double[]{t[0] + 32, y + 26, t[2] + 30}, new double[]{t[0] - 26, y + 20, t[2] + 30}, new double[]{t[0], y + 2, t[2]}, 25, "Вековой лёд",
                    "Вокруг — лёд. Киркой его не взять: только ледоломом по приказу распорядителя. Под ним — уголь, нефть, руины."));
        }
        if (extr != null) {
            double[] t = tc.apply(extr);
            in.shots.add(shot(new double[]{t[0] + 28, y + 30, t[2] - 26}, new double[]{t[0] - 20, y + 26, t[2] - 30}, new double[]{t[0], y + 8, t[2]}, 21, "Шахты и заводы",
                    "Районы дают топливо, еду, материалы, товары. Им нужны рабочие руки, тепло и материалы на починку."));
        }
        in.shots.add(shot(new double[]{x + 16, y + 7, z + 32}, new double[]{x - 16, y + 7, z + 32}, new double[]{x, y + 5, z + 15}, 2, "Склад — твоя работа",
                "Неси на городской склад уголь, лес, металл, еду. Это общий запас, а тебе платят теплоталонами."));
        double[] look = {x + 300, y + 20, z};
        for (var s : c.wastes.sites) if (s.known) { look = new double[]{s.x, y + 12, s.z}; break; }
        in.shots.add(shot(new double[]{x, y + 58, z}, new double[]{x + 4, y + 66, z + 4}, look, 31, "Пустошь",
                "На горизонте — сигнальные дымы мест Пустоши. Там добыча, но мороз убивает. А скоро придёт Белая мгла…"));
        CH.send(PacketDistributor.PLAYER.with(() -> p), in);
    }

    // ================================================================== планшет
    /** Уведомление в планшет. replay — из истории при входе, без всплывашки. */
    public static final class NoteMsg {
        public final com.frostcity.city.Notes.Note note;
        public final boolean replay;

        public NoteMsg(com.frostcity.city.Notes.Note n, boolean replay) { this.note = n; this.replay = replay; }

        void write(FriendlyByteBuf b) {
            b.writeVarInt(note.cat().ordinal()); b.writeUtf(note.text()); b.writeInt(note.color()); b.writeVarInt(note.week()); b.writeLong(note.time());
            b.writeVarInt(note.actions().size()); for (String a : note.actions()) b.writeUtf(a);
            b.writeBoolean(replay);
        }

        static NoteMsg read(FriendlyByteBuf b) {
            var cat = com.frostcity.city.Notes.Cat.values()[b.readVarInt()];
            String t = b.readUtf(); int col = b.readInt(); int w = b.readVarInt(); long ms = b.readLong();
            int n = b.readVarInt(); List<String> a = new ArrayList<>(); for (int i = 0; i < n; i++) a.add(b.readUtf());
            return new NoteMsg(new com.frostcity.city.Notes.Note(cat, t, col, w, ms, a), b.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.frostcity.client.Tablet.note(this)));
            c.get().setPacketHandled(true);
        }
    }

    public static final class TabReq {
        public TabReq() {}

        void write(FriendlyByteBuf b) {}

        static TabReq read(FriendlyByteBuf b) { return new TabReq(); }

        void handle(Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> {
                ServerPlayer p = c.get().getSender();
                if (p == null) return;
                CH.send(PacketDistributor.PLAYER.with(() -> p), TabData.of(com.frostcity.city.City.get(p.server), p));
            });
            c.get().setPacketHandled(true);
        }
    }

    /** Личная страница планшета. */
    public static final class TabData {
        public int[] stats = new int[com.frostcity.city.City.ST_N];
        public double merit;
        public String faction = "", leader = "", role = "";
        public int passes, online, members;
        public List<String> top = new ArrayList<>();
        /** Задания дня: текст|сделано|нужно|награда|готово. */
        public List<String> daily = new ArrayList<>();
        /** Достижения: название|описание|1/0. */
        public List<String> ach = new ArrayList<>();
        /** Рейтинги: раздел|имя|значение. */
        public List<String> boards = new ArrayList<>();
        /** Летопись: неделя|текст (новые сверху). */
        public List<String> journal = new ArrayList<>();
        /** Игроки онлайн: имя|x|z. */
        public List<String> players = new ArrayList<>();
        /** Гражданская жизнь: «G|строка газеты», «D|фракция|текст|срок|выполнено», «R|фракция|репутация», «J|сек|за что», «C|до недели». */
        public List<String> civic = new ArrayList<>();
        public List<Integer> offerId = new ArrayList<>(), offerPrice = new ArrayList<>();
        public List<String> offerSeller = new ArrayList<>();
        public List<Boolean> offerMine = new ArrayList<>();
        public List<net.minecraft.world.item.ItemStack> offerItem = new ArrayList<>();
        /** Заседание Совета: закон (пусто — нет), сколько осталось, мой голос (-1 нет, 0 против, 1 за). */
        public String law = "";
        public long lawLeft;
        public int myVote = -1;
        public int cityX, cityZ;
        /** Работа и деньги: профессия, банк, квартира, налог, контракты (фракция|текст|нужно|награда|прогресс −1 не взят|взят ли). */
        public int job, bank, flatUntil = -1, tax;
        public List<String> contracts = new ArrayList<>();

        static TabData of(com.frostcity.city.City c, ServerPlayer p) {
            TabData d = new TabData();
            int[] s = c.stats.get(p.getUUID());
            if (s != null) d.stats = s.clone();
            d.merit = c.merit.getOrDefault(p.getUUID(), 0.0);
            var f = c.soc.member.get(p.getUUID());
            if (f != null) {
                d.faction = f.ru;
                d.leader = c.quarters.leaderName(c, f);
                for (var e : c.soc.member.values()) if (e == f) d.members++;
            }
            d.role = c.steward != null && c.steward.equals(p.getUUID()) ? "Распорядитель города" : f != null && p.getUUID().equals(c.quarters.leader.get(f)) ? "Глава квартала" : "Горожанин";
            d.passes = c.quarters.passesOf(p.getUUID());
            d.online = p.server.getPlayerCount();
            // лучшие по заслугам
            var list = new ArrayList<>(c.merit.entrySet());
            list.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
            for (int i = 0; i < Math.min(5, list.size()); i++) {
                var e = list.get(i);
                d.top.add(c.soc.names.getOrDefault(e.getKey(), "?") + "|" + Math.round(e.getValue()));
            }
            var u = p.getUUID();
            var dl = c.life.daily(c, u);
            for (int i = 0; i < 3; i++) {
                var t = com.frostcity.city.Life.TASKS.get(dl.ids[i]);
                d.daily.add(t.text() + "|" + Math.min(t.need(), c.life.progress(c, u, dl, i)) + "|" + t.need() + "|" + t.reward() + "|" + (dl.done[i] ? 1 : 0));
            }
            var have = c.life.ach.getOrDefault(u, java.util.Set.of());
            for (var a : com.frostcity.city.Life.ACH) d.ach.add(a.title() + "|" + a.text() + "|" + (have.contains(a.id()) ? 1 : 0));
            String[][] cats = {{"Сдано на склад", String.valueOf(City.ST_DELIVER)}, {"Кочегары", String.valueOf(City.ST_STOKE)}, {"Разведка и находки", "-1"},
                    {"Помощь горожанам", String.valueOf(City.ST_HELP)}, {"Охота", String.valueOf(City.ST_KILL)}, {"Время в городе, мин", String.valueOf(City.ST_MIN)}};
            for (String[] cat : cats) {
                int k = Integer.parseInt(cat[1]);
                var rows = new ArrayList<>(c.stats.entrySet());
                java.util.function.ToIntFunction<int[]> val = k >= 0 ? a -> a[k] : a -> a[City.ST_SCOUT] * 5 + a[City.ST_FIND];
                rows.sort((a, b) -> Integer.compare(val.applyAsInt(b.getValue()), val.applyAsInt(a.getValue())));
                for (int i = 0; i < Math.min(5, rows.size()); i++) {
                    int v = val.applyAsInt(rows.get(i).getValue());
                    if (v <= 0) break;
                    d.boards.add(cat[0] + "|" + c.soc.names.getOrDefault(rows.get(i).getKey(), "?") + "|" + v);
                }
            }
            var j = c.life.journal;
            for (int i = j.size() - 1; i >= Math.max(0, j.size() - 120); i--) d.journal.add(j.get(i).week() + "|" + j.get(i).text());
            for (ServerPlayer o : p.server.getPlayerList().getPlayers()) d.players.add(o.getGameProfile().getName() + "|" + o.getBlockX() + "|" + o.getBlockZ());
            var cv = c.civ;
            if (!cv.issues.isEmpty()) for (String ln : cv.issues.get(cv.issues.size() - 1)) d.civic.add("G|" + ln);
            for (var dm : cv.demands) d.civic.add("D|" + dm.f.ordinal() + "|" + dm.text + "|" + dm.until + "|" + (cv.met(c, dm) ? 1 : 0));
            for (var fc : com.frostcity.city.Faction.values()) if (c.soc.active.getOrDefault(fc, false)) d.civic.add("R|" + fc.ordinal() + "|" + Math.round(cv.rep(p.getUUID(), fc)));
            long[] jl = cv.jail.get(p.getUUID());
            if (jl != null) d.civic.add("J|" + Math.max(0, (jl[0] - System.currentTimeMillis()) / 1000) + "|" + cv.jailWhy.getOrDefault(p.getUUID(), ""));
            if (cv.captain) d.civic.add("C|" + cv.captainUntil);
            for (var o : c.life.market) {
                d.offerId.add(o.id); d.offerPrice.add(o.price); d.offerSeller.add(o.name); d.offerMine.add(o.seller.equals(u)); d.offerItem.add(o.item);
            }
            if (c.soc.session != null) {
                d.law = c.soc.session.ru;
                d.lawLeft = Math.max(0, c.soc.sessionEnd - System.currentTimeMillis());
                Boolean v = c.soc.votes.get(u);
                d.myVote = v == null ? -1 : v ? 1 : 0;
            }
            d.cityX = c.center.getX(); d.cityZ = c.center.getZ();
            d.job = com.frostcity.city.Economy.job(c, u).ordinal();
            d.bank = c.eco.bank.getOrDefault(u, 0);
            for (var fl : c.eco.apartments) if (fl.owner.equals(u)) d.flatUntil = fl.paidUntil;
            d.tax = c.eco.tax;
            c.eco.checkContracts(p.server, c);
            int[] tk = c.eco.taken.get(u);
            for (int i = 0; i < c.eco.contracts.size(); i++) {
                var k = c.eco.contracts.get(i);
                boolean mine = tk != null && tk[0] == i;
                d.contracts.add(k.f().ordinal() + "|" + k.text() + "|" + k.need() + "|" + k.reward() + "|" + (mine ? c.eco.contractProgress(c, u) : -1) + "|" + (tk != null && tk[0] == -1 ? 1 : 0));
            }
            return d;
        }

        void write(FriendlyByteBuf b) {
            b.writeVarIntArray(stats); b.writeDouble(merit); b.writeUtf(faction); b.writeUtf(leader); b.writeUtf(role);
            b.writeVarInt(passes); b.writeVarInt(online); b.writeVarInt(members);
            b.writeVarInt(top.size()); for (String t : top) b.writeUtf(t);
            for (List<String> l : List.of(daily, ach, boards, journal, players, civic)) { b.writeVarInt(l.size()); for (String t : l) b.writeUtf(t, 1024); }
            b.writeVarInt(offerId.size());
            for (int i = 0; i < offerId.size(); i++) { b.writeVarInt(offerId.get(i)); b.writeVarInt(offerPrice.get(i)); b.writeUtf(offerSeller.get(i)); b.writeBoolean(offerMine.get(i)); b.writeItem(offerItem.get(i)); }
            b.writeUtf(law); b.writeLong(lawLeft); b.writeVarInt(myVote); b.writeInt(cityX); b.writeInt(cityZ);
            b.writeVarInt(job); b.writeVarInt(bank); b.writeInt(flatUntil); b.writeVarInt(tax);
            b.writeVarInt(contracts.size()); for (String t : contracts) b.writeUtf(t);
        }

        static TabData read(FriendlyByteBuf b) {
            TabData d = new TabData();
            d.stats = b.readVarIntArray(); d.merit = b.readDouble(); d.faction = b.readUtf(); d.leader = b.readUtf(); d.role = b.readUtf();
            d.passes = b.readVarInt(); d.online = b.readVarInt(); d.members = b.readVarInt();
            int n = b.readVarInt(); for (int i = 0; i < n; i++) d.top.add(b.readUtf());
            for (List<String> l : List.of(d.daily, d.ach, d.boards, d.journal, d.players, d.civic)) { int k = b.readVarInt(); for (int i = 0; i < k; i++) l.add(b.readUtf(1024)); }
            int m = b.readVarInt();
            for (int i = 0; i < m; i++) { d.offerId.add(b.readVarInt()); d.offerPrice.add(b.readVarInt()); d.offerSeller.add(b.readUtf()); d.offerMine.add(b.readBoolean()); d.offerItem.add(b.readItem()); }
            d.law = b.readUtf(); d.lawLeft = b.readLong(); d.myVote = b.readVarInt(); d.cityX = b.readInt(); d.cityZ = b.readInt();
            d.job = b.readVarInt(); d.bank = b.readVarInt(); d.flatUntil = b.readInt(); d.tax = b.readVarInt();
            int nc = b.readVarInt(); for (int i = 0; i < nc; i++) d.contracts.add(b.readUtf());
            return d;
        }

        void handle(Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.frostcity.client.Tablet.data = this));
            c.get().setPacketHandled(true);
        }
    }

    // ------------------------------------------------------------------ админ-панель сезона
    public static final int AD_OPEN = 0, AD_START = 1, AD_CANCEL = 2, AD_PAUSE = 3, AD_RESUME = 4, AD_END = 5, AD_LOBBY = 6,
            AD_SPEED = 7, AD_NEXTWEEK = 8, AD_CHAPTER = 9, AD_STORM = 10, AD_TEMP = 11, AD_PROTEST = 12, AD_RALLY = 13,
            AD_GATHER = 14, AD_TPALL = 15, AD_INTRO = 16, AD_OPSBYPASS = 17, AD_REFRESH = 18, AD_WEEKLEN = 19, AD_EVENT = 20, AD_EVENT_STOP = 21;

    public record AdminAct(int act, int arg) {
        void write(FriendlyByteBuf b) { b.writeVarInt(act); b.writeVarInt(arg); }

        static AdminAct read(FriendlyByteBuf b) { return new AdminAct(b.readVarInt(), b.readVarInt()); }

        void handle(Supplier<NetworkEvent.Context> c) {
            ServerPlayer p = c.get().getSender();
            c.get().enqueueWork(() -> {
                if (p == null || !p.hasPermissions(2)) return;
                com.frostcity.city.Admin.act(p, act, arg);
                AdminData d = AdminData.of(com.frostcity.city.City.get(p.server), p.server);
                d.open = act == AD_OPEN;
                CH.send(PacketDistributor.PLAYER.with(() -> p), d);
            });
            c.get().setPacketHandled(true);
        }
    }

    public static final class AdminData {
        public boolean open, gather, opsBypass, founded;
        public int state, week, chapter, storm, temp, pop;
        public long countdown, startedAt, weekMs;
        public double speed;
        public String chapterName = "", steward = "", event = "";
        public List<String> players = new ArrayList<>();

        public static AdminData of(com.frostcity.city.City c, net.minecraft.server.MinecraftServer s) {
            AdminData d = new AdminData();
            d.founded = c.founded;
            d.state = c.season.state; d.countdown = c.season.countdownLeft(); d.startedAt = c.season.startedAt; d.gather = c.season.gather;
            d.opsBypass = com.frostcity.city.Quarters.OPS_BYPASS;
            d.week = c.week; d.chapter = c.story.chapter; d.storm = c.story.stormLevel; d.temp = (int) Math.round(c.temperature()); d.pop = (int) c.pop;
            d.weekMs = c.weekMs; d.speed = c.speed;
            String[] ch = com.frostcity.city.Story.CHAPTERS[Math.min(c.story.chapter, com.frostcity.city.Story.CHAPTERS.length - 1)];
            d.chapterName = ch[0] + ": " + ch[1];
            d.steward = c.stewardName == null ? "" : c.stewardName;
            d.event = c.happen.kind == com.frostcity.city.Happen.Kind.NONE ? "" : c.happen.kind.ru;
            for (ServerPlayer pl : s.getPlayerList().getPlayers()) {
                var f = c.soc.member.get(pl.getUUID());
                String role = c.steward != null && c.steward.equals(pl.getUUID()) ? "распорядитель" : pl.hasPermissions(2) ? "админ" : "";
                d.players.add(pl.getGameProfile().getName() + "|" + (f == null ? "" : f.ru) + "|" + role + "|" + (pl.getPersistentData().getLong("frostcity_season") == c.season.id && c.season.id != 0 ? 1 : 0));
            }
            return d;
        }

        void write(FriendlyByteBuf b) {
            b.writeBoolean(open); b.writeBoolean(gather); b.writeBoolean(opsBypass); b.writeBoolean(founded);
            b.writeVarInt(state); b.writeVarInt(week); b.writeVarInt(chapter); b.writeVarInt(storm); b.writeVarInt(temp); b.writeVarInt(pop);
            b.writeLong(countdown); b.writeLong(startedAt); b.writeLong(weekMs); b.writeDouble(speed);
            b.writeUtf(chapterName); b.writeUtf(steward); b.writeUtf(event);
            b.writeVarInt(players.size()); for (String s : players) b.writeUtf(s);
        }

        static AdminData read(FriendlyByteBuf b) {
            AdminData d = new AdminData();
            d.open = b.readBoolean(); d.gather = b.readBoolean(); d.opsBypass = b.readBoolean(); d.founded = b.readBoolean();
            d.state = b.readVarInt(); d.week = b.readVarInt(); d.chapter = b.readVarInt(); d.storm = b.readVarInt(); d.temp = b.readVarInt(); d.pop = b.readVarInt();
            d.countdown = b.readLong(); d.startedAt = b.readLong(); d.weekMs = b.readLong(); d.speed = b.readDouble();
            d.chapterName = b.readUtf(); d.steward = b.readUtf(); d.event = b.readUtf();
            int n = b.readVarInt(); for (int i = 0; i < n; i++) d.players.add(b.readUtf());
            return d;
        }

        void handle(Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.frostcity.client.AdminScreen.data(this)));
            c.get().setPacketHandled(true);
        }
    }

    // ------------------------------------------------------------------ панель генератора
    public static final int G_OPEN = 0, G_POWER = 1, G_CORE = 2, G_BOILER = 3, G_HORN = 4, G_REFRESH = 5, G_AUTOMATON = 6;

    public static void genOpen(ServerPlayer p) {
        GenData d = GenData.of(com.frostcity.city.City.get(p.server), p);
        d.open = true;
        CH.send(PacketDistributor.PLAYER.with(() -> p), d);
    }

    public record GenAct(int act, int arg) {
        void write(FriendlyByteBuf b) { b.writeVarInt(act); b.writeVarInt(arg); }

        static GenAct read(FriendlyByteBuf b) { return new GenAct(b.readVarInt(), b.readVarInt()); }

        void handle(Supplier<NetworkEvent.Context> c) {
            ServerPlayer p = c.get().getSender();
            c.get().enqueueWork(() -> {
                if (p == null) return;
                var city = com.frostcity.city.City.get(p.server);
                String err = null;
                boolean can = city.canAct(p);
                switch (act) {
                    case G_POWER -> { if (can) city.power(p, arg); else err = "Режим генератора меняет только распорядитель."; }
                    case G_CORE -> err = can ? city.gen.installCore(city) : "Ядра ставит только распорядитель.";
                    case G_BOILER -> err = can ? city.gen.buildBoiler(city) : "Котёл строит только распорядитель.";
                    case G_HORN -> err = city.gen.hornBy(p.serverLevel(), city, p);
                    case G_AUTOMATON -> err = can ? city.gen.automaton(city) : "Автоматонов строит распорядитель.";
                    default -> {}
                }
                if (err != null) p.displayClientMessage(net.minecraft.network.chat.Component.literal(err).withStyle(net.minecraft.ChatFormatting.RED), true);
                GenData d = GenData.of(city, p);
                d.open = act == G_OPEN;
                CH.send(PacketDistributor.PLAYER.with(() -> p), d);
            });
            c.get().setPacketHandled(true);
        }
    }

    public static final class GenData {
        public boolean open, canAct, broken, boiler, boilerOn;
        public int power, level, cores, valves, fixed, automatons;
        public float strain;
        public double heat, demand, fuel, burn, mats, coreStock, myStoked;
        public long hornLeft;
        public List<String> top = new ArrayList<>();

        static GenData of(com.frostcity.city.City c, ServerPlayer p) {
            GenData d = new GenData();
            var g = c.gen;
            d.canAct = c.canAct(p); d.broken = g.broken; d.boiler = g.boiler; d.boilerOn = g.boilerOn;
            d.power = c.genPower; d.level = c.genLevel; d.cores = g.cores; d.valves = g.valves.size(); d.fixed = g.fixed.size(); d.automatons = c.automatons;
            d.strain = (float) g.strain; d.heat = c.heatSupply; d.demand = c.heatDemand;
            d.fuel = c.stock[Res.FUEL.ordinal()]; d.burn = c.fuelBurn; d.mats = c.stock[Res.MATERIALS.ordinal()]; d.coreStock = c.stock[Res.CORES.ordinal()];
            d.myStoked = g.stoked.getOrDefault(p.getUUID(), 0.0);
            d.hornLeft = Math.max(0, com.frostcity.city.Generator.HORN_COOLDOWN - (System.currentTimeMillis() - g.lastHorn));
            var list = new ArrayList<>(g.stoked.entrySet());
            list.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
            for (int i = 0; i < Math.min(5, list.size()); i++) d.top.add(c.soc.names.getOrDefault(list.get(i).getKey(), "?") + "|" + Math.round(list.get(i).getValue()));
            return d;
        }

        void write(FriendlyByteBuf b) {
            b.writeBoolean(open); b.writeBoolean(canAct); b.writeBoolean(broken); b.writeBoolean(boiler); b.writeBoolean(boilerOn);
            b.writeVarInt(power); b.writeVarInt(level); b.writeVarInt(cores); b.writeVarInt(valves); b.writeVarInt(fixed); b.writeVarInt(automatons);
            b.writeFloat(strain); b.writeDouble(heat); b.writeDouble(demand); b.writeDouble(fuel); b.writeDouble(burn); b.writeDouble(mats); b.writeDouble(coreStock); b.writeDouble(myStoked);
            b.writeLong(hornLeft);
            b.writeVarInt(top.size()); for (String s : top) b.writeUtf(s);
        }

        static GenData read(FriendlyByteBuf b) {
            GenData d = new GenData();
            d.open = b.readBoolean(); d.canAct = b.readBoolean(); d.broken = b.readBoolean(); d.boiler = b.readBoolean(); d.boilerOn = b.readBoolean();
            d.power = b.readVarInt(); d.level = b.readVarInt(); d.cores = b.readVarInt(); d.valves = b.readVarInt(); d.fixed = b.readVarInt(); d.automatons = b.readVarInt();
            d.strain = b.readFloat(); d.heat = b.readDouble(); d.demand = b.readDouble(); d.fuel = b.readDouble(); d.burn = b.readDouble(); d.mats = b.readDouble(); d.coreStock = b.readDouble(); d.myStoked = b.readDouble();
            d.hornLeft = b.readLong();
            int n = b.readVarInt(); for (int i = 0; i < n; i++) d.top.add(b.readUtf());
            return d;
        }

        void handle(Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.frostcity.client.GeneratorScreen.data(this)));
            c.get().setPacketHandled(true);
        }
    }

    // ------------------------------------------------------------------ тросы канатной дороги (сервер → все)
    public static final class Ropes {
        public final List<long[]> list = new ArrayList<>();

        public Ropes(List<long[]> l) { list.addAll(l); }

        void write(FriendlyByteBuf b) { b.writeVarInt(list.size()); for (long[] r : list) { b.writeLong(r[0]); b.writeLong(r[1]); } }

        static Ropes read(FriendlyByteBuf b) {
            int n = b.readVarInt();
            List<long[]> l = new ArrayList<>();
            for (int i = 0; i < n; i++) l.add(new long[]{b.readLong(), b.readLong()});
            return new Ropes(l);
        }

        void handle(Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.frostcity.client.WildFx.ropes(list)));
            c.get().setPacketHandled(true);
        }
    }

    /** Трубы города для дыма издалека. */
    public static final class Smoke {
        public final List<long[]> list = new ArrayList<>();

        public Smoke(List<long[]> l) { list.addAll(l); }

        void write(FriendlyByteBuf b) { b.writeVarInt(list.size()); for (long[] r : list) { b.writeVarInt((int) r[0]); b.writeVarInt((int) r[1]); b.writeVarInt((int) r[2]); b.writeBoolean(r[3] != 0); } }

        static Smoke read(FriendlyByteBuf b) {
            int n = Math.min(b.readVarInt(), 20000);
            List<long[]> l = new ArrayList<>();
            for (int i = 0; i < n; i++) l.add(new long[]{b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readBoolean() ? 1 : 0});
            return new Smoke(l);
        }

        void handle(Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.frostcity.client.CitySmoke.set(list)));
            c.get().setPacketHandled(true);
        }
    }

    /** Разослать трубы всем (после основания и каждой новой постройки). */
    public static void sendSmoke(net.minecraft.server.level.ServerLevel l, com.frostcity.city.City c, ServerPlayer only) {
        Smoke m = new Smoke(com.frostcity.city.Builder.stacks(l, c));
        if (only != null) CH.send(PacketDistributor.PLAYER.with(() -> only), m);
        else CH.send(PacketDistributor.ALL.noArg(), m);
    }

    public static void init() {
        int i = 0;
        CH.registerMessage(i++, Hud.class, Hud::write, Hud::read, Hud::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CH.registerMessage(i++, MapReq.class, MapReq::write, MapReq::read, MapReq::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CH.registerMessage(i++, MapData.class, MapData::write, MapData::read, MapData::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CH.registerMessage(i++, MapAct.class, MapAct::write, MapAct::read, MapAct::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CH.registerMessage(i++, CouncilReq.class, CouncilReq::write, CouncilReq::read, CouncilReq::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CH.registerMessage(i++, CouncilData.class, CouncilData::write, CouncilData::read, CouncilData::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CH.registerMessage(i++, CouncilAct.class, CouncilAct::write, CouncilAct::read, CouncilAct::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CH.registerMessage(i++, WastesReq.class, WastesReq::write, WastesReq::read, WastesReq::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CH.registerMessage(i++, WastesData.class, WastesData::write, WastesData::read, WastesData::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CH.registerMessage(i++, WastesAct.class, WastesAct::write, WastesAct::read, WastesAct::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CH.registerMessage(i++, Intro.class, Intro::write, Intro::read, Intro::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CH.registerMessage(i++, NoteMsg.class, NoteMsg::write, NoteMsg::read, NoteMsg::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CH.registerMessage(i++, TabReq.class, TabReq::write, TabReq::read, TabReq::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CH.registerMessage(i++, TabData.class, TabData::write, TabData::read, TabData::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CH.registerMessage(i++, AdminAct.class, AdminAct::write, AdminAct::read, AdminAct::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CH.registerMessage(i++, GenAct.class, GenAct::write, GenAct::read, GenAct::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CH.registerMessage(i++, GenData.class, GenData::write, GenData::read, GenData::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CH.registerMessage(i++, Ropes.class, Ropes::write, Ropes::read, Ropes::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CH.registerMessage(i++, AdminData.class, AdminData::write, AdminData::read, AdminData::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CH.registerMessage(i++, Smoke.class, Smoke::write, Smoke::read, Smoke::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    static { Hex.CELL.size(); }
}
