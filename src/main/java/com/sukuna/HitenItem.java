package com.sukuna;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 6 hearts melee (1 base + 4 netherite + 7), RMB: 7 block flame pillar for 8 hearts. Durability 2000. */
public class HitenItem extends SwordItem {
    public HitenItem() { super(Tiers.NETHERITE, 7, -2.8F, new Item.Properties().fireResistant()); }

    @Override public int getMaxDamage(ItemStack stack) { return 2000; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp && !player.getCooldowns().isOnCooldown(this)) {
            ServerLevel sl = sp.serverLevel();
            Vec3 eye = sp.getEyePosition(), look = sp.getLookAngle();
            for (double d = 1; d <= 7; d += 0.5) {
                Vec3 p = eye.add(look.scale(d));
                sl.sendParticles(ParticleTypes.FLAME, p.x, p.y - 0.3, p.z, 20, 0.3, 0.3, 0.3, 0.02);
                sl.sendParticles(ParticleTypes.LAVA, p.x, p.y - 0.3, p.z, 2, 0.2, 0.2, 0.2, 0);
            }
            for (LivingEntity t : Abilities.inFront(sp, 7, 2, 2)) {
                Abilities.hit(sp, t, 16.0F);
                t.setSecondsOnFire(5);
            }
            level.playSound(null, sp.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.2F, 0.7F);
            stack.hurtAndBreak(1, sp, p -> p.broadcastBreakEvent(hand));
            player.getCooldowns().addCooldown(this, 20 * 20);
            player.swing(hand, true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
