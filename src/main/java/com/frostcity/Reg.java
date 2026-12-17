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
    public static final DeferredRegister<net.minecraft.world.effect.MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, FrostCity.MODID);
    public static final DeferredRegister<net.minecraft.core.particles.ParticleType<?>> PARTICLES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, FrostCity.MODID);
    public static final DeferredRegister<net.minecraft.sounds.SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, FrostCity.MODID);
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

    /** Находка задания разведчиков на местах Пустоши. */
    public static final RegistryObject<Block> RELIC = block("relic",
            () -> new com.frostcity.block.RelicBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(-1F, 3600000F).sound(SoundType.METAL).noOcclusion()
                    .lightLevel(s -> s.getValue(com.frostcity.block.RelicBlock.DONE) && (s.getValue(com.frostcity.block.RelicBlock.KIND) == com.frostcity.block.RelicBlock.Kind.ENGINE
                            || s.getValue(com.frostcity.block.RelicBlock.KIND) == com.frostcity.block.RelicBlock.Kind.BEACON) ? 13 : 0)));

    public static final RegistryObject<Item> HEATSTAMP = ITEMS.register("heatstamp", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> CITY_MAP = ITEMS.register("city_map", () -> new MapItem(new Item.Properties().stacksTo(1)));

    // ---- зима: одежда, обморожение, снег, ветер
    public static final RegistryObject<Item> USHANKA = ITEMS.register("ushanka", () -> new com.frostcity.weather.WinterClothes(net.minecraft.world.item.ArmorItem.Type.HELMET, 8, "Меховая шапка с ушами"));
    public static final RegistryObject<Item> TULUP = ITEMS.register("tulup", () -> new com.frostcity.weather.WinterClothes(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, 14, "Овчинный тулуп до колен"));
    public static final RegistryObject<Item> VATNIKI = ITEMS.register("vatniki", () -> new com.frostcity.weather.WinterClothes(net.minecraft.world.item.ArmorItem.Type.LEGGINGS, 9, "Стёганые ватные штаны"));
    public static final RegistryObject<Item> VALENKI = ITEMS.register("valenki", () -> new com.frostcity.weather.WinterClothes(net.minecraft.world.item.ArmorItem.Type.BOOTS, 9, "Валенки с галошами"));
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> FROSTBITE = EFFECTS.register("frostbite", com.frostcity.weather.Frostbite::new);
    public static final RegistryObject<net.minecraft.core.particles.SimpleParticleType> SNOWFLAKE = PARTICLES.register("snowflake", () -> new net.minecraft.core.particles.SimpleParticleType(true));
    public static final RegistryObject<net.minecraft.core.particles.SimpleParticleType> DRIFT = PARTICLES.register("drift", () -> new net.minecraft.core.particles.SimpleParticleType(true));
    public static final RegistryObject<net.minecraft.core.particles.SimpleParticleType> BREATH = PARTICLES.register("breath", () -> new net.minecraft.core.particles.SimpleParticleType(false));
    public static final RegistryObject<net.minecraft.sounds.SoundEvent> WIND_LIGHT = sound("wind_light");
    public static final RegistryObject<net.minecraft.sounds.SoundEvent> WIND_STRONG = sound("wind_strong");
    public static final RegistryObject<net.minecraft.sounds.SoundEvent> WIND_BLIZZARD = sound("wind_blizzard");

    private static RegistryObject<net.minecraft.sounds.SoundEvent> sound(String n) {
        return SOUNDS.register(n, () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(FrostCity.id(n)));
    }

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.frostcity"))
            .icon(() -> new ItemStack(CITY_MAP.get()))
            .displayItems((p, out) -> {
                out.accept(CITY_MAP.get());
                out.accept(HEATSTAMP.get());
                out.accept(DEPOT.get());
                out.accept(DESK.get());
                out.accept(FROZEN_CRUST.get());
                out.accept(USHANKA.get());
                out.accept(TULUP.get());
                out.accept(VATNIKI.get());
                out.accept(VALENKI.get());
            }).build());

    private static <B extends Block> RegistryObject<B> block(String n, java.util.function.Supplier<B> s) {
        RegistryObject<B> r = BLOCKS.register(n, s);
        ITEMS.register(n, () -> new BlockItem(r.get(), new Item.Properties()));
        return r;
    }
}
