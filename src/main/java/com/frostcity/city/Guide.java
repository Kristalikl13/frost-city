package com.frostcity.city;

import com.frostcity.Reg;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Книга «Устав Предела» — памятка новичку: что это за город, что делать, где что. */
public final class Guide {
    private Guide() {}

    static final String[] PAGES = {
            "§6§lУСТАВ ПРЕДЕЛА§r\n\nПамятка жителю.\n\nТридцать лет зима не уходит. Предел — последний город, и держится он на огне генератора и на людях.\n\nПрочти — и ты не замёрзнешь в первую же ночь.",
            "§6Холод§r\n\nСлева внизу — тепло твоего тела. На льду и в Пустоши оно тает: иней на глазах, руки не слушаются, потом — смерть.\n\nГреют: генератор, костры, печи, тёплые кварталы, кожаная одежда.",
            "§6Работа§r\n\nУ генератора стоит §lГородской склад§r. Неси туда уголь, лес, металл, камень, еду.\n\nВсё идёт в общий запас города, а тебе платят §6теплоталонами§r. Твои заслуги решают ничьи на выборах.",
            "§6Город§r\n\nГород — это гексы. Вокруг — вековой лёд: его не сломать киркой, только §lледоломом§r по приказу распорядителя.\n\nПод льдом — уголь, нефть, лом, руины и старые машины.",
            "§6Районы§r\n\nЖилой — крыша.\nПищевой — еда.\nДобывающий — на залежь.\nПромышленный — товары или префабы.\nЛогистический — отряды Пустоши.\n\nХабы усиливают соседей.",
            "§6Власть§r\n\nГородом правит §lраспорядитель§r — его выбирают игроки раз в 14 дней. В Совете 100 мест, делегаты фракций голосуют за законы.\n\nВступи во фракцию — и твой голос поведёт её сомневающихся.",
            "§6Кварталы§r\n\nЦентр и улицы — общие. Жилые кварталы фракций закрыты для чужих.\n\nВойти можно по пропуску главы фракции — на час или навсегда. В бурю глава решает, пустить ли замерзающих.",
            "§6Пустошь§r\n\nНа горизонте — сигнальные дымы. Это места Пустоши: обломки, дирижабли, шахты, посёлки.\n\nДойди сам и забери добычу из ящика. Но помни про мороз!",
            "§6Бури§r\n\nИногда приходит буря: мороз крепчает, белый туман закрывает всё вокруг.\n\nВ конце сезона придёт §lБелая мгла§r — неделя −65°. Готовьте запасы заранее.",
            "§6Клавиши§r\n\n§lM§r — карта города\n§lK§r — Совет, законы, квартал\n§lJ§r — древо идей\n§lL§r — Пустошь\n§lH§r — скрыть панель\n\n/city — сводка\n/city intro — пролог ещё раз",
    };

    public static ItemStack book() {
        ItemStack b = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag t = b.getOrCreateTag();
        t.putString("title", "Устав Предела");
        t.putString("author", "Совет Предела");
        t.putBoolean("resolved", true);
        ListTag pages = new ListTag();
        for (String p : PAGES) pages.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(p))));
        t.put("pages", pages);
        return b;
    }

    /** Первый вход: книга и карта города в инвентарь. */
    public static void give(ServerPlayer p) {
        ItemStack b = book(), m = new ItemStack(Reg.CITY_MAP.get());
        if (!p.getInventory().add(b)) p.drop(b, false);
        if (!p.getInventory().add(m)) p.drop(m, false);
    }
}
