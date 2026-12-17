package com.frostcity.tech;

import com.frostcity.Reg;
import com.frostcity.wild.Sled;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** Паромобиль: котёл на колёсах. Уголь (ПКМ) — едет быстро по любой земле и дымит; без угля — еле толкается. */
public class SteamCar extends Sled {
    static final EntityDataAccessor<Integer> FUEL = SynchedEntityData.defineId(SteamCar.class, EntityDataSerializers.INT);

    public SteamCar(EntityType<? extends Boat> t, Level l) { super(t, l); }

    @Override protected void defineSynchedData() { super.defineSynchedData(); entityData.define(FUEL, 0); }

    public int fuel() { return entityData.get(FUEL); }

    @Override
    public float getGroundFriction() {
        return fuel() > 0 ? 0.955F : 0.3F;
    }

    @Override
    public InteractionResult interact(Player p, InteractionHand h) {
        ItemStack s = p.getItemInHand(h);
        if (s.is(Items.COAL) || s.is(Items.CHARCOAL) || s.is(Items.COAL_BLOCK)) {
            if (!level().isClientSide) {
                int add = s.is(Items.COAL_BLOCK) ? 20 * 60 * 9 : 20 * 60;
                entityData.set(FUEL, Math.min(20 * 60 * 30, fuel() + add));
                if (!p.isCreative()) s.shrink(1);
                level().playSound(null, blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.NEUTRAL, 0.8F, 0.8F);
                p.displayClientMessage(Component.literal("В топке паромобиля угля на " + fuel() / 1200 + " мин.").withStyle(ChatFormatting.GOLD), true);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.interact(p, h);
    }

    @Override
    public void tick() {
        super.tick();
        boolean moving = getDeltaMovement().horizontalDistanceSqr() > 0.001;
        if (!level().isClientSide && fuel() > 0 && !getPassengers().isEmpty()) entityData.set(FUEL, fuel() - (moving ? 2 : 1));
        if (level().isClientSide && fuel() > 0) {
            var back = net.minecraft.world.phys.Vec3.directionFromRotation(0, getYRot()).scale(-0.9);
            if (random.nextFloat() < (moving ? 0.8F : 0.3F)) level().addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, getX() + back.x, getY() + 2.1, getZ() + back.z, 0, 0.05, 0);
            if (moving && tickCount % 9 == 0) level().playLocalSound(getX(), getY(), getZ(), SoundEvents.PISTON_EXTEND, SoundSource.NEUTRAL, 0.25F, 0.6F, false);
        }
    }

    @Override public Item getDropItem() { return Reg.STEAM_CAR_ITEM.get(); }

    @Override protected int getMaxPassengers() { return 2; }

    @Override protected void addAdditionalSaveData(CompoundTag t) { super.addAdditionalSaveData(t); t.putInt("fuel", fuel()); }

    @Override protected void readAdditionalSaveData(CompoundTag t) { super.readAdditionalSaveData(t); entityData.set(FUEL, t.getInt("fuel")); }

    /** Предмет: поставить паромобиль перед собой. */
    public static class CarItem extends Item {
        public CarItem() { super(new Properties().stacksTo(1)); }

        @Override
        public net.minecraft.world.InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand h) {
            ItemStack s = p.getItemInHand(h);
            var eye = p.getEyePosition();
            var hit = l.clip(new net.minecraft.world.level.ClipContext(eye, eye.add(p.getViewVector(1).scale(5)), net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, p));
            if (hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return net.minecraft.world.InteractionResultHolder.pass(s);
            if (!l.isClientSide) {
                SteamCar car = Reg.STEAM_CAR.get().create(l);
                if (car == null) return net.minecraft.world.InteractionResultHolder.fail(s);
                car.moveTo(hit.getLocation().x, hit.getLocation().y, hit.getLocation().z, p.getYRot(), 0);
                if (!l.noCollision(car, car.getBoundingBox())) return net.minecraft.world.InteractionResultHolder.fail(s);
                l.addFreshEntity(car);
                if (!p.getAbilities().instabuild) s.shrink(1);
            }
            return net.minecraft.world.InteractionResultHolder.sidedSuccess(s, l.isClientSide);
        }
    }
}
