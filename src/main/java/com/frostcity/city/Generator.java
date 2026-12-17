package com.frostcity.city;

import com.frostcity.Reg;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Машинный зал генератора: перегрузка и её износ, аварии с ремонтом вентилей, паровые ядра,
 * резервный котёл на материалах, ручная подбросака угля в топки и паровой гудок.
 */
public final class Generator {
    /** Износ 0..100: растёт в режиме 4 (перегрузка), медленно в режиме 3, падает в 1–2. На 100 — авария. */
    public double strain;
    public boolean broken;
    /** Вентили, которые надо починить (позиции блоков), и уже починенные. */
    public final List<Long> valves = new ArrayList<>();
    public final List<Long> fixed = new ArrayList<>();
    /** Установленные паровые ядра (до 3): каждое +15% тепла. */
    public int cores;
    /** Резервный котёл построен. */
    public boolean boiler;
    /** Резервный котёл сейчас горит (нет топлива). */
    public boolean boilerOn;
    public long lastHorn;
    long lastDayTime = -1;
    /** Кто сколько угля подбросил в топки (в единицах топлива). */
    public final Map<UUID, Double> stoked = new HashMap<>();
    public static final int MAX_CORES = 3, CORE_COST = 2;
    public static final double BOILER_MATS = 3000, BOILER_PREFABS = 150;
    public static final long HORN_COOLDOWN = 60_000;

    /** Множитель тепла генератора. */
    public double heatMul() { return (1 + 0.15 * cores) * (broken ? 0.3 : 1); }

    // ------------------------------------------------------------------ ход времени (из City.tick, только когда сезон идёт)
    public void tick(ServerLevel l, City c, double dw) {
        double perWeek = switch (c.genPower) { case 4 -> 70; case 3 -> 12; case 2 -> -25; default -> -45; };
        if (perWeek > 0) for (ServerPlayer p : l.players()) if (Economy.job(c, p.getUUID()) == Economy.Job.ENGINEER) { perWeek *= 0.8; break; }
        if (!broken) strain = Math.max(0, Math.min(100, strain + perWeek * dw));
        if (!broken && strain >= 100) accident(l, c);
        if (!broken && strain >= 80 && strain - perWeek * dw < 80)
            c.broadcast("Генератор стонет: износ " + Math.round(strain) + "%. Ещё немного перегрузки — и авария.", ChatFormatting.RED);
        // сирена бури: в бурю и мглу гудит каждые 3 минуты — к огню!
        if (c.story.stormLevel >= 2 && System.currentTimeMillis() - lastHorn > 180_000)
            horn(l, c, c.story.stormLevel, c.story.stormLevel >= 3 ? "Сирена: Белая мгла! Все в укрытия, к огню!" : "Сирена бури: держитесь ближе к теплу.");
        // гудок на смену: рассвет (6:00) и закат (18:00)
        long t = l.getDayTime() % 24000;
        if (lastDayTime >= 0) {
            if (crossed(lastDayTime, t, 0)) horn(l, c, 1, "Гудок генератора: утренняя смена.");
            if (crossed(lastDayTime, t, 12000)) horn(l, c, 1, "Гудок генератора: вечерняя смена, по домам.");
        }
        lastDayTime = t;
    }

    static boolean crossed(long a, long b, long mark) {
        if (a == b) return false;
        return a < b ? (a < mark && b >= mark) : (a < mark || b >= mark);
    }

    /** Авария: тепла втрое меньше, режим не выше 2, в машинном зале сорвало вентили. */
    public void accident(ServerLevel l, City c) {
        broken = true;
        strain = 100;
        if (c.genPower > 2) c.genPower = 2;
        valves.clear();
        fixed.clear();
        BlockPos o = c.center;
        for (int y = 0; y <= 22; y++)
            for (int x = -11; x <= 11; x++)
                for (int z = -11; z <= 11; z++) {
                    BlockPos p = o.offset(x, y, z);
                    var s = l.getBlockState(p);
                    if (s.is(Reg.GEN_VALVE.get())) {
                        valves.add(p.asLong());
                        l.setBlock(p, s.setValue(com.frostcity.block.GenBlocks.Valve.BROKEN, true), 3);
                    }
                }
        if (valves.isEmpty()) { broken = false; strain = 60; c.broadcast("Генератор перегрелся и сбросил пар — износ снижен до 60%.", ChatFormatting.RED); c.setDirty(); return; }
        l.playSound(null, o.above(10), net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 6F, 0.5F);
        horn(l, c, 3, null);
        Life.log(c, "Авария генератора: сорвало вентили, тепла втрое меньше.");
        c.broadcast("АВАРИЯ ГЕНЕРАТОРА! Сорвало вентили в машинном зале (" + valves.size() + "). Тепла втрое меньше. Нужен железный слиток на каждый вентиль — вход по южной рампе.", ChatFormatting.RED);
        c.setDirty();
    }

    /** Игрок чинит вентиль. */
    public boolean fix(ServerLevel l, City c, ServerPlayer p, BlockPos pos) {
        if (!broken || !valves.contains(pos.asLong()) || fixed.contains(pos.asLong())) return false;
        fixed.add(pos.asLong());
        c.merit.merge(p.getUUID(), 40.0, Double::sum);
        c.stat(p.getUUID(), City.ST_DELIVER, 40);
        c.stat(p.getUUID(), City.ST_FIX, 1);
        if (fixed.size() >= valves.size()) {
            broken = false;
            strain = 35;
            valves.clear();
            fixed.clear();
            horn(l, c, 2, null);
            Life.log(c, "Генератор починен: последний вентиль закрутил " + p.getGameProfile().getName() + ".");
            c.broadcast("Генератор починен! " + p.getGameProfile().getName() + " закрутил последний вентиль. Тепло возвращается.", ChatFormatting.GREEN);
        } else c.broadcast("Вентиль починен (" + fixed.size() + "/" + valves.size() + "): " + p.getGameProfile().getName() + ".", ChatFormatting.YELLOW);
        c.setDirty();
        return true;
    }

    /** Ручная подбросака: уголь игрока сразу в топку (в запас топлива) + заслуги. */
    public void stoke(City c, ServerPlayer p, double units) {
        c.stock[Res.FUEL.ordinal()] += units;
        stoked.merge(p.getUUID(), units, Double::sum);
        c.merit.merge(p.getUUID(), units * 1.2, Double::sum);
        c.stat(p.getUUID(), City.ST_DELIVER, (int) Math.round(units));
        c.stat(p.getUUID(), City.ST_STOKE, (int) Math.round(units));
        if (broken) strain = Math.max(0, strain - units * 0.05);
        c.setDirty();
    }

    public String installCore(City c) {
        if (cores >= MAX_CORES) return "Все гнёзда для ядер заняты.";
        if (c.stock[Res.CORES.ordinal()] < CORE_COST) return "Нужно " + CORE_COST + " паровых ядра на складе.";
        c.stock[Res.CORES.ordinal()] -= CORE_COST;
        cores++;
        c.broadcast("В генератор установлено паровое ядро (" + cores + "/" + MAX_CORES + "): тепла +15%.", ChatFormatting.GOLD);
        c.setDirty();
        return null;
    }

    public static final int AUTO_CORES = 2, AUTO_MATS = 400, AUTO_MAX = 8;

    public String automaton(City c) {
        if (c.automatons >= AUTO_MAX) return "В городе уже " + AUTO_MAX + " автоматонов — больше генератор не потянет.";
        if (c.stock[Res.CORES.ordinal()] < AUTO_CORES || c.stock[Res.MATERIALS.ordinal()] < AUTO_MATS) return "Нужно " + AUTO_CORES + " паровых ядра и " + AUTO_MATS + " материалов.";
        c.stock[Res.CORES.ordinal()] -= AUTO_CORES;
        c.stock[Res.MATERIALS.ordinal()] -= AUTO_MATS;
        c.automatons++;
        c.broadcast("Собран паровой автоматон (" + c.automatons + "): он заменит 60 рабочих в цехах. Фракция «Инженерный союз» довольна, «Очаг» ворчит.", ChatFormatting.GOLD);
        c.soc.trust.merge(Faction.ENGINEERS, 3.0, (a, b) -> Math.min(100, a + b));
        c.soc.trust.merge(Faction.HEARTH, -2.0, (a, b) -> Math.max(0, a + b));
        Life.log(c, "Собран паровой автоматон №" + c.automatons + ".");
        c.setDirty();
        return null;
    }

    public String buildBoiler(City c) {
        if (boiler) return "Резервный котёл уже стоит.";
        if (c.stock[Res.MATERIALS.ordinal()] < BOILER_MATS || c.stock[Res.PREFABS.ordinal()] < BOILER_PREFABS)
            return "Нужно " + (int) BOILER_MATS + " материалов и " + (int) BOILER_PREFABS + " префабов.";
        c.stock[Res.MATERIALS.ordinal()] -= BOILER_MATS;
        c.stock[Res.PREFABS.ordinal()] -= BOILER_PREFABS;
        boiler = true;
        c.broadcast("Построен резервный котёл: если кончится топливо, он сожжёт материалы и даст треть тепла.", ChatFormatting.GOLD);
        c.setDirty();
        return null;
    }

    /** Гудок: n длинных сигналов, слышно на весь город. */
    public void horn(ServerLevel l, City c, int n, String msg) {
        lastHorn = System.currentTimeMillis();
        BlockPos top = c.center.above(44);
        for (ServerPlayer p : l.getServer().getPlayerList().getPlayers()) {
            double d = Math.sqrt(p.blockPosition().distSqr(c.center));
            if (d > 900) continue;
            float vol = (float) Math.max(0.25, 1.4 - d / 500);
            for (int i = 0; i < n; i++) {
                int delay = i * 70;
                l.getServer().tell(new net.minecraft.server.TickTask(l.getServer().getTickCount() + delay,
                        () -> p.playNotifySound(Reg.HORN.get(), SoundSource.AMBIENT, vol, 1F)));
            }
        }
        l.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, top.getX() + 0.5, top.getY(), top.getZ() + 0.5, 40, 1.2, 0.6, 1.2, 0.08);
        if (msg != null) c.broadcast(msg, ChatFormatting.GRAY);
    }

    public String hornBy(ServerLevel l, City c, ServerPlayer p) {
        long left = HORN_COOLDOWN - (System.currentTimeMillis() - lastHorn);
        if (left > 0) return "Пар ещё не набран: " + (left / 1000 + 1) + " с.";
        horn(l, c, 1, p.getGameProfile().getName() + " дал гудок генератора.");
        return null;
    }

    // ------------------------------------------------------------------ сохранение
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putDouble("strain", strain);
        t.putBoolean("broken", broken);
        t.put("valves", new LongArrayTag(valves));
        t.put("fixed", new LongArrayTag(fixed));
        t.putInt("cores", cores);
        t.putBoolean("boiler", boiler);
        CompoundTag s = new CompoundTag();
        stoked.forEach((k, v) -> s.putDouble(k.toString(), v));
        t.put("stoked", s);
        return t;
    }

    public void load(CompoundTag t) {
        strain = t.getDouble("strain");
        broken = t.getBoolean("broken");
        for (long v : t.getLongArray("valves")) valves.add(v);
        for (long v : t.getLongArray("fixed")) fixed.add(v);
        cores = t.getInt("cores");
        boiler = t.getBoolean("boiler");
        CompoundTag s = t.getCompound("stoked");
        for (String k : s.getAllKeys()) try { stoked.put(UUID.fromString(k), s.getDouble(k)); } catch (Exception ignored) {}
    }
}
