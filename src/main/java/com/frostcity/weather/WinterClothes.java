package com.frostcity.weather;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;

import java.util.List;

/** Зимняя одежда горожанина: ушанка, тулуп, ватные штаны, валенки. Тепло складывается. */
public class WinterClothes extends ArmorItem {
    public static final ArmorMaterial WINTER = new ArmorMaterial() {
        @Override public int getDurabilityForType(Type t) { return switch (t) { case HELMET -> 150; case CHESTPLATE -> 220; case LEGGINGS -> 200; default -> 170; }; }
        @Override public int getDefenseForType(Type t) { return t == Type.CHESTPLATE ? 3 : t == Type.LEGGINGS ? 2 : 1; }
        @Override public int getEnchantmentValue() { return 12; }
        @Override public SoundEvent getEquipSound() { return SoundEvents.ARMOR_EQUIP_LEATHER; }
        @Override public Ingredient getRepairIngredient() { return Ingredient.of(ItemTags.WOOL); }
        @Override public String getName() { return "frostcity:winter"; }
        @Override public float getToughness() { return 0; }
        @Override public float getKnockbackResistance() { return 0; }
    };

    public final float warmth;
    private final String what;
    /** Своя текстура на теле (очки, снегоступы, лыжи, кошки); null — общая зимняя. */
    private final String layer;

    public WinterClothes(Type t, float warmth, String what) { this(t, warmth, what, null); }

    public WinterClothes(Type t, float warmth, String what, String layer) {
        super(WINTER, t, new Properties());
        this.warmth = warmth;
        this.what = what;
        this.layer = layer;
    }

    @Override
    public String getArmorTexture(ItemStack s, net.minecraft.world.entity.Entity e, net.minecraft.world.entity.EquipmentSlot slot, String type) {
        if (layer == null || "overlay".equals(type)) return null;
        return "frostcity:textures/models/armor/" + layer + ".png";
    }

    @Override
    public void appendHoverText(ItemStack s, Level l, List<Component> tip, TooltipFlag f) {
        tip.add(Component.literal(what).withStyle(ChatFormatting.GRAY));
        tip.add(Component.literal("Теплее на " + (int) warmth + " °C").withStyle(ChatFormatting.AQUA));
    }
}
