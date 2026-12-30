package com.reaper;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** The 20 x 20 crafting screen, drawn without a texture. At GUI scale 3 or more it does not fit: use scale 2 or Auto. */
public class SoulCraftScreen extends AbstractContainerScreen<SoulCraftMenu> {
    public SoulCraftScreen(SoulCraftMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = SoulCraftMenu.RIGHT_X + 162 + 8;
        this.imageHeight = SoulCraftMenu.GRID_Y + SoulCraftMenu.N * 18 + 10;
        this.inventoryLabelX = SoulCraftMenu.RIGHT_X;
        this.inventoryLabelY = SoulCraftMenu.GRID_Y + (SoulCraftMenu.N - 1) * 18 - 69;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        super.render(g, mx, my, partial);
        renderTooltip(g, mx, my);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
        g.fill(leftPos - 2, topPos - 2, leftPos + imageWidth + 2, topPos + imageHeight + 2, 0xFF000000);
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF241838);
        for (Slot s : menu.slots) {
            int x = leftPos + s.x - 1, y = topPos + s.y - 1;
            g.fill(x, y, x + 18, y + 18, 0xFF4A3A6A);
            g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF120C1E);
        }
        Slot result = menu.slots.get(0);
        g.fill(leftPos + result.x - 3, topPos + result.y - 3, leftPos + result.x + 19, topPos + result.y + 19, 0xFF39E6D0);
        g.fill(leftPos + result.x - 2, topPos + result.y - 2, leftPos + result.x + 18, topPos + result.y + 18, 0xFF120C1E);
    }

    @Mod.EventBusSubscriber(modid = "reaper", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void client(FMLClientSetupEvent e) {
            e.enqueueWork(() -> net.minecraft.client.gui.screens.MenuScreens.register(ReaperItems.CRAFT_MENU.get(), SoulCraftScreen::new));
        }
    }
}
