package com.sukuna.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sukuna.DomainEntity;
import com.sukuna.SukunaMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Draws the shrine item model, scaled up to building size. */
public class DomainRenderer extends EntityRenderer<DomainEntity> {
    private ItemStack stack;

    public DomainRenderer(EntityRendererProvider.Context ctx) { super(ctx); }

    @Override public ResourceLocation getTextureLocation(DomainEntity e) { return TextureAtlas.LOCATION_BLOCKS; }

    @Override public boolean shouldRender(DomainEntity e, Frustum f, double x, double y, double z) { return true; }

    @Override
    public void render(DomainEntity e, float yaw, float partial, PoseStack ps, MultiBufferSource buf, int light) {
        if (stack == null) stack = new ItemStack(SukunaMod.SHRINE.get());
        float age = e.tickCount + partial;
        float s = e.size() * 1.28F;
        float rise = Mth.clamp(age / 40F, 0, 1);
        rise = 1 - (1 - rise) * (1 - rise) * (1 - rise);
        float sink = 1 - Mth.clamp((e.life() - age) / 30F, 0, 1);
        ps.pushPose();
        ps.translate(0, -(1 - rise) * s * 1.1F - sink * s * 1.1F, 0);
        ps.mulPose(Axis.YP.rotationDegrees(180 - e.getYRot()));
        ps.translate(0, 0.5F * s, 0);
        ps.scale(s, s, s);
        Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.NONE, 15728880,
                OverlayTexture.NO_OVERLAY, ps, buf, e.level(), e.getId());
        ps.popPose();
    }
}
