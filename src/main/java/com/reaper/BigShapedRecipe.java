package com.reaper;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;

/**
 * A shaped recipe of up to 20 x 20 for the Soul Crafting Table (recipe type "reaper:soul_crafting").
 * JSON: {"type":"reaper:soul_crafting","pattern":["...", "..."],"key":{"X":{"item":"minecraft:stick"}},"result":{"item":"...","count":1}}
 */
public class BigShapedRecipe implements Recipe<CraftingContainer> {
    private final ResourceLocation id;
    final int width, height;
    final NonNullList<Ingredient> ingredients;
    final ItemStack result;

    BigShapedRecipe(ResourceLocation id, int width, int height, NonNullList<Ingredient> ingredients, ItemStack result) {
        this.id = id; this.width = width; this.height = height; this.ingredients = ingredients; this.result = result;
    }

    @Override
    public boolean matches(CraftingContainer c, Level level) {
        for (int ox = 0; ox <= c.getWidth() - width; ox++)
            for (int oy = 0; oy <= c.getHeight() - height; oy++)
                if (matchesAt(c, ox, oy, false) || matchesAt(c, ox, oy, true)) return true;
        return false;
    }

    private boolean matchesAt(CraftingContainer c, int ox, int oy, boolean mirror) {
        for (int x = 0; x < c.getWidth(); x++)
            for (int y = 0; y < c.getHeight(); y++) {
                int px = x - ox, py = y - oy;
                Ingredient ing = Ingredient.EMPTY;
                if (px >= 0 && py >= 0 && px < width && py < height)
                    ing = mirror ? ingredients.get(width - px - 1 + py * width) : ingredients.get(px + py * width);
                if (!ing.test(c.getItem(x + y * c.getWidth()))) return false;
            }
        return true;
    }

    @Override public ItemStack assemble(CraftingContainer c, RegistryAccess access) { return result.copy(); }
    @Override public boolean canCraftInDimensions(int w, int h) { return w >= width && h >= height; }
    @Override public ItemStack getResultItem(RegistryAccess access) { return result; }
    @Override public NonNullList<Ingredient> getIngredients() { return ingredients; }
    @Override public ResourceLocation getId() { return id; }
    @Override public RecipeSerializer<?> getSerializer() { return ReaperItems.BIG_SERIALIZER.get(); }
    @Override public RecipeType<?> getType() { return ReaperItems.BIG_TYPE.get(); }

    public static class Serializer implements RecipeSerializer<BigShapedRecipe> {
        @Override
        public BigShapedRecipe fromJson(ResourceLocation id, JsonObject json) {
            JsonArray rows = GsonHelper.getAsJsonArray(json, "pattern");
            int h = rows.size(), w = 0;
            if (h < 1 || h > SoulCraftMenu.N) throw new JsonSyntaxException("Pattern height must be 1 to " + SoulCraftMenu.N);
            String[] pattern = new String[h];
            for (int i = 0; i < h; i++) {
                pattern[i] = GsonHelper.convertToString(rows.get(i), "pattern[" + i + "]");
                w = Math.max(w, pattern[i].length());
            }
            if (w < 1 || w > SoulCraftMenu.N) throw new JsonSyntaxException("Pattern width must be 1 to " + SoulCraftMenu.N);
            Map<Character, Ingredient> key = new HashMap<>();
            for (Map.Entry<String, JsonElement> e : GsonHelper.getAsJsonObject(json, "key").entrySet()) {
                if (e.getKey().length() != 1) throw new JsonSyntaxException("Key '" + e.getKey() + "' must be one character");
                key.put(e.getKey().charAt(0), Ingredient.fromJson(e.getValue()));
            }
            key.put(' ', Ingredient.EMPTY);
            NonNullList<Ingredient> list = NonNullList.withSize(w * h, Ingredient.EMPTY);
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) {
                    char ch = x < pattern[y].length() ? pattern[y].charAt(x) : ' ';
                    Ingredient ing = key.get(ch);
                    if (ing == null) throw new JsonSyntaxException("Pattern uses the undefined symbol '" + ch + "'");
                    list.set(x + y * w, ing);
                }
            return new BigShapedRecipe(id, w, h, list, ShapedRecipe.itemStackFromJson(GsonHelper.getAsJsonObject(json, "result")));
        }

        @Override
        public BigShapedRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            int w = buf.readVarInt(), h = buf.readVarInt();
            NonNullList<Ingredient> list = NonNullList.withSize(w * h, Ingredient.EMPTY);
            for (int i = 0; i < list.size(); i++) list.set(i, Ingredient.fromNetwork(buf));
            return new BigShapedRecipe(id, w, h, list, buf.readItem());
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, BigShapedRecipe r) {
            buf.writeVarInt(r.width);
            buf.writeVarInt(r.height);
            for (Ingredient i : r.ingredients) i.toNetwork(buf);
            buf.writeItem(r.result);
        }
    }
}
