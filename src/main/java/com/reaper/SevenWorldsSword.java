package com.reaper;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Sword of the Seven Worlds: 25 damage, never breaks. Given when the ultimate form starts. */
public class SevenWorldsSword extends SwordItem {
    private static final Tier TIER = new Tier() {
        @Override public int getUses() { return 0; } // 0 = no durability at all
        @Override public float getSpeed() { return 8.0F; }
        @Override public float getAttackDamageBonus() { return 0.0F; }
        @Override public int getLevel() { return 4; }
        @Override public int getEnchantmentValue() { return 30; }
        @Override public Ingredient getRepairIngredient() { return Ingredient.EMPTY; }
    };

    public SevenWorldsSword(Properties props) { super(TIER, 24, -2.2F, props); } // 1 base + 24 = 25 damage

    @Override public boolean isFoil(ItemStack stack) { return true; }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("25 damage, cannot break"));
    }
}
