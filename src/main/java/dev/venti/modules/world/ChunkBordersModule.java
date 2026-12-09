package dev.venti.modules.world;

import dev.venti.compat.Mc;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ColorSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

@Environment(EnvType.CLIENT)
public final class ChunkBordersModule extends Module {
   private static final double VERTICAL_STEP = 4.0;
   private final BooleanSetting themeCurrent = this.add("theme-current", new BooleanSetting("Accent Current Chunk", true));
   private final ColorSetting currentColor = this.add("current-color", new ColorSetting("Current Chunk Color", 0xFFFFD25A));
   private final ColorSetting color = this.add("color", new ColorSetting("Color", 0xFF5AA9FF));
   private final ModeSetting grid = this.add("grid", new ModeSetting("Grid Spacing", "4 Blocks", "2 Blocks", "4 Blocks", "Off"));
   private final NumberSetting range = this.add("range", new NumberSetting("Neighbour Range", 1.0F, 0.0F, 2.0F).step(1.0F));
   private final BooleanSetting sections = this.add("sections", new BooleanSetting("Section Lines", true));
   private final NumberSetting width = this.add("width", new NumberSetting("Line Width", 2.0F, 1.0F, 5.0F).step(0.5F));
   private final NumberSetting fade = this.add("fade", new NumberSetting("Fade Distance", 48.0F, 16.0F, 128.0F).step(4.0F));
   private float presence;
   private long lastFrame;
   private Vec3 eye;
   private double fadeNear;
   private double fadeFar;

   public ChunkBordersModule() {
      super("chunk-borders", "Chunk Borders", "Shows chunk borders around you: the current chunk with a grid, neighbouring chunk corners and section lines.", ModuleCategory.RENDER);
      this.currentColor.visibleWhen(() -> !this.themeCurrent.get());
      this.group("Look/Colors", this.themeCurrent, this.currentColor, this.color);
      this.group("Look/Lines", this.grid, this.range, this.sections, this.width, this.fade);
   }

   @Override
   protected void onEnable() {
      this.presence = 0.0F;
      this.lastFrame = 0L;
   }

   public void render3D(float partialTick) {
      Minecraft mc = Minecraft.getInstance();
      Entity viewer = mc.getCameraEntity();
      if (mc.level == null || viewer == null) {
         return;
      }

      long now = System.nanoTime();
      float dt = this.lastFrame == 0L ? 0.0F : Math.min((float)(now - this.lastFrame) / 1.0E9F, 0.1F);
      this.lastFrame = now;
      this.presence = Math.min(1.0F, this.presence + dt / 0.3F);
      float appear = this.presence * this.presence * (3.0F - 2.0F * this.presence);
      this.eye = Mc.camera().position();
      this.fadeFar = this.fade.get();
      this.fadeNear = this.fadeFar * 0.5;
      int cx = Mth.floor(this.eye.x) >> 4;
      int cz = Mth.floor(this.eye.z) >> 4;
      double x0 = cx * 16.0;
      double z0 = cz * 16.0;
      double minY = mc.level.getMinY();
      double maxY = mc.level.getMaxY() + 1.0;
      double low = Math.max(minY, Math.floor(this.eye.y - this.fadeFar));
      double high = Math.min(maxY, Math.ceil(this.eye.y + this.fadeFar));
      if (high <= low) {
         return;
      }

      int current = (this.themeCurrent.get() ? WorldAccent.argb() : this.currentColor.argb()) | 0xFF000000;
      int other = this.color.argb() | 0xFF000000;
      float w = this.width.get();
      int reach = Math.round(this.range.get());
      for (int i = -reach; i <= reach + 1; i++) {
         for (int k = -reach; k <= reach + 1; k++) {
            boolean own = (i == 0 || i == 1) && (k == 0 || k == 1);
            if (!own) {
               this.vertical(x0 + i * 16.0, z0 + k * 16.0, low, high, other, 0.85F * appear, w);
            }
         }
      }

      int spacing = this.grid.is("Off") ? 0 : (this.grid.is("2 Blocks") ? 2 : 4);
      if (spacing > 0) {
         for (int s = spacing; s < 16; s += spacing) {
            this.vertical(x0 + s, z0, low, high, current, 0.5F * appear, Math.max(1.5F, w * 0.75F));
            this.vertical(x0 + s, z0 + 16.0, low, high, current, 0.5F * appear, Math.max(1.5F, w * 0.75F));
            this.vertical(x0, z0 + s, low, high, current, 0.5F * appear, Math.max(1.5F, w * 0.75F));
            this.vertical(x0 + 16.0, z0 + s, low, high, current, 0.5F * appear, Math.max(1.5F, w * 0.75F));
         }

         double first = Math.ceil(low / spacing) * spacing;
         for (double y = first; y <= high; y += spacing) {
            if (!this.sections.get() || Math.floorMod((long)y, 16L) != 0L) {
               this.ring(x0, z0, y, current, 0.5F * appear, Math.max(1.5F, w * 0.75F));
            }
         }
      }

      if (this.sections.get()) {
         double first = Math.ceil(low / 16.0) * 16.0;
         for (double y = first; y <= high; y += 16.0) {
            this.ring(x0, z0, y, current, 0.85F * appear, w * 1.2F);
         }
      }

      for (int i = 0; i <= 1; i++) {
         for (int k = 0; k <= 1; k++) {
            this.vertical(x0 + i * 16.0, z0 + k * 16.0, low, high, current, appear, w * 1.4F);
         }
      }
   }

   private void vertical(double x, double z, double low, double high, int argb, float alpha, float w) {
      double start = Math.floor(low / VERTICAL_STEP) * VERTICAL_STEP;
      for (double y = start; y < high; y += VERTICAL_STEP) {
         double a = Math.max(y, low);
         double b = Math.min(y + VERTICAL_STEP, high);
         if (b - a < 1.0E-3) {
            continue;
         }

         this.line(new Vec3(x, a, z), new Vec3(x, b, z), argb, alpha, w);
      }
   }

   private void ring(double x0, double z0, double y, int argb, float alpha, float w) {
      double x1 = x0 + 16.0;
      double z1 = z0 + 16.0;
      for (double s = 0.0; s < 16.0; s += 4.0) {
         this.line(new Vec3(x0 + s, y, z0), new Vec3(x0 + s + 4.0, y, z0), argb, alpha, w);
         this.line(new Vec3(x0 + s, y, z1), new Vec3(x0 + s + 4.0, y, z1), argb, alpha, w);
         this.line(new Vec3(x0, y, z0 + s), new Vec3(x0, y, z0 + s + 4.0), argb, alpha, w);
         this.line(new Vec3(x1, y, z0 + s), new Vec3(x1, y, z0 + s + 4.0), argb, alpha, w);
      }
   }

   private void line(Vec3 a, Vec3 b, int argb, float alpha, float w) {
      double d = closest(this.eye, a, b).distanceTo(this.eye);
      double k = 1.0 - Mth.clamp((d - this.fadeNear) / Math.max(1.0, this.fadeFar - this.fadeNear), 0.0, 1.0);
      float f = (float)(k * k * (3.0 - 2.0 * k)) * alpha;
      if (f > 0.012F) {
         Gizmos.line(a, b, ARGB.multiplyAlpha(argb, f), w);
      }
   }

   private static Vec3 closest(Vec3 p, Vec3 a, Vec3 b) {
      Vec3 ab = b.subtract(a);
      double len = ab.lengthSqr();
      if (len < 1.0E-9) {
         return a;
      } else {
         double t = Mth.clamp(p.subtract(a).dot(ab) / len, 0.0, 1.0);
         return a.add(ab.scale(t));
      }
   }
}
