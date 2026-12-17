package com.frostcity.city;

import com.frostcity.Reg;
import com.frostcity.people.Citizen;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.PolarBear;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Живая Пустошь: вмёрзшие находки под снегом, волчьи стаи и белые медведи (ночью и в бурю), заблудившиеся разведчики,
 * которых надо привести домой, караван Гильдии на площади, набеги мародёров на аванпосты, огни второго города.
 */
public final class Wilds {
    private Wilds() {}

    static final RandomSource R = RandomSource.create();
    static final String TAG = "frostcity_wild";

    // ------------------------------------------------------------------ состояние (в City)
    public static final class State {
        public long caravanUntil, nextCaravan, raidUntil, nextRaid;
        public int raidSite = -1, raiders;
        public BlockPos lostAt;
        public long lostUntil, nextLost;
        public boolean lightsSeen;

        public CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putLong("cu", caravanUntil); t.putLong("nc", nextCaravan); t.putLong("ru", raidUntil); t.putLong("nr", nextRaid); t.putInt("rs", raidSite);
            if (lostAt != null) t.putLong("la", lostAt.asLong());
            t.putLong("lu", lostUntil); t.putLong("nl", nextLost); t.putBoolean("ls", lightsSeen);
            return t;
        }

        public void load(CompoundTag t) {
            caravanUntil = t.getLong("cu"); nextCaravan = t.getLong("nc"); raidUntil = t.getLong("ru"); nextRaid = t.getLong("nr"); raidSite = t.contains("rs") ? t.getInt("rs") : -1;
            lostAt = t.contains("la") ? BlockPos.of(t.getLong("la")) : null;
            lostUntil = t.getLong("lu"); nextLost = t.getLong("nl"); lightsSeen = t.getBoolean("ls");
        }
    }

    static long day(City c) { return Math.max(60_000L, (long) (c.weekMs / Math.max(0.01, c.speed) / 7)); }

    /** Раз в 2 секунды, когда сезон идёт. */
    public static void tick(ServerLevel l, City c) {
        long now = System.currentTimeMillis();
        long tod = l.getDayTime() % 24000;
        boolean night = tod > 13000 && tod < 23000;
        double cityR = com.frostcity.people.People.cityRadius(c);
        for (ServerPlayer p : l.players()) {
            if (p.isCreative() || p.isSpectator()) continue;
            double d = Math.hypot(p.getX() - c.center.getX(), p.getZ() - c.center.getZ());
            if (d < cityR + 30) continue;
            finds(l, c, p);
            predators(l, c, p, night);
            if (!c.wilds.lightsSeen && night && d > 260) secondCity(l, c, p);
        }
        cleanup(l, c, night);
        lost(l, c, now);
        caravan(l, c, now);
        raids(l, c, now, night);
    }

    // ------------------------------------------------------------------ 41: находки под снегом
    static void finds(ServerLevel l, City c, ServerPlayer p) {
        if (R.nextFloat() > 0.025F) return;
        find(l, p);
    }

    public static BlockPos find(ServerLevel l, ServerPlayer p) {
        if (p.getPersistentData().getLong("fc_find") > System.currentTimeMillis()) return null;
        double a = R.nextDouble() * Math.PI * 2, r = 18 + R.nextDouble() * 22;
        int x = (int) (p.getX() + Math.cos(a) * r), z = (int) (p.getZ() + Math.sin(a) * r);
        if (!l.hasChunk(x >> 4, z >> 4)) return null;
        int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos at = new BlockPos(x, y, z);
        if (!l.getBlockState(at.below()).isFaceSturdy(l, at.below(), net.minecraft.core.Direction.UP) && !l.getBlockState(at).is(net.minecraft.world.level.block.Blocks.SNOW)) return null;
        l.setBlock(at, Reg.FROZEN_CRATE.get().defaultBlockState(), 3);
        p.getPersistentData().putLong("fc_find", System.currentTimeMillis() + 4 * 60_000L);
        p.displayClientMessage(Component.literal("Что-то торчит из-под снега неподалёку…").withStyle(ChatFormatting.AQUA), true);
        return at;
    }

    public static List<ItemStack> findLoot(RandomSource r) {
        List<ItemStack> out = new ArrayList<>();
        int roll = r.nextInt(100);
        if (roll < 30) out.add(new ItemStack(Items.COAL, 6 + r.nextInt(14)));
        else if (roll < 50) { out.add(new ItemStack(Items.BREAD, 2 + r.nextInt(4))); out.add(new ItemStack(Items.DRIED_KELP, 4 + r.nextInt(8))); }
        else if (roll < 65) out.add(new ItemStack(Items.IRON_INGOT, 2 + r.nextInt(5)));
        else if (roll < 78) out.add(new ItemStack(Reg.HEATSTAMP.get(), 2 + r.nextInt(6)));
        else if (roll < 86) out.add(new ItemStack(Reg.BANDAGE.get(), 2 + r.nextInt(3)));
        else if (roll < 92) out.add(new ItemStack(Reg.HANDWARMER.get()));
        else if (roll < 97) out.add(new ItemStack(Items.SPYGLASS));
        else out.add(new ItemStack(Reg.OINTMENT.get(), 2));
        if (r.nextFloat() < 0.3F) out.add(new ItemStack(Items.PAPER, 1 + r.nextInt(3)));
        return out;
    }

    // ------------------------------------------------------------------ 42: волки и медведи
    static void predators(ServerLevel l, City c, ServerPlayer p, boolean night) {
        int storm = c.story.stormLevel;
        float chance = (night ? 0.012F : 0.002F) + storm * 0.006F;
        if (R.nextFloat() > chance) return;
        if (!l.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(48), e -> e.getTags().contains(TAG)).isEmpty()) return;
        pack(l, p, R.nextFloat() < 0.25F);
    }

    /** Стая волков или медведь рядом с игроком (и для съёмки). */
    public static void pack(ServerLevel l, ServerPlayer p, boolean bear) {
        int n = bear ? 1 : 3 + R.nextInt(3);
        double a = R.nextDouble() * Math.PI * 2;
        for (int i = 0; i < n; i++) {
            int x = (int) (p.getX() + Math.cos(a) * 26 + R.nextInt(5) - 2), z = (int) (p.getZ() + Math.sin(a) * 26 + R.nextInt(5) - 2);
            if (!l.hasChunk(x >> 4, z >> 4)) continue;
            int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            Mob m = bear ? EntityType.POLAR_BEAR.create(l) : EntityType.WOLF.create(l);
            if (m == null) continue;
            m.moveTo(x + 0.5, y, z + 0.5, R.nextFloat() * 360, 0);
            m.finalizeSpawn(l, l.getCurrentDifficultyAt(m.blockPosition()), MobSpawnType.EVENT, null, null);
            m.addTag(TAG);
            if (m instanceof Wolf w) { w.setRemainingPersistentAngerTime(20 * 120); w.setPersistentAngerTarget(p.getUUID()); w.setTarget(p); w.setCustomName(Component.literal("Голодный волк").withStyle(ChatFormatting.GRAY)); }
            if (m instanceof PolarBear b) { b.setRemainingPersistentAngerTime(20 * 120); b.setPersistentAngerTarget(p.getUUID()); b.setTarget(p); b.setCustomName(Component.literal("Белый медведь").withStyle(ChatFormatting.WHITE)); }
            l.addFreshEntity(m);
        }
        p.displayClientMessage(Component.literal(bear ? "Из метели доносится рёв — медведь!" : "Вой совсем рядом. Волки взяли след.").withStyle(ChatFormatting.RED), true);
    }

    static void cleanup(ServerLevel l, City c, boolean night) {
        for (Mob m : l.getEntitiesOfClass(Mob.class, new AABB(c.center).inflate(3000, 256, 3000), e -> e.getTags().contains(TAG))) {
            if (l.getNearestPlayer(m, 96) == null || (!night && c.story.stormLevel == 0 && m.tickCount > 20 * 120)) m.discard();
        }
    }

    // ------------------------------------------------------------------ 49: огни второго города
    static void secondCity(ServerLevel l, City c, ServerPlayer p) {
        c.wilds.lightsSeen = true;
        c.setDirty();
        c.broadcast(p.getGameProfile().getName() + " видел на горизонте, далеко на севере, слабое зарево. Огни. Там, во льдах, горит чужой генератор — мы не одни.", ChatFormatting.GOLD);
    }

    // ------------------------------------------------------------------ 46: заблудившийся разведчик
    static void lost(ServerLevel l, City c, long now) {
        var st = c.wilds;
        if (st.lostAt == null) {
            if (now < st.nextLost || l.players().isEmpty()) return;
            st.nextLost = now + 2 * day(c) + R.nextInt((int) Math.min(Integer.MAX_VALUE, day(c)));
            double a = R.nextDouble() * Math.PI * 2, r = 180 + R.nextDouble() * 160;
            int x = (int) (c.center.getX() + Math.cos(a) * r), z = (int) (c.center.getZ() + Math.sin(a) * r);
            st.lostAt = new BlockPos(x, 0, z);
            st.lostUntil = now + day(c);
            c.setDirty();
            Notes.all(l.getServer(), c, Notes.Cat.WASTES, "Сигнальная ракета в Пустоши! Разведчик заблудился в метели: " + Math.round(r) + " м от города, к " + dir(a) + ". Найди и приведи его домой (ПКМ — пойдёт за тобой).", ChatFormatting.AQUA);
            return;
        }
        if (now > st.lostUntil) { st.lostAt = null; c.broadcast("Пропавшего разведчика так и не нашли. Мороз его забрал.", ChatFormatting.GRAY); c.setDirty(); return; }
        var all = l.getEntitiesOfClass(Citizen.class, new AABB(st.lostAt).inflate(400, 256, 400), e -> e.role() == Citizen.LOST && !e.getTags().contains("frostcity_event"));
        if (all.isEmpty()) {
            if (l.getNearestPlayer(st.lostAt.getX(), 80, st.lostAt.getZ(), 64, false) == null || !l.hasChunk(st.lostAt.getX() >> 4, st.lostAt.getZ() >> 4)) return;
            int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, st.lostAt.getX(), st.lostAt.getZ());
            Citizen e = Reg.CITIZEN.get().create(l);
            if (e == null) return;
            e.moveTo(st.lostAt.getX() + 0.5, y, st.lostAt.getZ() + 0.5, 0, 0);
            e.setup(R.nextInt(com.frostcity.people.People.SKINS), Citizen.LOST, -1);
            e.setCustomName(Component.literal("Заблудившийся разведчик").withStyle(ChatFormatting.AQUA));
            e.setCustomNameVisible(true);
            l.addFreshEntity(e);
            l.sendParticles(net.minecraft.core.particles.ParticleTypes.FIREWORK, e.getX(), y + 12, e.getZ(), 60, 0.5, 2, 0.5, 0.1);
            return;
        }
        Citizen e = all.get(0);
        if (Math.hypot(e.getX() - c.center.getX(), e.getZ() - c.center.getZ()) < com.frostcity.people.People.cityRadius(c) - 10) {
            ServerPlayer hero = e.victim == null ? null : l.getServer().getPlayerList().getPlayer(e.victim);
            if (hero != null) {
                c.merit.merge(hero.getUUID(), 60.0, Double::sum);
                ItemStack pay = new ItemStack(Reg.HEATSTAMP.get(), 15);
                if (!hero.getInventory().add(pay)) hero.drop(pay, false);
            }
            c.pop += 1;
            c.broadcast("Разведчик вернулся домой живым" + (hero != null ? " — его привёл " + hero.getGameProfile().getName() + " (+15 теплоталонов)" : "") + ". Он принёс карту: на Пустоши открыто новое место.", ChatFormatting.GREEN);
            for (var s : c.wastes.sites) if (!s.known) { s.known = true; break; }
            e.discard();
            st.lostAt = null;
            c.setDirty();
        }
    }

    public static Vec3 lostTarget(City c) { return c.wilds.lostAt == null ? null : Vec3.atCenterOf(c.wilds.lostAt); }

    static String dir(double a) {
        String[] d = {"востоку", "юго-востоку", "югу", "юго-западу", "западу", "северо-западу", "северу", "северо-востоку"};
        return d[(int) Math.floorMod(Math.round(a / (Math.PI / 4)), 8)];
    }

    // ------------------------------------------------------------------ 50: караван Гильдии
    static void caravan(ServerLevel l, City c, long now) {
        var st = c.wilds;
        if (st.caravanUntil > 0 && now > st.caravanUntil) {
            st.caravanUntil = 0;
            for (var e : l.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new AABB(c.center).inflate(120, 64, 120), e -> e.getTags().contains("frostcity_caravan"))) e.discard();
            c.broadcast("Караван Гильдии ушёл в Пустошь.", ChatFormatting.GRAY);
            c.setDirty();
        }
        if (st.caravanUntil == 0 && now > st.nextCaravan && !l.players().isEmpty()) {
            if (st.nextCaravan == 0) { st.nextCaravan = now + day(c); return; }
            st.nextCaravan = now + 3 * day(c);
            st.caravanUntil = now + Math.min(15 * 60_000L, day(c) / 2);
            c.setDirty();
            Notes.all(l.getServer(), c, Notes.Cat.CITY, "На площадь пришёл караван Гильдии! Торговец у генератора меняет товары на теплоталоны (ПКМ по торговцу).", ChatFormatting.GOLD);
            c.gen.horn(l, c, 1, null);
        }
        if (st.caravanUntil > 0 && l.getNearestPlayer(c.center.getX(), c.center.getY(), c.center.getZ(), 96, false) != null) {
            var have = l.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new AABB(c.center).inflate(100, 64, 100), e -> e.getTags().contains("frostcity_caravan"));
            if (!have.isEmpty()) return;
            double a = 0.8;
            Vec3 at = new Vec3(c.center.getX() + 0.5 + Math.cos(a) * 21, 0, c.center.getZ() + 0.5 + Math.sin(a) * 21);
            int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) at.x, (int) at.z);
            Citizen t = Reg.CITIZEN.get().create(l);
            if (t == null) return;
            t.moveTo(at.x, y, at.z, 0, 0);
            t.setup(4, Citizen.TRADER, Faction.GUILD.ordinal());
            t.gather = new Vec3(at.x, y, at.z);
            t.look = new Vec3(c.center.getX(), y, c.center.getZ());
            t.addTag("frostcity_caravan");
            t.setCustomName(Component.literal("Торговец Гильдии").withStyle(ChatFormatting.GOLD));
            t.setCustomNameVisible(true);
            t.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.YELLOW_BANNER));
            l.addFreshEntity(t);
            for (int i = 0; i < 3; i++) {
                var lm = EntityType.LLAMA.create(l);
                if (lm == null) continue;
                lm.moveTo(at.x + Math.cos(a + 1.6) * (2 + i * 1.6), y, at.z + Math.sin(a + 1.6) * (2 + i * 1.6), R.nextFloat() * 360, 0);
                lm.setTamed(true);
                lm.addTag("frostcity_caravan");
                lm.setPersistenceRequired();
                l.addFreshEntity(lm);
            }
        }
    }

    /** Товары каравана: цена в теплоталонах → что получаешь. */
    public static final Object[][] GOODS = {
            {6, Items.COAL, 24, "24 угля"}, {10, Items.IRON_INGOT, 8, "8 железа"}, {8, Items.BREAD, 12, "12 хлеба"},
            {12, Items.LEATHER, 10, "10 кожи"}, {14, Items.WHITE_WOOL, 16, "16 шерсти"}, {30, Items.SPYGLASS, 1, "подзорная труба"}};

    public static void trade(City c, ServerPlayer p, int i) {
        if (c.wilds.caravanUntil == 0) { City.say(p, "Каравана сейчас нет.", ChatFormatting.GRAY); return; }
        if (i < 0 || i >= GOODS.length) {
            StringBuilder s = new StringBuilder("Торговец Гильдии: «Всё честно — платишь талонами.»");
            String[] acts = new String[GOODS.length];
            for (int k = 0; k < GOODS.length; k++) acts[k] = GOODS[k][3] + " за " + GOODS[k][0] + "|/city caravan " + k;
            Notes.send(p, Notes.Cat.PERSONAL, s.toString(), ChatFormatting.GOLD, acts);
            return;
        }
        int price = (int) GOODS[i][0];
        if (p.getInventory().countItem(Reg.HEATSTAMP.get()) < price) { City.say(p, "Не хватает теплоталонов: нужно " + price + ".", ChatFormatting.RED); return; }
        int left = price;
        for (int k = 0; k < p.getInventory().getContainerSize() && left > 0; k++) {
            ItemStack s = p.getInventory().getItem(k);
            if (s.is(Reg.HEATSTAMP.get())) { int t = Math.min(left, s.getCount()); s.shrink(t); left -= t; }
        }
        ItemStack got = new ItemStack((net.minecraft.world.item.Item) GOODS[i][1], (int) GOODS[i][2]);
        if (!p.getInventory().add(got)) p.drop(got, false);
        c.stock[Res.HEATSTAMPS.ordinal()] += price * 0.3;   // пошлина в казну
        p.playNotifySound(net.minecraft.sounds.SoundEvents.VILLAGER_YES, net.minecraft.sounds.SoundSource.NEUTRAL, 1F, 1F);
        City.say(p, "Куплено: " + GOODS[i][3] + ".", ChatFormatting.GREEN);
    }

    // ------------------------------------------------------------------ 45: набеги мародёров на аванпосты
    static void raids(ServerLevel l, City c, long now, boolean night) {
        var st = c.wilds;
        if (st.raidSite >= 0) {
            Wastes.Site s = c.wastes.site(st.raidSite);
            if (s == null) { st.raidSite = -1; return; }
            var alive = l.getEntitiesOfClass(Pillager.class, new AABB(new BlockPos(s.x, s.y, s.z)).inflate(80, 64, 80), e -> e.getTags().contains("frostcity_raid"));
            boolean near = l.getNearestPlayer(s.x, s.y, s.z, 64, false) != null;
            if (near && st.raiders == 0) {      // игроки пришли — мародёры появляются
                for (int i = 0; i < 5; i++) {
                    Pillager m = EntityType.PILLAGER.create(l);
                    if (m == null) continue;
                    int x = s.x + R.nextInt(21) - 10, z = s.z + R.nextInt(21) - 10;
                    m.moveTo(x + 0.5, l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z + 0.5, R.nextFloat() * 360, 0);
                    m.finalizeSpawn(l, l.getCurrentDifficultyAt(m.blockPosition()), MobSpawnType.EVENT, null, null);
                    m.addTag("frostcity_raid");
                    m.setCustomName(Component.literal("Мародёр").withStyle(ChatFormatting.DARK_RED));
                    m.setPersistenceRequired();
                    l.addFreshEntity(m);
                }
                st.raiders = 5;
                c.setDirty();
            } else if (st.raiders > 0 && alive.isEmpty() && near) {
                c.broadcast("Аванпост «" + s.kind.ru + "» отбит! Мародёры бежали. Отряды благодарят защитников.", ChatFormatting.GREEN);
                for (ServerPlayer p : l.players()) if (p.distanceToSqr(s.x, s.y, s.z) < 80 * 80) { c.merit.merge(p.getUUID(), 50.0, Double::sum); ItemStack pay = new ItemStack(Reg.HEATSTAMP.get(), 10); if (!p.getInventory().add(pay)) p.drop(pay, false); }
                st.raidSite = -1; st.raiders = 0; c.setDirty();
            } else if (now > st.raidUntil) {
                c.broadcast("Мародёры разграбили аванпост «" + s.kind.ru + "»: тропу засыпало, неделю он ничего не даст.", ChatFormatting.RED);
                s.outpost = false;
                st.raidSite = -1; st.raiders = 0;
                for (var m : alive) m.discard();
                c.setDirty();
            }
            return;
        }
        if (now < st.nextRaid || !night) return;
        List<Wastes.Site> op = new ArrayList<>();
        for (var s : c.wastes.sites) if (s.outpost && s.placed) op.add(s);
        if (op.isEmpty()) return;
        st.nextRaid = now + 3 * day(c);
        Wastes.Site s = op.get(R.nextInt(op.size()));
        st.raidSite = s.id;
        st.raidUntil = now + day(c) / 2;
        st.raiders = 0;
        c.setDirty();
        Notes.all(l.getServer(), c, Notes.Cat.WASTES, "Набег! Мародёры осадили аванпост «" + s.kind.ru + "» (" + s.dist(c) + " м). Успейте отбить его до утра — иначе тропу засыплет.", ChatFormatting.RED);
    }

    public static BlockPos raidTarget(City c) {
        if (c.wilds.raidSite < 0) return null;
        var s = c.wastes.site(c.wilds.raidSite);
        return s == null ? null : new BlockPos(s.x, s.y + 2, s.z);
    }
}
