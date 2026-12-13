package com.sukuna;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.Level;

/** 4 hearts melee (1 base + 4 netherite + 3), RMB: lightning on the targeted mob. Unbreakable. */
public class KamutokeItem extends SwordItem {
    public KamutokeItem() { super(Tiers.NETHERITE, 3, -2.2F, new Item.Properties().fireResistant()); }

    @Override public boolean isDamageable(ItemStack stack) { return false; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            // true form: all 20 fingers and fewer than 5 hearts
            if (SukunaData.isActive(sp) && !SukunaData.trueForm(sp) && SukunaData.fingers(sp) >= 20 && sp.getHealth() < 10.0F) {
                ServerEvents.reincarnate(sp);
                return InteractionResultHolder.success(stack);
            }
            if (!player.getCooldowns().isOnCooldown(this)) {
                LivingEntity target = Abilities.lookTarget(sp, 24);
                if (target != null) {
                    LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
                    if (bolt != null) {
                        bolt.moveTo(target.position());
                        bolt.setVisualOnly(true);
                        Abilities.hit(sp, target, 8.0F);
                        level.addFreshEntity(bolt);
                        player.getCooldowns().addCooldown(this, 25 * 20);
                        player.swing(hand, true);
                    }
                }
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
