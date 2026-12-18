package com.frostcity.client;

import com.frostcity.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

/**
 * Пролог для новичка: 1) заставка с историей мира (иллюстрация, текст печатается), 2) пролёт камеры по настоящему городу
 * с подписями — генератор, кварталы, лёд, шахты, склад, Пустошь, 3) «Что делать сейчас»: задачи главы и клавиши.
 * Пропустить — Esc или кнопка.
 */
public class IntroScreen extends Screen {
    static final String[][] SLIDES = {
            {"Великая Стужа", "Тридцать лет назад небо затянуло пеплом, и зима больше не ушла. Мороз держится у −30, бури приносят −60. Старые города вымерли."},
            {"Предел", "Те, кто выжил, собрались вокруг огромного угольного генератора. Так появился Предел — последний город. Вокруг него лёд в рост человека."},
            {"Ты — житель Предела", "Старый распорядитель умер у генератора. Город впервые сам выбирает, кто его поведёт. Фракции делят власть, угля всё меньше, а метеостанция пишет: давление падает…"},
    };

    final Net.Intro data;
    int phase;          // 0 — заставка, 1 — пролёт, 2 — итог
    int slide, shot;
    long t0 = System.currentTimeMillis();
    ArmorStand cam;
    boolean hidGui;

    public int phase() { return phase; }

    public IntroScreen(Net.Intro data) { super(Component.literal("Пролог")); this.data = data; }

    String[][] slides() { return data.slides.isEmpty() ? SLIDES : data.slides.toArray(new String[0][]); }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        // пролог с живыми кадрами: сразу кино, без картинок-слайдов
        if (phase == 0 && data.slides.isEmpty() && !data.shots.isEmpty() && data.shots.get(0).icon < 0) startTour();
        buttons();
    }

    void buttons() {
        clearWidgets();
        if (phase < 2) {
            addRenderableWidget(new Ui.FButton(width - 96, height - 24, 88, 16, "Пропустить", b -> finish()));
            if (phase == 0) addRenderableWidget(new Ui.FButton(width - 190, height - 24, 88, 16, "Дальше ▶", b -> nextSlide()));
        } else {
            addRenderableWidget(new Ui.FButton(width / 2 - 60, height - 40, 120, 20, data.endTitle.isEmpty() ? "В город" : "Закрыть", b -> onClose()).icon(Ui.I_GEN));
        }
    }

    float age() { return (System.currentTimeMillis() - t0) / 1000F; }

    void nextSlide() {
        t0 = System.currentTimeMillis();
        if (++slide >= slides().length) startTour();
    }

    void startTour() {
        phase = 1;
        shot = 0;
        t0 = System.currentTimeMillis();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && !data.shots.isEmpty()) {
            cam = new ArmorStand(EntityType.ARMOR_STAND, mc.level);
            cam.setInvisible(true);
            mc.setCameraEntity(cam);
            hidGui = !mc.options.hideGui;
            mc.options.hideGui = true;
        } else phase = 2;
        buttons();
    }

    void finish() {
        restore();
        phase = 2;
        buttons();
    }

    void restore() {
        Minecraft mc = Minecraft.getInstance();
        if (cam != null) {
            mc.setCameraEntity(mc.player);
            cam = null;
        }
        if (hidGui) { mc.options.hideGui = false; hidGui = false; }
    }

    @Override
    public void onClose() {
        restore();
        super.onClose();
    }

    @Override
    public void removed() { restore(); }

    static final float SHOT = 8F, STORY = 12F;

    static float dur(Net.Shot s) { return s.icon < 0 ? STORY : SHOT; }

    /** Номер кадра и время внутри него. */
    float[] at(float a) {
        float t0 = 0;
        for (int i = 0; i < data.shots.size(); i++) {
            float d = dur(data.shots.get(i));
            if (a < t0 + d) return new float[]{i, a - t0};
            t0 += d;
        }
        return new float[]{data.shots.size(), 0};
    }

    void moveCamera() {
        if (cam == null) return;
        float[] w = at(age());
        int i = (int) w[0];
        if (i >= data.shots.size()) { finish(); return; }
        shot = i;
        Net.Shot s = data.shots.get(i);
        double k = w[1] / dur(s);
        k = k * k * (3 - 2 * k);
        Vec3 p = new Vec3(s.ax + (s.bx - s.ax) * k, s.ay + (s.by - s.ay) * k, s.az + (s.bz - s.az) * k);
        Vec3 d = new Vec3(s.lx, s.ly, s.lz).subtract(p);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        cam.setPos(p.x, p.y, p.z);
        cam.xo = p.x; cam.yo = p.y; cam.zo = p.z;
        cam.xOld = p.x; cam.yOld = p.y; cam.zOld = p.z;
        cam.setYRot(yaw); cam.yRotO = yaw;
        cam.setXRot(pitch); cam.xRotO = pitch;
        cam.setYHeadRot(yaw);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        switch (phase) {
            case 0 -> renderSlide(g);
            case 1 -> { moveCamera(); renderTour(g); }
            default -> renderFinal(g);
        }
        super.render(g, mx, my, pt);
    }

    void renderSlide(GuiGraphics g) {
        float a = age();
        if (a > 11F) { nextSlide(); if (phase != 0) return; a = age(); }
        // иллюстрация с медленным наездом
        Ui.blend();
        float zoom = 1.04F + a * 0.004F + slide * 0.03F;
        int iw = (int) (width * zoom), ih = (int) (width * zoom * 576 / 1024F);
        if (ih < height * zoom) { ih = (int) (height * zoom); iw = ih * 1024 / 576; }
        g.blit(Ui.INTRO, (width - iw) / 2 - slide * 12, (height - ih) / 2, iw, ih, 0, 0, 1024, 576, 1024, 576);
        Ui.snow(g, width, height, System.currentTimeMillis() / 1000F, 90, 0.8F);
        Ui.frost(g, width, height, 0.45F);
        float fade = Math.min(1, a / 0.8F);
        g.fillGradient(0, height / 2, width, height, 0x00000000, ((int) (fade * 200) << 24));
        String[] s = slides()[slide];
        Ui.title(g, font, s[0].toUpperCase(), width / 2, height - 108, 1.6F);
        String full = s[1];
        int n = Math.min(full.length(), (int) (a * 38));
        String shown = full.substring(0, n);
        var lines = font.split(Component.literal(shown), Math.min(360, width - 60));
        int y = height - 82;
        for (var l : lines) { g.drawString(font, l, (width - font.width(l)) / 2, y, Ui.CREAM, true); y += 11; }
        for (int i = 0; i < slides().length; i++) g.fill(width / 2 - 20 + i * 14, height - 14, width / 2 - 12 + i * 14, height - 12, i == slide ? 0xFFF2C46B : 0x60FFFFFF);
    }

    void renderTour(GuiGraphics g) {
        if (cam == null) return;
        float a = age();
        if (shot >= data.shots.size()) return;
        Net.Shot s = data.shots.get(shot);
        float local = at(a)[1], D = dur(s);
        float al = Math.min(1, local / 0.6F) * Math.min(1, (D - local) / 0.6F);
        // кинорамки
        int bar = s.icon < 0 ? 34 : 22;
        g.fill(0, 0, width, bar, 0xF0000000);
        g.fill(0, height - bar, width, height, 0xF0000000);
        Ui.snow(g, width, height, System.currentTimeMillis() / 1000F, 50, 0.9F);
        if (shot == 0 && a < 2.5F)   // начало — из темноты
            g.fill(0, 0, width, height, ((int) (Math.max(0, 1 - a / 2.5F) * 255) << 24));
        if (s.icon < 0) {   // сюжетный титр: крупно, по центру, плавно
            float ta = Math.min(1, Math.max(0, (local - 0.8F) / 1.2F)) * Math.min(1, (D - local) / 1.0F);
            if (ta > 0.03F) {
                Ui.title(g, font, s.title.toUpperCase(), width / 2, height / 2 - 40, 1.9F);
                float tb = Math.min(1, Math.max(0, (local - 2.2F) / 1.2F)) * Math.min(1, (D - local) / 1.0F);
                var lines = font.split(Component.literal(s.text), Math.min(300, width - 60));
                int y = height / 2 - 8;
                if (tb > 0.05F) for (var l : lines) {
                    int w = font.width(l);
                    g.drawString(font, l, width / 2 - w / 2, y, ((int) (tb * 255) << 24) | 0xEDE3CF, true);
                    y += 11;
                }
            }
        } else if (al > 0.05F) {
            int pw = Math.min(330, width - 40), ph = 58, px = (width - pw) / 2, py = height - 22 - ph - 8;
            Ui.panel(g, px, py, pw, ph);
            Ui.icon(g, s.icon, px + 10, py + 10, 26);
            Ui.small(g, font, s.title.toUpperCase(), px + 42, py + 10, Ui.GOLD, 1F);
            var lines = font.split(Component.literal(s.text), (int) ((pw - 54) / 0.72F));
            float y = py + 23;
            for (var l : lines) {
                g.pose().pushPose(); g.pose().translate(px + 42, y, 0); g.pose().scale(0.72F, 0.72F, 1);
                g.drawString(font, l, 0, 0, Ui.CREAM, true); g.pose().popPose();
                y += 8;
            }
        }
        for (int i = 0; i < data.shots.size(); i++) g.fill(10 + i * 12, height - 13, 18 + i * 12, height - 11, i == shot ? 0xFFF2C46B : 0x60FFFFFF);
    }

    void renderFinal(GuiGraphics g) {
        Ui.backdrop(g, width, height);
        int pw = Math.min(380, width - 30), ph = Math.min(230, height - 20), px = (width - pw) / 2, py = (height - ph) / 2 - 8;
        Ui.panel(g, px, py, pw, ph);
        if (!data.endTitle.isEmpty()) {     // концовка сезона: итог вместо подсказок
            Ui.title(g, font, data.endTitle.toUpperCase(), width / 2, py + 10, 1.2F);
            int yy = py + 30;
            for (String para : data.endText.split("\n")) {
                for (var l : font.split(Component.literal(para), (int) ((pw - 28) / 0.72F))) {
                    g.pose().pushPose(); g.pose().translate(px + 14, yy, 0); g.pose().scale(0.72F, 0.72F, 1); g.drawString(font, l, 0, 0, Ui.CREAM, true); g.pose().popPose();
                    yy += 8;
                }
                yy += 4;
            }
            return;
        }
        Ui.title(g, font, "ЧТО ДЕЛАТЬ СЕЙЧАС", width / 2, py + 10, 1.2F);
        Net.Hud h = ClientState.hud;
        int y = py + 28, x = px + 14;
        if (h != null && !h.chapter.isEmpty()) {
            Ui.icon(g, Ui.I_IDEA, x, y - 1, 11);
            Ui.small(g, font, h.chapter, x + 14, y + 1, Ui.GOLD, 0.75F);
            y += 12;
            for (String gl : h.goals) { Ui.small(g, font, gl, x + 14, y, Ui.CREAM, 0.65F); y += 9; }
            y += 4;
        }
        Object[][] todo = {
                {Ui.I_MAT, "Добывай уголь, лес и металл — неси на Городской склад у генератора за теплоталоны."},
                {Ui.I_THERMO, "Следи за теплом тела (внизу слева). Грейся у огня и в тёплых кварталах."},
                {Ui.I_COUNCIL, "Вступи во фракцию и голосуй в Совете (K). Выдвигайся в распорядители."},
                {Ui.I_COMPASS, "Иди к сигнальным дымам в Пустоши (L) — там ящики с добычей."},
        };
        for (Object[] o : todo) {
            Ui.icon(g, (Integer) o[0], x, y - 1, 11);
            for (var l : font.split(Component.literal((String) o[1]), (int) ((pw - 44) / 0.65F))) {
                g.pose().pushPose(); g.pose().translate(x + 14, y + 1, 0); g.pose().scale(0.65F, 0.65F, 1); g.drawString(font, l, 0, 0, Ui.CREAM, true); g.pose().popPose();
                y += 7;
            }
            y += 4;
        }
        y += 2;
        Object[][] keys = {{"M", "карта", Ui.I_HOUSE}, {"K", "Совет", Ui.I_COUNCIL}, {"J", "идеи", Ui.I_IDEA}, {"L", "Пустошь", Ui.I_COMPASS}, {"H", "панель", Ui.I_CLOCK}};
        int kx = px + (pw - keys.length * 66) / 2;
        for (Object[] k : keys) {
            Ui.inset(g, kx, y, 60, 18);
            Ui.icon(g, (Integer) k[2], kx + 4, y + 3, 12);
            Ui.small(g, font, (String) k[0], kx + 19, y + 5, Ui.GOLD, 0.9F);
            Ui.small(g, font, (String) k[1], kx + 28, y + 6, Ui.CREAM, 0.6F);
            kx += 66;
        }
        Ui.small(g, font, "В инвентаре — книга «Устав Предела» и карта города. Пролог ещё раз: /city intro", px + 14, py + ph - 14, Ui.DIM, 0.55F);
    }

    @Override
    public boolean keyPressed(int key, int sc, int mods) {
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE && phase < 2) { finish(); return true; }
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE && phase == 0) { nextSlide(); return true; }
        return super.keyPressed(key, sc, mods);
    }
}
