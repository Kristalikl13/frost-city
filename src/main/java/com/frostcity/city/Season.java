package com.frostcity.city;

import com.frostcity.net.Net;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * Сезон сервера. Пока админ не нажал «Начать сезон», город стоит в ожидании: время не идёт, бурь и событий нет,
 * мороз не ранит, пролог не показывается. Нажал — у всех онлайн общий отсчёт, гудок генератора,
 * сбор на площади, пролог и первая глава. Кто зайдёт позже — увидит пролог при входе.
 */
public final class Season {
    public static final int LOBBY = 0, COUNTDOWN = 1, RUNNING = 2, PAUSED = 3, ENDED = 4;
    public static final String[] RU = {"Ожидание игроков", "Отсчёт", "Идёт", "Пауза", "Завершён"};

    public int state = LOBBY;
    public long countdownEnd;
    /** Номер запуска: игроки, чей номер не совпадает, получают пролог при входе. */
    public long id;
    public long startedAt;
    /** Собрать всех на площади у генератора в момент старта. */
    public boolean gather = true;
    private int lastSec = -1;

    /** Город живёт: идёт время, бури, мороз, разведка. */
    public boolean live() { return state == RUNNING; }

    /** Съёмка роликов: город сразу живёт. */
    static final boolean FILM = !System.getProperty("frost.film", "").isEmpty() && !System.getProperty("frost.film", "").endsWith("pack10");

    public long countdownLeft() { return state == COUNTDOWN ? Math.max(0, countdownEnd - System.currentTimeMillis()) : 0; }

    // ------------------------------------------------------------------ действия админа
    public void countdown(MinecraftServer s, City c, int sec) {
        if (state == RUNNING) return;
        if (sec <= 0) { begin(s, c); return; }
        state = COUNTDOWN;
        countdownEnd = System.currentTimeMillis() + sec * 1000L;
        lastSec = -1;
        for (ServerPlayer p : s.getPlayerList().getPlayers()) p.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.MASTER, 1F, 0.6F);
        c.setDirty();
    }

    public void cancel(City c) {
        if (state != COUNTDOWN) return;
        state = LOBBY;
        c.setDirty();
    }

    public void pause(MinecraftServer s, City c, boolean on) {
        if (on && state == RUNNING) state = PAUSED;
        else if (!on && state == PAUSED) { state = RUNNING; c.lastMs = System.currentTimeMillis(); }
        else return;
        titleAll(s, on ? "Пауза" : "Город снова живёт", on ? "Время остановлено администратором" : "Время пошло", on ? ChatFormatting.AQUA : ChatFormatting.GOLD);
        c.broadcast(on ? "Администратор остановил время города." : "Время города снова идёт.", ChatFormatting.AQUA);
        c.setDirty();
    }

    public void end(MinecraftServer s, City c) {
        if (state == ENDED) return;
        state = ENDED;
        ServerLevel l = s.overworld();
        if (c.story.chapter < 6) { c.story.chapter = 5; c.story.next(l, c); }
        Life.log(c, "Сезон завершён.");
        titleAll(s, "Сезон завершён", "Спасибо, что держали огонь", ChatFormatting.GOLD);
        c.setDirty();
    }

    public void lobby(City c) {
        state = LOBBY;
        c.setDirty();
    }

    // ------------------------------------------------------------------ каждую секунду (из City.tick)
    public void tick(MinecraftServer s, City c) {
        if (FILM && state == LOBBY && !s.getPlayerList().getPlayers().isEmpty()) { state = RUNNING; id = 1; c.lastMs = System.currentTimeMillis(); }
        if (state != COUNTDOWN) return;
        long left = countdownEnd - System.currentTimeMillis();
        int sec = (int) Math.ceil(left / 1000.0);
        if (sec != lastSec && sec > 0) {
            lastSec = sec;
            float pitch = sec <= 3 ? 1.2F : 0.8F;
            if (sec <= 10 || sec % 10 == 0)
                for (ServerPlayer p : s.getPlayerList().getPlayers()) p.playNotifySound(SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.MASTER, 1F, pitch);
        }
        if (left <= 0) begin(s, c);
    }

    /** Старт: гудок, сбор на площади, пролог, первая глава. */
    void begin(MinecraftServer s, City c) {
        state = RUNNING;
        id = System.currentTimeMillis();
        startedAt = id;
        c.lastMs = id;
        ServerLevel l = s.overworld();
        int i = 0, n = Math.max(1, s.getPlayerCount());
        for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            if (gather && c.founded) {
                double a = Math.PI * 2 * i / n + 0.3, r = 13 + (i % 3) * 2.5;
                double x = c.center.getX() + 0.5 + Math.cos(a) * r, z = c.center.getZ() + 0.5 + Math.sin(a) * r;
                int y = groundY(l, (int) Math.floor(x), (int) Math.floor(z));
                float yaw = (float) Math.toDegrees(Math.atan2(-(c.center.getX() + 0.5 - x), c.center.getZ() + 0.5 - z));
                p.teleportTo(l, x, y, z, yaw, 0);
            }
            i++;
            p.getPersistentData().putFloat(Body.KEY, 100);
            welcome(p, c);
        }
        c.gen.horn(l, c, 2, null);
        Life.log(c, "Сезон начался: генератор Предела зажжён, на площади " + s.getPlayerCount() + " человек.");
        c.broadcast("Сезон начался. Генератор Предела зажжён — город живёт. Неделя здесь длится " + CityCmd.fmtMs((long) (c.weekMs / Math.max(0.0001, c.speed))) + ".", ChatFormatting.GOLD);
        c.story.announce(s, c);
        c.setDirty();
    }

    /** Пролог, книга и карта — тем, кто ещё не видел этот сезон. */
    public void welcome(ServerPlayer p, City c) {
        if (!live() || !c.founded) return;
        if (p.getPersistentData().getLong("frostcity_season") == id) return;
        if (id == 1 && p.getPersistentData().getBoolean("frostcity_intro")) return;   // старый мир: пролог уже видели
        p.getPersistentData().putLong("frostcity_season", id);
        if (!p.getPersistentData().getBoolean("frostcity_intro")) { p.getPersistentData().putBoolean("frostcity_intro", true); Guide.give(p); }
        Net.intro(p);
    }

    static int groundY(ServerLevel l, int x, int z) {
        l.getChunk(x >> 4, z >> 4);
        return l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    static void titleAll(MinecraftServer s, String title, String sub, ChatFormatting col) {
        for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(title).withStyle(col)));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(sub).withStyle(ChatFormatting.WHITE)));
        }
    }

    // ------------------------------------------------------------------ сохранение
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("st", state == COUNTDOWN ? LOBBY : state);
        t.putLong("id", id);
        t.putLong("at", startedAt);
        t.putBoolean("gather", gather);
        return t;
    }

    public void load(CompoundTag t, City c) {
        if (t.isEmpty()) {
            // старый мир без сезона: если город уже жил — пусть живёт дальше
            state = c.week > 1 || c.weekFrac > 0.01 || c.story.chapter > 0 ? RUNNING : LOBBY;
            id = state == RUNNING ? 1 : 0;
            return;
        }
        state = t.getInt("st");
        id = t.getLong("id");
        startedAt = t.getLong("at");
        gather = !t.contains("gather") || t.getBoolean("gather");
    }
}
