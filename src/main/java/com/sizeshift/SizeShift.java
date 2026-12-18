package com.sizeshift;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.util.ActionResult;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import virtuoel.pehkui.api.ScaleData;
import virtuoel.pehkui.api.ScaleTypes;

/**
 * SizeShift - Phase 1.
 * Adds the /size command. Pehkui does the heavy lifting (hitbox, camera,
 * speed, jump, reach, fitting through tiny gaps).
 */
public class SizeShift implements ModInitializer {
	public static final String MOD_ID = "sizeshift";

	// Smallest and biggest allowed size (1.0 = normal player)
	public static final float MIN_SIZE = 0.02f;
	public static final float MAX_SIZE = 16.0f;

	// How much one "grow" or "shrink" step changes your size
	public static final float STEP = 1.1f;

	@Override
	public void onInitialize() {
		ModEntities.register();
		ScaledBlocks.init();

		PayloadTypeRegistry.playC2S().register(MiningPayload.ID, MiningPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(CrackPayload.ID, CrackPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(MiningPayload.ID,
			(payload, context) -> MiningServer.handle(context.player(), payload));

		// On the client: stop vanilla from breaking blocks our mining system handles
		AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
			if (world.isClient && !player.isSpectator() && MiningLogic.overridesBlock(world, player, pos)) {
				return ActionResult.SUCCESS;
			}
			return ActionResult.PASS;
		});
		// Scaled blocks are broken by holding the button (real break time), not by one hit
		AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) ->
			entity instanceof ScaledBlockEntity ? ActionResult.FAIL : ActionResult.PASS);

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			dispatcher.register(
				CommandManager.literal("size")
					.then(CommandManager.literal("grow")
						.executes(ctx -> multiply(ctx, STEP)))
					.then(CommandManager.literal("shrink")
						.executes(ctx -> multiply(ctx, 1.0f / STEP)))
					.then(CommandManager.literal("reset")
						.executes(ctx -> setSize(ctx, 1.0f)))
					.then(CommandManager.argument("amount", FloatArgumentType.floatArg(MIN_SIZE, MAX_SIZE))
						.executes(ctx -> setSize(ctx, FloatArgumentType.getFloat(ctx, "amount"))))
			);
		});
	}

	private static int multiply(CommandContext<ServerCommandSource> ctx, float factor) throws CommandSyntaxException {
		ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
		ScaleData data = ScaleTypes.BASE.getScaleData(player);
		return apply(player, data, data.getTargetScale() * factor);
	}

	private static int setSize(CommandContext<ServerCommandSource> ctx, float size) throws CommandSyntaxException {
		ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
		ScaleData data = ScaleTypes.BASE.getScaleData(player);
		return apply(player, data, size);
	}

	private static int apply(ServerPlayerEntity player, ScaleData data, float size) {
		float clamped = Math.max(MIN_SIZE, Math.min(MAX_SIZE, size));
		data.setScaleTickDelay(4); // short smooth transition
		data.setTargetScale(clamped);
		player.sendMessage(Text.literal("Size: " + String.format("%.2f", clamped) + "x"), true);
		return 1;
	}
}
