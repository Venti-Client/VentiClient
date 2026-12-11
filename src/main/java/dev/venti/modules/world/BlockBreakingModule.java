package dev.venti.modules.world;

import dev.venti.compat.Mc;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ColorSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.imgui.ImGuiManager;
import dev.venti.mixin.world.AccessorBlockOverlayMultiPlayerGameMode;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

@Environment(EnvType.CLIENT)
public final class BlockBreakingModule extends Module {
   private static final String GROW = "Grow";
   private static final String FILL_UP = "Fill Up";
   private static final String OUTLINE_ONLY = "Outline Only";
   private static final double INFLATE = 0.004;
   private static final double LIFT = 0.004;
   private static final float FADE_IN = 0.1F;
   private static final float FADE_OUT = 0.22F;
   private static final float POP_TIME = 0.32F;
   private static final long HOLD_NANOS = 200_000_000L;
   private static BlockBreakingModule instance;
   private final ModeSetting style = this.add("style", new ModeSetting("Style", "Grow", "Grow", "Fill Up", "Outline Only"));
   private final BooleanSetting themeStart = this.add("theme-start", new BooleanSetting("Accent Start Color", true));
   private final ColorSetting startColor = this.add("start-color", new ColorSetting("Start Color", 0xFFF0435A));
   private final ColorSetting endColor = this.add("end-color", new ColorSetting("End Color", 0xFF5BE37D));
   private final NumberSetting fillOpacity = this.add("fill-opacity", new NumberSetting("Fill Opacity", 30.0F, 5.0F, 80.0F).step(1.0F));
   private final NumberSetting outlineWidth = this.add("outline-width", new NumberSetting("Outline Width", 2.0F, 1.0F, 5.0F).step(0.5F));
   private final BooleanSetting blockOutline = this.add("block-outline", new BooleanSetting("Faint Block Outline", true));
   private final BooleanSetting ring = this.add("ring", new BooleanSetting("Percent Ring", true));
   private final NumberSetting ringScale = this.add("ring-scale", new NumberSetting("Ring Scale", 1.0F, 0.6F, 2.0F).step(0.05F));
   private final BooleanSetting hideCracks = this.add("hide-cracks", new BooleanSetting("Hide Vanilla Cracks", true));
   private ClientLevel level;
   private BlockPos pos;
   private AABB bounds;
   private float progress;
   private float shown;
   private float presence;
   private float pop;
   private boolean popping;
   private long lastFrame;
   private Vec3 eye;
   private BlockPos rawPos;
   private float rawProgress = -1.0F;
   private long rawChangedAt;
   private boolean rearm;

   public BlockBreakingModule() {
      super("block-breaking", "Block Breaking", "A smooth progress box on the block you are mining, with a percent ring at the crosshair.", ModuleCategory.RENDER);
      instance = this;
      this.startColor.visibleWhen(() -> !this.themeStart.get());
      this.fillOpacity.visibleWhen(() -> !this.style.is(OUTLINE_ONLY));
      this.ringScale.visibleWhen(this.ring::get);
      this.group("Look/Shape", this.style, this.fillOpacity, this.outlineWidth, this.blockOutline);
      this.group("Look/Colors", this.themeStart, this.startColor, this.endColor);
      this.group("Extras/Extras", this.ring, this.ringScale, this.hideCracks);
   }

   public static BlockBreakingModule get() {
      return Modules.get(BlockBreakingModule.class);
   }

   public static boolean hidesCracks() {
      BlockBreakingModule module = instance;
      return module != null && module.isEnabled() && module.hideCracks.get();
   }

   @Override
   protected void onDisable() {
      this.reset();
   }

   private void reset() {
      this.level = null;
      this.pos = null;
      this.bounds = null;
      this.progress = 0.0F;
      this.shown = 0.0F;
      this.presence = 0.0F;
      this.pop = 0.0F;
      this.popping = false;
      this.lastFrame = 0L;
      this.rawPos = null;
      this.rawProgress = -1.0F;
      this.rawChangedAt = 0L;
      this.rearm = false;
   }

   public void render3D(float partialTick) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null || mc.player == null) {
         this.reset();
         return;
      }

      if (mc.level != this.level) {
         this.reset();
         this.level = mc.level;
      }

      long now = System.nanoTime();
      float dt = this.lastFrame == 0L ? 0.0F : Math.min((float)(now - this.lastFrame) / 1.0E9F, 0.1F);
      this.lastFrame = now;
      this.update(mc, partialTick, dt);
      if (this.pos != null && this.bounds != null && this.presence > 0.0F) {
         this.eye = Mc.camera().position();
         this.draw();
      }
   }

   private void update(Minecraft mc, float partialTick, float dt) {
      MultiPlayerGameMode gameMode = mc.gameMode;
      BlockPos breaking = null;
      float target = 0.0F;
      if (gameMode != null && this.mining(gameMode)) {
         AccessorBlockOverlayMultiPlayerGameMode mining = (AccessorBlockOverlayMultiPlayerGameMode)gameMode;
         breaking = mining.venti$blockOverlayDestroyPos();
         if (breaking != null) {
            BlockState state = mc.level.getBlockState(breaking);
            if (state.isAir()) {
               breaking = null;
            } else {
               float perTick = state.getDestroyProgress(mc.player, mc.level, breaking);
               target = Mth.clamp(mining.venti$blockOverlayDestroyProgress() + perTick * partialTick, 0.0F, 1.0F);
            }
         }
      }

      if (this.pos != null && mc.level.getBlockState(this.pos).isAir()) {
         this.rearm = true;
      }

      if (breaking != null) {
         if (!breaking.equals(this.pos) || this.popping || this.rearm) {
            this.rearm = false;
            this.pos = breaking.immutable();
            this.bounds = boundsOf(mc.level, this.pos);
            this.progress = 0.0F;
            this.shown = 0.0F;
            this.popping = false;
            this.pop = 0.0F;
            if (this.presence > 0.5F) {
               this.presence = 0.5F;
            }
         }

         this.progress = target;
         this.presence = Math.min(1.0F, this.presence + dt / FADE_IN);
      } else if (this.pos != null) {
         if (!this.popping && this.shown > 0.6F && mc.level.getBlockState(this.pos).isAir()) {
            this.popping = true;
            this.pop = 0.0F;
            this.progress = 1.0F;
         }

         if (this.popping) {
            this.pop = Math.min(1.0F, this.pop + dt / POP_TIME);
            this.presence = 1.0F - this.pop;
         } else {
            this.presence = Math.max(0.0F, this.presence - dt / FADE_OUT);
         }

         if (this.presence <= 0.0F) {
            this.pos = null;
            this.bounds = null;
            this.popping = false;
            this.presence = 0.0F;
            this.progress = 0.0F;
            this.shown = 0.0F;
            return;
         }
      }

      if (this.progress < this.shown - 0.25F) {
         this.shown = this.progress;
      } else {
         this.shown = this.shown + (this.progress - this.shown) * (1.0F - (float)Math.exp(-28.0F * dt));
      }
   }

   private boolean mining(MultiPlayerGameMode gameMode) {
      AccessorBlockOverlayMultiPlayerGameMode access = (AccessorBlockOverlayMultiPlayerGameMode)gameMode;
      BlockPos at = access.venti$blockOverlayDestroyPos();
      float raw = access.venti$blockOverlayDestroyProgress();
      long now = System.nanoTime();
      if (at == null) {
         this.rawPos = null;
         this.rawProgress = -1.0F;
         return false;
      }

      if (!at.equals(this.rawPos)) {
         this.rawPos = at.immutable();
         this.rawProgress = raw;
         this.rawChangedAt = raw > 0.0F ? now : 0L;
         this.rearm = true;
      } else if (raw != this.rawProgress) {
         if (raw < this.rawProgress - 0.02F || this.rawProgress <= 0.0F && raw > 0.0F && !gameMode.isDestroying()) {
            this.rearm = true;
         }

         this.rawProgress = raw;
         this.rawChangedAt = now;
      }

      if (gameMode.isDestroying()) {
         return true;
      }

      return raw > 0.0F && raw < 1.0F && this.rawChangedAt != 0L && now - this.rawChangedAt < HOLD_NANOS;
   }

   private static AABB boundsOf(ClientLevel level, BlockPos pos) {
      try {
         VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
         if (!shape.isEmpty()) {
            return shape.bounds().move(pos);
         }
      } catch (RuntimeException ignored) {
      }

      return new AABB(pos);
   }

   private void draw() {
      float fade = smooth(this.presence);
      float p = this.popping ? 1.0F : Mth.clamp(this.shown, 0.0F, 1.0F);
      float eased = p;
      int color = this.colorAt(p);
      double grow = this.popping ? 0.12 * easeOut(this.pop) : 0.0;
      AABB box = this.bounds.inflate(INFLATE + grow * Math.max(this.bounds.getXsize(), this.bounds.getYsize()) * 0.5);
      if (this.blockOutline.get() && !this.popping) {
         this.edges(box, ARGB.multiplyAlpha(color, 0.32F * fade), Math.max(1.0F, this.outlineWidth.get() * 0.6F));
      }

      boolean fill = !this.style.is(OUTLINE_ONLY);
      float fillAlpha = this.fillOpacity.get() / 100.0F * (0.55F + 0.45F * p) * fade;
      float lineAlpha = fade;
      WorldQuads quads = WorldQuads.layer(false);
      for (Direction d : Direction.values()) {
         double[] r = this.faceRect(box, d, eased);
         if (r == null) {
            continue;
         }

         if (fill) {
            this.faceQuad(quads, d, r, ARGB.multiplyAlpha(color, fillAlpha));
         }

         this.faceOutline(d, r, ARGB.multiplyAlpha(color, lineAlpha), this.outlineWidth.get());
         if (!this.popping && p > 0.02F) {
            this.faceOutline(d, r, ARGB.multiplyAlpha(color, 0.22F * lineAlpha), this.outlineWidth.get() + 4.0F);
         }
      }
   }

   private double[] faceRect(AABB b, Direction d, float eased) {
      double minU;
      double maxU;
      double minV;
      double maxV;
      if (d.getAxis() == Direction.Axis.X) {
         minU = b.minZ;
         maxU = b.maxZ;
         minV = b.minY;
         maxV = b.maxY;
      } else if (d.getAxis() == Direction.Axis.Z) {
         minU = b.minX;
         maxU = b.maxX;
         minV = b.minY;
         maxV = b.maxY;
      } else {
         minU = b.minX;
         maxU = b.maxX;
         minV = b.minZ;
         maxV = b.maxZ;
      }

      double plane = switch (d) {
         case EAST -> b.maxX;
         case WEST -> b.minX;
         case UP -> b.maxY;
         case DOWN -> b.minY;
         case SOUTH -> b.maxZ;
         case NORTH -> b.minZ;
      };
      if (this.style.is(FILL_UP) && d.getAxis() != Direction.Axis.Y) {
         double top = minV + (maxV - minV) * eased;
         if (top - minV < 0.01) {
            return null;
         }

         return new double[]{plane, minU, maxU, minV, top};
      }

      if (this.style.is(FILL_UP) && d == Direction.UP && eased < 0.98F) {
         return null;
      }

      double s = this.style.is(FILL_UP) ? 1.0 : Math.max(0.04, eased);
      double cu = (minU + maxU) * 0.5;
      double cv = (minV + maxV) * 0.5;
      double hu = (maxU - minU) * 0.5 * s;
      double hv = (maxV - minV) * 0.5 * s;
      return new double[]{plane, cu - hu, cu + hu, cv - hv, cv + hv};
   }

   private Vec3 point(Direction d, double plane, double u, double v) {
      return switch (d.getAxis()) {
         case X -> new Vec3(plane, v, u);
         case Z -> new Vec3(u, v, plane);
         case Y -> new Vec3(u, plane, v);
      };
   }

   private void faceQuad(WorldQuads quads, Direction d, double[] r, int argb) {
      Vec3 a = this.point(d, r[0], r[1], r[3]);
      Vec3 b = this.point(d, r[0], r[2], r[3]);
      Vec3 c = this.point(d, r[0], r[2], r[4]);
      Vec3 e = this.point(d, r[0], r[1], r[4]);
      quads.quad(a.x, a.y, a.z, b.x, b.y, b.z, c.x, c.y, c.z, e.x, e.y, e.z, argb);
   }

   private void faceOutline(Direction d, double[] r, int argb, float width) {
      Vec3 a = this.point(d, r[0], r[1], r[3]);
      Vec3 b = this.point(d, r[0], r[2], r[3]);
      Vec3 c = this.point(d, r[0], r[2], r[4]);
      Vec3 e = this.point(d, r[0], r[1], r[4]);
      this.line(a, b, argb, width);
      this.line(b, c, argb, width);
      this.line(c, e, argb, width);
      this.line(e, a, argb, width);
   }

   private void edges(AABB b, int argb, float width) {
      double[] xs = {b.minX, b.maxX};
      double[] ys = {b.minY, b.maxY};
      double[] zs = {b.minZ, b.maxZ};
      for (double y : ys) {
         for (double z : zs) {
            this.line(new Vec3(b.minX, y, z), new Vec3(b.maxX, y, z), argb, width);
         }
      }

      for (double x : xs) {
         for (double z : zs) {
            this.line(new Vec3(x, b.minY, z), new Vec3(x, b.maxY, z), argb, width);
         }

         for (double y : ys) {
            this.line(new Vec3(x, y, b.minZ), new Vec3(x, y, b.maxZ), argb, width);
         }
      }
   }

   private void line(Vec3 a, Vec3 b, int argb, float width) {
      if (argb >>> 24 >= 3) {
         Gizmos.line(this.lift(a), this.lift(b), argb, width);
      }
   }

   private Vec3 lift(Vec3 point) {
      Vec3 toEye = this.eye.subtract(point);
      double length = toEye.length();
      return length < 1.0E-6 ? point : point.add(toEye.scale(LIFT / length));
   }

   private int colorAt(float p) {
      int start = this.themeStart.get() ? WorldAccent.argb() : this.startColor.argb() | 0xFF000000;
      int end = this.endColor.argb() | 0xFF000000;
      return ARGB.srgbLerp(smooth(p), start, end);
   }

   public boolean hasWork() {
      if (!this.isEnabled() || !this.ring.get() || this.pos == null || this.presence <= 0.01F) {
         return false;
      } else {
         Minecraft mc = Minecraft.getInstance();
         return mc.level != null && mc.player != null && Mc.screen() == null && !Mc.hudHidden();
      }
   }

   public void render() {
      if (!this.hasWork()) {
         return;
      }

      float a = smooth(this.presence);
      float p = this.popping ? 1.0F : Mth.clamp(this.shown, 0.0F, 1.0F);
      ImGuiManager gui = ImGuiManager.getInstance();
      ImDrawList dl = ImGui.getForegroundDrawList();
      float s = gui.uiScale() * this.ringScale.get();
      float cx = ImGui.getIO().getDisplaySizeX() * 0.5F;
      float cy = ImGui.getIO().getDisplaySizeY() * 0.5F;
      float r = 21.0F * s * (0.85F + 0.15F * a) + (this.popping ? 6.0F * s * easeOut(this.pop) : 0.0F);
      float th = Math.max(1.5F, 2.6F * s);
      int rgb = this.colorAt(p) & 0xFFFFFF;
      dl.addCircle(cx, cy, r, ink(0x000000, 0.32F * a), 48, th + 1.0F * s);
      if (p > 0.005F) {
         float start = (float)(-Math.PI * 0.5);
         float end = start + (float)(Math.PI * 2.0) * p;
         int segments = Math.max(4, Math.round(48.0F * p));
         dl.pathClear();
         dl.pathArcTo(cx, cy, r, start, end, segments);
         dl.pathStroke(ink(rgb, 0.3F * a), 0, th + 3.0F * s);
         dl.pathClear();
         dl.pathArcTo(cx, cy, r, start, end, segments);
         dl.pathStroke(ink(rgb, a), 0, th);
      }

      String label = Math.round(p * 100.0F) + "%";
      ImFont font = gui.hudValueFont();
      int px = Math.round(16.0F * s);
      float w = font != null ? font.calcTextSizeA(px, Float.MAX_VALUE, 0.0F, label).x : label.length() * px * 0.55F;
      float tx = Math.round(cx + r + 7.0F * s);
      float ty = Math.round(cy - px * 0.5F);
      if (font != null) {
         dl.addText(font, px, tx + 1.0F, ty + 1.0F, ink(0x000000, 0.55F * a), label);
         dl.addText(font, px, tx, ty, ink(mix(0xFFFFFF, rgb, 0.35F), a), label);
      } else {
         dl.addText(tx, ty, ink(0xFFFFFF, a), label);
      }
   }

   private static int mix(int from, int to, float k) {
      int r = Math.round(((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * k);
      int g = Math.round(((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * k);
      int b = Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * k);
      return r << 16 | g << 8 | b;
   }

   private static int ink(int rgb, float alpha) {
      int al = Math.round(Mth.clamp(alpha, 0.0F, 1.0F) * 255.0F);
      return al << 24 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | rgb >> 16 & 0xFF;
   }

   private static float smooth(float t) {
      float c = Mth.clamp(t, 0.0F, 1.0F);
      return c * c * (3.0F - 2.0F * c);
   }

   private static float easeOut(float t) {
      float c = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
      return 1.0F - c * c * c;
   }
}
