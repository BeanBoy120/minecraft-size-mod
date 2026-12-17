package com.sizeshift;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

public class ScaledBlockRenderer extends EntityRenderer<ScaledBlockEntity> {
	public ScaledBlockRenderer(EntityRendererFactory.Context context) {
		super(context);
	}

	@Override
	public void render(ScaledBlockEntity entity, float yaw, float tickDelta, MatrixStack matrices,
					   VertexConsumerProvider vertexConsumers, int light) {
		matrices.push();
		float s = entity.getSize();
		matrices.scale(s, s, s);
		matrices.translate(-0.5, 0.0, -0.5);
		MinecraftClient.getInstance().getBlockRenderManager().renderBlockAsEntity(
			entity.getBlockState(), matrices, vertexConsumers, light, OverlayTexture.DEFAULT_UV);
		matrices.pop();
		super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
	}

	@Override
	public Identifier getTexture(ScaledBlockEntity entity) {
		return SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
	}
}
