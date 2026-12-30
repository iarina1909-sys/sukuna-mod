package com.reaper;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** The Soul Crafting Table: a crafting table with a 20 x 20 grid. */
public class SoulCraftingTableBlock extends Block {
    public SoulCraftingTableBlock(Properties props) { super(props); }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        MenuProvider provider = new SimpleMenuProvider((id, inv, pl) -> new SoulCraftMenu(id, inv, ContainerLevelAccess.create(level, pos)),
                Component.literal("Soul Crafting Table (20 x 20)"));
        player.openMenu(provider);
        return InteractionResult.CONSUME;
    }
}
