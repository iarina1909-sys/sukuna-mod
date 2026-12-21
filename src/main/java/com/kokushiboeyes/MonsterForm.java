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
        p.addTag("kmonster"); // the datapack powers (Moon Breathing, katana) check this tag
        dropKatana(p);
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
        RING.remove(p.getUUID());
        LUNGE.remove(p.getUUID());
        THORNS.remove(p.getUUID());
        VORTEX.remove(p.getUUID());
        FRENZY.remove(p.getUUID());
        p.removeTag("kmonster");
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
        if (!MONSTER.contains(p.getUUID())) {
            if (p.tickCount % 40 == 0 && p.getTags().contains("kmonster")) p.removeTag("kmonster"); // stale tag
            return;
        }
        if (p.tickCount % 20 == 0) dropKatana(p);
        skillsTick(p);
        if (p.tickCount % 40 == 0) buffs(p);
        boolean frenzy = FRENZY.getOrDefault(p.getUUID(), 0L) > p.level().getGameTime();
        if (!TENT.contains(p.getUUID())) { if (p.tickCount % (frenzy ? 20 : 60) == 0) lash(p); return; }
        Integer h = HELD.get(p.getUUID());
        if (h == null) return;
        if (!(p.level().getEntity(h) instanceof LivingEntity t) || !t.isAlive() || t.distanceTo(p) > 24) { HELD.remove(p.getUUID()); return; }
        Vec3 dest = p.getEyePosition().add(p.getLookAngle().scale(3.5)).subtract(0, t.getBbHeight() / 2, 0);
        t.setDeltaMovement(dest.subtract(t.position()).scale(0.35));
        t.hurtMarked = true;
        t.fallDistance = 0;
        if (p.tickCount % 3 == 0) { SixEyesMod.sendLash(p, t.getId(), 0); SixEyesMod.sendLash(p, t.getId(), 3); }
    }

    // ------------------------------------------------------------------ monster skills
    private static final java.util.Map<String, Long> CD = new ConcurrentHashMap<>();
    private static final java.util.Map<UUID, Integer> RING = new ConcurrentHashMap<>();
    private static final java.util.Map<UUID, Long> FRENZY = new ConcurrentHashMap<>();
    private static final java.util.Map<UUID, Lunge> LUNGE = new ConcurrentHashMap<>();
    private static final java.util.Map<UUID, Thorns> THORNS = new ConcurrentHashMap<>();
    private static final java.util.Map<UUID, Vortex> VORTEX = new ConcurrentHashMap<>();
    private static final String[] NAMES = {"Impaling Thorns", "Predator Lunge", "Devouring Vortex", "Blood Frenzy", "Crescent Tempest"};
    private static final int[] COOLDOWN = {100, 80, 300, 500, 600};

    private static final class Lunge { int left = 8; final Set<Integer> hit = new java.util.HashSet<>(); }
    private static final class Thorns { int step = 0; Vec3 origin, dir; final Set<Integer> hit = new java.util.HashSet<>(); }
    private static final class Vortex { int left = 40; Vec3 center; }

    static void skill(ServerPlayer p, int id) {
        UUID u = p.getUUID();
        if (!MONSTER.contains(u) || p.isSpectator() || id < 0 || id >= NAMES.length) return;
        long now = p.level().getGameTime();
        String key = u + ":" + id;
        long ready = CD.getOrDefault(key, 0L);
        if (ready > now) { say(p, NAMES[id] + ": " + ((ready - now) / 20 + 1) + " s"); return; }
        ServerLevel l = p.serverLevel();
        Vec3 look = p.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : flat.normalize();
        switch (id) {
            case 0 -> { // a line of bone thorns bursts out of the ground one after another
                Thorns t = new Thorns();
                t.origin = p.position();
                t.dir = flat;
                THORNS.put(u, t);
                l.playSound(null, p.blockPosition(), SoundEvents.WARDEN_ATTACK_IMPACT, SoundSource.PLAYERS, 1F, 0.8F);
            }
            case 1 -> { // dash through everything in front
                LUNGE.put(u, new Lunge());
                p.setDeltaMovement(flat.scale(2.1).add(0, 0.2, 0));
                p.hurtMarked = true;
                l.playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 1.5F, 0.7F);
            }
            case 2 -> { // gravity well in front, then a burst
                Vortex v = new Vortex();
                v.center = p.position().add(flat.scale(6)).add(0, 1, 0);
                VORTEX.put(u, v);
                l.playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.5F, 0.5F);
            }
            case 3 -> { // frenzy: faster, stronger, the tentacles strike every second and heal him
                FRENZY.put(u, now + 200);
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200, 2, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 200, 3, false, false));
                l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 1, p.getZ(), 60, 0.6, 1, 0.6, 0.1);
                l.playSound(null, p.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.8F, 1.3F);
            }
            default -> { // spinning crescent storm around him
                RING.put(u, 12);
                l.playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1F, 1.2F);
            }
        }
        CD.put(key, now + COOLDOWN[id]);
        say(p, NAMES[id]);
    }

    /** Runs the skills that last longer than one tick. */
    private static void skillsTick(ServerPlayer p) {
        UUID u = p.getUUID();
        ServerLevel l = p.serverLevel();

        Thorns th = THORNS.get(u);
        if (th != null) {
            th.step++;
            Vec3 pt = th.origin.add(th.dir.scale(th.step * 1.1 + 1));
            for (int j = 0; j < 5; j++) {
                l.sendParticles(ParticleTypes.CRIT, pt.x, pt.y + j * 0.45, pt.z, 3, 0.15, 0.1, 0.15, 0.05);
                l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pt.x, pt.y + j * 0.45, pt.z, 1, 0.1, 0.1, 0.1, 0.01);
            }
            l.playSound(null, net.minecraft.core.BlockPos.containing(pt), SoundEvents.BONE_BLOCK_BREAK, SoundSource.PLAYERS, 1F, 0.6F);
            for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(pt, pt).inflate(1.5, 3, 1.5), e -> valid(p, e)))
                if (th.hit.add(e.getId())) {
                    hit(p, e, 7.0F);
                    e.setDeltaMovement(0, 0.8, 0);
                    e.hurtMarked = true;
                }
            if (th.step >= 14) THORNS.remove(u);
        }

        Lunge lg = LUNGE.get(u);
        if (lg != null) {
            p.fallDistance = 0;
            l.sendParticles(ParticleTypes.SWEEP_ATTACK, p.getX(), p.getY() + 1, p.getZ(), 2, 0.4, 0.4, 0.4, 0);
            l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 1, p.getZ(), 6, 0.4, 0.5, 0.4, 0.05);
            for (LivingEntity e : around(p, 2.6))
                if (lg.hit.add(e.getId())) {
                    hit(p, e, 8.0F);
                    Vec3 push = p.getLookAngle();
                    e.setDeltaMovement(push.x * 1.1, 0.35, push.z * 1.1);
                    e.hurtMarked = true;
                    SixEyesMod.sendLash(p, e.getId(), (lg.hit.size() % 4) * 2);
                }
            if (--lg.left <= 0) LUNGE.remove(u);
        }

        Vortex vx = VORTEX.get(u);
        if (vx != null) {
            l.sendParticles(ParticleTypes.PORTAL, vx.center.x, vx.center.y, vx.center.z, 12, 1.2, 1.2, 1.2, 0.5);
            l.sendParticles(ParticleTypes.SOUL, vx.center.x, vx.center.y, vx.center.z, 3, 0.8, 0.8, 0.8, 0.05);
            int n = 0;
            for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(vx.center, vx.center).inflate(12), e -> valid(p, e))) {
                Vec3 to = vx.center.subtract(e.getBoundingBox().getCenter());
                double len = to.length();
                if (len > 0.5) e.setDeltaMovement(to.normalize().scale(Math.min(1.1, len * 0.25)));
                e.fallDistance = 0;
                e.hurtMarked = true;
                if (vx.left % 8 == 0) { hit(p, e, 2.0F); if (n < 4) SixEyesMod.sendLash(p, e.getId(), (n++ % 4) * 2); }
            }
            if (--vx.left <= 0) {
                for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(vx.center, vx.center).inflate(5), e -> valid(p, e))) {
                    hit(p, e, 12.0F);
                    e.setDeltaMovement(e.getBoundingBox().getCenter().subtract(vx.center).normalize().scale(1.2).add(0, 0.5, 0));
                    e.hurtMarked = true;
                }
                l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, vx.center.x, vx.center.y, vx.center.z, 1, 0, 0, 0, 0);
                l.playSound(null, net.minecraft.core.BlockPos.containing(vx.center), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.5F, 0.6F);
                VORTEX.remove(u);
            }
        }

        Integer r = RING.get(u);
        if (r != null && p.tickCount % 4 == 0) {
            int n = 0;
            for (LivingEntity e : around(p, 8)) {
                hit(p, e, 6.0F);
                Vec3 away = e.position().subtract(p.position());
                e.setDeltaMovement(away.normalize().scale(0.7).add(0, 0.25, 0));
                e.hurtMarked = true;
                SixEyesMod.sendLash(p, e.getId(), (n++ % 4) * 2);
            }
            for (int ring = 1; ring <= 2; ring++)
                for (int i = 0; i < 20; i++) {
                    double a = i * Math.PI / 10 + r * 0.5;
                    l.sendParticles(ParticleTypes.SWEEP_ATTACK, p.getX() + Math.cos(a) * ring * 3, p.getY() + 0.8 + ring * 0.4, p.getZ() + Math.sin(a) * ring * 3, 1, 0, 0, 0, 0);
                }
            l.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1F, 0.6F);
            if (r <= 1) RING.remove(u); else RING.put(u, r - 1);
        }
    }

    private static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

    private static void hit(ServerPlayer p, LivingEntity t, float amount) {
        t.invulnerableTime = 0;
        t.hurt(p.damageSources().playerAttack(p), amount);
    }

    private static boolean valid(ServerPlayer p, LivingEntity e) {
        return e != p && e.isAlive()
                && !(e instanceof net.minecraft.world.entity.TamableAnimal t && t.isTame())
                && !(e instanceof Player o && (!p.server.isPvpAllowed() || o.isSpectator()));
    }

    private static List<LivingEntity> around(ServerPlayer p, double r) {
        List<LivingEntity> list = p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r), e -> valid(p, e) && e.distanceTo(p) <= r);
        list.sort(Comparator.comparingDouble(e -> e.distanceToSqr(p)));
        return list;
    }

    private static List<LivingEntity> inFront(ServerPlayer p, double len, double width) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        return p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(len), e -> {
            if (!valid(p, e)) return false;
            Vec3 v = e.getBoundingBox().getCenter().subtract(eye);
            double d = v.dot(look);
            return d > 0 && d < len && v.subtract(look.scale(d)).length() < width / 2 + e.getBbWidth() / 2;
        });
    }

    /** The monster cannot hold the Moon Katana. */
    private static void dropKatana(ServerPlayer p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            var st = inv.getItem(i);
            if (st.hasTag() && st.getTag().getBoolean("moonsword")) inv.setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
        }
    }

    @SubscribeEvent
    public static void noSwordAttack(net.minecraftforge.event.entity.player.AttackEntityEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && MONSTER.contains(p.getUUID()) && p.getMainHandItem().is(net.minecraft.tags.ItemTags.SWORDS)) {
            e.setCanceled(true);
            say(p, "The monster form cannot use a sword");
        }
    }

    @SubscribeEvent
    public static void noSwordUse(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem e) {
        if (e.getEntity() instanceof ServerPlayer p && MONSTER.contains(p.getUUID()) && e.getItemStack().is(net.minecraft.tags.ItemTags.SWORDS)) {
            e.setCanceled(true);
            say(p, "The monster form cannot use a sword");
        }
    }

    /** Save toolbar key: the left click becomes the tentacles (and back). */
    static void toggle(ServerPlayer p) {
        if (!MONSTER.contains(p.getUUID())) return;
        boolean on = TENT.add(p.getUUID());
        if (!on) { TENT.remove(p.getUUID()); HELD.remove(p.getUUID()); }
        p.displayClientMessage(Component.literal(on ? "Tentacles: M1 strikes, Shift+M1 grabs / throws" : "Normal M1"), true);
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
                if (t != null) { HELD.put(id, t.getId()); p.displayClientMessage(Component.literal("Grabbed"), true); }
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
            t.hurt(p.damageSources().playerAttack(p), 0.5F + p.getRandom().nextFloat() * 0.5F);
            if (FRENZY.getOrDefault(p.getUUID(), 0L) > p.level().getGameTime()) p.heal(0.5F);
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
