package net.tejty.gamediscs.networking.packet;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.tejty.gamediscs.GameDiscsMod;
import net.tejty.gamediscs.block.entity.LightArcadeBlockEntity;
import org.jetbrains.annotations.NotNull;

public record LightArcadeSyncPacket(BlockPos machinePos, CompoundTag data) implements CustomPacketPayload {
    public static final Type<LightArcadeSyncPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(GameDiscsMod.MOD_ID, "light_arcade_sync")
    );

    public static final StreamCodec<FriendlyByteBuf, LightArcadeSyncPacket> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, LightArcadeSyncPacket::machinePos,
            ByteBufCodecs.COMPOUND_TAG, LightArcadeSyncPacket::data,
            LightArcadeSyncPacket::new
    );

    public static void handle(LightArcadeSyncPacket payload, @NotNull IPayloadContext context) {
        context.enqueueWork(() -> {
            ClientLevel level = Minecraft.getInstance().level;
            if (level == null || !level.isLoaded(payload.machinePos())) {
                return;
            }

            if (level.getBlockEntity(payload.machinePos()) instanceof LightArcadeBlockEntity arcade) {
                arcade.applyClientData(payload.data(), level.registryAccess());
            }
        });
    }

    @Override
    public @NotNull Type<LightArcadeSyncPacket> type() {
        return TYPE;
    }
}
