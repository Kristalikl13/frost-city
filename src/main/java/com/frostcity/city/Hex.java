package com.frostcity.city;

import java.util.ArrayList;
import java.util.List;

/**
 * Решётка гексов. Центр клетки (q, r) смещён от центра города на (30q, 34r + 17q) блоков.
 * Клетка — все блоки, ближайший центр которых свой (ничья — по меньшему (d, q, r)). Та же формула в tools/hexlib.py.
 */
public final class Hex {
    private Hex() {}

    public static final int DX = 30, DZ = 34, HZ = 17;
    public static final int[][] NEIGH = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, -1}, {-1, 1}};

    public static int cx(int q, int r) { return DX * q; }

    public static int cz(int q, int r) { return DZ * r + HZ * q; }

    public static long key(int q, int r) { return ((long) q << 32) | (r & 0xFFFFFFFFL); }

    public static int q(long k) { return (int) (k >> 32); }

    public static int r(long k) { return (int) k; }

    public static int dist(int q, int r) { return (Math.abs(q) + Math.abs(r) + Math.abs(q + r)) / 2; }

    public static int dist(int q0, int r0, int q1, int r1) { return dist(q1 - q0, r1 - r0); }

    /** Клетка (q, r), в которой лежит блок со смещением (x, z) от центра города. */
    public static long at(int x, int z) {
        int q0 = Math.round(x / (float) DX);
        long bd = Long.MAX_VALUE;
        int bq = 0, br = 0;
        for (int q = q0 - 1; q <= q0 + 1; q++) {
            int r0 = Math.round((z - HZ * q) / (float) DZ);
            for (int r = r0 - 1; r <= r0 + 1; r++) {
                long dx = x - cx(q, r), dz = z - cz(q, r), d = dx * dx + dz * dz;
                if (d < bd || (d == bd && (q < bq || (q == bq && r < br)))) { bd = d; bq = q; br = r; }
            }
        }
        return key(bq, br);
    }

    /** Расстояние от точки (смещение от центра своей клетки) до края клетки. */
    public static double edge(int x, int z) {
        double m = 1e9;
        for (int[] n : NEIGH) {
            double nx = cx(n[0], n[1]), nz = cz(n[0], n[1]), len = Math.sqrt(nx * nx + nz * nz);
            m = Math.min(m, ((x - nx) * (x - nx) + (z - nz) * (z - nz) - x * x - z * z) / (2 * len));
        }
        return m;
    }

    /** Все блоки клетки (смещения от её центра), посчитаны один раз. */
    public static final List<int[]> CELL = new ArrayList<>();
    /** Для карты: по строкам z — мин/макс x всей клетки и внутренней части (рамка). */
    public static final int ZMIN = -19, ZMAX = 19;
    public static final int[][] ROWS = new int[ZMAX - ZMIN + 1][4];

    static {
        for (int[] row : ROWS) { row[0] = 99; row[1] = -99; row[2] = 99; row[3] = -99; }
        long me = key(0, 0);
        for (int x = -22; x <= 22; x++)
            for (int z = ZMIN; z <= ZMAX; z++)
                if (at(x, z) == me) {
                    CELL.add(new int[]{x, z});
                    int[] row = ROWS[z - ZMIN];
                    row[0] = Math.min(row[0], x); row[1] = Math.max(row[1], x);
                    if (edge(x, z) > 2.2) { row[2] = Math.min(row[2], x); row[3] = Math.max(row[3], x); }
                }
    }

    public static List<long[]> within(int radius) {
        List<long[]> out = new ArrayList<>();
        for (int q = -radius; q <= radius; q++)
            for (int r = -radius; r <= radius; r++)
                if (dist(q, r) <= radius) out.add(new long[]{q, r});
        return out;
    }
}
