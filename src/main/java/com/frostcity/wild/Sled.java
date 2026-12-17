package com.frostcity.wild;

import com.frostcity.Reg;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Нарты: сани на полозьях. По снегу и льду скользят быстро (как лодка по льду), по камню — еле-еле. */
public class Sled extends Boat {
    public Sled(EntityType<? extends Boat> t, Level l) { super(t, l); }

    static boolean snowy(BlockState s) {
        return s.is(Blocks.SNOW) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.POWDER_SNOW) || s.is(BlockTags.ICE) || s.is(Reg.FROZEN_CRUST.get());
    }

    @Override
    public float getGroundFriction() {
        float f = super.getGroundFriction();
        BlockPos b = BlockPos.containing(getX(), getY() - 0.2, getZ());
        if (snowy(level().getBlockState(b)) || snowy(level().getBlockState(b.below())) || snowy(level().getBlockState(blockPosition())))
            return Math.max(f, 0.94F);
        return Math.min(f, 0.45F);
    }

    @Override public Item getDropItem() { return Reg.SLED_ITEM.get(); }

    @Override protected int getMaxPassengers() { return 2; }

    /** Предмет: поставить нарты на снег перед собой. */
    public static class SledItem extends Item {
        public SledItem() { super(new Properties().stacksTo(1)); }

        @Override
        public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand h) {
            ItemStack s = p.getItemInHand(h);
            Vec3 eye = p.getEyePosition();
            BlockHitResult hit = l.clip(new ClipContext(eye, eye.add(p.getViewVector(1).scale(5)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
            if (hit.getType() != HitResult.Type.BLOCK) return InteractionResultHolder.pass(s);
            if (!l.isClientSide) {
                Sled sled = Reg.SLED.get().create(l);
                if (sled == null) return InteractionResultHolder.fail(s);
                Vec3 at = hit.getLocation();
                sled.moveTo(at.x, at.y, at.z, p.getYRot(), 0);
                if (!l.noCollision(sled, sled.getBoundingBox())) return InteractionResultHolder.fail(s);
                l.addFreshEntity(sled);
                if (!p.getAbilities().instabuild) s.shrink(1);
            }
            return InteractionResultHolder.sidedSuccess(s, l.isClientSide);
        }
    }
}
