package com.frostcity.city;

import com.frostcity.Reg;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Город и районы (идеи 1–10): районы растут ввысь, ветшают без материалов, окна гаснут при нехватке тепла,
 * стройки идут в лесах с краном, по кругу ходит надземный трамвай, снос оставляет завал, облик новых
 * жилых кварталов — по сильнейшей фракции (инженеры / Очаг / Блюстители). Убежища и ветроломы — новые хабы (Hub).
 */
public final class Urban {
    static final Random R = new Random();

    /** Износ районов 0..100 (номер района → износ). */
    public final Map<Integer, Double> wear = new HashMap<>();
    public boolean tram;
    int cursor;

    // ================================================================== 6. облик по фракции
    /** Сильнейшая из «строительных» фракций задаёт облик нового жилого квартала. */
    static int styleFor(City c) {
        Faction[] f = {Faction.ENGINEERS, Faction.HEARTH, Faction.WARDENS};
        int best = 0;
        double bs = 0.12;
        for (int i = 0; i < 3; i++) {
            if (!c.soc.active.getOrDefault(f[i], false) || c.soc.trust.getOrDefault(f[i], 0.0) < 45) continue;
            double s = c.soc.share.getOrDefault(f[i], 0.0);
            if (s > bs) { bs = s; best = i + 1; }
        }
        return best;
    }

    // ================================================================== еженедельно: рост и износ
    public void weekly(City c, ServerLevel l) {
        // 1. район из трёх и больше клеток растёт: одна старая жилая клетка в неделю перестраивается выше
        for (City.District d : c.districts.values()) {
            if (d.type != DType.HOUSING || d.tiles.size() < 3) continue;
            if (wear.getOrDefault(d.id, 0.0) > 40) continue;
            for (long k : d.tiles) {
                City.Tile t = c.tiles.get(k);
                if (t == null || t.state != City.TState.BUILT || t.tall || t.hub != null) continue;
                t.tall = true;
                Builder.rebuild(l, c, t, DType.HOUSING);
                c.broadcast("Район «" + d.name + "» растёт: старые дома на клетке " + t.q + ":" + t.r + " перестраивают в высокие.", ChatFormatting.AQUA);
                Life.log(c, "Район «" + d.name + "» вырос ввысь.");
                break;
            }
            break;   // один район в неделю
        }
        // 2. износ: без материалов дома ветшают, при запасе — чинятся
        double mat = c.stock[Res.MATERIALS.ordinal()];
        for (City.District d : c.districts.values()) {
            if (d.type == DType.GENERATOR) continue;
            double w = wear.getOrDefault(d.id, 0.0);
            double need = 12 * d.tiles.size();
            if (mat >= need + 30) {
                if (w > 0) { c.stock[Res.MATERIALS.ordinal()] -= Math.min(need, w); mat -= Math.min(need, w); }
                w = Math.max(0, w - 15);
            } else w = Math.min(100, w + 9 + R.nextInt(5));
            double old = wear.getOrDefault(d.id, 0.0);
            if (old < 50 && w >= 50) c.broadcast("Район «" + d.name + "» ветшает: трещины, выбитые окна, часть квартала без света. Нужны материалы на ремонт.", ChatFormatting.GOLD);
            if (old >= 50 && w < 50) c.broadcast("Район «" + d.name + "» отремонтирован.", ChatFormatting.GREEN);
            wear.put(d.id, w);
        }
        c.setDirty();
    }

    public double avgWear(City c) {
        if (wear.isEmpty()) return 0;
        double s = 0;
        int n = 0;
        for (City.District d : c.districts.values()) { s += wear.getOrDefault(d.id, 0.0) * d.tiles.size(); n += d.tiles.size(); }
        return n == 0 ? 0 : s / n;
    }

    // ================================================================== тик: окна, рабочие, трамвай
    public void tick(City c, ServerLevel l) {
        long gt = l.getGameTime();
        if (!tram && c.prebuilt && gt % 200 == 0 && !Builder.busy()) { tram = true; buildTram(l, c); c.setDirty(); }
        if (gt % 8 == 0) windows(c, l);
    }

    // ------------------------------------------------------------------ 7. гаснущие окна
    /** Окна клетки: позиция → порог (0..1, при какой «темноте» окно гаснет). */
    static final Map<Long, List<long[]>> WIN = new HashMap<>();

    static void forget(City.Tile t) { WIN.remove(t.key()); }

    static List<long[]> windowsOf(ServerLevel l, City c, City.Tile t) {
        return WIN.computeIfAbsent(t.key(), k -> {
            List<long[]> out = new ArrayList<>();
            City.District d = c.districtOf(t);
            String name = t.hub != null ? "hub_" + t.hub.name().toLowerCase(java.util.Locale.ROOT) : d == null ? null : Tiles.nameFor(t, d.type);
            if (name == null) return out;
            Tiles.Template tp = Tiles.get(l.getServer(), name);
            Mirror[] m = Builder.mirrors(t);
            for (int i = 0; i < tp.size(); i++) {
                if (!tp.st[i].is(Reg.WARM_WINDOW.get())) continue;
                int x = Builder.wx(c, t, m[0] == Mirror.FRONT_BACK ? -tp.x[i] : tp.x[i]), z = Builder.wz(c, t, m[1] == Mirror.LEFT_RIGHT ? -tp.z[i] : tp.z[i]);
                int y = c.center.getY() + tp.y[i];
                long h = (x * 73856093L) ^ (y * 19349663L) ^ (z * 83492791L);
                out.add(new long[]{BlockPos.asLong(x, y, z), Math.floorMod(h, 1000)});
            }
            return out;
        });
    }

    /** Сколько окон клетки должно быть тёмным (0..1): нехватка тепла, нет угля, ветхость района, ночь Капитана. */
    double darkness(City c, City.Tile t) {
        double k = Math.max(0, (0.97 - c.heatRatio) / 0.45);
        if (c.stock[Res.FUEL.ordinal()] <= 0) k = Math.max(k, 0.85);
        City.District d = c.districtOf(t);
        if (d != null) k += Math.max(0, wear.getOrDefault(d.id, 0.0) - 45) / 70;
        return Math.max(0, Math.min(0.95, k));
    }

    public void windows(City c, ServerLevel l) {
        List<City.Tile> built = new ArrayList<>();
        for (City.Tile t : c.tiles.values()) if (t.state == City.TState.BUILT) built.add(t);
        if (built.isEmpty()) return;
        City.Tile t = built.get(Math.floorMod(cursor++, built.size()));
        if (!l.hasChunk((c.center.getX() + Hex.cx(t.q, t.r)) >> 4, (c.center.getZ() + Hex.cz(t.q, t.r)) >> 4)) return;
        double dark = darkness(c, t);
        for (long[] w : windowsOf(l, c, t)) {
            BlockPos p = BlockPos.of(w[0]);
            BlockState s = l.getBlockState(p);
            if (!s.is(Reg.WARM_WINDOW.get())) continue;
            boolean lit = w[1] / 1000.0 >= dark;
            if (s.getValue(com.frostcity.arch.Arch.Window.LIT) != lit) l.setBlock(p, s.setValue(com.frostcity.arch.Arch.Window.LIT, lit), 2);
        }
    }

    // ------------------------------------------------------------------ 10. живые стройки
    /** Леса вокруг будущих корпусов и башенный кран; рабочие — в People. */
    static void startBuild(City c, ServerLevel l, City.Tile t) {
        if (t.rubble) {
            t.rubble = false;
            c.stock[Res.PREFABS.ordinal()] += 30;
            c.broadcast("Завал на клетке " + t.q + ":" + t.r + " разобран: +30 префабов.", ChatFormatting.AQUA);
        }
        City.District d = c.districtOf(t);
        String name = t.hub != null ? "hub_" + t.hub.name().toLowerCase(java.util.Locale.ROOT) : Tiles.nameFor(t, t.pending == null ? (d == null ? DType.HOUSING : d.type) : t.pending);
        Tiles.Template tp = Tiles.get(l.getServer(), name);
        Mirror[] m = Builder.mirrors(t);
        // колонны лесов: верх каждой колонны шаблона, но через 3 блока и не выше 60% высоты
        Map<Long, Integer> top = new HashMap<>();
        for (int i = 0; i < tp.size(); i++) {
            if (tp.y[i] < 2 || tp.st[i].isAir()) continue;
            int x = m[0] == Mirror.FRONT_BACK ? -tp.x[i] : tp.x[i], z = m[1] == Mirror.LEFT_RIGHT ? -tp.z[i] : tp.z[i];
            if (Math.floorMod(x, 3) != 0 || Math.floorMod(z, 3) != 0) continue;
            top.merge(BlockPos.asLong(x, 0, z), tp.y[i], Math::max);
        }
        int y0 = c.center.getY();
        List<long[]> cols = new ArrayList<>();
        int maxH = 0, cx = 0, cz = 0;
        for (var e : top.entrySet()) {
            int x = BlockPos.getX(e.getKey()), z = BlockPos.getZ(e.getKey());
            int h = (int) (e.getValue() * 0.6);
            if (h < 3) continue;
            cols.add(new long[]{x, z, h});
            if (h > maxH) { maxH = h; cx = x; cz = z; }
        }
        final int fmax = maxH, fcx = cx, fcz = cz;
        Builder.enqueue((lv, b) -> {
            BlockState sc = Blocks.SCAFFOLDING.defaultBlockState();
            for (long[] col : cols) {
                int x = Builder.wx(c, t, (int) col[0]), z = Builder.wz(c, t, (int) col[1]);
                if (!Builder.mine(c, t, x, z)) continue;
                for (int y = 1; y <= col[2]; y++) if (lv.getBlockState(new BlockPos(x, y0 + y, z)).isAir()) lv.setBlock(new BlockPos(x, y0 + y, z), sc, 2);
            }
            if (fmax > 0) {
                int x = Builder.wx(c, t, fcx), z = Builder.wz(c, t, fcz);
                int h = fmax + 8;
                for (int y = 1; y <= h; y++) if (lv.getBlockState(new BlockPos(x, y0 + y, z)).isAir()) lv.setBlock(new BlockPos(x, y0 + y, z), sc, 2);
                for (int i = -3; i <= 9; i++) lv.setBlock(new BlockPos(x + i, y0 + h + 1, z), Blocks.YELLOW_TERRACOTTA.defaultBlockState(), 2);
                for (int y = h - 5; y <= h; y++) lv.setBlock(new BlockPos(x + 8, y0 + y, z), Blocks.CHAIN.defaultBlockState(), 2);
                lv.setBlock(new BlockPos(x - 3, y0 + h + 2, z), Blocks.YELLOW_TERRACOTTA.defaultBlockState(), 2);
            }
            return true;
        });
    }

    /** Перед тем как встанет постройка — убрать леса, кран и цепь. */
    static void unscaffold(City c, ServerLevel l, City.Tile t) {
        int y0 = c.center.getY();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int[] d : Hex.CELL) {
            int x = Builder.wx(c, t, d[0]), z = Builder.wz(c, t, d[1]);
            for (int y = y0 + 1; y < y0 + 72; y++) {
                BlockState s = l.getBlockState(p.set(x, y, z));
                if (s.is(Blocks.SCAFFOLDING) || s.is(Blocks.YELLOW_TERRACOTTA) || s.is(Blocks.CHAIN)) l.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
            }
            // кран мог вылезти стрелой на соседнюю клетку
            for (int i = 1; i <= 9; i++) {
                for (int y = y0 + 1; y < y0 + 72; y++) {
                    BlockState s = l.getBlockState(p.set(x + i, y, z));
                    if (s.is(Blocks.YELLOW_TERRACOTTA)) l.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
    }

    // ------------------------------------------------------------------ 5. завал после сноса
    public static void rubble(City c, ServerLevel l, City.Tile t) {
        t.rubble = true;
        int y0 = c.center.getY();
        BlockState[] bits = {Blocks.GRAVEL.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(), Blocks.BRICKS.defaultBlockState(),
                Blocks.CRACKED_STONE_BRICKS.defaultBlockState(), Blocks.SPRUCE_PLANKS.defaultBlockState(), Blocks.COBBLED_DEEPSLATE.defaultBlockState()};
        for (int[] d : Hex.CELL) {
            if (Hex.edge(d[0], d[1]) < 3.5) continue;
            double n = Math.sin(d[0] * 0.37) * Math.cos(d[1] * 0.29) + R.nextDouble() * 0.6;
            int h = n > 0.7 ? 2 : n > 0.25 ? 1 : 0;
            int x = Builder.wx(c, t, d[0]), z = Builder.wz(c, t, d[1]);
            for (int y = 1; y <= h; y++) l.setBlock(new BlockPos(x, y0 + y, z), bits[R.nextInt(bits.length)], 2);
            if (h > 0 && R.nextFloat() < 0.4F) l.setBlock(new BlockPos(x, y0 + h + 1, z), Blocks.SNOW.defaultBlockState(), 2);
        }
        c.broadcast("Снос окончен: на клетке " + t.q + ":" + t.r + " завал. Новая стройка разберёт его и вернёт часть префабов.", ChatFormatting.GRAY);
    }

    // ------------------------------------------------------------------ 3. надземный паровой трамвай
    public static final int TRAM_R = 51, TRAM_H = 26;

    /** Точки кольца (по 4-связности, чтобы рельсы смыкались). */
    public static List<int[]> tramPath() {
        List<int[]> pts = new ArrayList<>();
        int[] last = null;
        for (int i = 0; i <= 3600; i++) {
            double a = i * Math.PI * 2 / 3600;
            int x = (int) Math.round(Math.cos(a) * TRAM_R), z = (int) Math.round(Math.sin(a) * TRAM_R);
            if (last != null && last[0] == x && last[1] == z) continue;
            if (last != null && last[0] != x && last[1] != z) pts.add(new int[]{x, last[1]});
            if (!pts.isEmpty() && pts.get(0)[0] == x && pts.get(0)[1] == z) break;
            pts.add(new int[]{x, z});
            last = new int[]{x, z};
        }
        return pts;
    }

    static RailShape shape(int[] a, int[] b, int[] cc) {
        int ax = a[0] - b[0], az = a[1] - b[1], cx = cc[0] - b[0], cz = cc[1] - b[1];
        boolean n = az < 0 || cz < 0, s = az > 0 || cz > 0, e = ax > 0 || cx > 0, w = ax < 0 || cx < 0;
        if (n && s) return RailShape.NORTH_SOUTH;
        if (e && w) return RailShape.EAST_WEST;
        if (s && e) return RailShape.SOUTH_EAST;
        if (s && w) return RailShape.SOUTH_WEST;
        if (n && w) return RailShape.NORTH_WEST;
        return RailShape.NORTH_EAST;
    }

    static void buildTram(ServerLevel l, City c) {
        List<int[]> pts = tramPath();
        int n = pts.size();
        int y = c.center.getY() + TRAM_H;
        int ox = c.center.getX(), oz = c.center.getZ();
        int[] i = {0};
        Builder.enqueue((lv, b) -> {
            while (i[0] < n && b[0] > 0) {
                int k = i[0]++;
                int[] p = pts.get(k), prev = pts.get((k - 1 + n) % n), next = pts.get((k + 1) % n);
                int x = ox + p[0], z = oz + p[1];
                // просвет над путём (сквозь крыши), настил, путь
                for (int dy = 0; dy < 4; dy++)
                    for (int d = -1; d <= 1; d++) {
                        lv.setBlock(new BlockPos(x + d, y + dy, z), Blocks.AIR.defaultBlockState(), 2);
                        lv.setBlock(new BlockPos(x, y + dy, z + d), Blocks.AIR.defaultBlockState(), 2);
                    }
                for (int d = -1; d <= 1; d++) {
                    lv.setBlock(new BlockPos(x + d, y - 1, z), Reg.RIVETED_PLATE.get().defaultBlockState(), 2);
                    lv.setBlock(new BlockPos(x, y - 1, z + d), Reg.RIVETED_PLATE.get().defaultBlockState(), 2);
                }
                RailShape sh = shape(prev, p, next);
                boolean straight = sh == RailShape.NORTH_SOUTH || sh == RailShape.EAST_WEST;
                if (straight && k % 6 == 0) {
                    lv.setBlock(new BlockPos(x, y - 1, z), Blocks.REDSTONE_BLOCK.defaultBlockState(), 2);
                    lv.setBlock(new BlockPos(x, y, z), Blocks.POWERED_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE, sh).setValue(PoweredRailBlock.POWERED, true), 2);
                } else lv.setBlock(new BlockPos(x, y, z), Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, sh), 2);
                // опоры
                if (k % 14 == 0) pillar(lv, x, y - 2, z, c.center.getY());
                b[0] -= 40;
            }
            if (i[0] < n) return false;
            stations(lv, c, pts, y);
            return true;
        });
    }

    static void pillar(ServerLevel l, int x, int top, int z, int floor) {
        for (int yy = top; yy > floor - 2; yy--) {
            BlockPos p = new BlockPos(x, yy, z);
            BlockState s = l.getBlockState(p);
            if (yy <= floor && !s.isAir() && !s.canBeReplaced()) break;
            if (s.isAir() || s.canBeReplaced() || s.is(Blocks.SNOW)) l.setBlock(p, Blocks.POLISHED_BLACKSTONE_WALL.defaultBlockState(), 2);
        }
    }

    /** Шесть станций по главным проспектам: лестница с улицы на платформу, фонарь, вагон. */
    static void stations(ServerLevel l, City c, List<int[]> pts, int y) {
        int y0 = c.center.getY();
        for (int k = 0; k < 6; k++) {
            double a = Math.atan2(17, 30) + Math.PI / 3 * k + Math.PI / 6;   // между проспектами — по улицам
            int[] best = pts.get(0);
            double bd = 1e9;
            for (int[] p : pts) {
                double d = Math.abs(Math.atan2(p[1], p[0]) - a);
                d = Math.min(d, Math.PI * 2 - d);
                if (d < bd) { bd = d; best = p; }
            }
            // наружу по оси, ближайшей к радиусу
            int ax = Math.abs(best[0]) >= Math.abs(best[1]) ? Integer.signum(best[0]) : 0, az = ax == 0 ? Integer.signum(best[1]) : 0;
            int x = c.center.getX() + best[0], z = c.center.getZ() + best[1];
            // платформа
            for (int s = 1; s <= 2; s++)
                for (int d = -2; d <= 2; d++) {
                    int px = x + ax * s + (az != 0 ? d : 0), pz = z + az * s + (ax != 0 ? d : 0);
                    l.setBlock(new BlockPos(px, y - 1, pz), Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
                    for (int h = 0; h < 3; h++) l.setBlock(new BlockPos(px, y + h, pz), Blocks.AIR.defaultBlockState(), 2);
                }
            // колонна с лестницей
            int lx = x + ax * 3, lz = z + az * 3, wx = x + ax * 4, wz = z + az * 4;
            Direction face = ax > 0 ? Direction.WEST : ax < 0 ? Direction.EAST : az > 0 ? Direction.NORTH : Direction.SOUTH;
            for (int yy = y + 1; yy > y0; yy--) {
                l.setBlock(new BlockPos(wx, yy, wz), Blocks.STONE_BRICKS.defaultBlockState(), 2);
                if (yy <= y) l.setBlock(new BlockPos(lx, yy, lz), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, face), 2);
            }
            l.setBlock(new BlockPos(wx, y + 2, wz), Reg.GAS_LAMP.get().defaultBlockState(), 2);
            // вагон
            Minecart cart = EntityType.MINECART.create(l);
            if (cart != null) {
                cart.moveTo(x + 0.5, y + 0.1, z + 0.5, 0, 0);
                cart.setCustomName(net.minecraft.network.chat.Component.literal("Трамвай"));
                l.addFreshEntity(cart);
            }
        }
        c.broadcast("Над улицами пошёл паровой трамвай: кольцо между первым и вторым кругом районов, шесть станций с лестницами.", ChatFormatting.AQUA);
    }

    // ================================================================== сохранение
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        CompoundTag w = new CompoundTag();
        for (var e : wear.entrySet()) w.putDouble(String.valueOf(e.getKey()), e.getValue());
        t.put("wear", w);
        t.putBoolean("tram", tram);
        return t;
    }

    public void load(CompoundTag t) {
        wear.clear();
        CompoundTag w = t.getCompound("wear");
        for (String k : w.getAllKeys()) try { wear.put(Integer.parseInt(k), w.getDouble(k)); } catch (Exception ignored) {}
        tram = t.getBoolean("tram");
    }
}
