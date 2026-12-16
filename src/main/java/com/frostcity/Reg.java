package com.frostcity;

import com.frostcity.block.DepotBlock;
import com.frostcity.block.DeskBlock;
import com.frostcity.city.MapItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class Reg {
    private Reg() {}

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, FrostCity.MODID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, FrostCity.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, FrostCity.MODID);

    /** Вековой лёд: снять можно только ледоломом города. */
    public static final RegistryObject<Block> FROZEN_CRUST = block("frozen_crust",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.ICE).strength(-1F, 3600000F).sound(SoundType.GLASS).friction(0.98F)));
    /** Городской склад: сдать уголь, материалы, еду — в общий запас города. */
    public static final RegistryObject<Block> DEPOT = block("city_depot",
            () -> new DepotBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3F, 1200F).sound(SoundType.METAL)));
    /** Стол распорядителя: карта города и приказы. */
    public static final RegistryObject<Block> DESK = block("steward_desk",
            () -> new DeskBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5F, 1200F).sound(SoundType.WOOD).noOcclusion()));

    public static final RegistryObject<Item> HEATSTAMP = ITEMS.register("heatstamp", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> CITY_MAP = ITEMS.register("city_map", () -> new MapItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.frostcity"))
            .icon(() -> new ItemStack(CITY_MAP.get()))
            .displayItems((p, out) -> {
                out.accept(CITY_MAP.get());
                out.accept(HEATSTAMP.get());
                out.accept(DEPOT.get());
                out.accept(DESK.get());
                out.accept(FROZEN_CRUST.get());
            }).build());

    private static <B extends Block> RegistryObject<B> block(String n, java.util.function.Supplier<B> s) {
        RegistryObject<B> r = BLOCKS.register(n, s);
        ITEMS.register(n, () -> new BlockItem(r.get(), new Item.Properties()));
        return r;
    }
}
