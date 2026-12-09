package dev.venti.gui;

import dev.venti.config.BooleanSetting;
import dev.venti.config.ColorSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.config.StringSetting;
import dev.venti.gui.image.ThemeImages;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class Theme extends Module {
   public static final String[] IMAGE_TYPES = {"png", "jpg", "jpeg", "gif"};
   final ModeSetting guiStyle = this.add("gui-style", new ModeSetting("GUI Style", "Venti", "Venti", "Panels"));
   final ModeSetting tabBar = this.add("tab-bar", new ModeSetting("Tab Bar Position", "Left", "Top", "Bottom", "Left", "Right"));
   final ModeSetting moduleView = this.add("module-view", new ModeSetting("Module View", "List", "List", "Grid"));
   final ModeSetting descriptions = this.add("descriptions", new ModeSetting("Descriptions", "Mouse", "Mouse", "Off"));
   final ColorSetting accent = this.add("accent", new ColorSetting("Accent Color", 0xFF3D6FE8));
   final ColorSetting panel = this.add("panel", new ColorSetting("Panel Color", 0xFF111026));
   final NumberSetting panelOpacity = this.add("panel-opacity", new NumberSetting("Panel Opacity", 0.94F, 0.3F, 1.0F).step(0.01F));
   final BooleanSetting starAccent = this.add("star-accent", new BooleanSetting("Star Follows Accent", false));
   final ColorSetting starColor = this.add("star-color", new ColorSetting("Favorite Star Color", 0xFFF5C46B));
   final ColorSetting starOffColor = this.add("star-off-color", new ColorSetting("Unstarred Star Color", 0xFF4A4775));
   final StringSetting headerImage = this.add("header-image", new StringSetting("Header Image", "").files(IMAGE_TYPES));
   final NumberSetting headerHeight = this.add("header-height", new NumberSetting("Header Height", 120.0F, 70.0F, 220.0F).step(1.0F));
   final NumberSetting headerX = this.add("header-x", new NumberSetting("Header Focus X", 0.5F, 0.0F, 1.0F).step(0.05F));
   final NumberSetting headerY = this.add("header-y", new NumberSetting("Header Focus Y", 0.4F, 0.0F, 1.0F).step(0.05F));
   final StringSetting backgroundImage = this.add("background-image", new StringSetting("Background Image", "").files(IMAGE_TYPES));
   final NumberSetting backgroundOpacity = this.add("background-opacity", new NumberSetting("Background Image Opacity", 0.25F, 0.05F, 1.0F).step(0.05F));
   final NumberSetting rounding = this.add("rounding", new NumberSetting("Corner Radius", 10.0F, 0.0F, 16.0F).step(1.0F));
   final NumberSetting uiScale = this.add("ui-scale", new NumberSetting("UI Scale", 1.0F, 0.75F, 1.5F).step(0.05F));
   final StringSetting favorites = this.add("favorites", new StringSetting("Favorites", ""));

   public Theme() {
      super("theme", "Theme", "Colors and pictures for the Venti GUI. Pick a PNG, JPG or animated GIF for the header and background.", ModuleCategory.MISC, true);
      this.headerX.visibleWhen(() -> !this.headerImage.get().isBlank());
      this.headerY.visibleWhen(() -> !this.headerImage.get().isBlank());
      this.headerHeight.visibleWhen(() -> !this.headerImage.get().isBlank());
      this.backgroundOpacity.visibleWhen(() -> !this.backgroundImage.get().isBlank());
      this.starColor.visibleWhen(() -> !this.starAccent.get());
      this.favorites.visibleWhen(() -> false);
      this.tabBar.visibleWhen(() -> !this.panelsStyle());
      ThemeImages.get().addUser(this.headerImage::get);
      ThemeImages.get().addUser(this.backgroundImage::get);
   }

   public static Theme get() {
      return Modules.get(Theme.class);
   }

   public boolean panelsStyle() {
      return this.guiStyle.is("Panels");
   }

   public int accentRgb() {
      return this.accent.argb() & 0xFFFFFF;
   }

   public static String keyName(int key) {
      return ClickGui.keyName(key);
   }

   private Set<String> favoriteIds() {
      Set<String> out = new LinkedHashSet<>();
      for (String id : this.favorites.get().split(",")) {
         if (!id.isBlank()) {
            out.add(id.strip());
         }
      }

      return out;
   }

   public boolean isFavorite(Module module) {
      return this.favoriteIds().contains(module.id());
   }

   public void toggleFavorite(Module module) {
      Set<String> ids = this.favoriteIds();
      if (!ids.remove(module.id())) {
         ids.add(module.id());
      }

      this.favorites.set(String.join(",", ids));
      this.settings().save();
   }

   public List<Module> ordered() {
      Set<String> pinned = this.favoriteIds();
      List<Module> out = new ArrayList<>(Modules.sorted());
      out.sort(java.util.Comparator.<Module>comparingInt(m -> m.category().ordinal()).thenComparing(m -> !pinned.contains(m.id())));
      return out;
   }

   int starArgb(boolean pinned, float hover) {
      int base = pinned ? (this.starAccent.get() ? this.accent.argb() : this.starColor.argb()) : this.starOffColor.argb();
      return brighten(base | 0xFF000000, 0.28F * hover);
   }

   static int brighten(int argb, float amount) {
      int out = argb & 0xFF000000;
      for (int shift = 0; shift < 24; shift += 8) {
         int c = argb >> shift & 0xFF;
         out |= Math.round(c + (255 - c) * Math.max(0.0F, Math.min(1.0F, amount))) << shift;
      }

      return out;
   }

   static String groupOf(String key) {
      return switch (key) {
         case "gui-style", "tab-bar", "module-view", "descriptions", "rounding", "ui-scale" -> "Layout";
         case "accent", "panel", "panel-opacity" -> "Colors";
         case "star-accent", "star-color", "star-off-color" -> "Favorite Stars";
         case "header-image", "header-height", "header-x", "header-y" -> "Header Image";
         case "background-image", "background-opacity" -> "Background Image";
         default -> "General";
      };
   }

   public float scale() {
      return this.uiScale.get();
   }
}
