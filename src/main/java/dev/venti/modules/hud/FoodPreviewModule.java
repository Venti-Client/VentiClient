package dev.venti.modules.hud;

import dev.venti.compat.Mc;
import dev.venti.compat.Gfx;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ModeSetting;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.mixin.hud.FoodDataAccessor;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;

public final class FoodPreviewModule extends Module {
   public static volatile FoodPreviewModule active;
   private static final java.util.Map<Identifier, boolean[]> MASKS = new java.util.HashMap<>();
   private static final Identifier FULL = Identifier.withDefaultNamespace("hud/food_full");
   private static final Identifier HALF = Identifier.withDefaultNamespace("hud/food_half");
   private static final Identifier FULL_HUNGER = Identifier.withDefaultNamespace("hud/food_full_hunger");
   private static final Identifier HALF_HUNGER = Identifier.withDefaultNamespace("hud/food_half_hunger");
   private static final int SATURATION = 0xFFFFC23D;
   private static final int SATURATION_GAIN = 0xFFFFF0B0;
   private static final int EXHAUSTION = 0xFFE9E4F5;
   private static final long HOVER_MS = 150L;

   private final BooleanSetting held = this.add("held", new BooleanSetting("Preview Held Food", true));
   private final BooleanSetting hovered = this.add("hovered", new BooleanSetting("Preview Hovered Food", true));
   private final BooleanSetting flash = this.add("flash", new BooleanSetting("Flash", true));
   private final BooleanSetting outline = this.add("outline", new BooleanSetting("Outline Restored Shanks", true));
   private final ModeSetting outlineColor = this.add("outline-color", new ModeSetting("Outline Color", "Theme Accent", "Theme Accent", "White", "Gold"));
   private final ModeSetting saturation = this.add("saturation", new ModeSetting("Saturation Line", "Always", "Always", "While Previewing", "Off"));
   private final BooleanSetting exhaustion = this.add("exhaustion", new BooleanSetting("Exhaustion Line (Singleplayer)", false));
   private ItemStack hoveredStack = ItemStack.EMPTY;
   private long hoveredAt;

   public FoodPreviewModule() {
      super(
         "food-preview",
         "Food Preview",
         "Shows on the hunger bar how much the food you hold or hover will restore, with a thin saturation line under it.",
         ModuleCategory.HUD
      );
      this.outlineColor.visibleWhen(this.outline::get);
      this.group("Preview/Food", this.held, this.hovered, this.flash, this.outline, this.outlineColor);
      this.group("Preview/Lines", this.saturation, this.exhaustion);
      ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
         FoodPreviewModule m = active;
         if (m != null && m.hovered.get() && stack != null && stack.has(DataComponents.FOOD)) {
            m.hoveredStack = stack;
            m.hoveredAt = System.currentTimeMillis();
         }
      });
   }

   public static FoodPreviewModule get() {
      return Modules.get(FoodPreviewModule.class);
   }

   @Override
   protected void onEnable() {
      active = this;
   }

   @Override
   protected void onDisable() {
      active = null;
   }

   private ItemStack preview(Player player) {
      if (this.hovered.get() && Mc.screen() != null && System.currentTimeMillis() - this.hoveredAt < HOVER_MS && !this.hoveredStack.isEmpty()) {
         return this.hoveredStack;
      }

      if (this.held.get()) {
         if (player.getMainHandItem().has(DataComponents.FOOD)) {
            return player.getMainHandItem();
         }

         if (player.getOffhandItem().has(DataComponents.FOOD)) {
            return player.getOffhandItem();
         }
      }

      return ItemStack.EMPTY;
   }

   public void renderBack(Gfx g, Player player, int top, int right) {
      try {
         FoodProperties food = this.preview(player).get(DataComponents.FOOD);
         if (food == null || !this.outline.get()) {
            return;
         }

         int level = player.getFoodData().getFoodLevel();
         int after = Math.min(20, level + food.nutrition());
         if (after <= level) {
            return;
         }

         return;
      } catch (RuntimeException e) {
         active = null;
      }
   }

   public void renderFront(Gfx g, Player player, int top, int right) {
      try {
         FoodData data = player.getFoodData();
         int level = data.getFoodLevel();
         float sat = data.getSaturationLevel();
         FoodProperties food = this.preview(player).get(DataComponents.FOOD);
         float pulse = this.pulse();
         int after = level;
         float satAfter = sat;
         if (food != null) {
            after = Math.min(20, level + food.nutrition());
            satAfter = Math.min(after, sat + food.saturation());
         }

         if (this.exhaustion.get()) {
            float exhaustionLevel = this.exhaustionLevel(player);
            if (exhaustionLevel > 0.0F) {
               int w = Math.round(Math.min(1.0F, exhaustionLevel / 4.0F) * 81.0F);
               g.fill(right - 81, top - 1, right, top, 0x55000000);
               g.fill(right - w, top - 1, right, top, alpha(EXHAUSTION, 0.8F));
            }
         }

         if (this.saturation.is("Always") || this.saturation.is("While Previewing") && food != null) {
            int base = Math.round(Math.min(20.0F, sat) / 20.0F * 81.0F);
            int gain = Math.round(Math.min(20.0F, satAfter) / 20.0F * 81.0F);
            g.fill(right - 81, top + 9, right, top + 10, 0x66000000);
            if (gain > base) {
               g.fill(right - gain, top + 9, right - base, top + 10, alpha(SATURATION_GAIN, 0.35F + 0.6F * pulse));
            }

            if (base > 0) {
               g.fill(right - base, top + 9, right, top + 10, SATURATION);
            }
         }

         if (food == null || after <= level) {
            return;
         }

         boolean hunger = player.hasEffect(MobEffects.HUNGER);
         Identifier full = hunger ? FULL_HUNGER : FULL;
         Identifier half = hunger ? HALF_HUNGER : HALF;
         int spriteColor = alpha(0xFFFFFF, this.flash.get() ? 0.3F + 0.65F * pulse : 0.75F);
         for (int i = 0; i < 10; i++) {
            int value = i * 2 + 1;
            int x = right - i * 8 - 9;
            if (after > value && level < value + 1) {
               g.raw.blitSprite(RenderPipelines.GUI_TEXTURED, full, x, top, 9, 9, spriteColor);
            } else if (after == value && level < value) {
               g.raw.blitSprite(RenderPipelines.GUI_TEXTURED, half, x, top, 9, 9, spriteColor);
            }
         }

         if (this.outline.get()) {
            int span = 10 * 8 + 1 + 4;
            int originX = right - 81 - 2;
            int originY = top - 2;
            int rows = 13;
            boolean[] union = new boolean[span * rows];
            boolean[] fullMask = mask(full);
            boolean[] halfMask = mask(half);
            for (int i = 0; i < 10; i++) {
               int value = i * 2 + 1;
               boolean[] m = null;
               if (after > value && level < value + 1) {
                  m = fullMask;
               } else if (after == value && level < value) {
                  m = halfMask;
               }

               if (m == null) {
                  continue;
               }

               int ox = right - i * 8 - 9 - originX;
               for (int py = 0; py < 9; py++) {
                  for (int px = 0; px < 9; px++) {
                     if (m[py * 9 + px]) {
                        union[(py + 2) * span + ox + px] = true;
                     }
                  }
               }
            }

            int line = alpha(this.outlineRgb(), 0.6F + 0.4F * pulse);
            int halo = alpha(this.outlineRgb(), 0.12F + 0.18F * pulse);
            for (int py = 0; py < rows; py++) {
               for (int px = 0; px < span; px++) {
                  if (union[py * span + px]) {
                     continue;
                  }

                  boolean edge = filled(union, span, rows, px - 1, py) || filled(union, span, rows, px + 1, py)
                     || filled(union, span, rows, px, py - 1) || filled(union, span, rows, px, py + 1);
                  int color = 0;
                  if (edge) {
                     color = line;
                  } else if (filled(union, span, rows, px - 1, py - 1) || filled(union, span, rows, px + 1, py - 1)
                     || filled(union, span, rows, px - 1, py + 1) || filled(union, span, rows, px + 1, py + 1)
                     || filled(union, span, rows, px - 2, py) || filled(union, span, rows, px + 2, py)
                     || filled(union, span, rows, px, py - 2) || filled(union, span, rows, px, py + 2)) {
                     color = halo;
                  }

                  if (color != 0) {
                     g.fill(originX + px, originY + py, originX + px + 1, originY + py + 1, color);
                  }
               }
            }
         }
      } catch (RuntimeException e) {
         active = null;
      }
   }

   private float exhaustionLevel(Player player) {
      IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
      if (server == null) {
         return 0.0F;
      }

      ServerPlayer serverPlayer = server.getPlayerList().getPlayer(player.getUUID());
      return serverPlayer == null ? 0.0F : ((FoodDataAccessor)serverPlayer.getFoodData()).venti$exhaustion();
   }

   private float pulse() {
      if (!this.flash.get()) {
         return 0.6F;
      }

      double t = System.currentTimeMillis() % 100000L / 1000.0;
      return (float)(0.5 + 0.5 * Math.sin(t * Math.PI * 1.6));
   }

   private static boolean filled(boolean[] grid, int width, int height, int x, int y) {
      return x >= 0 && y >= 0 && x < width && y < height && grid[y * width + x];
   }

   private static boolean[] mask(Identifier sprite) {
      return MASKS.computeIfAbsent(sprite, FoodPreviewModule::loadMask);
   }

   private static boolean[] loadMask(Identifier sprite) {
      boolean[] out = new boolean[81];
      Identifier texture = Identifier.fromNamespaceAndPath(sprite.getNamespace(), "textures/gui/sprites/" + sprite.getPath() + ".png");
      try (java.io.InputStream in = Minecraft.getInstance().getResourceManager().open(texture);
           com.mojang.blaze3d.platform.NativeImage image = com.mojang.blaze3d.platform.NativeImage.read(in)) {
         int w = image.getWidth();
         int h = image.getHeight();
         for (int y = 0; y < 9; y++) {
            for (int x = 0; x < 9; x++) {
               out[y * 9 + x] = image.getPixel(x * w / 9, y * h / 9) >>> 24 > 24;
            }
         }
      } catch (Exception e) {
         for (int y = 1; y < 8; y++) {
            for (int x = 1; x < 8; x++) {
               out[y * 9 + x] = true;
            }
         }
      }

      return out;
   }

   private int outlineRgb() {
      return switch (this.outlineColor.get()) {
         case "White" -> 0xFFFFFF;
         case "Gold" -> 0xFFC23D;
         default -> HudModule.themeAccent() & 0xFFFFFF;
      };
   }

   private static int alpha(int rgb, float a) {
      int al = Math.max(0, Math.min(255, Math.round(a * 255.0F)));
      return al << 24 | rgb & 0xFFFFFF;
   }
}
