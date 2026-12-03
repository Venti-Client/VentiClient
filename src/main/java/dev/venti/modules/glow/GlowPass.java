package dev.venti.modules.glow;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import dev.venti.compat.Gpu;
import dev.venti.compat.Mc;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.ByteBuffer;
import java.util.function.Supplier;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
//? if >=26.2 {
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
//?} else {
/*import net.minecraft.client.renderer.PerspectiveProjectionMatrixBuffer;
*///?}
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Draws Player Glow's outlines.
 *
 * <ol>
 *   <li>Mask: every captured model is drawn into an off-screen target that uses the main depth buffer (test only,
 *       no writes). The depth-tested draw writes the entity's colour (RGB) where the model is visible; a second,
 *       untested draw writes alpha over the whole silhouette.</li>
 *   <li>Halo: the visible part is blurred at half resolution.</li>
 *   <li>Outline: a full-screen pass draws a crisp band (and the halo) around the visible part only, never on a
 *       pixel where the mask says the model is, visible or hidden.</li>
 * </ol>
 * The result: a model fully behind a wall leaves no visible pixels, so it gets no outline at all.
 */
final class GlowPass {
   private static final Logger LOGGER = LoggerFactory.getLogger("Venti");
   private static final RenderPipeline VISIBLE = maskPipeline("player_glow_mask", "core/glow_mask", true);
   private static final RenderPipeline SILHOUETTE = maskPipeline("player_glow_silhouette", "core/glow_hidden", false);
   private static final RenderPipeline OUTLINE = Gpu.pipeline("player_glow")
         .shaders(Identifier.withDefaultNamespace("core/screenquad"), Identifier.fromNamespaceAndPath("venti", "core/player_glow"))
         .sampler("MaskSampler")
         .sampler("HaloSampler")
         .uniform("PlayerGlowConfig")
         .blend(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA)
         .colorOnly()
         .depth(false, false)
         .fullScreen()
         .build();
   private static final Supplier<String> MASK_LABEL = () -> "Venti player glow mask";
   private static final Supplier<String> OUTLINE_LABEL = () -> "Venti player glow";
   private static final int CONFIG_SIZE = 16;
   private static final int MAX_RADIUS = 9;
   private static final MethodHandle SHADER_PACK_IN_USE = irisProbe();
   private static final Vector4f WHITE = new Vector4f(1.0F, 1.0F, 1.0F, 1.0F);
   private static final Vector3f NO_OFFSET = new Vector3f();
   private static final Matrix4f NO_TEXTURE_MATRIX = new Matrix4f();
   private static TextureTarget mask;
   private static GlowBlur blur;
   private static GpuBuffer config;
   private static GpuBufferSlice configSlice;
   private static ByteBuffer configData;
   private static ByteBufferBuilder bytes;
   private static boolean[] drawn = new boolean[64];
   //? if >=26.2 {
   private static ProjectionMatrixBuffer projectionBuffer;
   //?} else {
   /*private static PerspectiveProjectionMatrixBuffer projectionBuffer;
   *///?}
   private static boolean invalidShaderLogged;

   private GlowPass() {
   }

   private static RenderPipeline maskPipeline(String name, String fragment, boolean visible) {
      return Gpu.pipeline(name)
         .shaders(Identifier.fromNamespaceAndPath("venti", "core/glow_mask"), Identifier.fromNamespaceAndPath("venti", fragment))
         .matrices()
         .sampler("Sampler0")
         .blend(null)
         .writes(visible, !visible)
         .depth(visible, false)
         .cull(false)
         .vertices(DefaultVertexFormat.POSITION_TEX_COLOR, Gpu.Topology.QUADS)
         .build();
   }

   static void render(Matrix4f viewRotation, Matrix4f projection, float widthPx, float softness, float reachPx) {
      int count = GlowCapture.count();
      if (count == 0) {
         return;
      }

      RenderTarget main = Mc.mainTarget();
      //? if >=26.3 {
      /*if (Mc.panoramic()
      *///?} else {
      if (RenderSystem.outputColorTextureOverride != null
         || Mc.panoramic()
      //?}
         || main.getColorTexture() == null
         || main.getDepthTexture() == null
         || main.width <= 0
         || main.height <= 0
         || shaderPackInUse()
         || !shadersReady(RenderSystem.getDevice())) {
         return;
      }

      if (mask == null) {
         allocate(main.width, main.height);
      } else if (mask.width != main.width || mask.height != main.height) {
         mask.resize(main.width, main.height);
      }

      CommandEncoder encoder = Gpu.encoder();
      Gpu.clearColorAndDepth(encoder, mask.getColorTexture(), mask.getDepthTexture());
      if (projectionBuffer == null) {
         //? if >=26.2 {
         projectionBuffer = new ProjectionMatrixBuffer("venti player glow");
         //?} else {
         /*projectionBuffer = new PerspectiveProjectionMatrixBuffer("venti player glow");
         *///?}
      }

      RenderSystem.backupProjectionMatrix();
      RenderSystem.setProjectionMatrix(projectionBuffer.getBuffer(projection), ProjectionType.PERSPECTIVE);
      try {
         GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(viewRotation, WHITE, NO_OFFSET, NO_TEXTURE_MATRIX);
         drawMask(encoder, main, transforms, count);
      } finally {
         RenderSystem.restoreProjectionMatrix();
      }

      GpuTextureView halo = blur.spread(encoder, mask.getColorTextureView(), mask.width, mask.height, reachPx);
      configData.putFloat(0, widthPx);
      configData.putFloat(4, softness);
      configData.putFloat(8, Math.min(MAX_RADIUS, (float)Math.ceil(widthPx + 0.5F)));
      configData.putFloat(12, 0.0F);
      encoder.writeToBuffer(configSlice, configData);
      try (RenderPass pass = Gpu.pass(encoder, OUTLINE_LABEL, main.getColorTextureView(), null)) {
         //? if >=26.3 {
         /*Gpu.setPipeline(pass, OUTLINE);
         pass.setUniform("PlayerGlowConfig", configSlice);
         Gpu.bindTexture(pass, "MaskSampler", mask.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
         Gpu.bindTexture(pass, "HaloSampler", halo, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
         *///?} else {
         pass.setPipeline(OUTLINE);
         pass.setUniform("PlayerGlowConfig", configSlice);
         pass.bindTexture("MaskSampler", mask.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
         pass.bindTexture("HaloSampler", halo, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
         //?}
         Gpu.drawFullScreen(pass);
      }
   }

   /** One mesh and one pass per texture: the untested silhouette (alpha), then the depth-tested visible part (colour). */
   private static void drawMask(CommandEncoder encoder, RenderTarget main, GpuBufferSlice transforms, int count) {
      if (drawn.length < count) {
         drawn = new boolean[Math.max(count, drawn.length * 2)];
      }

      for (int i = 0; i < count; i++) {
         drawn[i] = false;
      }

      Minecraft mc = Minecraft.getInstance();
      for (int first = 0; first < count; first++) {
         if (drawn[first]) {
            continue;
         }

         Identifier texture = GlowCapture.entry(first).texture;
         BufferBuilder builder = Gpu.builder(bytes, DefaultVertexFormat.POSITION_TEX_COLOR, Gpu.Topology.QUADS);
         for (int i = first; i < count; i++) {
            GlowCapture.Entry e = GlowCapture.entry(i);
            if (!drawn[i] && e.texture.equals(texture)) {
               drawn[i] = true;
               try {
                  e.render(builder);
               } catch (RuntimeException ex) {
                  LOGGER.debug("[Venti] Player Glow skipped a model", ex);
               }
            }
         }

         AbstractTexture tex = mc.getTextureManager().getTexture(texture);
         try (MeshData mesh = builder.build()) {
            if (mesh == null || tex == null) {
               continue;
            }

            Gpu.Mesh vertices = Gpu.upload(mesh);
            try (RenderPass pass = Gpu.pass(encoder, MASK_LABEL, mask.getColorTextureView(), main.getDepthTextureView())) {
               draw(pass, SILHOUETTE, transforms, tex, vertices);
               draw(pass, VISIBLE, transforms, tex, vertices);
            }
         }
      }
   }

   private static void draw(RenderPass pass, RenderPipeline pipeline, GpuBufferSlice transforms, AbstractTexture texture, Gpu.Mesh vertices) {
      //? if >=26.3 {
      /*Gpu.setPipeline(pass, pipeline);
      RenderSystem.bindDefaultUniforms(pass);
      pass.setUniform("DynamicTransforms", transforms);
      Gpu.bindTexture(pass, "Sampler0", texture.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
      *///?} else {
      pass.setPipeline(pipeline);
      RenderSystem.bindDefaultUniforms(pass);
      pass.setUniform("DynamicTransforms", transforms);
      pass.bindTexture("Sampler0", texture.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
      //?}
      vertices.drawAll(pass);
   }

   private static boolean shadersReady(GpuDevice device) {
      //? if >=26.3 {
      /*boolean ok = Gpu.compiled(VISIBLE) && Gpu.compiled(SILHOUETTE) && Gpu.compiled(OUTLINE) && GlowBlur.compiled(device);
      *///?} else {
      boolean ok = device.precompilePipeline(VISIBLE).isValid()
         && device.precompilePipeline(SILHOUETTE).isValid()
         && device.precompilePipeline(OUTLINE).isValid()
         && GlowBlur.compiled(device);
      //?}
      if (ok) {
         invalidShaderLogged = false;
      } else if (!invalidShaderLogged) {
         invalidShaderLogged = true;
         LOGGER.warn("[Venti] Player Glow shaders did not compile; no outlines are drawn");
      }

      return ok;
   }

   private static void allocate(int width, int height) {
      mask = Gpu.target("Venti player glow mask", width, height, true);
      blur = new GlowBlur();
      config = RenderSystem.getDevice().createBuffer(() -> "Venti player glow config", 136, CONFIG_SIZE);
      configSlice = config.slice();
      configData = BufferUtils.createByteBuffer(CONFIG_SIZE);
      if (bytes == null) {
         bytes = new ByteBufferBuilder(262144);
      }
   }

   static void release() {
      if (mask != null) {
         mask.destroyBuffers();
         mask = null;
      }

      if (blur != null) {
         blur.release();
         blur = null;
      }

      if (config != null) {
         config.close();
         config = null;
      }

      configSlice = null;
      configData = null;
   }

   /** Iris draws the world through its own targets, so the outlines are skipped while a shader pack is on. */
   private static boolean shaderPackInUse() {
      if (SHADER_PACK_IN_USE == null) {
         return false;
      }

      try {
         return (boolean)SHADER_PACK_IN_USE.invokeExact();
      } catch (Throwable e) {
         return false;
      }
   }

   private static MethodHandle irisProbe() {
      if (!FabricLoader.getInstance().isModLoaded("iris")) {
         return null;
      }

      try {
         Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
         Object instance = api.getMethod("getInstance").invoke(null);
         return MethodHandles.publicLookup().findVirtual(api, "isShaderPackInUse", MethodType.methodType(boolean.class)).bindTo(instance);
      } catch (RuntimeException | LinkageError | ReflectiveOperationException e) {
         return null;
      }
   }
}
