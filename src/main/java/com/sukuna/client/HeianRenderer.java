package com.sukuna.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** The Heian Sukuna body: pink hair, four eyes, markings, kimono and a second pair of arms. */
public class HeianRenderer extends PlayerRenderer {
    static final ResourceLocation TEX = new ResourceLocation("sukuna", "textures/entity/heian.png");

    public HeianRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, false);
        addLayer(new LowerArms(this, ctx.getModelSet()));
    }

    @Override
    public ResourceLocation getTextureLocation(AbstractClientPlayer p) { return TEX; }

    /** Draws the second pair of arms a little lower on the torso, angled outward. */
    static class LowerArms extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        private final PlayerModel<AbstractClientPlayer> extra;

        LowerArms(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, EntityModelSet set) {
            super(parent);
            this.extra = new PlayerModel<>(set.bakeLayer(ModelLayers.PLAYER), false);
        }

        @Override
        public void render(PoseStack ps, MultiBufferSource buf, int light, AbstractClientPlayer p, float swing, float swingAmount,
                           float partial, float age, float yaw, float pitch) {
            if (p.isInvisible() || p.isSpectator()) return;
            getParentModel().copyPropertiesTo(extra);
            extra.setupAnim(p, swing, swingAmount, age, yaw, pitch);
            extra.setAllVisible(false);
            extra.rightArm.visible = extra.leftArm.visible = extra.rightSleeve.visible = extra.leftSleeve.visible = true;
            float wave = Mth.cos(swing * 0.6662F) * 0.8F * swingAmount;
            float idle = Mth.sin(age * 0.067F) * 0.04F;
            extra.rightArm.y += 5.0F;
            extra.leftArm.y += 5.0F;
            extra.rightArm.xRot = -0.55F - wave + idle;
            extra.leftArm.xRot = -0.55F + wave - idle;
            extra.rightArm.yRot = -0.25F;
            extra.leftArm.yRot = 0.25F;
            extra.rightArm.zRot = 0.35F;
            extra.leftArm.zRot = -0.35F;
            extra.rightSleeve.copyFrom(extra.rightArm);
            extra.leftSleeve.copyFrom(extra.leftArm);
            extra.renderToBuffer(ps, buf.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(p))), light,
                    LivingEntityRenderer.getOverlayCoords(p, 0.0F), 1F, 1F, 1F, 1F);
        }
    }
}
