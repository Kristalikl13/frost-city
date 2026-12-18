package com.frostcity.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Настройки интерфейса: размер панели, какие блоки показывать, густота снега, громкость толпы, уведомления. */
public class SettingsScreen extends Screen {
    final Screen back;
    int x, y, w, h;
    final List<int[]> hot = new ArrayList<>();
    static final float[] SCALES = {0.75F, 0.85F, 1F, 1.15F, 1.3F};
    static final float[] SNOW = {0.25F, 0.5F, 0.75F, 1F, 1.25F, 1.5F};
    static final float[] CROWD = {0F, 0.35F, 0.7F, 1F};

    public SettingsScreen(Screen back) { super(Component.literal("Настройки")); this.back = back; }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        w = Math.min(width - 20, 300);
        h = Math.min(height - 20, 236);
        x = (width - w) / 2;
        y = (height - h) / 2;
        addRenderableWidget(new Ui.FButton(x + w - 64, y + h - 22, 56, 16, "Готово", b -> onClose()));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Ui.backdrop(g, width, height);
        Ui.panel(g, x, y, w, h);
        hot.clear();
        Ui.title(g, font, "НАСТРОЙКИ", x + w / 2, y + 8, 1F);
        int yy = y + 26, lx = x + 12, vx = x + 120;
        row(g, "Размер панели", lx, yy);
        for (int i = 0; i < SCALES.length; i++) chip(g, vx + i * 34, yy, 32, Math.round(SCALES[i] * 100) + "%", Cfg.scale == SCALES[i], 100 + i, mx, my);
        yy += 16;
        row(g, "Большая панель города (H)", lx, yy); chip(g, vx, yy, 60, CityHud.shown ? "вкл" : "выкл", CityHud.shown, 200, mx, my); yy += 16;
        row(g, "Глава и задачи", lx, yy); chip(g, vx, yy, 60, Cfg.story ? "вкл" : "выкл", Cfg.story, 201, mx, my); yy += 16;
        row(g, "Задание разведки", lx, yy); chip(g, vx, yy, 60, Cfg.scout ? "вкл" : "выкл", Cfg.scout, 202, mx, my); yy += 16;
        row(g, "Тепло тела внизу", lx, yy); chip(g, vx, yy, 60, Cfg.body ? "вкл" : "выкл", Cfg.body, 203, mx, my); yy += 16;
        row(g, "Густота снега", lx, yy);
        for (int i = 0; i < SNOW.length; i++) chip(g, vx + i * 28, yy, 26, Math.round(SNOW[i] * 100) + "", Cfg.snow == SNOW[i], 300 + i, mx, my);
        yy += 16;
        row(g, "Гул толпы", lx, yy);
        String[] cr = {"тихо", "35%", "70%", "100%"};
        for (int i = 0; i < CROWD.length; i++) chip(g, vx + i * 34, yy, 32, cr[i], Cfg.crowd == CROWD[i], 400 + i, mx, my);
        yy += 16;
        row(g, "Холодная цветокоррекция", lx, yy); chip(g, vx, yy, 60, Cfg.grade ? "вкл" : "выкл", Cfg.grade, 502, mx, my); yy += 16;
        row(g, "Всплывающие уведомления", lx, yy); chip(g, vx, yy, 60, Tablet.toastsOn ? "вкл" : "выкл", Tablet.toastsOn, 500, mx, my); yy += 16;
        row(g, "Звук уведомлений", lx, yy); chip(g, vx, yy, 60, Tablet.soundOn ? "вкл" : "выкл", Tablet.soundOn, 501, mx, my); yy += 16;
        Ui.small(g, font, "Сохраняется только у тебя (config/frostcity-client.properties)", lx, y + h - 18, Ui.DIM, 0.55F);
        super.render(g, mx, my, pt);
    }

    void row(GuiGraphics g, String s, int x, int y) { Ui.small(g, font, s, x, y + 2, Ui.CREAM, 0.7F); }

    void chip(GuiGraphics g, int bx, int by, int bw, String s, boolean on, int id, int mx, int my) {
        boolean hov = mx >= bx && mx < bx + bw && my >= by && my < by + 11;
        g.fill(bx, by, bx + bw, by + 11, on ? 0xFF8C5A1E : hov ? 0xFF2E3742 : 0xFF1E242C);
        g.fill(bx, by, bx + bw, by + 1, on ? 0x80FFE0A0 : 0x40FFFFFF);
        Ui.small(g, font, s, bx + bw / 2F - font.width(s) * 0.3F, by + 2.5F, on ? 0xFFFFF4DC : 0xFFD8CCB8, 0.6F);
        hot.add(new int[]{bx, by, bw, 11, id});
    }

    @Override
    public boolean mouseClicked(double mx, double my, int b) {
        for (int[] c : hot) {
            if (mx < c[0] || mx >= c[0] + c[2] || my < c[1] || my >= c[1] + c[3]) continue;
            int id = c[4];
            if (id >= 100 && id < 200) Cfg.scale = SCALES[id - 100];
            else if (id == 200) CityHud.shown = !CityHud.shown;
            else if (id == 201) Cfg.story = !Cfg.story;
            else if (id == 202) Cfg.scout = !Cfg.scout;
            else if (id == 203) Cfg.body = !Cfg.body;
            else if (id >= 300 && id < 400) Cfg.snow = SNOW[id - 300];
            else if (id >= 400 && id < 500) Cfg.crowd = CROWD[id - 400];
            else if (id == 500) Tablet.toastsOn = !Tablet.toastsOn;
            else if (id == 501) Tablet.soundOn = !Tablet.soundOn;
            else if (id == 502) Cfg.grade = !Cfg.grade;
            Cfg.save();
            minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1.2F, 0.4F));
            return true;
        }
        return super.mouseClicked(mx, my, b);
    }

    @Override public void onClose() { Cfg.save(); minecraft.setScreen(back); }
}
