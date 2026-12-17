package com.frostcity.film;

import net.minecraft.client.Minecraft;

/** Съёмка: переключить вкладку планшета и нажать первую кнопку-ответ. */
final class TabletScreenAccess {
    private TabletScreenAccess() {}

    static void tab(int t) {
        if (Minecraft.getInstance().screen instanceof com.frostcity.client.TabletScreen s) s.film(t, -1);
    }

    static void clickFirstAction() {
        if (Minecraft.getInstance().screen instanceof com.frostcity.client.TabletScreen s) s.film(-1, 0);
    }
}
