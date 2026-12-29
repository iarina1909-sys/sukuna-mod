package com.reaper;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

@Mod("reaper")
public class ReaperMod {
    public record State(boolean active, int souls, boolean tele, int cooldown) { }
    public record Toggle() { }
    public record Hold(boolean down) { }

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("reaper", "main"), () -> "1", "1"::equals, "1"::equals);

    public ReaperMod() {
        CHANNEL.messageBuilder(State.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> { b.writeBoolean(m.active()); b.writeVarInt(m.souls()); b.writeBoolean(m.tele()); b.writeVarInt(m.cooldown()); })
                .decoder(b -> new State(b.readBoolean(), b.readVarInt(), b.readBoolean(), b.readVarInt()))
                .consumerMainThread((State m, Supplier<NetworkEvent.Context> c) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ReaperClient.accept(m)))
                .add();
        CHANNEL.messageBuilder(Toggle.class, 1, NetworkDirection.PLAY_TO_SERVER)
                .encoder((m, b) -> { })
                .decoder(b -> new Toggle())
                .consumerMainThread((Toggle m, Supplier<NetworkEvent.Context> c) -> {
                    var p = c.get().getSender();
                    if (p != null) ReaperEvents.toggle(p);
                }).add();
        CHANNEL.messageBuilder(Hold.class, 2, NetworkDirection.PLAY_TO_SERVER)
                .encoder((m, b) -> b.writeBoolean(m.down()))
                .decoder(b -> new Hold(b.readBoolean()))
                .consumerMainThread((Hold m, Supplier<NetworkEvent.Context> c) -> {
                    var p = c.get().getSender();
                    if (p != null) ReaperEvents.hold(p, m.down());
                }).add();
    }
}
