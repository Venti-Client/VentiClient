package dev.venti.mixin.glow;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.venti.modules.glow.GlowCapture;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.rendertype.RenderType;
//? if >=26.3 {
/*import net.minecraft.client.renderer.texture.UvMapping;
*///?} else {
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
//?}
//? if <26.2 {
/*import net.minecraft.client.model.geom.ModelPart;
*///?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Player Glow: copies the models of an outlined entity (body, armor, cape, worn heads...) as vanilla submits them.
 * Vanilla's own drawing is untouched; nothing is captured for entities vanilla does not submit.
 */
@Mixin(SubmitNodeCollection.class)
public abstract class GlowSubmitNodeCollectionMixin {
   //? if >=26.3 {
   /*@Inject(method = "submitModel", at = @At("HEAD"))
   private void venti$glowModel(
      Model<?> model, Object state, PoseStack poseStack, RenderType renderType, int light, int overlay, int tint, UvMapping uv, int outline, CallbackInfo ci
   ) {
      GlowCapture.model(model, state, poseStack, renderType, uv);
   }
   *///?} else {
   @Inject(method = "submitModel", at = @At("HEAD"))
   private void venti$glowModel(
      Model<?> model,
      Object state,
      PoseStack poseStack,
      RenderType renderType,
      int light,
      int overlay,
      int tint,
      TextureAtlasSprite sprite,
      int outline,
      ModelFeatureRenderer.CrumblingOverlay crumbling,
      CallbackInfo ci
   ) {
      GlowCapture.model(model, state, poseStack, renderType, sprite);
   }
   //?}
   //? if <26.2 {
   /*@Inject(method = "submitModelPart", at = @At("HEAD"))
   private void venti$glowPart(
      ModelPart part,
      PoseStack poseStack,
      RenderType renderType,
      int light,
      int overlay,
      TextureAtlasSprite sprite,
      boolean sheeted,
      boolean foil,
      int tint,
      ModelFeatureRenderer.CrumblingOverlay crumbling,
      int outline,
      CallbackInfo ci
   ) {
      GlowCapture.part(part, poseStack, renderType, sprite);
   }
   *///?}
}
