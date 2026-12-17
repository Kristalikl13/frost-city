package com.frostcity.city;

import com.frostcity.net.Net;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * Уведомления города — в планшет, а не в чат. Чат остаётся для разговоров игроков.
 * Общие уведомления (последние 40) хранятся и приходят заново при входе.
 */
public final class Notes {
    private Notes() {}

    public enum Cat {
        CITY("Город"), COUNCIL("Совет"), WASTES("Пустошь"), SCOUT("Разведка"), STORM("Погода"), PERSONAL("Лично");

        public final String ru;

        Cat(String ru) { this.ru = ru; }
    }

    /** Одно уведомление. actions — "надпись|/команда". */
    public record Note(Cat cat, String text, int color, int week, long time, List<String> actions) {
        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("c", cat.ordinal()); t.putString("t", text); t.putInt("col", color); t.putInt("w", week); t.putLong("ms", time);
            return t;
        }

        static Note load(CompoundTag t) {
            return new Note(Cat.values()[Math.min(t.getInt("c"), Cat.values().length - 1)], t.getString("t"), t.getInt("col"), t.getInt("w"), t.getLong("ms"), List.of());
        }
    }

    public static final List<Note> HISTORY = new ArrayList<>();

    static int color(ChatFormatting f) {
        Integer c = f == null ? null : f.getColor();
        return c == null ? 0xEDE4CF : c;
    }

    /** Категория по тексту, если её не указали. */
    public static Cat guess(String s) {
        String l = s.toLowerCase();
        if (l.contains("разведк") || l.contains("разведчик")) return Cat.SCOUT;
        if (l.contains("экспедиц") || l.contains("пустош") || l.contains("аванпост")) return Cat.WASTES;
        if (l.contains("совет") || l.contains("закон") || l.contains("выбор") || l.contains("фракци") || l.contains("голос") || l.contains("квартал")) return Cat.COUNCIL;
        if (l.contains("бур") || l.contains("мгла") || l.contains("мороз")) return Cat.STORM;
        return Cat.CITY;
    }

    public static void send(ServerPlayer p, Cat cat, String text, ChatFormatting col, String... actions) {
        if (p == null) return;
        City c = City.get(p.server);
        Net.CH.send(PacketDistributor.PLAYER.with(() -> p), new Net.NoteMsg(new Note(cat, text, color(col), c.week, System.currentTimeMillis(), List.of(actions)), false));
    }

    public static void all(MinecraftServer s, City c, Cat cat, String text, ChatFormatting col) {
        Note n = new Note(cat, text, color(col), c.week, System.currentTimeMillis(), List.of());
        HISTORY.add(n);
        while (HISTORY.size() > 40) HISTORY.remove(0);
        c.setDirty();
        Net.CH.send(PacketDistributor.ALL.noArg(), new Net.NoteMsg(n, false));
        s.sendSystemMessage(net.minecraft.network.chat.Component.literal("[Город] " + text));   // в журнал сервера
        Telegram.send(text);
    }

    /** При входе — история общих уведомлений (без всплывашек). */
    public static void replay(ServerPlayer p) {
        for (Note n : HISTORY) Net.CH.send(PacketDistributor.PLAYER.with(() -> p), new Net.NoteMsg(n, true));
    }

    public static ListTag save() {
        ListTag l = new ListTag();
        for (Note n : HISTORY) l.add(n.save());
        return l;
    }

    public static void load(ListTag l) {
        HISTORY.clear();
        for (Tag t : l) HISTORY.add(Note.load((CompoundTag) t));
    }
}
