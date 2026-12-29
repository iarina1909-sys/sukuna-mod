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
    public record State(boolean active, int souls, boolean tele, int cooldown, int puppets, int killer, int voided, int prison) { }
    public record Killer() { }
    public record Pierce(double x, double y, double z, double dx, double dy, double dz) { }
    public record Mini(boolean active, int elapsed, int period, int center, int half, int progress, int strikes) { }
    public record Prison() { }
    public record Cmd(int n) { }
    public record Toggle() { }
    public record Hold(boolean down) { }

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("reaper", "main"), () -> "1", "1"::equals, "1"::equals);

    public ReaperMod() {
        CHANNEL.messageBuilder(State.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> { b.writeBoolean(m.active()); b.writeVarInt(m.souls()); b.writeBoolean(m.tele()); b.writeVarInt(m.cooldown()); b.writeVarInt(m.puppets()); b.writeVarInt(m.killer()); b.writeVarInt(m.voided()); b.writeVarInt(m.prison()); })
                .decoder(b -> new State(b.readBoolean(), b.readVarInt(), b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt()))
                .consumerMainThread((State m, Supplier<NetworkEvent.Context> c) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ReaperClient.accept(m)))
                .add();
        CHANNEL.messageBuilder(Mini.class, 3, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> { b.writeBoolean(m.active()); b.writeVarInt(m.elapsed()); b.writeVarInt(m.period()); b.writeVarInt(m.center());
                    b.writeVarInt(m.half()); b.writeVarInt(m.progress()); b.writeVarInt(m.strikes()); })
                .decoder(b -> new Mini(b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt()))
                .consumerMainThread((Mini m, Supplier<NetworkEvent.Context> c) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ReaperClient.accept(m)))
                .add();
        CHANNEL.messageBuilder(Prison.class, 4, NetworkDirection.PLAY_TO_SERVER)
                .encoder((m, b) -> { })
                .decoder(b -> new Prison())
                .consumerMainThread((Prison m, Supplier<NetworkEvent.Context> c) -> {
                    var p = c.get().getSender();
                    if (p != null) SoulPrison.primary(p);
                }).add();
        CHANNEL.messageBuilder(Cmd.class, 5, NetworkDirection.PLAY_TO_SERVER)
                .encoder((m, b) -> b.writeVarInt(m.n()))
                .decoder(b -> new Cmd(b.readVarInt()))
                .consumerMainThread((Cmd m, Supplier<NetworkEvent.Context> c) -> {
                    var p = c.get().getSender();
                    if (p != null) SoulPrison.command(p, m.n());
                }).add();
        CHANNEL.messageBuilder(Killer.class, 6, NetworkDirection.PLAY_TO_SERVER)
                .encoder((m, b) -> { })
                .decoder(b -> new Killer())
                .consumerMainThread((Killer m, Supplier<NetworkEvent.Context> c) -> {
                    var p = c.get().getSender();
                    if (p != null) SoulKiller.use(p);
                }).add();
        CHANNEL.messageBuilder(Pierce.class, 7, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> { b.writeDouble(m.x()); b.writeDouble(m.y()); b.writeDouble(m.z()); b.writeDouble(m.dx()); b.writeDouble(m.dy()); b.writeDouble(m.dz()); })
                .decoder(b -> new Pierce(b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble()))
                .consumerMainThread((Pierce m, Supplier<NetworkEvent.Context> c) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TentacleRender.add(m)))
                .add();
        ReaperItems.register(net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.get().getModEventBus());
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
