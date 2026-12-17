package com.frostcity.survival;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Походный лагерь: переносная жаровня и палатка. */
public final class Camp {
    private Camp() {}

    /** Жаровня на ножках: уголь (ПКМ) — горит 5 минут, греет вокруг (как костёр). Shift+ПКМ пустой рукой — сложить и забрать. */
    public static class Brazier extends Block {
        public static final BooleanProperty LIT = BlockStateProperties.LIT;
        static final VoxelShape SHAPE = Shapes.or(Block.box(2, 6, 2, 14, 11, 14), Block.box(3, 0, 3, 5, 6, 5), Block.box(11, 0, 3, 13, 6, 5), Block.box(3, 0, 11, 5, 6, 13), Block.box(11, 0, 11, 13, 6, 13));

        public Brazier(Properties p) { super(p); registerDefaultState(stateDefinition.any().setValue(LIT, false)); }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(LIT); }

        @Override public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }

        @Override
        @SuppressWarnings("deprecation")
        public InteractionResult use(BlockState st, Level l, BlockPos pos, Player p, InteractionHand hand, BlockHitResult hit) {
            if (l.isClientSide) return InteractionResult.SUCCESS;
            ItemStack s = p.getItemInHand(hand);
            if (s.isEmpty() && p.isShiftKeyDown()) {
                l.removeBlock(pos, false);
                ItemStack it = new ItemStack(this);
                if (!p.getInventory().add(it)) p.drop(it, false);
                l.playSound(null, pos, SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 0.8F, 1F);
                return InteractionResult.CONSUME;
            }
            if (!(s.is(Items.COAL) || s.is(Items.CHARCOAL) || s.is(Items.COAL_BLOCK))) {
                p.displayClientMessage(Component.literal(st.getValue(LIT) ? "Жаровня горит. Подложи угля, чтобы горела дольше." : "Жаровня холодная: ПКМ с углём — разжечь. Shift+ПКМ — сложить.").withStyle(ChatFormatting.GOLD), true);
                return InteractionResult.CONSUME;
            }
            if (!p.isCreative()) s.shrink(1);
            int ticks = s.is(Items.COAL_BLOCK) ? 20 * 60 * 30 : 20 * 60 * 5;
            l.setBlock(pos, st.setValue(LIT, true), 3);
            l.scheduleTick(pos, this, ticks);
            l.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.8F, 1F);
            return InteractionResult.CONSUME;
        }

        @Override
        @SuppressWarnings("deprecation")
        public void tick(BlockState s, ServerLevel l, BlockPos p, RandomSource r) {
            if (s.getValue(LIT)) { l.setBlock(p, s.setValue(LIT, false), 3); l.playSound(null, p, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6F, 0.8F); }
        }

        @Override
        public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) {
            if (!s.getValue(LIT)) return;
            double x = p.getX() + 0.5, y = p.getY() + 0.75, z = p.getZ() + 0.5;
            if (r.nextFloat() < 0.6F) l.addParticle(ParticleTypes.FLAME, x + (r.nextDouble() - 0.5) * 0.5, y, z + (r.nextDouble() - 0.5) * 0.5, 0, 0.02, 0);
            if (r.nextFloat() < 0.3F) l.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, y + 0.3, z, 0, 0.04, 0);
            if (r.nextFloat() < 0.1F) l.addParticle(ParticleTypes.LAVA, x, y, z, 0, 0, 0);
            if (r.nextFloat() < 0.06F) l.playLocalSound(p, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 0.8F, 1F, false);
        }
    }

    /** Палатка: сквозь неё можно войти; внутри нет ветра (+12 °C). ПКМ — здесь возродиться. */
    public static class Tent extends HorizontalDirectionalBlock {
        public Tent(Properties p) { super(p); registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)); }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }

        @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection()); }

        @Override public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Block.box(0, 0, 0, 16, 14, 16); }

        @Override public VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Shapes.empty(); }

        @Override
        @SuppressWarnings("deprecation")
        public InteractionResult use(BlockState st, Level l, BlockPos pos, Player pl, InteractionHand hand, BlockHitResult hit) {
            if (l.isClientSide) return InteractionResult.SUCCESS;
            ServerPlayer p = (ServerPlayer) pl;
            p.setRespawnPosition(l.dimension(), pos, p.getYRot(), true, false);
            p.displayClientMessage(Component.literal("Палатка разбита: здесь ты очнёшься, если мороз победит.").withStyle(ChatFormatting.GOLD), true);
            l.playSound(null, pos, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 1F, 0.8F);
            return InteractionResult.CONSUME;
        }
    }
}
