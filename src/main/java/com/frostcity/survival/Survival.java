package com.frostcity.survival;

import com.frostcity.Reg;
import com.frostcity.city.City;
import com.frostcity.city.Hex;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

/**
 * Выживание на морозе, раз в секунду: промокшая одежда, снежная слепота, простуда, грелка, глубокий снег,
 * снегоступы и лыжи.
 */
public final class Survival {
    private Survival() {}

    static final UUID SNOW_SLOW = UUID.fromString("3e1d7b2a-4c5f-4a8e-9b1d-2c3e4f5a6b01"), SKI = UUID.fromString("3e1d7b2a-4c5f-4a8e-9b1d-2c3e4f5a6b02");

    public static boolean wearing(ServerPlayer p, EquipmentSlot s, net.minecraft.world.item.Item it) { return p.getItemBySlot(s).is(it); }

    /** Тепло от снаряжения и состояний (в Body.feel). */
    public static float warmth(ServerPlayer p) {
        float t = 0;
        City c = City.get(p.server);
        if (com.frostcity.city.Economy.job(c, p.getUUID()) == com.frostcity.city.Economy.Job.SCOUT && c.tiles.get(Hex.at(p.getBlockX() - c.center.getX(), p.getBlockZ() - c.center.getZ())) == null) t += 4;
        var flat = c.eco.flatAt(p.blockPosition());
        if (flat != null && (flat.owner.equals(p.getUUID()) || flat.guests.contains(p.getUUID()))) t += 8;
        if (p.hasEffect(Reg.WARM.get())) t += 15;
        if (p.hasEffect(Reg.WET.get())) t -= 14;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.getItem() instanceof Gear.Handwarmer && Gear.Handwarmer.fuel(s) > 0) { t += 8; break; }
        }
        return t;
    }

    /** Жаровня рядом (как огонь) или палатка вокруг. */
    public static int shelter(ServerPlayer p) {
        BlockPos o = p.blockPosition();
        if (p.level().getBlockState(o).getBlock() instanceof Camp.Tent) return 2;
        for (BlockPos q : BlockPos.betweenClosed(o.offset(-3, -1, -3), o.offset(3, 1, 3))) {
            BlockState s = p.level().getBlockState(q);
            if (s.getBlock() instanceof Camp.Brazier && s.getValue(Camp.Brazier.LIT)) return 1;
        }
        return 0;
    }

    public static void tick(ServerPlayer p, City c, float body, float feel) {
        if (p.isCreative() || p.isSpectator()) { mods(p, false, 0); return; }
        var data = p.getPersistentData();
        // промок: вода, рыхлый снег; у огня сохнет
        if (p.isInWaterOrBubble() || p.isInPowderSnow) {
            if (!p.hasEffect(Reg.WET.get())) p.displayClientMessage(Component.literal("Одежда промокла — на морозе это опасно. Высушись у огня.").withStyle(ChatFormatting.AQUA), true);
            p.addEffect(new MobEffectInstance(Reg.WET.get(), 20 * 150, 0, false, true, true));
        } else if (feel >= 15 && p.hasEffect(Reg.WET.get())) {
            var w = p.getEffect(Reg.WET.get());
            p.removeEffect(Reg.WET.get());
            if (w.getDuration() > 300) p.addEffect(new MobEffectInstance(Reg.WET.get(), w.getDuration() - 300, 0, false, true, true));
        }
        // грелка тлеет
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.getItem() instanceof Gear.Handwarmer) {
                int f = Gear.Handwarmer.fuel(s);
                if (f > 0) { s.getOrCreateTag().putInt("fuel", f - 1); if (f == 1) p.displayClientMessage(Component.literal("Грелка остыла.").withStyle(ChatFormatting.GRAY), true); break; }
            }
        }
        // снежная слепота: ясный день, снег вокруг, за городом, без очков
        boolean sky = p.level().canSeeSky(p.blockPosition().above());
        long tod = p.level().getDayTime() % 24000;
        int ox = p.getBlockX() - c.center.getX(), oz = p.getBlockZ() - c.center.getZ();
        City.Tile tile = c.tiles.get(Hex.at(ox, oz));
        boolean wild = tile == null || tile.state == City.TState.ICE;
        BlockState under = p.level().getBlockState(p.blockPosition().below()), at = p.level().getBlockState(p.blockPosition());
        boolean snowy = at.is(Blocks.SNOW) || under.is(Blocks.SNOW_BLOCK) || under.is(Blocks.POWDER_SNOW) || under.is(BlockTags.ICE) || under.is(Blocks.SNOW);
        int glare = data.getInt("fc_glare");
        boolean goggles = wearing(p, EquipmentSlot.HEAD, Reg.USHANKA_GOGGLES.get()) || com.frostcity.city.Economy.job(c, p.getUUID()) == com.frostcity.city.Economy.Job.SCOUT;
        if (sky && tod < 12000 && c.story.stormLevel == 0 && wild && snowy && !goggles) glare++;
        else glare = Math.max(0, glare - 3);
        if (glare >= 180) {
            p.addEffect(new MobEffectInstance(Reg.GLARE.get(), 20 * 60, 0, false, true, true));
            p.displayClientMessage(Component.literal("Глаза режет от сверкающего снега! Нужны снежные очки или тень.").withStyle(ChatFormatting.WHITE), true);
            glare = 120;
        }
        data.putInt("fc_glare", glare);
        // простуда: долго мёрзнешь — заболеешь
        int chill = data.getInt("fc_chill");
        chill = body < 15 ? chill + 1 : Math.max(0, chill - 1);
        if (chill >= 90) {
            chill = 0;
            if (!p.hasEffect(Reg.COLD.get()) && p.getRandom().nextFloat() < 0.3F) {
                p.addEffect(new MobEffectInstance(Reg.COLD.get(), 20 * 60 * 20, 0, false, true, true));
                p.displayClientMessage(Component.literal("Озноб и кашель — ты простыл. Поможет порошок от лихорадки или тепло и время.").withStyle(ChatFormatting.YELLOW), true);
            }
        }
        data.putInt("fc_chill", chill);
        // глубокий снег вязнет; снегоступы — нет; лыжи — быстро по снегу
        int layers = at.getBlock() instanceof SnowLayerBlock ? at.getValue(SnowLayerBlock.LAYERS) : 0;
        boolean shoes = wearing(p, EquipmentSlot.FEET, Reg.SNOWSHOES.get()), skis = wearing(p, EquipmentSlot.FEET, Reg.SKIS.get());
        mods(p, layers >= 4 && !shoes && !skis, skis ? (snowy || layers > 0 ? 1 : -1) : 0);
    }

    static void mods(ServerPlayer p, boolean slow, int ski) {
        AttributeInstance sp = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (sp == null) return;
        if (sp.getModifier(SNOW_SLOW) != null) sp.removeModifier(SNOW_SLOW);
        if (sp.getModifier(SKI) != null) sp.removeModifier(SKI);
        if (slow) sp.addTransientModifier(new AttributeModifier(SNOW_SLOW, "frostcity deep snow", -0.22, AttributeModifier.Operation.MULTIPLY_TOTAL));
        if (ski != 0) sp.addTransientModifier(new AttributeModifier(SKI, "frostcity skis", ski > 0 ? 0.38 : -0.25, AttributeModifier.Operation.MULTIPLY_TOTAL));
    }
}
