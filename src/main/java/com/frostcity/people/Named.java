package com.frostcity.people;

import com.frostcity.Reg;
import com.frostcity.city.City;
import com.frostcity.city.Notes;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Жители с именами: стоят на своих местах у площади, у каждого своя беда и поручение на неделю
 * (принести то, чего не хватает). За помощь — теплоталоны и заслуги. Каждую неделю поручения обновляются.
 */
public final class Named {
    private Named() {}

    public record Def(String name, String title, String item, int need, int reward, String ask, String thanks, double angle, double r, int skin, int age) {}

    public static final List<Def> ALL = List.of(
            new Def("Мирон", "старый кочегар", "minecraft:coal", 32, 12,
                    "Руки уже не те, лопату не держат. Принеси угля — 32 куска, — подброшу в топку за тебя.", "Вот это уголь! Генератор скажет спасибо.", 0.55, 25, 3, Citizen.ELDER),
            new Def("Агата", "вдова, трое детей", "minecraft:bread", 8, 9,
                    "Паёк на троих не делится. Хлеба бы, хоть восемь буханок, — дети неделю сыты будут.", "Храни тебя огонь. Дети сегодня поедят.", 1.35, 23, 7, Citizen.ADULT),
            new Def("Тимоша", "мальчишка-посыльный", "minecraft:paper", 6, 6,
                    "Мне листовки разносить, а бумаги нет! Шесть листов принесёшь?", "Ух ты! Побежал разносить!", 2.2, 21, 1, Citizen.CHILD),
            new Def("Сестра Вера", "лазарет", "minecraft:white_wool", 10, 10,
                    "Бинтов нет, одеял нет, а больных всё больше. Десять мотков шерсти — и я спасу кого-нибудь этой ночью.", "Шерсть... Спасибо. Ночь переживём.", 3.3, 24, 9, Citizen.ADULT),
            new Def("Добрыня", "инженер паропроводов", "minecraft:iron_ingot", 12, 15,
                    "Трубы лопаются от мороза. Двенадцать слитков железа — заварю хотя бы главную магистраль.", "Отличный металл. Тепло дойдёт до окраин.", 4.3, 26, 5, Citizen.ADULT),
            new Def("Лука", "пекарь", "minecraft:wheat", 24, 10,
                    "Печь горячая, а муки нет. Принеси пшеницы — 24 снопа — и завтра у очереди будет хлеб.", "Пахнет хлебом! Очередь сегодня будет короче.", 5.4, 22, 11, Citizen.ELDER));

    /** Прогресс поручений по игрокам: [неделя, принесено по каждому жителю..., сделано по каждому жителю...]. */
    static final Map<UUID, int[]> PROGRESS = new HashMap<>();

    static int[] prog(City c, UUID u) {
        int[] a = PROGRESS.computeIfAbsent(u, k -> new int[1 + 2 * ALL.size()]);
        if (a[0] != c.week) { java.util.Arrays.fill(a, 0); a[0] = c.week; }
        return a;
    }

    static final Map<Integer, Vec3> SPOT = new HashMap<>();

    /** Место жителя: ближайшая к его точке улица (находится один раз). */
    public static Vec3 spot(ServerLevel l, City c, Def d) {
        int i = ALL.indexOf(d);
        Vec3 have = SPOT.get(i);
        if (have != null) return have;
        double x = c.center.getX() + 0.5 + Math.cos(d.angle()) * d.r(), z = c.center.getZ() + 0.5 + Math.sin(d.angle()) * d.r();
        BlockPos b = BlockPos.containing(x, 0, z);
        if (!l.hasChunk(b.getX() >> 4, b.getZ() >> 4)) return null;
        Vec3 raw = new Vec3(x, l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, b.getX(), b.getZ()), z);
        BlockPos st = null;
        for (int k = 0; k < 4 && st == null; k++) st = People.street(l, c, raw, 0, 4 + k * 3);
        Vec3 s = st == null ? raw : new Vec3(st.getX() + 0.5, st.getY(), st.getZ() + 0.5);
        SPOT.put(i, s);
        return s;
    }

    /** Раз в 2 с: держать жителей на местах, пока рядом есть игроки. */
    static void tick(ServerLevel l, City c, List<Citizen> all) {
        for (int i = 0; i < ALL.size(); i++) {
            Def d = ALL.get(i);
            final int idx = i;
            Citizen have = all.stream().filter(e -> e.role() == Citizen.NAMED && e.named == idx && !e.isRemoved()).findFirst().orElse(null);
            Vec3 s = spot(l, c, d);
            if (s == null) continue;
            boolean near = l.getNearestPlayer(s.x, s.y, s.z, 56, false) != null;
            if (!near) { if (have != null) have.discard(); continue; }
            if (have != null) continue;
            Citizen e = Reg.CITIZEN.get().create(l);
            if (e == null) continue;
            e.moveTo(s.x, s.y, s.z, People.R.nextFloat() * 360, 0);
            e.setup(d.skin(), Citizen.NAMED, -1);
            e.setAge(d.age());
            e.named = i;
            e.gather = s;
            e.look = new Vec3(c.center.getX() + 0.5, s.y, c.center.getZ() + 0.5);
            e.setCustomName(Component.literal(d.name() + " · " + d.title()).withStyle(ChatFormatting.GOLD));
            e.setCustomNameVisible(true);
            Item it = item(d);
            if (it != null) { e.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(it)); e.setDropChance(EquipmentSlot.OFFHAND, 0); }
            l.addFreshEntity(e);
        }
    }

    static Item item(Def d) { return BuiltInRegistries.ITEM.get(new ResourceLocation(d.item())); }

    public static void talk(City c, Citizen e, ServerPlayer p) {
        if (e.named < 0 || e.named >= ALL.size()) return;
        Def d = ALL.get(e.named);
        int[] a = prog(c, p.getUUID());
        int n = ALL.size(), have = a[1 + e.named], done = a[1 + n + e.named];
        if (done > 0) { p.displayClientMessage(Component.literal(d.name() + ": «Ты уже помог мне на этой неделе. Спасибо!»").withStyle(ChatFormatting.GOLD), true); return; }
        if (e.named == 3 && c.happen.medicine(c, p, p.getMainHandItem())) return;
        Item it = item(d);
        ItemStack hand = p.getMainHandItem();
        if (it != null && hand.is(it)) {
            int take = Math.min(hand.getCount(), d.need() - have);
            hand.shrink(take);
            have += take;
            a[1 + e.named] = have;
            if (have >= d.need()) {
                a[1 + n + e.named] = 1;
                ItemStack pay = new ItemStack(Reg.HEATSTAMP.get(), d.reward());
                if (!p.getInventory().add(pay)) p.drop(pay, false);
                c.merit.merge(p.getUUID(), d.need() * 2.0, Double::sum);
                c.stat(p.getUUID(), City.ST_DELIVER, d.need());
                c.stat(p.getUUID(), City.ST_HELP, 1);
                Notes.send(p, Notes.Cat.PERSONAL, d.name() + ": «" + d.thanks() + "» Ты получил " + d.reward() + " теплоталонов.", ChatFormatting.GREEN);
                ((ServerLevel) e.level()).sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, e.getX(), e.getY() + 2, e.getZ(), 10, 0.4, 0.3, 0.4, 0);
                p.playNotifySound(net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP, net.minecraft.sounds.SoundSource.PLAYERS, 0.6F, 1.4F);
            } else p.displayClientMessage(Component.literal(d.name() + ": «Спасибо! Ещё " + (d.need() - have) + "»").withStyle(ChatFormatting.GOLD), true);
            return;
        }
        String itemName = it == null ? d.item() : it.getDescription().getString();
        Notes.send(p, Notes.Cat.PERSONAL, d.name() + " (" + d.title() + "): «" + d.ask() + "» Нужно: " + itemName + " " + have + "/" + d.need() + ". Награда — " + d.reward() + " теплоталонов.", ChatFormatting.GOLD);
    }

    // ------------------------------------------------------------------ сохранение
    public static CompoundTag save() {
        CompoundTag t = new CompoundTag();
        PROGRESS.forEach((k, v) -> t.putIntArray(k.toString(), v));
        return t;
    }

    public static void load(CompoundTag t) {
        PROGRESS.clear();
        for (String k : t.getAllKeys()) try {
            PROGRESS.put(UUID.fromString(k), java.util.Arrays.copyOf(t.getIntArray(k), 1 + 2 * ALL.size()));
        } catch (Exception ignored) {}
    }
}
