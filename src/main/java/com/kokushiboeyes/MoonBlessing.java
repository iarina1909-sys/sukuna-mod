package com.kokushiboeyes;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Moonlight Blessing: under an open night sky Kokushibo draws power from the moon.
 * Night: Speed I and Night Vision. Full moon: also Strength II, Regeneration I and a drifting moon-dust aura.
 * Other phases: Strength I while the moon is at least half lit. Nothing happens by day, underground or under a roof.
 */
@Mod.EventBusSubscriber(modid = "kokushiboorigin")
public final class MoonBlessing {
    private static final Set<UUID> SHOWN = ConcurrentHashMap.newKeySet();

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || p.isSpectator()) return;
        if (!MonsterForm.KOKU.contains(p.getUUID())) return;
        ServerLevel l = p.serverLevel();
        long t = l.getDayTime() % 24000;
        boolean night = l.dimensionType().hasSkyLight() && t >= 13000 && t <= 23000 && l.canSeeSky(p.blockPosition().above());
        // debuffs: the monster flesh burns in daylight, and the new moon leaves him drained
        boolean day = l.dimensionType().hasSkyLight() && l.isDay() && l.canSeeSky(p.blockPosition().above()) && !l.isRaining();
        boolean monster = MonsterForm.MONSTER.contains(p.getUUID());
        if (p.tickCount % 40 == 0) {
            if (monster && day) {
                p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 0, false, false));
            }
            if (night && l.getMoonPhase() == 4)
                p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0, false, false));
        }
        if (!night) { SHOWN.remove(p.getUUID()); return; }
        int phase = l.getMoonPhase(); // 0 = full moon, 4 = new moon
        boolean full = phase == 0, bright = phase == 0 || phase == 1 || phase == 7 || phase == 2 || phase == 6;
        if (p.tickCount % 40 == 0) {
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 100, 0, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, false, false));
            if (bright) p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 100, full ? 1 : 0, false, false));
            if (full) p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0, false, false));
        }
        if (full && p.tickCount % 6 == 0)
            l.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1.0, p.getZ(), 2, 0.6, 0.9, 0.6, 0.01);
        if (SHOWN.add(p.getUUID()))
            p.displayClientMessage(Component.literal(full ? "Moonlight Blessing: the full moon empowers you" : "Moonlight Blessing"), true);
    }
}
