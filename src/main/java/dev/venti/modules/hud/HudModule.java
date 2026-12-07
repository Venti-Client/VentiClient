package dev.venti.modules.hud;

import dev.venti.config.ActionSetting;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ColorSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.config.Setting;
import dev.venti.gui.Theme;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;

public final class HudModule extends Module {
   private static final int DEFAULT_ACCENT = 0xFFF0435A;
   private final BooleanSetting moduleList = this.add("module-list", new BooleanSetting("Module List", true));
   private final BooleanSetting potions = this.add("potions", new BooleanSetting("Potions", true));
   private final BooleanSetting armorStatus = this.add("armor-status", new BooleanSetting("Armor HUD", true));
   private final ModeSetting armorLayout = this.add("armor-layout", new ModeSetting("Armor Layout", "Row", "Row", "Column"));
   private final ModeSetting armorWear = this.add("armor-wear", new ModeSetting("Wear As", "Gauge", "Gauge", "Percent", "Gauge + Percent"));
   private final BooleanSetting armorHands = this.add("armor-hands", new BooleanSetting("Include Hands", false));
   private final BooleanSetting itemCooldowns = this.add("item-cooldowns", new BooleanSetting("Item Cooldowns", true));
   private final ModeSetting cooldownStyle = this.add(
      "cooldown-dial", new ModeSetting("Cooldown Style", "Radial", "Radial", "Bars", "Chips", "Halo", "Sandbar")
   );
   private final BooleanSetting cooldownNames = this.add("cooldown-names", new BooleanSetting("Show Names", true));
   private final NumberSetting cooldownMax = this.add("cooldown-max", new NumberSetting("Max Entries", 6.0F, 1.0F, 12.0F).step(1.0F));
   private final BooleanSetting shadow = this.add("shadow", new BooleanSetting("Shadow", true));
   private final ColorSetting background = this.add("background", new ColorSetting("Background Color", 0xFF140F22));
   private final BooleanSetting wave = this.add("gradient-wave", new BooleanSetting("Moving Gradient", true));
   private final NumberSetting rowOpacity = this.add("row-opacity", new NumberSetting("List Opacity", 0.6F, 0.2F, 1.0F).step(0.01F));
   private final NumberSetting rounding = this.add("rounding", new NumberSetting("Corner Radius", 8.0F, 0.0F, 16.0F).step(1.0F));
   private final BooleanSetting customAccent = this.add("custom-accent", new BooleanSetting("Custom Accent", false));
   private final ColorSetting accentColor = this.add("accent-color", new ColorSetting("Accent Color", -13338378));
   private final ColorSetting accentColor2 = this.add("accent-color-2", new ColorSetting("Accent Gradient End", 0xFFD06BFF));
   private final ActionSetting resetLayout = this.add("reset-layout", new ActionSetting("Reset Layout", HudRenderer::requestLayoutReset));

   public HudModule() {
      super("hud", "HUD", "Module list, potions, armor and item cooldowns. Drag and scroll the elements while this page is open.", ModuleCategory.HUD, true);
      this.accentColor.visibleWhen(this.customAccent::get);
      this.accentColor2.visibleWhen(this.customAccent::get);
      this.armorLayout.visibleWhen(this.armorStatus::get);
      this.armorWear.visibleWhen(this.armorStatus::get);
      this.armorHands.visibleWhen(this.armorStatus::get);
      this.cooldownStyle.visibleWhen(this.itemCooldowns::get);
      this.cooldownNames.visibleWhen(() -> this.itemCooldowns.get() && this.cooldownStyle.is("Radial"));
      this.cooldownMax.visibleWhen(this.itemCooldowns::get);
   }

   public static HudModule get() {
      return Modules.get(HudModule.class);
   }

   boolean moduleList() {
      return this.moduleList.get();
   }

   boolean potions() {
      return this.potions.get();
   }

   boolean armorStatus() {
      return this.armorStatus.get();
   }

   boolean armorColumn() {
      return this.armorLayout.is("Column");
   }

   boolean armorHands() {
      return this.armorHands.get();
   }

   boolean itemCooldowns() {
      return this.itemCooldowns.get();
   }

   CooldownTray.Style cooldownStyle() {
      return switch (this.cooldownStyle.get()) {
         case "Bars" -> CooldownTray.Style.BARS;
         case "Chips" -> CooldownTray.Style.CHIPS;
         case "Halo" -> CooldownTray.Style.HALO;
         case "Sandbar" -> CooldownTray.Style.SANDBAR;
         default -> CooldownTray.Style.RADIAL;
      };
   }

   boolean cooldownNames() {
      return this.cooldownNames.get();
   }

   int cooldownMaxEntries() {
      return Math.max(1, Math.round(this.cooldownMax.get()));
   }

   boolean shadow() {
      return this.shadow.get();
   }

   float rounding() {
      return this.rounding.get();
   }

   int fill() {
      float opacity = this.rowOpacity.get();
      int a = Math.round(Math.max(0.0F, Math.min(1.0F, opacity)) * 255.0F);
      return HudChrome.abgr(this.background.argb() & 0xFFFFFF | a << 24);
   }

   int accentArgb() {
      return this.customAccent.get() ? this.accentColor.argb() | 0xFF000000 : themeAccent();
   }

   int accent2Argb() {
      if (this.customAccent.get()) {
         return this.accentColor2.argb() | 0xFF000000;
      }

      return themeAccent2();
   }

   boolean wave() {
      return this.wave.get();
   }

   static int themeAccent() {
      Theme theme = Theme.get();
      return theme != null ? theme.guiAccentArgb() | 0xFF000000 : DEFAULT_ACCENT;
   }

   static int themeAccent2() {
      Theme theme = Theme.get();
      if (theme == null) {
         return 0xFFD06BFF;
      }

      return theme.oldGui() ? HudChrome.mix(themeAccent(), 0xFFFFFFFF, 0.35F) : theme.accent2Argb();
   }

   ArmorWear armorWear() {
      return switch (this.armorWear.get()) {
         case "Percent" -> ArmorWear.PERCENT;
         case "Gauge + Percent" -> ArmorWear.BOTH;
         default -> ArmorWear.GAUGE;
      };
   }

   enum ArmorWear {
      GAUGE,
      PERCENT,
      BOTH;
   }
}
