package com.frostcity.city;

import com.frostcity.FrostCity;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Properties;

/**
 * Связь с Телеграмом: общие уведомления города уходят в канал/чат через бота.
 * Настройка — config/frostcity-telegram.properties: enabled=true, token=…, chat=… (id чата или @канал).
 * Токен хранится только в этом файле на сервере.
 */
public final class Telegram {
    private Telegram() {}

    static boolean enabled;
    static String token = "", chat = "", prefix = "🏙 ";
    static HttpClient http;
    static long lastSend;

    public static void load() {
        Path p = Path.of("config", "frostcity-telegram.properties");
        try {
            if (!Files.exists(p)) {
                Files.createDirectories(p.getParent());
                Files.writeString(p, "# Город Стужи → Телеграм. Включить: enabled=true, вписать токен бота и id чата/канала\n"
                        + "enabled=false\ntoken=\nchat=\nprefix=🏙 \n", StandardCharsets.UTF_8);
            }
            Properties pr = new Properties();
            try (var r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) { pr.load(r); }
            enabled = Boolean.parseBoolean(pr.getProperty("enabled", "false").trim());
            token = pr.getProperty("token", "").trim();
            chat = pr.getProperty("chat", "").trim();
            prefix = pr.getProperty("prefix", "🏙 ");
            if (enabled && (token.isEmpty() || chat.isEmpty())) enabled = false;
            FrostCity.LOG.info("Telegram bridge: {}", enabled ? "on → " + chat : "off");
        } catch (Exception e) { FrostCity.LOG.warn("Telegram config: {}", e.toString()); enabled = false; }
    }

    public static boolean on() { return enabled; }

    /** Отправить сообщение асинхронно (не чаще раза в 1.2 с — ограничение Телеграма для групп). */
    public static void send(String text) {
        if (!enabled) return;
        try {
            if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
            long now = System.currentTimeMillis();
            long wait = Math.max(0, lastSend + 1200 - now);
            lastSend = now + wait;
            String body = "chat_id=" + URLEncoder.encode(chat, StandardCharsets.UTF_8) + "&text=" + URLEncoder.encode(prefix + text, StandardCharsets.UTF_8) + "&disable_notification=true";
            HttpRequest rq = HttpRequest.newBuilder(URI.create("https://api.telegram.org/bot" + token + "/sendMessage"))
                    .timeout(Duration.ofSeconds(15)).header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            java.util.concurrent.CompletableFuture.delayedExecutor(wait, java.util.concurrent.TimeUnit.MILLISECONDS)
                    .execute(() -> http.sendAsync(rq, HttpResponse.BodyHandlers.discarding())
                            .exceptionally(ex -> { FrostCity.LOG.warn("Telegram send failed: {}", ex.toString()); return null; }));
        } catch (Exception e) { FrostCity.LOG.warn("Telegram: {}", e.toString()); }
    }
}
