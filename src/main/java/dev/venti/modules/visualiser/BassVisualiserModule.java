package dev.venti.modules.visualiser;

import dev.venti.config.BooleanSetting;
import dev.venti.config.ColorSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;

public final class BassVisualiserModule extends Module {
   private final BooleanSetting onMediaHud = this.add("on-media-hud", new BooleanSetting("On Media HUD", true));
   private final BooleanSetting onYoutube = this.add("on-youtube", new BooleanSetting("On YouTube Video Card", true));
   private final ModeSetting style = this.add("style", new ModeSetting("Style", "Bars", "Bars", "Line"));
   private final ModeSetting placement = this.add("placement", new ModeSetting("Placement", "Inside", "Inside", "Above", "Around"));
   private final BooleanSetting mirrored = this.add("mirrored", new BooleanSetting("Mirrored", true));
   private final NumberSetting barCount = this.add("bar-count", new NumberSetting("Bar Count", 28.0F, 12.0F, 64.0F).step(1.0F));
   private final NumberSetting height = this.add("height", new NumberSetting("Height", 26.0F, 8.0F, 80.0F).step(1.0F));
   private final NumberSetting thickness = this.add("thickness", new NumberSetting("Line Thickness", 2.0F, 1.0F, 6.0F).step(0.5F));
   private final NumberSetting scream = this.add("scream", new NumberSetting("Loudness Reaction", 1.0F, 0.0F, 3.0F).step(0.1F));
   private final NumberSetting sensitivity = this.add("sensitivity", new NumberSetting("Sensitivity", 1.0F, 0.2F, 3.0F).step(0.05F));
   private final ModeSetting colorMode = this.add("color-mode", new ModeSetting("Color", "Card Accent", "Card Accent", "Custom"));
   private final ColorSetting color = this.add("custom-color", new ColorSetting("Custom Color", 0xFF1ED760));

   public BassVisualiserModule() {
      super("bass-visualiser", "Bass Visualiser", "Bars or a line that jump on the bass, on the Media HUD and the YouTube video card.", ModuleCategory.HUD, false);
      this.barCount.visibleWhen(() -> "Bars".equals(this.style.get()));
      this.thickness.visibleWhen(() -> "Line".equals(this.style.get()));
      this.scream.visibleWhen(() -> "Line".equals(this.style.get()));
      this.color.visibleWhen(() -> "Custom".equals(this.colorMode.get()));
      this.group("Visualiser/Show On", this.onMediaHud, this.onYoutube);
      this.group("Visualiser/Look", this.style, this.placement, this.mirrored, this.barCount, this.height, this.thickness, this.scream, this.sensitivity);
      this.group("Visualiser/Color", this.colorMode, this.color);
   }

   static BassVisualiserModule active() {
      BassVisualiserModule module = Modules.get(BassVisualiserModule.class);
      return module != null && module.isEnabled() ? module : null;
   }

   public static boolean wantsMediaHud() {
      BassVisualiserModule module = active();
      return module != null && module.onMediaHud.get();
   }

   public static boolean wantsYoutube() {
      BassVisualiserModule module = active();
      return module != null && module.onYoutube.get();
   }

   @Override
   protected void onTick() {
      SpotifyAudio.get().setWanted(this.onMediaHud.get() && SpotifyAudio.spotifyOnHud());
   }

   @Override
   protected void onDisable() {
      SpotifyAudio.get().setWanted(false);
   }

   boolean line() {
      return "Line".equals(this.style.get());
   }

   String placement() {
      return this.placement.get();
   }

   boolean mirrored() {
      return this.mirrored.get();
   }

   int barCount() {
      return Math.round(this.barCount.get());
   }

   float height() {
      return this.height.get();
   }

   float thickness() {
      return this.thickness.get();
   }

   float scream() {
      return this.scream.get();
   }

   float sensitivity() {
      return this.sensitivity.get();
   }

   int color(int accent) {
      return "Custom".equals(this.colorMode.get()) ? this.color.argb() : accent;
   }
}
