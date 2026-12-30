package com.reaper;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Right click as a Reaper to enter the ultimate form. */
public class SoulOfTheReaperItem extends Item {
    public SoulOfTheReaperItem(Properties props) { super(props); }

    @Override public boolean isFoil(ItemStack stack) { return true; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            if (!ReaperEvents.ACTIVE.contains(sp.getUUID())) {
                ReaperEvents.say(sp, "Only a Reaper can use this soul");
                return InteractionResultHolder.fail(stack);
            }
            if (!Ultimate.start(sp)) return InteractionResultHolder.fail(stack);
            if (!sp.getAbilities().instabuild) stack.shrink(1);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Reaper: right click to enter the ultimate form"));
    }
}
