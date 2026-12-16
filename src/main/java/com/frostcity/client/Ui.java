package com.frostcity.client;

import com.frostcity.FrostCity;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Оформление «Города Стужи»: клёпаное железо, латунь, иней, синька, пергамент. Текстуры нарисованы в 2× (tools/gui.py),
 * на экране — вдвое мельче, поэтому чёткие.
 */
public final class Ui {
    private Ui() {}

    static ResourceLocation tex(String n) { return FrostCity.id("textures/gui/" + n + ".png"); }

    public static final ResourceLocation PANEL = tex("panel"), INSET = tex("inset"), BUTTON = tex("button"), ICONS = tex("icons"),
            GAUGE = tex("gauge"), BLUEPRINT = tex("blueprint"), PARCHMENT = tex("parchment"), FROST = tex("frost"), FLAKE = tex("flake"), INTRO = tex("intro");

    // номера иконок в атласе (tools/gui.py, ICONS)
    public static final int I_FUEL = 0, I_FOOD = 1, I_MAT = 2, I_GOODS = 3, I_PREFAB = 4, I_STAMP = 5, I_CORE = 6, I_HEAT = 7,
            I_THERMO = 8, I_PEOPLE = 9, I_WORK = 10, I_COLD = 11, I_HUNGER = 12, I_SQUALOR = 13, I_DISEASE = 14, I_CRIME = 15,
            I_TENSION = 16, I_TRUST = 17, I_GEN = 18, I_HOUSE = 19, I_FOODD = 20, I_EXTR = 21, I_INDUS = 22, I_LOGI = 23,
            I_HUB = 24, I_ICE = 25, I_CLOCK = 26, I_STORM = 27, I_STEWARD = 28, I_COUNCIL = 29, I_IDEA = 30, I_COMPASS = 31,
            I_EMBLEM = 32, I_SITE = 40;
    public static final int[] RES_ICON = {I_FUEL, I_FOOD, I_MAT, I_GOODS, I_PREFAB, I_STAMP, I_CORE};
    public static final int[] TROUBLE_ICON = {I_COLD, I_HUNGER, I_SQUALOR, I_DISEASE, I_CRIME};
    public static final int[] DISTRICT_ICON = {I_GEN, I_HOUSE, I_FOODD, I_EXTR, I_INDUS, I_LOGI};

    public static final int GOLD = 0xFFF2C46B, CREAM = 0xFFEDE4CF, DIM = 0xFF9A9284, ICE = 0xFFA8D4FF, EMBER = 0xFFFF9A3C, RED = 0xFFFF6A50, GREEN = 0xFF8FDC7A;

    static void blend() {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }

    /** 9-частная растяжка текстуры: b — ширина края в пикселях текстуры, s — масштаб (0.5 — вдвое мельче). */
    public static void nine(GuiGraphics g, ResourceLocation t, int x, int y, int w, int h, int tw, int th, int v0, int vh, int b, float s) {
        blend();
        int e = Math.max(1, Math.round(b * s));
        int cw = Math.max(0, w - 2 * e), ch = Math.max(0, h - 2 * e);
        int mid = tw - 2 * b, midV = vh - 2 * b;
        // углы
        g.blit(t, x, y, e, e, 0, v0, b, b, tw, th);
        g.blit(t, x + w - e, y, e, e, tw - b, v0, b, b, tw, th);
        g.blit(t, x, y + h - e, e, e, 0, v0 + vh - b, b, b, tw, th);
        g.blit(t, x + w - e, y + h - e, e, e, tw - b, v0 + vh - b, b, b, tw, th);
        // края
        g.blit(t, x + e, y, cw, e, b, v0, mid, b, tw, th);
        g.blit(t, x + e, y + h - e, cw, e, b, v0 + vh - b, mid, b, tw, th);
        g.blit(t, x, y + e, e, ch, 0, v0 + b, b, midV, tw, th);
        g.blit(t, x + w - e, y + e, e, ch, tw - b, v0 + b, b, midV, tw, th);
        // середина
        g.blit(t, x + e, y + e, cw, ch, b, v0 + b, mid, midV, tw, th);
    }

    public static void panel(GuiGraphics g, int x, int y, int w, int h) { nine(g, PANEL, x, y, w, h, 128, 128, 0, 128, 24, 0.5F); }

    public static void inset(GuiGraphics g, int x, int y, int w, int h) { nine(g, INSET, x, y, w, h, 64, 64, 0, 64, 12, 0.5F); }

    public static void buttonFace(GuiGraphics g, int x, int y, int w, int h, int state) { nine(g, BUTTON, x, y, w, h, 128, 120, state * 40, 40, 12, 0.5F); }

    public static void icon(GuiGraphics g, int idx, int x, int y, int size) {
        blend();
        g.blit(ICONS, x, y, size, size, (idx % 8) * 64, (idx / 8) * 64, 64, 64, 512, 512);
    }

    /** Повторяющийся фон (синька, пергамент): текстура 256×256, в игре плитка size×size. */
    public static void tile(GuiGraphics g, ResourceLocation t, int x, int y, int w, int h, int size) {
        blend();
        float k = 256F / size;
        g.blit(t, x, y, w, h, 0, 0, (int) (w * k), (int) (h * k), 256, 256);
    }

    public static void frost(GuiGraphics g, int w, int h, float a) {
        if (a <= 0.01F) return;
        blend();
        g.setColor(1, 1, 1, Math.min(1, a));
        g.blit(FROST, 0, 0, w, h, 0, 0, 512, 512, 512, 512);
        g.setColor(1, 1, 1, 1);
    }

    /** Падающий снег поверх экрана меню: время в секундах, ветер — наклон. */
    public static void snow(GuiGraphics g, int w, int h, float t, int n, float wind) {
        blend();
        for (int i = 0; i < n; i++) {
            float sp = 14 + (i * 37 % 23);
            float size = 1.5F + (i * 13 % 7) * 0.5F;
            float x = (i * 97.3F + t * wind * sp * 0.8F + (float) Math.sin(t * 0.7 + i) * 8) % (w + 20) - 10;
            float y = (i * 61.7F + t * sp) % (h + 20) - 10;
            if (x < -10) x += w + 20;
            g.setColor(1, 1, 1, 0.35F + (i % 5) * 0.12F);
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(size / 16F * 3, size / 16F * 3, 1);
            g.blit(FLAKE, 0, 0, 16, 16, 0, 0, 16, 16, 16, 16);
            g.pose().popPose();
        }
        g.setColor(1, 1, 1, 1);
    }

    /** Задник меню: мир за стеклом, тёмная виньетка, снег, иней по краям (сильнее в бурю). */
    public static void backdrop(GuiGraphics g, int w, int h) {
        g.fillGradient(0, 0, w, h, 0xC0080C12, 0xE0101820);
        float t = (System.currentTimeMillis() % 1_000_000L) / 1000F;
        int storm = ClientState.hud == null ? 0 : ClientState.hud.storm;
        snow(g, w, h, t, 40 + storm * 30, 0.4F + storm * 0.6F);
        frost(g, w, h, 0.35F + storm * 0.18F);
    }

    /** Заголовок: латунная надпись с тенью и чёрточками по бокам. */
    public static void title(GuiGraphics g, Font f, String s, int cx, int y, float scale) {
        g.pose().pushPose();
        g.pose().translate(cx, y, 0);
        g.pose().scale(scale, scale, 1);
        int w = f.width(s);
        g.drawString(f, s, -w / 2 + 1, 1, 0xFF201408, false);
        g.drawString(f, s, -w / 2, 0, GOLD, false);
        g.fill(-w / 2 - 26, 4, -w / 2 - 6, 5, 0xFFB8893A);
        g.fill(w / 2 + 6, 4, w / 2 + 26, 5, 0xFFB8893A);
        g.fill(-w / 2 - 30, 3, -w / 2 - 27, 6, 0xFFE0B060);
        g.fill(w / 2 + 27, 3, w / 2 + 30, 6, 0xFFE0B060);
        g.pose().popPose();
    }

    public static int text(GuiGraphics g, Font f, String s, int x, int y, int c) {
        g.drawString(f, s, x, y, c, true);
        return x + f.width(s);
    }

    public static void small(GuiGraphics g, Font f, String s, float x, float y, int c, float k) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(k, k, 1);
        g.drawString(f, s, 0, 0, c, true);
        g.pose().popPose();
    }

    /** Полоса-шкала в латунной оправе. */
    public static void bar(GuiGraphics g, int x, int y, int w, int h, float v, int col) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF6B4A1E);
        g.fill(x, y, x + w, y + h, 0xFF0C1014);
        int fw = (int) (w * Math.max(0, Math.min(1, v)));
        if (fw > 0) {
            g.fillGradient(x, y, x + fw, y + h, 0xFF000000 | brighter(col), 0xFF000000 | col);
            g.fill(x, y, x + fw, y + 1, 0x40FFFFFF);
        }
    }

    static int brighter(int c) {
        int r = Math.min(255, ((c >> 16) & 255) + 40), gg = Math.min(255, ((c >> 8) & 255) + 40), b = Math.min(255, (c & 255) + 40);
        return (r << 16) | (gg << 8) | b;
    }

    /** Манометр-термометр: шкала −70…+20 по дуге 240°, стрелка. */
    public static void gauge(GuiGraphics g, int x, int y, int size, float temp) {
        blend();
        g.blit(GAUGE, x, y, size, size, 0, 0, 128, 128, 128, 128);
        float t = Math.max(-70, Math.min(20, temp));
        double a = Math.toRadians(150 + 240 * (t + 70) / 90.0);
        float cx = x + size / 2F, cy = y + size / 2F, r = size * 0.36F;
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotation((float) a));
        g.fill(0, -1, (int) r, 1, 0xFF8A1A10);
        g.fill(-2, -1, 0, 1, 0xFF8A1A10);
        g.pose().popPose();
        g.fill((int) cx - 2, (int) cy - 2, (int) cx + 2, (int) cy + 2, 0xFF6B4A1E);
    }

    public static String num(double v) { return CityHud.num(v); }

    /** Латунная кнопка. */
    public static class FButton extends net.minecraft.client.gui.components.Button {
        public int icon = -1;

        public FButton(int x, int y, int w, int h, String s, OnPress p) { super(x, y, w, h, Component.literal(s), p, DEFAULT_NARRATION); }

        public FButton icon(int i) { icon = i; return this; }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
            int st = !active ? 2 : isHoveredOrFocused() ? 1 : 0;
            buttonFace(g, getX(), getY(), width, height, st);
            Font f = Minecraft.getInstance().font;
            int c = !active ? 0xFF7A7670 : st == 1 ? 0xFFFFE2A0 : CREAM;
            String s = getMessage().getString();
            int iw = icon >= 0 ? height - 4 : 0;
            int avail = width - 10 - iw;
            if (f.width(s) > avail) s = f.plainSubstrByWidth(s, avail - 4) + "…";
            int tx = getX() + (width - f.width(s) - iw) / 2 + iw;
            if (icon >= 0) Ui.icon(g, icon, tx - iw - 1, getY() + 2, height - 4);
            g.drawString(f, s, tx, getY() + (height - 8) / 2, c, true);
        }
    }
}
