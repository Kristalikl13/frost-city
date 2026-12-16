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
        public int q, r, state, dep, district, dtype, mode;
        public float progress, depLeft;
        public String dname = "";
    }

    public static final class MapData {
        public int radius;
        public boolean canAct;
        public final List<TileInfo> tiles = new ArrayList<>();

        void write(FriendlyByteBuf b) {
            b.writeVarInt(radius); b.writeBoolean(canAct); b.writeVarInt(tiles.size());
            for (TileInfo t : tiles) {
                b.writeVarInt(t.q); b.writeVarInt(t.r); b.writeByte(t.state); b.writeByte(t.dep); b.writeVarInt(t.district);
                b.writeByte(t.dtype); b.writeByte(t.mode); b.writeFloat(t.progress); b.writeFloat(t.depLeft); b.writeUtf(t.dname);
            }
        }

        static MapData read(FriendlyByteBuf b) {
            MapData m = new MapData();
            m.radius = b.readVarInt(); m.canAct = b.readBoolean();
            int n = b.readVarInt();
            for (int i = 0; i < n; i++) {
                TileInfo t = new TileInfo();
                t.q = b.readVarInt(); t.r = b.readVarInt(); t.state = b.readByte(); t.dep = b.readByte(); t.district = b.readVarInt();
                t.dtype = b.readByte(); t.mode = b.readByte(); t.progress = b.readFloat(); t.depLeft = b.readFloat(); t.dname = b.readUtf();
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
            m.tiles.add(i);
        }
        CH.send(PacketDistributor.PLAYER.with(() -> p), m);
    }

    // ------------------------------------------------------------------ приказ с карты (клиент → сервер)
    public static final int A_BREAK = 1, A_BUILD = 2, A_DEMOLISH = 3, A_MODE = 4, A_POWER = 5;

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
                    default -> {}
                }
                sendMap(p);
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
    }

    static { Hex.CELL.size(); }
}
