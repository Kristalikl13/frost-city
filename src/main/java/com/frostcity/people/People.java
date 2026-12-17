package com.frostcity.people;

import com.frostcity.FrostCity;
import com.frostcity.city.City;
import com.frostcity.city.DType;
import com.frostcity.city.Faction;
import com.frostcity.city.Hex;
import com.frostcity.city.Notes;
import com.frostcity.city.Res;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Живой город: горожане на улицах (сколько — по населению, ночью и в бурю меньше), протесты недовольных фракций
 * и митинги довольных на площади у генератора. Протест бьёт по напряжению и рабочим рукам; распорядитель может
 * выслушать (теплоталоны) или разогнать (доверие падает).
 */
public final class People {
    private People() {}

    static final RandomSource R = RandomSource.create();
    public static final int SKINS = 12;

    /** Протест (1) или митинг (2) фракции и когда начался (мс). */
    public static final Map<Faction, int[]> EVENT = new EnumMap<>(Faction.class);
    static final Map<Faction, Long> STARTED = new EnumMap<>(Faction.class), COOLDOWN = new EnumMap<>(Faction.class);

    public static int state(Faction f) { int[] e = EVENT.get(f); return e == null ? 0 : e[0]; }

    public static int protests() { int n = 0; for (int[] e : EVENT.values()) if (e[0] == 1) n++; return n; }

    public static int rallies() { int n = 0; for (int[] e : EVENT.values()) if (e[0] == 2) n++; return n; }

    // ================================================================== раз в 2 секунды
    public static void tick(ServerLevel l, City c) {
        if (!c.founded) return;
        events(l, c);
        c.soc.protestTension = protests() * 6 - rallies() * 3;
        var type = com.frostcity.Reg.CITIZEN.get();
        List<Citizen> all = l.getEntities(type, new AABB(c.center).inflate(400, 128, 400), e -> true);
        int storm = c.story.stormLevel;
        long tod = l.getDayTime() % 24000;
        boolean night = tod > 13000 && tod < 23000;
        double cityR = cityRadius(c);
        // лишних — убрать: далеко от игроков, буря, ночь
        for (Citizen e : all) {
            if (e.role() != Citizen.WALKER) continue;
            boolean far = l.getNearestPlayer(e, 80) == null;
            if (far || (storm >= 3) || (storm == 2 && R.nextFloat() < 0.05F)) e.discard();
        }
        // протестующие и митингующие
        for (Faction f : Faction.values()) crowd(l, c, all, f);
        // новые прохожие возле игроков в городе
        int base = (int) Math.max(3, Math.min(16, c.pop / 350));
        double k = (night ? 0.4 : 1) * (storm == 0 ? 1 : storm == 1 ? 0.6 : storm == 2 ? 0.25 : 0);
        int want = (int) Math.round(base * k);
        for (ServerPlayer p : l.players()) {
            if (p.distanceToSqr(c.center.getX(), p.getY(), c.center.getZ()) > (cityR + 20) * (cityR + 20)) continue;
            long near = all.stream().filter(e -> e.role() == Citizen.WALKER && e.distanceToSqr(p) < 48 * 48 && !e.isRemoved()).count();
            for (int i = 0; i < Math.min(2, want - near); i++) spawnWalker(l, c, p);
        }
    }

    static double cityRadius(City c) {
        double r = 30;
        for (City.Tile t : c.tiles.values())
            if (t.state == City.TState.BUILT) r = Math.max(r, Math.hypot(Hex.cx(t.q, t.r), Hex.cz(t.q, t.r)) + 18);
        return r;
    }

    /** Точка на улице или площади застроенного города рядом с игроком. */
    public static BlockPos street(ServerLevel l, City c, Vec3 near, double rMin, double rMax) {
        for (int tries = 0; tries < 24; tries++) {
            double a = R.nextDouble() * Math.PI * 2, d = rMin + R.nextDouble() * (rMax - rMin);
            int x = (int) Math.floor(near.x + Math.cos(a) * d), z = (int) Math.floor(near.z + Math.sin(a) * d);
            int ox = x - c.center.getX(), oz = z - c.center.getZ();
            City.Tile t = c.tiles.get(Hex.at(ox, oz));
            if (t == null || t.state != City.TState.BUILT) continue;
            int lx = ox - Hex.cx(t.q, t.r), lz = oz - Hex.cz(t.q, t.r);
            boolean central = t.q == 0 && t.r == 0;
            if (!central && Hex.edge(lx, lz) > 2.6) continue;      // только улицы между районами
            if (!l.hasChunk(x >> 4, z >> 4)) continue;
            int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos p = new BlockPos(x, y, z);
            if (!l.getBlockState(p.below()).isFaceSturdy(l, p.below(), net.minecraft.core.Direction.UP) && !l.getBlockState(p).is(net.minecraft.world.level.block.Blocks.SNOW)) continue;
            if (!l.getBlockState(p.above()).isAir()) continue;
            if (Math.abs(y - c.center.getY()) > 12) continue;
            return p;
        }
        return null;
    }

    static void spawnWalker(ServerLevel l, City c, ServerPlayer p) {
        BlockPos at = street(l, c, p.position(), 14, 40);
        if (at == null) return;
        Citizen e = com.frostcity.Reg.CITIZEN.get().create(l);
        if (e == null) return;
        e.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, R.nextFloat() * 360, 0);
        e.setup(R.nextInt(SKINS), Citizen.WALKER, -1);
        e.restrictTo(at, 28);
        l.addFreshEntity(e);
    }

    // ================================================================== протесты и митинги
    static void events(ServerLevel l, City c) {
        long now = System.currentTimeMillis();
        long day = Math.max(60_000L, (long) (c.weekMs / Math.max(0.01, c.speed)));
        for (Faction f : Faction.values()) {
            boolean active = c.soc.active.getOrDefault(f, false);
            double tr = c.soc.trust.getOrDefault(f, 50.0);
            int st = state(f);
            if (!active) { if (st != 0) end(l, c, f, null); continue; }
            if (st == 0 && now > COOLDOWN.getOrDefault(f, 0L)) {
                if (tr < 30) start(l, c, f, 1);
                else if (tr > 82) start(l, c, f, 2);
            } else if (st == 1 && (tr >= 40 || now - STARTED.get(f) > 2 * day)) end(l, c, f, tr >= 40 ? "Протест фракции «" + f.ru + "» утих: её услышали." : "Протест фракции «" + f.ru + "» выдохся.");
            else if (st == 2 && now - STARTED.get(f) > day / 2) end(l, c, f, null);
        }
    }

    static final String[][] SLOGANS = {
            {"Хлеба и тепла!", "Хватит молчать!", "Город — это мы!", "Распорядителя к ответу!", "Где наши пайки?"},
            {"Слава Пределу!", "Огонь горит!", "Мы с тобой, распорядитель!", "Выстоим!", "За город!"}};

    public static void forceStart(ServerLevel l, City c, Faction f, int kind) { start(l, c, f, kind); }

    static void start(ServerLevel l, City c, Faction f, int kind) {
        EVENT.put(f, new int[]{kind, 0});
        STARTED.put(f, System.currentTimeMillis());
        c.setDirty();
        if (kind == 1) {
            c.broadcast("Протест! Фракция «" + f.ru + "» вышла на площадь у генератора: доверие к распорядителю упало. Напряжение растёт, часть рабочих бросила смены.", ChatFormatting.RED);
            ServerPlayer st = c.steward == null ? null : l.getServer().getPlayerList().getPlayer(c.steward);
            if (st != null) Notes.send(st, Notes.Cat.COUNCIL, "Фракция «" + f.ru + "» протестует. Выслушать — 40 теплоталонов, доверие +10. Разогнать — протест кончится, но доверие −12 и напряжение вырастет.",
                    ChatFormatting.GOLD, "Выслушать|/city protest hear " + f.name().toLowerCase(), "Разогнать|/city protest disperse " + f.name().toLowerCase());
        } else c.broadcast("Митинг на площади: фракция «" + f.ru + "» поддерживает распорядителя. Напряжение спадает, люди работают охотнее.", ChatFormatting.GREEN);
    }

    public static void end(ServerLevel l, City c, Faction f, String msg) {
        EVENT.remove(f);
        COOLDOWN.put(f, System.currentTimeMillis() + 10 * 60_000L);
        for (Citizen e : l.getEntities(com.frostcity.Reg.CITIZEN.get(), new AABB(c.center).inflate(200, 64, 200), e -> e.faction() == f.ordinal() && e.role() != Citizen.WALKER)) e.discard();
        if (msg != null) c.broadcast(msg, ChatFormatting.GRAY);
        c.setDirty();
    }

    /** Ответ распорядителя на протест. */
    public static void answer(City c, ServerPlayer p, Faction f, boolean hear) {
        if (!c.canAct(p)) { City.say(p, "Отвечает протестующим распорядитель.", ChatFormatting.RED); return; }
        if (state(f) != 1) { City.say(p, "Фракция «" + f.ru + "» сейчас не протестует.", ChatFormatting.GRAY); return; }
        ServerLevel l = p.serverLevel();
        if (hear) {
            if (c.stock[Res.HEATSTAMPS.ordinal()] < 40) { City.say(p, "Нужно 40 теплоталонов.", ChatFormatting.RED); return; }
            c.stock[Res.HEATSTAMPS.ordinal()] -= 40;
            c.soc.trust.merge(f, 10.0, (a, b) -> Math.min(100, a + b));
            end(l, c, f, "Распорядитель вышел к протестующим «" + f.ru + "» и выслушал их. Обещаны перемены — люди расходятся.");
        } else {
            c.soc.trust.merge(f, -12.0, (a, b) -> Math.max(0, a + b));
            c.soc.tension = Math.min(100, c.soc.tension + 8);
            end(l, c, f, "Стража разогнала протест фракции «" + f.ru + "». Город запомнит.");
        }
    }

    static void crowd(ServerLevel l, City c, List<Citizen> all, Faction f) {
        int st = state(f);
        if (st == 0) return;
        if (l.getNearestPlayer(c.center.getX(), c.center.getY(), c.center.getZ(), 120, false) == null) return;
        long have = all.stream().filter(e -> e.faction() == f.ordinal() && e.role() == st && !e.isRemoved()).count();
        int want = st == 1 ? 12 : 9;
        // своё место на площади для каждой фракции — по кругу у генератора
        double a = f.ordinal() * Math.PI / 4;
        Vec3 spot = new Vec3(c.center.getX() + 0.5 + Math.cos(a) * 17, c.center.getY() + 1, c.center.getZ() + 0.5 + Math.sin(a) * 17);
        BlockPos g = BlockPos.containing(spot);
        int gy = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, g.getX(), g.getZ());
        Vec3 gather = new Vec3(spot.x, gy, spot.z);
        for (int i = 0; i < Math.min(3, want - have); i++) {
            BlockPos at = street(l, c, gather, 4, 16);
            if (at == null) at = BlockPos.containing(gather);
            Citizen e = com.frostcity.Reg.CITIZEN.get().create(l);
            if (e == null) return;
            e.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, R.nextFloat() * 360, 0);
            e.setup(R.nextInt(SKINS), st, f.ordinal());
            e.gather = gather.add(R.nextDouble() * 5 - 2.5, 0, R.nextDouble() * 5 - 2.5);
            e.setItemSlot(EquipmentSlot.MAINHAND, banner(f));
            e.setDropChance(EquipmentSlot.MAINHAND, 0);
            if (R.nextFloat() < 0.4F) {
                String[] s = SLOGANS[st - 1];
                e.setCustomName(Component.literal(s[R.nextInt(s.length)]).withStyle(st == 1 ? ChatFormatting.RED : ChatFormatting.GREEN));
                e.setCustomNameVisible(true);
            }
            l.addFreshEntity(e);
        }
    }

    static ItemStack banner(Faction f) {
        DyeColor col = switch (f) {
            case COMMUNE -> DyeColor.RED;
            case ENGINEERS -> DyeColor.BLUE;
            case GUILD -> DyeColor.YELLOW;
            case REBORN -> DyeColor.CYAN;
            case ARTEL -> DyeColor.BROWN;
            case HEARTH -> DyeColor.ORANGE;
            case WARDENS -> DyeColor.GRAY;
            case ICECLANS -> DyeColor.LIGHT_BLUE;
        };
        return new ItemStack(switch (col) {
            case RED -> Items.RED_BANNER;
            case BLUE -> Items.BLUE_BANNER;
            case YELLOW -> Items.YELLOW_BANNER;
            case CYAN -> Items.CYAN_BANNER;
            case BROWN -> Items.BROWN_BANNER;
            case ORANGE -> Items.ORANGE_BANNER;
            case GRAY -> Items.GRAY_BANNER;
            default -> Items.LIGHT_BLUE_BANNER;
        });
    }

    // ================================================================== что говорит горожанин
    public static String say(City c, Citizen e) {
        Faction f = e.factionOrNull();
        if (e.role() == Citizen.PROTEST && f != null) return "Мы, «" + f.ru + "», не уйдём, пока нас не услышат!";
        if (e.role() == Citizen.RALLY && f != null) return "«" + f.ru + "» за распорядителя! Выстоим!";
        java.util.List<String> o = new java.util.ArrayList<>();
        double[] t = c.trouble;
        if (c.story.stormLevel >= 2) o.add("Буря... К огню бы, к генератору поближе.");
        if (t[0] > 40) o.add("В бараках иней на стенах. Дети кашляют.");
        if (t[1] > 40) o.add("Паёк опять урезали. Сколько так протянем?");
        if (t[2] > 40) o.add("Грязь кругом, мусор не вывозят.");
        if (t[3] > 40) o.add("В лазарете мест нет. Лихорадка ходит по кварталам.");
        if (t[4] > 40) o.add("Вечером одной ходить страшно — грабят.");
        if (c.soc.tension > 60) o.add("Злые все. Того и гляди, на площадь выйдем.");
        if (c.heatRatio < 0.8) o.add("Генератор не тянет, а угля мало.");
        if (c.pop > c.shelter) o.add("Спим по очереди, крыши на всех нет.");
        if (o.isEmpty()) {
            o.add("Тепло сегодня. Ну, для Предела тепло.");
            o.add("Говорят, разведчики нашли в Пустоши старую шахту.");
            o.add("Генератор гудит — значит, живём.");
            o.add("Сын пошёл на склад, уголь носить. Заплатят талонами.");
            o.add("Распорядитель вроде дело знает. Посмотрим.");
        }
        return o.get(Math.floorMod(e.getId() * 31 + (int) (e.level().getGameTime() / 400), o.size()));
    }
}
