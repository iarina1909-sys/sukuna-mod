package com.reaper;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Client side of the ultimate form: keys, HUD and the layered hearts. */
public final class UltClient {
    static boolean ult, dragon, inDomain, dmgOn = true;
    static int form = 1, mode, m1;
    static final int[] CD = new int[4];
    static final Map<UUID, Integer> FLAGS = new ConcurrentHashMap<>();

    static void accept(ReaperMod.UState s) {
        ult = s.ult(); form = s.form(); mode = s.mode(); m1 = s.m1(); dragon = s.dragon(); inDomain = s.inDomain(); dmgOn = s.dmgOn();
        CD[0] = s.c0(); CD[1] = s.c1(); CD[2] = s.c2(); CD[3] = s.c3();
    }

    static void accept(ReaperMod.UBroadcast b) {
        if (b.flags() == 0) FLAGS.remove(b.id()); else FLAGS.put(b.id(), b.flags());
    }

    static int flags(UUID id) { return FLAGS.getOrDefault(id, 0); }

    // ------------------------------------------------------------------ keys
    private static void send(int kind) { ReaperMod.CHANNEL.sendToServer(new ReaperMod.UKey(kind)); }

    /** Returns true when the key was used by the ultimate form. */
    static boolean key(int key, int scan) {
        Minecraft mc = Minecraft.getInstance();
        boolean shift = Screen.hasShiftDown();
        if (shift && mc.options.keyLoadHotbarActivator.matches(key, scan)) { send(6); return true; }
        if (!shift && mc.options.keySaveHotbarActivator.matches(key, scan)) { send(5); return true; }
        KeyMapping pr = ReaperClient.primary(), se = ReaperClient.secondary();
        if (pr != null && pr.matches(key, scan)) { primary(mc, shift); return true; }
        if (se != null && se.matches(key, scan)) { send(shift ? 3 : 2); return true; }
        return false;
    }

    static void mouse(int button) {
        Minecraft mc = Minecraft.getInstance();
        boolean shift = Screen.hasShiftDown();
        if (button == 2) { // middle button: World Menu (WORLD mode) or domain damage on/off
            if (ult && form == 2 && !dragon) mc.setScreen(new WorldMenu()); else send(4);
            return;
        }
        KeyMapping pr = ReaperClient.primary(), se = ReaperClient.secondary();
        if (pr != null && pr.matchesMouse(button)) primary(mc, shift);
        else if (se != null && se.matchesMouse(button)) send(shift ? 3 : 2);
    }

    private static void primary(Minecraft mc, boolean shift) {
        if (ReaperClient.miniOn) { ReaperMod.CHANNEL.sendToServer(new ReaperMod.Prison()); return; } // the capture mini-game
        if (shift && form == 1 && mode == 0 && !dragon) mc.setScreen(new CreatorMenu());
        else send(shift ? 1 : 0);
    }

    @Mod.EventBusSubscriber(modid = "reaper", value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            for (int i = 0; i < 4; i++) if (CD[i] > 0) CD[i]--;
        }

        /** Replaces the vanilla hearts: red, then orange, then yellow, so 30 hearts fit in one row. */
        @SubscribeEvent
        public static void hearts(RenderGuiOverlayEvent.Pre e) {
            if (!ult || !e.getOverlay().id().equals(VanillaGuiOverlay.PLAYER_HEALTH.id())) return;
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p == null || mc.options.hideGui || !(mc.gui instanceof ForgeGui gui) || mc.gameMode == null || !mc.gameMode.canHurtPlayer()) return;
            e.setCanceled(true);
            GuiGraphics g = e.getGuiGraphics();
            int left = e.getWindow().getGuiScaledWidth() / 2 - 91, top = e.getWindow().getGuiScaledHeight() - gui.leftHeight;
            drawRow(g, left, top, (int) Math.ceil(p.getHealth()), true);
            gui.leftHeight += 10;
            int ab = (int) Math.ceil(p.getAbsorptionAmount());
            if (ab > 0) {
                drawRow(g, left, top - 10, Math.min(20, ab), false);
                gui.leftHeight += 10;
            }
        }
    }

    private static final int[] LAYER = {0xFFE02828, 0xFFFF8A00, 0xFFFFD400, 0xFF40E0FF};
    private static final String[] MASK = {
            ".XX...XX.", "XXXX.XXXX", "XXXXXXXXX", "XXXXXXXXX", "XXXXXXXXX", ".XXXXXXX.", "..XXXXX..", "...XXX...", "....X...."};

    private static void heart(GuiGraphics g, int x, int y, int color, boolean half) {
        for (int r = 0; r < 9; r++) {
            String row = MASK[r];
            int c = 0;
            while (c < 9) {
                if (row.charAt(c) != 'X' || (half && c > 4)) { c++; continue; }
                int s = c;
                while (c < 9 && row.charAt(c) == 'X' && !(half && c > 4)) c++;
                g.fill(x + s, y + r, x + c, y + r + 1, color);
            }
        }
    }

    private static void drawRow(GuiGraphics g, int left, int top, int hp, boolean layered) {
        for (int i = 0; i < 10; i++) {
            int x = left + i * 8;
            for (int[] o : new int[][]{{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) heart(g, x + o[0], top + o[1], 0xFF000000, false);
            heart(g, x, top, layered ? 0xFF3A0808 : 0xFF3A3008, false);
            if (!layered) {
                int v = Math.max(0, Math.min(2, hp - 2 * i));
                if (v > 0) heart(g, x, top, 0xFFE8C020, v == 1);
                continue;
            }
            for (int k = 0; k < 4; k++) {
                int v = Math.max(0, Math.min(2, hp - 20 * k - 2 * i));
                if (v > 0) heart(g, x, top, LAYER[k], v == 1);
            }
        }
    }

    // ------------------------------------------------------------------ HUD
    private static String cd(int ticks) { return ticks > 0 ? "  [" + (ticks / 20 + 1) + " s]" : ""; }

    static void hud(GuiGraphics g, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        String pk = ReaperClient.keyName(ReaperClient.primary()), sk = ReaperClient.keyName(ReaperClient.secondary());
        String load = ReaperClient.keyName(mc.options.keyLoadHotbarActivator), save = ReaperClient.keyName(mc.options.keySaveHotbarActivator);
        int y = height - 44;
        g.drawString(mc.font, (form == 2 ? "VOID SOVEREIGN" : "MONARCH OF DEATH") + (dragon ? "   DRAGON FORM" : ""), 8, y, form == 2 ? 0x60E0FF : 0xC080FF);
        if (dragon) {
            g.drawString(mc.font, "M1 claws  [" + pk + "] breath  Shift+[" + pk + "] tail  [" + sk + "] bite  Shift+[" + sk + "] human form", 8, y - 11, 0xFFFFFF);
            return;
        }
        String m1s = m1 == 1 ? "telekinesis" : m1 == 2 ? "dragon claws" : "normal";
        g.drawString(mc.font, "M1: " + m1s + "   Shift+[" + load + "] switches (free)", 8, y - 11, 0x7FFFE8);
        if (form == 2 && mode == 0) {
            g.drawString(mc.font, "VOID   [" + save + "] switch mode   Middle mouse: Domain and puppets", 8, y - 22, 0x60E0FF);
            g.drawString(mc.font, "[" + pk + "] Void Rift (800)" + cd(CD[0]), 8, y - 33, CD[0] > 0 ? 0xFF8080 : 0x999999);
            g.drawString(mc.font, "Shift+[" + pk + "] Shadow Step (300)" + cd(CD[1]), 8, y - 44, CD[1] > 0 ? 0xFF8080 : 0x999999);
            g.drawString(mc.font, "[" + sk + "] Eclipse (1500)" + cd(CD[2]), 8, y - 55, CD[2] > 0 ? 0xFF8080 : 0x999999);
            g.drawString(mc.font, "Shift+[" + sk + "] Reaping Strike (1000)" + cd(CD[3]), 8, y - 66, CD[3] > 0 ? 0xFF8080 : 0x999999);
        } else if (form == 2) {
            g.drawString(mc.font, "WORLD   [" + save + "] switch mode", 8, y - 22, 0x70FF90);
            g.drawString(mc.font, "[" + pk + "] Gravity Collapse (700)" + cd(CD[0]), 8, y - 33, CD[0] > 0 ? 0xFF8080 : 0x999999);
            g.drawString(mc.font, "Shift+[" + pk + "] Realm Slice (900)" + cd(CD[1]), 8, y - 44, CD[1] > 0 ? 0xFF8080 : 0x999999);
            g.drawString(mc.font, "[" + sk + "] Cataclysm (1500)" + cd(CD[2]), 8, y - 55, CD[2] > 0 ? 0xFF8080 : 0x999999);
            g.drawString(mc.font, "Shift+[" + sk + "] World Reset (1500)" + cd(CD[3]), 8, y - 66, CD[3] > 0 ? 0xFF8080 : 0x999999);
            g.drawString(mc.font, "Middle mouse: World Menu (3 pages: world, domain, puppets)", 8, y - 77, 0x70FF90);
        } else if (mode == 0) {
            g.drawString(mc.font, "CREATOR   [" + save + "] switch mode", 8, y - 22, 0xFFD060);
            g.drawString(mc.font, "[" + pk + "] Creator Blocks (100)" + cd(CD[0]), 8, y - 33, CD[0] > 0 ? 0xFF8080 : 0x999999);
            g.drawString(mc.font, "Shift+[" + pk + "] Creator Menu (4 pages)" + cd(CD[1]), 8, y - 44, CD[1] > 0 ? 0xFF8080 : 0x999999);
            g.drawString(mc.font, "[" + sk + "] Creation Multiverse (600)" + cd(CD[2]), 8, y - 55, CD[2] > 0 ? 0xFF8080 : 0x999999);
            g.drawString(mc.font, "Shift+[" + sk + "] My Mistake (300)" + cd(CD[3]), 8, y - 66, CD[3] > 0 ? 0xFF8080 : 0x999999);
        } else {
            g.drawString(mc.font, "DESTRUCTIVE / DEATH   [" + save + "] switch mode", 8, y - 22, 0xFF6060);
            g.drawString(mc.font, "[" + pk + "] " + (inDomain ? "Leave the domain (free)" : "Domain Expansion: Infinity Shrine (1000)") + cd(CD[0]), 8, y - 33, CD[0] > 0 ? 0xFF8080 : 0x999999);
            g.drawString(mc.font, "Shift+[" + pk + "] World Destruction (1250)" + cd(CD[1]), 8, y - 44, CD[1] > 0 ? 0xFF8080 : 0x999999);
            g.drawString(mc.font, "[" + sk + "] Dragon Return (4000)" + cd(CD[2]), 8, y - 55, CD[2] > 0 ? 0xFF8080 : 0x999999);
            if (inDomain) g.drawString(mc.font, "Middle mouse: domain damage " + (dmgOn ? "ON" : "OFF"), 8, y - 66, 0xC080FF);
        }
    }
}
