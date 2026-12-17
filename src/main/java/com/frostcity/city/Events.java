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
            var sp = l.getSharedSpawnPos();
            int y = l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sp.getX(), sp.getZ()) - 1;
            c.found(l, new net.minecraft.core.BlockPos(sp.getX(), y, sp.getZ()), 5);
            l.setDefaultSpawnPos(new net.minecraft.core.BlockPos(sp.getX() + 5, y + 1, sp.getZ() + 18), 0);
            FrostCity.LOG.info("Город Стужи основан у точки появления {}", sp);
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        ServerLevel l = e.getServer().overworld();
        City c = City.get(e.getServer());
        ticks++;
        if (c.founded) Builder.work(l, c);
        if (ticks % 10 == 0) c.quarters.guard(c, e.getServer());
        if (ticks % 20 == 0) {
            c.tick(l);
            com.frostcity.weather.Weather.tick(l, c);
            if (c.season.live()) Scouts.tick(e.getServer(), c);
            if (ticks % 40 == 0) com.frostcity.people.People.tick(l, c);
            if (ticks % 40 == 20 && c.founded && c.season.live()) { Wilds.tick(l, c); c.happen.tick(l, c); }
            if (ticks % 1200 == 0) { for (ServerPlayer pl : e.getServer().getPlayerList().getPlayers()) c.stat(pl.getUUID(), City.ST_MIN, 1); c.life.check(e.getServer(), c); }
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

    /** Звери и мародёры Пустоши: счёт охотника. */
    @SubscribeEvent
    public static void death(net.minecraftforge.event.entity.living.LivingDeathEvent e) {
        var t = e.getEntity().getTags();
        if (!(t.contains("frostcity_wild") || t.contains("frostcity_raid"))) return;
        if (e.getSource().getEntity() instanceof ServerPlayer p) City.get(p.server).stat(p.getUUID(), City.ST_KILL, 1);
    }

    @SubscribeEvent
    public static void started(net.minecraftforge.event.server.ServerStartingEvent e) { Telegram.load(); }
}
