package com.reaper;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** JEI support: shows the big 20x20 recipes of the Soul Crafting Table (for example the Soul of the Reaper). */
@JeiPlugin
public class ReaperJei implements IModPlugin {
    static final RecipeType<BigShapedRecipe> TYPE = RecipeType.create("reaper", "soul_crafting", BigShapedRecipe.class);

    @Override
    public ResourceLocation getPluginUid() { return new ResourceLocation("reaper", "jei"); }

    @Override
    public void registerCategories(IRecipeCategoryRegistration reg) {
        reg.addRecipeCategories(new Category(reg.getJeiHelpers().getGuiHelper()));
    }

    @Override
    public void registerRecipes(IRecipeRegistration reg) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        reg.addRecipes(TYPE, new ArrayList<>(level.getRecipeManager().getAllRecipesFor(ReaperItems.BIG_TYPE.get())));
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration reg) {
        reg.addRecipeCatalyst(new ItemStack(ReaperItems.TABLE_ITEM.get()), TYPE);
        reg.addRecipeCatalyst(new ItemStack(ReaperItems.TABLE_ITEM.get()), RecipeTypes.CRAFTING);
    }

    static final class Category implements IRecipeCategory<BigShapedRecipe> {
        private static final int CELL = 9, GRID = 19 * CELL, PANEL = GRID + 8;
        private final IDrawable background, icon, slot;

        Category(IGuiHelper helper) {
            background = helper.createBlankDrawable(PANEL + 4 * 18 + 4, GRID);
            icon = helper.createDrawableItemStack(new ItemStack(ReaperItems.TABLE_ITEM.get()));
            slot = helper.getSlotDrawable();
        }

        @Override public RecipeType<BigShapedRecipe> getRecipeType() { return TYPE; }
        @Override public Component getTitle() { return Component.literal("Soul Crafting Table"); }
        @Override public IDrawable getBackground() { return background; }
        @Override public IDrawable getIcon() { return icon; }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, BigShapedRecipe r, IFocusGroup focuses) {
            Map<String, List<ItemStack>> unique = new LinkedHashMap<>();
            Map<String, Integer> counts = new LinkedHashMap<>();
            for (Ingredient ing : r.ingredients) {
                if (ing.isEmpty()) continue;
                ItemStack[] items = ing.getItems();
                if (items.length == 0) continue;
                String key = items[0].getDescriptionId() + String.valueOf(items[0].getTag());
                unique.putIfAbsent(key, List.of(items));
                counts.merge(key, 1, Integer::sum);
            }
            int i = 0;
            for (var en : unique.entrySet()) { // one slot per different ingredient, with how many are needed
                List<ItemStack> stacks = new ArrayList<>();
                for (ItemStack s : en.getValue()) { ItemStack c = s.copy(); c.setCount(counts.get(en.getKey())); stacks.add(c); }
                builder.addSlot(RecipeIngredientRole.INPUT, PANEL + (i % 4) * 18, 40 + (i / 4) * 18).setBackground(slot, -1, -1).addItemStacks(stacks);
                i++;
            }
            builder.addSlot(RecipeIngredientRole.OUTPUT, PANEL + 18, 8).setBackground(slot, -1, -1)
                    .addItemStack(r.getResultItem(Minecraft.getInstance().level.registryAccess()));
        }

        private ItemStack cell(BigShapedRecipe r, int x, int y) {
            if (x < 0 || y < 0 || x >= r.width || y >= r.height) return ItemStack.EMPTY;
            ItemStack[] items = r.ingredients.get(x + y * r.width).getItems();
            return items.length == 0 ? ItemStack.EMPTY : items[0];
        }

        @Override
        public void draw(BigShapedRecipe r, IRecipeSlotsView view, GuiGraphics g, double mx, double my) {
            g.fill(0, 0, GRID, GRID, 0xFF1A1A1A);
            for (int y = 0; y < r.height; y++)
                for (int x = 0; x < r.width; x++) {
                    g.fill(x * CELL, y * CELL, x * CELL + CELL - 1, y * CELL + CELL - 1, 0xFF3A3A3A);
                    ItemStack s = cell(r, x, y);
                    if (s.isEmpty()) continue;
                    g.pose().pushPose();
                    g.pose().translate(x * CELL, y * CELL, 0);
                    g.pose().scale(0.5F, 0.5F, 1F);
                    g.renderItem(s, 0, 0);
                    g.pose().popPose();
                }
            g.drawString(Minecraft.getInstance().font, "Shape (hover for names)", PANEL, 28, 0x808080, false);
        }

        @Override
        public List<Component> getTooltipStrings(BigShapedRecipe r, IRecipeSlotsView view, double mx, double my) {
            if (mx < 0 || my < 0 || mx >= GRID || my >= GRID) return List.of();
            ItemStack s = cell(r, (int) (mx / CELL), (int) (my / CELL));
            return s.isEmpty() ? List.of() : List.of(s.getHoverName());
        }
    }
}
