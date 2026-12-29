package com.sukuna.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Sukuna's second pair of arms: ordinary player arms with the player's own skin, a little lower on the torso. */
public final class ExtraArms extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private final PlayerModel<AbstractClientPlayer> extra;

    ExtraArms(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, EntityModelSet set, boolean slim) {
        super(parent);
        this.extra = new PlayerModel<>(set.bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim);
    }

    @Override
    public void render(PoseStack ps, MultiBufferSource buf, int light, AbstractClientPlayer p, float swing, float swingAmount,
                       float partial, float age, float yaw, float pitch) {
        if (!heian(p) || p.isInvisible() || p.isSpectator()) return;
        getParentModel().copyPropertiesTo(extra);
        extra.setupAnim(p, swing, swingAmount, age, yaw, pitch);
        float rx = extra.rightArm.xRot, lx = extra.leftArm.xRot;
        extra.setAllVisible(false);
        extra.rightArm.visible = extra.leftArm.visible = extra.rightSleeve.visible = extra.leftSleeve.visible = true;
        extra.rightArm.y += 5.0F;
        extra.leftArm.y += 5.0F;
        extra.rightArm.xRot = lx - 0.35F; // opposite phase to the upper arms, tilted slightly forward
        extra.leftArm.xRot = rx - 0.35F;
        extra.rightArm.yRot = -0.15F;
        extra.leftArm.yRot = 0.15F;
        extra.rightArm.zRot = 0.18F;
        extra.leftArm.zRot = -0.18F;
        extra.rightSleeve.copyFrom(extra.rightArm);
        extra.leftSleeve.copyFrom(extra.leftArm);
        extra.renderToBuffer(ps, buf.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(p))), light,
                LivingEntityRenderer.getOverlayCoords(p, 0.0F), 1F, 1F, 1F, 1F);
    }

    /** Heian (true) form only. */
    static boolean heian(AbstractClientPlayer p) {
        var s = ClientState.get(p.getId());
        return s != null && s.active() && s.trueForm();
    }

    /** The second face on the right side of the head: only the head is drawn, with a texture that is transparent except that cheek. */
    static final class CheekFace extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        private static final net.minecraft.resources.ResourceLocation TEX = new net.minecraft.resources.ResourceLocation("sukuna", "textures/entity/cheek_face.png");
        private final PlayerModel<AbstractClientPlayer> extra;

        CheekFace(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, EntityModelSet set, boolean slim) {
            super(parent);
            this.extra = new PlayerModel<>(set.bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim);
        }

        @Override
        public void render(PoseStack ps, MultiBufferSource buf, int light, AbstractClientPlayer p, float swing, float swingAmount,
                           float partial, float age, float yaw, float pitch) {
            if (!heian(p) || p.isInvisible() || p.isSpectator()) return;
            getParentModel().copyPropertiesTo(extra);
            extra.setupAnim(p, swing, swingAmount, age, yaw, pitch);
            extra.setAllVisible(false);
            extra.head.visible = true;
            extra.renderToBuffer(ps, buf.getBuffer(RenderType.entityCutoutNoCull(TEX)), light,
                    LivingEntityRenderer.getOverlayCoords(p, 0.0F), 1F, 1F, 1F, 1F);
        }
    }

    @Mod.EventBusSubscriber(modid = "sukuna", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void layers(EntityRenderersEvent.AddLayers e) {
            for (String skin : e.getSkins())
                if (e.getSkin(skin) instanceof PlayerRenderer r) {
                    r.addLayer(new ExtraArms(r, e.getEntityModels(), skin.equals("slim")));
                    r.addLayer(new CheekFace(r, e.getEntityModels(), skin.equals("slim")));
                }
        }
    }
}
