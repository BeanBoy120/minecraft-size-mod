package com.sizeshift;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Server -> client: draw a crack (stage 0-9) on a cube. stage -1 = remove the crack. */
public record CrackPayload(double x, double y, double z, float size, int stage) implements CustomPayload {
	public static final CustomPayload.Id<CrackPayload> ID =
		new CustomPayload.Id<>(Identifier.of(SizeShift.MOD_ID, "crack"));

	public static final PacketCodec<RegistryByteBuf, CrackPayload> CODEC = PacketCodec.tuple(
		PacketCodecs.DOUBLE, CrackPayload::x,
		PacketCodecs.DOUBLE, CrackPayload::y,
		PacketCodecs.DOUBLE, CrackPayload::z,
		PacketCodecs.FLOAT, CrackPayload::size,
		PacketCodecs.INTEGER, CrackPayload::stage,
		CrackPayload::new
	);

	@Override
	public CustomPayload.Id<? extends CustomPayload> getId() {
		return ID;
	}
}
