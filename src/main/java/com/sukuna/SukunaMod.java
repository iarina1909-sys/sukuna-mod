package com.sukuna;

import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;

@Mod(SukunaMod.ID)
public class SukunaMod {
    public static final String ID = "sukuna";

    static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, ID);
    static final DeferredRegister<net.minecraft.core.particles.ParticleType<?>> PARTICLES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, ID);
    static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

    public static final List<RegistryObject<Item>> FINGERS = new ArrayList<>();
    static {
        for (int i = 1; i <= 20; i++) {
            final int n = i;
            FINGERS.add(ITEMS.register("cursed_finger_" + i, () -> new CursedFingerItem(n)));
        }
    }
    public static final RegistryObject<Item> KAMUTOKE = ITEMS.register("kamutoke", KamutokeItem::new);
    public static final RegistryObject<Item> HITEN = ITEMS.register("hiten", HitenItem::new);

    static final DeferredRegister<net.minecraft.world.entity.EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    public static final RegistryObject<net.minecraft.world.entity.EntityType<DomainEntity>> DOMAIN = ENTITIES.register("domain", () ->
            net.minecraft.world.entity.EntityType.Builder.<DomainEntity>of(DomainEntity::new, net.minecraft.world.entity.MobCategory.MISC)
                    .sized(1.0F, 1.0F).noSave().noSummon().fireImmune().clientTrackingRange(12).updateInterval(20).build("domain"));
    public static final RegistryObject<Item> SHRINE = ITEMS.register("malevolent_shrine", () -> new Item(new Item.Properties()));

    public static final RegistryObject<MobEffect> BLEEDING = EFFECTS.register("bleeding", BleedingEffect::new);

    public static final RegistryObject<SimpleParticleType> SLASH_H = PARTICLES.register("slash_h", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> SLASH_D1 = PARTICLES.register("slash_d1", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> SLASH_D2 = PARTICLES.register("slash_d2", () -> new SimpleParticleType(true));
    public static final RegistryObject<SimpleParticleType> BLACK_FLASH = PARTICLES.register("black_flash", () -> new SimpleParticleType(true));

    static {
        TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.sukuna"))
                .icon(() -> new ItemStack(FINGERS.get(0).get()))
                .displayItems((params, out) -> {
                    FINGERS.forEach(f -> out.accept(f.get()));
                    out.accept(KAMUTOKE.get());
                    out.accept(HITEN.get());
                }).build());
    }

    public SukunaMod() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus);
        EFFECTS.register(bus);
        PARTICLES.register(bus);
        TABS.register(bus);
        ENTITIES.register(bus);
        Network.register();
    }

    public static ResourceLocation rl(String path) { return new ResourceLocation(ID, path); }

    /** 1 damage point (half a heart) every second. */
    static class BleedingEffect extends MobEffect {
        BleedingEffect() { super(MobEffectCategory.HARMFUL, 0xAA141E); }
        @Override public void applyEffectTick(LivingEntity e, int amp) {
            e.invulnerableTime = 0;
            e.hurt(e.damageSources().magic(), 1.0F);
        }
        @Override public boolean isDurationEffectTick(int duration, int amp) { return duration % 20 == 0; }
    }
}
