package com.frostcity.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * Высота поверхности «Ледяной пустоши» (блоки). Кратер города в центре мира: ровное дно на {@link #CITY_Y},
 * террасная стена, шесть съездов вдоль главных проспектов; вокруг — снежная пустыня: застругии, низины,
 * хребты с пиками и трещины-разломы. Формула та же, что в tools/terrain.py (там предпросмотр).
 * В noise_settings: final_density = (h − y) / 12 + детали.
 */
public record FrostHeight(DensityFunction large, DensityFunction warp, DensityFunction ridge, DensityFunction crev, DensityFunction mask)
        implements DensityFunction {

    public static final int CITY_Y = 64;
    public static final double CRATER = 205, WALL = 34, OUTER = 150, PLAIN = 86, RIM = 46;

    public static final KeyDispatchDataCodec<FrostHeight> CODEC = KeyDispatchDataCodec.of(RecordCodecBuilder.mapCodec(i -> i.group(
            DensityFunction.HOLDER_HELPER_CODEC.fieldOf("large").forGetter(FrostHeight::large),
            DensityFunction.HOLDER_HELPER_CODEC.fieldOf("warp").forGetter(FrostHeight::warp),
            DensityFunction.HOLDER_HELPER_CODEC.fieldOf("ridge").forGetter(FrostHeight::ridge),
            DensityFunction.HOLDER_HELPER_CODEC.fieldOf("crevasse").forGetter(FrostHeight::crev),
            DensityFunction.HOLDER_HELPER_CODEC.fieldOf("mask").forGetter(FrostHeight::mask)
    ).apply(i, FrostHeight::new)));

    static double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    /** Высота пустоши без кратера. */
    static double wild(double x, double z, double large, double warp, double ridge, double crev, double mask) {
        double dune = Math.pow(Math.sin((x * 0.8 + z * 0.6) / 9.0 + warp * 4.0) * 0.5 + 0.5, 2) * 4.5 * (0.4 + 0.6 * smooth(large + 0.6));
        double rg = 1 - Math.abs(ridge);
        double m = Math.max(0, rg - 0.58) / 0.42;                       // 0..1 к гребню
        double mount = m * m * (3 - 2 * m) * 85 * smooth((large + 0.1) * 2);   // плавные хребты до ~85 блоков
        double h = PLAIN + large * 14 + dune + mount;
        double crevasse = smooth(1 - Math.abs(crev) / 0.035) * 28 * smooth((mask - 0.05) * 4);
        double r = Math.hypot(x, z);
        return h - crevasse * smooth((r - CRATER - WALL - 40) / 60);
    }

    public static double height(double x, double z, double large, double warp, double ridge, double crev, double mask) {
        double r = Math.hypot(x, z);
        if (r < CRATER) return CITY_Y;
        double h = wild(x, z, large, warp, ridge, crev, mask);
        double hc;
        if (r < CRATER + WALL) {
            double s = smooth((r - CRATER) / WALL) * RIM;
            hc = CITY_Y + Math.floor(s / 6) * 6 + (s % 6) * 0.25;           // террасы
        } else {
            double rim = CITY_Y + RIM;
            hc = rim + (h - rim) * smooth((r - CRATER - WALL) / OUTER);
        }
        // съезды из кратера — вдоль шести главных проспектов
        double a = Math.atan2(z, x), road = 0;
        for (int k = 0; k < 6; k++) {
            double ang = Math.atan2(17, 30) + Math.PI / 3 * k;
            double da = Math.abs(((a - ang + Math.PI) % (2 * Math.PI) + 2 * Math.PI) % (2 * Math.PI) - Math.PI) * r;
            road = Math.max(road, smooth(1 - (da - 7) / 26));   // широкая долина съезда, без отвесных стен
        }
        if (road > 0) {
            double ramp = CITY_Y + Math.max(0, Math.min(1, (r - CRATER) / (WALL + OUTER))) * (h - CITY_Y);
            hc = hc * (1 - road) + Math.min(hc, ramp) * road;
        }
        return hc;
    }

    @Override
    public double compute(FunctionContext c) {
        return height(c.blockX(), c.blockZ(), large.compute(c), warp.compute(c), ridge.compute(c), crev.compute(c), mask.compute(c));
    }

    @Override
    public void fillArray(double[] out, ContextProvider p) { p.fillAllDirectly(out, this); }

    @Override
    public DensityFunction mapAll(Visitor v) {
        return v.apply(new FrostHeight(large.mapAll(v), warp.mapAll(v), ridge.mapAll(v), crev.mapAll(v), mask.mapAll(v)));
    }

    @Override
    public double minValue() { return -64; }

    @Override
    public double maxValue() { return 320; }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() { return CODEC; }
}
