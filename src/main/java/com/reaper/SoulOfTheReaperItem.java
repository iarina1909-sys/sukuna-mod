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

/** Right click as a Reaper to awaken. form 1 = Soul of the Reaper (Monarch of Death), form 2 = Heart of the Void Sovereign. */
public class SoulOfTheReaperItem extends Item {
    private final int form;

    public SoulOfTheReaperItem(Properties props, int form) { super(props); this.form = form; }

    @Override public boolean isFoil(ItemStack stack) { return true; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            if (!ReaperEvents.ACTIVE.contains(sp.getUUID())) {
                ReaperEvents.say(sp, "Only a Reaper can use this");
                return InteractionResultHolder.fail(stack);
            }
            if (!Ultimate.start(sp, form)) return InteractionResultHolder.fail(stack);
            if (!sp.getAbilities().instabuild) stack.shrink(1);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal(form == 2 ? "Reaper: right click to become the Void Sovereign (permanent)"
                : "Reaper: right click to awaken as the Monarch of Death (permanent)"));
    }
}
