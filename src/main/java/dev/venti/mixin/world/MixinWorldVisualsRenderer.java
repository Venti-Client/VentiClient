package dev.venti.mixin.world;

import dev.venti.modules.world.WorldHooks;
import dev.venti.modules.world.WorldQuads;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Frustum;
//? if <1.21.11
import net.minecraft.client.render.WorldRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
public abstract class MixinWorldVisualsRenderer {
   //? if >=1.21.11 {
   @ModifyArg(
      method = "render",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/debug/DebugRenderer;render(Lnet/minecraft/client/render/Frustum;DDDF)V"),
      index = 0
   )
   private Frustum venti$worldVisuals(Frustum frustum) {
      MinecraftClient mc = MinecraftClient.getInstance();
      WorldQuads.beginFrame(mc.gameRenderer.getCamera().getCameraPos());
      WorldHooks.render3D(mc.getRenderTickCounter().getTickProgress(false));
      return frustum;
   }
   //?} elif >=1.21.9 {
   /*   @Inject(
      method = "render",
      at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/util/profiler/Profiler;swap(Ljava/lang/String;)V", args = "ldc=setupFrameGraph")
   )
   *///?} else {
   /*   @Inject(
      method = "render",
      at = @At(value = "NEW", target = "()Lnet/minecraft/client/render/FrameGraphBuilder;")
   )
   *///?}
   //? if <1.21.11 {
   /*private void venti$worldVisuals(
      CallbackInfo ci, @Local(argsOnly = true) Camera camera, @Local(argsOnly = true, ordinal = 1) Matrix4f projection
   ) {
      MinecraftClient mc = MinecraftClient.getInstance();
      WorldQuads.beginFrame(mc.gameRenderer.getCamera().getCameraPos());
      WorldQuads.beginLines(camera, projection);
      WorldHooks.render3D(mc.getRenderTickCounter().getTickProgress(false));
   }
   *///?}

   @Inject(method = "render", at = @At("TAIL"))
   private void venti$worldVisualsQuads(
      CallbackInfo ci, @Local(argsOnly = true, ordinal = 0) Matrix4f viewRotation, @Local(argsOnly = true, ordinal = 1) Matrix4f projection
   ) {
      WorldQuads.render(viewRotation, projection);
   }
}
