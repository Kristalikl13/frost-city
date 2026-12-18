package com.frostcity.city;

import com.frostcity.FrostCity;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/** Постройки клеток из data/frostcity/tiles/*.txt.gz (их пишет tools/structures.py): палитра + «x y z индекс». */
public final class Tiles {
    private Tiles() {}

    public static final class Template {
        public final int[] x, y, z;
        public final BlockState[] st;

        Template(int n) { x = new int[n]; y = new int[n]; z = new int[n]; st = new BlockState[n]; }

        public int size() { return st.length; }
    }

    private static final Map<String, Template> CACHE = new HashMap<>();

    public static synchronized Template get(MinecraftServer s, String name) {
        return CACHE.computeIfAbsent(name, n -> load(s, n));
    }

    private static Template load(MinecraftServer s, String name) {
        ResourceLocation rl = FrostCity.id("tiles/" + name + ".txt.gz");
        try {
            var res = s.getResourceManager().getResource(rl);
            if (res.isEmpty()) { FrostCity.LOG.warn("нет постройки {}", rl); return new Template(0); }
            try (BufferedReader in = new BufferedReader(new InputStreamReader(new GZIPInputStream(res.get().open()), StandardCharsets.UTF_8))) {
                int np = Integer.parseInt(in.readLine().trim());
                BlockState[] pal = new BlockState[np];
                for (int i = 0; i < np; i++) {
                    String l = in.readLine().trim();
                    try {
                        pal[i] = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), l, false).blockState();
                    } catch (Exception e) {
                        FrostCity.LOG.warn("постройка {}: блок '{}' не разобран: {}", name, l, e.getMessage());
                        pal[i] = Blocks.STONE_BRICKS.defaultBlockState();
                    }
                }
                java.util.List<int[]> rows = new java.util.ArrayList<>();
                String line;
                while ((line = in.readLine()) != null) {
                    if (line.isBlank()) continue;
                    String[] p = line.trim().split(" ");
                    rows.add(new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3])});
                }
                Template t = new Template(rows.size());
                for (int i = 0; i < rows.size(); i++) {
                    int[] r = rows.get(i);
                    t.x[i] = r[0]; t.y[i] = r[1]; t.z[i] = r[2]; t.st[i] = pal[r[3]];
                }
                FrostCity.LOG.info("постройка {}: {} блоков", name, t.size());
                return t;
            }
        } catch (Exception e) {
            FrostCity.LOG.error("постройка {} не загружена", rl, e);
            return new Template(0);
        }
    }

    public static String nameFor(City.Tile t, DType type) {
        if (type == DType.HOUSING && t.tall) return "housing_tall_" + (t.variant % 3);
        if (type == DType.HOUSING && t.style > 0) return new String[]{"", "housing_eng_", "housing_hearth_", "housing_ward_"}[Math.min(3, t.style)] + (t.variant % 2);
        return nameFor(type, t.variant, t.dep);
    }

    public static String nameFor(DType type, int variant, Dep dep) {
        return switch (type) {
            case GENERATOR -> "generator";
            case HOUSING -> "housing_" + (variant % HOUSING_N);
            case FOOD -> "food_" + (variant % 2);
            case EXTRACTION -> switch (dep) {
                case OIL -> "oil_field";
                case MATERIALS -> "materials_yard";
                case PREFABS, CORES -> "salvage_site";
                default -> "coal_mine";
            };
            case INDUSTRIAL -> "factory_" + (variant % 2);
            case LOGISTICS -> "logistics";
        };
    }

    /** Видов жилых кварталов (housing_0 … housing_N-1). */
    public static final int HOUSING_N = 6;
}
