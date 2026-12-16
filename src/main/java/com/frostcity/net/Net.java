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

        public static Hud of(City c, float feel, float body) {
            Hud h = new Hud();
            h.founded = c.founded;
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
        public int q, r, state, dep, district, dtype, mode, hub = -1;
        public float progress, depLeft;
        public String dname = "";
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
                b.writeByte(t.dtype); b.writeByte(t.mode); b.writeFloat(t.progress); b.writeFloat(t.depLeft); b.writeUtf(t.dname); b.writeByte(t.hub);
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
                t.dtype = b.readByte(); t.mode = b.readByte(); t.progress = b.readFloat(); t.depLeft = b.readFloat(); t.dname = b.readUtf(); t.hub = b.readByte();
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
            m.tiles.add(i);
        }
        CH.send(PacketDistributor.PLAYER.with(() -> p), m);
    }

    // ------------------------------------------------------------------ приказ с карты (клиент → сервер)
    public static final int A_BREAK = 1, A_BUILD = 2, A_DEMOLISH = 3, A_MODE = 4, A_POWER = 5, A_HUB = 6, A_RESEARCH = 7;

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
                    p.sendSystemMessage(net.minecraft.network.chat.Component.literal("Приказы отдаёт только распорядитель города.").withStyle(net.minecraft.ChatFormatting.RED));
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
        public final boolean[] bribed = new boolean[8];
        public final List<String[]> candidates = new ArrayList<>();   // uuid, имя, голоса
        public String myBallot = "";

        void write(FriendlyByteBuf b) {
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
            b.writeVarInt(candidates.size()); for (String[] c : candidates) { b.writeUtf(c[0]); b.writeUtf(c[1]); b.writeUtf(c[2]); }
            b.writeUtf(myBallot);
        }

        static CouncilData read(FriendlyByteBuf b) {
            CouncilData d = new CouncilData();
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
        CH.send(PacketDistributor.PLAYER.with(() -> p), d);
    }

    public static final int C_PROPOSE = 0, C_VOTE = 1, C_NEGOTIATE = 2, C_JOIN = 3, C_LEAVE = 4, C_RUN = 5, C_ELECT = 6;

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
                    default -> {}
                }
                city.setDirty();
                sendCouncil(p);
            });
            c.get().setPacketHandled(true);
        }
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
    }

    static { Hex.CELL.size(); }
}
