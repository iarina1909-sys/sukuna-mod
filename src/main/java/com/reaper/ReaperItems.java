package com.reaper;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ReaperItems {
    static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, "reaper");
    static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, "reaper");
    static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, "reaper");
    static final DeferredRegister<RecipeType<?>> RECIPE_TYPES = DeferredRegister.create(ForgeRegistries.RECIPE_TYPES, "reaper");
    static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, "reaper");

    public static final RegistryObject<Item> SCYTHE = ITEMS.register("scythe",
            () -> new SwordItem(Tiers.NETHERITE, 3, -2.6F, new Item.Properties().fireResistant()));
    public static final RegistryObject<Item> SOUL = ITEMS.register("soul", () -> new Item(new Item.Properties().rarity(Rarity.RARE)));

    public static final RegistryObject<Block> TABLE = BLOCKS.register("soul_crafting_table",
            () -> new SoulCraftingTableBlock(BlockBehaviour.Properties.copy(Blocks.CRAFTING_TABLE)));
    public static final RegistryObject<Item> SOUL_IRON = ITEMS.register("soul_iron_ingot", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> SOUL_OF_REAPER = ITEMS.register("soul_of_the_reaper",
            () -> new SoulOfTheReaperItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant(), 1));
    public static final RegistryObject<Item> VOID_HEART = ITEMS.register("heart_of_the_void",
            () -> new SoulOfTheReaperItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant(), 2));
    public static final RegistryObject<Item> VOID_SCYTHE = ITEMS.register("void_scythe",
            () -> new VoidScythe(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));
    public static final RegistryObject<Item> SWORD = ITEMS.register("seven_worlds_sword",
            () -> new SevenWorldsSword(new Item.Properties().rarity(Rarity.EPIC).fireResistant()));
    public static final RegistryObject<Item> TABLE_ITEM = ITEMS.register("soul_crafting_table",
            () -> new BlockItem(TABLE.get(), new Item.Properties()));
    public static final RegistryObject<MenuType<SoulCraftMenu>> CRAFT_MENU = MENUS.register("soul_crafting",
            () -> new MenuType<SoulCraftMenu>((id, inv) -> new SoulCraftMenu(id, inv, ContainerLevelAccess.NULL), FeatureFlags.DEFAULT_FLAGS));
    public static final RegistryObject<RecipeType<BigShapedRecipe>> BIG_TYPE = RECIPE_TYPES.register("soul_crafting",
            () -> RecipeType.simple(new ResourceLocation("reaper", "soul_crafting")));
    public static final RegistryObject<RecipeSerializer<BigShapedRecipe>> BIG_SERIALIZER = SERIALIZERS.register("soul_crafting",
            BigShapedRecipe.Serializer::new);

    static void register(IEventBus bus) {
        ITEMS.register(bus);
        BLOCKS.register(bus);
        MENUS.register(bus);
        RECIPE_TYPES.register(bus);
        SERIALIZERS.register(bus);
    }

    @Mod.EventBusSubscriber(modid = "reaper", bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Tabs {
        @SubscribeEvent
        public static void tab(BuildCreativeModeTabContentsEvent e) {
            if (e.getTabKey() == CreativeModeTabs.COMBAT) { e.accept(SCYTHE); e.accept(SWORD); e.accept(VOID_SCYTHE); }
            if (e.getTabKey() == CreativeModeTabs.INGREDIENTS) { e.accept(SOUL); e.accept(SOUL_IRON); e.accept(SOUL_OF_REAPER); e.accept(VOID_HEART); }
            if (e.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) e.accept(TABLE_ITEM);
        }
    }

    /** Every mob has a 0.5 percent chance to drop a Soul. */
    @Mod.EventBusSubscriber(modid = "reaper")
    public static final class Drops {
        @SubscribeEvent
        public static void drops(LivingDropsEvent e) {
            LivingEntity v = e.getEntity();
            if (v.level().isClientSide || !(v instanceof Mob) || v.getRandom().nextFloat() >= 0.005F) return;
            e.getDrops().add(new ItemEntity(v.level(), v.getX(), v.getY(), v.getZ(), new ItemStack(SOUL.get())));
        }
    }
}
