package com.sukuna.client;

import com.sukuna.Network;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Map;

/** Plain data only, so that common code may call it safely. */
public final class ClientState {
    private static final Map<Integer, Network.State> STATES = new HashMap<>();
    private static final Map<Integer, int[]> ANIMS = new HashMap<>(); // id -> {anim, start tick}
    static int ticks;

    public static boolean isSukuna(int id) {
        Network.State s = STATES.get(id);
        return s != null && s.active();
    }

    static Network.State get(int id) { return STATES.get(id); }

    public static void accept(Network.State s) {
        boolean was = isSukuna(s.entity());
        STATES.put(s.entity(), s);
        var level = Minecraft.getInstance().level;
        if ((was || s.active()) && level != null) {
            Entity e = level.getEntity(s.entity());
            if (e != null) e.refreshDimensions();
        }
    }

    public static void animate(Network.Anim a) {
        ANIMS.put(a.entity(), new int[]{a.anim(), ticks});
        if (a.anim() == 6) DomainFx.startIfNear(a.entity());
    }

    /** {anim id, progress 0..1} or null */
    static float[] anim(int id, float partial) {
        int[] a = ANIMS.get(id);
        if (a == null) return null;
        int length = a[0] == 6 ? 30 : a[0] == 4 ? 28 : a[0] == 7 ? 22 : 12;
        float t = (ticks - a[1] + partial) / length;
        return t > 1 ? null : new float[]{a[0], t};
    }

    static void clear() { STATES.clear(); ANIMS.clear(); }
}
