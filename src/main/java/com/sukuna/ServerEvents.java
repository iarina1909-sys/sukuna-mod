package com.sukuna;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

@Mod.EventBusSubscriber(modid = SukunaMod.ID)
public final class ServerEvents {
    private static final UUID HEALTH = UUID.fromString("7a1f3c52-2b8e-4f0a-9a55-6f1d2c3b4a10");
    public static final float SIZE = 2.5F / 1.8F;

    /** extra hearts given by eating `n` fingers */
    static int fingerHearts(int n) {
        int[] add = {0, 1, 1, 1, 0, 0, 1, 0, 1, 2, 2, 0, 1, 0, 0, 0, 0, 0, 1, 0, 0};
        int sum = 0;
        for (int i = 1; i <= Math.min(n, 20); i++) sum += add[i];
        return sum;
    }

    public static void setActive(ServerPlayer p, boolean on) {
        SukunaData.tag(p).putBoolean("active", on);
        if (on) {
            if (!SukunaData.tag(p).contains("female")) {
                boolean female = p.getRandom().nextInt(100) < 5;
                SukunaData.tag(p).putBoolean("female", female);
                if (female) p.sendSystemMessage(Component.literal("§dbad girl"));
            }
        } else {
            SukunaData.tag(p).remove("female");
            SukunaData.tag(p).putBoolean("trueForm", false);
            for (MobEffect e : new MobEffect[]{MobEffects.DAMAGE_BOOST, MobEffects.DAMAGE_RESISTANCE, MobEffects.MOVEMENT_SPEED}) {
                MobEffectInstance i = p.getEffect(e);
                if (i != null && i.isInfiniteDuration()) p.removeEffect(e);
            }
        }
        refreshStats(p);
        p.refreshDimensions();
        sync(p);
    }

    static void refreshStats(ServerPlayer p) {
        AttributeInstance hp = p.getAttribute(Attributes.MAX_HEALTH);
        if (hp == null) return;
        double bonus = 0;
        if (SukunaData.isActive(p))
            bonus = SukunaData.trueForm(p) ? 50 : 10 + 2 * fingerHearts(SukunaData.fingers(p));
        AttributeModifier old = hp.getModifier(HEALTH);
        if (old == null ? bonus != 0 : old.getAmount() != bonus) {
            hp.removeModifier(HEALTH);
            if (bonus != 0) hp.addPermanentModifier(new AttributeModifier(HEALTH, "sukuna hearts", bonus, AttributeModifier.Operation.ADDITION));
            if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
        }
        if (!SukunaData.isActive(p)) return;
        boolean real = SukunaData.trueForm(p);
        effect(p, MobEffects.DAMAGE_BOOST, real ? 2 : 0);
        effect(p, MobEffects.DAMAGE_RESISTANCE, real ? 2 : SukunaData.fingers(p) >= 10 ? 1 : 0);
        effect(p, MobEffects.MOVEMENT_SPEED, 0);
    }

    private static void effect(ServerPlayer p, MobEffect e, int amp) {
        MobEffectInstance i = p.getEffect(e);
        if (i == null || !i.isInfiniteDuration() || i.getAmplifier() < amp)
            p.addEffect(new MobEffectInstance(e, MobEffectInstance.INFINITE_DURATION, amp, false, false, true));
    }

    static void reincarnate(ServerPlayer p) {
        SukunaData.tag(p).putBoolean("trueForm", true);
        refreshStats(p);
        p.setHealth(p.getMaxHealth());
        p.serverLevel().sendParticles(SukunaMod.BLACK_FLASH.get(), p.getX(), p.getY(1), p.getZ(), 80, 1, 1.5, 1, 0);
        p.level().playSound(null, p.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 2F, 0.8F);
        p.server.getPlayerList().broadcastSystemMessage(Component.literal("§4§ltrue form — reincarnation"), false);
        sync(p);
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent e) {
        if (e.phase == TickEvent.Phase.END) Abilities.tickTasks();
    }

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        // Origins integration: the origin power adds this tag once a second
        if (p.tickCount % 40 == 0 && !SukunaData.tag(p).getBoolean("forced")) {
            boolean has = p.getTags().contains("sukuna_heartbeat");
            p.removeTag("sukuna_heartbeat");
            if (has != SukunaData.isActive(p)) setActive(p, has);
        }
        if (p.tickCount % 10 == 0) sync(p);
        if (!SukunaData.isActive(p) || !p.isAlive()) return;

        if (p.tickCount % 40 == 0 && SukunaData.energy(p) < SukunaData.MAX_ENERGY)
            SukunaData.tag(p).putInt("energy", Math.min(SukunaData.MAX_ENERGY, SukunaData.energy(p) + 5));
        if (p.tickCount % 20 == 0) refreshStats(p);
        // debuff: Cursed Exhaustion, the technique is nearly dry (under 10 percent energy)
        if (p.tickCount % 20 == 0 && SukunaData.energy(p) < SukunaData.MAX_ENERGY / 10) {
            p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 60, 0, false, false));
            if (p.tickCount % 200 == 0) Abilities.say(p, "Cursed exhaustion: your energy is almost gone");
        }

        // quadrumanous: no helmet, no chestplate
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST}) {
            ItemStack s = p.getItemBySlot(slot);
            if (s.isEmpty()) continue;
            ItemStack copy = s.copy();
            p.setItemSlot(slot, ItemStack.EMPTY);
            if (!p.getInventory().add(copy)) p.drop(copy, false);
            Abilities.say(p, "У тебе чотири руки: це не вдягнути");
        }

        // blooding: one heart every 5 minutes
        if (SukunaData.tag(p).getBoolean("female")) {
            int t = SukunaData.tag(p).getInt("blooding") + 1;
            if (t >= 5 * 60 * 20) { // the weakness hurts, but a bad girl's temper flares up for half a minute
                t = 0;
                p.hurt(p.damageSources().magic(), 2.0F);
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 600, 2));
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 600, 1));
                Abilities.say(p, "§cBad girl fury");
            }
            SukunaData.tag(p).putInt("blooding", t);
            // Wicked Charm: luck, doubled cursed energy regeneration and a crimson-pink aura
            if (p.tickCount % 40 == 0) {
                p.addEffect(new MobEffectInstance(MobEffects.LUCK, 100, 0, false, false));
                if (SukunaData.energy(p) < SukunaData.MAX_ENERGY)
                    SukunaData.tag(p).putInt("energy", Math.min(SukunaData.MAX_ENERGY, SukunaData.energy(p) + 5));
            }
            if (p.tickCount % 8 == 0 && p.level() instanceof net.minecraft.server.level.ServerLevel sl) {
                sl.sendParticles(net.minecraft.core.particles.ParticleTypes.HEART, p.getX(), p.getY() + 2.0, p.getZ(), 1, 0.4, 0.2, 0.4, 0);
                sl.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIMSON_SPORE, p.getX(), p.getY() + 1.0, p.getZ(), 3, 0.5, 0.8, 0.5, 0);
            }
        }
    }

    @SubscribeEvent
    public static void size(EntityEvent.Size e) {
        if (!(e.getEntity() instanceof Player p)) return;
        boolean active = p.level().isClientSide
                ? com.sukuna.client.ClientState.isSukuna(p.getId())
                : p.getPersistentData().getCompound("sukuna").getBoolean("active");
        if (!active) return;
        e.setNewSize(e.getNewSize().scale(SIZE));
        e.setNewEyeHeight(e.getNewEyeHeight() * SIZE);
    }

    @SubscribeEvent
    public static void noPoison(MobEffectEvent.Applicable e) {
        if (e.getEntity() instanceof ServerPlayer p && SukunaData.isActive(p) && e.getEffectInstance().getEffect() == MobEffects.POISON)
            e.setResult(Event.Result.DENY);
    }

    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGH)
    public static void kamutokeOnMob(PlayerInteractEvent.EntityInteract e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !(e.getTarget() instanceof net.minecraft.world.entity.LivingEntity t)) return;
        ItemStack stack = p.getItemInHand(e.getHand());
        // the true form transformation is handled by the item itself
        if (!(stack.getItem() instanceof KamutokeItem k)
                || (SukunaData.isActive(p) && !SukunaData.trueForm(p) && SukunaData.fingers(p) >= 20 && p.getHealth() < 10.0F)) return;
        k.strike(p, t, e.getHand());
        e.setCanceled(true);
    }

    @SubscribeEvent
    public static void cannibalism(PlayerInteractEvent.EntityInteract e) {
        if (!(e.getTarget() instanceof Villager v) || !(e.getEntity() instanceof ServerPlayer p)) return;
        if (e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        if (!SukunaData.isActive(p) || v.getHealth() >= 8.0F) return;
        v.hurt(p.damageSources().playerAttack(p), 1000F);
        p.getFoodData().eat(10, 0.8F);
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 1F, 0.6F);
        e.setCanceled(true);
    }

    /** Nothing hit by Sukuna in melee mode stays on fire (the Hiten flame is the exception). */
    @SubscribeEvent
    public static void meleeNeverBurns(net.minecraftforge.event.entity.living.LivingHurtEvent e) {
        if (!(e.getSource().getEntity() instanceof ServerPlayer p) || e.getEntity() == p) return;
        if (!SukunaData.isActive(p) || !SukunaData.melee(p) || p.getMainHandItem().is(SukunaMod.HITEN.get())) return;
        var target = e.getEntity();
        for (int delay : new int[]{1, 2, 5, 10, 20}) Abilities.later(delay, target::clearFire);
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            SukunaData.tag(p).putBoolean("trueForm", false);
            SukunaData.tag(p).putInt("incantation", 0);
        }
    }

    @SubscribeEvent
    public static void keep(PlayerEvent.Clone e) {
        e.getOriginal().reviveCaps();
        if (e.getOriginal().getPersistentData().contains("sukuna"))
            e.getEntity().getPersistentData().put("sukuna", e.getOriginal().getPersistentData().getCompound("sukuna").copy());
        e.getOriginal().invalidateCaps();
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            refreshStats(p);
            p.setHealth(p.getMaxHealth());
            p.refreshDimensions();
            sync(p);
        }
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) { p.refreshDimensions(); sync(p); }
    }

    @SubscribeEvent
    public static void tracking(PlayerEvent.StartTracking e) {
        if (e.getTarget() instanceof ServerPlayer t) sync(t);
    }

    static void sync(ServerPlayer p) { Network.sync(p); }

    /** /sukuna on|off|auto|fingers N|charge  (operators, for testing or playing without Origins) */
    @SubscribeEvent
    public static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("sukuna").requires(s -> s.hasPermission(2))
                .then(Commands.literal("on").executes(c -> force(c.getSource().getPlayerOrException(), true)))
                .then(Commands.literal("off").executes(c -> force(c.getSource().getPlayerOrException(), false)))
                .then(Commands.literal("auto").executes(c -> {
                    SukunaData.tag(c.getSource().getPlayerOrException()).putBoolean("forced", false);
                    return 1;
                }))
                .then(Commands.literal("fingers").then(Commands.argument("n", IntegerArgumentType.integer(0, 20)).executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    SukunaData.tag(p).putInt("fingers", IntegerArgumentType.getInteger(c, "n"));
                    refreshStats(p);
                    sync(p);
                    return 1;
                })))
                .then(Commands.literal("female").then(Commands.argument("on", com.mojang.brigadier.arguments.BoolArgumentType.bool()).executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    boolean on = com.mojang.brigadier.arguments.BoolArgumentType.getBool(c, "on");
                    SukunaData.tag(p).putBoolean("female", on);
                    if (on) p.sendSystemMessage(Component.literal("§dbad girl"));
                    return 1;
                })))
                .then(Commands.literal("trueform").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    SukunaData.tag(p).putInt("fingers", 20);
                    reincarnate(p);
                    return 1;
                }))
                .then(Commands.literal("charge").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    SukunaData.tag(p).putInt("energy", SukunaData.MAX_ENERGY);
                    SukunaData.tag(p).putInt("ash", 100);
                    SukunaData.tag(p).remove("cd");
                    sync(p);
                    return 1;
                })));
    }

    private static int force(ServerPlayer p, boolean on) {
        SukunaData.tag(p).putBoolean("forced", true);
        setActive(p, on);
        return 1;
    }
}
