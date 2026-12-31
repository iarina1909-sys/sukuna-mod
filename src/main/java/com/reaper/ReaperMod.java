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
    public record UKey(int kind) { }
    public record UState(boolean ult, int form, int mode, int m1, boolean dragon, boolean inDomain, boolean dmgOn, int c0, int c1, int c2, int c3) { }
    public record UBroadcast(java.util.UUID id, int flags) { }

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
        CHANNEL.messageBuilder(UKey.class, 8, NetworkDirection.PLAY_TO_SERVER)
                .encoder((m, b) -> b.writeVarInt(m.kind()))
                .decoder(b -> new UKey(b.readVarInt()))
                .consumerMainThread((UKey m, Supplier<NetworkEvent.Context> c) -> {
                    var p = c.get().getSender();
                    if (p != null) Ultimate.key(p, m.kind());
                }).add();
        CHANNEL.messageBuilder(UState.class, 9, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> { b.writeBoolean(m.ult()); b.writeVarInt(m.form()); b.writeVarInt(m.mode()); b.writeVarInt(m.m1()); b.writeBoolean(m.dragon()); b.writeBoolean(m.inDomain());
                    b.writeBoolean(m.dmgOn()); b.writeVarInt(m.c0()); b.writeVarInt(m.c1()); b.writeVarInt(m.c2()); b.writeVarInt(m.c3()); })
                .decoder(b -> new UState(b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readBoolean(), b.readBoolean(),
                        b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt()))
                .consumerMainThread((UState m, Supplier<NetworkEvent.Context> c) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> UltClient.accept(m)))
                .add();
        CHANNEL.messageBuilder(UBroadcast.class, 10, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((m, b) -> { b.writeUUID(m.id()); b.writeVarInt(m.flags()); })
                .decoder(b -> new UBroadcast(b.readUUID(), b.readVarInt()))
                .consumerMainThread((UBroadcast m, Supplier<NetworkEvent.Context> c) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> UltClient.accept(m)))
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
