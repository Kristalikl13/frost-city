package com.frostcity.city;

import com.frostcity.Reg;
import com.frostcity.people.Citizen;
import com.frostcity.people.People;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * События сезона: каждый день — своё (ярмарка, сияние, трещина во льду, пожар, обвал в шахте, эпидемия,
 * спор фракций за залежь, найдёныш), бунт с баррикадами при высоком напряжении, Праздник огня, концовка с роликом
 * и книга-летопись сезона.
 */
public final class Happen {
    public enum Kind {
        NONE("—"), FAIR("Ярмарка у генератора"), AURORA("Северное сияние"), CRACK("Трещина во льду"), FIRE("Пожар в бараке"),
        COLLAPSE("Обвал в шахте"), EPIDEMIC("Эпидемия"), CLASH("Спор за залежь"), FOUNDLING("Найдёныш"), RIOT("Бунт"), FESTIVAL("Праздник огня");
        public final String ru;

        Kind(String ru) { this.ru = ru; }
    }

    public Kind kind = Kind.NONE;
    public long until, next;
    public final List<Long> points = new ArrayList<>();          // очаги пожара, точки трещины, баррикады
    public final List<String> placed = new ArrayList<>();        // что стояло на месте баррикад/трещины: pos|state
    public int progress, need;
    public int factionA = -1, factionB = -1;
    public long lastFestival, lastRiot;
    static final RandomSource R = RandomSource.create();

    static long day(City c) { return Math.max(120_000L, (long) (c.weekMs / Math.max(0.01, c.speed) / 7)); }

    public boolean active(Kind k) { return kind == k && System.currentTimeMillis() < until; }

    // ------------------------------------------------------------------ раз в 2 секунды
    public void tick(ServerLevel l, City c) {
        long now = System.currentTimeMillis();
        if (kind != Kind.NONE && now > until) end(l, c, false);
        // бунт и праздник — по состоянию города
        if (kind == Kind.NONE && c.soc.tension > 80 && now - lastRiot > 3 * day(c)) { start(l, c, Kind.RIOT); return; }
        if (kind == Kind.NONE && c.soc.avgTrust() > 62 && now - lastFestival > 5 * day(c) && c.week >= 3) { start(l, c, Kind.FESTIVAL); return; }
        if (kind == Kind.NONE && now > next) {
            if (next == 0) { next = now + day(c) / 2; return; }
            Kind[] pool = {Kind.FAIR, Kind.AURORA, Kind.CRACK, Kind.FIRE, Kind.COLLAPSE, Kind.EPIDEMIC, Kind.CLASH, Kind.FOUNDLING};
            start(l, c, pool[R.nextInt(pool.length)]);
            return;
        }
        switch (kind) {
            case COLLAPSE -> {
                for (var e : l.getEntitiesOfClass(Citizen.class, new net.minecraft.world.phys.AABB(c.center).inflate(24, 20, 24), x -> x.getTags().contains("frostcity_event") && x.victim != null)) {
                    rescued(l, c, e, l.getServer().getPlayerList().getPlayer(e.victim));
                    if (kind != Kind.COLLAPSE) break;
                }
            }
            case FIRE -> fireTick(l, c);
            case CRACK -> crackTick(l, c);
            case FESTIVAL -> festivalTick(l, c);
            case RIOT -> riotTick(l, c);
            default -> {}
        }
    }

    public void start(ServerLevel l, City c, Kind k) {
        if (kind != Kind.NONE) end(l, c, false);
        long now = System.currentTimeMillis();
        kind = k;
        until = now + day(c);
        next = now + day(c) + day(c) / 2;
        points.clear(); placed.clear(); progress = 0; need = 0;
        String msg;
        switch (k) {
            case FAIR -> {
                c.wilds.nextCaravan = 1; c.wilds.caravanUntil = 0;
                for (Faction f : Faction.values()) c.soc.trust.merge(f, 2.0, (a, b) -> Math.min(100, a + b));
                c.trouble[2] = Math.max(0, c.trouble[2] - 8);
                msg = "Ярмарка у генератора! Пришёл караван, люди меняются вещами, на площади весело. Убожество меньше, доверие выше.";
            }
            case AURORA -> {
                c.soc.tension = Math.max(0, c.soc.tension - 6);
                msg = "Этой ночью над Пределом будет северное сияние. Старики говорят — к добру. Напряжение спадает.";
            }
            case CRACK -> { crack(l, c); msg = "Лёд под окраиной треснул! Трещина у края города — засыпьте её блоками (любыми), пока не разошлась. За каждый засыпанный участок — заслуги."; }
            case FIRE -> { fire(l, c); msg = "Пожар в бараке! Огонь на крышах жилого района. Тушите снежками (бросайте в огонь) — пока не сгорели дома."; }
            case COLLAPSE -> { collapse(l, c); msg = "Обвал в шахте! Под завалом шахтёры — найдите их у добывающего района и выведите (ПКМ)."; }
            case EPIDEMIC -> {
                c.trouble[3] = Math.min(100, c.trouble[3] + 30);
                need = 20;
                msg = "Эпидемия! Лихорадка ходит по кварталам. Сестре Вере у площади нужны бинты и порошки — " + need + " штук, и болезнь отступит.";
            }
            case CLASH -> {
                Faction[] fs = Faction.values();
                factionA = R.nextInt(fs.length);
                factionB = (factionA + 1 + R.nextInt(fs.length - 1)) % fs.length;
                msg = "Спор за залежь: фракции «" + fs[factionA].ru + "» и «" + fs[factionB].ru + "» делят новый пласт угля. Решает распорядитель.";
                ServerPlayer st = c.steward == null ? null : l.getServer().getPlayerList().getPlayer(c.steward);
                if (st != null) Notes.send(st, Notes.Cat.COUNCIL, "Кому отдать пласт угля? Выбранная фракция будет довольна (+8), другая — обижена (−8). Промолчишь — обидятся обе.", ChatFormatting.GOLD,
                        fs[factionA].ru + "|/city happen clash 0", fs[factionB].ru + "|/city happen clash 1");
            }
            case FOUNDLING -> {
                c.pop += 1;
                msg = "Патруль нашёл в снегу у стены ребёнка — живого. Его забрала вдова Агата. Город стал на одного человека больше.";
                until = now + 1000;
            }
            case RIOT -> { lastRiot = now; riot(l, c); msg = "БУНТ! Напряжение перелилось через край: на улицах баррикады. Распорядитель должен ответить."; }
            case FESTIVAL -> {
                lastFestival = now;
                for (Faction f : Faction.values()) c.soc.trust.merge(f, 5.0, (a, b) -> Math.min(100, a + b));
                c.soc.tension = Math.max(0, c.soc.tension - 10);
                until = now + Math.min(day(c), 20 * 60_000L);
                msg = "Праздник огня! В честь того, что город выстоял, — фейерверки, костры и общий пирог на площади. Все к генератору!";
            }
            default -> msg = "";
        }
        Notes.all(l.getServer(), c, Notes.Cat.CITY, "Событие дня: " + k.ru + ". " + msg, k == Kind.RIOT || k == Kind.FIRE || k == Kind.CRACK ? ChatFormatting.RED : ChatFormatting.GOLD);
        Life.log(c, "Событие: " + k.ru + ".");
        c.setDirty();
    }

    public void end(ServerLevel l, City c, boolean won) {
        switch (kind) {
            case FIRE -> {
                if (!points.isEmpty()) {
                    int lost = 40 + points.size() * 25;
                    c.pop = Math.max(0, c.pop - lost);
                    c.soc.deaths(lost);
                    c.broadcast("Пожар не потушили: сгорели дома, погибли " + lost + " человек.", ChatFormatting.RED);
                    Life.log(c, "Пожар в бараке не потушили: погибли " + lost + ".");
                }
            }
            case CRACK -> {
                restore(l);
                if (!won && !points.isEmpty()) { c.trouble[0] = Math.min(100, c.trouble[0] + 10); c.broadcast("Трещину не засыпали — мороз ушёл под дома, в квартале холоднее.", ChatFormatting.RED); }
            }
            case EPIDEMIC -> { if (progress < need) c.broadcast("Эпидемия выдохлась сама, но унесла много жизней.", ChatFormatting.GRAY); }
            case CLASH -> {
                if (factionA >= 0) {
                    Faction[] fs = Faction.values();
                    c.soc.trust.merge(fs[factionA], -4.0, (a, b) -> Math.max(0, a + b));
                    c.soc.trust.merge(fs[factionB], -4.0, (a, b) -> Math.max(0, a + b));
                    c.broadcast("Распорядитель промолчал — обе фракции обиделись.", ChatFormatting.GRAY);
                }
            }
            case RIOT -> {
                restore(l);
                for (var e : l.getEntitiesOfClass(Citizen.class, new net.minecraft.world.phys.AABB(c.center).inflate(150, 64, 150), x -> x.getTags().contains("frostcity_riot"))) e.discard();
                if (!won) { c.soc.tension = Math.max(0, c.soc.tension - 10); c.broadcast("Бунт выдохся: люди разошлись, но обида осталась.", ChatFormatting.GRAY); }
            }
            case FESTIVAL -> c.broadcast("Праздник огня закончился. Город снова за работой.", ChatFormatting.GOLD);
            default -> {}
        }
        for (var e : l.getEntitiesOfClass(Citizen.class, new net.minecraft.world.phys.AABB(c.center).inflate(300, 64, 300), x -> x.getTags().contains("frostcity_event"))) e.discard();
        kind = Kind.NONE;
        points.clear();
        factionA = factionB = -1;
        c.setDirty();
    }

    // ------------------------------------------------------------------ пожар
    void fire(ServerLevel l, City c) {
        List<City.Tile> houses = new ArrayList<>();
        for (City.Tile t : c.tiles.values()) { City.District d = c.districtOf(t); if (t.state == City.TState.BUILT && d != null && d.type == DType.HOUSING && t.hub == null) houses.add(t); }
        if (houses.isEmpty()) return;
        City.Tile t = houses.get(R.nextInt(houses.size()));
        int x0 = c.center.getX() + Hex.cx(t.q, t.r), z0 = c.center.getZ() + Hex.cz(t.q, t.r);
        for (int i = 0; i < 6; i++) {
            int x = x0 + R.nextInt(21) - 10, z = z0 + R.nextInt(21) - 10;
            l.getChunk(x >> 4, z >> 4);
            int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (y > c.center.getY() + 4) points.add(new BlockPos(x, y, z).asLong());
        }
        if (points.isEmpty()) points.add(new BlockPos(x0, l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x0, z0), z0).asLong());
        need = points.size();
    }

    void fireTick(ServerLevel l, City c) {
        for (long k : points) {
            BlockPos p = BlockPos.of(k);
            l.sendParticles(ParticleTypes.FLAME, p.getX() + 0.5, p.getY() + 0.3, p.getZ() + 0.5, 14, 0.6, 0.3, 0.6, 0.02);
            l.sendParticles(ParticleTypes.LARGE_SMOKE, p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5, 6, 0.4, 0.6, 0.4, 0.05);
            l.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, p.getX() + 0.5, p.getY() + 1.5, p.getZ() + 0.5, 2, 0.3, 0.3, 0.3, 0.02);
            if (R.nextFloat() < 0.3F) l.playSound(null, p, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 1.5F, 0.8F);
        }
    }

    /** Снежок попал в огонь. */
    public void snowball(ServerLevel l, City c, Vec3 at, ServerPlayer by) {
        if (kind != Kind.FIRE) return;
        for (var it = points.iterator(); it.hasNext(); ) {
            BlockPos p = BlockPos.of(it.next());
            if (Vec3.atCenterOf(p).distanceToSqr(at) < 3.5 * 3.5) {
                it.remove();
                l.sendParticles(ParticleTypes.CLOUD, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 30, 0.6, 0.4, 0.6, 0.05);
                l.playSound(null, p, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1F, 1F);
                if (by != null) { c.merit.merge(by.getUUID(), 15.0, Double::sum); c.stat(by.getUUID(), City.ST_HELP, 1); }
                if (points.isEmpty()) {
                    c.broadcast("Пожар потушен! Дома целы. Спасибо всем, кто бросал снег.", ChatFormatting.GREEN);
                    Life.log(c, "Пожар в бараке потушили снежками.");
                    end(l, c, true);
                }
                c.setDirty();
                return;
            }
        }
    }

    // ------------------------------------------------------------------ трещина во льду
    void crack(ServerLevel l, City c) {
        double a = R.nextDouble() * Math.PI * 2, r = People.cityRadius(c) - 6;
        Vec3 mid = new Vec3(c.center.getX() + Math.cos(a) * r, 0, c.center.getZ() + Math.sin(a) * r);
        Vec3 dir = new Vec3(-Math.sin(a), 0, Math.cos(a));
        for (int i = -9; i <= 9; i++) {
            Vec3 q = mid.add(dir.scale(i)).add(Math.cos(a) * Math.sin(i * 0.7) * 1.2, 0, Math.sin(a) * Math.sin(i * 0.7) * 1.2);
            int x = (int) Math.floor(q.x), z = (int) Math.floor(q.z);
            l.getChunk(x >> 4, z >> 4);
            int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
            for (int d = 0; d < 3; d++) {
                BlockPos p = new BlockPos(x, y - d, z);
                BlockState s = l.getBlockState(p);
                if (s.hasBlockEntity()) continue;
                placed.add(p.asLong() + "|" + net.minecraft.nbt.NbtUtils.writeBlockState(s).toString());
                l.setBlock(p, d == 2 ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
            }
            points.add(new BlockPos(x, y, z).asLong());
        }
        l.playSound(null, BlockPos.containing(mid.x, c.center.getY(), mid.z), SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 6F, 0.4F);
        need = points.size();
    }

    void crackTick(ServerLevel l, City c) {
        int before = points.size();
        points.removeIf(k -> { BlockPos p = BlockPos.of(k); return !l.getBlockState(p).isAir() && !l.getBlockState(p).is(Blocks.WATER); });
        if (points.size() < before) {
            ServerPlayer near = null;
            BlockPos ref = BlockPos.of(Long.parseLong(placed.isEmpty() ? String.valueOf(c.center.asLong()) : placed.get(0).split("\\|")[0]));
            near = (ServerPlayer) l.getNearestPlayer(ref.getX(), ref.getY(), ref.getZ(), 40, false);
            if (near != null) { c.merit.merge(near.getUUID(), 5.0 * (before - points.size()), Double::sum); c.stat(near.getUUID(), City.ST_HELP, before - points.size()); }
            if (points.isEmpty()) { placed.clear(); c.broadcast("Трещину засыпали! Лёд держит.", ChatFormatting.GREEN); Life.log(c, "Трещину во льду засыпали."); end(l, c, true); }
            c.setDirty();
        }
        for (long k : points) if (R.nextFloat() < 0.15F) { BlockPos p = BlockPos.of(k); l.sendParticles(ParticleTypes.SNOWFLAKE, p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5, 4, 0.4, 0.2, 0.4, 0.02); }
    }

    /** Вернуть, что стояло (трещина сама не зарастает — только убираем воду; баррикады — убрать). */
    void restore(ServerLevel l) {
        for (String s : placed) try {
            String[] a = s.split("\\|", 2);
            BlockPos p = BlockPos.of(Long.parseLong(a[0]));
            if (kind == Kind.RIOT) { if (!l.getBlockState(p).isAir()) l.setBlock(p, Blocks.AIR.defaultBlockState(), 3); }
            else if (l.getBlockState(p).isAir() || l.getBlockState(p).is(Blocks.WATER)) {
                BlockState st = net.minecraft.nbt.NbtUtils.readBlockState(l.holderLookup(net.minecraft.core.registries.Registries.BLOCK), net.minecraft.nbt.TagParser.parseTag(a[1]));
                l.setBlock(p, st, 3);
            }
        } catch (Exception ignored) {}
        placed.clear();
    }

    // ------------------------------------------------------------------ обвал в шахте
    void collapse(ServerLevel l, City c) {
        List<City.Tile> mines = new ArrayList<>();
        for (City.Tile t : c.tiles.values()) { City.District d = c.districtOf(t); if (t.state == City.TState.BUILT && d != null && d.type == DType.EXTRACTION) mines.add(t); }
        if (mines.isEmpty()) for (City.Tile t : c.tiles.values()) if (t.state == City.TState.BUILT) mines.add(t);
        if (mines.isEmpty()) return;
        City.Tile t = mines.get(R.nextInt(mines.size()));
        Vec3 tc = new Vec3(c.center.getX() + Hex.cx(t.q, t.r) + 0.5, c.center.getY(), c.center.getZ() + Hex.cz(t.q, t.r) + 0.5);
        need = 3;
        for (int i = 0; i < need; i++) {
            BlockPos at = People.street(l, c, tc, 2, 14);
            if (at == null) at = BlockPos.containing(tc.x, l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) tc.x, (int) tc.z), tc.z);
            Citizen e = Reg.CITIZEN.get().create(l);
            if (e == null) continue;
            e.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, R.nextFloat() * 360, 0);
            e.setup(R.nextInt(People.SKINS), Citizen.LOST, -1);
            e.addTag("frostcity_event");
            e.setCustomName(Component.literal("Шахтёр под завалом").withStyle(ChatFormatting.YELLOW));
            e.setCustomNameVisible(true);
            l.addFreshEntity(e);
            l.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 20, 0.6, 0.6, 0.6, 0.02);
            points.add(at.asLong());
        }
    }

    /** Шахтёр дошёл до площади. */
    public void rescued(ServerLevel l, City c, Citizen e, ServerPlayer by) {
        e.discard();
        progress++;
        if (by != null) { c.merit.merge(by.getUUID(), 25.0, Double::sum); c.stat(by.getUUID(), City.ST_HELP, 1); }
        c.broadcast("Шахтёр спасён (" + progress + "/" + need + ")" + (by != null ? ": его вывел " + by.getGameProfile().getName() : "") + ".", ChatFormatting.GREEN);
        if (progress >= need) { Life.log(c, "Всех шахтёров из-под завала спасли."); end(l, c, true); }
    }

    // ------------------------------------------------------------------ эпидемия: лекарства сестре Вере
    public boolean medicine(City c, ServerPlayer p, ItemStack hand) {
        if (!active(Kind.EPIDEMIC)) return false;
        if (!(hand.is(Reg.BANDAGE.get()) || hand.is(Reg.FEVER_POWDER.get()) || hand.is(Reg.OINTMENT.get()))) return false;
        int n = Math.min(hand.getCount(), need - progress);
        hand.shrink(n);
        progress += n;
        c.trouble[3] = Math.max(0, c.trouble[3] - n * 1.5);
        c.merit.merge(p.getUUID(), n * 8.0, Double::sum);
        c.stat(p.getUUID(), City.ST_HELP, 1);
        if (progress >= need) {
            c.broadcast("Эпидемия отступила: лазарет получил всё нужное. Спасибо, " + p.getGameProfile().getName() + "!", ChatFormatting.GREEN);
            Life.log(c, "Эпидемию остановили: лазарет получил лекарства.");
            end(p.serverLevel(), c, true);
        } else City.say(p, "Сестра Вера: «Спасибо! Ещё нужно " + (need - progress) + ".»", ChatFormatting.GREEN);
        c.setDirty();
        return true;
    }

    // ------------------------------------------------------------------ спор за залежь
    public void clash(City c, ServerPlayer p, int pick) {
        if (kind != Kind.CLASH || factionA < 0) return;
        if (!c.canAct(p)) { City.say(p, "Решает распорядитель.", ChatFormatting.RED); return; }
        Faction[] fs = Faction.values();
        Faction win = fs[pick == 0 ? factionA : factionB], lose = fs[pick == 0 ? factionB : factionA];
        c.soc.trust.merge(win, 8.0, (a, b) -> Math.min(100, a + b));
        c.soc.trust.merge(lose, -8.0, (a, b) -> Math.max(0, a + b));
        c.stock[Res.FUEL.ordinal()] += 600;
        c.broadcast("Распорядитель отдал пласт угля фракции «" + win.ru + "». «" + lose.ru + "» затаила обиду. +600 топлива.", ChatFormatting.GOLD);
        Life.log(c, "Спор за залежь: пласт достался «" + win.ru + "».");
        factionA = -1;
        end(p.serverLevel(), c, true);
    }

    // ------------------------------------------------------------------ бунт с баррикадами
    void riot(ServerLevel l, City c) {
        Faction worst = Faction.COMMUNE;
        double low = 101;
        for (Faction f : Faction.values()) { double t = c.soc.trust.getOrDefault(f, 50.0); if (c.soc.active.getOrDefault(f, false) && t < low) { low = t; worst = f; } }
        factionA = worst.ordinal();
        // баррикады поперёк улиц у площади
        for (int k = 0; k < 4; k++) {
            double a = k * Math.PI / 2 + 0.4;
            for (int w = -3; w <= 3; w++) {
                double r = 26;
                int x = (int) Math.floor(c.center.getX() + Math.cos(a) * r - Math.sin(a) * w), z = (int) Math.floor(c.center.getZ() + Math.sin(a) * r + Math.cos(a) * w);
                l.getChunk(x >> 4, z >> 4);
                int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                for (int h = 0; h < (Math.abs(w) % 2 == 0 ? 2 : 1); h++) {
                    BlockPos p = new BlockPos(x, y + h, z);
                    if (!l.getBlockState(p).isAir() && !l.getBlockState(p).is(Blocks.SNOW)) continue;
                    BlockState s = h == 0 ? (R.nextBoolean() ? Blocks.BARREL.defaultBlockState() : Blocks.SPRUCE_PLANKS.defaultBlockState()) : Blocks.SPRUCE_FENCE.defaultBlockState();
                    l.setBlock(p, s, 3);
                    placed.add(p.asLong() + "|-");
                }
            }
        }
        ServerPlayer st = c.steward == null ? null : l.getServer().getPlayerList().getPlayer(c.steward);
        if (st != null) Notes.send(st, Notes.Cat.COUNCIL, "Бунт фракции «" + worst.ru + "»! Переговоры — 60 теплоталонов, напряжение −25, доверие бунтующих +10. Стража — напряжение −15, доверие всех −5, бунтующих −12.",
                ChatFormatting.RED, "Переговоры|/city happen riot 0", "Стража|/city happen riot 1");
    }

    void riotTick(ServerLevel l, City c) {
        if (factionA < 0) return;
        if (l.getNearestPlayer(c.center.getX(), c.center.getY(), c.center.getZ(), 120, false) == null) return;
        var have = l.getEntitiesOfClass(Citizen.class, new net.minecraft.world.phys.AABB(c.center).inflate(80, 40, 80), x -> x.getTags().contains("frostcity_riot"));
        if (have.size() >= 14) return;
        Faction f = Faction.values()[factionA];
        for (int i = 0; i < 3; i++) {
            double a = (i % 4) * Math.PI / 2 + 0.4;
            Vec3 at = new Vec3(c.center.getX() + Math.cos(a) * 30, 0, c.center.getZ() + Math.sin(a) * 30);
            BlockPos s = People.street(l, c, at, 0, 6);
            if (s == null) continue;
            Citizen e = Reg.CITIZEN.get().create(l);
            if (e == null) continue;
            e.moveTo(s.getX() + 0.5, s.getY(), s.getZ() + 0.5, R.nextFloat() * 360, 0);
            e.setup(R.nextInt(People.SKINS), Citizen.PROTEST, f.ordinal());
            e.gather = Vec3.atBottomCenterOf(s);
            e.addTag("frostcity_riot");
            e.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(R.nextBoolean() ? Items.TORCH : Items.WOODEN_SHOVEL));
            if (R.nextFloat() < 0.4F) { e.setCustomName(Component.literal(R.nextBoolean() ? "Долой!" : "Хлеба и тепла!").withStyle(ChatFormatting.DARK_RED)); e.setCustomNameVisible(true); }
            l.addFreshEntity(e);
        }
    }

    public void riotAnswer(City c, ServerPlayer p, int how) {
        if (kind != Kind.RIOT) return;
        if (!c.canAct(p)) { City.say(p, "Отвечает распорядитель.", ChatFormatting.RED); return; }
        Faction f = factionA >= 0 ? Faction.values()[factionA] : null;
        if (how == 0) {
            if (c.stock[Res.HEATSTAMPS.ordinal()] < 60) { City.say(p, "Нужно 60 теплоталонов.", ChatFormatting.RED); return; }
            c.stock[Res.HEATSTAMPS.ordinal()] -= 60;
            c.soc.tension = Math.max(0, c.soc.tension - 25);
            if (f != null) c.soc.trust.merge(f, 10.0, (a, b) -> Math.min(100, a + b));
            c.broadcast("Распорядитель вышел к баррикадам и договорился. Баррикады разбирают.", ChatFormatting.GREEN);
            Life.log(c, "Бунт закончился переговорами.");
        } else {
            c.soc.tension = Math.max(0, c.soc.tension - 15);
            for (Faction x : Faction.values()) c.soc.trust.merge(x, -5.0, (a, b) -> Math.max(0, a + b));
            if (f != null) c.soc.trust.merge(f, -12.0, (a, b) -> Math.max(0, a + b));
            c.broadcast("Стража разобрала баррикады силой. Тихо — но город запомнит.", ChatFormatting.RED);
            Life.log(c, "Бунт подавлен стражей.");
        }
        end(p.serverLevel(), c, true);
    }

    // ------------------------------------------------------------------ Праздник огня
    void festivalTick(ServerLevel l, City c) {
        long tod = l.getDayTime() % 24000;
        if (tod > 12500 && tod < 23000 && R.nextFloat() < 0.35F) {
            double a = R.nextDouble() * Math.PI * 2;
            var fw = new net.minecraft.world.entity.projectile.FireworkRocketEntity(l, c.center.getX() + Math.cos(a) * 20, c.center.getY() + 2, c.center.getZ() + Math.sin(a) * 20, rocket());
            l.addFreshEntity(fw);
        }
        for (ServerPlayer p : l.players()) {
            if (p.distanceToSqr(c.center.getX(), p.getY(), c.center.getZ()) > 40 * 40) continue;
            if (p.getPersistentData().getLong("fc_fest") == lastFestival) continue;
            p.getPersistentData().putLong("fc_fest", lastFestival);
            ItemStack pie = new ItemStack(Items.PUMPKIN_PIE, 3);
            pie.setHoverName(Component.literal("Праздничный пирог").withStyle(ChatFormatting.GOLD));
            if (!p.getInventory().add(pie)) p.drop(pie, false);
            p.displayClientMessage(Component.literal("С праздником огня! Держи кусок общего пирога.").withStyle(ChatFormatting.GOLD), true);
        }
        if (R.nextFloat() < 0.05F) for (Faction f : Faction.values()) if (c.soc.active.getOrDefault(f, false) && People.state(f) == 0) { People.forceStart(l, c, f, 2); break; }
    }

    static ItemStack rocket() {
        ItemStack s = new ItemStack(Items.FIREWORK_ROCKET);
        CompoundTag fw = new CompoundTag();
        ListTag ex = new ListTag();
        CompoundTag e = new CompoundTag();
        e.putByte("Type", (byte) R.nextInt(3));
        int[][] cols = {{0xFFA040, 0xFFD27A}, {0xFF6040, 0xFFE0A0}, {0x7FE6E0, 0xFFFFFF}};
        int[] col = cols[R.nextInt(cols.length)];
        e.putIntArray("Colors", new int[]{col[0]});
        e.putIntArray("FadeColors", new int[]{col[1]});
        e.putBoolean("Trail", true);
        ex.add(e);
        fw.put("Explosions", ex);
        fw.putByte("Flight", (byte) 2);
        s.getOrCreateTag().put("Fireworks", fw);
        return s;
    }

    // ------------------------------------------------------------------ концовка и летопись
    public static void ending(ServerLevel l, City c) {
        var in = new com.frostcity.net.Net.Intro();
        String end = c.story.ending;
        double x = c.center.getX() + 0.5, y = c.center.getY(), z = c.center.getZ() + 0.5;
        in.slides.add(new String[]{"Белая мгла прошла", "Три месяца мороза, бурь и споров. Генератор Предела гудел каждый день — и вот небо светлеет."});
        in.slides.add(new String[]{"Что стало с городом", end});
        in.slides.add(new String[]{"Люди", "В Пределе живут " + Math.round(c.pop) + " человек. Летопись помнит " + c.life.journal.size() + " событий сезона."});
        in.shots.add(com.frostcity.net.Net.shotOf(new double[]{x + 80, y + 60, z + 80}, new double[]{x - 80, y + 50, z + 80}, new double[]{x, y + 20, z}, 18, "Предел", end));
        in.shots.add(com.frostcity.net.Net.shotOf(new double[]{x - 30, y + 20, z - 40}, new double[]{x + 30, y + 26, z - 40}, new double[]{x, y + 30, z}, 9, "Спасибо", "Спасибо всем, кто держал огонь. До встречи во втором сезоне."));
        in.endTitle = "Сезон окончен";
        StringBuilder sb = new StringBuilder(end).append("\n");
        var top = new ArrayList<>(c.merit.entrySet());
        top.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        sb.append("Лучшие жители: ");
        for (int i = 0; i < Math.min(5, top.size()); i++) sb.append(i > 0 ? ", " : "").append(c.soc.names.getOrDefault(top.get(i).getKey(), "?"));
        sb.append(".\nВ инвентаре — книга «Летопись Предела».");
        in.endText = sb.toString();
        for (ServerPlayer p : l.players()) {
            com.frostcity.net.Net.CH.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p), in);
            ItemStack book = chronicle(c);
            if (!p.getInventory().add(book)) p.drop(book, false);
        }
    }

    /** Книга «Летопись Предела»: итоги и все события сезона по неделям. */
    public static ItemStack chronicle(City c) {
        ItemStack b = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag t = b.getOrCreateTag();
        t.putString("title", "Летопись Предела");
        t.putString("author", "Город Стужи");
        ListTag pages = new ListTag();
        StringBuilder first = new StringBuilder("ЛЕТОПИСЬ ПРЕДЕЛА\n\nНедель: ").append(c.week).append("\nЖителей: ").append(Math.round(c.pop))
                .append("\nГлава: ").append(Story.CHAPTERS[Math.min(c.story.chapter, Story.CHAPTERS.length - 1)][1]).append("\n\n").append(c.story.ending.isEmpty() ? "Сезон ещё идёт." : c.story.ending);
        pages.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(first.toString()))));
        var top = new ArrayList<>(c.merit.entrySet());
        top.sort((a, b2) -> Double.compare(b2.getValue(), a.getValue()));
        StringBuilder tp = new StringBuilder("ЛУЧШИЕ ЖИТЕЛИ\n\n");
        for (int i = 0; i < Math.min(10, top.size()); i++) tp.append(i + 1).append(". ").append(c.soc.names.getOrDefault(top.get(i).getKey(), "?")).append(" — ").append(Math.round(top.get(i).getValue())).append("\n");
        pages.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(tp.toString()))));
        StringBuilder page = new StringBuilder();
        int last = -1;
        for (var e : c.life.journal) {
            String line = (e.week() != last ? "\nНЕДЕЛЯ " + e.week() + "\n" : "") + "• " + e.text() + "\n";
            last = e.week();
            if (page.length() + line.length() > 230) { pages.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(page.toString())))); page.setLength(0); }
            page.append(line);
            if (pages.size() >= 95) break;
        }
        if (page.length() > 0) pages.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(page.toString()))));
        t.put("pages", pages);
        return b;
    }

    // ------------------------------------------------------------------ сохранение
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("k", kind.name()); t.putLong("u", until); t.putLong("n", next);
        t.putLongArray("pts", points.stream().mapToLong(Long::longValue).toArray());
        ListTag pl = new ListTag();
        for (String s : placed) pl.add(StringTag.valueOf(s));
        t.put("placed", pl);
        t.putInt("pr", progress); t.putInt("nd", need); t.putInt("fa", factionA); t.putInt("fb", factionB);
        t.putLong("lf", lastFestival); t.putLong("lr", lastRiot);
        return t;
    }

    public void load(CompoundTag t) {
        try { kind = Kind.valueOf(t.getString("k")); } catch (Exception e) { kind = Kind.NONE; }
        until = t.getLong("u"); next = t.getLong("n");
        for (long v : t.getLongArray("pts")) points.add(v);
        for (Tag x : t.getList("placed", Tag.TAG_STRING)) placed.add(x.getAsString());
        progress = t.getInt("pr"); need = t.getInt("nd"); factionA = t.contains("fa") ? t.getInt("fa") : -1; factionB = t.contains("fb") ? t.getInt("fb") : -1;
        lastFestival = t.getLong("lf"); lastRiot = t.getLong("lr");
    }
}
