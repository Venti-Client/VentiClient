package dev.venti.modules.view;

import com.mojang.blaze3d.platform.Window;
import dev.venti.compat.Gfx;
import dev.venti.compat.Mc;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ColorSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.config.Setting;
import dev.venti.config.StringSetting;
import dev.venti.gui.CustomPage;
import dev.venti.gui.Theme;
import dev.venti.gui.image.PictureFrames;
import dev.venti.gui.image.ThemeImages;
import dev.venti.imgui.ImGuiManager;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.system.MemoryUtil;

public final class CustomCrosshairModule extends Module implements CustomPage {
   public static volatile CustomCrosshairModule active;
   private static final int OUTLINE = 0x8C000000;
   private static final int TRACK = 0xCC161616;
   private static final float DIAGONAL = 0.70710677F;
   private static final int PREVIEW_CANVAS = 29;
   private static final List<Preset> PRESETS = List.of(
      Preset.drawn("Classic Plus", "Cross", 6, 2, 2, false),
      Preset.drawn("Small Cross", "Cross", 3, 1, 1, false),
      Preset.drawn("Plus Dot", "Cross", 4, 3, 1, true),
      Preset.drawn("Dot", "Dot", 4, 0, 2, false),
      Preset.drawn("Circle Dot", "Circle", 5, 0, 1, true),
      Preset.drawn("T-Shape", "T", 5, 2, 2, false),
      Preset.drawn("X Cross", "X", 5, 2, 2, false),
      Preset.picture("Brackets", "brackets", 51),
      Preset.picture("Chevron", "chevron", 39),
      Preset.picture("Sniper", "sniper", 66),
      Preset.picture("Pixel Heart", "heart", 39),
      Preset.picture("Star", "star", 45),
      Preset.picture("Diamond", "diamond", 45),
      Preset.picture("Arrows", "arrows", 57)
   );
   private final ModeSetting style = this.add("style", new ModeSetting("Style", "Cross", "Cross", "T", "X", "Dot", "Circle", "Picture"));
   private final NumberSetting size = this.add("size", new NumberSetting("Size", 6.0F, 1.0F, 20.0F).step(1.0F));
   private final NumberSetting gap = this.add("gap", new NumberSetting("Gap", 2.0F, 0.0F, 16.0F).step(1.0F));
   private final NumberSetting thickness = this.add("thickness", new NumberSetting("Thickness", 2.0F, 1.0F, 5.0F).step(1.0F));
   private final BooleanSetting centerDot = this.add("center-dot", new BooleanSetting("Center Dot", false));
   private final StringSetting picture = this.add("picture", new StringSetting("Picture", ""));
   private final NumberSetting pictureSize = this.add("picture-size", new NumberSetting("Picture Size (px)", 39.0F, 4.0F, 256.0F).step(1.0F));
   private final BooleanSetting pixelPerfect = this.add("pixel-perfect", new BooleanSetting("Pixel Perfect", true));
   private final ModeSetting downscale = this.add("downscale", new ModeSetting("Downscale", "Sharp", "Sharp", "Smooth"));
   private final BooleanSetting pictureTint = this.add("picture-tint", new BooleanSetting("Tint Picture", false));
   private final NumberSetting opacity = this.add("opacity", new NumberSetting("Opacity (%)", 100.0F, 10.0F, 100.0F).step(5.0F));
   private final BooleanSetting outline = this.add("outline", new BooleanSetting("Outline", true));
   private final ModeSetting colorMode = this.add("color-mode", new ModeSetting("Color", "Custom", "Custom", "Accent"));
   private final ColorSetting color = this.add("color", new ColorSetting("Custom Color", 0xFFF5F5F7));
   private final BooleanSetting targetTint = this.add("target-tint", new BooleanSetting("Target Tint", false));
   private final ColorSetting targetColor = this.add("target-color", new ColorSetting("Target Color", 0xFFFF4560));
   private final BooleanSetting dynamicGap = this.add("dynamic-gap", new BooleanSetting("Dynamic Gap", false));
   private final NumberSetting spread = this.add("spread", new NumberSetting("Spread", 4.0F, 1.0F, 12.0F).step(1.0F));
   private static final String[] INDICATORS = {"Bar", "Thin Line", "Dots", "Ring", "Fill Crosshair", "Off"};
   private static final int[] SWATCHES = {0xFFF5F5F7, 0xFFFF4560, 0xFFFF9F43, 0xFFFFE066, 0xFF5BE37D, 0xFF3FE0D0, 0xFF4DA3FF, 0xFFA96BFF, 0xFFFF6AD5, 0xFF141414};
   private final ModeSetting indicator = this.add("cooldown-indicator", new ModeSetting("Cooldown Indicator", "Bar", INDICATORS));
   private final BooleanSetting indicatorOwnColor = this.add("indicator-own-color", new BooleanSetting("Indicator Color", false));
   private final ColorSetting indicatorColor = this.add("indicator-color", new ColorSetting("Indicator Custom Color", 0xFF5BE37D));
   private final BooleanSetting hideInMenus = this.add("hide-in-menus", new BooleanSetting("Hide In Menus", false));
   private final CrosshairPicture loaded = new CrosshairPicture();
   private final Map<String, ThemeImages.Texture> previews = new HashMap<>();
   private String previewSource = "";
   private ThemeImages.Texture sourcePreview;
   private boolean sourceBroken;
   private boolean picking;
   private float tint;
   private float extraGap;
   private float barAlpha;
   private float barFill;
   private long lastFrame;

   public CustomCrosshairModule() {
      super("custom-crosshair", "Custom Crosshair", "Draws a configurable crosshair, a pixel-art preset or your own picture or GIF in place of the vanilla one.", ModuleCategory.VISUALS);
      this.size.visibleWhen(() -> !this.isPicture());
      this.thickness.visibleWhen(() -> !this.isPicture());
      this.gap.visibleWhen(this::hasArms);
      this.centerDot.visibleWhen(() -> !this.style.is("Dot") && !this.isPicture());
      this.picture.visibleWhen(() -> false);
      this.pictureSize.visibleWhen(this::isPicture);
      this.pixelPerfect.visibleWhen(this::isPicture);
      this.downscale.visibleWhen(this::isPicture);
      this.pictureTint.visibleWhen(this::isPicture);
      this.opacity.visibleWhen(this::isPicture);
      this.colorMode.visibleWhen(() -> !this.isPicture() || this.pictureTint.get());
      this.color.visibleWhen(() -> this.colorMode.is("Custom") && (!this.isPicture() || this.pictureTint.get()));
      this.targetColor.visibleWhen(this.targetTint::get);
      this.spread.visibleWhen(() -> this.dynamicGap.get() && !this.style.is("Dot"));
      this.group("Shape/Shape", this.style, this.size, this.gap, this.thickness, this.centerDot, this.picture);
      this.group("Shape/Picture", this.pictureSize, this.pixelPerfect, this.downscale, this.pictureTint, this.opacity);
      this.group("Color/Color", this.outline, this.colorMode, this.color, this.targetTint, this.targetColor);
      this.indicatorOwnColor.visibleWhen(() -> !this.indicator.is("Off"));
      this.indicatorColor.visibleWhen(() -> !this.indicator.is("Off") && this.indicatorOwnColor.get());
      this.group("Behavior/Behavior", this.dynamicGap, this.spread, this.hideInMenus);
      this.group("Behavior/Cooldown", this.indicator, this.indicatorOwnColor, this.indicatorColor);
   }

   @Override
   protected void onEnable() {
      this.tint = 0.0F;
      this.extraGap = 0.0F;
      this.barAlpha = 0.0F;
      this.barFill = 1.0F;
      this.lastFrame = 0L;
      active = this;
   }

   @Override
   protected void onDisable() {
      active = null;
      Minecraft.getInstance().execute(this.loaded::clear);
   }

   private boolean isPicture() {
      return this.style.is("Picture");
   }

   public boolean render(Gfx graphics) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (mc.debugEntries.isCurrentlyEnabled(DebugScreenEntries.THREE_DIMENSIONAL_CROSSHAIR)) {
         return false;
      } else if (player != null && isVisible(mc) && !(this.hideInMenus.get() && Mc.screen() != null)) {
         long now = System.nanoTime();
         float dt = this.lastFrame == 0L ? 0.0F : Math.min(0.1F, (now - this.lastFrame) / 1.0E9F);
         this.lastFrame = now;
         this.updateMotion(mc, player, dt);
         int cx = graphics.guiWidth() / 2;
         int cy = graphics.guiHeight() / 2;
         int edge = this.outline.get() ? 1 : 0;
         if (this.isPicture()) {
            this.loaded.select(this.picture.get());
            if (this.loaded.failed() || this.picture.get().isBlank()) {
               return false;
            }

            this.updateCharge(mc, player, dt);
            int pictureColor = this.pictureColor();
            int below;
            if (this.filling()) {
               below = this.drawPicture(graphics, mc, withAlpha(pictureColor, 0.3F));
               if (below >= 0) {
                  int r = Math.max(0, Math.round((below + 1) * this.barFill));
                  graphics.scissor(cx - r, cy - r, cx + r, cy + r);
                  this.drawPicture(graphics, mc, this.indicatorOwnColor.get() ? this.indicatorColor.argb() | 0xFF000000 : pictureColor);
                  graphics.unscissor();
               }
            } else {
               below = this.drawPicture(graphics, mc, pictureColor);
            }

            if (below >= 0) {
               this.drawCooldown(graphics, new Geometry("Picture", false, cx, cy, 0, 0, 1, below), pictureColor, edge);
            }

            return true;
         }

         int fill = this.currentColor();
         Geometry g = this.geometry(cx, cy);
         float fillAlpha = (fill >>> 24 & 0xFF) / 255.0F;
         if (edge > 0) {
            drawShape(graphics::fill, g, withAlpha(OUTLINE, fillAlpha), edge);
         }

         this.updateCharge(mc, player, dt);
         if (this.filling()) {
            drawShape(graphics::fill, g, withAlpha(fill, 0.3F), 0);
            int r = Math.max(0, Math.round((g.below() + 1) * this.barFill));
            int fx0 = cx - r;
            int fy0 = cy - r;
            int fx1 = cx + r;
            int fy1 = cy + r;
            Painter clipped = (x0, y0, x1, y1, c) -> {
               int a0 = Math.max(x0, fx0);
               int b0 = Math.max(y0, fy0);
               int a1 = Math.min(x1, fx1);
               int b1 = Math.min(y1, fy1);
               if (a0 < a1 && b0 < b1) {
                  graphics.fill(a0, b0, a1, b1, c);
               }
            };
            drawShape(clipped, g, this.indicatorOwnColor.get() ? this.indicatorColor.argb() | 0xFF000000 : fill, 0);
         } else {
            drawShape(graphics::fill, g, fill, 0);
         }

         this.drawCooldown(graphics, g, fill, edge);
         return true;
      } else {
         return true;
      }
   }

   private int drawPicture(Gfx graphics, Minecraft mc, int color) {
      int[] natural = this.loaded.nativeSize();
      if (natural == null) {
         return -1;
      }

      int[] drawn = this.drawnSize(natural[0], natural[1]);
      CrosshairPicture.Frame frame = this.loaded.current(drawn[0], drawn[1], this.downscale.is("Sharp"));
      if (frame == null) {
         return -1;
      }

      Window window = mc.getWindow();
      int scale = Math.max(1, window.getGuiScale());
      int x = window.getWidth() / 2 - drawn[0] / 2;
      int y = window.getHeight() / 2 - drawn[1] / 2;
      graphics.pose().pushMatrix();
      graphics.pose().scale(1.0F / scale, 1.0F / scale);
      graphics.blit(RenderPipelines.GUI_TEXTURED, frame.texture(), x, y, drawn[0], drawn[1], frame.width(), frame.height(), color);
      graphics.pose().popMatrix();
      return (drawn[1] - drawn[1] / 2 + scale - 1) / scale;
   }

   private int pictureColor() {
      int base = this.pictureTint.get() ? (this.colorMode.is("Accent") ? accent() : this.color.argb()) : 0xFFFFFFFF;
      if (this.tint > 0.0F) {
         base = lerpColor(base, this.targetColor.argb() | 0xFF000000, this.tint);
      }

      return withAlpha(base, this.opacity.get() / 100.0F);
   }

   private int[] drawnSize(int width, int height) {
      int longest = Math.max(width, height);
      float target = this.pictureSize.get();
      if (this.pixelPerfect.get()) {
         if (target >= longest) {
            int factor = Math.max(1, Math.round(target / longest));
            return new int[]{width * factor, height * factor};
         }

         int divisor = Math.max(1, Math.round(longest / target));
         return new int[]{Math.max(1, Math.round((float)width / divisor)), Math.max(1, Math.round((float)height / divisor))};
      }

      float scale = target / longest;
      return new int[]{Math.max(1, Math.round(width * scale)), Math.max(1, Math.round(height * scale))};
   }

   private static boolean isVisible(Minecraft mc) {
      if (mc.level == null || mc.gameMode == null || Mc.hudHidden()) {
         return false;
      } else if (!mc.options.getCameraType().isFirstPerson()) {
         return false;
      } else {
         return mc.gameMode.getPlayerMode() != GameType.SPECTATOR || spectatorCanInteract(mc);
      }
   }

   private static boolean spectatorCanInteract(Minecraft mc) {
      HitResult hit = mc.hitResult;
      if (hit instanceof EntityHitResult entityHit) {
         return entityHit.getEntity() instanceof MenuProvider;
      } else if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
         BlockPos pos = blockHit.getBlockPos();
         return mc.level.getBlockState(pos).getMenuProvider(mc.level, pos) != null;
      } else {
         return false;
      }
   }

   private void updateMotion(Minecraft mc, LocalPlayer player, float dt) {
      boolean onTarget = this.targetTint.get() && mc.crosshairPickEntity instanceof LivingEntity living && living.isAlive();
      this.tint = approach(this.tint, onTarget ? 1.0F : 0.0F, 14.0F, dt);
      float wanted = 0.0F;
      if (this.dynamicGap.get()) {
         double moved = Math.hypot(player.getX() - player.xo, player.getZ() - player.zo);
         float moving = (float)Math.min(1.0, moved / 0.28);
         float swing = 1.0F - player.getAttackStrengthScale(0.0F);
         wanted = this.spread.get() * Math.max(moving, swing);
      }

      this.extraGap = approach(this.extraGap, wanted, 12.0F, dt);
   }

   private static float approach(float current, float target, float rate, float dt) {
      float next = current + (target - current) * (1.0F - (float)Math.exp(-rate * dt));
      return Math.abs(target - next) < 0.001F ? target : next;
   }

   private int currentColor() {
      int base = this.colorMode.is("Accent") ? accent() : this.color.argb();
      return this.tint <= 0.0F ? base : lerpColor(base, this.targetColor.argb(), this.tint);
   }

   private static int accent() {
      Theme theme = Theme.get();
      if (theme != null) {
         for (Setting<?> setting : theme.settings().all()) {
            if ("accent".equals(setting.key()) && setting instanceof ColorSetting color) {
               return color.argb();
            }
         }
      }

      return 0xFFF0435A;
   }

   private static int lerpColor(int from, int to, float t) {
      int a = Math.round((from >>> 24 & 0xFF) + ((to >>> 24 & 0xFF) - (from >>> 24 & 0xFF)) * t);
      int r = Math.round((from >> 16 & 0xFF) + ((to >> 16 & 0xFF) - (from >> 16 & 0xFF)) * t);
      int g = Math.round((from >> 8 & 0xFF) + ((to >> 8 & 0xFF) - (from >> 8 & 0xFF)) * t);
      int b = Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * t);
      return a << 24 | r << 16 | g << 8 | b;
   }

   private static int withAlpha(int argb, float factor) {
      int alpha = Math.round((argb >>> 24 & 0xFF) * Math.max(0.0F, Math.min(1.0F, factor)));
      return alpha << 24 | argb & 0xFFFFFF;
   }

   private boolean hasArms() {
      return armed(this.style.get());
   }

   private static boolean armed(String style) {
      return style.equals("Cross") || style.equals("T") || style.equals("X");
   }

   private Geometry geometry(int cx, int cy) {
      int thick = Math.max(1, Math.round(this.thickness.get()));
      int length = Math.max(1, Math.round(this.size.get()));
      float baseGap = this.hasArms() ? this.gap.get() : 0.0F;
      int open = Math.round(baseGap + this.extraGap);
      float maxExtra = this.dynamicGap.get() && !this.style.is("Dot") ? this.spread.get() : 0.0F;
      int below = reachBelow(this.style.get(), this.centerDot.get(), length, Math.round(baseGap + maxExtra), thick);
      return new Geometry(this.style.get(), this.centerDot.get(), cx, cy, length, open, thick, below);
   }

   private static int reachBelow(String style, boolean dot, int length, int open, int thick) {
      int below = switch (style) {
         case "Dot" -> (length + 1) / 2;
         case "Circle" -> length + open + (thick + 1) / 2;
         case "X" -> Math.round((open + length) * DIAGONAL) + (thick + 1) / 2;
         default -> open + length + (thick + 1) / 2;
      };
      return dot ? Math.max(below, (thick + 1) / 2) : below;
   }

   private static boolean armsJoined(Geometry g) {
      return (g.style().equals("Cross") || g.style().equals("T")) && g.open() < 1;
   }

   private static void drawShape(Painter dc, Geometry g, int color, int grow) {
      switch (g.style()) {
         case "Dot" -> disc(dc, g.cx(), g.cy(), Math.max(1.0F, g.size() * 0.5F) + grow, color);
         case "Circle" -> ring(dc, g.cx(), g.cy(), g.size() + g.open(), g.thick() * 0.5F + grow, color);
         case "X" -> drawDiagonals(dc, g, color, grow);
         default -> drawArms(dc, g, color, grow, !g.style().equals("T"));
      }

      if (g.dot() && !g.style().equals("Dot") && !armsJoined(g)) {
         int x0 = g.cx() - g.thick() / 2;
         int y0 = g.cy() - g.thick() / 2;
         rect(dc, x0, y0, x0 + g.thick(), y0 + g.thick(), color, grow);
      }
   }

   private static void drawArms(Painter dc, Geometry g, int color, int grow, boolean top) {
      int x0 = g.cx() - g.thick() / 2;
      int x1 = x0 + g.thick();
      int y0 = g.cy() - g.thick() / 2;
      int y1 = y0 + g.thick();
      int near = g.open();
      int far = g.open() + g.size();
      if (near < 1) {
         rect(dc, x0 - far, y0, x1 + far, y1, color, grow);
         dc.fill(x0 - grow, y1 + grow, x1 + grow, y1 + far + grow, color);
         if (top) {
            dc.fill(x0 - grow, y0 - far - grow, x1 + grow, y0 - grow, color);
         }
      } else {
         rect(dc, x0 - far, y0, x0 - near, y1, color, grow);
         rect(dc, x1 + near, y0, x1 + far, y1, color, grow);
         rect(dc, x0, y1 + near, x1, y1 + far, color, grow);
         if (top) {
            rect(dc, x0, y0 - far, x1, y0 - near, color, grow);
         }
      }
   }

   private static void drawDiagonals(Painter dc, Geometry g, int color, int grow) {
      float near = Math.max(0.0F, g.open() - grow) * DIAGONAL;
      float far = (g.open() + g.size() + grow) * DIAGONAL;
      int half = g.thick() / 2 + grow;
      int span = g.thick() + grow * 2;

      java.util.HashSet<Long> pixels = new java.util.HashSet<>();
      for (int sx = -1; sx <= 1; sx += 2) {
         for (int sy = -1; sy <= 1; sy += 2) {
            for (float d = near; d <= far; d += 0.5F) {
               int px = Math.round(g.cx() + sx * d) - half;
               int py = Math.round(g.cy() + sy * d) - half;
               for (int ox = 0; ox < span; ox++) {
                  for (int oy = 0; oy < span; oy++) {
                     pixels.add((long)(px + ox) << 32 | (py + oy) & 0xFFFFFFFFL);
                  }
               }
            }
         }
      }

      for (long pixel : pixels) {
         int x = (int)(pixel >> 32);
         int y = (int)pixel;
         dc.fill(x, y, x + 1, y + 1, color);
      }
   }

   private static void disc(Painter dc, int cx, int cy, float radius, int color) {
      int r = (int)Math.ceil(radius);
      for (int y = -r; y < r; y++) {
         int start = Integer.MIN_VALUE;
         for (int x = -r; x <= r; x++) {
            boolean in = x < r && inside(x + 0.5F, y + 0.5F, 0.0F, radius);
            if (in && start == Integer.MIN_VALUE) {
               start = x;
            } else if (!in && start != Integer.MIN_VALUE) {
               dc.fill(cx + start, cy + y, cx + x, cy + y + 1, color);
               start = Integer.MIN_VALUE;
            }
         }
      }
   }

   private static void ring(Painter dc, int cx, int cy, float radius, float halfWidth, int color) {
      float inner = Math.max(0.0F, radius - halfWidth);
      float outer = radius + halfWidth;
      int r = (int)Math.ceil(outer);
      for (int y = -r; y < r; y++) {
         int start = Integer.MIN_VALUE;
         for (int x = -r; x <= r; x++) {
            boolean in = x < r && inside(x + 0.5F, y + 0.5F, inner, outer);
            if (in && start == Integer.MIN_VALUE) {
               start = x;
            } else if (!in && start != Integer.MIN_VALUE) {
               dc.fill(cx + start, cy + y, cx + x, cy + y + 1, color);
               start = Integer.MIN_VALUE;
            }
         }
      }
   }

   private static boolean inside(float x, float y, float inner, float outer) {
      float d = x * x + y * y;
      return d <= outer * outer && d >= inner * inner;
   }

   private static void rect(Painter dc, int x0, int y0, int x1, int y1, int color, int grow) {
      dc.fill(x0 - grow, y0 - grow, x1 + grow, y1 + grow, color);
   }

   private void updateCharge(Minecraft mc, LocalPlayer player, float dt) {
      boolean wanted = !this.indicator.is("Off");
      float charge = player.getAttackStrengthScale(0.0F);
      boolean ready = wanted && readyOnTarget(mc, player, charge);
      this.barFill = ready ? 1.0F : Math.min(1.0F, charge);
      this.barAlpha = approach(this.barAlpha, !wanted || !ready && !(charge < 1.0F) ? 0.0F : 1.0F, 18.0F, dt);
   }

   private boolean filling() {
      return this.indicator.is("Fill Crosshair") && this.barAlpha > 0.01F && this.barFill < 0.999F;
   }

   private void drawCooldown(Gfx dc, Geometry g, int fill, int edge) {
      if (this.barAlpha < 0.01F || this.indicator.is("Off") || this.indicator.is("Fill Crosshair")) {
         return;
      }

      float alpha = this.barAlpha * (fill >>> 24 & 0xFF) / 255.0F;
      int ink = withAlpha((this.indicatorOwnColor.get() ? this.indicatorColor.argb() : fill) | 0xFF000000, alpha);
      int track = withAlpha(TRACK, alpha);
      int shade = withAlpha(OUTLINE, alpha);
      int top = g.cy() + g.below() + edge + 4;
      switch (this.indicator.get()) {
         case "Thin Line" -> {
            int w = 24;
            int x0 = g.cx() - w / 2;
            dc.fill(x0, top, x0 + w, top + 1, track);
            int filled = Math.round(w * this.barFill);
            if (filled >= 1) {
               dc.fill(x0, top, x0 + filled, top + 1, ink);
            }
         }
         case "Dots" -> {
            int count = 5;
            int step = 4;
            int x0 = g.cx() - (count * step - 2) / 2;
            int lit = Math.round(count * this.barFill);
            for (int i = 0; i < count; i++) {
               int x = x0 + i * step;
               if (edge > 0) {
                  dc.fill(x - 1, top - 1, x + 3, top + 3, shade);
               }

               dc.fill(x, top, x + 2, top + 2, i < lit ? ink : track);
            }
         }
         case "Ring" -> {
            float radius = g.below() + 4.0F;
            int steps = Math.max(24, Math.round(radius * 6.0F));
            for (int i = 0; i < steps; i++) {
               double angle = -Math.PI / 2.0 + Math.PI * 2.0 * i / steps;
               int x = g.cx() + (int)Math.round(Math.cos(angle) * radius);
               int y = g.cy() + (int)Math.round(Math.sin(angle) * radius);
               dc.fill(x, y, x + 1, y + 1, (float)i / steps < this.barFill ? ink : track);
            }
         }
         default -> {
            int w = 16;
            int h = 2;
            int x0 = g.cx() - w / 2;
            if (edge > 0) {
               dc.fill(x0 - edge, top - edge, x0 + w + edge, top + h + edge, shade);
            }

            dc.fill(x0, top, x0 + w, top + h, track);
            int filled = Math.round(w * this.barFill);
            if (filled >= 1) {
               dc.fill(x0, top, x0 + filled, top + h, ink);
            }
         }
      }
   }

   private static boolean readyOnTarget(Minecraft mc, LocalPlayer player, float charge) {
      if (charge < 1.0F || !(mc.crosshairPickEntity instanceof LivingEntity target && target.isAlive())) {
         return false;
      } else if (player.getCurrentItemAttackStrengthDelay() <= 5.0F) {
         return false;
      } else {
         AttackRange range = player.getActiveItem().get(DataComponents.ATTACK_RANGE);
         return range == null || mc.hitResult == null || range.isInRange(player, mc.hitResult.getLocation());
      }
   }

   @Override
   public boolean pageFirst() {
      return true;
   }

   @Override
   public void renderPage(float width, float scale, int accent) {
      this.takePicked();
      float s = scale;
      float x0 = ImGui.getCursorScreenPosX();
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont small = ImGuiManager.getInstance().smallFont();
      dl.addText(small, Math.round(11.0F * s), x0 + 2.0F * s, ImGui.getCursorScreenPosY(), abgr(0xFF6B6790), "PRESETS");
      ImGui.dummy(0.0F, 20.0F * s);
      float tile = 76.0F * s;
      float label = 18.0F * s;
      float gapX = 10.0F * s;
      int perRow = Math.max(1, (int)((width + gapX) / (tile + gapX)));
      float top = ImGui.getCursorScreenPosY();
      for (int i = 0; i < PRESETS.size(); i++) {
         float tx = x0 + i % perRow * (tile + gapX);
         float ty = top + i / perRow * (tile + label + 10.0F * s);
         this.presetTile(dl, small, PRESETS.get(i), tx, ty, tile, label, s, accent);
      }

      int rows = (PRESETS.size() + perRow - 1) / perRow;
      ImGui.setCursorScreenPos(x0, top + rows * (tile + label + 10.0F * s));
      ImGui.dummy(0.0F, 4.0F * s);
      this.colorRow(dl, small, x0, width, s, accent);
      this.indicatorRow(dl, small, x0, width, s, accent);
      if (this.isPicture()) {
         this.picturePicker(dl, small, x0, width, s);
      }
   }

   private void presetTile(ImDrawList dl, ImFont small, Preset preset, float x, float y, float tile, float label, float s, int accent) {
      ImGui.setCursorScreenPos(x, y);
      boolean clicked = ImGui.invisibleButton("##xh_preset_" + preset.name(), tile, tile + label);
      boolean hovered = ImGui.isItemHovered();
      boolean selected = this.matches(preset);
      float round = 4.0F * s;
      tileBackground(dl, x, y, tile, tile);
      if (selected) {
         dl.addRect(x - 1.0F * s, y - 1.0F * s, x + tile + 1.0F * s, y + tile + 1.0F * s, accent, round, 0, 2.5F * s);
      } else if (hovered) {
         dl.addRect(x, y, x + tile, y + tile, abgr(0x66FFFFFF), round, 0, 1.5F * s);
      }

      ThemeImages.Texture texture = this.presetPreview(preset);
      if (texture != null) {
         int factor = Math.max(1, (int)Math.floor((tile - 12.0F * s) / Math.max(texture.width(), texture.height())));
         float w = texture.width() * factor;
         float h = texture.height() * factor;
         float ix = Math.round(x + (tile - w) * 0.5F);
         float iy = Math.round(y + (tile - h) * 0.5F);
         dl.addImage(texture.id(), ix, iy, ix + w, iy + h);
      }

      float lw = small.calcTextSizeAX(11.5F * s, Float.MAX_VALUE, 0.0F, preset.name());
      int textColor = selected ? abgr(0xFFFFFFFF) : hovered ? abgr(0xFFD8D4EE) : abgr(0xFFA8A3C6);
      dl.addText(small, Math.round(11.5F * s), x + (tile - lw) * 0.5F, y + tile + 4.0F * s, textColor, preset.name());
      if (clicked) {
         this.apply(preset);
      }
   }

   private void colorRow(ImDrawList dl, ImFont small, float x0, float width, float s, int accent) {
      dl.addText(small, Math.round(11.0F * s), x0 + 2.0F * s, ImGui.getCursorScreenPosY(), abgr(0xFF6B6790), "COLOR");
      ImGui.dummy(0.0F, 20.0F * s);
      float d = 26.0F * s;
      float gapX = 8.0F * s;
      float y = ImGui.getCursorScreenPosY();
      int current = this.colorMode.is("Accent") ? 0 : this.color.argb() | 0xFF000000;
      int count = SWATCHES.length + 1;
      for (int i = 0; i < count; i++) {
         boolean isAccent = i == SWATCHES.length;
         int argb = isAccent ? accent() | 0xFF000000 : SWATCHES[i];
         float x = x0 + i * (d + gapX);
         ImGui.setCursorScreenPos(x, y);
         boolean clicked = ImGui.invisibleButton("##xh_color_" + i, d, d);
         boolean hovered = ImGui.isItemHovered();
         boolean selected = isAccent ? this.colorMode.is("Accent") : !this.colorMode.is("Accent") && current == argb;
         float cx = x + d * 0.5F;
         float cy = y + d * 0.5F;
         dl.addCircleFilled(cx, cy, d * 0.5F - 2.0F * s, abgr(argb), 24);
         dl.addCircle(cx, cy, d * 0.5F - 2.0F * s, abgr(0x40FFFFFF), 24, 1.0F * s);
         if (isAccent) {
            dl.addText(small, Math.round(10.0F * s), cx - 3.0F * s, cy - 6.0F * s, abgr(0xFF141414), "A");
         }

         if (selected) {
            dl.addCircle(cx, cy, d * 0.5F + 1.0F * s, accent, 24, 2.5F * s);
         } else if (hovered) {
            dl.addCircle(cx, cy, d * 0.5F, abgr(0x88FFFFFF), 24, 1.5F * s);
         }

         if (clicked) {
            if (isAccent) {
               this.colorMode.set("Accent");
            } else {
               this.colorMode.set("Custom");
               this.color.set(argb);
            }

            this.pictureTint.set(true);
            this.settings().save();
         }
      }

      ImGui.setCursorScreenPos(x0, y + d + 10.0F * s);
      ImGui.dummy(0.0F, 2.0F * s);
   }

   private void indicatorRow(ImDrawList dl, ImFont small, float x0, float width, float s, int accent) {
      dl.addText(small, Math.round(11.0F * s), x0 + 2.0F * s, ImGui.getCursorScreenPosY(), abgr(0xFF6B6790), "COOLDOWN INDICATOR");
      ImGui.dummy(0.0F, 20.0F * s);
      float tile = 76.0F * s;
      float label = 18.0F * s;
      float gapX = 10.0F * s;
      int perRow = Math.max(1, (int)((width + gapX) / (tile + gapX)));
      float top = ImGui.getCursorScreenPosY();
      float t = (float)(ImGui.getTime() % 2.0 / 2.0);
      int ink = abgr(0xFFF5F5F7);
      int dim = abgr(0x55F5F5F7);
      for (int i = 0; i < INDICATORS.length; i++) {
         String name = INDICATORS[i];
         float x = x0 + i % perRow * (tile + gapX);
         float y = top + i / perRow * (tile + label + 10.0F * s);
         ImGui.setCursorScreenPos(x, y);
         boolean clicked = ImGui.invisibleButton("##xh_ind_" + i, tile, tile + label);
         boolean hovered = ImGui.isItemHovered();
         boolean selected = this.indicator.is(name);
         tileBackground(dl, x, y, tile, tile);
         if (selected) {
            dl.addRect(x - 1.0F * s, y - 1.0F * s, x + tile + 1.0F * s, y + tile + 1.0F * s, accent, 4.0F * s, 0, 2.5F * s);
         } else if (hovered) {
            dl.addRect(x, y, x + tile, y + tile, abgr(0x66FFFFFF), 4.0F * s, 0, 1.5F * s);
         }

         float cx = x + tile * 0.5F;
         float cy = y + tile * 0.42F;
         float arm = 9.0F * s;
         float th = 2.0F * s;
         boolean fillMode = name.equals("Fill Crosshair");
         int crossInk = fillMode ? dim : ink;
         dl.addRectFilled(cx - arm, cy - th * 0.5F, cx + arm, cy + th * 0.5F, crossInk);
         dl.addRectFilled(cx - th * 0.5F, cy - arm, cx + th * 0.5F, cy + arm, crossInk);
         float by = cy + arm + 7.0F * s;
         switch (name) {
            case "Bar" -> {
               dl.addRectFilled(cx - 12.0F * s, by, cx + 12.0F * s, by + 3.0F * s, dim);
               dl.addRectFilled(cx - 12.0F * s, by, cx - 12.0F * s + 24.0F * s * t, by + 3.0F * s, ink);
            }
            case "Thin Line" -> {
               dl.addRectFilled(cx - 16.0F * s, by, cx + 16.0F * s, by + 1.5F * s, dim);
               dl.addRectFilled(cx - 16.0F * s, by, cx - 16.0F * s + 32.0F * s * t, by + 1.5F * s, ink);
            }
            case "Dots" -> {
               for (int k = 0; k < 5; k++) {
                  float dx = cx + (k - 2) * 6.0F * s;
                  dl.addRectFilled(dx - 1.5F * s, by, dx + 1.5F * s, by + 3.0F * s, k < Math.round(5 * t) ? ink : dim);
               }
            }
            case "Ring" -> {
               float rr = arm + 6.0F * s;
               dl.addCircle(cx, cy, rr, dim, 32, 1.5F * s);
               dl.pathClear();
               dl.pathArcTo(cx, cy, rr, (float)(-Math.PI / 2.0), (float)(-Math.PI / 2.0 + Math.PI * 2.0 * t), 32);
               dl.pathStroke(ink, 0, 1.5F * s);
            }
            case "Fill Crosshair" -> {
               float r = arm * t;
               dl.addRectFilled(cx - r, cy - th * 0.5F, cx + r, cy + th * 0.5F, ink);
               dl.addRectFilled(cx - th * 0.5F, cy - r, cx + th * 0.5F, cy + r, ink);
            }
            default -> {
               dl.addLine(cx - arm - 4.0F * s, by + 2.0F * s, cx + arm + 4.0F * s, by + 2.0F * s, abgr(0xFFFF4560), 1.5F * s);
            }
         }

         float lw = small.calcTextSizeAX(11.5F * s, Float.MAX_VALUE, 0.0F, name);
         int textColor = selected ? abgr(0xFFFFFFFF) : hovered ? abgr(0xFFD8D4EE) : abgr(0xFFA8A3C6);
         dl.addText(small, Math.round(11.5F * s), x + (tile - lw) * 0.5F, y + tile + 4.0F * s, textColor, name);
         if (clicked) {
            this.indicator.set(name);
            this.settings().save();
         }
      }

      int rows = (INDICATORS.length + perRow - 1) / perRow;
      ImGui.setCursorScreenPos(x0, top + rows * (tile + label + 10.0F * s));
      ImGui.dummy(0.0F, 4.0F * s);
   }

   private static void tileBackground(ImDrawList dl, float x, float y, float w, float h) {
      dl.addRectFilledMultiColor(x, y, x + w, y + h, abgr(0xFF5A7BA6), abgr(0xFF5A7BA6), abgr(0xFF2F3E55), abgr(0xFF2F3E55));
   }

   private boolean matches(Preset preset) {
      if (preset.picture() != null) {
         return this.isPicture() && this.picture.get().equals(CrosshairPicture.BUILTIN + preset.picture());
      }

      return this.style.is(preset.style())
         && Math.round(this.size.get()) == preset.size()
         && (!armed(preset.style()) || Math.round(this.gap.get()) == preset.gap())
         && (preset.style().equals("Dot") || Math.round(this.thickness.get()) == preset.thick())
         && (preset.style().equals("Dot") || this.centerDot.get() == preset.dot());
   }

   private void apply(Preset preset) {
      if (preset.picture() != null) {
         this.picture.set(CrosshairPicture.BUILTIN + preset.picture());
         this.pictureSize.set((float)preset.size());
         this.pixelPerfect.set(true);
         this.style.set("Picture");
      } else {
         this.style.set(preset.style());
         this.size.set((float)preset.size());
         this.gap.set((float)preset.gap());
         this.thickness.set((float)preset.thick());
         this.centerDot.set(preset.dot());
      }

      this.settings().save();
   }

   private ThemeImages.Texture presetPreview(Preset preset) {
      if (this.previews.containsKey(preset.name())) {
         return this.previews.get(preset.name());
      }

      ThemeImages.Texture texture = null;
      try {
         texture = upload(preset.picture() != null ? CrosshairPicture.decode(CrosshairPicture.BUILTIN + preset.picture(), 1).get(0) : rasterize(preset));
      } catch (Exception e) {
         LOGGER.warn("[Venti] Could not draw crosshair preset {}", preset.name(), e);
      }

      this.previews.put(preset.name(), texture);
      return texture;
   }

   private static PictureFrames.Frame rasterize(Preset preset) {
      int n = PREVIEW_CANVAS;
      int[] pixels = new int[n * n];
      Painter painter = (x0, y0, x1, y1, color) -> {
         for (int y = Math.max(0, y0); y < Math.min(n, y1); y++) {
            for (int x = Math.max(0, x0); x < Math.min(n, x1); x++) {
               pixels[y * n + x] = color;
            }
         }
      };
      int open = armed(preset.style()) ? preset.gap() : 0;
      Geometry g = new Geometry(preset.style(), preset.dot(), n / 2, n / 2, preset.size(), open, preset.thick(), 0);
      drawShape(painter, g, OUTLINE, 1);
      drawShape(painter, g, 0xFFF5F5F7, 0);
      int reach = 6;
      for (int y = 0; y < n; y++) {
         for (int x = 0; x < n; x++) {
            if (pixels[y * n + x] != 0) {
               reach = Math.max(reach, Math.max(Math.abs(x - n / 2), Math.abs(y - n / 2)));
            }
         }
      }

      int side = reach * 2 + 3;
      int offset = n / 2 - reach - 1;
      int[] cropped = new int[side * side];
      for (int y = 0; y < side; y++) {
         for (int x = 0; x < side; x++) {
            int sx = x + offset;
            int sy = y + offset;
            if (sx >= 0 && sy >= 0 && sx < n && sy < n) {
               cropped[y * side + x] = pixels[sy * n + sx];
            }
         }
      }

      return new PictureFrames.Frame(cropped, side, side, 0);
   }

   private static ThemeImages.Texture upload(PictureFrames.Frame frame) {
      ByteBuffer rgba = MemoryUtil.memAlloc(frame.width() * frame.height() * 4);
      try {
         int[] argb = frame.argb();
         int[] swapped = new int[argb.length];
         for (int i = 0; i < argb.length; i++) {
            int p = argb[i];
            swapped[i] = p & 0xFF00FF00 | p >>> 16 & 0xFF | (p & 0xFF) << 16;
         }

         rgba.order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().put(swapped);
         return ThemeImages.fromPixels(rgba, frame.width(), frame.height(), true);
      } finally {
         MemoryUtil.memFree(rgba);
      }
   }

   private void picturePicker(ImDrawList dl, ImFont small, float x0, float width, float s) {
      dl.addText(small, Math.round(11.0F * s), x0 + 2.0F * s, ImGui.getCursorScreenPosY(), abgr(0xFF6B6790), "YOUR PICTURE   PNG, JPG OR GIF FROM CONFIG/VENTI/CROSSHAIRS");
      ImGui.dummy(0.0F, 20.0F * s);
      String current = this.picture.get();
      float thumb = 64.0F * s;
      float rowY = ImGui.getCursorScreenPosY();
      tileBackground(dl, x0, rowY, thumb, thumb);
      ThemeImages.Texture preview = this.sourcePreview(current);
      if (preview != null) {
         float fit = (thumb - 8.0F * s) / Math.max(preview.width(), preview.height());
         float factor = fit >= 1.0F ? (float)Math.floor(fit) : fit;
         float w = Math.max(1.0F, preview.width() * factor);
         float h = Math.max(1.0F, preview.height() * factor);
         float ix = Math.round(x0 + (thumb - w) * 0.5F);
         float iy = Math.round(rowY + (thumb - h) * 0.5F);
         dl.addImage(preview.id(), ix, iy, ix + w, iy + h);
      }

      float cx = x0 + thumb + 14.0F * s;
      float controls = Math.max(160.0F * s, width - thumb - 14.0F * s);
      ImGui.setCursorScreenPos(cx, rowY);
      ImGui.setNextItemWidth(Math.min(controls, 320.0F * s));
      String label = current.isBlank() ? "None" : current.startsWith(CrosshairPicture.BUILTIN) ? "Preset: " + current.substring(CrosshairPicture.BUILTIN.length()) : current;
      if (ImGui.beginCombo("##xh_file", label)) {
         List<String> files = CrosshairFiles.files();
         if (files.isEmpty()) {
            ImGui.textDisabled("No pictures yet: use Choose file or Open folder");
         }

         for (String file : files) {
            if (ImGui.selectable(file, file.equals(current))) {
               this.picture.set(file);
               this.settings().save();
            }
         }

         ImGui.endCombo();
      }

      ImGui.setCursorScreenPos(cx, rowY + 34.0F * s);
      if (ImGui.button(this.picking ? "Choosing...##xh_choose" : "Choose file##xh_choose", 110.0F * s, 0.0F) && !this.picking) {
         this.picking = true;
         CrosshairFiles.browse();
      }

      ImGui.sameLine(0.0F, 8.0F * s);
      if (ImGui.button("Open folder##xh_open", 110.0F * s, 0.0F)) {
         openFolder(CrosshairFiles.dir());
      }

      String info = this.sourceInfo();
      if (!info.isEmpty()) {
         ImGui.sameLine(0.0F, 12.0F * s);
         ImGui.textDisabled(info);
      }

      ImGui.setCursorScreenPos(x0, rowY + thumb + 8.0F * s);
      ImGui.dummy(0.0F, 4.0F * s);
   }

   private ThemeImages.Texture sourcePreview(String source) {
      if (!source.equals(this.previewSource)) {
         this.previewSource = source;
         ThemeImages.get().retireTexture(this.sourcePreview);
         this.sourcePreview = null;
         this.sourceBroken = false;
         if (!source.isBlank()) {
            try {
               this.sourcePreview = upload(CrosshairPicture.decode(source, 1).get(0));
            } catch (Exception e) {
               this.sourceBroken = true;
            }
         }
      }

      return this.sourcePreview;
   }

   private String sourceInfo() {
      if (this.sourceBroken) {
         return "Can't read this picture";
      } else if (this.sourcePreview == null) {
         return "";
      }

      int[] drawn = this.drawnSize(this.sourcePreview.width(), this.sourcePreview.height());
      return this.sourcePreview.width() + "x" + this.sourcePreview.height() + " px, shown at " + drawn[0] + "x" + drawn[1] + " px";
   }

   private void takePicked() {
      Path path = CrosshairFiles.takePicked();
      if (path != null) {
         String name = CrosshairFiles.importFile(path);
         if (name != null) {
            this.picture.set(name);
            this.style.set("Picture");
            this.settings().save();
         }

         this.picking = false;
      } else if (this.picking && !CrosshairFiles.dialogOpen()) {
         this.picking = false;
      }
   }

   private static void openFolder(Path dir) {
      try {
         Files.createDirectories(dir);
         //? if >=26.3 {
         /*com.mojang.blaze3d.Blaze3D.openPath(dir);
         *///?} else {
         net.minecraft.util.Util.getPlatform().openFile(dir.toFile());
         //?}
      } catch (java.io.IOException | RuntimeException ignored) {
      }
   }

   private static int abgr(int argb) {
      return argb & 0xFF00FF00 | (argb & 0xFF) << 16 | argb >> 16 & 0xFF;
   }

   private interface Painter {
      void fill(int x0, int y0, int x1, int y1, int color);
   }

   private record Geometry(String style, boolean dot, int cx, int cy, int size, int open, int thick, int below) {
   }

   private record Preset(String name, String style, int size, int gap, int thick, boolean dot, String picture) {
      static Preset drawn(String name, String style, int size, int gap, int thick, boolean dot) {
         return new Preset(name, style, size, gap, thick, dot, null);
      }

      static Preset picture(String name, String file, int size) {
         return new Preset(name, "Picture", size, 0, 1, false, file);
      }
   }
}
