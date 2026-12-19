package com.kokushiboeyes;

import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Kokushibo's monster form: when a killing blow would leave him under 1 HP he heals up and turns into the monster. */
@Mod.EventBusSubscriber(modid = "kokushiboorigin")
public final class MonsterForm {
    static final Set<UUID> KOKU = ConcurrentHashMap.newKeySet();
    static final Set<UUID> MONSTER = ConcurrentHashMap.newKeySet();
    /** players whose left click is the tentacles right now */
    static final Set<UUID> TENT = ConcurrentHashMap.newKeySet();
    private static final java.util.Map<UUID, Integer> HELD = new ConcurrentHashMap<>();
    private static final java.util.Map<UUID, Integer> LAST = new ConcurrentHashMap<>();
    private static final UUID HP_MOD = UUID.fromString("5f0a7a6e-3c1b-4b7e-9a58-0c0ffee00a01");

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void damage(LivingDamageEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !KOKU.contains(p.getUUID()) || MONSTER.contains(p.getUUID())) return;
        if (e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return; // /kill and the void still kill
        if (p.getHealth() - e.getAmount() >= 1.0F) return;
        e.setAmount(0);
        transform(p);
    }

    static void transform(ServerPlayer p) {
        if (!MONSTER.add(p.getUUID())) return;
        AttributeInstance hp = p.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null && hp.getModifier(HP_MOD) == null)
            hp.addTransientModifier(new AttributeModifier(HP_MOD, "kokushibo_monster", 20, AttributeModifier.Operation.ADDITION));
        p.setHealth(p.getMaxHealth());
        buffs(p);
        ServerLevel l = p.serverLevel();
        l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 1, p.getZ(), 80, 0.8, 1, 0.8, 0.08);
        l.sendParticles(ParticleTypes.SWEEP_ATTACK, p.getX(), p.getY() + 1, p.getZ(), 12, 1.2, 0.6, 1.2, 0);
        l.playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.2F, 0.6F);
        p.connection.send(new ClientboundSetTitleTextPacket(Component.literal("上弦の壱")));
        p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("Monster form")));
        SixEyesMod.sendState(p, true, true);
    }

    static void revert(ServerPlayer p) {
        boolean was = MONSTER.remove(p.getUUID());
        TENT.remove(p.getUUID());
        HELD.remove(p.getUUID());
        AttributeInstance hp = p.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) hp.removeModifier(HP_MOD);
        if (was) {
            p.removeEffect(MobEffects.DAMAGE_BOOST);
            p.removeEffect(MobEffects.DAMAGE_RESISTANCE);
            p.removeEffect(MobEffects.MOVEMENT_SPEED);
            p.removeEffect(MobEffects.REGENERATION);
            if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
        }
        SixEyesMod.sendState(p, KOKU.contains(p.getUUID()), false);
    }

    private static void buffs(ServerPlayer p) {
        int t = 400;
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, t, 1, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, t, 1, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, t, 0, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, t, 0, false, false));
    }

    static void tick(ServerPlayer p) {
        if (!MONSTER.contains(p.getUUID())) return;
        if (p.tickCount % 40 == 0) buffs(p);
        if (!TENT.contains(p.getUUID())) { if (p.tickCount % 14 == 0) lash(p); return; }
        Integer h = HELD.get(p.getUUID());
        if (h == null) return;
        if (!(p.level().getEntity(h) instanceof LivingEntity t) || !t.isAlive() || t.distanceTo(p) > 24) { HELD.remove(p.getUUID()); return; }
        Vec3 dest = p.getEyePosition().add(p.getLookAngle().scale(3.5)).subtract(0, t.getBbHeight() / 2, 0);
        t.setDeltaMovement(dest.subtract(t.position()).scale(0.35));
        t.hurtMarked = true;
        t.fallDistance = 0;
        if (p.tickCount % 3 == 0) { SixEyesMod.sendLash(p, t.getId(), 0); SixEyesMod.sendLash(p, t.getId(), 3); }
    }

    /** Save toolbar key: the left click becomes the tentacles (and back). */
    static void toggle(ServerPlayer p) {
        if (!MONSTER.contains(p.getUUID())) return;
        boolean on = TENT.add(p.getUUID());
        if (!on) { TENT.remove(p.getUUID()); HELD.remove(p.getUUID()); }
        p.displayClientMessage(Component.literal(on ? "Тентаклі: M1 б'є, Shift+M1 хапає / кидає" : "Звичайний M1"), true);
        SixEyesMod.sendState(p, true, true);
    }

    static void attack(ServerPlayer p, boolean sneak) {
        UUID id = p.getUUID();
        if (!MONSTER.contains(id) || !TENT.contains(id) || p.isSpectator()) return;
        if (p.tickCount - LAST.getOrDefault(id, -99) < 6) return;
        LAST.put(id, p.tickCount);
        Integer held = HELD.get(id);
        LivingEntity heldE = held != null && p.level().getEntity(held) instanceof LivingEntity h && h.isAlive() ? h : null;
        if (sneak) {
            if (heldE != null) { // throw
                HELD.remove(id);
                heldE.setDeltaMovement(p.getLookAngle().scale(1.8));
                heldE.hurtMarked = true;
                heldE.hurt(p.damageSources().playerAttack(p), 8.0F);
                SixEyesMod.sendLash(p, heldE.getId(), 0);
            } else {
                LivingEntity t = target(p, 10);
                if (t != null) { HELD.put(id, t.getId()); p.displayClientMessage(Component.literal("Схопив"), true); }
            }
            return;
        }
        LivingEntity t = heldE != null ? heldE : target(p, 8);
        if (t == null) return;
        t.hurt(p.damageSources().playerAttack(p), 8.0F);
        Vec3 pull = p.position().subtract(t.position());
        if (heldE == null && pull.length() > 3) { t.setDeltaMovement(pull.normalize().scale(0.5).add(0, 0.2, 0)); t.hurtMarked = true; }
        for (int i = 0; i < 3; i++) SixEyesMod.sendLash(p, t.getId(), i * 2);
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1F, 0.6F);
    }

    private static LivingEntity target(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(range));
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range), e -> e != p && e.isAlive()
                && !(e instanceof net.minecraft.world.entity.TamableAnimal t && t.isTame())
                && !(e instanceof Player o && (!p.server.isPvpAllowed() || o.isSpectator())))) {
            var hit = e.getBoundingBox().inflate(0.35).clip(eye, end);
            if (hit.isPresent() && eye.distanceToSqr(hit.get()) < bd) { bd = eye.distanceToSqr(hit.get()); best = e; }
        }
        return best;
    }

    /** The tentacles hit up to three enemies close by. */
    private static void lash(ServerPlayer p) {
        if (p.isSpectator()) return;
        List<LivingEntity> list = p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(7), e -> e != p && e.isAlive() && hostile(p, e));
        list.sort(Comparator.comparingDouble(e -> e.distanceToSqr(p)));
        for (int i = 0; i < Math.min(3, list.size()); i++) {
            LivingEntity t = list.get(i);
            t.hurt(p.damageSources().playerAttack(p), 6.0F);
            Vec3 pull = p.position().subtract(t.position());
            if (pull.length() > 2.5) {
                t.setDeltaMovement(pull.normalize().scale(0.6).add(0, 0.2, 0));
                t.hurtMarked = true;
            }
            SixEyesMod.sendLash(p, t.getId(), i * 2);
        }
    }

    private static boolean hostile(ServerPlayer p, LivingEntity e) {
        if (e instanceof Player o) return p.server.isPvpAllowed() && !o.isSpectator() && !o.isCreative();
        if (e instanceof net.minecraft.world.entity.TamableAnimal t && t.isTame()) return false;
        return e instanceof Enemy || (e instanceof Mob m && m.getTarget() == p);
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) revert(p);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            revert(p);
            KOKU.remove(p.getUUID());
        }
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("kokushibo").requires(s -> s.hasPermission(2))
                .then(Commands.literal("monster").executes(c -> run(c, true)))
                .then(Commands.literal("normal").executes(c -> run(c, false))));
    }

    private static int run(CommandContext<CommandSourceStack> c, boolean on) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        if (on) transform(p); else revert(p);
        return 1;
    }
}
