package com.frostcity.wild;

import com.frostcity.city.City;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Блоки Пустоши: вмёрзший ящик, метеостанция, опора канатной дороги. */
public final class WildBlocks {
    private WildBlocks() {}

    /** Вмёрзший ящик: торчит из-под снега, ПКМ — вскрыть (добыча в инвентарь, ящик рассыпается). */
    public static class FrozenCrate extends Block {
        public FrozenCrate(Properties p) { super(p); }

        @Override public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Block.box(1, 0, 2, 15, 9, 14); }

        @Override
        @SuppressWarnings("deprecation")
        public InteractionResult use(BlockState st, Level l, BlockPos pos, Player pl, InteractionHand hand, BlockHitResult hit) {
            if (l.isClientSide) return InteractionResult.SUCCESS;
            ServerPlayer p = (ServerPlayer) pl;
            var loot = com.frostcity.city.Wilds.findLoot(l.random);
            StringBuilder s = new StringBuilder("В ящике: ");
            for (ItemStack it : loot) {
                s.append(it.getHoverName().getString()).append(" ×").append(it.getCount()).append("; ");
                if (!p.getInventory().add(it.copy())) p.drop(it.copy(), false);
            }
            l.playSound(null, pos, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.8F, 0.7F);
            l.playSound(null, pos, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 0.8F, 0.8F);
            ((ServerLevel) l).sendParticles(ParticleTypes.SNOWFLAKE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 40, 0.4, 0.3, 0.4, 0.05);
            l.removeBlock(pos, false);
            City c = City.get(p.server);
            c.stat(p.getUUID(), City.ST_SCOUT, 1);
            p.displayClientMessage(Component.literal(s.toString()).withStyle(ChatFormatting.AQUA), true);
            return InteractionResult.CONSUME;
        }

        @Override
        public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) {
            if (r.nextFloat() < 0.25F) l.addParticle(ParticleTypes.END_ROD, p.getX() + r.nextDouble(), p.getY() + 0.8 + r.nextDouble() * 0.6, p.getZ() + r.nextDouble(), 0, 0.01, 0);
        }
    }

    /** Метеостанция: флюгер, анемометр и барометр. В городе — прогноз бурь на панели. */
    public static class Station extends Block {
        public Station(Properties p) { super(p); }

        @Override public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Shapes.or(Block.box(3, 0, 3, 13, 9, 13), Block.box(7, 9, 7, 9, 16, 9)); }

        @Override
        public void setPlacedBy(Level l, BlockPos p, BlockState s, LivingEntity by, ItemStack it) {
            if (l instanceof ServerLevel sl) {
                City c = City.get(sl.getServer());
                c.stations.add(p.asLong());
                c.setDirty();
                c.broadcast("В городе заработала метеостанция: на панели появился прогноз бурь.", ChatFormatting.AQUA);
            }
        }

        @Override
        @SuppressWarnings("deprecation")
        public void onRemove(BlockState s, Level l, BlockPos p, BlockState n, boolean moved) {
            if (!s.is(n.getBlock()) && l instanceof ServerLevel sl) { City c = City.get(sl.getServer()); c.stations.remove(p.asLong()); c.setDirty(); }
            super.onRemove(s, l, p, n, moved);
        }

        @Override
        @SuppressWarnings("deprecation")
        public InteractionResult use(BlockState st, Level l, BlockPos pos, Player pl, InteractionHand hand, BlockHitResult hit) {
            if (l.isClientSide) return InteractionResult.SUCCESS;
            City c = City.get(((ServerPlayer) pl).server);
            c.stations.add(pos.asLong());
            pl.displayClientMessage(Component.literal(forecast(c)).withStyle(ChatFormatting.AQUA), true);
            return InteractionResult.CONSUME;
        }

        @Override
        public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) {
            if (r.nextFloat() < 0.05F) l.addParticle(ParticleTypes.WHITE_ASH, p.getX() + 0.5, p.getY() + 1.1, p.getZ() + 0.5, 0.05, 0.02, 0);
        }
    }

    /** Прогноз по барометру. */
    public static String forecast(City c) {
        var s = c.story;
        if (s.stormLevel > 0) return "Барометр: буря стихнет примерно через " + Math.max(1, Math.round(s.stormLeft * 7)) + " дн.";
        double days = s.nextRandomStorm * 7;
        return days < 1.5 ? "Барометр падает! Буря меньше чем через сутки." : "Барометр: буря примерно через " + Math.round(days) + " дн.";
    }

    /** Опора канатной дороги: стальной трос от опоры к опоре; ПКМ пустой рукой — ехать по тросу. */
    public static class Pylon extends Block {
        public Pylon(Properties p) { super(p); }

        @Override public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Shapes.or(Block.box(5, 0, 5, 11, 16, 11), Block.box(2, 13, 2, 14, 16, 14)); }

        @Override
        @SuppressWarnings("deprecation")
        public InteractionResult use(BlockState st, Level l, BlockPos pos, Player pl, InteractionHand hand, BlockHitResult hit) {
            if (l.isClientSide) return InteractionResult.SUCCESS;
            ServerPlayer p = (ServerPlayer) pl;
            ItemStack s = p.getItemInHand(hand);
            if (s.getItem() instanceof Zip.CableItem) return InteractionResult.PASS;
            Zip.ride(p, pos);
            return InteractionResult.CONSUME;
        }

        @Override
        @SuppressWarnings("deprecation")
        public void onRemove(BlockState s, Level l, BlockPos p, BlockState n, boolean moved) {
            if (!s.is(n.getBlock()) && l instanceof ServerLevel sl) Zip.unlinkAll(sl, p);
            super.onRemove(s, l, p, n, moved);
        }
    }
}
