package com.frostcity.client;

import com.frostcity.FrostCity;
import com.frostcity.city.Wastes;
import com.frostcity.net.Net;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Карта Пустоши в духе старой топографической карты: рельеф с отмывкой и горизонталями, штриховка хребтов,
 * голубые низины и трещины, кратер Предела; Пустошь поделена на области (у каждой своё имя), неразведанные
 * области затянуты изморозью. Рисуется один раз в текстуру 256×256 при новых данных.
 */
public final class ReliefMap {
    private ReliefMap() {}

    public static final int SIZE = 256;
    public static final ResourceLocation TEX = FrostCity.id("dynamic/wastes_relief");
    private static DynamicTexture tex;
    private static int builtFor = -1;

    /** Область: центр (блоки от генератора), имя, открыта ли. */
    public record Region(int dx, int dz, String name, boolean known) {}

    public static final List<Region> REGIONS = new ArrayList<>();

    static final String[] NAMES = {"Седая Котловина", "Ветреная Гряда", "Стеклянный Разлом", "Плато Безмолвия", "Долина Обломков",
            "Северный Перевал", "Ледяные Ступени", "Вороний Дол", "Белая Зыбь", "Гряда Старого Маяка", "Трещина Эха", "Мёртвые Дюны",
            "Сизые Холмы", "Котёл Бурь", "Застывший Брод", "Пустошь Тросов", "Кривой Хребет", "Глухая Падь", "Звонкий Лёд",
            "Пепельная Равнина", "Медвежий Угол", "Острые Зубцы", "Мглистая Низина", "Перевал Кочегаров", "Чёрный Наст",
            "Дальний Предел", "Овраг Ветров", "Ржавая Пустошь", "Ледник Скорби", "Тихая Гавань", "Синие Скалы", "Полярная Ступень"};

    public static boolean ready() { return tex != null && builtFor == ClientState.wastesVersion; }

    /** Перестроить при новых данных Пустоши. false — рельеф ещё не пришёл. */
    public static boolean ensure() {
        Net.WastesData d = ClientState.wastes;
        if (d == null || d.relief.length != Wastes.RELIEF * Wastes.RELIEF) return false;
        if (builtFor == ClientState.wastesVersion && tex != null) return true;
        builtFor = ClientState.wastesVersion;
        regions(d);
        NativeImage img = draw(d);
        if (tex == null) {
            tex = new DynamicTexture(img);
            Minecraft.getInstance().getTextureManager().register(TEX, tex);
        } else {
            tex.setPixels(img);
            tex.upload();
        }
        return true;
    }

    static void regions(Net.WastesData d) {
        REGIONS.clear();
        REGIONS.add(new Region(0, 0, "Предел", true));
        int n = 1;
        for (Net.SiteInfo s : d.sites) REGIONS.add(new Region(s.dx, s.dz, NAMES[(n++ * 7) % NAMES.length], s.known));
        // промежуточные области: открыты, если рядом разведанное место
        for (int i = 0; i < 16; i++) {
            double a = i * 2.399963 + 1.1, r = 520 + i * 95;
            int x = (int) (Math.cos(a) * r), z = (int) (Math.sin(a) * r);
            boolean known = r < 650;
            for (Net.SiteInfo s : d.sites) if (s.explored && Math.hypot(s.dx - x, s.dz - z) < 650) known = true;
            REGIONS.add(new Region(x, z, NAMES[(n++ * 7) % NAMES.length], known));
        }
    }

    static double h(byte[] r, double gx, double gz) {
        int N = Wastes.RELIEF;
        gx = Math.max(0, Math.min(N - 1.001, gx));
        gz = Math.max(0, Math.min(N - 1.001, gz));
        int i = (int) gx, j = (int) gz;
        double fx = gx - i, fz = gz - j;
        double a = r[j * N + i] & 255, b = r[j * N + i + 1] & 255, c = r[(j + 1) * N + i] & 255, e = r[(j + 1) * N + i + 1] & 255;
        return (a * (1 - fx) + b * fx) * (1 - fz) + (c * (1 - fx) + e * fx) * fz;
    }

    static int region(int wx, int wz) {
        int best = 0;
        double bd = Double.MAX_VALUE;
        for (int k = 0; k < REGIONS.size(); k++) {
            Region g = REGIONS.get(k);
            // слегка «рваные» границы
            double w = Math.sin(wx * 0.011 + wz * 0.007 + k) * 60 + Math.cos(wz * 0.013 - wx * 0.005 + k * 2) * 60;
            double dd = Math.hypot(wx - g.dx, wz - g.dz) + w + (k == 0 ? 120 : 0);
            if (dd < bd) { bd = dd; best = k; }
        }
        return best;
    }

    static NativeImage draw(Net.WastesData d) {
        int N = Wastes.RELIEF;
        double per = (double) N / SIZE;
        int[] reg = new int[SIZE * SIZE];
        double[] hh = new double[SIZE * SIZE];
        for (int y = 0; y < SIZE; y++)
            for (int x = 0; x < SIZE; x++) {
                hh[y * SIZE + x] = h(d.relief, x * per, y * per);
                int wx = (int) ((x + 0.5) / SIZE * 2 * Wastes.RELIEF_R - Wastes.RELIEF_R);
                int wz = (int) ((y + 0.5) / SIZE * 2 * Wastes.RELIEF_R - Wastes.RELIEF_R);
                reg[y * SIZE + x] = region(wx, wz);
            }
        NativeImage img = new NativeImage(SIZE, SIZE, false);
        for (int y = 0; y < SIZE; y++)
            for (int x = 0; x < SIZE; x++) {
                double h = hh[y * SIZE + x];
                double hn = hh[Math.max(0, y - 1) * SIZE + Math.max(0, x - 1)], hs = hh[Math.min(SIZE - 1, y + 1) * SIZE + Math.min(SIZE - 1, x + 1)];
                double shade = 1 + (hn - hs) * 0.035;
                double r = 226, g = 214, b = 184;
                int wx = (int) ((x + 0.5) / SIZE * 2 * Wastes.RELIEF_R - Wastes.RELIEF_R), wz = (int) ((y + 0.5) / SIZE * 2 * Wastes.RELIEF_R - Wastes.RELIEF_R);
                double dist = Math.hypot(wx, wz);
                if (h < 78 && dist > 260) {               // низины и трещины — лёд
                    double t = Math.min(1, (78 - h) / 22);
                    r += (150 - r) * t; g += (178 - g) * t; b += (200 - b) * t;
                }
                if (h > 112) {                            // хребты — бурая штриховка
                    double t = Math.min(1, (h - 112) / 40);
                    r += (170 - r) * t; g += (150 - g) * t; b += (122 - b) * t;
                    if (((x + y) & 3) == 0) { r *= 0.86; g *= 0.84; b *= 0.82; }
                }
                if (dist < 205) { r = 208; g = 192; b = 160; }  // дно кратера
                r *= shade; g *= shade; b *= shade;
                // горизонтали через 10 блоков
                int c0 = (int) (h / 10);
                boolean contour = (x + 1 < SIZE && (int) (hh[y * SIZE + x + 1] / 10) != c0) || (y + 1 < SIZE && (int) (hh[(y + 1) * SIZE + x] / 10) != c0);
                if (contour) { r *= 0.8; g *= 0.74; b *= 0.66; }
                // границы областей — пунктир
                int rg = reg[y * SIZE + x];
                boolean border = (x + 1 < SIZE && reg[y * SIZE + x + 1] != rg) || (y + 1 < SIZE && reg[(y + 1) * SIZE + x] != rg);
                if (border && ((x + y) / 3) % 2 == 0) { r = 112; g = 70; b = 40; }
                // изморозь на неразведанном
                if (!REGIONS.get(rg).known()) {
                    double n = 0.62 + 0.18 * Math.sin(x * 0.21 + Math.sin(y * 0.13) * 2) * Math.cos(y * 0.17 - x * 0.05);
                    r += (236 - r) * n; g += (242 - g) * n; b += (248 - b) * n;
                }
                int R = clamp(r), G = clamp(g), B = clamp(b);
                img.setPixelRGBA(x, y, 0xFF000000 | (B << 16) | (G << 8) | R);
            }
        return img;
    }

    static int clamp(double v) { return (int) Math.max(0, Math.min(255, v)); }
}
