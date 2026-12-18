package com.sukuna;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/** All server side state of one player, saved inside the player file. */
public final class SukunaData {
    public static final int MAX_ENERGY = 5000;

    public static CompoundTag tag(Player p) {
        CompoundTag root = p.getPersistentData();
        if (!root.contains("sukuna")) {
            CompoundTag t = new CompoundTag();
            t.putInt("energy", MAX_ENERGY);
            root.put("sukuna", t);
        }
        CompoundTag t = root.getCompound("sukuna");
        if (!t.getBoolean("e5")) { // old saves had max 1000: refill to the new 5000 once
            t.putBoolean("e5", true);
            t.putInt("energy", MAX_ENERGY);
        }
        return t;
    }

    public static boolean isActive(Player p) { return tag(p).getBoolean("active"); }
    public static int fingers(Player p) { return tag(p).getInt("fingers"); }
    public static int energy(Player p) { return tag(p).getInt("energy"); }
    public static boolean melee(Player p) { return tag(p).getBoolean("melee"); }
    public static boolean trueForm(Player p) { return tag(p).getBoolean("trueForm"); }
    public static int ash(Player p) { return tag(p).getInt("ash"); }
    /** 0 none, 1 scale of the dragon, 2 recoil, 3 twin meteor */
    public static int incantation(Player p) { return tag(p).getInt("incantation"); }

    public static boolean spend(Player p, int cost) {
        if (energy(p) < cost) return false;
        tag(p).putInt("energy", energy(p) - cost);
        return true;
    }

    public static long cooldownLeft(Player p, String key) {
        return Math.max(0, tag(p).getCompound("cd").getLong(key) - p.level().getGameTime());
    }

    public static void setCooldown(Player p, String key, int seconds) {
        CompoundTag cd = tag(p).getCompound("cd");
        cd.putLong(key, p.level().getGameTime() + seconds * 20L);
        tag(p).put("cd", cd);
    }
}
