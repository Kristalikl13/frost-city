package com.frostcity.city;

import com.frostcity.FrostCity;
import com.frostcity.net.Net;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

@Mod.EventBusSubscriber(modid = FrostCity.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class Events {
    private Events() {}

    private static int ticks;

    @SubscribeEvent
    public static void started(ServerStartedEvent e) {
        Builder.reset();
        ticks = 0;
        City c = City.get(e.getServer());
        Builder.resume(e.getServer().overworld(), c);
        // мир «Город Стужи»: город основывается сам у точки появления
        var l = e.getServer().overworld();
        if (!c.founded && l.getChunkSource().getGenerator().getBiomeSource() instanceof com.frostcity.world.FrozenBiomeSource) {
            // старый город уже стоит в кратере (world/CityGen) — центр мира
            int y = com.frostcity.world.FrostHeight.CITY_Y;
            c.found(l, new net.minecraft.core.BlockPos(CityPlan.X, y, CityPlan.Z), CityPlan.RADIUS, true);
            l.setDefaultSpawnPos(new net.minecraft.core.BlockPos(CityPlan.X + 4, y + 1, CityPlan.Z + 17), 0);
            l.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_SPAWN_RADIUS).set(0, e.getServer());
            FrostCity.LOG.info("Город Стужи основан в кратере");
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        ServerLevel l = e.getServer().overworld();
        City c = City.get(e.getServer());
        ticks++;
        if (c.founded) Builder.work(l, c);
        if (c.founded && ticks % 2 == 0) c.wastes.reliefTick(l, c);
        if (ticks % 10 == 0) c.quarters.guard(c, e.getServer());
        if (ticks % 20 == 0) {
            c.tick(l);
            com.frostcity.weather.Weather.tick(l, c);
            if (c.season.live()) Scouts.tick(e.getServer(), c);
            if (ticks % 40 == 0) com.frostcity.people.People.tick(l, c);
            if (ticks % 40 == 20 && c.founded && c.season.live()) { Wilds.tick(l, c); c.happen.tick(l, c); com.frostcity.tech.Machine.tick(l, c); }
            if (ticks % 3000 == 1500 && c.founded) com.frostcity.tech.Radio.tick(e.getServer(), c);
            if (ticks % 100 == 50 && c.founded) com.frostcity.tech.WebMap.snapshot(e.getServer(), c);
            if (ticks % 1200 == 0) { for (ServerPlayer pl : e.getServer().getPlayerList().getPlayers()) c.stat(pl.getUUID(), City.ST_MIN, 1); c.life.check(e.getServer(), c); c.eco.checkContracts(e.getServer(), c); }
            for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) {
                float feel = Body.update(p, c);
                if (ticks % 40 == 0) {
                    Net.Hud h = Net.Hud.of(c, feel, Body.body(p));
                    h.scout = Scouts.line(c, p);
                    h.online = e.getServer().getPlayerCount();
                    java.util.List<Long> tg = new java.util.ArrayList<>();
                    for (var b : Scouts.targets(c, p)) tg.add(b.asLong());
                    for (long v : c.gen.valves) if (!c.gen.fixed.contains(v)) tg.add(v);
                    var lostT = Wilds.lostTarget(c);
                    if (lostT != null && p.distanceToSqr(lostT.x, p.getY(), lostT.z) < 140 * 140) tg.add(BlockPos.containing(lostT.x, p.getY() + 4, lostT.z).asLong());
                    var raid = Wilds.raidTarget(c);
                    if (raid != null) tg.add(raid.asLong());
                    h.targets = tg.stream().mapToLong(Long::longValue).toArray();
                    Net.CH.send(PacketDistributor.PLAYER.with(() -> p), h);
                }
            }
        }
    }

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase == TickEvent.Phase.END && e.player instanceof ServerPlayer p) {
            Body.frost(p);
            if (p.tickCount % 10 == 0) com.frostcity.weather.Weather.trample(p);
        }
    }

    /** Обмороженные пальцы плохо держат кирку. */
    @SubscribeEvent
    public static void breakSpeed(net.minecraftforge.event.entity.player.PlayerEvent.BreakSpeed e) {
        var fx = e.getEntity().getEffect(com.frostcity.Reg.FROSTBITE.get());
        if (fx != null) e.setNewSpeed(e.getNewSpeed() * (1 - 0.22F * (fx.getAmplifier() + 1)));
        if (e.getEntity().hasEffect(com.frostcity.Reg.FROST_FINGERS.get())) e.setNewSpeed(e.getNewSpeed() * 0.88F);
        if (e.getEntity() instanceof ServerPlayer sp && Economy.job(City.get(sp.server), sp.getUUID()) == Economy.Job.MINER) {
            var s = e.getState();
            if (s.is(net.minecraft.tags.BlockTags.COAL_ORES) || s.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD) || s.is(net.minecraft.tags.BlockTags.ICE) || s.is(net.minecraft.tags.BlockTags.IRON_ORES))
                e.setNewSpeed(e.getNewSpeed() * 1.25F);
        }
    }

    /** На третьей стадии раны не заживают сами. */
    @SubscribeEvent
    public static void heal(net.minecraftforge.event.entity.living.LivingHealEvent e) {
        var fx = e.getEntity().getEffect(com.frostcity.Reg.FROSTBITE.get());
        if (fx != null && fx.getAmplifier() >= 2 && e.getEntity() instanceof net.minecraft.world.entity.player.Player) e.setCanceled(true);
    }

    /** Первый вход в город: пролог, книга «Устав Предела» и карта. */
    @SubscribeEvent
    public static void login(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        City c = City.get(p.server);
        Notes.replay(p);
        c.soc.names.put(p.getUUID(), p.getGameProfile().getName());
        Net.CH.send(PacketDistributor.PLAYER.with(() -> p), new Net.Ropes(c.ropes));
        c.life.login(c, p);
        if (!c.founded) return;
        Net.sendSmoke(p.serverLevel(), c, p);
        if (c.season.live()) c.season.welcome(p, c);
        else if (c.season.state == Season.LOBBY) Notes.send(p, Notes.Cat.CITY, "Сезон ещё не начался. Осмотритесь в городе — когда все соберутся, администратор даст старт.", net.minecraft.ChatFormatting.AQUA);
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent e) { CityCmd.register(e.getDispatcher()); }

    /** Снежок в огонь — тушим пожар. */
    @SubscribeEvent
    public static void impact(net.minecraftforge.event.entity.ProjectileImpactEvent e) {
        if (!(e.getProjectile() instanceof net.minecraft.world.entity.projectile.Snowball sb) || !(sb.level() instanceof ServerLevel l)) return;
        City c = City.get(l.getServer());
        c.happen.snowball(l, c, e.getRayTraceResult().getLocation(), sb.getOwner() instanceof ServerPlayer p ? p : null);
    }

    /** Шкуры со зверей Пустоши (охотнику — вдвое). */
    @SubscribeEvent
    public static void drops(net.minecraftforge.event.entity.living.LivingDropsEvent e) {
        var m = e.getEntity();
        if (!m.getTags().contains("frostcity_wild")) return;
        int k = e.getSource().getEntity() instanceof ServerPlayer p && Economy.job(City.get(p.server), p.getUUID()) == Economy.Job.HUNTER ? 2 : 1;
        java.util.List<net.minecraft.world.item.ItemStack> add = new java.util.ArrayList<>();
        if (m instanceof net.minecraft.world.entity.animal.Wolf) add.add(new net.minecraft.world.item.ItemStack(com.frostcity.Reg.WOLF_PELT.get(), k));
        if (m instanceof net.minecraft.world.entity.animal.PolarBear) { add.add(new net.minecraft.world.item.ItemStack(com.frostcity.Reg.BEAR_PELT.get(), 2 * k)); add.add(new net.minecraft.world.item.ItemStack(com.frostcity.Reg.BEAR_FAT.get(), k)); }
        for (var s : add) e.getDrops().add(new net.minecraft.world.entity.item.ItemEntity(m.level(), m.getX(), m.getY() + 0.5, m.getZ(), s));
    }

    /** Охотник: звери бьют слабее. */
    @SubscribeEvent
    public static void hurt(net.minecraftforge.event.entity.living.LivingHurtEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && e.getSource().getEntity() != null && e.getSource().getEntity().getTags().contains("frostcity_wild")
                && Economy.job(City.get(p.server), p.getUUID()) == Economy.Job.HUNTER) e.setAmount(e.getAmount() * 0.7F);
    }

    /** Лекарь лечит других: ПКМ бинтом по игроку. */
    @SubscribeEvent
    public static void interact(net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteract e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !(e.getTarget() instanceof ServerPlayer t)) return;
        var s = p.getItemInHand(e.getHand());
        if (!s.is(com.frostcity.Reg.BANDAGE.get()) || Economy.job(City.get(p.server), p.getUUID()) != Economy.Job.MEDIC) return;
        t.heal(8);
        t.removeEffect(com.frostcity.Reg.FROSTBITE.get());
        t.removeEffect(com.frostcity.Reg.COLD.get());
        if (!p.isCreative()) s.shrink(1);
        City c = City.get(p.server);
        c.merit.merge(p.getUUID(), 10.0, Double::sum);
        c.stat(p.getUUID(), City.ST_HELP, 1);
        t.displayClientMessage(net.minecraft.network.chat.Component.literal("Лекарь " + p.getGameProfile().getName() + " перевязал тебя.").withStyle(net.minecraft.ChatFormatting.GREEN), true);
        p.displayClientMessage(net.minecraft.network.chat.Component.literal("Ты перевязал " + t.getGameProfile().getName() + ".").withStyle(net.minecraft.ChatFormatting.GREEN), true);
        e.setCanceled(true);
    }

    /** Квартиры: чужие не ломают; теплицы: урожай с грядок в продовольственных районах идёт городу. */
    @SubscribeEvent
    public static void breakBlock(net.minecraftforge.event.level.BlockEvent.BreakEvent e) {
        if (!(e.getPlayer() instanceof ServerPlayer p)) return;
        City c = City.get(p.server);
        if (!c.eco.canBuild(p, e.getPos())) { e.setCanceled(true); p.displayClientMessage(net.minecraft.network.chat.Component.literal("Это чужая квартира.").withStyle(net.minecraft.ChatFormatting.RED), true); return; }
        var s = e.getState();
        if (s.getBlock() instanceof net.minecraft.world.level.block.CropBlock crop && crop.isMaxAge(s)) {
            City.Tile t = c.tiles.get(Hex.at(e.getPos().getX() - c.center.getX(), e.getPos().getZ() - c.center.getZ()));
            City.District d = t == null ? null : c.districtOf(t);
            if (d != null && d.type == DType.FOOD) {
                c.stock[Res.FOOD.ordinal()] += 4;
                c.merit.merge(p.getUUID(), 1.5, Double::sum);
                c.stat(p.getUUID(), City.ST_DELIVER, 4);
                if (p.getRandom().nextFloat() < 0.15F) { var st = new net.minecraft.world.item.ItemStack(com.frostcity.Reg.HEATSTAMP.get()); if (!p.getInventory().add(st)) p.drop(st, false); }
                c.setDirty();
            }
        }
    }

    @SubscribeEvent
    public static void place(net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if (!City.get(p.server).eco.canBuild(p, e.getPos())) { e.setCanceled(true); p.displayClientMessage(net.minecraft.network.chat.Component.literal("Это чужая квартира.").withStyle(net.minecraft.ChatFormatting.RED), true); }
    }

    /** Звери и мародёры Пустоши: счёт охотника. */
    @SubscribeEvent
    public static void death(net.minecraftforge.event.entity.living.LivingDeathEvent e) {
        var t = e.getEntity().getTags();
        if (!(t.contains("frostcity_wild") || t.contains("frostcity_raid"))) return;
        if (e.getSource().getEntity() instanceof ServerPlayer p) City.get(p.server).stat(p.getUUID(), City.ST_KILL, 1);
    }

    @SubscribeEvent
    public static void started(net.minecraftforge.event.server.ServerStartingEvent e) { Telegram.load(); com.frostcity.tech.WebMap.start(); }

    @SubscribeEvent
    public static void stopping(net.minecraftforge.event.server.ServerStoppingEvent e) { com.frostcity.tech.WebMap.stop(); }

    /** Речь кандидата у трибуны слышит весь город. */
    @SubscribeEvent
    public static void chat(net.minecraftforge.event.ServerChatEvent e) {
        City c = City.get(e.getPlayer().server);
        if (c.civ.speech(c, e.getPlayer(), e.getRawText())) e.setCanceled(true);
    }

    /** Урна на площади во время выборов. */
    @SubscribeEvent
    public static void urn(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof net.minecraft.server.level.ServerPlayer p)) return;
        City c = City.get(p.server);
        if (!c.soc.election || !e.getPos().equals(Civic.tribune(c).offset(0, 0, 3))) return;
        c.civ.ballot(c, p);
        e.setCanceled(true);
    }
}
