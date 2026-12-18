package com.sizeshift;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/** Client -> server, sent every tick while you hold the attack button on a "special" target. */
public record MiningPayload(int kind, BlockPos pos, int entityId, double hx, double hy, double hz) implements CustomPayload {
	public static final int STOP = 0;
	public static final int BLOCK = 1;
	public static final int ENTITY = 2;

	public static final CustomPayload.Id<MiningPayload> ID =
		new CustomPayload.Id<>(Identifier.of(SizeShift.MOD_ID, "mining"));

	public static final PacketCodec<RegistryByteBuf, MiningPayload> CODEC = PacketCodec.tuple(
		PacketCodecs.INTEGER, MiningPayload::kind,
		BlockPos.PACKET_CODEC, MiningPayload::pos,
		PacketCodecs.INTEGER, MiningPayload::entityId,
		PacketCodecs.DOUBLE, MiningPayload::hx,
		PacketCodecs.DOUBLE, MiningPayload::hy,
		PacketCodecs.DOUBLE, MiningPayload::hz,
		MiningPayload::new
	);

	@Override
	public CustomPayload.Id<? extends CustomPayload> getId() {
		return ID;
	}
}
