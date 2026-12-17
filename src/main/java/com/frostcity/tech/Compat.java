package com.frostcity.tech;

import com.frostcity.city.Res;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.fml.ModList;

import java.util.Map;

/**
 * Совместимость с Create (без жёсткой зависимости — по именам из реестра): склад города принимает детали Create,
 * а горящая горелка ифрита греет как костёр.
 */
public final class Compat {
    private Compat() {}

    static Boolean create;

    public static boolean create() { if (create == null) create = ModList.get().isLoaded("create"); return create; }

    static final Map<String, Object[]> DEPOT = Map.of(
            "create:andesite_alloy", new Object[]{Res.MATERIALS, 3.0}, "create:brass_ingot", new Object[]{Res.MATERIALS, 6.0},
            "create:zinc_ingot", new Object[]{Res.MATERIALS, 4.0}, "create:cogwheel", new Object[]{Res.GOODS, 3.0},
            "create:large_cogwheel", new Object[]{Res.GOODS, 5.0}, "create:shaft", new Object[]{Res.GOODS, 1.0},
            "create:precision_mechanism", new Object[]{Res.GOODS, 30.0}, "create:iron_sheet", new Object[]{Res.MATERIALS, 5.0});

    /** Сколько даёт предмет Create на складе (или null). */
    public static Object[] depot(ItemStack s) {
        if (!create()) return null;
        return DEPOT.get(BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
    }

    /** Горелка ифрита Create (зажжённая) — источник тепла. */
    public static boolean heat(BlockState s) {
        if (!create()) return false;
        String id = BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString();
        if (!id.equals("create:blaze_burner") && !id.equals("create:lit_blaze_burner")) return false;
        for (var p : s.getProperties()) if (p.getName().equals("blaze")) return !s.getValue(p).toString().equalsIgnoreCase("none");
        return id.equals("create:lit_blaze_burner");
    }
}
