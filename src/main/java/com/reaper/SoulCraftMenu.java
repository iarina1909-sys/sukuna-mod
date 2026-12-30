package com.reaper;

import net.minecraft.core.NonNullList;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.ForgeEventFactory;

import java.util.Optional;

/** A crafting menu with a 20 x 20 grid. All normal crafting recipes work in it too (placed anywhere in the grid). */
public class SoulCraftMenu extends AbstractContainerMenu {
    public static final int N = 20;
    static final int GRID_X = 8, GRID_Y = 18, RIGHT_X = 8 + N * 18 + 14;
    static final int INV_START = 1 + N * N, HOTBAR_START = INV_START + 27, END = HOTBAR_START + 9;

    final TransientCraftingContainer grid;
    final ResultContainer result = new ResultContainer();
    final ContainerLevelAccess access;
    private final Player player;
    Recipe<CraftingContainer> current;
    boolean busy;

    public SoulCraftMenu(int id, Inventory inv, ContainerLevelAccess access) {
        super(ReaperItems.CRAFT_MENU.get(), id);
        this.access = access;
        this.player = inv.player;
        this.grid = new TransientCraftingContainer(this, N, N);
        addSlot(new BigResultSlot(this, result, 0, RIGHT_X + 73, 40));
        for (int r = 0; r < N; r++)
            for (int c = 0; c < N; c++)
                addSlot(new Slot(grid, c + r * N, GRID_X + c * 18, GRID_Y + r * 18));
        int hotbarY = GRID_Y + (N - 1) * 18, invY = hotbarY - 58;
        for (int r = 0; r < 3; r++)
            for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c + r * 9 + 9, RIGHT_X + c * 18, invY + r * 18));
        for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, RIGHT_X + c * 18, hotbarY));
    }

    @Override
    public void slotsChanged(Container c) {
        if (!busy) access.execute((level, pos) -> update(level));
    }

    void update(Level level) {
        if (level.isClientSide || !(player instanceof ServerPlayer sp)) return;
        RecipeManager rm = level.getRecipeManager();
        Recipe<CraftingContainer> found = null;
        Optional<BigShapedRecipe> big = rm.getRecipeFor(ReaperItems.BIG_TYPE.get(), grid, level);
        if (big.isPresent()) found = big.get();
        else {
            Optional<CraftingRecipe> vanilla = rm.getRecipeFor(RecipeType.CRAFTING, grid, level);
            if (vanilla.isPresent()) found = vanilla.get();
        }
        ItemStack out = found == null ? ItemStack.EMPTY : found.assemble(grid, level.registryAccess());
        current = found;
        result.setItem(0, out);
        setRemoteSlot(0, out);
        sp.connection.send(new ClientboundContainerSetSlotPacket(containerId, incrementStateId(), 0, out));
    }

    @Override
    public void removed(Player p) {
        super.removed(p);
        access.execute((level, pos) -> clearContainer(p, grid));
    }

    @Override
    public boolean stillValid(Player p) {
        return stillValid(access, p, ReaperItems.TABLE.get());
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.container != result && super.canTakeItemForPickAll(stack, slot);
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        Slot slot = slots.get(index);
        if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;
        ItemStack st = slot.getItem(), copy = st.copy();
        if (index == 0) {
            if (!moveItemStackTo(st, INV_START, END, true)) return ItemStack.EMPTY;
            slot.onQuickCraft(st, copy);
        } else if (index >= INV_START) {
            if (!moveItemStackTo(st, 1, INV_START, false)) {
                if (index < HOTBAR_START) { if (!moveItemStackTo(st, HOTBAR_START, END, false)) return ItemStack.EMPTY; }
                else if (!moveItemStackTo(st, INV_START, HOTBAR_START, false)) return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(st, INV_START, END, false)) return ItemStack.EMPTY;
        if (st.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        if (st.getCount() == copy.getCount()) return ItemStack.EMPTY;
        slot.onTake(p, st);
        if (index == 0) p.drop(st, false);
        return copy;
    }

    /** Taking the result uses up one of every ingredient (and returns containers such as buckets). */
    static final class BigResultSlot extends Slot {
        private final SoulCraftMenu menu;

        BigResultSlot(SoulCraftMenu menu, Container result, int index, int x, int y) {
            super(result, index, x, y);
            this.menu = menu;
        }

        @Override public boolean mayPlace(ItemStack stack) { return false; }

        @Override
        public void onTake(Player p, ItemStack taken) {
            taken.onCraftedBy(p.level(), p, taken.getCount());
            ForgeEventFactory.firePlayerCraftingEvent(p, taken, menu.grid);
            TransientCraftingContainer g = menu.grid;
            NonNullList<ItemStack> rem = menu.current != null ? menu.current.getRemainingItems(g)
                    : NonNullList.withSize(g.getContainerSize(), ItemStack.EMPTY);
            menu.busy = true;
            try {
                for (int i = 0; i < g.getContainerSize(); i++) {
                    ItemStack in = g.getItem(i), left = rem.get(i);
                    if (!in.isEmpty()) { g.removeItem(i, 1); in = g.getItem(i); }
                    if (left.isEmpty()) continue;
                    if (in.isEmpty()) g.setItem(i, left);
                    else if (ItemStack.isSameItemSameTags(in, left)) { left.grow(in.getCount()); g.setItem(i, left); }
                    else if (!p.getInventory().add(left)) p.drop(left, false);
                }
            } finally {
                menu.busy = false;
            }
            menu.access.execute((level, pos) -> menu.update(level));
        }
    }
}
