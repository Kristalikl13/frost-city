package com.frostcity.city;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

/** Карта города (как стол распорядителя, но в руке). */
public class MapItem extends Item {
    public MapItem(Properties p) { super(p); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand h) {
        if (l.isClientSide) DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.frostcity.client.ClientState.openMap());
        return InteractionResultHolder.sidedSuccess(p.getItemInHand(h), l.isClientSide);
    }
}
