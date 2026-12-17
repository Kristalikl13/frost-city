package com.frostcity.survival;

import com.frostcity.Reg;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** Снаряжение выживания: горячая еда, грелка, аптечка, ледоруб. */
public final class Gear {
    private Gear() {}

    static void tip(List<Component> t, String s) { t.add(Component.literal(s).withStyle(ChatFormatting.GRAY)); }

    /** Горячий чай и похлёбка: греют изнутри — тело теплее и «Согрет» на несколько минут. */
    public static class HotFood extends Item {
        final float bodyUp;
        final int warmSec;
        final boolean drink;
        final String what;

        public HotFood(int food, float sat, float bodyUp, int warmSec, boolean drink, String what) {
            super(new Properties().stacksTo(drink ? 8 : 16).food(new FoodProperties.Builder().nutrition(food).saturationMod(sat).alwaysEat().build()));
            this.bodyUp = bodyUp; this.warmSec = warmSec; this.drink = drink; this.what = what;
        }

        @Override public UseAnim getUseAnimation(ItemStack s) { return drink ? UseAnim.DRINK : UseAnim.EAT; }

        @Override
        public ItemStack finishUsingItem(ItemStack s, Level l, LivingEntity e) {
            ItemStack r = super.finishUsingItem(s, l, e);
            if (e instanceof ServerPlayer p) {
                com.frostcity.city.Body.warm(p, bodyUp);
                p.addEffect(new MobEffectInstance(Reg.WARM.get(), warmSec * 20, 0, false, true, true));
                if (drink) { ItemStack b = new ItemStack(Items.GLASS_BOTTLE); if (!p.getInventory().add(b)) p.drop(b, false); }
                else { ItemStack b = new ItemStack(Items.BOWL); if (!p.getInventory().add(b)) p.drop(b, false); }
            }
            return r;
        }

        @Override
        public void appendHoverText(ItemStack s, Level l, List<Component> t, TooltipFlag f) {
            tip(t, what);
            t.add(Component.literal("Тело +" + (int) bodyUp + ", «Согрет» " + warmSec / 60 + " мин").withStyle(ChatFormatting.GOLD));
        }
    }

    /** Карманная грелка: тлеющий уголь в жестяной коробке. ПКМ — подложить уголь (+5 мин). Греет, пока лежит в инвентаре. */
    public static class Handwarmer extends Item {
        public Handwarmer() { super(new Properties().stacksTo(1)); }

        public static int fuel(ItemStack s) { return s.hasTag() ? s.getTag().getInt("fuel") : 0; }

        @Override
        public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand h) {
            ItemStack s = p.getItemInHand(h);
            if (l.isClientSide) return InteractionResultHolder.success(s);
            int f = fuel(s);
            if (f >= 900) { p.displayClientMessage(Component.literal("Грелка полна — хватит на 15 минут.").withStyle(ChatFormatting.GOLD), true); return InteractionResultHolder.fail(s); }
            int slot = -1;
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                ItemStack c = p.getInventory().getItem(i);
                if (c.is(Items.COAL) || c.is(Items.CHARCOAL)) { slot = i; break; }
            }
            if (slot < 0 && !p.isCreative()) { p.displayClientMessage(Component.literal("Нужен уголь в инвентаре.").withStyle(ChatFormatting.RED), true); return InteractionResultHolder.fail(s); }
            if (slot >= 0 && !p.isCreative()) p.getInventory().getItem(slot).shrink(1);
            s.getOrCreateTag().putInt("fuel", Math.min(900, f + 300));
            l.playSound(null, p.blockPosition(), SoundEvents.FLINTANDSTEEL_USE, SoundSource.PLAYERS, 0.7F, 1.2F);
            p.displayClientMessage(Component.literal("Грелка тлеет: " + Math.min(900, f + 300) / 60 + " мин тепла.").withStyle(ChatFormatting.GOLD), true);
            return InteractionResultHolder.consume(s);
        }

        @Override public boolean isFoil(ItemStack s) { return fuel(s) > 0; }

        @Override public boolean isBarVisible(ItemStack s) { return fuel(s) > 0; }

        @Override public int getBarWidth(ItemStack s) { return Math.round(13F * fuel(s) / 900F); }

        @Override public int getBarColor(ItemStack s) { return 0xFF8A2A; }

        @Override
        public void appendHoverText(ItemStack s, Level l, List<Component> t, TooltipFlag f) {
            tip(t, "Жестяная коробка с тлеющим углём. Греет, пока лежит в инвентаре (+8 °C).");
            int fu = fuel(s);
            t.add(Component.literal(fu > 0 ? "Тлеет ещё " + (fu / 60) + " мин " + (fu % 60) + " с" : "Остыла — ПКМ с углём в инвентаре").withStyle(fu > 0 ? ChatFormatting.GOLD : ChatFormatting.DARK_GRAY));
        }
    }

    /** Аптечка: бинт, мазь от обморожения, порошок от лихорадки. */
    public static class Medicine extends Item {
        final int kind;
        public static final int BANDAGE = 0, OINTMENT = 1, FEVER = 2;

        public Medicine(int kind) { super(new Properties().stacksTo(16)); this.kind = kind; }

        @Override
        public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand h) {
            ItemStack s = p.getItemInHand(h);
            if (l.isClientSide) return InteractionResultHolder.success(s);
            String msg;
            switch (kind) {
                case BANDAGE -> {
                    p.heal(com.frostcity.city.Economy.job(com.frostcity.city.City.get(((ServerPlayer) p).server), p.getUUID()) == com.frostcity.city.Economy.Job.MEDIC ? 10 : 5);
                    var fb = p.getEffect(Reg.FROSTBITE.get());
                    if (fb != null && fb.getAmplifier() == 0) p.removeEffect(Reg.FROSTBITE.get());
                    msg = "Перевязал раны: +2.5 ♥" + (fb != null && fb.getAmplifier() == 0 ? ", онемение прошло" : "");
                    l.playSound(null, p.blockPosition(), SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 1F, 1.2F);
                }
                case OINTMENT -> {
                    p.removeEffect(Reg.FROSTBITE.get());
                    p.removeEffect(Reg.FROST_FINGERS.get());
                    msg = "Мазь втёрта: обморожение и онемение пальцев прошли.";
                    l.playSound(null, p.blockPosition(), SoundEvents.HONEY_DRINK, SoundSource.PLAYERS, 1F, 1.1F);
                }
                default -> {
                    p.removeEffect(Reg.COLD.get());
                    msg = "Горький порошок... Лихорадка отступает.";
                    l.playSound(null, p.blockPosition(), SoundEvents.GENERIC_DRINK, SoundSource.PLAYERS, 1F, 0.9F);
                }
            }
            p.displayClientMessage(Component.literal(msg).withStyle(ChatFormatting.GREEN), true);
            p.getCooldowns().addCooldown(this, 40);
            if (!p.isCreative()) s.shrink(1);
            return InteractionResultHolder.consume(s);
        }

        @Override
        public void appendHoverText(ItemStack s, Level l, List<Component> t, TooltipFlag f) {
            tip(t, switch (kind) {
                case BANDAGE -> "Лечит раны, снимает онемение (I стадия обморожения).";
                case OINTMENT -> "Гусиный жир с травами: снимает обморожение любой стадии и онемение пальцев.";
                default -> "Порошок ивовой коры: снимает простуду.";
            });
        }
    }

    /** Ледоруб: быстро рубит лёд, на ледяной стене держит — можно лезть вверх (прыжок у стены). */
    public static class IceAxe extends PickaxeItem {
        public IceAxe() { super(Tiers.IRON, 1, -2.8F, new Properties()); }

        @Override
        public float getDestroySpeed(ItemStack s, BlockState b) {
            if (b.is(BlockTags.ICE) || b.is(net.minecraft.world.level.block.Blocks.SNOW_BLOCK) || b.is(net.minecraft.world.level.block.Blocks.POWDER_SNOW)) return 16F;
            return super.getDestroySpeed(s, b);
        }

        @Override
        public void appendHoverText(ItemStack s, Level l, List<Component> t, TooltipFlag f) {
            tip(t, "Рубит лёд вчетверо быстрее. С ним в руке можно карабкаться по ледяной стене (прыжок).");
        }
    }
}
