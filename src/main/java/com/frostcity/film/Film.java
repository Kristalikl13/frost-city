package com.frostcity.film;

import com.frostcity.FrostCity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Автосъёмка видеообзора. Включается ТОЛЬКО свойством -Dfrost.film (его ставит CI-сценарий film.yml);
 * в обычной игре этот класс ничего не делает. Сам создаёт плоский мир, ставит данжи и проходит сцены с подписями,
 * пишет отметки времени в film_marks.txt и закрывает игру.
 */
@Mod.EventBusSubscriber(modid = FrostCity.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class Film {
    private Film() {}

    public static final String MODE = System.getProperty("frost.film", "");
    public static final boolean ON = !MODE.isEmpty();
    /** Во сколько раз замедляем игру во время съёмки: программная графика рисует мало кадров, а замедление даёт плавный ролик. */
    public static final int SLOW = Integer.getInteger("frost.film.slow", 4);

    interface Tick { boolean run(int t); }

    private record Step(String name, Runnable start, Tick tick, int max) {}

    private enum Stage { WAIT_TITLE, TITLE, LOADING, SCRIPT, DONE }

    private static Stage stage = Stage.WAIT_TITLE;
    private static int stageTicks, stepTicks, idx = -1;
    private static final List<Step> STEPS = new ArrayList<>();
    private static String capChapter = "", capTitle = "", capSub = "";
    private static int capTick;

    // поза камеры, которую держим каждый тик (null — не трогаем)
    private static Vec3 camPos;
    private static float camYaw, camPitch;
    private static boolean lookOnly;
    private static Vec3 lookTarget;

    private static Minecraft mc() { return Minecraft.getInstance(); }

    private static void mark(String what) {
        try {
            Files.writeString(Path.of("film_marks.txt"), System.currentTimeMillis() + "|" + what + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception ignored) {}
        FrostCity.LOG.info("FILM {} {}", System.currentTimeMillis(), what);
    }

    // ================================================================== главный цикл
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (!ON || e.phase != TickEvent.Phase.END) return;
        Minecraft mc = mc();
        stageTicks++;
        mc.getToasts().clear();                                          // всплывашки достижений не нужны в кадре
        switch (stage) {
            case WAIT_TITLE -> {
                if (mc.screen instanceof TitleScreen) { stage = Stage.TITLE; stageTicks = 0; mark("TITLE_START"); }
                else if (mc.screen != null && stageTicks % 20 == 0 && mc.getOverlay() == null) {
                    FrostCity.LOG.info("FILM screen {}", mc.screen.getClass().getName());
                    if (stageTicks > 20 * 90) mc.setScreen(new TitleScreen());               // экран-помеха (онбординг и т.п.)
                }
            }
            case TITLE -> {
                if (stageTicks == 20 * 8) {
                    mark("TITLE_END");
                    createWorld();
                    stage = Stage.LOADING;
                    stageTicks = 0;
                }
            }
            case LOADING -> {
                if (mc.player != null && mc.level != null && (mc.screen == null || mc.screen instanceof com.frostcity.client.IntroScreen) && stageTicks > 40) {
                    if (stageTicks > 20 * 6 + 40 || mc.level.getChunkSource().getLoadedChunksCount() > 50) {
                        mark("PREP_START");
                        buildScript();
                        stage = Stage.SCRIPT;
                        stageTicks = 0;
                        idx = -1;
                        next();
                    }
                } else if (stageTicks > 20 * 300) finish();
            }
            case SCRIPT -> {
                if (idx >= STEPS.size()) { finish(); return; }
                Step s = STEPS.get(idx);
                boolean done;
                try {
                    done = s.tick.run(stepTicks++);
                } catch (Exception ex) {
                    FrostCity.LOG.warn("FILM step '{}' failed: {}", s.name, ex.toString());
                    done = true;
                }
                if (done || stepTicks > s.max) next();
                applyCamera();
            }
            case DONE -> {}
        }
    }

    private static void next() {
        idx++;
        stepTicks = 0;
        if (idx >= STEPS.size()) return;
        Step s = STEPS.get(idx);
        try {
            s.start.run();
        } catch (Exception ex) {
            FrostCity.LOG.warn("FILM step start '{}' failed: {}", s.name, ex.toString());
        }
    }

    /** Замедлить клиент (таймер) и сервер (FilmClock) в k раз. */
    private static void slowDown(int k) {
        try {
            java.lang.reflect.Field f = Minecraft.class.getDeclaredField("timer");
            f.setAccessible(true);
            f.set(mc(), new net.minecraft.client.Timer(20.0F / k, net.minecraft.Util.getMillis()));
            FilmClock.slow = k;
        } catch (Exception ex) {
            FrostCity.LOG.warn("FILM slow-mo failed: {}", ex.toString());
            mark("SLOW_FAILED");
        }
    }

    private static void finish() {
        if (stage == Stage.DONE) return;
        FilmClock.slow = 1;
        stage = Stage.DONE;
        mark("END");
        mc().stop();
    }

    private static void createWorld() {
        Minecraft mc = mc();
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DO_PATROL_SPAWNING).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        rules.getRule(GameRules.RULE_SENDCOMMANDFEEDBACK).set(false, null);
        rules.getRule(GameRules.RULE_KEEPINVENTORY).set(true, null);
        rules.getRule(GameRules.RULE_ANNOUNCE_ADVANCEMENTS).set(false, null);
        LevelSettings ls = new LevelSettings("Frost film", GameType.CREATIVE, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT);
        WorldOptions wo = new WorldOptions(20261124L, false, false);
        mc.createWorldOpenFlows().createFreshLevel("frost_film", ls, wo, ra -> {
            if (MODE.endsWith("pack5") || MODE.endsWith("pack6") || MODE.endsWith("pack7") || MODE.endsWith("pack8") || MODE.endsWith("pack9") || MODE.endsWith("pack10") || MODE.endsWith("pack11") || MODE.endsWith("pack12") || MODE.endsWith("pack13") || MODE.endsWith("pack14") || MODE.endsWith("pack15") || MODE.endsWith("pack16") || MODE.endsWith("pack17") || MODE.endsWith("pack18") || MODE.endsWith("pack19") || MODE.endsWith("pack20") || MODE.endsWith("pack21")) {   // настоящий мир вечной зимы (тип мира мода)
                try {
                    return ra.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(net.minecraft.resources.ResourceKey.create(Registries.WORLD_PRESET, FrostCity.id("frozen"))).value().createWorldDimensions();
                } catch (Exception ex) { FrostCity.LOG.warn("FILM frozen preset failed: {}", ex.toString()); }
            }
            var dims = ra.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions();
            try {   // снежное королевство: снег и снежный биом вместо травы
                var preset = ra.registryOrThrow(Registries.FLAT_LEVEL_GENERATOR_PRESET)
                        .getHolderOrThrow(net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorPresets.SNOWY_KINGDOM).value();
                return dims.replaceOverworldGenerator(ra, new net.minecraft.world.level.levelgen.FlatLevelSource(preset.settings()));
            } catch (Exception ex) {
                FrostCity.LOG.warn("FILM snowy preset failed: {}", ex.toString());
                return dims;
            }
        });
    }

    // ================================================================== камера
    private static void applyCamera() {
        LocalPlayer p = mc().player;
        if (p == null || false) return;
        if (lookTarget != null) {
            Vec3 eye = p.getEyePosition();
            Vec3 d = lookTarget.subtract(eye);
            float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
            float cy = p.getYRot(), dy = net.minecraft.util.Mth.wrapDegrees(yaw - cy);
            p.setYRot(cy + dy * 0.25F);
            p.setXRot(p.getXRot() + (pitch - p.getXRot()) * 0.25F);
            p.setYHeadRot(p.getYRot());
            return;
        }
        if (camPos == null) return;
        p.setPos(camPos.x, camPos.y, camPos.z);
        p.setDeltaMovement(Vec3.ZERO);
        p.setYRot(camYaw);
        p.setXRot(camPitch);
        p.setYHeadRot(camYaw);
        p.yBodyRot = camYaw;
    }

    private static void pose(Vec3 pos, Vec3 lookAt) {
        Vec3 eye = pos.add(0, 1.62, 0), d = lookAt.subtract(eye);
        camPos = pos;
        camYaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        camPitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
    }

    private static double smooth(double k) { k = Math.max(0, Math.min(1, k)); return k * k * (3 - 2 * k); }

    // ================================================================== шаги
    private static final List<Step> S = STEPS;

    private static void add(String n, Runnable start, Tick tick, double maxSec) { S.add(new Step(n, start, tick, (int) (maxSec * 20))); }

    private static void cmd(String... cs) {
        add("cmd " + cs[0], () -> { for (String c : cs) mc().player.connection.sendCommand(c); }, t -> t >= 2, 2);
    }

    private static void pause(double sec) { add("wait", () -> {}, t -> t >= sec * 20, sec + 1); }

    private static void run(String n, Runnable r) { add(n, r, t -> true, 1); }

    private static void until(String n, BooleanSupplier c, double maxSec) { add(n, () -> {}, t -> c.getAsBoolean(), maxSec); }

    private static void cap(String chapter, String title, String sub) {
        run("cap " + title, () -> {
            capChapter = chapter; capTitle = title; capSub = sub; capTick = stageTicks;
            mc().gui.getChat().clearMessages(false);
            mark("SCENE|" + chapter + "|" + title);
        });
    }

    private static void free() { run("free", () -> { camPos = null; lookTarget = null; }); }

    /** Телепорт (сервер знает сразу) и пауза, пока чанки подгрузятся. */
    private static void tp(double x, double y, double z, float yaw, float pitch, double settle) {
        run("tp", () -> {
            camPos = null;
            lookTarget = null;
            mc().player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.2f %.2f %.2f %.1f %.1f", x, y, z, yaw, pitch));
            if (settle >= 2) mark("HIDE_START");
        });
        pause(settle);
        if (settle >= 2) run("unhide", () -> mark("HIDE_END"));
    }

    private static void mode(String m) { cmd("gamemode " + m); }

    private static void tough() {
        cmd("effect give @s minecraft:resistance 100000 255 true", "effect give @s minecraft:regeneration 100000 255 true",
                "effect give @s minecraft:saturation 100000 255 true", "effect give @s minecraft:fire_resistance 100000 0 true");
    }

    /** Плавный пролёт из A в B, взгляд — на точку. */
    private static void move(Vec3 a, Vec3 b, Vec3 look, double sec) {
        add("move", () -> pose(a, look), t -> {
            double k = smooth(t / (sec * 20));
            pose(a.lerp(b, k), look);
            return t >= sec * 20;
        }, sec + 1);
    }

    private static void move(Supplier<Vec3> a, Supplier<Vec3> b, Supplier<Vec3> look, double sec) {
        Vec3[] v = new Vec3[3];
        add("move*", () -> { v[0] = a.get(); v[1] = b.get(); v[2] = look.get(); pose(v[0], v[2]); }, t -> {
            if (v[0] == null || v[1] == null || v[2] == null) return true;
            pose(v[0].lerp(v[1], smooth(t / (sec * 20))), v[2]);
            return t >= sec * 20;
        }, sec + 1);
    }

    /** Камера отъезжает из A в B, не сводя глаз с ближайшей твари этого типа. */
    private static void retreat(Vec3 a, Vec3 b, String type, double sec) {
        add("retreat", () -> pose(a, a.add(0, 0, 1)), t -> {
            Entity e = nearest(type, 96);
            Vec3 at = a.lerp(b, smooth(t / (sec * 20)));
            pose(at, e == null ? at.add(0, 0, 1) : e.position().add(0, e.getBbHeight() * 0.6, 0));
            return t >= sec * 20;
        }, sec + 1);
    }

    /** Облёт вокруг центра. */
    private static void orbit(Supplier<Vec3> center, double r, double h, double deg0, double deg1, double sec) {
        Vec3[] c = new Vec3[1];
        add("orbit", () -> c[0] = center.get(), t -> {
            if (c[0] == null) return true;
            double k = t / (sec * 20), a = Math.toRadians(deg0 + (deg1 - deg0) * k);
            pose(c[0].add(Math.sin(a) * r, h, Math.cos(a) * r), c[0].add(0, 1, 0));
            return t >= sec * 20;
        }, sec + 1);
    }

    private static void orbit(Vec3 center, double r, double h, double deg0, double deg1, double sec) { orbit(() -> center, r, h, deg0, deg1, sec); }

    /** Смотреть на ближайшую тварь этого типа (позицию не трогаем — можно драться). */
    private static void watch(String type, double sec) {
        add("watch " + type, () -> camPos = null, t -> {
            Entity e = nearest(type, 64);
            lookTarget = e == null ? null : e.position().add(0, e.getBbHeight() * 0.6, 0);
            return t >= sec * 20;
        }, sec + 1);
        run("unwatch", () -> lookTarget = null);
    }

    /** Камера сзади-сбоку от твари и следует за ней. */
    private static void follow(String type, double dist, double h, double sec) {
        add("follow " + type, () -> {}, t -> {
            Entity e = nearest(type, 96);
            if (e == null) return t > 40;
            double a = Math.toRadians(e.getYRot() + 140);
            Vec3 want = e.position().add(-Math.sin(a) * dist, h, Math.cos(a) * dist);
            Vec3 cur = camPos == null ? mc().player.position() : camPos;
            pose(cur.lerp(want, 0.08), e.position().add(0, e.getBbHeight() * 0.6, 0));
            return t >= sec * 20;
        }, sec + 1);
    }

    /** Идти пешком (в выживании) — для катсцен, которые запускаются при подходе. */
    private static void walk(double x0, double z0, double x1, double z1, double sec) {
        add("walk", () -> camPos = null, t -> {
            LocalPlayer p = mc().player;
            double k = Math.min(1, t / (sec * 20));
            p.setPos(x0 + (x1 - x0) * k, p.getY(), z0 + (z1 - z0) * k);
            return t >= sec * 20 || false;
        }, sec + 1);
    }

    private static Entity nearest(String type, double r) {
        Minecraft mc = mc();
        if (mc.level == null || mc.player == null) return null;
        var et = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation(type));
        Entity best = null;
        double bd = r * r;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e.getType() != et || !e.isAlive()) continue;
            double d = e.distanceToSqr(mc.player);
            if (d < bd) { bd = d; best = e; }
        }
        return best;
    }

    private static void interact(String type) {
        run("interact " + type, () -> {
            Entity e = nearest(type, 6);
            if (e != null && mc().gameMode != null) mc().gameMode.interact(mc().player, e, InteractionHand.MAIN_HAND);
        });
    }

    private static MinecraftServer server() { return mc().getSingleplayerServer(); }

    private static <T> T onServer(Supplier<T> s) {
        MinecraftServer srv = server();
        if (srv == null) return null;
        try { return srv.submit(s).get(5, java.util.concurrent.TimeUnit.SECONDS); } catch (Exception e) { return null; }
    }

    private static boolean buildIdle() { return true; }

    private static Vec3 v(double x, double y, double z) { return new Vec3(x, y, z); }


    private static void cam(net.minecraft.client.CameraType t) { run("camera " + t, () -> mc().options.setCameraType(t)); }

    private static void hold(String item) { cmd("item replace entity @s weapon.mainhand with " + item); }

    private static void closeScreen() { run("close", () -> mc().setScreen(null)); pause(0.5); }

    private static net.minecraft.server.level.ServerPlayer sp() { return server().getPlayerList().getPlayers().get(0); }

    // ================================================================== сценарии
    private static void buildScript() {
        String m = MODE.startsWith("film-") ? MODE.substring(5) : MODE;
        if (m.startsWith("shader-")) m = m.substring(7);
        Scenes.build(m);
    }

    /** Доступ сценариям к шагам. */
    static final class Api {
        static void cmd(String... c) { Film.cmd(c); }
        static void pause(double s) { Film.pause(s); }
        static void run(String n, Runnable r) { Film.run(n, r); }
        static void until(String n, BooleanSupplier c, double s) { Film.until(n, c, s); }
        static void cap(String a, String b, String c) { Film.cap(a, b, c); }
        static void free() { Film.free(); }
        static void tp(double x, double y, double z, float yaw, float pitch, double settle) { Film.tp(x, y, z, yaw, pitch, settle); }
        static void mode(String m) { Film.mode(m); }
        static void tough() { Film.tough(); }
        static void move(Vec3 a, Vec3 b, Vec3 look, double sec) { Film.move(a, b, look, sec); }
        static void move(Supplier<Vec3> a, Supplier<Vec3> b, Supplier<Vec3> look, double sec) { Film.move(a, b, look, sec); }
        static void orbit(Supplier<Vec3> c, double r, double h, double d0, double d1, double sec) { Film.orbit(c, r, h, d0, d1, sec); }
        static void orbit(Vec3 c, double r, double h, double d0, double d1, double sec) { Film.orbit(c, r, h, d0, d1, sec); }
        static void follow(String type, double dist, double h, double sec) { Film.follow(type, dist, h, sec); }
        static void pose(Vec3 p, Vec3 at) { Film.pose(p, at); }
        static void add(String n, Runnable start, Tick tick, double maxSec) { Film.add(n, start, tick, maxSec); }
        static void cam(net.minecraft.client.CameraType t) { Film.cam(t); }
        static void hold(String item) { Film.hold(item); }
        static void closeScreen() { Film.closeScreen(); }
        static <T> T onServer(Supplier<T> s) { return Film.onServer(s); }
        static net.minecraft.server.level.ServerPlayer sp() { return Film.sp(); }
        static Minecraft mc() { return Film.mc(); }
        static void mark(String w) { Film.mark(w); }
        static void slow() { Film.slowDown(SLOW); }
        static Vec3 v(double x, double y, double z) { return new Vec3(x, y, z); }
        static void hud(boolean on) { showHud = on; }
        static void sub(String s) { capSub = s; capTick = stageTicks; }
        static void hand(boolean on) { showHand = on; }
        static void caption(boolean on) { capTitle = on ? capTitle : ""; }
        static Entity nearest(String type, double r) { return Film.nearest(type, r); }
    }

    // ================================================================== картинка: подписи, без интерфейса и руки
    private static final Set<net.minecraft.resources.ResourceLocation> HIDE = Set.of(
            VanillaGuiOverlay.HOTBAR.id(), VanillaGuiOverlay.CROSSHAIR.id(), VanillaGuiOverlay.PLAYER_HEALTH.id(), VanillaGuiOverlay.ARMOR_LEVEL.id(),
            VanillaGuiOverlay.FOOD_LEVEL.id(), VanillaGuiOverlay.AIR_LEVEL.id(), VanillaGuiOverlay.EXPERIENCE_BAR.id(), VanillaGuiOverlay.ITEM_NAME.id(),
            VanillaGuiOverlay.MOUNT_HEALTH.id(), VanillaGuiOverlay.JUMP_BAR.id(), VanillaGuiOverlay.POTION_ICONS.id());

    @SubscribeEvent
    public static void hideHud(RenderGuiOverlayEvent.Pre e) {
        if (ON && !showHud && HIDE.contains(e.getOverlay().id())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void hideHand(RenderHandEvent e) { if (ON && !showHand) e.setCanceled(true); }

    /** Пакет 11: в кадре видно оружие в руке от первого лица. */
    private static boolean showHand, showHud;

    @SubscribeEvent
    public static void caption(RenderGuiEvent.Post e) {
        if (!ON || stage != Stage.SCRIPT || capTitle.isEmpty() || false) return;
        Minecraft mc = mc();
        GuiGraphics g = e.getGuiGraphics();
        int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        float age = (stageTicks - capTick + e.getPartialTick()) / 20F;
        float a = Math.min(1F, age / 0.5F) * (age < 8F ? 1F : Math.max(0F, 1F - (age - 8F) / 0.8F));
        if (a <= 0.02F) return;
        int alpha = (int) (a * 255) << 24;
        var font = mc.font;
        float ts = 1.6F;
        int maxW = Math.min(260, w - 30);
        if (font.width(capTitle) * ts > maxW) ts = Math.max(1F, maxW / (float) font.width(capTitle));
        var lines = font.split(net.minecraft.network.chat.Component.literal(capSub), maxW);
        int tw = (int) Math.min(maxW, Math.max(font.width(capTitle) * ts, lines.stream().mapToInt(font::width).max().orElse(0))) + 20;
        int boxH = 30 + (int) (9 * ts) + lines.size() * 10, y = h - 10 - boxH, x = w - 10 - tw;   // справа снизу — слева чат
        g.fill(x, y, x + tw, h - 10, (int) (a * 170) << 24);
        g.fill(x, y, x + 3, h - 10, alpha | 0xE0B040);
        if (!capChapter.isEmpty()) g.drawString(font, capChapter.toUpperCase(), x + 10, y + 5, alpha | 0xF0D080, false);
        g.pose().pushPose();
        g.pose().translate(x + 10, y + 16, 0);
        g.pose().scale(ts, ts, 1F);
        g.drawString(font, capTitle, 0, 0, alpha | 0xFFFFFF, true);
        g.pose().popPose();
        for (int i = 0; i < lines.size(); i++) g.drawString(font, lines.get(i), x + 10, y + 20 + (int) (9 * ts) + i * 10, alpha | 0xE8E4D8, false);
    }
}

