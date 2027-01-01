package com.mahoraga;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class MahoragaItems {
    static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, "mahoraga");

    /** The Sword of Extermination: 1 + 15 + 4 = 20 damage, never breaks (given with the Unbreakable tag). */
    public static final RegistryObject<Item> SWORD = ITEMS.register("sword_of_extermination", () -> new SwordItem(Tiers.NETHERITE, 15, -2.4F,
            new Item.Properties().rarity(Rarity.EPIC).fireResistant()) {
        @Override public boolean isFoil(ItemStack stack) { return true; }

        @Override
        public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.literal("The Sword of Extermination of the Divine General: 20 damage, cannot break"));
        }
    });

    static void register(IEventBus bus) { ITEMS.register(bus); }

    @Mod.EventBusSubscriber(modid = "mahoraga", bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Tabs {
        @SubscribeEvent
        public static void tab(BuildCreativeModeTabContentsEvent e) {
            if (e.getTabKey() == CreativeModeTabs.COMBAT) e.accept(SWORD);
        }
    }
}
