package com.frostcity.tech;

import com.frostcity.FrostCity;
import com.frostcity.city.City;
import com.frostcity.city.Hex;
import com.frostcity.city.Res;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Живая веб-карта города: встроенный HTTP-сервер (порт из config/frostcity-web.properties, выключен по умолчанию).
 * Страница рисует гексы города, игроков, запасы, главу и событие; обновляется каждые 5 секунд.
 */
public final class WebMap {
    private WebMap() {}

    static HttpServer http;
    static volatile String json = "{}";

    public static void start() {
        stop();
        try {
            Path p = Path.of("config", "frostcity-web.properties");
            if (!Files.exists(p)) {
                Files.createDirectories(p.getParent());
                Files.writeString(p, "# Живая веб-карта Города Стужи: enabled=true и порт; откройте http://адрес-сервера:порт/\nenabled=false\nport=8127\n", StandardCharsets.UTF_8);
            }
            Properties pr = new Properties();
            try (var r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) { pr.load(r); }
            if (!Boolean.parseBoolean(pr.getProperty("enabled", "false").trim())) return;
            int port = Integer.parseInt(pr.getProperty("port", "8127").trim());
            http = HttpServer.create(new InetSocketAddress(port), 0);
            http.createContext("/api/city", ex -> send(ex, "application/json", json));
            http.createContext("/", ex -> send(ex, "text/html", PAGE));
            http.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(2));
            http.start();
            FrostCity.LOG.info("Веб-карта города: http://0.0.0.0:{}/", port);
        } catch (Exception e) { FrostCity.LOG.warn("Web map: {}", e.toString()); }
    }

    public static void stop() { if (http != null) { http.stop(0); http = null; } }

    static void send(HttpExchange ex, String type, String body) throws java.io.IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", type + "; charset=utf-8");
        ex.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        ex.sendResponseHeaders(200, b.length);
        try (OutputStream o = ex.getResponseBody()) { o.write(b); }
    }

    static String esc(String s) { return s.replace("\\", "\\\\").replace("\"", "\\\""); }

    /** Раз в 5 секунд на потоке сервера: собрать снимок города. */
    public static void snapshot(MinecraftServer s, City c) {
        if (http == null) return;
        StringBuilder b = new StringBuilder("{");
        b.append("\"week\":").append(c.week).append(",\"temp\":").append(Math.round(c.temperature())).append(",\"pop\":").append(Math.round(c.pop))
                .append(",\"storm\":").append(c.story.stormLevel).append(",\"heat\":").append(Math.round(c.heatRatio * 100));
        String[] ch = com.frostcity.city.Story.CHAPTERS[Math.min(c.story.chapter, com.frostcity.city.Story.CHAPTERS.length - 1)];
        b.append(",\"chapter\":\"").append(esc(ch[0] + ": " + ch[1])).append("\",\"event\":\"").append(esc(c.happen.kind == com.frostcity.city.Happen.Kind.NONE ? "" : c.happen.kind.ru)).append("\"");
        b.append(",\"steward\":\"").append(esc(c.stewardName == null ? "" : c.stewardName)).append("\",\"stock\":{");
        int i = 0;
        for (Res r : Res.values()) b.append(i++ > 0 ? "," : "").append("\"").append(esc(r.ru)).append("\":").append(Math.round(c.stock[r.ordinal()]));
        b.append("},\"tiles\":[");
        i = 0;
        for (City.Tile t : c.tiles.values()) {
            var d = c.districtOf(t);
            b.append(i++ > 0 ? "," : "").append("[").append(Hex.cx(t.q, t.r)).append(",").append(Hex.cz(t.q, t.r)).append(",").append(t.state.ordinal()).append(",")
                    .append(d == null ? -1 : d.type.ordinal()).append(",").append(t.hub == null ? -1 : t.hub.ordinal()).append(",\"").append(esc(d == null ? "" : d.name)).append("\"]");
        }
        b.append("],\"players\":[");
        i = 0;
        for (ServerPlayer p : s.getPlayerList().getPlayers())
            b.append(i++ > 0 ? "," : "").append("[\"").append(esc(p.getGameProfile().getName())).append("\",").append(p.getBlockX() - c.center.getX()).append(",").append(p.getBlockZ() - c.center.getZ()).append("]");
        b.append("],\"cell\":").append(Math.max(Hex.cx(1, 0), Math.abs(Hex.cz(0, 1)))).append("}");
        json = b.toString();
    }

    static final String PAGE = """
            <!doctype html><html lang="ru"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
            <title>Город Стужи — живая карта</title>
            <style>body{margin:0;background:#0b1016;color:#e8e2d2;font:14px Georgia,serif}header{padding:12px 18px;background:linear-gradient(#1a2430,#0e141b);border-bottom:2px solid #b8893a}
            h1{margin:0;font-size:22px;color:#f2c46b;letter-spacing:.04em}#info{display:flex;flex-wrap:wrap;gap:14px;margin-top:6px;font-size:13px;color:#bfd6f0}
            main{display:flex;flex-wrap:wrap}canvas{flex:1 1 640px;max-width:100vw}aside{flex:0 0 260px;padding:12px 16px}
            .r{display:flex;justify-content:space-between;border-bottom:1px solid #223;padding:3px 0}.k{color:#9a9284}</style></head><body>
            <header><h1>ГОРОД СТУЖИ · Предел</h1><div id="info"></div></header><main><canvas id="c" width="900" height="760"></canvas><aside id="side"></aside></main>
            <script>
            const COL=[0xe0703c,0x8a6b4a,0x6f9a4e,0x5d6872,0xa05a3a,0x4f7fa8],HUB=0xc9a14a;
            const hex=n=>'#'+n.toString(16).padStart(6,'0');
            async function draw(){let d;try{d=await (await fetch('/api/city')).json()}catch(e){return}
            const c=document.getElementById('c'),g=c.getContext('2d');g.fillStyle='#0e1822';g.fillRect(0,0,c.width,c.height);
            let R=1;for(const t of d.tiles){R=Math.max(R,Math.hypot(t[0],t[1])+d.cell)}
            const k=Math.min(c.width,c.height)/2/R,ox=c.width/2,oy=c.height/2,s=d.cell*k*0.57;
            for(const t of d.tiles){const x=ox+t[0]*k,z=oy+t[1]*k;g.beginPath();
            for(let i=0;i<6;i++){const a=Math.PI/3*i+Math.PI/6;g.lineTo(x+Math.cos(a)*s,z+Math.sin(a)*s)}g.closePath();
            g.fillStyle=t[2]==0?'#a9c6e2':t[2]==1?'#9fc0e0':t[2]==2?'#d8d2c2':t[4]>=0?hex(HUB):t[3]>=0?hex(COL[t[3]]):'#777';g.fill();g.strokeStyle='#1a2e4a';g.stroke();
            if(t[5]&&k>0.6){g.fillStyle='#111';g.font='11px Georgia';g.textAlign='center';g.fillText(t[5],x,z+4)}}
            for(const p of d.players){const x=ox+p[1]*k,z=oy+p[2]*k;g.fillStyle='#ffe060';g.beginPath();g.arc(x,z,4,0,7);g.fill();g.fillStyle='#fff';g.font='12px Georgia';g.textAlign='left';g.fillText(p[0],x+6,z-4)}
            document.getElementById('info').innerHTML=`<span>Неделя ${d.week}</span><span>${d.temp}°</span><span>Жителей ${d.pop}</span><span>Тепло ${d.heat}%</span><span>${d.chapter}</span>`+(d.storm?`<span style="color:#f88">Буря ${d.storm}</span>`:'')+(d.event?`<span style="color:#ffb070">★ ${d.event}</span>`:'');
            let h='<h3 style="color:#f2c46b">Склад</h3>';for(const [n,v] of Object.entries(d.stock))h+=`<div class="r"><span class="k">${n}</span><b>${v}</b></div>`;
            h+=`<h3 style="color:#f2c46b">Распорядитель</h3><div>${d.steward||'—'}</div><h3 style="color:#f2c46b">Онлайн (${d.players.length})</h3>`+d.players.map(p=>`<div>${p[0]}</div>`).join('');
            document.getElementById('side').innerHTML=h}
            draw();setInterval(draw,5000);
            </script></body></html>""";
}
