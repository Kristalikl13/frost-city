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
    public static final DeferredRegister<net.minecraft.world.entity.EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, FrostCity.MODID);
    public static final RegistryObject<net.minecraft.world.entity.EntityType<com.frostcity.people.Citizen>> CITIZEN = ENTITIES.register("citizen",
            () -> net.minecraft.world.entity.EntityType.Builder.of(com.frostcity.people.Citizen::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0.6F, 1.8F).clientTrackingRange(10).build("frostcity:citizen"));
    public static final RegistryObject<net.minecraft.world.entity.EntityType<com.frostcity.wild.Sled>> SLED = ENTITIES.register("sled",
            () -> net.minecraft.world.entity.EntityType.Builder.<com.frostcity.wild.Sled>of(com.frostcity.wild.Sled::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(1.375F, 0.5625F).clientTrackingRange(10).build("frostcity:sled"));
    public static final RegistryObject<net.minecraft.world.entity.EntityType<com.frostcity.wild.Zip.Car>> ZIPCAR = ENTITIES.register("zipcar",
            () -> net.minecraft.world.entity.EntityType.Builder.<com.frostcity.wild.Zip.Car>of(com.frostcity.wild.Zip.Car::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(0.5F, 0.5F).clientTrackingRange(12).updateInterval(1).build("frostcity:zipcar"));
    public static final RegistryObject<net.minecraft.world.entity.EntityType<com.frostcity.tech.Machine>> MACHINE = ENTITIES.register("machine",
            () -> net.minecraft.world.entity.EntityType.Builder.<com.frostcity.tech.Machine>of(com.frostcity.tech.Machine::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(1.4F, 2.7F).clientTrackingRange(10).build("frostcity:machine"));
    public static final RegistryObject<net.minecraft.world.entity.EntityType<com.frostcity.tech.SteamCar>> STEAM_CAR = ENTITIES.register("steam_car",
            () -> net.minecraft.world.entity.EntityType.Builder.<com.frostcity.tech.SteamCar>of(com.frostcity.tech.SteamCar::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(1.6F, 1.2F).clientTrackingRange(10).build("frostcity:steam_car"));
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

    // ---- архитектура города (не кубы)
    static BlockBehaviour.Properties stone() { return BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2F, 6F).sound(SoundType.STONE).requiresCorrectToolForDrops(); }
    static BlockBehaviour.Properties metal() { return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3F, 6F).sound(SoundType.METAL).requiresCorrectToolForDrops(); }
    public static final RegistryObject<Block> CHIMNEY = block("chimney", () -> new com.frostcity.arch.Arch.Chimney(stone().noOcclusion(), false));
    public static final RegistryObject<Block> SMOKESTACK = block("smokestack", () -> new com.frostcity.arch.Arch.Chimney(stone().noOcclusion(), true));
    public static final RegistryObject<Block> STEAM_PIPE = block("steam_pipe", () -> new com.frostcity.arch.Arch.Pipe(metal().noOcclusion()));
    public static final RegistryObject<Block> BOILER_TANK = block("boiler_tank", () -> new com.frostcity.arch.Arch.Boiler(metal().noOcclusion()));
    public static final RegistryObject<Block> WARM_WINDOW = block("warm_window", () -> new com.frostcity.arch.Arch.Window(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1F).sound(SoundType.GLASS).noOcclusion().lightLevel(s -> s.getValue(com.frostcity.arch.Arch.Window.LIT) ? 10 : 0)));
    public static final RegistryObject<Block> GAS_LAMP = block("gas_lamp", () -> new com.frostcity.arch.Arch.Lamp(metal().noOcclusion().lightLevel(s -> 15)));
    public static final RegistryObject<Block> LAMP_POST = block("lamp_post", () -> new com.frostcity.arch.Arch.Post(metal().noOcclusion()));
    public static final RegistryObject<Block> HEAT_VENT = block("heat_vent", () -> new com.frostcity.arch.Arch.Vent(metal().noOcclusion().lightLevel(s -> 7)));
    public static final RegistryObject<Block> ICICLES = block("icicles", () -> new com.frostcity.arch.Arch.Icicles(BlockBehaviour.Properties.of().mapColor(MapColor.ICE).strength(0.3F).sound(SoundType.GLASS).noOcclusion().noCollission()));
    public static final RegistryObject<Block> GEAR = block("gear_ornament", () -> new com.frostcity.arch.Arch.Shaped(metal().noOcclusion(), Block.box(0, 0, 14, 16, 16, 16), Block.box(14, 0, 0, 16, 16, 16)));
    public static final RegistryObject<Block> CORNICE = block("cornice", () -> new com.frostcity.arch.Arch.Shaped(stone().noOcclusion(), Block.box(0, 8, 8, 16, 16, 16), Block.box(0, 8, 0, 8, 16, 16)));
    public static final RegistryObject<Block> SOOT_BRICKS = block("soot_bricks", () -> new Block(stone()));
    public static final RegistryObject<Block> FROST_BRICKS = block("frost_bricks", () -> new Block(stone()));
    public static final RegistryObject<Block> RIVETED_PLATE = block("riveted_plate", () -> new Block(metal()));
    public static final RegistryObject<Block> CORRUGATED_IRON = block("corrugated_iron", () -> new Block(metal()));
    public static final RegistryObject<Block> CORRUGATED_STAIRS = block("corrugated_stairs", () -> new net.minecraft.world.level.block.StairBlock(() -> CORRUGATED_IRON.get().defaultBlockState(), metal()));
    public static final RegistryObject<Block> CORRUGATED_SLAB = block("corrugated_slab", () -> new net.minecraft.world.level.block.SlabBlock(metal()));
    public static final RegistryObject<Block> SOOT_BRICK_STAIRS = block("soot_brick_stairs", () -> new net.minecraft.world.level.block.StairBlock(() -> SOOT_BRICKS.get().defaultBlockState(), stone()));

    public static final RegistryObject<Item> HEATSTAMP = ITEMS.register("heatstamp", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> CITY_MAP = ITEMS.register("city_map", () -> new MapItem(new Item.Properties().stacksTo(1)));

    // ---- зима: одежда, обморожение, снег, ветер
    public static final RegistryObject<Item> USHANKA = ITEMS.register("ushanka", () -> new com.frostcity.weather.WinterClothes(net.minecraft.world.item.ArmorItem.Type.HELMET, 8, "Меховая шапка с ушами"));
    public static final RegistryObject<Item> TULUP = ITEMS.register("tulup", () -> new com.frostcity.weather.WinterClothes(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, 14, "Овчинный тулуп до колен"));
    public static final RegistryObject<Item> VATNIKI = ITEMS.register("vatniki", () -> new com.frostcity.weather.WinterClothes(net.minecraft.world.item.ArmorItem.Type.LEGGINGS, 9, "Стёганые ватные штаны"));
    public static final RegistryObject<Item> USHANKA_GOGGLES = ITEMS.register("ushanka_goggles", () -> new com.frostcity.weather.WinterClothes(net.minecraft.world.item.ArmorItem.Type.HELMET, 8, "Ушанка со снежными очками: не слепит снег", "goggles_layer_1"));
    public static final RegistryObject<Item> SNOWSHOES = ITEMS.register("snowshoes", () -> new com.frostcity.weather.WinterClothes(net.minecraft.world.item.ArmorItem.Type.BOOTS, 5, "Снегоступы: не вязнешь в глубоком снегу", "snowshoes_layer_1"));
    public static final RegistryObject<Item> SKIS = ITEMS.register("skis", () -> new com.frostcity.weather.WinterClothes(net.minecraft.world.item.ArmorItem.Type.BOOTS, 3, "Лыжи: по снегу на треть быстрее, по камню — медленно", "skis_layer_1"));
    public static final RegistryObject<Item> CRAMPONS = ITEMS.register("crampons", () -> new com.frostcity.weather.WinterClothes(net.minecraft.world.item.ArmorItem.Type.BOOTS, 7, "Валенки с кошками: не скользишь по льду", "crampons_layer_1"));
    public static final RegistryObject<Item> HOT_TEA = ITEMS.register("hot_tea", () -> new com.frostcity.survival.Gear.HotFood(2, 0.3F, 25, 180, true, "Чай из ягод, кипяток прямо с жаровни"));
    public static final RegistryObject<Item> HOT_STEW = ITEMS.register("hot_stew", () -> new com.frostcity.survival.Gear.HotFood(8, 0.7F, 35, 300, false, "Похлёбка из картошки и моркови, ещё дымится"));
    public static final RegistryObject<Item> HANDWARMER = ITEMS.register("handwarmer", com.frostcity.survival.Gear.Handwarmer::new);
    public static final RegistryObject<Item> BANDAGE = ITEMS.register("bandage", () -> new com.frostcity.survival.Gear.Medicine(0));
    public static final RegistryObject<Item> OINTMENT = ITEMS.register("frost_ointment", () -> new com.frostcity.survival.Gear.Medicine(1));
    public static final RegistryObject<Item> FEVER_POWDER = ITEMS.register("fever_powder", () -> new com.frostcity.survival.Gear.Medicine(2));
    public static final RegistryObject<Item> ICE_AXE = ITEMS.register("ice_axe", com.frostcity.survival.Gear.IceAxe::new);
    public static final RegistryObject<Block> BRAZIER = block("brazier", () -> new com.frostcity.survival.Camp.Brazier(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1F).sound(SoundType.LANTERN).noOcclusion()
            .lightLevel(s -> s.getValue(com.frostcity.survival.Camp.Brazier.LIT) ? 15 : 0)));
    public static final RegistryObject<Block> TENT = block("tent", () -> new com.frostcity.survival.Camp.Tent(BlockBehaviour.Properties.of().mapColor(MapColor.WOOL).strength(0.6F).sound(SoundType.WOOL).noOcclusion()));
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> WARM = EFFECTS.register("warm", () -> new com.frostcity.survival.Ailment(0));
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> WET = EFFECTS.register("wet", () -> new com.frostcity.survival.Ailment(1));
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> GLARE = EFFECTS.register("snow_glare", () -> new com.frostcity.survival.Ailment(2));
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> FROST_FINGERS = EFFECTS.register("frost_fingers", () -> new com.frostcity.survival.Ailment(3));
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> COLD = EFFECTS.register("chill_fever", () -> new com.frostcity.survival.Ailment(4));
    public static final RegistryObject<Item> SLED_ITEM = ITEMS.register("sled", com.frostcity.wild.Sled.SledItem::new);
    public static final RegistryObject<Item> CABLE = ITEMS.register("steel_cable", com.frostcity.wild.Zip.CableItem::new);
    public static final RegistryObject<Block> FROZEN_CRATE = block("frozen_crate", () -> new com.frostcity.wild.WildBlocks.FrozenCrate(BlockBehaviour.Properties.of().mapColor(MapColor.ICE).strength(1.5F).sound(SoundType.GLASS).noOcclusion()));
    public static final RegistryObject<Block> STATION = block("weather_station", () -> new com.frostcity.wild.WildBlocks.Station(metal().noOcclusion()));
    public static final RegistryObject<Block> PYLON = block("cable_pylon", () -> new com.frostcity.wild.WildBlocks.Pylon(metal().noOcclusion()));
    public static final RegistryObject<Item> WOLF_PELT = ITEMS.register("wolf_pelt", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> BEAR_PELT = ITEMS.register("bear_pelt", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> BEAR_FAT = ITEMS.register("bear_fat", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> GOODS_CRATE = ITEMS.register("goods_crate", () -> new Item(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> WOLF_HAT = ITEMS.register("wolf_hat", () -> new com.frostcity.weather.WinterClothes(net.minecraft.world.item.ArmorItem.Type.HELMET, 11, "Шапка из волчьего меха", "wolfhat_layer_1"));
    public static final RegistryObject<Item> BEAR_COAT = ITEMS.register("bear_coat", () -> new com.frostcity.weather.WinterClothes(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, 20, "Медвежья шуба до пят", "bearcoat_layer_1"));
    public static final RegistryObject<Block> CITY_SHOP = block("city_shop", () -> new com.frostcity.block.TradeBlocks(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(-1F, 3600000F).sound(SoundType.WOOD).noOcclusion(), 0));
    public static final RegistryObject<Block> BANK = block("bank_desk", () -> new com.frostcity.block.TradeBlocks(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(-1F, 3600000F).sound(SoundType.WOOD).noOcclusion(), 1));
    public static final RegistryObject<Block> WORKSHOP = block("workshop", () -> new com.frostcity.block.TradeBlocks(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2F).sound(SoundType.WOOD).noOcclusion(), 2));
    public static final RegistryObject<Block> FLAT_SIGN = block("flat_sign", () -> new com.frostcity.block.TradeBlocks(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1F).sound(SoundType.LANTERN).noOcclusion().noCollission(), 3));
    public static final RegistryObject<Item> STEAM_CAR_ITEM = ITEMS.register("steam_car", com.frostcity.tech.SteamCar.CarItem::new);
    public static final RegistryObject<Item> RADIO = ITEMS.register("radio", com.frostcity.tech.Radio.Set::new);
    public static final RegistryObject<Item> VALENKI = ITEMS.register("valenki", () -> new com.frostcity.weather.WinterClothes(net.minecraft.world.item.ArmorItem.Type.BOOTS, 9, "Валенки с галошами"));
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> FROSTBITE = EFFECTS.register("frostbite", com.frostcity.weather.Frostbite::new);
    public static final RegistryObject<net.minecraft.core.particles.SimpleParticleType> SNOWFLAKE = PARTICLES.register("snowflake", () -> new net.minecraft.core.particles.SimpleParticleType(true));
    public static final RegistryObject<net.minecraft.core.particles.SimpleParticleType> DRIFT = PARTICLES.register("drift", () -> new net.minecraft.core.particles.SimpleParticleType(true));
    public static final RegistryObject<net.minecraft.core.particles.SimpleParticleType> BREATH = PARTICLES.register("breath", () -> new net.minecraft.core.particles.SimpleParticleType(false));
    // ---- машинный зал генератора
    static BlockBehaviour.Properties machine() { return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(-1F, 3600000F).sound(SoundType.METAL).noOcclusion(); }
    public static final RegistryObject<Block> GEN_CONTROL = block("gen_control", () -> new com.frostcity.block.GenBlocks.Control(machine().lightLevel(s -> 6)));
    public static final RegistryObject<Block> GEN_VALVE = block("gen_valve", () -> new com.frostcity.block.GenBlocks.Valve(machine()));
    public static final RegistryObject<Block> STOKER = block("stoker", () -> new com.frostcity.block.GenBlocks.Stoker(machine().lightLevel(s -> 13)));
    public static final RegistryObject<Block> STEAM_WHISTLE = block("steam_whistle", () -> new com.frostcity.block.GenBlocks.Whistle(machine()));
    public static final RegistryObject<Block> CONVEYOR = block("conveyor", () -> new com.frostcity.block.GenBlocks.Conveyor(metal().noOcclusion()));
    public static final RegistryObject<net.minecraft.sounds.SoundEvent> HORN = sound("horn");
    public static final RegistryObject<net.minecraft.sounds.SoundEvent> COUGH = sound("cough");
    public static final RegistryObject<net.minecraft.sounds.SoundEvent> MURMUR = sound("murmur");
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
                for (var b : java.util.List.of(CHIMNEY, SMOKESTACK, STEAM_PIPE, BOILER_TANK, WARM_WINDOW, GAS_LAMP, LAMP_POST, HEAT_VENT, ICICLES, GEAR, CORNICE,
                        SOOT_BRICKS, FROST_BRICKS, RIVETED_PLATE, CORRUGATED_IRON, CORRUGATED_STAIRS, CORRUGATED_SLAB, SOOT_BRICK_STAIRS, GEN_CONTROL, GEN_VALVE, STOKER, STEAM_WHISTLE, CONVEYOR)) out.accept(b.get());
                out.accept(USHANKA.get());
                out.accept(TULUP.get());
                out.accept(VATNIKI.get());
                out.accept(VALENKI.get());
                for (var it : java.util.List.of(USHANKA_GOGGLES, SNOWSHOES, SKIS, CRAMPONS, HOT_TEA, HOT_STEW, HANDWARMER, BANDAGE, OINTMENT, FEVER_POWDER, ICE_AXE)) out.accept(it.get());
                out.accept(BRAZIER.get());
                for (var it : java.util.List.of(SLED_ITEM, CABLE, STEAM_CAR_ITEM, RADIO)) out.accept(it.get());
                out.accept(STATION.get());
                for (var it : java.util.List.of(WOLF_PELT, BEAR_PELT, BEAR_FAT, GOODS_CRATE, WOLF_HAT, BEAR_COAT)) out.accept(it.get());
                for (var b : java.util.List.of(CITY_SHOP, BANK, WORKSHOP, FLAT_SIGN)) out.accept(b.get());
                out.accept(PYLON.get());
                out.accept(TENT.get());
            }).build());

    private static <B extends Block> RegistryObject<B> block(String n, java.util.function.Supplier<B> s) {
        RegistryObject<B> r = BLOCKS.register(n, s);
        ITEMS.register(n, () -> new BlockItem(r.get(), new Item.Properties()));
        return r;
    }
}
