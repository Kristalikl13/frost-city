package com.frostcity.arch;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Архитектура Города Стужи: круглые трубы и дымоходы, паропроводы, фонари, тёплые окна, решётки с паром, сосульки, шестерни. */
public final class Arch {
    private Arch() {}

    /** Круглый дымоход (малый — печной, большой — заводская труба в 3 блока шириной). Наверху — оголовок и дым. */
    public static class Chimney extends Block {
        public static final BooleanProperty TOP = BooleanProperty.create("top");
        final boolean big;
        static final VoxelShape SMALL = Block.box(3, 0, 3, 13, 16, 13),
                // большая труба — почти три блока в ширину: твёрдая по всему кругу (восьмигранник из двух брусков)
                BIG = Shapes.or(Block.box(-10, 0, -3, 26, 16, 19), Block.box(-3, 0, -10, 19, 16, 26), Block.box(-7, 0, -7, 23, 16, 23));

        public Chimney(Properties p, boolean big) {
            super(p);
            this.big = big;
            registerDefaultState(stateDefinition.any().setValue(TOP, true));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(TOP); }

        @Override public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return big ? BIG : SMALL; }

        boolean same(BlockState s) { return s.getBlock() == this; }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(TOP, !same(c.getLevel().getBlockState(c.getClickedPos().above()))); }

        @Override
        public BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor l, BlockPos p, BlockPos np) {
            return d == Direction.UP ? s.setValue(TOP, !same(n)) : s;
        }

        @Override
        public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) {
            if (!s.getValue(TOP) || !l.getBlockState(p.above()).isAir()) return;
            int n = big ? 3 : 1;
            for (int i = 0; i < n; i++) {
                if (r.nextFloat() > (big ? 0.9F : 0.55F)) continue;
                double spread = big ? 0.9 : 0.15;
                l.addAlwaysVisibleParticle(big ? ParticleTypes.CAMPFIRE_SIGNAL_SMOKE : ParticleTypes.CAMPFIRE_COSY_SMOKE, true,
                        p.getX() + 0.5 + (r.nextDouble() - 0.5) * spread, p.getY() + (big ? 1.4 : 1.1), p.getZ() + 0.5 + (r.nextDouble() - 0.5) * spread,
                        0, 0.05 + r.nextDouble() * 0.03, 0);
            }
            if (big && r.nextFloat() < 0.15F) l.addParticle(ParticleTypes.LAVA, p.getX() + 0.5, p.getY() + 1.2, p.getZ() + 0.5, 0, 0, 0);
        }
    }

    /** Паропровод: соединяется с соседними трубами и стенами, на стыках — латунные фланцы. */
    public static class Pipe extends net.minecraft.world.level.block.PipeBlock {
        public Pipe(Properties p) {
            super(0.1875F, p);
            BlockState s = stateDefinition.any();
            for (var pr : PROPERTY_BY_DIRECTION.values()) s = s.setValue(pr, false);
            registerDefaultState(s);
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(NORTH, EAST, SOUTH, WEST, UP, DOWN); }

        boolean joins(LevelReader l, BlockPos p, Direction d) {
            BlockState n = l.getBlockState(p.relative(d));
            return n.getBlock() instanceof Pipe || n.getBlock() instanceof Chimney || n.getBlock() instanceof Boiler || n.getBlock() instanceof com.frostcity.block.GenBlocks.Valve || n.getBlock() instanceof com.frostcity.block.GenBlocks.Whistle || n.isFaceSturdy(l, p.relative(d), d.getOpposite());
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext c) {
            BlockState s = defaultBlockState();
            for (Direction d : Direction.values()) s = s.setValue(PROPERTY_BY_DIRECTION.get(d), joins(c.getLevel(), c.getClickedPos(), d));
            return s;
        }

        @Override
        public BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor l, BlockPos p, BlockPos np) {
            return s.setValue(PROPERTY_BY_DIRECTION.get(d), joins(l, p, d));
        }

        /** Теплотрасса живая: когда тепла хватает — из стыков сочится пар; когда нет — труба покрывается инеем. */
        @Override
        public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) {
            float k = HeatState.broken ? 0.3F : HeatState.ratio;
            double x = p.getX() + 0.5 + (r.nextDouble() - 0.5) * 0.3, y = p.getY() + 0.62, z = p.getZ() + 0.5 + (r.nextDouble() - 0.5) * 0.3;
            if (k >= 0.7F) {
                if (r.nextFloat() < 0.06F * k) l.addParticle(ParticleTypes.CLOUD, x, y, z, (r.nextDouble() - 0.5) * 0.02, 0.03 + r.nextDouble() * 0.02, (r.nextDouble() - 0.5) * 0.02);
            } else if (r.nextFloat() < (0.7F - k) * 0.25F) l.addParticle(ParticleTypes.SNOWFLAKE, x, y - 0.1, z, 0, -0.01, 0);
        }
    }

    /** Котёл-цистерна: круглый клёпаный бак на опорах. */
    public static class Boiler extends HorizontalDirectionalBlock {
        public Boiler(Properties p) { super(p); registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)); }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }

        @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }
    }

    /** Простое фигурное: форма + поворот по сторонам света. */
    public static class Shaped extends HorizontalDirectionalBlock {
        final VoxelShape ns, ew;

        public Shaped(Properties p, VoxelShape northSouth, VoxelShape eastWest) {
            super(p);
            ns = northSouth;
            ew = eastWest;
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }

        @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }

        @Override
        public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
            return s.getValue(FACING).getAxis() == Direction.Axis.X ? ew : ns;
        }
    }

    /** Тёплое окно: рама с переплётом, жёлтый свет изнутри, иней по углам. */
    public static class Window extends Shaped {
        /** Горит ли свет за окном: город гасит окна при нехватке тепла и в ветхих районах. */
        public static final BooleanProperty LIT = BooleanProperty.create("lit");

        public Window(Properties p) {
            super(p, Block.box(0, 0, 6.5, 16, 16, 9.5), Block.box(6.5, 0, 0, 9.5, 16, 16));
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, true));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, LIT); }
    }

    /** Газовый фонарь на столбе. */
    public static class Lamp extends Block {
        static final VoxelShape S = Shapes.or(Block.box(4, 0, 4, 12, 10, 12), Block.box(3, 10, 3, 13, 13, 13));

        public Lamp(Properties p) { super(p); }

        @Override public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return S; }

        @Override
        public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) {
            if (r.nextFloat() < 0.08F) l.addParticle(ParticleTypes.SMOKE, p.getX() + 0.5, p.getY() + 0.95, p.getZ() + 0.5, 0, 0.01, 0);
        }
    }

    /** Столб фонаря: внизу — расширенное основание. */
    public static class Post extends Block {
        public static final BooleanProperty BASE = BooleanProperty.create("base");
        static final VoxelShape S = Block.box(6, 0, 6, 10, 16, 10), B = Shapes.or(S, Block.box(4, 0, 4, 12, 4, 12));

        public Post(Properties p) { super(p); registerDefaultState(stateDefinition.any().setValue(BASE, true)); }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(BASE); }

        @Override public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return s.getValue(BASE) ? B : S; }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(BASE, !(c.getLevel().getBlockState(c.getClickedPos().below()).getBlock() instanceof Post)); }

        @Override
        public BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor l, BlockPos p, BlockPos np) {
            return d == Direction.DOWN ? s.setValue(BASE, !(n.getBlock() instanceof Post)) : s;
        }
    }

    /** Решётка тепловода в мостовой: снизу светится, идёт пар. */
    public static class Vent extends Block {
        static final VoxelShape S = Block.box(0, 0, 0, 16, 2, 16);

        public Vent(Properties p) { super(p); }

        @Override public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return S; }

        /** Решётка теплотрассы: при достатке тепла парит, при нехватке — пар редеет и оседает иней. */
        @Override
        public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) {
            float k = HeatState.broken ? 0.3F : HeatState.ratio;
            if (r.nextFloat() < 0.45F * Math.min(1F, k))
                l.addParticle(ParticleTypes.CLOUD, p.getX() + 0.2 + r.nextDouble() * 0.6, p.getY() + 0.2, p.getZ() + 0.2 + r.nextDouble() * 0.6, 0, 0.03 + r.nextDouble() * 0.03, 0);
            if (k < 0.85F && r.nextFloat() < (0.85F - k) * 0.6F)
                l.addParticle(ParticleTypes.SNOWFLAKE, p.getX() + r.nextDouble(), p.getY() + 0.6, p.getZ() + r.nextDouble(), 0, -0.02, 0);
        }
    }

    /** Сосульки под карнизом. */
    public static class Icicles extends Block {
        static final VoxelShape S = Block.box(1, 4, 1, 15, 16, 15);

        public Icicles(Properties p) { super(p); }

        @Override public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return S; }

        @Override public VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Shapes.empty(); }

        @Override
        public boolean canSurvive(BlockState s, LevelReader l, BlockPos p) { return l.getBlockState(p.above()).isFaceSturdy(l, p.above(), Direction.DOWN) || l.getBlockState(p.above()).getBlock() instanceof net.minecraft.world.level.block.StairBlock; }

        @Override
        public BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor l, BlockPos p, BlockPos np) {
            return d == Direction.UP && !canSurvive(s, l, p) ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : s;
        }
    }

    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
}
