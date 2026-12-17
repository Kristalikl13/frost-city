package com.frostcity.block;

import com.frostcity.city.City;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Блоки машинного зала генератора. Все неразрушимы в мире города (ставит структура), но есть в творческом меню. */
public final class GenBlocks {
    private GenBlocks() {}

    static abstract class Facing extends HorizontalDirectionalBlock {
        Facing(Properties p) { super(p); registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)); }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }

        @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }

        static VoxelShape rot(Direction d, double x0, double y0, double z0, double x1, double y1, double z1) {
            return switch (d) {
                case SOUTH -> Block.box(16 - x1, y0, 16 - z1, 16 - x0, y1, 16 - z0);
                case EAST -> Block.box(16 - z1, y0, x0, 16 - z0, y1, x1);
                case WEST -> Block.box(z0, y0, 16 - x1, z1, y1, 16 - x0);
                default -> Block.box(x0, y0, z0, x1, y1, z1);
            };
        }
    }

    /** Пульт генератора: латунные манометры и рычаги. ПКМ — панель генератора. */
    public static class Control extends Facing {
        public Control(Properties p) { super(p); }

        @Override
        public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
            Direction d = s.getValue(FACING);
            return Shapes.or(rot(d, 1, 0, 2, 15, 10, 14), rot(d, 1, 10, 9, 15, 16, 14));
        }

        @Override
        @SuppressWarnings("deprecation")
        public InteractionResult use(BlockState st, Level l, BlockPos pos, Player pl, InteractionHand hand, BlockHitResult hit) {
            if (l.isClientSide) return InteractionResult.SUCCESS;
            com.frostcity.net.Net.genOpen((ServerPlayer) pl);
            l.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.6F, 0.8F);
            return InteractionResult.CONSUME;
        }

        @Override
        public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) {
            if (r.nextFloat() < 0.3F) l.addParticle(ParticleTypes.WHITE_ASH, p.getX() + 0.5, p.getY() + 1.05, p.getZ() + 0.5, 0, 0.02, 0);
        }
    }

    /** Вентиль на паропроводе. Сорван при аварии — свистит паром; железный слиток в руке и ПКМ — починить. */
    public static class Valve extends Facing {
        public static final BooleanProperty BROKEN = BooleanProperty.create("broken");

        public Valve(Properties p) { super(p); registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(BROKEN, false)); }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, BROKEN); }

        @Override
        public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
            return Shapes.or(Block.box(5, 0, 5, 11, 16, 11), rot(s.getValue(FACING), 1, 3, 0, 15, 13, 5));
        }

        @Override
        @SuppressWarnings("deprecation")
        public InteractionResult use(BlockState st, Level l, BlockPos pos, Player pl, InteractionHand hand, BlockHitResult hit) {
            if (l.isClientSide) return InteractionResult.SUCCESS;
            ServerPlayer p = (ServerPlayer) pl;
            City c = City.get(p.server);
            if (!st.getValue(BROKEN)) {
                l.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.6F, 1.4F);
                p.displayClientMessage(net.minecraft.network.chat.Component.literal("Вентиль закручен, давление в норме.").withStyle(ChatFormatting.GRAY), true);
                return InteractionResult.CONSUME;
            }
            ItemStack s = p.getItemInHand(hand);
            boolean eng = com.frostcity.city.Economy.job(c, p.getUUID()) == com.frostcity.city.Economy.Job.ENGINEER;
            if (!s.is(Items.IRON_INGOT) && !p.isCreative() && !eng) {
                p.displayClientMessage(net.minecraft.network.chat.Component.literal("Нужен железный слиток, чтобы заменить сорванный шток.").withStyle(ChatFormatting.RED), true);
                l.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.8F, 0.6F);
                return InteractionResult.CONSUME;
            }
            if (c.gen.fix((ServerLevel) l, c, p, pos)) {
                if (!p.isCreative() && !eng) s.shrink(1);
                l.setBlock(pos, st.setValue(BROKEN, false), 3);
                l.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.7F, 1.3F);
                ((ServerLevel) l).sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 20, 0.3, 0.3, 0.3, 0.05);
            } else l.setBlock(pos, st.setValue(BROKEN, false), 3);
            return InteractionResult.CONSUME;
        }

        @Override
        public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) {
            if (!s.getValue(BROKEN)) return;
            Direction d = s.getValue(FACING);
            for (int i = 0; i < 4; i++)
                l.addParticle(ParticleTypes.CLOUD, p.getX() + 0.5 + d.getStepX() * 0.4, p.getY() + 0.5, p.getZ() + 0.5 + d.getStepZ() * 0.4,
                        d.getStepX() * 0.25 + (r.nextDouble() - 0.5) * 0.08, 0.04 + r.nextDouble() * 0.05, d.getStepZ() * 0.25 + (r.nextDouble() - 0.5) * 0.08);
            if (r.nextFloat() < 0.25F) l.playLocalSound(p, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 0.5F + r.nextFloat() * 0.3F, false);
        }
    }

    /** Топочный люк: уголь в руке и ПКМ — подбросить в топку (Shift — всю стопку). */
    public static class Stoker extends Facing {
        public Stoker(Properties p) { super(p); }

        @Override
        public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Block.box(0, 0, 0, 16, 16, 16); }

        static double value(ItemStack s) {
            if (s.is(Items.COAL)) return 4;
            if (s.is(Items.CHARCOAL)) return 3;
            if (s.is(Items.COAL_BLOCK)) return 36;
            return 0;
        }

        @Override
        @SuppressWarnings("deprecation")
        public InteractionResult use(BlockState st, Level l, BlockPos pos, Player pl, InteractionHand hand, BlockHitResult hit) {
            if (l.isClientSide) return InteractionResult.SUCCESS;
            ServerPlayer p = (ServerPlayer) pl;
            ItemStack s = p.getItemInHand(hand);
            double v = value(s);
            if (v <= 0) {
                p.displayClientMessage(net.minecraft.network.chat.Component.literal("Топка ждёт уголь: ПКМ — один кусок, Shift+ПКМ — всю стопку.").withStyle(ChatFormatting.GOLD), true);
                return InteractionResult.CONSUME;
            }
            int n = p.isShiftKeyDown() ? s.getCount() : 1;
            City c = City.get(p.server);
            if (com.frostcity.city.Economy.job(c, p.getUUID()) == com.frostcity.city.Economy.Job.STOKER) v *= 1.25;
            c.gen.stoke(c, p, v * n);
            s.shrink(n);
            Direction d = st.getValue(FACING);
            l.playSound(null, pos, SoundEvents.BLAZE_SHOOT, SoundSource.BLOCKS, 0.5F, 0.6F);
            l.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.6F, 0.7F);
            ((ServerLevel) l).sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5 + d.getStepX() * 0.55, pos.getY() + 0.5, pos.getZ() + 0.5 + d.getStepZ() * 0.55, 12 + n, 0.2, 0.2, 0.2, 0.03);
            p.displayClientMessage(net.minecraft.network.chat.Component.literal("В топку +" + Math.round(v * n) + " топлива. Всего от тебя: " + Math.round(c.gen.stoked.getOrDefault(p.getUUID(), 0.0))).withStyle(ChatFormatting.GOLD), true);
            return InteractionResult.CONSUME;
        }

        @Override
        public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) {
            Direction d = s.getValue(FACING);
            double x = p.getX() + 0.5 + d.getStepX() * 0.52, z = p.getZ() + 0.5 + d.getStepZ() * 0.52;
            if (r.nextFloat() < 0.5F) l.addParticle(ParticleTypes.SMALL_FLAME, x + (r.nextDouble() - 0.5) * 0.5 * Math.abs(d.getStepZ()), p.getY() + 0.25 + r.nextDouble() * 0.3, z + (r.nextDouble() - 0.5) * 0.5 * Math.abs(d.getStepX()), 0, 0.01, 0);
            if (r.nextFloat() < 0.08F) l.playLocalSound(p, SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.BLOCKS, 0.8F, 0.8F, false);
        }
    }

    /** Паровой гудок: латунная труба-свисток. ПКМ — дать гудок (раз в минуту на весь город). */
    public static class Whistle extends Block {
        public Whistle(Properties p) { super(p); }

        @Override
        public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Block.box(4, 0, 4, 12, 16, 12); }

        @Override
        @SuppressWarnings("deprecation")
        public InteractionResult use(BlockState st, Level l, BlockPos pos, Player pl, InteractionHand hand, BlockHitResult hit) {
            if (l.isClientSide) return InteractionResult.SUCCESS;
            ServerPlayer p = (ServerPlayer) pl;
            City c = City.get(p.server);
            String err = c.gen.hornBy((ServerLevel) l, c, p);
            if (err != null) p.displayClientMessage(net.minecraft.network.chat.Component.literal(err).withStyle(ChatFormatting.GRAY), true);
            else ((ServerLevel) l).sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 25, 0.15, 0.4, 0.15, 0.06);
            return InteractionResult.CONSUME;
        }
    }

    /** Угольный транспортёр: лента с углём ползёт к топке (анимированная текстура). */
    public static class Conveyor extends Facing {
        public Conveyor(Properties p) { super(p); }

        @Override
        public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Block.box(0, 0, 0, 16, 6, 16); }
    }
}
