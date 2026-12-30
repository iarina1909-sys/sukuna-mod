package com.reaper;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * The 20 x 20 crafting screen in the style of the vanilla crafting table (grey panel, bevelled slots).
 * The whole screen is scaled down automatically so it always fits the window, whatever the GUI scale is.
 */
public class SoulCraftScreen extends AbstractContainerScreen<SoulCraftMenu> {
    private float fit = 1F;

    public SoulCraftScreen(SoulCraftMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = SoulCraftMenu.RIGHT_X + 162 + 8;
        this.imageHeight = SoulCraftMenu.GRID_Y + SoulCraftMenu.N * 18 + 8;
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = SoulCraftMenu.RIGHT_X;
        this.inventoryLabelY = SoulCraftMenu.GRID_Y + (SoulCraftMenu.N - 1) * 18 - 69;
    }

    @Override
    protected void init() {
        fit = Math.min(1F, Math.min((width - 8F) / imageWidth, (height - 8F) / imageHeight));
        super.init();
        // positions live in "virtual" coordinates, the whole screen is drawn scaled by `fit`
        leftPos = (int) ((width / fit - imageWidth) / 2F);
        topPos = (int) ((height / fit - imageHeight) / 2F);
    }

    private boolean scaled;

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        scaled = true;
        g.pose().pushPose();
        g.pose().scale(fit, fit, 1F);
        super.render(g, (int) (mx / fit), (int) (my / fit), partial);
        g.pose().popPose();
        scaled = false;
        super.renderTooltip(g, mx, my); // tooltips are drawn at normal size, in real screen coordinates
    }

    @Override
    protected void renderTooltip(GuiGraphics g, int x, int y) {
        if (!scaled) super.renderTooltip(g, x, y);
    }

    @Override public boolean mouseClicked(double x, double y, int b) { return super.mouseClicked(x / fit, y / fit, b); }
    @Override public boolean mouseReleased(double x, double y, int b) { return super.mouseReleased(x / fit, y / fit, b); }
    @Override public boolean mouseDragged(double x, double y, int b, double dx, double dy) { return super.mouseDragged(x / fit, y / fit, b, dx / fit, dy / fit); }
    @Override public boolean mouseScrolled(double x, double y, double d) { return super.mouseScrolled(x / fit, y / fit, d); }
    @Override public void mouseMoved(double x, double y) { super.mouseMoved(x / fit, y / fit); }

    private static void panel(GuiGraphics g, int x0, int y0, int x1, int y1) {
        g.fill(x0, y0, x1, y1, 0xFF000000);
        g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, 0xFFFFFFFF);
        g.fill(x0 + 3, y0 + 3, x1 - 1, y1 - 1, 0xFF555555);
        g.fill(x0 + 3, y0 + 3, x1 - 3, y1 - 3, 0xFFC6C6C6);
        g.fill(x0, y0, x0 + 1, y0 + 1, 0xFFC6C6C6);
    }

    private static void slot(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, 0xFF373737);
        g.fill(x + 1, y + 1, x + 18, y + 18, 0xFFFFFFFF);
        g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF8B8B8B);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
        panel(g, leftPos, topPos, leftPos + imageWidth, topPos + imageHeight);
        for (Slot s : menu.slots) {
            if (s.index == 0) continue;
            slot(g, leftPos + s.x - 1, topPos + s.y - 1);
        }
        Slot r = menu.slots.get(0);
        // big result slot like the vanilla one
        slot(g, leftPos + r.x - 5, topPos + r.y - 5);
        g.fill(leftPos + r.x - 5, topPos + r.y - 5, leftPos + r.x + 23, topPos + r.y + 23, 0xFF373737);
        g.fill(leftPos + r.x - 4, topPos + r.y - 4, leftPos + r.x + 23, topPos + r.y + 23, 0xFFFFFFFF);
        g.fill(leftPos + r.x - 4, topPos + r.y - 4, leftPos + r.x + 22, topPos + r.y + 22, 0xFF8B8B8B);
        // arrow from the grid to the result
        int ax = leftPos + SoulCraftMenu.RIGHT_X + 20, ay = topPos + r.y + 4;
        g.fill(ax, ay + 3, ax + 24, ay + 9, 0xFF8B8B8B);
        for (int i = 0; i < 6; i++) g.fill(ax + 24 + i, ay - i + 2, ax + 25 + i, ay + 10 + i - 2 + 0, 0xFF8B8B8B);
    }

    @Mod.EventBusSubscriber(modid = "reaper", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void client(FMLClientSetupEvent e) {
            e.enqueueWork(() -> MenuScreens.register(ReaperItems.CRAFT_MENU.get(), SoulCraftScreen::new));
        }
    }
}
