package com.frostcity.client;

import com.frostcity.FrostCity;
import com.frostcity.Reg;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Погода на клиенте: снегопад частицами с ветром и порывами, позёмка в бурю, пар дыхания у всех игроков на морозе,
 * вой ветра (три слоя, тише под крышей), дрожь камеры и рук от холода, ветер сносит в лютую бурю.
 */
public final class WeatherFx {
    private WeatherFx() {}

    /** Ветер сейчас, блоков за тик. */
    public static double wx, wz, gust;
    static float bodySmooth = 100, shiver;
    static int ticks;
    static final RandomSource R = RandomSource.create();
    static final WindSound[] WIND = new WindSound[3];

    static int storm() { return ClientState.hud == null ? 0 : ClientState.hud.storm; }

    /** Холодный ли край там, где игрок (вечная зима — везде в мире мода). */
    static boolean cold(ClientLevel l, BlockPos p) {
        return l.dimension() == Level.OVERWORLD && l.getBiome(p).value().coldEnoughToSnow(p);
    }

    static void wind(long t, int storm) {
        double a = 2.0 + 0.6 * Math.sin(t / 9000.0) + 1.3 * Math.sin(t / 23000.0 + 1) + 0.15 * Math.sin(t / 140.0);
        gust = 0.72 + 0.28 * Math.sin(t / 37.0) * Math.sin(t / 91.0 + 2) + (storm >= 2 ? 0.2 * Math.max(0, Math.sin(t / 53.0)) : 0);
        double s = (0.03 + storm * 0.085) * gust;
        wx = Math.cos(a) * s;
        wz = Math.sin(a) * s;
    }

    static float density() {
        var ps = Minecraft.getInstance().options.particles().get();
        return (ps == ParticleStatus.ALL ? 1F : ps == ParticleStatus.DECREASED ? 0.45F : 0.15F) * Cfg.snow;
    }

    // ================================================================== тик
    static void tick(Minecraft mc) {
        ClientLevel l = mc.level;
        if (l == null || mc.player == null) return;
        ticks++;
        int storm = storm();
        wind(l.getGameTime(), storm);
        if (ClientState.hud != null) bodySmooth += (ClientState.hud.body - bodySmooth) * 0.05F;
        boolean player = !mc.player.isCreative() && !mc.player.isSpectator();
        shiver = player ? Mth.clamp((45 - bodySmooth) / 45F, 0, 1) : 0;
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 c = cam.getPosition();
        BlockPos cp = BlockPos.containing(c);
        boolean cold = cold(l, cp);
        sounds(mc, cold, storm, l.canSeeSky(cp));
        sparkle(mc, l);
        if (!cold || mc.isPaused()) return;
        snow(mc, l, c, storm);
        breath(mc, l, storm);
        // лютая буря сносит с ног
        if (player && storm >= 2 && l.canSeeSky(mc.player.blockPosition().above())) {
            double k = storm == 2 ? 0.02 : 0.05;
            mc.player.setDeltaMovement(mc.player.getDeltaMovement().add(wx * k, 0, wz * k));
        }
    }

    /** Сколько снега в точке: за городом — весь, в тёплом городе почти нет (в бурю немного). */
    static double cityCut(double x, double z, int storm) {
        var h = ClientState.hud;
        if (h == null || h.cityR <= 0) return 1;
        double d = Math.hypot(x - h.cityX, z - h.cityZ);
        double in = h.cityR * 0.6;
        double k = d <= in ? 0 : d >= h.cityR ? 1 : (d - in) / (h.cityR - in);
        k = k * k * (3 - 2 * k);
        return Math.max(k, storm * 0.14);
    }

    static void snow(Minecraft mc, ClientLevel l, Vec3 c, int storm) {
        long t = l.getGameTime();
        double calm = 1.0 + 0.3 * Math.sin(t / 1700.0) * Math.sin(t / 4100.0 + 1);   // то метёт сильнее, то слабее
        double base = storm == 0 ? calm * Atmos.snowMul() : storm == 1 ? 1.6 : storm == 2 ? 2.3 : 3.0;
        int n = (int) (base * 70 * density());
        int rad = 20;
        for (int i = 0; i < n; i++) {
            double x = c.x + (R.nextDouble() * 2 - 1) * rad - wx * 30, z = c.z + (R.nextDouble() * 2 - 1) * rad - wz * 30;
            if (R.nextDouble() > cityCut(x, z, storm)) continue;
            double y = c.y + R.nextDouble() * 18 - 3;
            int top = l.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
            if (y < top) continue;
            mc.particleEngine.createParticle(Reg.SNOWFLAKE.get(), x, y, z, 0, 0, 0);
        }
        if (storm >= 1) {   // позёмка: снег несёт над самой землёй
            int m = (int) (storm * 9 * density());
            for (int i = 0; i < m; i++) {
                double x = c.x + (R.nextDouble() * 2 - 1) * 16 - wx * 30, z = c.z + (R.nextDouble() * 2 - 1) * 16 - wz * 30;
                if (R.nextDouble() > cityCut(x, z, storm)) continue;
                int top = l.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
                if (Math.abs(top - c.y) > 8) continue;
                mc.particleEngine.createParticle(Reg.DRIFT.get(), x, top + 0.05 + R.nextDouble() * (0.3 + storm * 0.35), z, 0, 0, 0);
            }
        }
    }

    /** Цели разведчика светятся искрами — их видно издалека в метель. */
    static void sparkle(Minecraft mc, ClientLevel l) {
        var h = ClientState.hud;
        if (h == null || h.targets.length == 0 || ticks % 3 != 0) return;
        for (long t : h.targets) {
            BlockPos p = BlockPos.of(t);
            double x = p.getX() + 0.5, y = p.getY() + 1.1, z = p.getZ() + 0.5;
            l.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD, x + (R.nextDouble() - 0.5) * 0.6, y, z + (R.nextDouble() - 0.5) * 0.6, 0, 0.05 + R.nextDouble() * 0.05, 0);
            if (ticks % 12 == 0) for (int k = 0; k < 6; k++)
                l.addParticle(net.minecraft.core.particles.ParticleTypes.WAX_ON, x, y + k * 1.5, z, 0, 0.02, 0);
        }
    }

    /** Пар изо рта у всех, кто стоит на морозе. */
    static void breath(Minecraft mc, ClientLevel l, int storm) {
        var h = ClientState.hud;
        float temp = h == null ? -20 : h.temp;
        if (temp > 2) return;
        java.util.List<net.minecraft.world.entity.LivingEntity> who = new java.util.ArrayList<>(l.players());
        who.addAll(l.getEntitiesOfClass(com.frostcity.people.Citizen.class, mc.player.getBoundingBox().inflate(24)));
        for (net.minecraft.world.entity.LivingEntity p : who) {
            if (p.distanceToSqr(mc.player) > 32 * 32 || p.isInvisible() || p.isUnderWater()) continue;
            boolean me = p == mc.player;
            int period = p.isSprinting() ? 22 : 46;
            int ph = (int) ((p.getId() * 7919L + ticks) % period);
            if (ph > 6 || ph % 2 != 0) continue;
            Vec3 look = p.getLookAngle();
            Vec3 e = p.getEyePosition().add(look.x * 0.32, -0.12, look.z * 0.32);
            if (!l.isEmptyBlock(BlockPos.containing(e))) continue;
            double v = 0.035 + R.nextDouble() * 0.02;
            mc.particleEngine.createParticle(Reg.BREATH.get(), e.x, e.y, e.z, look.x * v + wx * 0.3, 0.004, look.z * v + wz * 0.3);
        }
    }

    // ================================================================== звук
    static void sounds(Minecraft mc, boolean cold, int storm, boolean sky) {
        SoundEvent[] ev = {Reg.WIND_LIGHT.get(), Reg.WIND_STRONG.get(), Reg.WIND_BLIZZARD.get()};
        for (int i = 0; i < 3; i++) {
            if (WIND[i] == null || WIND[i].isStopped() || !mc.getSoundManager().isActive(WIND[i])) {
                if (!cold) continue;
                WIND[i] = new WindSound(ev[i], i);
                mc.getSoundManager().play(WIND[i]);
            }
        }
    }

    static float windTarget(int layer) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return 0;
        BlockPos p = BlockPos.containing(mc.gameRenderer.getMainCamera().getPosition());
        if (!cold(mc.level, p)) return 0;
        int s = storm();
        float[][] mix = {{0.55F, 0.0F, 0.0F}, {0.25F, 0.75F, 0.15F}, {0.0F, 0.55F, 0.7F}, {0.0F, 0.25F, 1.0F}};
        float v = mix[Math.min(3, s)][layer];
        float out = mc.level.canSeeSky(p) ? 1F : 0.28F;
        float hi = Mth.clamp((p.getY() - 70) / 60F, 0, 0.5F);
        return Mth.clamp(v * out * (float) (0.75 + 0.4 * (gust - 0.72)) * (1 + hi), 0, 1);
    }

    static final class WindSound extends AbstractTickableSoundInstance {
        final int layer;

        WindSound(SoundEvent e, int layer) {
            super(e, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.layer = layer;
            looping = true;
            delay = 0;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
            volume = 0.001F;
        }

        @Override public boolean canStartSilent() { return true; }

        @Override
        public void tick() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) { stop(); return; }
            volume += (windTarget(layer) - volume) * 0.04F;
            if (volume < 0.001F) volume = 0.001F;
            pitch = (float) (0.92 + 0.12 * gust);
        }
    }

    // ================================================================== частицы
    abstract static class Base extends TextureSheetParticle {
        Base(ClientLevel l, double x, double y, double z) { super(l, x, y, z); }

        @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
    }

    /** Снежинка: падает, кружится, несётся ветром; упав, тает за полсекунды. */
    static final class Flake extends Base {
        final double fall, flutter, phase, weight;
        int ground;
        boolean hit;
        float spin;

        Flake(ClientLevel l, double x, double y, double z, SpriteSet s) {
            super(l, x, y, z);
            pickSprite(s);
            weight = 0.6 + random.nextDouble() * 0.8;
            double r = random.nextDouble();
            quadSize = (float) ((r < 0.7 ? 0.06 + random.nextDouble() * 0.06 : r < 0.93 ? 0.12 + random.nextDouble() * 0.08 : 0.2 + random.nextDouble() * 0.1)
                    + (storm() >= 2 ? 0.03F : 0));
            spin = (float) ((random.nextDouble() - 0.5) * 0.12);
            roll = random.nextFloat() * 6.28F;
            oRoll = roll;
            fall = 0.045 + 0.04 * weight + storm() * 0.012;
            flutter = 0.006 + random.nextDouble() * 0.012;
            phase = random.nextDouble() * 6.28;
            lifetime = 260;
            hasPhysics = true;
            gravity = 0;
            friction = 1;
            xd = wx;
            zd = wz;
            yd = -fall;
            alpha = 0;
            // чуть серо-голубые: на белом снегу и светлом небе чисто белые хлопья не видны
            float tint = 0.78F + random.nextFloat() * 0.14F;
            setColor(tint, Math.min(1F, tint + 0.04F), Math.min(1F, tint + 0.12F));
        }

        @Override
        public void tick() {
            xo = x; yo = y; zo = z;
            if (age++ >= lifetime) { remove(); return; }
            if (onGround || hit) {
                alpha *= 0.82F;
                if (++ground > 10) remove();
                return;
            }
            oRoll = roll;
            roll += spin;
            double a = phase + age * 0.21;
            double lag = 0.06 / weight;
            xd += (wx * (1.15 - weight * 0.2) - xd) * lag + Math.cos(a) * flutter;
            zd += (wz * (1.15 - weight * 0.2) - zd) * lag + Math.sin(a * 1.3) * flutter;
            yd += (-fall * (0.8 + 0.25 * gust) - yd) * 0.1 + Math.sin(a * 0.7) * flutter * 0.4;
            double px = x, pz = z, ix = xd, iz = zd;
            move(xd, yd, zd);
            if (Math.abs(x - px) + Math.abs(z - pz) < 0.3 * (Math.abs(ix) + Math.abs(iz)) && Math.abs(ix) + Math.abs(iz) > 0.02) hit = true;   // ударилась о стену
            alpha = Math.min(0.95F, alpha + 0.12F);
            Vec3 c = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            double dx = x - c.x, dz = z - c.z;
            if (dx * dx + dz * dz > 30 * 30 || y < c.y - 10) remove();
        }
    }

    /** Позёмка: клочья снега низко над землёй, быстро по ветру. */
    static final class Drift extends Base {
        Drift(ClientLevel l, double x, double y, double z, SpriteSet s) {
            super(l, x, y, z);
            pickSprite(s);
            quadSize = (float) (0.18 + random.nextDouble() * 0.3);
            lifetime = 24 + random.nextInt(24);
            hasPhysics = true;
            gravity = 0;
            friction = 1;
            double k = 2.2 + random.nextDouble();
            xd = wx * k;
            zd = wz * k;
            yd = (random.nextDouble() - 0.4) * 0.02;
            alpha = 0;
        }

        @Override
        public void tick() {
            xo = x; yo = y; zo = z;
            if (age++ >= lifetime) { remove(); return; }
            double px = x, pz = z;
            move(xd, yd, zd);
            if (Math.abs(x - px) + Math.abs(z - pz) < 0.3 * (Math.abs(xd) + Math.abs(zd))) { remove(); return; }
            yd *= 0.95;
            float f = age / (float) lifetime;
            alpha = 0.42F * Math.min(1, f * 5) * Math.min(1, (1 - f) * 3);
        }
    }

    /** Пар дыхания: облачко растёт, светлеет и тает. */
    static final class Breath extends Base {
        final float grow;

        Breath(ClientLevel l, double x, double y, double z, double vx, double vy, double vz, SpriteSet s) {
            super(l, x, y, z);
            pickSprite(s);
            xd = vx; yd = vy; zd = vz;
            quadSize = 0.05F;
            grow = 0.012F + random.nextFloat() * 0.006F;
            lifetime = 22 + random.nextInt(10);
            hasPhysics = false;
            gravity = 0;
            friction = 0.9F;
            alpha = 0.5F;
            roll = random.nextFloat() * 6.28F;
            oRoll = roll;
        }

        @Override
        public void tick() {
            super.tick();
            quadSize += grow;
            oRoll = roll;
            roll += 0.02F;
            float f = age / (float) lifetime;
            alpha = 0.5F * (1 - f) * (1 - f);
            yd += 0.0015;
        }
    }

    // ================================================================== регистрация и события
    @Mod.EventBusSubscriber(modid = FrostCity.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        @SubscribeEvent
        public static void particles(RegisterParticleProvidersEvent e) {
            e.registerSpriteSet(Reg.SNOWFLAKE.get(), s -> (ParticleProvider<SimpleParticleType>) (t, l, x, y, z, vx, vy, vz) -> new Flake(l, x, y, z, s));
            e.registerSpriteSet(Reg.DRIFT.get(), s -> (ParticleProvider<SimpleParticleType>) (t, l, x, y, z, vx, vy, vz) -> new Drift(l, x, y, z, s));
            e.registerSpriteSet(Reg.BREATH.get(), s -> (ParticleProvider<SimpleParticleType>) (t, l, x, y, z, vx, vy, vz) -> new Breath(l, x, y, z, vx, vy, vz, s));
        }
    }

    @Mod.EventBusSubscriber(modid = FrostCity.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ForgeBus {
        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent e) {
            if (e.phase == TickEvent.Phase.END) WeatherFx.tick(Minecraft.getInstance());
        }

        /** Дрожь от холода: камера мелко трясётся, сильнее при обморожении. */
        @SubscribeEvent
        public static void camera(ViewportEvent.ComputeCameraAngles e) {
            float s = shiver;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.player.hasEffect(Reg.FROSTBITE.get())) s = Math.max(s, 0.35F + 0.3F * mc.player.getEffect(Reg.FROSTBITE.get()).getAmplifier());
            if (s <= 0.01F) return;
            double t = ticks + e.getPartialTick();
            float amp = s * s * 1.6F;
            e.setRoll(e.getRoll() + amp * (float) (Math.sin(t * 2.9) * 0.6 + Math.sin(t * 5.3) * 0.4));
            e.setYaw(e.getYaw() + amp * 0.35F * (float) Math.sin(t * 3.7 + 1));
            e.setPitch(e.getPitch() + amp * 0.3F * (float) Math.sin(t * 4.1 + 2));
        }

        /** Руки дрожат. */
        @SubscribeEvent
        public static void hand(RenderHandEvent e) {
            if (e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND || shiver <= 0.05F) return;
            double t = ticks + e.getPartialTick();
            float a = shiver * shiver * 0.018F;
            e.getPoseStack().translate(a * Math.sin(t * 6.1), a * Math.sin(t * 7.3 + 1), 0);
        }
    }
}
