package com.frostcity.people;

import com.frostcity.FrostCity;
import com.frostcity.city.City;
import com.frostcity.city.DType;
import com.frostcity.city.Faction;
import com.frostcity.city.Hex;
import com.frostcity.city.Notes;
import com.frostcity.city.Res;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumMap;
import java.util.UUID;
import java.util.List;
import java.util.Map;

/**
 * Живой город: горожане на улицах (сколько — по населению, ночью и в бурю меньше), протесты недовольных фракций
 * и митинги довольных на площади у генератора. Протест бьёт по напряжению и рабочим рукам; распорядитель может
 * выслушать (теплоталоны) или разогнать (доверие падает).
 */
public final class People {
    private People() {}

    static final RandomSource R = RandomSource.create();
    public static final int SKINS = 12;

    /** Протест (1) или митинг (2) фракции и когда начался (мс). */
    public static final Map<Faction, int[]> EVENT = new EnumMap<>(Faction.class);
    static final Map<Faction, Long> STARTED = new EnumMap<>(Faction.class), COOLDOWN = new EnumMap<>(Faction.class);

    public static int state(Faction f) { int[] e = EVENT.get(f); return e == null ? 0 : e[0]; }

    public static int protests() { int n = 0; for (int[] e : EVENT.values()) if (e[0] == 1) n++; return n; }

    public static int rallies() { int n = 0; for (int[] e : EVENT.values()) if (e[0] == 2) n++; return n; }

    // ================================================================== раз в 2 секунды
    public static void tick(ServerLevel l, City c) {
        if (!c.founded) return;
        events(l, c);
        c.soc.protestTension = protests() * 6 - rallies() * 3;
        var type = com.frostcity.Reg.CITIZEN.get();
        List<Citizen> all = l.getEntities(type, new AABB(c.center).inflate(400, 128, 400), e -> true);
        int storm = c.story.stormLevel;
        long tod = l.getDayTime() % 24000;
        boolean night = tod > 13000 && tod < 23000;
        double cityR = cityRadius(c);
        com.frostcity.city.Law.Effects le = c.soc.effects();
        boolean curfew = le.curfew && night;
        // лишних — убрать: далеко от игроков, буря, ночь, комендантский час
        for (Citizen e : all) {
            if (e.role() == Citizen.MOURNER && e.gather == null) { e.discard(); continue; }
            if ((e.role() == Citizen.HUDDLE || e.role() == Citizen.MOURNER) && l.getNearestPlayer(e, 90) == null) { e.discard(); continue; }
            if (e.role() == Citizen.GUARD) { if (l.getNearestPlayer(e, 90) == null || (e.until > 0 && System.currentTimeMillis() > e.until)) e.discard(); continue; }
            if (e.role() != Citizen.WALKER && e.role() != Citizen.SICK && e.role() != Citizen.WORKER) continue;
            boolean far = l.getNearestPlayer(e, 80) == null;
            if (far || (storm >= 3) || (storm == 2 && R.nextFloat() < 0.05F) || (curfew && e.role() == Citizen.WALKER && R.nextFloat() < 0.08F)) e.discard();
        }
        // протестующие и митингующие
        for (Faction f : Faction.values()) crowd(l, c, all, f);
        // жизнь улиц: смены, очередь за пайком, костры, карманники, жители с поручениями
        if (c.season.live() || c.season.state == com.frostcity.city.Season.LOBBY) {
            shifts(l, c, all, tod);
            queue(l, c, all, tod);
            huddles(l, c, all, night || storm >= 1);
            thieves(l, c, all);
            guards(l, c, all);
            builders(l, c, all);
            Named.tick(l, c, all);
        }
        // новые прохожие возле игроков в городе
        int base = (int) Math.max(3, Math.min(16, c.pop / 350));
        double k = (curfew ? 0 : night ? 0.4 : 1) * (storm == 0 ? 1 : storm == 1 ? 0.6 : storm == 2 ? 0.25 : 0);
        int want = (int) Math.round(base * k);
        for (ServerPlayer p : l.players()) {
            if (p.distanceToSqr(c.center.getX(), p.getY(), c.center.getZ()) > (cityR + 20) * (cityR + 20)) continue;
            long near = all.stream().filter(e -> e.role() == Citizen.WALKER && e.distanceToSqr(p) < 48 * 48 && !e.isRemoved()).count();
            for (int i = 0; i < Math.min(2, want - near); i++) spawnWalker(l, c, p);
        }
    }

    public static double cityRadius(City c) {
        double r = 30;
        for (City.Tile t : c.tiles.values())
            if (t.state == City.TState.BUILT) r = Math.max(r, Math.hypot(Hex.cx(t.q, t.r), Hex.cz(t.q, t.r)) + 18);
        return r;
    }

    /** Точка на улице или площади застроенного города рядом с игроком. */
    public static BlockPos street(ServerLevel l, City c, Vec3 near, double rMin, double rMax) {
        for (int tries = 0; tries < 24; tries++) {
            double a = R.nextDouble() * Math.PI * 2, d = rMin + R.nextDouble() * (rMax - rMin);
            int x = (int) Math.floor(near.x + Math.cos(a) * d), z = (int) Math.floor(near.z + Math.sin(a) * d);
            int ox = x - c.center.getX(), oz = z - c.center.getZ();
            City.Tile t = c.tiles.get(Hex.at(ox, oz));
            if (t == null || t.state != City.TState.BUILT) continue;
            int lx = ox - Hex.cx(t.q, t.r), lz = oz - Hex.cz(t.q, t.r);
            boolean central = t.q == 0 && t.r == 0;
            if (!central && Hex.edge(lx, lz) > 2.6) continue;      // только улицы между районами
            if (!l.hasChunk(x >> 4, z >> 4)) continue;
            int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos p = new BlockPos(x, y, z);
            if (!l.getBlockState(p.below()).isFaceSturdy(l, p.below(), net.minecraft.core.Direction.UP) && !l.getBlockState(p).is(net.minecraft.world.level.block.Blocks.SNOW)) continue;
            if (!l.getBlockState(p.above()).isAir()) continue;
            if (Math.abs(y - c.center.getY()) > 12) continue;
            return p;
        }
        return null;
    }

    static void spawnWalker(ServerLevel l, City c, ServerPlayer p) {
        BlockPos at = street(l, c, p.position(), 14, 40);
        if (at == null) return;
        Citizen e = com.frostcity.Reg.CITIZEN.get().create(l);
        if (e == null) return;
        e.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, R.nextFloat() * 360, 0);
        double sick = Math.min(0.4, c.trouble[3] / 150);
        e.setup(R.nextInt(SKINS), R.nextDouble() < sick ? Citizen.SICK : Citizen.WALKER, -1);
        float a = R.nextFloat();
        e.setAge(a < 0.14F ? Citizen.CHILD : a < 0.26F ? Citizen.ELDER : Citizen.ADULT);
        e.restrictTo(at, 28);
        l.addFreshEntity(e);
    }

    // ================================================================== смены (утро — на работу, вечер — домой)
    static final DType[] WORK = {DType.FOOD, DType.EXTRACTION, DType.INDUSTRIAL, DType.LOGISTICS};

    static void shifts(ServerLevel l, City c, List<Citizen> all, long tod) {
        boolean morning = tod >= 23300 || tod < 1300, evening = tod >= 11400 && tod < 13200;
        if (!morning && !evening) return;
        List<City.Tile> to = new java.util.ArrayList<>();
        for (City.Tile t : c.tiles.values()) {
            City.District d = c.districtOf(t);
            if (t.state != City.TState.BUILT || d == null || t.hub != null) continue;
            boolean work = java.util.Arrays.asList(WORK).contains(d.type);
            if (morning ? work : d.type == DType.HOUSING) to.add(t);
        }
        if (to.isEmpty()) return;
        for (ServerPlayer p : l.players()) {
            if (p.distanceToSqr(c.center.getX(), p.getY(), c.center.getZ()) > Math.pow(cityRadius(c) + 20, 2)) continue;
            long near = all.stream().filter(e -> e.role() == Citizen.WORKER && e.distanceToSqr(p) < 56 * 56 && !e.isRemoved()).count();
            for (int i = 0; i < Math.min(3, 10 - near); i++) {
                BlockPos at = street(l, c, p.position(), 10, 36);
                if (at == null) continue;
                City.Tile t = to.get(R.nextInt(to.size()));
                Vec3 tc = new Vec3(c.center.getX() + Hex.cx(t.q, t.r) + 0.5, at.getY(), c.center.getZ() + Hex.cz(t.q, t.r) + 0.5);
                if (tc.distanceTo(Vec3.atCenterOf(at)) > 90) continue;
                BlockPos goal = street(l, c, tc, 4, 16);
                if (goal == null) continue;
                Citizen e = com.frostcity.Reg.CITIZEN.get().create(l);
                if (e == null) return;
                e.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, R.nextFloat() * 360, 0);
                e.setup(R.nextInt(SKINS), Citizen.WORKER, -1);
                e.setAge(R.nextFloat() < 0.15F ? Citizen.ELDER : Citizen.ADULT);
                e.gather = Vec3.atBottomCenterOf(goal);
                ItemStack tool = new ItemStack(switch (R.nextInt(5)) { case 0 -> Items.IRON_PICKAXE; case 1 -> Items.IRON_SHOVEL; case 2 -> Items.IRON_AXE; case 3 -> Items.BUCKET; default -> Items.LANTERN; });
                e.setItemSlot(EquipmentSlot.MAINHAND, tool);
                e.setDropChance(EquipmentSlot.MAINHAND, 0);
                l.addFreshEntity(e);
            }
        }
    }

    // ================================================================== очередь за пайком у площади
    static long queueTick;

    public static final double QUEUE_A = 3.55, QUEUE_R = 14;

    static void queue(ServerLevel l, City c, List<Citizen> all, long tod) {
        boolean meal = (tod >= 4500 && tod < 7000) || (tod >= 10500 && tod < 12500) || c.trouble[1] > 30;
        double a = QUEUE_A;
        Vec3 head = new Vec3(c.center.getX() + 0.5 + Math.cos(a) * QUEUE_R, 0, c.center.getZ() + 0.5 + Math.sin(a) * QUEUE_R);
        boolean near = l.getNearestPlayer(head.x, c.center.getY(), head.z, 72, false) != null;
        List<Citizen> q = new java.util.ArrayList<>(all.stream().filter(e -> e.role() == Citizen.QUEUE && !e.isRemoved()).toList());
        if (!meal || !near) { for (Citizen e : q) e.discard(); return; }
        q.sort(java.util.Comparator.comparingInt(e -> e.named));
        Vec3 dir = new Vec3(Math.cos(a), 0, Math.sin(a));
        // очередь тянется по кругу площади (между рампами), раздатчик стоит ближе к генератору
        java.util.function.IntFunction<Vec3> slot = i -> {
            double ang = a + (i + 1) * 0.07, rr = QUEUE_R + Math.sin(i * 0.9) * 0.3;
            Vec3 p = i < 0 ? head.subtract(dir.scale(1.5)) : new Vec3(c.center.getX() + 0.5 + Math.cos(ang) * rr, 0, c.center.getZ() + 0.5 + Math.sin(ang) * rr);
            BlockPos b = BlockPos.containing(p.x, 0, p.z);
            return new Vec3(p.x, l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, b.getX(), b.getZ()), p.z);
        };
        // раздатчик
        if (q.stream().noneMatch(e -> e.named < 0)) {
            Citizen g = spawnAt(l, slot.apply(-1), 11, Citizen.QUEUE);
            if (g != null) {
                g.named = -1;
                g.look = head.add(dir.scale(4));
                g.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BREAD));
                g.setCustomName(Component.literal("Раздача пайков").withStyle(ChatFormatting.GOLD));
                g.setCustomNameVisible(true);
            }
        }
        List<Citizen> line = q.stream().filter(e -> e.named >= 0).toList();
        int want = (int) Math.min(14, 5 + c.trouble[1] / 8);
        // каждые ~12 с первый получает паёк и уходит, остальные шагают вперёд
        if (++queueTick % 6 == 0 && !line.isEmpty()) {
            Citizen first = line.get(0);
            first.setup(first.skin(), Citizen.WALKER, -1);
            first.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BREAD));
            first.gather = null;
            for (int i = 1; i < line.size(); i++) { Citizen e = line.get(i); e.named = i - 1; e.gather = slot.apply(i - 1); e.look = i == 1 ? head.subtract(dir.scale(1.5)) : slot.apply(i - 2); }
            line = line.subList(1, line.size());
        }
        for (int i = line.size(); i < Math.min(want, line.size() + 2); i++) {
            Vec3 s = slot.apply(i);
            Citizen e = spawnAt(l, s.add(dir.scale(5)), R.nextInt(SKINS), Citizen.QUEUE);
            if (e == null) break;
            e.named = i;
            e.gather = s;
            e.look = i == 0 ? head.subtract(dir.scale(1.5)) : slot.apply(i - 1);
            float ag = R.nextFloat();
            e.setAge(ag < 0.2F ? Citizen.CHILD : ag < 0.4F ? Citizen.ELDER : Citizen.ADULT);
        }
    }

    static Citizen spawnAt(ServerLevel l, Vec3 at, int skin, int role) {
        Citizen e = com.frostcity.Reg.CITIZEN.get().create(l);
        if (e == null) return null;
        BlockPos b = BlockPos.containing(at.x, 0, at.z);
        if (!l.hasChunk(b.getX() >> 4, b.getZ() >> 4)) return null;
        int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, b.getX(), b.getZ());
        e.moveTo(at.x, y, at.z, R.nextFloat() * 360, 0);
        e.setup(skin, role, -1);
        e.gather = new Vec3(at.x, y, at.z);
        l.addFreshEntity(e);
        return e;
    }

    // ================================================================== греются у огня (ночью и в бурю)
    public static final Map<UUID, Long> SCANNED = new java.util.HashMap<>();
    static final java.util.Set<Long> FIRES = new java.util.HashSet<>();

    static void huddles(ServerLevel l, City c, List<Citizen> all, boolean cold) {
        List<Citizen> h = all.stream().filter(e -> e.role() == Citizen.HUDDLE && !e.isRemoved()).toList();
        if (!cold) { for (Citizen e : h) { e.setup(e.skin(), Citizen.WALKER, -1); e.gather = null; } return; }
        long now = System.currentTimeMillis();
        for (ServerPlayer p : l.players()) {
            if (p.distanceToSqr(c.center.getX(), p.getY(), c.center.getZ()) > Math.pow(cityRadius(c) + 20, 2)) continue;
            if (now - SCANNED.getOrDefault(p.getUUID(), 0L) < 20_000) continue;
            SCANNED.put(p.getUUID(), now);
            BlockPos o = p.blockPosition();
            for (BlockPos b : BlockPos.betweenClosed(o.offset(-18, -4, -18), o.offset(18, 4, 18))) {
                var s = l.getBlockState(b);
                if (s.is(net.minecraft.world.level.block.Blocks.CAMPFIRE) && s.getValue(net.minecraft.world.level.block.CampfireBlock.LIT)) FIRES.add(b.asLong());
            }
        }
        int made = 0;
        for (long k : FIRES) {
            BlockPos f = BlockPos.of(k);
            if (l.getNearestPlayer(f.getX(), f.getY(), f.getZ(), 40, false) == null) continue;
            Vec3 fc = Vec3.atBottomCenterOf(f);
            long around = h.stream().filter(e -> e.look != null && e.look.distanceToSqr(fc) < 1).count();
            if (around >= 3 || made >= 2) continue;
            int n = 3 + R.nextInt(3);
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n + R.nextDouble() * 0.4;
                double r = 1.7 + R.nextDouble() * 0.5;
                Citizen e = spawnAt(l, fc.add(Math.cos(a) * r, 0, Math.sin(a) * r), R.nextInt(SKINS), Citizen.HUDDLE);
                if (e == null) continue;
                e.look = fc;
                float ag = R.nextFloat();
                e.setAge(ag < 0.2F ? Citizen.CHILD : ag < 0.35F ? Citizen.ELDER : Citizen.ADULT);
            }
            made++;
        }
        if (FIRES.size() > 400) FIRES.clear();
    }

    // ================================================================== карманники
    static void thieves(ServerLevel l, City c, List<Citizen> all) {
        double crime = c.trouble[4];
        if (crime < 30 || !c.season.live()) return;
        for (ServerPlayer p : l.players()) {
            if (p.isCreative() || p.isSpectator()) continue;
            if (p.distanceToSqr(c.center.getX(), p.getY(), c.center.getZ()) > Math.pow(cityRadius(c), 2)) continue;
            if (all.stream().anyMatch(e -> e.role() == Citizen.THIEF && p.getUUID().equals(e.victim))) continue;
            if (R.nextDouble() > crime / 2500) continue;
            if (p.getInventory().countItem(com.frostcity.Reg.HEATSTAMP.get()) == 0) continue;
            Vec3 back = p.position().subtract(p.getLookAngle().multiply(1, 0, 1).normalize().scale(10));
            BlockPos at = street(l, c, back, 0, 6);
            if (at == null) continue;
            Citizen e = spawnAt(l, Vec3.atBottomCenterOf(at), R.nextInt(SKINS), Citizen.THIEF);
            if (e == null) continue;
            e.victim = p.getUUID();
            e.until = System.currentTimeMillis() + 45_000;
            e.gather = null;
        }
    }

    // ================================================================== стража (законы «Городская стража» и «Народные дружины»)
    static void guards(ServerLevel l, City c, List<Citizen> all) {
        com.frostcity.city.Law order = c.soc.laws.get("Порядок");
        if (order == null) return;
        boolean watch = order == com.frostcity.city.Law.WATCH;
        int want = watch ? 3 : 2;
        for (ServerPlayer p : l.players()) {
            if (p.distanceToSqr(c.center.getX(), p.getY(), c.center.getZ()) > Math.pow(cityRadius(c) + 10, 2)) continue;
            long near = all.stream().filter(e -> e.role() == Citizen.GUARD && !e.isRemoved() && e.distanceToSqr(p) < 50 * 50).count();
            if (near >= want || R.nextFloat() > 0.3F) continue;
            BlockPos at = street(l, c, p.position(), 16, 40);
            if (at == null) continue;
            Citizen g = spawnAt(l, Vec3.atBottomCenterOf(at), watch ? Citizen.GUARD_SKIN : R.nextInt(SKINS), Citizen.GUARD);
            if (g != null) { g.gather = null; g.restrictTo(at, 40); }
        }
        // стража ловит карманников, которых видит
        for (Citizen t : all) {
            if (t.role() != Citizen.THIEF || t.isRemoved()) continue;
            Citizen g = null;
            double best = 14 * 14;
            for (Citizen e : all) if (e.role() == Citizen.GUARD && !e.isRemoved() && e.distanceToSqr(t) < best) { best = e.distanceToSqr(t); g = e; }
            if (g == null) continue;
            if (best < 2.5 * 2.5) {
                ServerPlayer v = t.victim == null ? null : l.getServer().getPlayerList().getPlayer(t.victim);
                if (v != null && t.stolen > 0) {
                    ItemStack back = new ItemStack(com.frostcity.Reg.HEATSTAMP.get(), t.stolen);
                    if (!v.getInventory().add(back)) v.drop(back, false);
                    City.say(v, "Стража поймала карманника и вернула тебе " + t.stolen + " теплоталон(а).", ChatFormatting.GREEN);
                }
                c.trouble[4] = Math.max(0, c.trouble[4] - 0.5);
                l.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, t.getX(), t.getY() + 1, t.getZ(), 10, 0.3, 0.4, 0.3, 0.1);
                t.discard();
            } else if (g.tickCount % 10 == 0) g.getNavigation().moveTo(t, 1.0);
        }
    }

    /** Живые стройки: у клетки в стройке работают трое строителей (стучат молотками у лесов). */
    static void builders(ServerLevel l, City c, List<Citizen> all) {
        for (City.Tile t : c.tiles.values()) {
            if (t.state != City.TState.BUILDING) continue;
            Vec3 at = new Vec3(c.center.getX() + Hex.cx(t.q, t.r) + 0.5, c.center.getY() + 1, c.center.getZ() + Hex.cz(t.q, t.r) + 0.5);
            if (l.getNearestPlayer(at.x, at.y, at.z, 70, false) == null) continue;
            long have = all.stream().filter(e -> e.role() == Citizen.WORKER && !e.isRemoved() && e.gather != null && e.gather.distanceToSqr(at) < 20 * 20).count();
            if (have >= 3) continue;
            BlockPos s = street(l, c, at, 6, 22);
            if (s == null) continue;
            Citizen e = spawnAt(l, Vec3.atBottomCenterOf(s), R.nextInt(SKINS), Citizen.WORKER);
            if (e == null) continue;
            e.gather = at.add(R.nextDouble() * 12 - 6, 0, R.nextDouble() * 12 - 6);
            e.until = System.currentTimeMillis() + 120_000;
        }
    }

    /** Стража идёт разгонять протест на площадь. */
    static void disperse(ServerLevel l, City c, Faction f) {
        if (c.soc.laws.get("Порядок") == null) return;
        double a = f.ordinal() * Math.PI / 4;
        Vec3 spot = new Vec3(c.center.getX() + 0.5 + Math.cos(a) * 17, c.center.getY() + 1, c.center.getZ() + 0.5 + Math.sin(a) * 17);
        for (int i = 0; i < 6; i++) {
            BlockPos at = street(l, c, spot, 8, 24);
            if (at == null) continue;
            Citizen g = spawnAt(l, Vec3.atBottomCenterOf(at), Citizen.GUARD_SKIN, Citizen.GUARD);
            if (g == null) continue;
            g.gather = spot.add(R.nextDouble() * 6 - 3, 0, R.nextDouble() * 6 - 3);
            g.until = System.currentTimeMillis() + 60_000;
        }
    }

    /** Карманник за спиной у игрока (и для съёмки). */
    public static Citizen thief(ServerLevel l, City c, ServerPlayer p) {
        Vec3 back = p.position().subtract(p.getLookAngle().multiply(1, 0, 1).normalize().scale(8));
        BlockPos at = street(l, c, back, 0, 6);
        Citizen e = spawnAt(l, at == null ? back : Vec3.atBottomCenterOf(at), R.nextInt(SKINS), Citizen.THIEF);
        if (e == null) return null;
        e.victim = p.getUUID();
        e.until = System.currentTimeMillis() + 45_000;
        e.gather = null;
        return e;
    }

    public static void steal(Citizen e, ServerPlayer p) {
        // заметил, если смотрит прямо на вора
        Vec3 to = e.position().subtract(p.position()).normalize();
        if (p.getLookAngle().dot(to) > 0.6) { e.until = System.currentTimeMillis() + 3000; return; }
        int have = p.getInventory().countItem(com.frostcity.Reg.HEATSTAMP.get());
        int n = Math.min(have, 1 + R.nextInt(3));
        e.stolen = Math.max(1, n);
        e.until = System.currentTimeMillis() + 20_000;
        if (n > 0) {
            int left = n;
            for (int i = 0; i < p.getInventory().getContainerSize() && left > 0; i++) {
                ItemStack s = p.getInventory().getItem(i);
                if (s.is(com.frostcity.Reg.HEATSTAMP.get())) { int t = Math.min(left, s.getCount()); s.shrink(t); left -= t; }
            }
            e.stolen = n;
        }
        p.playNotifySound(net.minecraft.sounds.SoundEvents.BUNDLE_REMOVE_ONE, net.minecraft.sounds.SoundSource.PLAYERS, 1F, 1.2F);
        p.displayClientMessage(Component.literal("Карманник стащил " + n + " теплоталон(а)! Догони и ударь его.").withStyle(ChatFormatting.RED), true);
        var sp = e.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        if (sp != null) sp.setBaseValue(0.3);
    }

    public static void caught(Citizen e, ServerPlayer p) {
        City c = City.get(p.server);
        if (e.stolen > 0) {
            ServerPlayer v = e.victim == null ? null : p.server.getPlayerList().getPlayer(e.victim);
            ServerPlayer to = v != null ? v : p;
            ItemStack back = new ItemStack(com.frostcity.Reg.HEATSTAMP.get(), e.stolen);
            if (!to.getInventory().add(back)) to.drop(back, false);
            if (to != p) City.say(to, p.getGameProfile().getName() + " поймал карманника и вернул тебе " + e.stolen + " теплоталон(а).", ChatFormatting.GREEN);
        }
        c.merit.merge(p.getUUID(), 15.0, Double::sum);
        c.stat(p.getUUID(), City.ST_THIEF, 1);
        c.trouble[4] = Math.max(0, c.trouble[4] - 0.5);
        p.displayClientMessage(Component.literal("Карманник пойман и сдан страже." + (e.stolen > 0 ? " Украденное возвращено." : "")).withStyle(ChatFormatting.GREEN), true);
        ((ServerLevel) e.level()).sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, e.getX(), e.getY() + 1, e.getZ(), 12, 0.3, 0.4, 0.3, 0.1);
        e.discard();
    }

    public static void helpSick(City c, Citizen e, ServerPlayer p) {
        ItemStack h = p.getMainHandItem();
        if (h.isEdible() || h.is(Items.HONEY_BOTTLE) || h.is(Items.MILK_BUCKET) || h.is(Items.WHITE_WOOL)) {
            if (!p.isCreative()) h.shrink(1);
            c.merit.merge(p.getUUID(), 6.0, Double::sum);
            c.stat(p.getUUID(), City.ST_HELP, 1);
            c.trouble[3] = Math.max(0, c.trouble[3] - 0.15);
            p.displayClientMessage(Component.literal("Больной: «Спасибо... дойду до лазарета.»").withStyle(ChatFormatting.GREEN), true);
            ((ServerLevel) e.level()).sendParticles(net.minecraft.core.particles.ParticleTypes.HEART, e.getX(), e.getY() + 2, e.getZ(), 3, 0.3, 0.2, 0.3, 0);
            e.discard();
        } else p.displayClientMessage(Component.literal("Больной кашляет: «Лихорадка... Еды бы или одеяло...»").withStyle(ChatFormatting.GRAY), true);
    }

    // ================================================================== похороны
    public static void funeral(ServerLevel l, City c, int dead) {
        if (l.getNearestPlayer(c.center.getX(), c.center.getY(), c.center.getZ(), 160, false) == null) {
            c.broadcast("За неделю умерло " + dead + " человек. Их похоронили за стеной, у края льда.", ChatFormatting.GRAY);
            return;
        }
        double a = R.nextDouble() * Math.PI * 2, rr = cityRadius(c);
        Vec3 start = new Vec3(c.center.getX() + 0.5 + Math.cos(a) * 15, c.center.getY(), c.center.getZ() + 0.5 + Math.sin(a) * 15);
        BlockPos mid = street(l, c, start.add(Math.cos(a) * rr * 0.45, 0, Math.sin(a) * rr * 0.45), 0, 8);
        BlockPos end = street(l, c, start.add(Math.cos(a) * (rr - 22), 0, Math.sin(a) * (rr - 22)), 0, 10);
        for (int i = 0; i < 8; i++) {
            Vec3 at = start.subtract(Math.cos(a) * i * 1.4, 0, Math.sin(a) * i * 1.4).add(i % 2 == 0 ? 0.7 : -0.7, 0, 0);
            Citizen e = spawnAt(l, at, R.nextInt(SKINS), Citizen.MOURNER);
            if (e == null) continue;
            e.setAge(i == 3 ? Citizen.CHILD : R.nextFloat() < 0.3F ? Citizen.ELDER : Citizen.ADULT);
            Vec3 off = new Vec3(-Math.cos(a) * i * 1.2, 0, -Math.sin(a) * i * 1.2);
            e.gather = mid == null ? null : Vec3.atBottomCenterOf(mid).add(off);
            e.next = end == null ? null : Vec3.atBottomCenterOf(end).add(off);
            e.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(i < 2 ? Items.LANTERN : Items.CANDLE));
            e.setDropChance(EquipmentSlot.MAINHAND, 0);
        }
        c.gen.horn(l, c, 1, null);
        com.frostcity.city.Life.log(c, "Похороны: город простился с " + dead + " умершими.");
        c.broadcast("Похороны: город прощается с " + dead + " умершими за неделю. Процессия идёт от генератора к краю льда.", ChatFormatting.GRAY);
    }

    // ================================================================== протесты и митинги
    static void events(ServerLevel l, City c) {
        long now = System.currentTimeMillis();
        long day = Math.max(60_000L, (long) (c.weekMs / Math.max(0.01, c.speed)));
        for (Faction f : Faction.values()) {
            boolean active = c.soc.active.getOrDefault(f, false);
            double tr = c.soc.trust.getOrDefault(f, 50.0);
            int st = state(f);
            if (!active) { if (st != 0) end(l, c, f, null); continue; }
            if (st == 0 && now > COOLDOWN.getOrDefault(f, 0L)) {
                if (tr < 30) start(l, c, f, 1);
                else if (tr > 82) start(l, c, f, 2);
            } else if (st == 1 && (tr >= 40 || now - STARTED.get(f) > 2 * day)) end(l, c, f, tr >= 40 ? "Протест фракции «" + f.ru + "» утих: её услышали." : "Протест фракции «" + f.ru + "» выдохся.");
            else if (st == 2 && now - STARTED.get(f) > day / 2) end(l, c, f, null);
        }
    }

    static final String[][] SLOGANS = {
            {"Хлеба и тепла!", "Хватит молчать!", "Город — это мы!", "Распорядителя к ответу!", "Где наши пайки?"},
            {"Слава Пределу!", "Огонь горит!", "Мы с тобой, распорядитель!", "Выстоим!", "За город!"}};

    public static void forceStart(ServerLevel l, City c, Faction f, int kind) { start(l, c, f, kind); }

    static void start(ServerLevel l, City c, Faction f, int kind) {
        EVENT.put(f, new int[]{kind, 0});
        STARTED.put(f, System.currentTimeMillis());
        c.setDirty();
        if (kind == 1) {
            c.broadcast("Протест! Фракция «" + f.ru + "» вышла на площадь у генератора: доверие к распорядителю упало. Напряжение растёт, часть рабочих бросила смены.", ChatFormatting.RED);
            ServerPlayer st = c.steward == null ? null : l.getServer().getPlayerList().getPlayer(c.steward);
            if (st != null) Notes.send(st, Notes.Cat.COUNCIL, "Фракция «" + f.ru + "» протестует. Выслушать — 40 теплоталонов, доверие +10. Разогнать — протест кончится, но доверие −12 и напряжение вырастет.",
                    ChatFormatting.GOLD, "Выслушать|/city protest hear " + f.name().toLowerCase(), "Разогнать|/city protest disperse " + f.name().toLowerCase());
        } else c.broadcast("Митинг на площади: фракция «" + f.ru + "» поддерживает распорядителя. Напряжение спадает, люди работают охотнее.", ChatFormatting.GREEN);
    }

    public static void end(ServerLevel l, City c, Faction f, String msg) {
        EVENT.remove(f);
        COOLDOWN.put(f, System.currentTimeMillis() + 10 * 60_000L);
        for (Citizen e : l.getEntities(com.frostcity.Reg.CITIZEN.get(), new AABB(c.center).inflate(200, 64, 200), e -> e.faction() == f.ordinal() && e.role() != Citizen.WALKER)) e.discard();
        if (msg != null) c.broadcast(msg, ChatFormatting.GRAY);
        c.setDirty();
    }

    /** Ответ распорядителя на протест. */
    public static void answer(City c, ServerPlayer p, Faction f, boolean hear) {
        if (!c.canAct(p)) { City.say(p, "Отвечает протестующим распорядитель.", ChatFormatting.RED); return; }
        if (state(f) != 1) { City.say(p, "Фракция «" + f.ru + "» сейчас не протестует.", ChatFormatting.GRAY); return; }
        ServerLevel l = p.serverLevel();
        if (hear) {
            if (c.stock[Res.HEATSTAMPS.ordinal()] < 40) { City.say(p, "Нужно 40 теплоталонов.", ChatFormatting.RED); return; }
            c.stock[Res.HEATSTAMPS.ordinal()] -= 40;
            c.soc.trust.merge(f, 10.0, (a, b) -> Math.min(100, a + b));
            end(l, c, f, "Распорядитель вышел к протестующим «" + f.ru + "» и выслушал их. Обещаны перемены — люди расходятся.");
        } else {
            c.soc.trust.merge(f, -12.0, (a, b) -> Math.max(0, a + b));
            c.soc.tension = Math.min(100, c.soc.tension + 8);
            disperse(l, c, f);
            end(l, c, f, "Стража разогнала протест фракции «" + f.ru + "». Город запомнит.");
        }
    }

    static void crowd(ServerLevel l, City c, List<Citizen> all, Faction f) {
        int st = state(f);
        if (st == 0) return;
        if (l.getNearestPlayer(c.center.getX(), c.center.getY(), c.center.getZ(), 120, false) == null) return;
        long have = all.stream().filter(e -> e.faction() == f.ordinal() && e.role() == st && !e.isRemoved()).count();
        int want = st == 1 ? 12 : 9;
        // своё место на площади для каждой фракции — по кругу у генератора
        double a = f.ordinal() * Math.PI / 4;
        Vec3 spot = new Vec3(c.center.getX() + 0.5 + Math.cos(a) * 17, c.center.getY() + 1, c.center.getZ() + 0.5 + Math.sin(a) * 17);
        BlockPos g = BlockPos.containing(spot);
        int gy = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, g.getX(), g.getZ());
        Vec3 gather = new Vec3(spot.x, gy, spot.z);
        for (int i = 0; i < Math.min(3, want - have); i++) {
            BlockPos at = street(l, c, gather, 4, 16);
            if (at == null) at = BlockPos.containing(gather);
            Citizen e = com.frostcity.Reg.CITIZEN.get().create(l);
            if (e == null) return;
            e.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, R.nextFloat() * 360, 0);
            e.setup(R.nextInt(SKINS), st, f.ordinal());
            e.gather = gather.add(R.nextDouble() * 5 - 2.5, 0, R.nextDouble() * 5 - 2.5);
            e.setItemSlot(EquipmentSlot.MAINHAND, banner(f));
            e.setDropChance(EquipmentSlot.MAINHAND, 0);
            if (R.nextFloat() < 0.4F) {
                String[] s = SLOGANS[st - 1];
                e.setCustomName(Component.literal(s[R.nextInt(s.length)]).withStyle(st == 1 ? ChatFormatting.RED : ChatFormatting.GREEN));
                e.setCustomNameVisible(true);
            }
            l.addFreshEntity(e);
        }
    }

    static ItemStack banner(Faction f) {
        DyeColor col = switch (f) {
            case COMMUNE -> DyeColor.RED;
            case ENGINEERS -> DyeColor.BLUE;
            case GUILD -> DyeColor.YELLOW;
            case REBORN -> DyeColor.CYAN;
            case ARTEL -> DyeColor.BROWN;
            case HEARTH -> DyeColor.ORANGE;
            case WARDENS -> DyeColor.GRAY;
            case ICECLANS -> DyeColor.LIGHT_BLUE;
        };
        return new ItemStack(switch (col) {
            case RED -> Items.RED_BANNER;
            case BLUE -> Items.BLUE_BANNER;
            case YELLOW -> Items.YELLOW_BANNER;
            case CYAN -> Items.CYAN_BANNER;
            case BROWN -> Items.BROWN_BANNER;
            case ORANGE -> Items.ORANGE_BANNER;
            case GRAY -> Items.GRAY_BANNER;
            default -> Items.LIGHT_BLUE_BANNER;
        });
    }

    // ================================================================== что говорит горожанин
    public static String say(City c, Citizen e) {
        Faction f = e.factionOrNull();
        if (e.role() == Citizen.PROTEST && f != null) return "Мы, «" + f.ru + "», не уйдём, пока нас не услышат!";
        if (e.role() == Citizen.RALLY && f != null) return "«" + f.ru + "» за распорядителя! Выстоим!";
        java.util.List<String> o = new java.util.ArrayList<>();
        double[] t = c.trouble;
        if (c.story.stormLevel >= 2) o.add("Буря... К огню бы, к генератору поближе.");
        if (t[0] > 40) o.add("В бараках иней на стенах. Дети кашляют.");
        if (t[1] > 40) o.add("Паёк опять урезали. Сколько так протянем?");
        if (t[2] > 40) o.add("Грязь кругом, мусор не вывозят.");
        if (t[3] > 40) o.add("В лазарете мест нет. Лихорадка ходит по кварталам.");
        if (t[4] > 40) o.add("Вечером одной ходить страшно — грабят.");
        if (c.soc.tension > 60) o.add("Злые все. Того и гляди, на площадь выйдем.");
        if (c.heatRatio < 0.8) o.add("Генератор не тянет, а угля мало.");
        if (c.pop > c.shelter) o.add("Спим по очереди, крыши на всех нет.");
        if (o.isEmpty()) {
            o.add("Тепло сегодня. Ну, для Предела тепло.");
            o.add("Говорят, разведчики нашли в Пустоши старую шахту.");
            o.add("Генератор гудит — значит, живём.");
            o.add("Сын пошёл на склад, уголь носить. Заплатят талонами.");
            o.add("Распорядитель вроде дело знает. Посмотрим.");
        }
        return o.get(Math.floorMod(e.getId() * 31 + (int) (e.level().getGameTime() / 400), o.size()));
    }
}
