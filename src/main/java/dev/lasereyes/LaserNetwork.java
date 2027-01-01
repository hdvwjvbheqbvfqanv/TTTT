package dev.lasereyes;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.minecraft.server.level.ServerPlayer;

public final class LaserNetwork {
    private LaserNetwork() {}

    public record ModePayload(int mode) implements CustomPacketPayload {
        public static final Type<ModePayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(LaserEyes.MOD_ID, "mode"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ModePayload> STREAM_CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, ModePayload::mode, ModePayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(LaserNetwork::registerPayloads);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(ModePayload.TYPE, ModePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        LaserServer.setMode(player, payload.mode());
                    }
                }));
    }
}
