package com.frostcity.city;

import com.frostcity.Reg;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Работы в мире: выравнивание и заморозка клеток при основании, ледолом (лёд снимается столбами от города наружу),
 * стройка (постройка растёт снизу вверх по мере готовности), снос. Бюджет блоков на тик — чтобы сервер не вставал.
 */
public final class Builder {
    private Builder() {}

    public static int BUDGET = 3000;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** Разовые задачи (основание): каждая — шаг с бюджетом, true — готово. */
    interface Task { boolean step(ServerLevel l, int[] budget); }

    private static final Deque<Task> QUEUE = new ArrayDeque<>();
    /** Сколько уже сделано по клетке в текущей работе (не хранится: после перезапуска работа повторится — это безопасно). */
    private static final Map<Long, Integer> DONE = new HashMap<>();

    public static boolean busy() { return !QUEUE.isEmpty(); }

    static void enqueue(Task t) { QUEUE.add(t); }

    /** Сразу растопить лёд клетки (для съёмки и админа). */
    public static void breakNow(ServerLevel l, City c, City.Tile t) {
        DONE.remove(t.key());
        int[] b = {Integer.MAX_VALUE};
        breakTo(l, c, t, 1, b);
        DONE.remove(t.key());
        ORDER.remove(t.key());
    }

    /** Перестроить готовую клетку другим шаблоном (район вырос ввысь): расчистить и поставить заново. */
    static void rebuild(ServerLevel l, City c, City.Tile t, DType type) {
        DONE.remove(t.key());
        int[] phase = {0};
        QUEUE.add((lv, b) -> {
            if (phase[0] == 0) {
                if (!clearTo(lv, c, t, 1, b)) return false;
                DONE.remove(t.key());
                phase[0] = 1;
            }
            if (!buildTo(lv, c, t, type, 1, b)) return false;
            DONE.remove(t.key());
            Signs.update(lv, c, t);
            com.frostcity.net.Net.sendSmoke(lv, c, null);
            Urban.forget(t);
            return true;
        });
    }

    public static void reset() { QUEUE.clear(); DONE.clear(); }

    // ------------------------------------------------------------------ координаты
    static int wx(City c, City.Tile t, int dx) { return c.center.getX() + Hex.cx(t.q, t.r) + dx; }

    static int wz(City c, City.Tile t, int dz) { return c.center.getZ() + Hex.cz(t.q, t.r) + dz; }

    static boolean mine(City c, City.Tile t, int x, int z) {
        return Hex.at(x - c.center.getX(), z - c.center.getZ()) == t.key();
    }

    static void set(net.minecraft.world.level.LevelAccessor l, int x, int y, int z, BlockState s) {
        BlockPos p = new BlockPos(x, y, z);
        if (l.getBlockState(p) != s) l.setBlock(p, s, FLAGS);
    }

    // ------------------------------------------------------------------ основание
    public static void foundWorld(ServerLevel l, City c) {
        reset();
        List<City.Tile> order = new ArrayList<>(c.tiles.values());
        order.sort(Comparator.comparingInt(t -> Hex.dist(t.q, t.r)));
        if (c.prebuilt) {
            // мир «Город Стужи»: клетки уже поставлены генерацией мира — только знаки залежей, таблички и руда
            for (City.Tile t : order) {
                t.prepared = true;
                if (t.state == City.TState.BUILT) {
                    City.District dd = c.districtOf(t);
                    if (dd != null) registerOres(l, c, t, dd.type);
                }
            }
            QUEUE.add((lv, b) -> {
                for (City.Tile t : order) {
                    if (t.state == City.TState.ICE) depositMark(lv, c, t);
                    if (t.state == City.TState.BUILT) Signs.update(lv, c, t);
                }
                return true;
            });
            return;
        }
        for (City.Tile t : order) queuePrepare(c, t);
    }

    /** Верхушки труб во всех постройках города (x, y, z, 1 — заводская труба / 0 — печная) — для дыма, видного издалека. */
    public static java.util.List<long[]> stacks(ServerLevel l, City c) {
        java.util.List<long[]> out = new ArrayList<>();
        for (City.Tile t : c.tiles.values()) {
            if (t.state != City.TState.BUILT) continue;
            String name;
            if (t.hub != null) continue;
            City.District d = c.districtOf(t);
            if (d == null) continue;
            name = Tiles.nameFor(t, d.type);
            Tiles.Template tp = Tiles.get(l.getServer(), name);
            Mirror[] m = mirrors(t);
            int n = 0;
            for (int i = 0; i < tp.size(); i++) {
                BlockState s = tp.st[i];
                boolean big = s.is(com.frostcity.Reg.SMOKESTACK.get()), small = s.is(com.frostcity.Reg.CHIMNEY.get());
                if (!(big || small) || !s.getValue(com.frostcity.arch.Arch.Chimney.TOP)) continue;
                if (small && (n++ % 3) != 0) continue;           // печных труб много — дымит каждая третья
                int x = wx(c, t, m[0] == Mirror.FRONT_BACK ? -tp.x[i] : tp.x[i]), z = wz(c, t, m[1] == Mirror.LEFT_RIGHT ? -tp.z[i] : tp.z[i]);
                if (!mine(c, t, x, z)) continue;
                out.add(new long[]{x, c.center.getY() + tp.y[i], z, big ? 1 : 0});
            }
        }
        return out;
    }

    /** Руда в постройке (шахта): запомнить позиции для «отрастания». */
    static void registerOres(ServerLevel l, City c, City.Tile t, DType type) {
        if (t.hub != null || type != DType.EXTRACTION) return;
        Tiles.Template tp = Tiles.get(l.getServer(), Tiles.nameFor(t, type));
        Mirror[] m = mirrors(t);
        for (int i = 0; i < tp.size(); i++) {
            BlockState s = tp.st[i];
            if (!(s.is(Blocks.COAL_ORE) || s.is(Blocks.IRON_ORE) || s.is(Blocks.DEEPSLATE_COAL_ORE))) continue;
            int x = wx(c, t, m[0] == Mirror.FRONT_BACK ? -tp.x[i] : tp.x[i]), z = wz(c, t, m[1] == Mirror.LEFT_RIGHT ? -tp.z[i] : tp.z[i]);
            if (mine(c, t, x, z)) c.eco.ores.add(new BlockPos(x, c.center.getY() + tp.y[i], z).asLong());
        }
    }

    /** После перезапуска: доделать подготовку клеток, если сервер выключили посреди основания. */
    public static void resume(ServerLevel l, City c) {
        if (!c.founded) return;
        for (City.Tile t : c.tiles.values()) if (!t.prepared) queuePrepare(c, t);
    }

    private static void queuePrepare(City c, City.Tile t) {
        int[] i = {0};
        QUEUE.add((l, b) -> {
            int y0 = c.center.getY();
            Random rnd = new Random(t.key() * 31 + 7);
            while (i[0] < Hex.CELL.size() && b[0] > 0) {
                int[] d = Hex.CELL.get(i[0]++);
                int x = wx(c, t, d[0]), z = wz(c, t, d[1]);
                if (!mine(c, t, x, z)) continue;
                b[0] -= flatten(l, x, y0, z);
                if (t.state == City.TState.ICE || t.state == City.TState.BREAKING) b[0] -= crust(l, x, y0, z, d[0], d[1], rnd);
                else set(l, x, y0, z, Blocks.SNOW_BLOCK.defaultBlockState());
            }
            if (i[0] < Hex.CELL.size()) return false;
            if (t.state == City.TState.ICE) depositMark(l, c, t);
            if (t.state == City.TState.BUILT) {
                City.District dd = c.districtOf(t);
                if (dd != null) { placeAll(l, c, t, dd.type); Signs.update(l, c, t); com.frostcity.net.Net.sendSmoke(l, c, null); }
            }
            t.prepared = true;
            c.setDirty();
            return true;
        });
    }

    /** Выровнять столб: выше y0 — пусто, на y0 — земля, ниже — подсыпка камнем до грунта. */
    static int flatten(ServerLevel l, int x, int y0, int z) {
        int n = 0;
        int top = l.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        for (int y = Math.min(top, y0 + 64); y > y0; y--) {
            BlockPos p = new BlockPos(x, y, z);
            if (!l.getBlockState(p).isAir()) { l.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS); n++; }
        }
        for (int y = y0 - 1; y > y0 - 12; y--) {
            BlockPos p = new BlockPos(x, y, z);
            BlockState s = l.getBlockState(p);
            if (s.isAir() || s.canBeReplaced() || !s.getFluidState().isEmpty()) { l.setBlock(p, Blocks.STONE.defaultBlockState(), FLAGS); n++; }
            else break;
        }
        return n + 1;
    }

    /** Ледяной панцирь клетки: торосы у краёв, вековой лёд внизу, снег сверху. */
    public static int crust(net.minecraft.world.level.LevelAccessor l, int x, int y0, int z, int dx, int dz, Random rnd) {
        double e = Hex.edge(dx, dz);
        double h = 2.2 + 1.6 * (Math.sin(x * 0.23 + z * 0.07) * Math.cos(z * 0.19 - x * 0.05) + 1)
                + (e < 2.5 ? (2.5 - e) * 0.6 : 0) + (rnd.nextFloat() < 0.04 ? 2 + rnd.nextInt(3) : 0);
        int top = y0 + (int) Math.round(h);
        set(l, x, y0, z, Reg.FROZEN_CRUST.get().defaultBlockState());
        for (int y = y0 + 1; y <= top; y++) {
            BlockState s;
            if (y == top) {
                float f = rnd.nextFloat();
                s = f < 0.45F ? Blocks.SNOW_BLOCK.defaultBlockState() : f < 0.8F ? Blocks.PACKED_ICE.defaultBlockState()
                        : f < 0.9F ? Blocks.BLUE_ICE.defaultBlockState() : Reg.FROZEN_CRUST.get().defaultBlockState();
            } else s = Reg.FROZEN_CRUST.get().defaultBlockState();
            set(l, x, y, z, s);
        }
        if (rnd.nextFloat() < 0.55F)
            set(l, x, top + 1, z, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 1 + rnd.nextInt(3)));
        return top - y0 + 2;
    }

    /** Знак залежи на льду: что под ним видно издалека. */
    static void depositMark(ServerLevel l, City c, City.Tile t) {
        if (t.dep == Dep.NONE) return;
        int x0 = wx(c, t, 0), z0 = wz(c, t, 0);
        int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x0, z0);
        Random rnd = new Random(t.key());
        BlockState[] mats = switch (t.dep) {
            case COAL -> new BlockState[]{Blocks.COAL_ORE.defaultBlockState(), Blocks.COAL_BLOCK.defaultBlockState(), Blocks.DEEPSLATE_COAL_ORE.defaultBlockState()};
            case OIL -> new BlockState[]{Blocks.BLACK_CONCRETE.defaultBlockState(), Blocks.TUFF.defaultBlockState(), Blocks.BLACKSTONE.defaultBlockState()};
            case MATERIALS -> new BlockState[]{Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(), Blocks.EXPOSED_COPPER.defaultBlockState(), Blocks.IRON_BLOCK.defaultBlockState()};
            case PREFABS -> new BlockState[]{Blocks.BRICKS.defaultBlockState(), Blocks.CRACKED_STONE_BRICKS.defaultBlockState(), Blocks.MUD_BRICKS.defaultBlockState()};
            case CORES -> new BlockState[]{Blocks.POLISHED_DEEPSLATE.defaultBlockState(), Blocks.SEA_LANTERN.defaultBlockState(), Blocks.OXIDIZED_COPPER.defaultBlockState()};
            default -> new BlockState[]{Blocks.STONE.defaultBlockState()};
        };
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++) {
                double r = Math.hypot(dx, dz);
                if (r > 3.3) continue;
                int h = (int) Math.round((3.3 - r) * (t.dep == Dep.PREFABS ? 1.6 : 0.9));
                int gy = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x0 + dx, z0 + dz);
                for (int k = 0; k < h; k++) set(l, x0 + dx, gy + k, z0 + dz, mats[rnd.nextInt(mats.length)]);
            }
        // веха с фонарём
        int py = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x0 + 4, z0);
        for (int k = 0; k < 4; k++) set(l, x0 + 4, py + k, z0, Blocks.DARK_OAK_FENCE.defaultBlockState());
        set(l, x0 + 4, py + 4, z0, Blocks.LANTERN.defaultBlockState());
    }

    // ------------------------------------------------------------------ работы по клеткам (каждый тик)
    public static void work(ServerLevel l, City c) {
        int[] b = {BUDGET};
        while (!QUEUE.isEmpty() && b[0] > 0) {
            if (QUEUE.peek().step(l, b)) QUEUE.poll();
        }
        if (b[0] <= 0) return;
        for (City.Tile t : c.tiles.values()) {
            if (b[0] <= 0) break;
            switch (t.state) {
                case BREAKING -> breakTo(l, c, t, t.progress, b);
                case BUILDING -> { if (t.pending != null || t.hub != null) buildTo(l, c, t, t.pending, t.progress, b); }
                case DEMOLISH -> clearTo(l, c, t, t.progress, b);
                default -> {}
            }
        }
    }

    private static List<int[]> breakOrder(City c, City.Tile t) {
        List<int[]> cols = new ArrayList<>(Hex.CELL);
        int cx = Hex.cx(t.q, t.r), cz = Hex.cz(t.q, t.r);
        cols.sort(Comparator.comparingDouble(d -> Math.hypot(cx + d[0], cz + d[1]) + ((d[0] * 7 + d[1] * 13) & 3)));
        return cols;
    }

    private static final Map<Long, List<int[]>> ORDER = new HashMap<>();

    /** Ледолом: снять лёд с доли p столбов (ближние к городу первыми). true — всё снято. */
    static boolean breakTo(ServerLevel l, City c, City.Tile t, double p, int[] b) {
        List<int[]> cols = ORDER.computeIfAbsent(t.key(), k -> breakOrder(c, t));
        int target = (int) Math.min(cols.size(), Math.ceil(p * cols.size()));
        int done = DONE.getOrDefault(t.key(), 0);
        int y0 = c.center.getY();
        Random rnd = new Random(t.key() + done);
        while (done < target && b[0] > 0) {
            int[] d = cols.get(done++);
            int x = wx(c, t, d[0]), z = wz(c, t, d[1]);
            if (!mine(c, t, x, z)) continue;
            for (int y = y0 + 14; y > y0; y--) set(l, x, y, z, Blocks.AIR.defaultBlockState());
            set(l, x, y0, z, rnd.nextFloat() < 0.75F ? Blocks.SNOW_BLOCK.defaultBlockState() : Blocks.GRAVEL.defaultBlockState());
            if (rnd.nextFloat() < 0.3F) set(l, x, y0 + 1, z, Blocks.SNOW.defaultBlockState());
            b[0] -= 16;
        }
        DONE.put(t.key(), done);
        return done >= cols.size();
    }

    static boolean breakDone(ServerLevel l, City c, City.Tile t) {
        int[] b = {BUDGET};
        boolean ok = breakTo(l, c, t, 1, b);
        if (ok) { DONE.remove(t.key()); ORDER.remove(t.key()); }
        return ok;
    }

    static Mirror[] mirrors(City.Tile t) {
        return new Mirror[]{(t.variant & 16) != 0 ? Mirror.FRONT_BACK : Mirror.NONE, (t.variant & 32) != 0 ? Mirror.LEFT_RIGHT : Mirror.NONE};
    }

    /** Поставить первые p·N блоков постройки (снизу вверх). */
    static boolean buildTo(ServerLevel l, City c, City.Tile t, DType type, double p, int[] b) {
        Tiles.Template tp = Tiles.get(l.getServer(), t.hub != null ? "hub_" + t.hub.name().toLowerCase(java.util.Locale.ROOT) : Tiles.nameFor(t, type));
        int n = tp.size();
        int target = (int) Math.min(n, Math.ceil(p * n));
        int done = DONE.getOrDefault(t.key(), 0);
        Mirror[] m = mirrors(t);
        int y0 = c.center.getY();
        while (done < target && b[0] > 0) {
            int i = done++;
            int dx = m[0] == Mirror.FRONT_BACK ? -tp.x[i] : tp.x[i];
            int dz = m[1] == Mirror.LEFT_RIGHT ? -tp.z[i] : tp.z[i];
            int x = wx(c, t, dx), z = wz(c, t, dz);
            if (!mine(c, t, x, z)) continue;
            BlockState s = tp.st[i].mirror(m[0]).mirror(m[1]);
            set(l, x, y0 + tp.y[i], z, s);
            if (s.is(Blocks.COAL_ORE) || s.is(Blocks.IRON_ORE) || s.is(Blocks.DEEPSLATE_COAL_ORE)) c.eco.ores.add(new BlockPos(x, y0 + tp.y[i], z).asLong());
            b[0]--;
        }
        DONE.put(t.key(), done);
        return done >= n;
    }

    static boolean buildDone(ServerLevel l, City c, City.Tile t) {
        int[] b = {BUDGET * 4};
        if (!DONE.containsKey(t.key())) Urban.unscaffold(c, l, t);   // леса и кран убрать перед последним этапом
        DType type = t.pending == null ? DType.HOUSING : t.pending;
        boolean ok = buildTo(l, c, t, type, 1, b);
        if (ok) DONE.remove(t.key());
        return ok;
    }

    /** Сразу поставить всю постройку (стартовые районы при основании). */
    static void placeAll(ServerLevel l, City c, City.Tile t, DType type) {
        DONE.remove(t.key());
        int[] b = {Integer.MAX_VALUE};
        buildTo(l, c, t, type, 1, b);
        DONE.remove(t.key());
    }

    static boolean clearTo(ServerLevel l, City c, City.Tile t, double p, int[] b) {
        List<int[]> cols = Hex.CELL;
        int target = (int) Math.min(cols.size(), Math.ceil(p * cols.size()));
        int done = DONE.getOrDefault(t.key(), 0);
        int y0 = c.center.getY();
        while (done < target && b[0] > 0) {
            int[] d = cols.get(done++);
            int x = wx(c, t, d[0]), z = wz(c, t, d[1]);
            if (!mine(c, t, x, z)) continue;
            for (int y = y0 + 50; y > y0; y--) set(l, x, y, z, Blocks.AIR.defaultBlockState());
            set(l, x, y0, z, Blocks.SNOW_BLOCK.defaultBlockState());
            b[0] -= 50;
        }
        DONE.put(t.key(), done);
        return done >= cols.size();
    }

    static boolean demolishDone(ServerLevel l, City c, City.Tile t) {
        int[] b = {BUDGET * 4};
        boolean ok = clearTo(l, c, t, 1, b);
        if (ok) DONE.remove(t.key());
        return ok;
    }

    // ------------------------------------------------------------------ места Пустоши
    /** Поставить шаблон по имени в мир на уровне земли (колонии и прочее). */
    public static void placeNamed(ServerLevel l, String name, int x, int z) {
        Tiles.Template tp = Tiles.get(l.getServer(), name);
        int[] i = {0};
        int[] base = {Integer.MIN_VALUE};
        QUEUE.add((lv, b) -> {
            if (base[0] == Integer.MIN_VALUE) {
                for (int cx = (x - 16) >> 4; cx <= (x + 16) >> 4; cx++) for (int cz = (z - 16) >> 4; cz <= (z + 16) >> 4; cz++) lv.getChunk(cx, cz);
                base[0] = lv.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
            }
            while (i[0] < tp.size() && b[0] > 0) {
                int k = i[0]++;
                BlockPos p = new BlockPos(x + tp.x[k], base[0] + tp.y[k], z + tp.z[k]);
                lv.setBlock(p, tp.st[k], FLAGS);
                if (tp.y[k] == 0) for (int d = 1; d < 8; d++) {
                    BlockPos q = p.below(d);
                    BlockState under = lv.getBlockState(q);
                    if (under.isAir() || under.canBeReplaced()) lv.setBlock(q, Blocks.PACKED_ICE.defaultBlockState(), FLAGS); else break;
                }
                b[0]--;
            }
            return i[0] >= tp.size();
        });
    }

    /** Поставить постройку места в мире (на уровне земли) и наполнить ящики добычей. */
    public static void placeSite(ServerLevel l, City c, Wastes.Site s, boolean relicsOnly) {
        Tiles.Template tp = Tiles.get(l.getServer(), s.kind.tile);
        int[] i = {0};
        int[] base = {Integer.MIN_VALUE};
        QUEUE.add((lv, b) -> {
            if (base[0] == Integer.MIN_VALUE) {
                // чанк места мог быть не загружен — тогда высота «дна мира»; грузим чанки вокруг места
                for (int cx = (s.x - 27) >> 4; cx <= (s.x + 27) >> 4; cx++)
                    for (int cz = (s.z - 27) >> 4; cz <= (s.z + 27) >> 4; cz++) lv.getChunk(cx, cz);
                if (s.y != 0 && s.y > lv.getMinBuildHeight() + 2) base[0] = s.y;
                else if (relicsOnly) {   // место уже стоит: земля — самая низкая точка по краю
                    int m = Integer.MAX_VALUE;
                    for (int a = 0; a < 8; a++) m = Math.min(m, lv.getHeight(Heightmap.Types.WORLD_SURFACE, s.x + (int) (Math.cos(a * 0.785) * 8), s.z + (int) (Math.sin(a * 0.785) * 8)));
                    base[0] = m - 1;
                } else {
                    // на склоне место выглядит плохо: ищем рядом самую ровную площадку
                    int bx = s.x, bz = s.z, best = Integer.MAX_VALUE;
                    for (int k = 0; k < 24; k++) {
                        double a = k * 2.39996, r = k == 0 ? 0 : 10 + k * 3;
                        int x = s.x + (int) (Math.cos(a) * r), z = s.z + (int) (Math.sin(a) * r);
                        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
                        for (int q = 0; q < 8; q++) {
                            int h = lv.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + (int) (Math.cos(q * 0.785) * 18), z + (int) (Math.sin(q * 0.785) * 18));
                            lo = Math.min(lo, h); hi = Math.max(hi, h);
                        }
                        int score = (hi - lo) * 10 + (int) r / 4;
                        if (score < best) { best = score; bx = x; bz = z; }
                    }
                    s.x = bx; s.z = bz;
                    for (int cx = (s.x - 27) >> 4; cx <= (s.x + 27) >> 4; cx++)
                        for (int cz = (s.z - 27) >> 4; cz <= (s.z + 27) >> 4; cz++) lv.getChunk(cx, cz);
                    base[0] = lv.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, s.x, s.z) - 1;
                    c.setDirty();
                }
                s.y = base[0];
                if (!relicsOnly) {
                    // площадка: над землёй места — пусто (сугробы, деревья, склон срезаем), под ней — плотный снег
                    int y00 = base[0];
                    java.util.Set<Long> cols = new java.util.HashSet<>();
                    for (int k = 0; k < tp.size(); k++) if (tp.y[k] == 0) cols.add(BlockPos.asLong(s.x + tp.x[k], 0, s.z + tp.z[k]));
                    BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
                    for (long col : cols) {
                        int x = BlockPos.getX(col), z = BlockPos.getZ(col);
                        for (int y = y00 + 1; y < y00 + 34; y++) if (!lv.getBlockState(m.set(x, y, z)).isAir()) lv.setBlock(m, Blocks.AIR.defaultBlockState(), FLAGS);
                        for (int y = y00 - 1; y > y00 - 30; y--) {
                            BlockState under = lv.getBlockState(m.set(x, y, z));
                            if (under.isAir() || under.canBeReplaced()) lv.setBlock(m, (y00 - y) < 3 ? Blocks.SNOW_BLOCK.defaultBlockState() : Blocks.PACKED_ICE.defaultBlockState(), FLAGS);
                            else break;
                        }
                    }
                }
            }
            int y0 = base[0];
            while (i[0] < tp.size() && b[0] > 0) {
                int k = i[0]++;
                BlockPos p = new BlockPos(s.x + tp.x[k], y0 + tp.y[k], s.z + tp.z[k]);
                boolean relic = tp.st[k].getBlock() instanceof com.frostcity.block.RelicBlock;
                if (relic) { s.relics.add(p.asLong()); s.relicKind.add(tp.st[k].getValue(com.frostcity.block.RelicBlock.KIND)); c.setDirty(); }
                else if (relicsOnly) continue;
                lv.setBlock(p, tp.st[k], FLAGS);
                if (tp.y[k] == 0) for (int d = 1; d < 8; d++) {
                    BlockPos q = p.below(d);
                    BlockState under = lv.getBlockState(q);
                    if (under.isAir() || under.canBeReplaced()) lv.setBlock(q, Blocks.PACKED_ICE.defaultBlockState(), FLAGS); else break;
                }
                if (tp.st[k].getBlock() instanceof net.minecraft.world.level.block.ChestBlock) loot(lv, p, s.kind, new Random(s.id * 31L + k));
                b[0]--;
            }
            return i[0] >= tp.size();
        });
    }

    static void loot(ServerLevel l, BlockPos p, Wastes.Kind kind, Random r) {
        if (!(l.getBlockEntity(p) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest)) return;
        java.util.List<net.minecraft.world.item.ItemStack> items = new java.util.ArrayList<>();
        switch (kind) {
            case WRECK -> { items.add(st(net.minecraft.world.item.Items.COAL, 16 + r.nextInt(24))); items.add(st(net.minecraft.world.item.Items.IRON_INGOT, 4 + r.nextInt(8))); items.add(st(net.minecraft.world.item.Items.SPRUCE_PLANKS, 16 + r.nextInt(32))); }
            case AIRSHIP -> { items.add(st(net.minecraft.world.item.Items.COPPER_INGOT, 8 + r.nextInt(16))); items.add(st(net.minecraft.world.item.Items.IRON_INGOT, 6 + r.nextInt(10))); items.add(st(Reg.HEATSTAMP.get(), 5 + r.nextInt(8))); }
            case SETTLEMENT -> { items.add(st(net.minecraft.world.item.Items.BREAD, 8 + r.nextInt(12))); items.add(st(net.minecraft.world.item.Items.LEATHER_CHESTPLATE, 1)); items.add(st(net.minecraft.world.item.Items.POTATO, 10 + r.nextInt(20))); }
            case MINE -> { items.add(st(net.minecraft.world.item.Items.COAL, 32 + r.nextInt(32))); items.add(st(net.minecraft.world.item.Items.IRON_PICKAXE, 1)); }
            case OIL -> { items.add(st(net.minecraft.world.item.Items.COAL_BLOCK, 2 + r.nextInt(4))); items.add(st(net.minecraft.world.item.Items.IRON_INGOT, 4)); }
            case RUINS -> { items.add(st(net.minecraft.world.item.Items.BRICKS, 16 + r.nextInt(32))); items.add(st(net.minecraft.world.item.Items.IRON_INGOT, 8 + r.nextInt(8))); items.add(st(Reg.HEATSTAMP.get(), 3 + r.nextInt(5))); }
            case ICE_CAVE -> { items.add(st(net.minecraft.world.item.Items.BLUE_ICE, 8 + r.nextInt(8))); items.add(st(Reg.OINTMENT.get(), 2)); items.add(st(Reg.ICE_AXE.get(), 1)); items.add(st(Reg.HEATSTAMP.get(), 6 + r.nextInt(6))); }
            case DEPOT -> { items.add(st(net.minecraft.world.item.Items.COOKED_BEEF, 8 + r.nextInt(12))); items.add(st(net.minecraft.world.item.Items.COAL, 16 + r.nextInt(16))); items.add(st(net.minecraft.world.item.Items.LEATHER_BOOTS, 1)); }
        }
        for (int k = 0; k < items.size(); k++) chest.setItem(r.nextInt(9) + k * 9 % 27, items.get(k));
        chest.setChanged();
    }

    static net.minecraft.world.item.ItemStack st(net.minecraft.world.item.Item it, int n) { return new net.minecraft.world.item.ItemStack(it, Math.min(n, it.getMaxStackSize())); }
}
