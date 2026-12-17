package com.frostcity.block;

import com.frostcity.Reg;
import com.frostcity.city.City;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Городские стойки: лавка, банк, мастерская, ключница квартиры. */
public class TradeBlocks extends HorizontalDirectionalBlock {
    public static final int SHOP = 0, BANK = 1, WORKSHOP = 2, FLAT = 3;
    final int kind;

    public TradeBlocks(Properties p, int kind) { super(p); this.kind = kind; registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)); }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }

    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }

    @Override
    public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return kind == FLAT ? switch (s.getValue(FACING)) {
            case SOUTH -> Block.box(3, 3, 0, 13, 13, 2);
            case EAST -> Block.box(0, 3, 3, 2, 13, 13);
            case WEST -> Block.box(14, 3, 3, 16, 13, 13);
            default -> Block.box(3, 3, 14, 13, 13, 16);
        } : Block.box(0, 0, 0, 16, 15, 16);
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState st, Level l, BlockPos pos, Player pl, InteractionHand hand, BlockHitResult hit) {
        if (l.isClientSide) return InteractionResult.SUCCESS;
        ServerPlayer p = (ServerPlayer) pl;
        City c = City.get(p.server);
        switch (kind) {
            case SHOP -> c.eco.shop(c, p, -1);
            case BANK -> c.eco.bankMenu(c, p);
            case FLAT -> c.eco.rent(c, p, pos);
            default -> workshop(c, p, l, pos);
        }
        return InteractionResult.CONSUME;
    }

    /** Мастерская: 4 доски + железо + кожа (или шкура) → ящик товаров для склада. */
    static void workshop(City c, ServerPlayer p, Level l, BlockPos pos) {
        int made = 0, max = p.isShiftKeyDown() ? 16 : 1;
        var inv = p.getInventory();
        while (made < max) {
            int planks = 0, iron = 0, hide = 0;
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack s = inv.getItem(i);
                if (s.is(ItemTags.PLANKS)) planks += s.getCount();
                if (s.is(Items.IRON_INGOT)) iron += s.getCount();
                if (s.is(Items.LEATHER) || s.is(Reg.WOLF_PELT.get()) || s.is(Items.RABBIT_HIDE)) hide += s.getCount();
            }
            if (planks < 4 || iron < 1 || hide < 1) break;
            take(p, s -> s.is(ItemTags.PLANKS), 4);
            take(p, s -> s.is(Items.IRON_INGOT), 1);
            take(p, s -> s.is(Items.LEATHER) || s.is(Reg.WOLF_PELT.get()) || s.is(Items.RABBIT_HIDE), 1);
            ItemStack out = new ItemStack(Reg.GOODS_CRATE.get());
            if (!inv.add(out)) p.drop(out, false);
            made++;
        }
        if (made == 0) p.displayClientMessage(Component.literal("Мастерская: 4 доски + 1 железо + 1 кожа (или шкура) → ящик товаров. Shift — сколько хватит.").withStyle(ChatFormatting.GOLD), true);
        else {
            l.playSound(null, pos, SoundEvents.VILLAGER_WORK_TOOLSMITH, SoundSource.BLOCKS, 1F, 1F);
            p.displayClientMessage(Component.literal("Сделано ящиков товаров: " + made + ". Неси на склад.").withStyle(ChatFormatting.GREEN), true);
        }
    }

    static void take(ServerPlayer p, java.util.function.Predicate<ItemStack> f, int n) {
        for (int i = 0; i < p.getInventory().getContainerSize() && n > 0; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (f.test(s)) { int t = Math.min(n, s.getCount()); s.shrink(t); n -= t; }
        }
    }
}
