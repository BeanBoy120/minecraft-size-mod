package com.sizeshift;

import net.minecraft.client.render.model.ModelLoader;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.EmptyBlockView;
import org.joml.Matrix4f;

/** Client side: sends mining ticks, draws the custom outline and the crack animation. */
public final class MiningClient {
	private MiningClient() {
	}

	private static boolean sending = false;
	private static MiningLogic.Cube crack = null;
	private static int crackStage = -1;

	public static void init() {
		ClientPlayNetworking.registerGlobalReceiver(CrackPayload.ID, (payload, context) -> {
			if (payload.stage() < 0) {
				crack = null;
				crackStage = -1;
			} else {
				crack = new MiningLogic.Cube(payload.x(), payload.y(), payload.z(), payload.size());
				crackStage = payload.stage();
			}
		});

		// Hide the normal 1x1x1 outline when we draw our own
		WorldRenderEvents.BLOCK_OUTLINE.register((ctx, outlineCtx) -> {
			MiningLogic.Target t = fromCrosshair(MinecraftClient.getInstance());
			return !(t != null && t.pos() != null);
		});

		WorldRenderEvents.AFTER_ENTITIES.register(MiningClient::render);
		ClientTickEvents.END_CLIENT_TICK.register(MiningClient::tick);
	}

	public static MiningLogic.Target fromCrosshair(MinecraftClient client) {
		if (client.player == null || client.world == null || client.player.isSpectator()) {
			return null;
		}
		HitResult hr = client.crosshairTarget;
		if (hr == null) {
			return null;
		}
		if (hr instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK) {
			return MiningLogic.compute(client.world, client.player, b.getBlockPos(), null, b.getPos());
		}
		if (hr instanceof EntityHitResult e && e.getEntity() instanceof ScaledBlockEntity se) {
			return MiningLogic.compute(client.world, client.player, null, se, e.getPos());
		}
		return null;
	}

	private static void tick(MinecraftClient client) {
		boolean want = client.player != null && client.world != null
			&& client.currentScreen == null && client.options.attackKey.isPressed();
		MiningLogic.Target t = want ? fromCrosshair(client) : null;

		if (t != null) {
			Vec3d hit = client.crosshairTarget.getPos();
			if (t.pos() != null) {
				ClientPlayNetworking.send(new MiningPayload(MiningPayload.BLOCK, t.pos(), 0, hit.x, hit.y, hit.z));
			} else {
				ClientPlayNetworking.send(new MiningPayload(MiningPayload.ENTITY, BlockPos.ORIGIN, t.entity().getId(), hit.x, hit.y, hit.z));
			}
			sending = true;
			client.player.swingHand(Hand.MAIN_HAND);
		} else if (sending) {
			ClientPlayNetworking.send(new MiningPayload(MiningPayload.STOP, BlockPos.ORIGIN, 0, 0, 0, 0));
			sending = false;
			crack = null;
			crackStage = -1;
		}
	}

	// ---------------------------------------------------------------- rendering

	private static void render(WorldRenderContext ctx) {
		MinecraftClient client = MinecraftClient.getInstance();
		VertexConsumerProvider consumers = ctx.consumers();
		MatrixStack ms = ctx.matrixStack();
		if (client.player == null || consumers == null || ms == null) {
			return;
		}
		Vec3d cam = ctx.camera().getPos();
		ms.push();
		ms.translate(-cam.x, -cam.y, -cam.z);

		MiningLogic.Target t = fromCrosshair(client);
		if (t != null) {
			drawOutline(ms, consumers, t);
		}
		if (crack != null && crackStage >= 0) {
			drawCrack(ms, consumers, crack, crackStage);
		}

		ms.pop();
	}

	private static void drawOutline(MatrixStack ms, VertexConsumerProvider consumers, MiningLogic.Target t) {
		VertexConsumer lines = consumers.getBuffer(RenderLayer.getLines());
		MiningLogic.Cube c = t.cube();

		if (t.kind() == MiningLogic.Kind.ENTITY_WHOLE) {
			// Use the block's real outline shape, scaled down/up to the block's size
			VoxelShape shape = t.state().getOutlineShape(EmptyBlockView.INSTANCE, BlockPos.ORIGIN);
			double s = c.size();
			if (shape.isEmpty()) {
				WorldRenderer.drawBox(ms, lines, c.box().expand(0.002), 0.0f, 0.0f, 0.0f, 0.5f);
			} else {
				for (Box b : shape.getBoundingBoxes()) {
					Box scaled = new Box(
						c.x() + b.minX * s, c.y() + b.minY * s, c.z() + b.minZ * s,
						c.x() + b.maxX * s, c.y() + b.maxY * s, c.z() + b.maxZ * s);
					WorldRenderer.drawBox(ms, lines, scaled.expand(0.002), 0.0f, 0.0f, 0.0f, 0.5f);
				}
			}
		} else {
			WorldRenderer.drawBox(ms, lines, c.box().expand(0.002), 0.0f, 0.0f, 0.0f, 0.5f);
		}

		if (consumers instanceof VertexConsumerProvider.Immediate imm) {
			imm.draw(RenderLayer.getLines());
		}
	}

	private static void drawCrack(MatrixStack ms, VertexConsumerProvider consumers, MiningLogic.Cube c, int stage) {
RenderLayer layer = ModelLoader.BLOCK_DESTRUCTION_RENDER_LAYERS.get(Math.max(0, Math.min(9, stage)));		VertexConsumer vc = consumers.getBuffer(layer);
		MatrixStack.Entry e = ms.peek();
		Matrix4f m = e.getPositionMatrix();

		double g = 0.003;
		double x0 = c.x() - g;
		double y0 = c.y() - g;
		double z0 = c.z() - g;
		double x1 = c.x() + c.size() + g;
		double y1 = c.y() + c.size() + g;
		double z1 = c.z() + c.size() + g;

		// bottom
		vtx(vc, e, m, x0, y0, z0, 0, 0, 0, -1, 0);
		vtx(vc, e, m, x1, y0, z0, 1, 0, 0, -1, 0);
		vtx(vc, e, m, x1, y0, z1, 1, 1, 0, -1, 0);
		vtx(vc, e, m, x0, y0, z1, 0, 1, 0, -1, 0);
		// top
		vtx(vc, e, m, x0, y1, z0, 0, 0, 0, 1, 0);
		vtx(vc, e, m, x0, y1, z1, 1, 0, 0, 1, 0);
		vtx(vc, e, m, x1, y1, z1, 1, 1, 0, 1, 0);
		vtx(vc, e, m, x1, y1, z0, 0, 1, 0, 1, 0);
		// north (-Z)
		vtx(vc, e, m, x1, y0, z0, 0, 0, 0, 0, -1);
		vtx(vc, e, m, x0, y0, z0, 1, 0, 0, 0, -1);
		vtx(vc, e, m, x0, y1, z0, 1, 1, 0, 0, -1);
		vtx(vc, e, m, x1, y1, z0, 0, 1, 0, 0, -1);
		// south (+Z)
		vtx(vc, e, m, x0, y0, z1, 0, 0, 0, 0, 1);
		vtx(vc, e, m, x1, y0, z1, 1, 0, 0, 0, 1);
		vtx(vc, e, m, x1, y1, z1, 1, 1, 0, 0, 1);
		vtx(vc, e, m, x0, y1, z1, 0, 1, 0, 0, 1);
		// west (-X)
		vtx(vc, e, m, x0, y0, z0, 0, 0, -1, 0, 0);
		vtx(vc, e, m, x0, y0, z1, 1, 0, -1, 0, 0);
		vtx(vc, e, m, x0, y1, z1, 1, 1, -1, 0, 0);
		vtx(vc, e, m, x0, y1, z0, 0, 1, -1, 0, 0);
		// east (+X)
		vtx(vc, e, m, x1, y0, z1, 0, 0, 1, 0, 0);
		vtx(vc, e, m, x1, y0, z0, 1, 0, 1, 0, 0);
		vtx(vc, e, m, x1, y1, z0, 1, 1, 1, 0, 0);
		vtx(vc, e, m, x1, y1, z1, 0, 1, 1, 0, 0);

		if (consumers instanceof VertexConsumerProvider.Immediate imm) {
			imm.draw(layer);
		}
	}

	private static void vtx(VertexConsumer vc, MatrixStack.Entry e, Matrix4f m,
							double x, double y, double z, float u, float v, float nx, float ny, float nz) {
		vc.vertex(m, (float) x, (float) y, (float) z)
			.color(255, 255, 255, 255)
			.texture(u, v)
			.overlay(OverlayTexture.DEFAULT_UV)
			.light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
			.normal(e, nx, ny, nz);
	}
}
