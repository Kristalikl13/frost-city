package com.frostcity.client;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Настройки игрока (только у него): размер панели, что показывать, густота снега, гул толпы. */
public final class Cfg {
    private Cfg() {}

    public static float scale = 1F, snow = 1F, crowd = 1F;
    public static boolean story = true, scout = true, body = true, grade = true;
    static final Path FILE = Path.of("config", "frostcity-client.properties");

    public static void load() {
        try {
            if (!Files.exists(FILE)) return;
            Properties p = new Properties();
            try (var r = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) { p.load(r); }
            scale = f(p, "scale", 1F); snow = f(p, "snow", 1F); crowd = f(p, "crowd", 1F);
            story = b(p, "story"); scout = b(p, "scout"); body = b(p, "body"); grade = b(p, "grade");
            CityHud.shown = "true".equals(p.getProperty("panel", "false"));
            Tablet.toastsOn = b(p, "toasts");
            Tablet.soundOn = b(p, "sounds");
        } catch (Exception ignored) {}
    }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Properties p = new Properties();
            p.setProperty("scale", String.valueOf(scale)); p.setProperty("snow", String.valueOf(snow)); p.setProperty("crowd", String.valueOf(crowd));
            p.setProperty("story", String.valueOf(story)); p.setProperty("scout", String.valueOf(scout)); p.setProperty("body", String.valueOf(body)); p.setProperty("grade", String.valueOf(grade));
            p.setProperty("panel", String.valueOf(CityHud.shown)); p.setProperty("toasts", String.valueOf(Tablet.toastsOn)); p.setProperty("sounds", String.valueOf(Tablet.soundOn));
            try (var w = Files.newBufferedWriter(FILE, StandardCharsets.UTF_8)) { p.store(w, "Город Стужи — настройки игрока"); }
        } catch (Exception ignored) {}
    }

    static float f(Properties p, String k, float d) { try { return Float.parseFloat(p.getProperty(k, String.valueOf(d))); } catch (Exception e) { return d; } }

    static boolean b(Properties p, String k) { return !"false".equals(p.getProperty(k, "true")); }
}
