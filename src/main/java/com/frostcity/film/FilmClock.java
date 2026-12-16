package com.frostcity.film;

import com.frostcity.FrostCity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Замедление игры для автосъёмки: сервер тикает в slow раз реже (клиент замедляет свой таймер сам).
 * Работает только когда slow > 1 — это выставляет лишь автосъёмка (-Dfrost.film); в обычной игре класс ничего не делает.
 */
@Mod.EventBusSubscriber(modid = FrostCity.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class FilmClock {
    private FilmClock() {}

    public static volatile int slow = 1;
    private static long t0;

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent e) {
        if (slow <= 1) return;
        if (e.phase == TickEvent.Phase.START) { t0 = System.nanoTime(); return; }
        long left = t0 + 50_000_000L * slow - System.nanoTime();
        if (left > 0) {
            try { Thread.sleep(left / 1_000_000L, (int) (left % 1_000_000L)); } catch (InterruptedException ignored) {}
        }
    }
}
