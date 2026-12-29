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
    /** id 0 = switch telekinesis, id 1 = left click while telekinesis is on */
    public record Action(int id) { }
    public record State(boolean active, int souls, boolean tk, boolean holding) { }

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("reaper", "main"), () -> "1", "1"::equals, "1"::equals);

    public ReaperMod() {
        CHANNEL.messageBuilder(Action.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((m, b) -> b.writeVarInt(m.id()))
                .decoder(b -> new Action(b.readVarInt()))
                .consumerMainThread((Action m, Supplier<NetworkEvent.Context> c) -> {
                    var p = c.get().getSender();
                    if (p != null) ReaperEvents.action(p, m.id());
                }).add();
        CHANNEL.messageBuilder(State.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> { b.writeBoolean(m.active()); b.writeVarInt(m.souls()); b.writeBoolean(m.tk()); b.writeBoolean(m.holding()); })
                .decoder(b -> new State(b.readBoolean(), b.readVarInt(), b.readBoolean(), b.readBoolean()))
                .consumerMainThread((State m, Supplier<NetworkEvent.Context> c) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ReaperClient.accept(m)))
                .add();
    }
}
