package dev.venti.modules.view;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import dev.venti.compat.Gpu;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.texture.AbstractTexture;

@Environment(EnvType.CLIENT)
final class CrosshairTexture extends AbstractTexture {
   CrosshairTexture(String label, int width, int height, int[] argb) {
      GpuDevice device = RenderSystem.getDevice();
      this.texture = Gpu.texture(() -> label, 5, false, width, height, 1);
      this.textureView = device.createTextureView(this.texture);
      try (NativeImage image = new NativeImage(width, height, false)) {
         for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
               image.setPixel(x, y, argb[y * width + x]);
            }
         }

         Gpu.write(device.createCommandEncoder(), this.texture, image, 0, 0, 0);
      }

      this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
   }
}
