package com.frostcity.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Находка на месте Пустоши — цель задания разведчиков. Сломать нельзя; сделанное остаётся видно (котёл горит, вентиль открыт). */
public class RelicBlock extends HorizontalDirectionalBlock {
    public enum Kind implements StringRepresentable {
        JOURNAL("journal", "бортовой журнал"),
        CACHE("cache", "вмёрзший ящик"),
        VALVE("valve", "вентиль"),
        ENGINE("engine", "паровой котёл"),
        BEACON("beacon", "сигнальная жаровня"),
        BELL("bell", "колокол"),
        SAMPLE("sample", "стойка с пробами");

        public final String id, ru;

        Kind(String id, String ru) { this.id = id; this.ru = ru; }

        @Override public String getSerializedName() { return id; }
    }

    public static final EnumProperty<Kind> KIND = EnumProperty.create("kind", Kind.class);
    public static final BooleanProperty DONE = BooleanProperty.create("done");
    public static final IntegerProperty N = IntegerProperty.create("n", 0, 2);

    public RelicBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(KIND, Kind.JOURNAL).setValue(DONE, false).setValue(N, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, KIND, DONE, N); }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }

    static final VoxelShape CRATE = Block.box(1, 0, 1, 15, 12, 15), CRATE_BOOK = Shapes.or(CRATE, Block.box(4, 12, 3, 12, 14, 13)),
            ICE = Block.box(0.5, 0, 0.5, 15.5, 15, 15.5), PIPE = Block.box(5, 0, 5, 11, 16, 11), BOILER = Block.box(2, 0, 2, 14, 16, 14),
            BRAZIER = Block.box(2, 0, 2, 14, 10, 14), FRAME = Block.box(1, 0, 6, 15, 16, 10), RACK = Block.box(2, 0, 5, 14, 13, 11);

    @Override
    public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        boolean x = s.getValue(FACING).getAxis() == Direction.Axis.X;
        return switch (s.getValue(KIND)) {
            case JOURNAL -> s.getValue(DONE) ? CRATE : CRATE_BOOK;
            case CACHE -> ICE;
            case VALVE -> PIPE;
            case ENGINE -> BOILER;
            case BEACON -> BRAZIER;
            case BELL -> x ? Block.box(6, 0, 1, 10, 16, 15) : FRAME;
            case SAMPLE -> x ? Block.box(5, 0, 2, 11, 13, 14) : RACK;
        };
    }

    @Override
    public InteractionResult use(BlockState s, Level l, BlockPos p, Player pl, InteractionHand h, BlockHitResult hit) {
        if (l.isClientSide) return InteractionResult.SUCCESS;
        if (h != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        com.frostcity.city.Scouts.use((ServerLevel) l, p, s, (ServerPlayer) pl);
        return InteractionResult.CONSUME;
    }
}
