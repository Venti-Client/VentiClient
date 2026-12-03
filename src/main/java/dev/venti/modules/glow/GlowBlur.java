package dev.venti.modules.glow;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import dev.venti.compat.Gpu;
import java.nio.ByteBuffer;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import org.lwjgl.BufferUtils;

/** Two-pass separable blur at half resolution that spreads the visible part of the Player Glow mask into a halo. */
final class GlowBlur {
   private static final RenderPipeline PIPELINE = Gpu.pipeline("player_glow_spread")
         .shaders(Identifier.withDefaultNamespace("core/screenquad"), Identifier.fromNamespaceAndPath("venti", "core/glow_spread"))
         .sampler("InSampler")
         .uniform("GlowSpread")
         .blend(null)
         .depth(false, false)
         .fullScreen()
         .build();
   private static final int CONFIG_SIZE = 16;
   private static final float TAPS = 6.0F;
   private static final Supplier<String> PASS_LABEL = () -> "Venti player glow spread";
   private TextureTarget across;
   private TextureTarget down;
   private GpuBuffer acrossConfig;
   private GpuBuffer downConfig;
   private GpuBufferSlice acrossSlice;
   private GpuBufferSlice downSlice;
   private ByteBuffer configData;

   static boolean compiled(GpuDevice device) {
      //? if >=26.3 {
      /*return Gpu.compiled(PIPELINE);
      *///?} else {
      return device.precompilePipeline(PIPELINE).isValid();
      //?}
   }

   /** Blurs the visible part of {@code mask}; returns the half-resolution halo (premultiplied colour, coverage). */
   GpuTextureView spread(CommandEncoder encoder, GpuTextureView mask, int width, int height, float reachPx) {
      int halfWidth = Math.max(1, (width + 1) / 2);
      int halfHeight = Math.max(1, (height + 1) / 2);
      if (this.across == null) {
         this.allocate(halfWidth, halfHeight);
      } else if (this.across.width != halfWidth || this.across.height != halfHeight) {
         this.across.resize(halfWidth, halfHeight);
         this.down.resize(halfWidth, halfHeight);
      }

      float step = Math.max(0.75F, reachPx / TAPS);
      this.run(encoder, mask, this.across, this.acrossSlice, step / width, 0.0F, true);
      this.run(encoder, this.across.getColorTextureView(), this.down, this.downSlice, 0.0F, step / height, false);
      return this.down.getColorTextureView();
   }

   private void run(CommandEncoder encoder, GpuTextureView from, TextureTarget into, GpuBufferSlice slice, float du, float dv, boolean threshold) {
      this.configData.putFloat(0, du);
      this.configData.putFloat(4, dv);
      this.configData.putFloat(8, threshold ? 1.0F : 0.0F);
      this.configData.putFloat(12, 0.0F);
      encoder.writeToBuffer(slice, this.configData);
      FilterMode filter = threshold ? FilterMode.NEAREST : FilterMode.LINEAR;
      try (RenderPass pass = Gpu.pass(encoder, PASS_LABEL, into.getColorTextureView(), null)) {
         //? if >=26.3 {
         /*Gpu.setPipeline(pass, PIPELINE);
         pass.setUniform("GlowSpread", slice);
         Gpu.bindTexture(pass, "InSampler", from, RenderSystem.getSamplerCache().getClampToEdge(filter));
         *///?} else {
         pass.setPipeline(PIPELINE);
         pass.setUniform("GlowSpread", slice);
         pass.bindTexture("InSampler", from, RenderSystem.getSamplerCache().getClampToEdge(filter));
         //?}
         Gpu.drawFullScreen(pass);
      }
   }

   private void allocate(int width, int height) {
      GpuDevice device = RenderSystem.getDevice();
      this.across = Gpu.target("Venti player glow across", width, height, false);
      this.down = Gpu.target("Venti player glow down", width, height, false);
      this.acrossConfig = device.createBuffer(() -> "Venti player glow across config", 136, CONFIG_SIZE);
      this.downConfig = device.createBuffer(() -> "Venti player glow down config", 136, CONFIG_SIZE);
      this.acrossSlice = this.acrossConfig.slice();
      this.downSlice = this.downConfig.slice();
      this.configData = BufferUtils.createByteBuffer(CONFIG_SIZE);
   }

   void release() {
      if (this.across != null) {
         this.across.destroyBuffers();
         this.across = null;
      }

      if (this.down != null) {
         this.down.destroyBuffers();
         this.down = null;
      }

      if (this.acrossConfig != null) {
         this.acrossConfig.close();
         this.acrossConfig = null;
      }

      if (this.downConfig != null) {
         this.downConfig.close();
         this.downConfig = null;
      }

      this.acrossSlice = null;
      this.downSlice = null;
      this.configData = null;
   }
}
