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

    /** Awakening item: right click to awaken (Mahoraga origin only). */
    static final class AwakenItem extends Item {
        private final int form;
        AwakenItem(int form) { super(new Item.Properties().rarity(Rarity.EPIC).fireResistant().stacksTo(1)); this.form = form; }

        @Override public boolean isFoil(ItemStack stack) { return true; }

        @Override
        public net.minecraft.world.InteractionResultHolder<ItemStack> use(Level level, net.minecraft.world.entity.player.Player pl, net.minecraft.world.InteractionHand hand) {
            ItemStack st = pl.getItemInHand(hand);
            if (!level.isClientSide && pl instanceof net.minecraft.server.level.ServerPlayer sp && MahoragaEvents.awaken(sp, form)) {
                if (!sp.getAbilities().instabuild) st.shrink(1);
                return net.minecraft.world.InteractionResultHolder.success(st);
            }
            return net.minecraft.world.InteractionResultHolder.sidedSuccess(st, level.isClientSide);
        }

        @Override
        public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.literal(form == 1 ? "Right click as Mahoraga: Adapted Mahoraga (30 hearts, adaptation x3, 2 modes)"
                    : "Right click as Mahoraga: Ultimate General (40 hearts, adaptation x8, 2 modes)"));
        }
    }

    public static final RegistryObject<Item> WHEEL_OF_DHARMA = ITEMS.register("wheel_of_dharma", () -> new AwakenItem(1));
    public static final RegistryObject<Item> HEART = ITEMS.register("heart_of_extermination", () -> new AwakenItem(2));

    static void register(IEventBus bus) { ITEMS.register(bus); }

    @Mod.EventBusSubscriber(modid = "mahoraga", bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Tabs {
        @SubscribeEvent
        public static void tab(BuildCreativeModeTabContentsEvent e) {
            if (e.getTabKey() == CreativeModeTabs.COMBAT) { e.accept(SWORD); e.accept(WHEEL_OF_DHARMA); e.accept(HEART); }
        }
    }
}
