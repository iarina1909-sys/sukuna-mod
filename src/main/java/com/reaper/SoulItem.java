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

/** A soul dropped by mobs. A Reaper can absorb it for 5 souls. */
public class SoulItem extends Item {
    static final int VALUE = 5;

    public SoulItem(Properties props) { super(props); }

    @Override public boolean isFoil(ItemStack stack) { return true; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp && ReaperEvents.ACTIVE.contains(sp.getUUID())) {
            if (ReaperEvents.souls(sp) >= ReaperEvents.MAX_SOULS) {
                ReaperEvents.say(sp, "The soul bar is full");
                return InteractionResultHolder.fail(stack);
            }
            ReaperEvents.setSouls(sp, ReaperEvents.souls(sp) + VALUE);
            ReaperEvents.say(sp, "+" + VALUE + " souls");
            ReaperEvents.sync(sp);
            if (!sp.getAbilities().instabuild) stack.shrink(1);
            return InteractionResultHolder.success(stack);
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Reaper: right click to absorb (+" + VALUE + " souls)"));
    }
}
