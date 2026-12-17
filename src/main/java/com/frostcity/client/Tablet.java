package com.frostcity.client;

import com.frostcity.FrostCity;
import com.frostcity.city.Notes;
import com.frostcity.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * Планшет горожанина. Это не предмет: у каждого он всегда «в отдельном слоте» (справа от хотбара и слева в инвентаре),
 * его нельзя выбросить, потерять при смерти или украсть. Сюда приходят все сообщения города вместо чата.
 */
public final class Tablet {
    private Tablet() {}

    public static final ResourceLocation BODY = FrostCity.id("textures/gui/tablet.png"), SLOT = FrostCity.id("textures/gui/tablet_slot.png");
    public static final List<Notes.Note> NOTES = new ArrayList<>();
    public static int unread;
    public static Net.TabData data;
    public static boolean toastsOn = true, soundOn = true;

    record Toast(Notes.Note note, long born) {}

    static final List<Toast> TOASTS = new ArrayList<>();

    public static void note(Net.NoteMsg m) {
        NOTES.add(0, m.note);
        while (NOTES.size() > 150) NOTES.remove(NOTES.size() - 1);
        if (m.replay) return;
        if (Minecraft.getInstance().screen instanceof TabletScreen) return;
        unread++;
        if (toastsOn) {
            TOASTS.add(0, new Toast(m.note, System.currentTimeMillis()));
            while (TOASTS.size() > 3) TOASTS.remove(TOASTS.size() - 1);
        }
        if (soundOn) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
                m.note.actions().isEmpty() ? SoundEvents.NOTE_BLOCK_HAT.value() : SoundEvents.NOTE_BLOCK_BELL.value(), m.note.actions().isEmpty() ? 1.8F : 1.2F, 0.35F));
    }

    public static void open() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new TabletScreen());
    }

    static int catIcon(Notes.Cat c) {
        return switch (c) {
            case CITY -> Ui.I_GEN;
            case COUNCIL -> Ui.I_COUNCIL;
            case WASTES -> Ui.I_COMPASS;
            case SCOUT -> Ui.I_SITE;
            case STORM -> Ui.I_STORM;
            case PERSONAL -> Ui.I_PEOPLE;
        };
    }

    // ================================================================== слот справа от хотбара и всплывашки
    public static void hud(GuiGraphics g, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) return;
        int x = w / 2 + 91 + 8, y = h - 23;
        if (mc.player.getOffhandItem().isEmpty() || mc.options.mainHand().get() == net.minecraft.world.entity.HumanoidArm.RIGHT) { /* левая рука слева — место справа свободно */ }
        slot(g, mc.font, x, y, 22);
        toasts(g, mc.font, w, h);
    }

    static void slot(GuiGraphics g, Font f, int x, int y, int s) {
        Ui.blend();
        g.blit(SLOT, x, y, s, s, 0, 0, 64, 64, 64, 64);
        if (unread > 0) {
            String n = unread > 99 ? "99" : String.valueOf(unread);
            int bw = Math.max(8, f.width(n) + 3);
            g.fill(x + s - bw + 2, y - 3, x + s + 2, y + 6, 0xFFC0392B);
            g.fill(x + s - bw + 2, y - 3, x + s + 2, y - 2, 0xFFFF7F6A);
            Ui.small(g, f, n, x + s - bw + 3.5F, y - 1.5F, 0xFFFFFFFF, 0.75F);
        }
        Ui.small(g, f, ClientSetup.TABLET_KEY.getTranslatedKeyMessage().getString(), x + 1.5F, y + s - 6.5F, 0xFFEDE4CF, 0.55F);
    }

    static void toasts(GuiGraphics g, Font f, int w, int h) {
        long now = System.currentTimeMillis();
        TOASTS.removeIf(t -> now - t.born > 7000);
        int y = h - 64;
        for (Toast t : TOASTS) {
            float age = (now - t.born) / 1000F;
            float slide = Math.min(1, age / 0.35F) * Math.min(1, (7 - age) / 0.5F);
            int tw = 178;
            List<FormattedCharSequence> lines = f.split(Component.literal(t.note.text()), (int) ((tw - 30) / 0.62F));
            int n = Math.min(3, lines.size());
            int th = 15 + n * 7;
            int x = (int) (-tw + (tw + 6) * ease(slide));
            y -= th + 3;
            Ui.panel(g, x, y, tw, th);
            g.fill(x + 3, y + 3, x + 5, y + th - 3, 0xFF000000 | t.note.color());
            Ui.icon(g, catIcon(t.note.cat()), x + 8, y + 4, 11);
            Ui.small(g, f, t.note.cat().ru.toUpperCase(), x + 22, y + 4, Ui.GOLD, 0.58F);
            for (int i = 0; i < n; i++) {
                g.pose().pushPose();
                g.pose().translate(x + 22, y + 11 + i * 7, 0);
                g.pose().scale(0.62F, 0.62F, 1);
                g.drawString(f, lines.get(i), 0, 0, Ui.CREAM, false);
                g.pose().popPose();
            }
            if (!t.note.actions().isEmpty()) Ui.small(g, f, "▶ ответ в планшете", x + tw - 70, y + 4, 0xFFFFD060, 0.5F);
        }
    }

    static float ease(float t) { return 1 - (1 - t) * (1 - t) * (1 - t); }

    // ================================================================== слот в инвентаре
    static int[] invSlot(AbstractContainerScreen<?> s) { return new int[]{s.getGuiLeft() - 26, s.getGuiTop() + 6}; }

    @Mod.EventBusSubscriber(modid = FrostCity.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent
        public static void render(ScreenEvent.Render.Post e) {
            var sc = e.getScreen();
            if (sc instanceof InventoryScreen || sc instanceof CreativeModeInventoryScreen) {
                int[] p = invSlot((AbstractContainerScreen<?>) sc);
                Ui.panel(e.getGuiGraphics(), p[0] - 3, p[1] - 3, 28, 40);
                slot(e.getGuiGraphics(), Minecraft.getInstance().font, p[0], p[1], 22);
                Ui.small(e.getGuiGraphics(), Minecraft.getInstance().font, "Планшет", p[0] - 1, p[1] + 25, Ui.GOLD, 0.5F);
            }
            if (!(sc instanceof TabletScreen)) toasts(e.getGuiGraphics(), Minecraft.getInstance().font, sc.width, sc.height);
        }

        @SubscribeEvent
        public static void click(ScreenEvent.MouseButtonPressed.Pre e) {
            var sc = e.getScreen();
            if (!(sc instanceof InventoryScreen || sc instanceof CreativeModeInventoryScreen)) return;
            int[] p = invSlot((AbstractContainerScreen<?>) sc);
            if (e.getMouseX() >= p[0] && e.getMouseX() < p[0] + 22 && e.getMouseY() >= p[1] && e.getMouseY() < p[1] + 22) {
                open();
                e.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void logout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) {
            NOTES.clear();
            TOASTS.clear();
            unread = 0;
            data = null;
        }
    }
}
