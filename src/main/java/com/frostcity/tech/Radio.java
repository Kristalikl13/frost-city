package com.frostcity.tech;

import com.frostcity.Reg;
import com.frostcity.city.City;
import com.frostcity.city.Notes;
import com.frostcity.city.Res;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** Радио Предела: приёмник в инвентаре ловит сводки — погода, нехватки, Совет, рынок, события; админ может выйти в эфир. */
public final class Radio {
    private Radio() {}

    public static class Set extends Item {
        public Set() { super(new Properties().stacksTo(1)); }

        public static boolean on(ItemStack s) { return s.hasTag() && s.getTag().getBoolean("on"); }

        @Override
        public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand h) {
            ItemStack s = p.getItemInHand(h);
            if (!l.isClientSide) {
                boolean v = !on(s);
                s.getOrCreateTag().putBoolean("on", v);
                l.playSound(null, p.blockPosition(), v ? SoundEvents.NOTE_BLOCK_BIT.value() : SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, 0.6F, v ? 1.6F : 0.8F);
                p.displayClientMessage(Component.literal(v ? "📻 Радио Предела: приём…" : "📻 Радио выключено.").withStyle(ChatFormatting.GOLD), true);
                if (v && p instanceof ServerPlayer sp) bulletin(sp, City.get(sp.server));
            }
            return InteractionResultHolder.sidedSuccess(s, l.isClientSide);
        }

        @Override public boolean isFoil(ItemStack s) { return on(s); }

        @Override
        public void appendHoverText(ItemStack s, Level l, List<Component> t, TooltipFlag f) {
            t.add(Component.literal("Ловит сводки Радио Предела, пока лежит в инвентаре. ПКМ — вкл/выкл.").withStyle(ChatFormatting.GRAY));
            t.add(Component.literal(on(s) ? "Включено" : "Выключено").withStyle(on(s) ? ChatFormatting.GOLD : ChatFormatting.DARK_GRAY));
        }
    }

    static boolean listening(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(Reg.RADIO.get()) && Set.on(s)) return true;
        }
        return false;
    }

    static int topic;

    /** Раз в 2.5 минуты — сводка тем, у кого включено радио. */
    public static void tick(MinecraftServer s, City c) {
        topic++;
        for (ServerPlayer p : s.getPlayerList().getPlayers()) if (listening(p)) bulletin(p, c);
    }

    static void bulletin(ServerPlayer p, City c) {
        String t = switch (Math.floorMod(topic, 6)) {
            case 0 -> "Погода: на улице " + Math.round(c.temperature()) + "°. " + (c.story.stormLevel > 0 ? "Буря! Держитесь ближе к огню." : "Барометр: " + (c.story.nextRandomStorm * 7 < 2 ? "падает — скоро буря." : "держится."));
            case 1 -> {
                double fuelWeeks = c.fuelBurn <= 0 ? 99 : c.stock[Res.FUEL.ordinal()] / c.fuelBurn;
                yield fuelWeeks < 2 ? "Тревога: угля на складе на " + String.format(java.util.Locale.ROOT, "%.1f", fuelWeeks) + " нед. Все на склад!" : "Склад: угля хватит надолго. Еды " + Math.round(c.stock[Res.FOOD.ordinal()]) + ".";
            }
            case 2 -> c.soc.session != null ? "Совет заседает: «" + c.soc.session.ru + "». Голосуйте в планшете!" : "Напряжение в городе — " + Math.round(c.soc.tension) + "%.";
            case 3 -> c.life.market.isEmpty() ? "На рынке теплоталонов пусто — выставьте свои товары." : "Рынок: " + c.life.market.size() + " лотов. Свежий — " + c.life.market.get(c.life.market.size() - 1).item.getHoverName().getString() + ".";
            case 4 -> c.happen.kind == com.frostcity.city.Happen.Kind.NONE ? "Новостей нет — и это хорошая новость." : "Событие дня: " + c.happen.kind.ru + ".";
            default -> "Говорит Радио Предела. Генератор гудит — значит, живём. Неделя " + c.week + ", жителей " + Math.round(c.pop) + ".";
        };
        Notes.send(p, Notes.Cat.CITY, "📻 " + t, ChatFormatting.GOLD);
    }

    /** Эфир администратора: всем с включённым радио — заметка и звук. */
    public static void air(MinecraftServer s, City c, String text) {
        for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            if (!listening(p)) continue;
            Notes.send(p, Notes.Cat.CITY, "📻 В ЭФИРЕ: " + text, ChatFormatting.GOLD);
            p.playNotifySound(SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.PLAYERS, 0.8F, 1.2F);
        }
    }
}
