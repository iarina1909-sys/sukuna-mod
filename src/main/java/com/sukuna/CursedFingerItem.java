package com.sukuna;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

public class CursedFingerItem extends Item {
    private final int number;

    public CursedFingerItem(int number) {
        super(new Item.Properties().stacksTo(1).fireResistant());
        this.number = number;
    }

    @Override public UseAnim getUseAnimation(ItemStack s) { return UseAnim.EAT; }
    @Override public int getUseDuration(ItemStack s) { return 32; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            if (!SukunaData.isActive(sp)) {
                sp.displayClientMessage(Component.literal("Тільки Сукуна може це зʼїсти"), true);
                return InteractionResultHolder.fail(stack);
            }
            int eaten = SukunaData.fingers(sp);
            if (number != eaten + 1) {
                sp.displayClientMessage(Component.literal("Наступний палець: cursed finger-" + (eaten + 1)), true);
                return InteractionResultHolder.fail(stack);
            }
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof ServerPlayer sp && SukunaData.isActive(sp) && number == SukunaData.fingers(sp) + 1) {
            SukunaData.tag(sp).putInt("fingers", number);
            level.playSound(null, sp.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.4F, 1.6F);
            sp.sendSystemMessage(Component.literal("§4Cursed finger: " + number + "/20"));
            ServerEvents.refreshStats(sp);
            sp.heal(2.0F);
            stack.shrink(1);
        }
        return stack;
    }
}
