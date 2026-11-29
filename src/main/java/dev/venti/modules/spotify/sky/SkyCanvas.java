package dev.venti.modules.spotify.sky;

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
import java.util.TreeSet;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

@Environment(EnvType.CLIENT)
public final class SkyCanvas implements SkyPaint {
   private static final float RADIUS = 90.0F;
   private static final float WIDEST_HALF_ANGLE = 1.35F;
   private static final int HALO_SIZE = 128;
   private static final int START_BYTES = 4096 * DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize();
   private static final RenderPipeline BLEND = pipeline("sky_canvas", BlendFunction.TRANSLUCENT);
   private static final RenderPipeline ADD = pipeline("sky_canvas_add", BlendFunction.LIGHTNING);
   private static SkyTexture plain;
   private static SkyTexture halo;
   private SkyCanvas.Run[] runs = new SkyCanvas.Run[64];
   private int runCount;
   private ByteBufferBuilder bytes;
   private BufferBuilder builder;
   private int quads;
   private float forwardX;
   private float forwardY;
   private float forwardZ;
   private float rightX;
   private float rightZ;
   private float upX;
   private float upY;
   private float upZ;

   private static RenderPipeline pipeline(String name, BlendFunction blend) {
      return Gpu.pipeline(name)
         .shaders("core/position_tex_color", "core/position_tex_color")
         .matrices()
         .sampler("Sampler0")
         .blend(blend)
         .depth(false, false)
         .cull(false)
         .vertices(DefaultVertexFormat.POSITION_TEX_COLOR, Gpu.Topology.QUADS)
         .build();
   }

   @Override
   public SkyImage upload(String name, int width, int height, int[] argb) {
      return SkyTexture.upload(name, width, height, argb);
   }

   @Override
   public SkyImage upload(String name, int width, int height, int[][] levels) {
      return SkyTexture.upload(name, width, height, levels);
   }

   @Override
   public void gradient(boolean additive, float u0, float u1, float top, float bottom, int topColor, int bottomColor) {
      BufferBuilder out = this.open(plain(), additive, 1);
      this.onSphere(out, u0, top, 0.0F, 0.0F, topColor);
      this.onSphere(out, u1, top, 1.0F, 0.0F, topColor);
      this.onSphere(out, u1, bottom, 1.0F, 1.0F, bottomColor);
      this.onSphere(out, u0, bottom, 0.0F, 1.0F, bottomColor);
   }

   @Override
   public void band(SkyImage texture, float u0, float u1, float top, float bottom, int color, boolean additive, int pieces) {
      BufferBuilder out = this.open((SkyTexture)texture, additive, pieces);

      for (int i = 0; i < pieces; i++) {
         float from = (float)i / pieces;
         float to = (float)(i + 1) / pieces;
         float left = Mth.lerp(from, u0, u1);
         float right = Mth.lerp(to, u0, u1);
         this.onSphere(out, left, top, from, 0.0F, color);
         this.onSphere(out, right, top, to, 0.0F, color);
         this.onSphere(out, right, bottom, to, 1.0F, color);
         this.onSphere(out, left, bottom, from, 1.0F, color);
      }
   }

   /** Like {@link #band} but only the texture's horizontal slice from s0 to s1, placed where it falls between u0 and u1. */
   public void bandSlice(SkyImage texture, float u0, float u1, float top, float bottom, float s0, float s1, int color, boolean additive, int pieces) {
      if (s1 <= s0) {
         return;
      }

      BufferBuilder out = this.open((SkyTexture)texture, additive, pieces);
      for (int i = 0; i < pieces; i++) {
         float from = Mth.lerp((float)i / pieces, s0, s1);
         float to = Mth.lerp((float)(i + 1) / pieces, s0, s1);
         float left = Mth.lerp(from, u0, u1);
         float right = Mth.lerp(to, u0, u1);
         this.onSphere(out, left, top, from, 0.0F, color);
         this.onSphere(out, right, top, to, 0.0F, color);
         this.onSphere(out, right, bottom, to, 1.0F, color);
         this.onSphere(out, left, bottom, from, 1.0F, color);
      }
   }

   /**
    * Like {@link #bandSlice} but also only the texture rows from t0 to t1: the region s0..s1 by t0..t1 of the
    * texture, placed where it falls in the band u0..u1 by top..bottom.
    */
   public void bandRegion(
      SkyImage texture, float u0, float u1, float top, float bottom, float s0, float s1, float t0, float t1, int color, boolean additive, int pieces
   ) {
      if (s1 <= s0 || t1 <= t0) {
         return;
      }

      float y0 = Mth.lerp(t0, top, bottom);
      float y1 = Mth.lerp(t1, top, bottom);
      BufferBuilder out = this.open((SkyTexture)texture, additive, pieces);
      for (int i = 0; i < pieces; i++) {
         float from = Mth.lerp((float)i / pieces, s0, s1);
         float to = Mth.lerp((float)(i + 1) / pieces, s0, s1);
         float left = Mth.lerp(from, u0, u1);
         float right = Mth.lerp(to, u0, u1);
         this.onSphere(out, left, y0, from, t0, color);
         this.onSphere(out, right, y0, to, t0, color);
         this.onSphere(out, right, y1, to, t1, color);
         this.onSphere(out, left, y1, from, t1, color);
      }
   }

   /** How the copies of a wrapped picture meet each other around the horizon. */
   public enum Seam {
      /** Copies butt together; a picture whose left and right edges differ shows a hard line. */
      OFF,
      /** The end of each copy fades into the start of the next, so there is no line (each copy shows 90% of the picture's width). */
      CROSS_FADE,
      /** Every other copy is mirrored, so neighbouring edges always match (uses an even number of copies). */
      MIRROR
   }

   /** Share of the picture's width that is cross-faded into the next copy. */
   private static final float CROSS_FADE = 0.1F;
   private static final float DEGREE = (float)(Math.PI / 180.0);

   /**
    * Wraps a picture around the sky. Elevations are in radians: 0 is the horizon, pi/2 straight up.
    *
    * @param copies copies side by side around the horizon (see {@link #copies})
    * @param offset turn of the whole picture, in turns
    * @param imageTop elevation of the picture's top edge
    * @param imageBottom elevation of the picture's bottom edge
    * @param t0 texture row shown at imageTop (0..1, above 0 when the picture is cropped)
    * @param t1 texture row shown at imageBottom
    * @param skyBottom lowest elevation drawn at all: the dome's rim, or -pi/2 for a full sphere
    * @param dome true when only the upper sky is covered; the horizon fade is then one-sided
    * @param horizonFade elevation range over which the picture fades out into the fog colour at the horizon (0 = hard edge)
    * @param poleFade range over which the picture's top edge (and on a full sphere its bottom edge) fades into an
    *     averaged colour that fills the rest of the way to the pole; this hides the pinch where every column meets
    * @param shade colour multiplier (day/night), RGB
    * @param topColor average colour of the picture's top rows, RGB
    * @param bottomColor average colour of the picture's bottom rows, RGB
    */
   public void wrap(
      SkyImage texture,
      int copies,
      float offset,
      Seam seam,
      float imageTop,
      float imageBottom,
      float t0,
      float t1,
      float skyBottom,
      boolean dome,
      float horizonFade,
      float poleFade,
      int shade,
      int topColor,
      int bottomColor
   ) {
      copies = Math.max(1, copies);
      float zenith = (float)(Math.PI / 2.0);
      float[] rows = rowElevations(zenith, skyBottom, imageTop, imageBottom, poleFade, horizonFade);
      int perCopy = Math.max(8, 64 / copies);
      int columns = perCopy * copies;
      boolean topCap = poleFade > 0.0F || imageTop < zenith - 0.001F;
      boolean bottomCap = !dome && (poleFade > 0.0F || imageBottom > skyBottom + 0.001F);
      float topCapEnd = imageTop - poleFade;
      float bottomCapEnd = imageBottom + poleFade;

      // 1. The averaged-colour caps, under the picture.
      if (topCap || bottomCap) {
         SkyTexture white = plain();
         for (int r = 0; r + 1 < rows.length; r++) {
            float ea = rows[r];
            float eb = rows[r + 1];
            float mid = (ea + eb) * 0.5F;
            int rgb;
            if (topCap && mid >= topCapEnd) {
               rgb = topColor;
            } else if (bottomCap && mid <= bottomCapEnd) {
               rgb = bottomColor;
            } else {
               continue;
            }

            int ca = withAlpha(multiply(rgb, shade), horizon(ea, dome, horizonFade));
            int cb = withAlpha(multiply(rgb, shade), horizon(eb, dome, horizonFade));
            if ((ca >>> 24) == 0 && (cb >>> 24) == 0) {
               continue;
            }

            BufferBuilder out = this.open(white, false, columns);
            for (int c = 0; c < columns; c++) {
               float u0 = offset + (float)c / columns;
               float u1 = offset + (float)(c + 1) / columns;
               this.onSphere(out, u0, elevationToY(ea), 0.5F, 0.5F, ca);
               this.onSphere(out, u1, elevationToY(ea), 0.5F, 0.5F, ca);
               this.onSphere(out, u1, elevationToY(eb), 0.5F, 0.5F, cb);
               this.onSphere(out, u0, elevationToY(eb), 0.5F, 0.5F, cb);
            }
         }
      }

      // 2. The picture, one band of rows at a time.
      float fadeShare = CROSS_FADE / (1.0F - CROSS_FADE);
      int fadeColumns = Math.max(6, (int)Math.ceil(perCopy * fadeShare * 2.0F));
      for (int r = 0; r + 1 < rows.length; r++) {
         float ea = rows[r];
         float eb = rows[r + 1];
         float mid = (ea + eb) * 0.5F;
         if (mid > imageTop || mid < imageBottom) {
            continue;
         }

         float aa = imageAlpha(ea, imageTop, imageBottom, dome, horizonFade, poleFade);
         float ab = imageAlpha(eb, imageTop, imageBottom, dome, horizonFade, poleFade);
         if (aa <= 0.0F && ab <= 0.0F) {
            continue;
         }

         float ta = Mth.lerp((imageTop - ea) / (imageTop - imageBottom), t0, t1);
         float tb = Mth.lerp((imageTop - eb) / (imageTop - imageBottom), t0, t1);
         float ya = elevationToY(ea);
         float yb = elevationToY(eb);
         BufferBuilder out = this.open((SkyTexture)texture, false, columns + (seam == Seam.CROSS_FADE ? copies * fadeColumns : 0));
         for (int k = 0; k < copies; k++) {
            for (int c = 0; c < perCopy; c++) {
               float f0 = (float)c / perCopy;
               float f1 = (float)(c + 1) / perCopy;
               float s0 = f0;
               float s1 = f1;
               if (seam == Seam.CROSS_FADE) {
                  s0 = f0 * (1.0F - CROSS_FADE);
                  s1 = f1 * (1.0F - CROSS_FADE);
               } else if (seam == Seam.MIRROR && k % 2 == 1) {
                  s0 = 1.0F - f0;
                  s1 = 1.0F - f1;
               }

               this.quad(out, offset + (k + f0) / copies, offset + (k + f1) / copies, ya, yb, s0, s1, ta, tb, shade, aa, ab, 1.0F, 1.0F);
            }

            if (seam == Seam.CROSS_FADE) {
               // The last 10% of the picture laid over the start of this copy and fading out, so each copy starts
               // exactly where the previous one ended.
               for (int c = 0; c < fadeColumns; c++) {
                  float f0 = fadeShare * c / fadeColumns;
                  float f1 = fadeShare * (c + 1) / fadeColumns;
                  float s0 = 1.0F - CROSS_FADE + f0 * (1.0F - CROSS_FADE);
                  float s1 = 1.0F - CROSS_FADE + f1 * (1.0F - CROSS_FADE);
                  float h0 = smooth(1.0F - (float)c / fadeColumns);
                  float h1 = smooth(1.0F - (float)(c + 1) / fadeColumns);
                  this.quad(out, offset + (k + f0) / copies, offset + (k + f1) / copies, ya, yb, s0, s1, ta, tb, shade, aa, ab, h0, h1);
               }
            }
         }
      }
   }

   /** Width of the picture each copy shows, as a share of the picture (cross-fading tucks 10% under the next copy). */
   public static float shownWidth(Seam seam) {
      return seam == Seam.CROSS_FADE ? 1.0F - CROSS_FADE : 1.0F;
   }

   /** Copies actually drawn for a Repeat Around value: Mirror needs an even number to close the circle. */
   public static int copies(int repeat, Seam seam) {
      int copies = Math.max(1, repeat);
      return seam == Seam.MIRROR && copies % 2 == 1 ? copies + 1 : copies;
   }

   private void quad(BufferBuilder out, float u0, float u1, float ya, float yb, float s0, float s1, float ta, float tb, int shade, float aa, float ab, float h0, float h1) {
      this.onSphere(out, u0, ya, s0, ta, withAlpha(shade, aa * h0));
      this.onSphere(out, u1, ya, s1, ta, withAlpha(shade, aa * h1));
      this.onSphere(out, u1, yb, s1, tb, withAlpha(shade, ab * h1));
      this.onSphere(out, u0, yb, s0, tb, withAlpha(shade, ab * h0));
   }

   /** Row edges from the top down: an even ~3 degree grid plus every elevation where something starts or stops. */
   private static float[] rowElevations(float zenith, float skyBottom, float imageTop, float imageBottom, float poleFade, float horizonFade) {
      TreeSet<Float> edges = new TreeSet<>();
      int steps = Math.max(8, Math.round((zenith - skyBottom) / (3.0F * DEGREE)));
      for (int i = 0; i <= steps; i++) {
         edges.add(Mth.lerp((float)i / steps, zenith, skyBottom));
      }

      for (float e : new float[]{imageTop, imageBottom, imageTop - poleFade, imageBottom + poleFade, 0.0F, horizonFade, -horizonFade}) {
         if (e < zenith && e > skyBottom) {
            edges.add(e);
         }
      }

      float[] out = new float[edges.size()];
      int i = out.length;
      for (float e : edges) {
         out[--i] = e;
      }

      return out;
   }

   private static float imageAlpha(float e, float imageTop, float imageBottom, boolean dome, float horizonFade, float poleFade) {
      float a = horizon(e, dome, horizonFade);
      if (poleFade > 0.0F) {
         a *= smooth((imageTop - e) / poleFade);
         if (!dome) {
            a *= smooth((e - imageBottom) / poleFade);
         }
      }

      return a;
   }

   /** 0 at the horizon, where the vanilla fog colour (what the sky is cleared to) takes over, up to 1 at {@code fade}. */
   private static float horizon(float e, boolean dome, float fade) {
      return fade <= 0.0F ? 1.0F : smooth((dome ? e : Math.abs(e)) / fade);
   }

   private static float smooth(float x) {
      float t = Mth.clamp(x, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static float elevationToY(float elevation) {
      return 0.72F - elevation / (float)(Math.PI / 3.0);
   }

   private static int multiply(int rgb, int shade) {
      int r = (rgb >> 16 & 0xFF) * (shade >> 16 & 0xFF) / 255;
      int g = (rgb >> 8 & 0xFF) * (shade >> 8 & 0xFF) / 255;
      int b = (rgb & 0xFF) * (shade & 0xFF) / 255;
      return r << 16 | g << 8 | b;
   }

   private static int withAlpha(int rgb, float alpha) {
      return Math.round(Mth.clamp(alpha, 0.0F, 1.0F) * 255.0F) << 24 | rgb & 0xFFFFFF;
   }

   @Override
   public void sprite(SkyImage texture, float u, float y, float width, float height, float spin, int color, boolean additive) {
      BufferBuilder out = this.open((SkyTexture)texture, additive, 1);
      this.face(u, y);
      float halfWidth = 90.0F * (float)Math.tan(Math.min(width * (float) (Math.PI / 3) * 0.5F, 1.35F));
      float halfHeight = 90.0F * (float)Math.tan(Math.min(height * (float) (Math.PI / 3) * 0.5F, 1.35F));
      float cos = (float)Math.cos(spin);
      float sin = (float)Math.sin(spin);
      this.onPlane(out, -halfWidth, -halfHeight, cos, sin, 0.0F, 0.0F, color);
      this.onPlane(out, halfWidth, -halfHeight, cos, sin, 1.0F, 0.0F, color);
      this.onPlane(out, halfWidth, halfHeight, cos, sin, 1.0F, 1.0F, color);
      this.onPlane(out, -halfWidth, halfHeight, cos, sin, 0.0F, 1.0F, color);
   }

   @Override
   public void glow(float u, float y, float radius, int rgb, float alpha) {
      if (!(alpha <= 0.003F)) {
         this.sprite(halo(), u, y, radius * 2.0F, radius * 2.0F, 0.0F, ARGB.color(Mth.clamp(alpha, 0.0F, 1.0F), rgb), true);
      }
   }

   public void flush(float alpha) {
      if (this.builder != null) {
         BufferBuilder done = this.builder;
         this.builder = null;

         try (MeshData mesh = done.build()) {
            if (mesh != null && this.runCount != 0) {
               Gpu.Mesh vertices = Gpu.upload(mesh);
               GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                  .writeTransform(RenderSystem.getModelViewStack(), new Vector4f(1.0F, 1.0F, 1.0F, alpha), new Vector3f(), new Matrix4f());
               RenderTarget target = Mc.mainTarget();

               try (RenderPass pass = Gpu.pass(() -> "Venti sky canvas", target.getColorTextureView(), target.getDepthTextureView())) {
                  RenderPipeline active = null;

                  for (int i = 0; i < this.runCount; i++) {
                     SkyCanvas.Run run = this.runs[i];
                     RenderPipeline wanted = run.additive ? ADD : BLEND;
                     if (wanted != active) {
                        active = wanted;
                        //? if >=26.3 {
                        /*Gpu.setPipeline(pass, wanted);
                        *///?} else {
                        pass.setPipeline(wanted);
                        //?}
                        RenderSystem.bindDefaultUniforms(pass);
                        pass.setUniform("DynamicTransforms", transforms);
                        vertices.bind(pass);
                     }

                     //? if >=26.3 {
                     /*Gpu.bindTexture(pass, "Sampler0", run.texture.view(), run.texture.sampler());
                     *///?} else {
                     pass.bindTexture("Sampler0", run.texture.view(), run.texture.sampler());
                     //?}
                     vertices.draw(pass, run.first * 6, run.count * 6);
                  }
               }
            }
         } finally {
            this.runCount = 0;
            this.quads = 0;
         }
      }
   }

   public void clear() {
      BufferBuilder dropped = this.builder;
      this.builder = null;
      this.runCount = 0;
      this.quads = 0;
      if (dropped != null) {
         MeshData ignored = dropped.build();
         if (ignored != null) {
            ignored.close();
         }
      }
   }

   private BufferBuilder open(SkyTexture texture, boolean additive, int count) {
      if (this.builder == null) {
         if (this.bytes == null) {
            this.bytes = new ByteBufferBuilder(START_BYTES);
         }

         this.builder = Gpu.builder(this.bytes, DefaultVertexFormat.POSITION_TEX_COLOR, Gpu.Topology.QUADS);
      }

      SkyCanvas.Run last = this.runCount == 0 ? null : this.runs[this.runCount - 1];
      if (last == null || last.texture != texture || last.additive != additive) {
         if (this.runCount == this.runs.length) {
            this.runs = Arrays.copyOf(this.runs, this.runCount * 2);
         }

         last = this.runs[this.runCount];
         if (last == null) {
            last = this.runs[this.runCount] = new SkyCanvas.Run();
         }

         last.texture = texture;
         last.additive = additive;
         last.first = this.quads;
         last.count = 0;
         this.runCount++;
      }

      last.count += count;
      this.quads += count;
      return this.builder;
   }

   private void face(float u, float y) {
      double azimuth = (u - 0.5) * (float) (Math.PI * 2);
      double elevation = (0.72F - y) * (float) (Math.PI / 3);
      float cosA = (float)Math.cos(azimuth);
      float sinA = (float)Math.sin(azimuth);
      float cosE = (float)Math.cos(elevation);
      float sinE = (float)Math.sin(elevation);
      this.forwardX = -cosA * cosE;
      this.forwardY = sinE;
      this.forwardZ = -sinA * cosE;
      this.rightX = sinA;
      this.rightZ = -cosA;
      this.upX = cosA * sinE;
      this.upY = cosE;
      this.upZ = sinA * sinE;
   }

   private void onSphere(BufferBuilder out, float u, float y, float s, float t, int color) {
      this.face(u, y);
      out.addVertex(this.forwardX * 90.0F, this.forwardY * 90.0F, this.forwardZ * 90.0F).setUv(s, t).setColor(color);
   }

   private void onPlane(BufferBuilder out, float x, float y, float cos, float sin, float s, float t, int color) {
      float across = x * cos - y * sin;
      float down = x * sin + y * cos;
      out.addVertex(
            this.forwardX * 90.0F + this.rightX * across - this.upX * down,
            this.forwardY * 90.0F - this.upY * down,
            this.forwardZ * 90.0F + this.rightZ * across - this.upZ * down
         )
         .setUv(s, t)
         .setColor(color);
   }

   private static SkyTexture plain() {
      if (plain == null) {
         int[] white = new int[4];
         Arrays.fill(white, -1);
         plain = SkyTexture.upload("plain", 2, 2, white);
      }

      return plain;
   }

   private static SkyTexture halo() {
      if (halo == null) {
         int[] pixels = new int[16384];
         float middle = 64.0F;

         for (int y = 0; y < 128; y++) {
            for (int x = 0; x < 128; x++) {
               float d = Math.min(1.0F, (float)Math.hypot(x + 0.5F - middle, y + 0.5F - middle) / middle);
               float rest = 1.0F - d;
               float rest2 = rest * rest;
               pixels[y * 128 + x] = ARGB.color(Mth.clamp(0.85F * rest2 * rest2 + 0.15F * rest, 0.0F, 1.0F), 16777215);
            }
         }

         halo = SkyTexture.upload("halo", 128, 128, pixels);
      }

      return halo;
   }

   @Environment(EnvType.CLIENT)
   private static final class Run {
      SkyTexture texture;
      boolean additive;
      int first;
      int count;
   }
}
