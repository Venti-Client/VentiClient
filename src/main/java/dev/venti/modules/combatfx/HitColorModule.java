package dev.venti.modules.combatfx;

import com.mojang.blaze3d.platform.NativeImage;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ColorSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.mixin.combatfx.CombatFxOverlayTextureAccessor;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;

@Environment(EnvType.CLIENT)
public final class HitColorModule extends Module {
   public static final int OVERLAY_V = 5;
   private static final String ALL = "All";
   private static final String PLAYERS = "Players";
   private static final String MOBS = "Mobs";
   private static HitColorModule instance;
   private final BooleanSetting themeAccent = this.add("theme-accent", new BooleanSetting("Use Theme Accent", true));
   private final ColorSetting color = this.add("color", new ColorSetting("Color", 0xFFFF3B47));
   private final NumberSetting strength = this.add("strength", new NumberSetting("Strength %", 45.0F, 5.0F, 100.0F).step(5.0F));
   private final ModeSetting targets = this.add("targets", new ModeSetting("Targets", ALL, ALL, PLAYERS, MOBS));
   private int painted;
   private boolean ready;

   public HitColorModule() {
      super("hit-color", "Hit Color", "Replaces the red flash entities get when hurt with your own color and strength.", ModuleCategory.RENDER);
      instance = this;
      this.color.visibleWhen(() -> !this.themeAccent.get());
      this.group("Tint/Color", this.themeAccent, this.color, this.strength);
      this.group("Tint/Targets", this.targets);
   }

   public static int overlay(LivingEntityRenderState state, int packed) {
      HitColorModule module = instance;
      if (module == null || !module.ready || !state.hasRedOverlay || !module.isEnabled()) {
         return packed;
      }

      boolean player = state instanceof AvatarRenderState;
      if (module.targets.is(PLAYERS) && !player || module.targets.is(MOBS) && player) {
         return packed;
      }

      return OverlayTexture.pack(packed & 0xFFFF, OVERLAY_V);
   }

   @Override
   protected void onEnable() {
      this.ready = false;
      this.paint();
   }

   @Override
   protected void onDisable() {
      this.ready = false;
   }

   @Override
   protected void onTick() {
      this.paint();
   }

   private void paint() {
      int rgb = (this.themeAccent.get() ? CombatDraw.accent() : this.color.argb()) & 0xFFFFFF;
      int alpha = Math.round((1.0F - this.strength.get() / 100.0F) * 255.0F);
      int argb = alpha << 24 | rgb;
      if (this.ready && argb == this.painted) {
         return;
      }

      Minecraft mc = Minecraft.getInstance();
      if (mc.gameRenderer == null) {
         return;
      }

      DynamicTexture texture = ((CombatFxOverlayTextureAccessor)mc.gameRenderer.overlayTexture()).venti$texture();
      NativeImage pixels = texture == null ? null : texture.getPixels();
      if (pixels == null) {
         return;
      }

      for (int y = 4; y < 8; y++) {
         for (int x = 0; x < 16; x++) {
            pixels.setPixel(x, y, argb);
         }
      }

      texture.upload();
      this.painted = argb;
      this.ready = true;
   }
}
