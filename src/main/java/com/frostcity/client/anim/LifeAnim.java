package com.frostcity.client.anim;

import com.frostcity.FrostCity;
import com.frostcity.client.ClientState;
import com.frostcity.client.WeatherFx;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.CrossbowItem;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Живое движение игрока поверх ванильного: колени и локти сгибаются (bendy-lib), при беге — наклон и работа руками,
 * прыжок с поджатыми ногами, приседание при приземлении, замах всем корпусом, дыхание стоя, озноб и «обнять себя» на морозе.
 * Слой с самым низким приоритетом: любая эмоция Emotecraft (тот же playerAnimator) его перекрывает,
 * а сгибы конечностей у эмоций работают, потому что bendy-lib обязателен.
 */
public final class LifeAnim implements IAnimation {
    /** Знаки сгиба: колено — назад, локоть — вперёд. */
    static final float KNEE = 1F, ELBOW = -1F, LEAN = 1F;

    final AbstractClientPlayer p;
    float speed, sprint, air, crouch, land, cold, hug, lastVy;
    boolean wasGround = true;
    int age;

    public LifeAnim(AbstractClientPlayer p) { this.p = p; }

    public boolean isActive() {
        return p.isAlive() && !p.isSleeping() && !p.isPassenger() && !p.isFallFlying() && !p.isSwimming() && !p.isAutoSpinAttack() && !p.isSpectator();
    }

    public void tick() {
        age++;
        double dx = p.getX() - p.xo, dz = p.getZ() - p.zo;
        float sp = Mth.clamp((float) Math.sqrt(dx * dx + dz * dz) / 0.25F, 0, 1.3F);
        speed += (sp - speed) * 0.3F;
        sprint += ((p.isSprinting() ? 1 : 0) - sprint) * 0.2F;
        boolean g = p.onGround();
        air += ((g ? 0 : 1) - air) * 0.35F;
        float vy = (float) (p.getY() - p.yo);
        if (g && !wasGround && lastVy < -0.35F) land = Math.min(1F, -lastVy * 1.1F);
        land *= 0.86F;
        wasGround = g;
        lastVy = vy;
        crouch += ((p.isCrouching() ? 1 : 0) - crouch) * 0.3F;
        float c;
        if (p == Minecraft.getInstance().player) c = shiverMine();
        else {
            var h = ClientState.hud;
            c = h != null && h.temp < -12 && p.level().canSeeSky(p.blockPosition().above()) ? Mth.clamp((-12 - h.temp) / 30F, 0, 0.7F) : 0;
        }
        cold += (c - cold) * 0.05F;
        boolean free = p.getMainHandItem().isEmpty() && p.getOffhandItem().isEmpty() && !p.isUsingItem();
        float hugT = cold > 0.35F && speed < 0.12F && air < 0.2F && free ? 1 : 0;
        hug += (hugT - hug) * 0.06F;
    }

    static float shiverMine() {
        var h = ClientState.hud;
        if (h == null) return 0;
        float body = Mth.clamp((50 - h.body) / 50F, 0, 1);
        float air = h.feel < -10 ? Mth.clamp((-10 - h.feel) / 40F, 0, 0.6F) : 0;
        return Math.max(body, air);
    }

    public void setupAnim(float tickDelta) {}

    public Vec3f get3DTransform(String part, TransformType type, float pt, Vec3f v) {
        float phase = p.walkAnimation.position(pt) * 0.6662F;
        float amp = Math.min(1F, p.walkAnimation.speed(pt));
        float t = age + pt;
        float atk = p.getAttackAnim(pt);
        float swing = Mth.sin((float) Math.sqrt(atk) * Mth.PI);
        boolean arms = !p.isUsingItem() && !CrossbowItem.isCharged(p.getMainHandItem());
        boolean rightMain = p.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
        float x = v.getX(), y = v.getY(), z = v.getZ();
        switch (type) {
            case BEND -> {
                float bend = 0;
                switch (part) {
                    case "rightLeg", "leftLeg" -> {
                        float s = part.equals("rightLeg") ? Mth.sin(phase) : -Mth.sin(phase);
                        bend = amp * (0.12F + 0.85F * Math.max(0, s)) * (1 + 0.45F * sprint)
                                + 0.06F + crouch * 0.55F + air * 0.75F + land * 1.1F + hug * 0.12F;
                        bend *= KNEE;
                    }
                    case "rightArm", "leftArm" -> {
                        if (!arms) return v;
                        boolean main = part.equals("rightArm") == rightMain;
                        bend = 0.14F + amp * (0.2F + 1.05F * sprint) + crouch * 0.25F + air * 0.35F + hug * 1.9F
                                + (main ? swing * 0.7F : 0) + 0.04F * Mth.sin(t * 0.07F);
                        bend *= ELBOW;
                    }
                    case "torso" -> bend = 0;
                    default -> { return v; }
                }
                return new Vec3f(x, y + bend, z);
            }
            case ROTATION -> {
                switch (part) {
                    case "body" -> {
                        float lean = 0.16F * sprint * amp + 0.08F * swing + 0.1F * land + 0.1F * hug;
                        float twist = (rightMain ? 1 : -1) * 0.22F * Mth.sin(atk * Mth.PI);
                        return new Vec3f(x + lean * LEAN, y + twist, z + cold * 0.012F * Mth.sin(t * 2.1F));
                    }
                    case "head" -> {
                        float lean = 0.16F * sprint * amp + 0.1F * land;
                        return new Vec3f(x - lean * LEAN * 0.8F + hug * 0.12F + cold * 0.02F * Mth.sin(t * 2.4F), y, z);
                    }
                    case "rightLeg", "leftLeg" -> {
                        float s = part.equals("rightLeg") ? Mth.sin(phase) : -Mth.sin(phase);
                        float lift = amp * 0.3F * Math.max(0, s) * (1 + 0.5F * sprint);
                        float step = (part.equals("rightLeg") == rightMain ? -0.22F : 0.18F) * swing;
                        return new Vec3f(x - lift - air * 0.35F - land * 0.5F + step, y, z);
                    }
                    case "rightArm", "leftArm" -> {
                        if (!arms) return v;
                        float side = part.equals("rightArm") ? 1 : -1;
                        float nx = x * (1 + 0.45F * sprint) - air * 0.35F;
                        float ny = y, nz = z + side * cold * 0.035F * Mth.sin(t * 1.9F + side);
                        // обнять себя: руки скрещены на груди, ладони трут плечи
                        float rub = 0.08F * Mth.sin(t * 0.5F + side);
                        nx = Mth.lerp(hug, nx, -0.95F + rub);
                        ny = Mth.lerp(hug, ny, side * -0.55F);
                        nz = Mth.lerp(hug, nz, side * 0.18F);
                        return new Vec3f(nx, ny, nz);
                    }
                    default -> { return v; }
                }
            }
            case POSITION -> {
                if (part.equals("body")) {
                    float bob = -Math.abs(Mth.sin(phase)) * 0.035F * amp * (1 + sprint) - land * 0.14F - crouch * 0.0F;
                    float breath = 0.006F * Mth.sin(t * 0.08F) * (1 - amp);
                    return new Vec3f(x, y + bob + breath, z);
                }
                return v;
            }
            default -> { return v; }
        }
    }

    @Mod.EventBusSubscriber(modid = FrostCity.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Setup {
        @SubscribeEvent
        public static void setup(FMLClientSetupEvent e) {
            PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(FrostCity.id("life"), 1, LifeAnim::new);
            WeatherFx.class.getName();
        }
    }
}
