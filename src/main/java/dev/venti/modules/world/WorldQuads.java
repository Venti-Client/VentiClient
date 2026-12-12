package dev.venti.modules.world;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import dev.venti.compat.Gpu;
import dev.venti.compat.Mc;
import java.util.Arrays;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
//? if >=26.1 {
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
//?} else {
/*import net.minecraft.client.renderer.PerspectiveProjectionMatrixBuffer;
*///?}
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

@Environment(EnvType.CLIENT)
public final class WorldQuads {
   private static final int MAX_QUADS = 64000;
   private static final int MIN_ALPHA = 3;
   private static final RenderPipeline DEPTH_TESTED = pipeline("world_quads", true);
   private static final RenderPipeline ON_TOP = pipeline("world_quads_on_top", false);
   private static final WorldQuads TESTED = new WorldQuads(DEPTH_TESTED);
   private static final WorldQuads TOP = new WorldQuads(ON_TOP);
   private static double originX;
   private static double originY;
   private static double originZ;
   private static ByteBufferBuilder bytes;
   //? if >=26.1 {
   private static ProjectionMatrixBuffer projectionBuffer;
   //?} else {
   /*private static PerspectiveProjectionMatrixBuffer projectionBuffer;
   *///?}
   private final RenderPipeline pipeline;
   private float[] corners = new float[3072];
   private int[] colors = new int[1024];
   private int quads;

   private WorldQuads(RenderPipeline pipeline) {
      this.pipeline = pipeline;
   }

   private static RenderPipeline pipeline(String name, boolean depthTest) {
      return Gpu.pipeline("world_visuals_" + name)
         .shaders("core/position_color", "core/position_color")
         .matrices()
         .blend(BlendFunction.TRANSLUCENT)
         .depth(depthTest, false)
         .cull(false)
         .vertices(DefaultVertexFormat.POSITION_COLOR, Gpu.Topology.QUADS)
         .build();
   }

   public static WorldQuads layer(boolean onTop) {
      return onTop ? TOP : TESTED;
   }

   public static void beginFrame(Vec3 camera) {
      originX = camera.x;
      originY = camera.y;
      originZ = camera.z;
      TESTED.quads = 0;
      TOP.quads = 0;
   }

   public boolean quad(
      double ax, double ay, double az, double bx, double by, double bz, double cx, double cy, double cz, double dx, double dy, double dz, int argb
   ) {
      if (argb >>> 24 >= 3 && this.reserve(1)) {
         int p = this.quads * 12;
         float[] out = this.corners;
         out[p] = (float)(ax - originX);
         out[p + 1] = (float)(ay - originY);
         out[p + 2] = (float)(az - originZ);
         out[p + 3] = (float)(bx - originX);
         out[p + 4] = (float)(by - originY);
         out[p + 5] = (float)(bz - originZ);
         out[p + 6] = (float)(cx - originX);
         out[p + 7] = (float)(cy - originY);
         out[p + 8] = (float)(cz - originZ);
         out[p + 9] = (float)(dx - originX);
         out[p + 10] = (float)(dy - originY);
         out[p + 11] = (float)(dz - originZ);
         int c = this.quads * 4;
         this.colors[c] = argb;
         this.colors[c + 1] = argb;
         this.colors[c + 2] = argb;
         this.colors[c + 3] = argb;
         this.quads++;
         return true;
      } else {
         return false;
      }
   }

   public boolean quad(
      double ax, double ay, double az, double bx, double by, double bz, double cx, double cy, double cz, double dx, double dy, double dz,
      int ca, int cb, int cc, int cd
   ) {
      int most = Math.max(Math.max(ca >>> 24, cb >>> 24), Math.max(cc >>> 24, cd >>> 24));
      if (most >= 3 && this.reserve(1)) {
         int p = this.quads * 12;
         float[] out = this.corners;
         out[p] = (float)(ax - originX);
         out[p + 1] = (float)(ay - originY);
         out[p + 2] = (float)(az - originZ);
         out[p + 3] = (float)(bx - originX);
         out[p + 4] = (float)(by - originY);
         out[p + 5] = (float)(bz - originZ);
         out[p + 6] = (float)(cx - originX);
         out[p + 7] = (float)(cy - originY);
         out[p + 8] = (float)(cz - originZ);
         out[p + 9] = (float)(dx - originX);
         out[p + 10] = (float)(dy - originY);
         out[p + 11] = (float)(dz - originZ);
         int c = this.quads * 4;
         this.colors[c] = ca;
         this.colors[c + 1] = cb;
         this.colors[c + 2] = cc;
         this.colors[c + 3] = cd;
         this.quads++;
         return true;
      } else {
         return false;
      }
   }

   public void quads(double[] positions, int[] argb, int count) {
      if (count > 0) {
         int room = Math.min(count, 64000 - this.quads);
         if (room > 0 && this.reserve(room)) {
            float[] out = this.corners;
            int w = this.quads * 12;
            int kept = 0;

            for (int i = 0; i < room; i++) {
               int color = argb[i];
               if (color >>> 24 >= 3) {
                  int r = i * 12;

                  for (int k = 0; k < 12; k += 3) {
                     out[w + k] = (float)(positions[r + k] - originX);
                     out[w + k + 1] = (float)(positions[r + k + 1] - originY);
                     out[w + k + 2] = (float)(positions[r + k + 2] - originZ);
                  }

                  int c = (this.quads + kept) * 4;
                  this.colors[c] = color;
                  this.colors[c + 1] = color;
                  this.colors[c + 2] = color;
                  this.colors[c + 3] = color;
                  kept++;
                  w += 12;
               }
            }

            this.quads += kept;
         }
      }
   }

   private boolean reserve(int more) {
      if ((this.quads + more) * 4 <= this.colors.length) {
         return true;
      } else if (this.quads + more > 64000) {
         return false;
      } else {
         int grown = Math.min(64000, Math.max(this.colors.length * 2, this.quads + more));
         this.colors = Arrays.copyOf(this.colors, grown * 4);
         this.corners = Arrays.copyOf(this.corners, grown * 12);
         return true;
      }
   }

   public static void render(Matrix4f viewRotation, Matrix4f projection) {
      if (TESTED.quads != 0 || TOP.quads != 0) {
         if (projectionBuffer == null) {
            //? if >=26.1 {
            projectionBuffer = new ProjectionMatrixBuffer("venti world quads");
            //?} else {
            /*projectionBuffer = new PerspectiveProjectionMatrixBuffer("venti world quads");
            *///?}
         }

         RenderSystem.backupProjectionMatrix();
         RenderSystem.setProjectionMatrix(projectionBuffer.getBuffer(projection), ProjectionType.PERSPECTIVE);

         try {
            TESTED.draw(viewRotation);
            TOP.draw(viewRotation);
         } finally {
            RenderSystem.restoreProjectionMatrix();
            TESTED.quads = 0;
            TOP.quads = 0;
         }
      }
   }

   private void draw(Matrix4f viewRotation) {
      if (this.quads != 0) {
         if (bytes == null) {
            bytes = new ByteBufferBuilder(this.quads * 4 * DefaultVertexFormat.POSITION_COLOR.getVertexSize());
         }

         BufferBuilder builder = Gpu.builder(bytes, DefaultVertexFormat.POSITION_COLOR, Gpu.Topology.QUADS);
         float[] in = this.corners;
         int i = 0;

         for (int p = 0; i < this.quads; p += 12) {
            int c = i * 4;
            builder.addVertex(in[p], in[p + 1], in[p + 2]).setColor(this.colors[c]);
            builder.addVertex(in[p + 3], in[p + 4], in[p + 5]).setColor(this.colors[c + 1]);
            builder.addVertex(in[p + 6], in[p + 7], in[p + 8]).setColor(this.colors[c + 2]);
            builder.addVertex(in[p + 9], in[p + 10], in[p + 11]).setColor(this.colors[c + 3]);
            i++;
         }

         try (MeshData mesh = builder.build()) {
            if (mesh != null) {
               GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                  .writeTransform(viewRotation, new Vector4f(1.0F, 1.0F, 1.0F, 1.0F), new Vector3f(), new Matrix4f());
               Gpu.Mesh vertices = Gpu.upload(mesh);
               RenderTarget target = Mc.mainTarget();
               try (RenderPass pass = Gpu.pass(() -> "Venti world quads", target.getColorTextureView(), target.getDepthTextureView())) {
                  //? if >=26.3 {
                  /*Gpu.setPipeline(pass, this.pipeline);
                  *///?} else {
                  pass.setPipeline(this.pipeline);
                  //?}
                  RenderSystem.bindDefaultUniforms(pass);
                  pass.setUniform("DynamicTransforms", transforms);
                  vertices.drawAll(pass);
               }
            }
         }
      }
   }
}
