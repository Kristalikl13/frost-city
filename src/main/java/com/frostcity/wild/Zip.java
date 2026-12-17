package com.frostcity.wild;

import com.frostcity.Reg;
import com.frostcity.city.City;
import com.frostcity.net.Net;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.util.List;

/** Канатная дорога: трос между опорами (до 160 блоков) и подвесная люлька, что везёт игрока. */
public final class Zip {
    private Zip() {}

    public static final int MAX = 160;

    static Vec3 top(BlockPos p) { return new Vec3(p.getX() + 0.5, p.getY() + 0.9, p.getZ() + 0.5); }

    /** Стальной трос: ПКМ по первой опоре, потом по второй. */
    public static class CableItem extends Item {
        public CableItem() { super(new Properties().stacksTo(16)); }

        @Override
        public InteractionResult useOn(UseOnContext ctx) {
            Level l = ctx.getLevel();
            BlockPos p = ctx.getClickedPos();
            if (!l.getBlockState(p).is(Reg.PYLON.get())) return InteractionResult.PASS;
            if (l.isClientSide) return InteractionResult.SUCCESS;
            ServerPlayer pl = (ServerPlayer) ctx.getPlayer();
            if (pl == null) return InteractionResult.PASS;
            ItemStack s = ctx.getItemInHand();
            CompoundTag t = s.getOrCreateTag();
            if (!t.contains("from")) {
                t.putLong("from", p.asLong());
                pl.displayClientMessage(Component.literal("Конец троса закреплён. Теперь ПКМ по второй опоре (до " + MAX + " блоков).").withStyle(ChatFormatting.GOLD), true);
                return InteractionResult.CONSUME;
            }
            BlockPos a = BlockPos.of(t.getLong("from"));
            t.remove("from");
            if (a.equals(p)) return InteractionResult.CONSUME;
            if (!l.getBlockState(a).is(Reg.PYLON.get())) { pl.displayClientMessage(Component.literal("Первая опора пропала.").withStyle(ChatFormatting.RED), true); return InteractionResult.CONSUME; }
            double d = Math.sqrt(a.distSqr(p));
            if (d > MAX) { pl.displayClientMessage(Component.literal("Слишком далеко: " + Math.round(d) + " блоков (можно до " + MAX + ").").withStyle(ChatFormatting.RED), true); return InteractionResult.CONSUME; }
            City c = City.get(pl.server);
            for (long[] r : c.ropes) if ((r[0] == a.asLong() && r[1] == p.asLong()) || (r[1] == a.asLong() && r[0] == p.asLong())) return InteractionResult.CONSUME;
            c.ropes.add(new long[]{a.asLong(), p.asLong()});
            c.setDirty();
            if (!pl.isCreative()) s.shrink(1);
            l.playSound(null, p, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 1F, 0.8F);
            pl.displayClientMessage(Component.literal("Трос натянут: " + Math.round(d) + " блоков. ПКМ по опоре пустой рукой — ехать.").withStyle(ChatFormatting.GREEN), true);
            sync(pl.server);
            return InteractionResult.CONSUME;
        }

        @Override
        public void appendHoverText(ItemStack s, Level l, List<Component> t, TooltipFlag f) {
            t.add(Component.literal("Натянуть трос между двумя опорами канатной дороги (до " + MAX + " блоков).").withStyle(ChatFormatting.GRAY));
        }
    }

    public static void unlinkAll(ServerLevel l, BlockPos p) {
        City c = City.get(l.getServer());
        if (c.ropes.removeIf(r -> r[0] == p.asLong() || r[1] == p.asLong())) { c.setDirty(); sync(l.getServer()); }
    }

    public static void sync(net.minecraft.server.MinecraftServer s) {
        City c = City.get(s);
        Net.CH.send(PacketDistributor.ALL.noArg(), new Net.Ropes(c.ropes));
    }

    public static void ride(ServerPlayer p, BlockPos from) {
        City c = City.get(p.server);
        BlockPos to = null;
        double best = -1;
        Vec3 look = p.getLookAngle();
        for (long[] r : c.ropes) {
            BlockPos o = r[0] == from.asLong() ? BlockPos.of(r[1]) : r[1] == from.asLong() ? BlockPos.of(r[0]) : null;
            if (o == null) continue;
            double dot = top(o).subtract(top(from)).normalize().dot(look);
            if (dot > best) { best = dot; to = o; }
        }
        if (to == null) { p.displayClientMessage(Component.literal("К этой опоре не натянут трос. Нужен «Стальной трос».").withStyle(ChatFormatting.GRAY), true); return; }
        Car car = Reg.ZIPCAR.get().create(p.level());
        if (car == null) return;
        Vec3 a = top(from), b = top(to);
        car.setPos(a.x, a.y - 1.6, a.z);
        car.a = a; car.b = b;
        p.level().addFreshEntity(car);
        p.startRiding(car, true);
        c.stat(p.getUUID(), City.ST_ZIP, 1);
        p.level().playSound(null, from, SoundEvents.CHAIN_HIT, SoundSource.BLOCKS, 1F, 0.6F);
    }

    /** Люлька: висит на тросе, катится от опоры к опоре, игрок едет под ней. */
    public static class Car extends Entity {
        static final EntityDataAccessor<Float> T = SynchedEntityData.defineId(Car.class, EntityDataSerializers.FLOAT);
        public Vec3 a, b;
        double t;

        public Car(EntityType<?> type, Level l) { super(type, l); noPhysics = true; }

        @Override protected void defineSynchedData() { entityData.define(T, 0F); }

        @Override protected void readAdditionalSaveData(CompoundTag t) {}

        @Override protected void addAdditionalSaveData(CompoundTag t) {}

        @Override public boolean shouldBeSaved() { return false; }

        @Override
        public void tick() {
            super.tick();
            if (level().isClientSide) return;
            if (a == null || b == null || getPassengers().isEmpty()) { discard(); return; }
            double len = a.distanceTo(b);
            double sag = Math.min(6, len * 0.04);
            // быстрее под уклон, медленнее в гору
            double slope = (b.y - a.y) / Math.max(1, len);
            double v = Math.max(0.35, Math.min(1.1, 0.7 - slope * 1.5));
            t = Math.min(1, t + v / Math.max(1, len));
            Vec3 p = a.lerp(b, t).subtract(0, sag * 4 * t * (1 - t) + 1.6, 0);
            setPos(p.x, p.y, p.z);
            entityData.set(T, (float) t);
            if (tickCount % 6 == 0) level().playSound(null, blockPosition(), SoundEvents.CHAIN_STEP, SoundSource.BLOCKS, 0.5F, 1.4F);
            if (t >= 1) {
                for (Entity e : getPassengers()) { e.stopRiding(); e.teleportTo(b.x, b.y + 0.2, b.z); }
                discard();
            }
        }

        @Override public double getPassengersRidingOffset() { return -0.2; }

        @Override public boolean isPickable() { return false; }
    }
}
