package dev.venti.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.venti.config.ActionSetting;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ColorSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.config.Setting;
import dev.venti.config.StringListSetting;
import dev.venti.config.StringSetting;
import dev.venti.gui.image.ThemeImages;
import dev.venti.imgui.ImGuiManager;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.modules.hud.HotkeysModule;
import dev.venti.modules.hud.HudModule;
import dev.venti.modules.spotify.SpotifyHud;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import imgui.flag.ImDrawFlags;
import imgui.flag.ImGuiCol;
import imgui.flag.ImGuiColorEditFlags;
import imgui.flag.ImGuiCond;
import imgui.flag.ImGuiKey;
import imgui.flag.ImGuiStyleVar;
import imgui.flag.ImGuiWindowFlags;
import imgui.type.ImString;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
//? if >=26.3 {
/*import dev.venti.compat.Keys;
*///?} else {
import org.lwjgl.glfw.GLFW;
//?}

/**
 * The Venti click GUI: a tab bar (brand, category tabs, Theme and Configs) on the side Theme picks, a page header with search and the
 * list/grid switch, module tiles with a status edge, a pin star and a key chip, and per-module pages whose settings
 * sit in grouped cards under a header with the switch and the key bind.
 */
final class ClickGui {
   static final int ROW_HOVER = 0x14FFFFFF;
   static final int CONTROL = 0xFF2C282E;
   static final int CONTROL_HOVER = 0xFF39343C;
   static final int TEXT = 0xFFEDEDED;
   static final int TEXT_DIM = 0xFF9C979E;
   static final int TEXT_FAINT = 0xFF6E6A82;
   static final int DIVIDER = 0x1AFFFFFF;
   static final int DANGER = 0xFFF0707A;
   /** Height of the top/bottom bar; the brand block sits in its left end exactly where the old sidebar had it. */
   private static final float TOP_BAR = 58.0F;
   /** Width of the left/right bar, and of its slim icon rail on narrow windows (below {@link #SIDE_COMPACT_BELOW}). */
   private static final float SIDE_BAR = 140.0F;
   private static final float SIDE_BAR_COMPACT = 58.0F;
   private static final float SIDE_COMPACT_BELOW = 760.0F;
   private final float[] number = new float[1];
   private final float[] color = new float[4];
   private final ImString text = new ImString(512);
   private final ImString search = new ImString(64);
   /** The search box takes the keyboard when the menu opens, so you can type a module name straight away. */
   private boolean focusSearch = true;
   private boolean searchActive;
   private static final int PAGE_FADE = "venti.page.fade".hashCode();
   private static final int TAB_X = "venti.tab.x".hashCode();
   private static final int TAB_W = "venti.tab.w".hashCode();
   private static final int TAB_A = "venti.tab.a".hashCode();
   private static final int TAB_Y = "venti.tab.y".hashCode();
   private static final int BAR_IN = "venti.bar.in".hashCode();
   private static final int SIDE_W = "venti.bar.side".hashCode();
   private String lastBar = "";
   /** Window corners the content area touches (the header banner rounds those), set by the tab bar each frame. */
   private int contentCorners = ImDrawFlags.RoundCornersNone;
   private String lastView = "";
   private ModuleCategory category = ModuleCategory.RENDER;
   private Module open;
   private boolean configs;
   private StringSetting picking;
   private Module binding;
   private boolean[] keysAtBindStart;
   private boolean closeRequested;
   private final PanelsGui panels = new PanelsGui(this);
   private final ConfigsPage configsPage = new ConfigsPage();

   boolean closeRequested() {
      return this.closeRequested;
   }

   /** HUD layout editing: the Spotify, HUD or Hotkeys page is open. */
   boolean editingHud() {
      return this.open instanceof SpotifyHud || this.open instanceof HudModule || this.open instanceof HotkeysModule || this.open instanceof dev.venti.modules.hud.FpsCounterModule
         || this.open instanceof dev.venti.modules.rivals.RivalsModule;
   }

   void saveAll() {
      for (Module module : Modules.all()) {
         module.settings().save();
      }
   }

   void render() {
      Theme theme = Theme.get();
      float s = ImGuiManager.getInstance().uiScale();
      int accent = abgr(theme.accent.argb());
      this.takePickedFile();
      ImGui.setNextWindowPos(ImGui.getIO().getDisplaySizeX() * 0.5F, ImGui.getIO().getDisplaySizeY() * 0.5F, ImGuiCond.FirstUseEver, 0.5F, 0.5F);
      ImGui.setNextWindowSize(820.0F * s, 560.0F * s, ImGuiCond.FirstUseEver);
      ImGui.setNextWindowSizeConstraints(580.0F * s, 380.0F * s, 4000.0F, 4000.0F);
      float r = theme.rounding.get() * s;
      ImGui.pushStyleVar(ImGuiStyleVar.WindowRounding, r);
      ImGui.pushStyleVar(ImGuiStyleVar.ChildRounding, r);
      ImGui.pushStyleVar(ImGuiStyleVar.FrameRounding, Math.min(r, 7.0F * s));
      ImGui.pushStyleVar(ImGuiStyleVar.PopupRounding, 6.0F * s);
      ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, 0.0F, 0.0F);
      ImGui.pushStyleVar(ImGuiStyleVar.ItemSpacing, 8.0F * s, 0.0F);
      ImGui.pushStyleVar(ImGuiStyleVar.ScrollbarSize, 6.0F * s);
      ImGui.pushStyleVar(ImGuiStyleVar.WindowBorderSize, 1.0F);
      int panel = abgr(withAlpha(theme.panel.argb(), theme.panelOpacity.get()));
      ImGui.pushStyleColor(ImGuiCol.WindowBg, panel);
      ImGui.pushStyleColor(ImGuiCol.ChildBg, 0);
      ImGui.pushStyleColor(ImGuiCol.Border, abgr(0x26FFFFFF));
      ImGui.pushStyleColor(ImGuiCol.FrameBg, abgr(CONTROL));
      ImGui.pushStyleColor(ImGuiCol.FrameBgHovered, abgr(CONTROL_HOVER));
      ImGui.pushStyleColor(ImGuiCol.FrameBgActive, abgr(CONTROL_HOVER));
      ImGui.pushStyleColor(ImGuiCol.Button, abgr(CONTROL));
      ImGui.pushStyleColor(ImGuiCol.ButtonHovered, abgr(CONTROL_HOVER));
      ImGui.pushStyleColor(ImGuiCol.ButtonActive, accent);
      ImGui.pushStyleColor(ImGuiCol.SliderGrab, accent);
      ImGui.pushStyleColor(ImGuiCol.SliderGrabActive, accent);
      ImGui.pushStyleColor(ImGuiCol.Header, abgr(CONTROL_HOVER));
      ImGui.pushStyleColor(ImGuiCol.HeaderHovered, abgr(CONTROL_HOVER));
      ImGui.pushStyleColor(ImGuiCol.PopupBg, abgr(0xF8221E24));
      ImGui.pushStyleColor(ImGuiCol.Text, abgr(TEXT));
      ImGui.pushStyleColor(ImGuiCol.ScrollbarBg, 0);
      ImGui.pushStyleColor(ImGuiCol.ScrollbarGrab, abgr(0x40FFFFFF));
      ImGui.pushStyleColor(ImGuiCol.CheckMark, accent);
      int colors = 18;
      if (theme.panelsStyle()) {
         this.panels.render(theme, s, accent);
      } else {
         if (ImGui.begin("Venti##venti_gui", ImGuiWindowFlags.NoTitleBar | ImGuiWindowFlags.NoCollapse | ImGuiWindowFlags.NoScrollbar)) {
            this.backgroundImage(theme, r);
            float[] area = this.tabBar(theme, s, accent);
            String view = this.configs ? "cfg" : this.open != null ? "m:" + this.open.id() : this.search.get().isBlank() ? "c:" + this.category.name() : "s";
            if (!view.equals(this.lastView)) {
               this.lastView = view;
               GuiAnim.set(PAGE_FADE, 0.0F);
            }

            float page = GuiAnim.ease(GuiAnim.approach(PAGE_FADE, 1.0F, 9.0F));
            float slide = (1.0F - page) * 10.0F * s;
            ImGui.setCursorPos(area[0], area[1] + slide);
            ImGui.pushStyleVar(ImGuiStyleVar.Alpha, Math.max(0.02F, page));
            ImGui.beginChild("##content", Math.max(1.0F, area[2]), Math.max(1.0F, area[3] - slide), false);
            this.watermark(s, accent);
            if (this.configs) {
               this.configsPage.render(this, s, accent);
            } else if (this.open == null) {
               this.moduleList(theme, s, accent);
            } else {
               this.modulePage(this.open, theme, s, accent);
            }

            ImGui.endChild();
            ImGui.popStyleVar();
         }

         ImGui.end();
      }
      ImGui.popStyleColor(colors);
      ImGui.popStyleVar(8);
      this.listenForBind();
      // An empty, focused search box doesn't hold Escape back, so one press still closes the menu.
      boolean typing = ImGui.getIO().getWantTextInput() && !(this.searchActive && this.search.get().isEmpty());
      if (this.binding == null && ImGui.isKeyPressed(ImGuiKey.Escape) && !typing && !ImGui.isPopupOpen("", 384)) {
         if (this.configs && !theme.panelsStyle()) {
            if (!this.configsPage.back()) {
               this.configs = false;
            }
         } else if (this.open != null && !theme.panelsStyle()) {
            this.open = null;
         } else {
            this.closeRequested = true;
         }
      }
   }

   private void backgroundImage(Theme theme, float rounding) {
      ThemeImages.Texture texture = ThemeImages.get().texture(theme.backgroundImage.get());
      if (texture != null) {
         float x = ImGui.getWindowPosX();
         float y = ImGui.getWindowPosY();
         float w = ImGui.getWindowWidth();
         float h = ImGui.getWindowHeight();
         float[] uv = cover(texture, w, h, 0.5F, 0.5F);
         int tint = abgr(withAlpha(0xFFFFFFFF, theme.backgroundOpacity.get()));
         ImGui.getWindowDrawList().addImageRounded(texture.id(), x, y, x + w, y + h, uv[0], uv[1], uv[2], uv[3], tint, rounding);
      }
   }

   // ---- tab bar ----

   /** The category the tabs highlight, or null (search, Configs or the Theme page). */
   private ModuleCategory selectedCategory() {
      if (!this.configs && this.search.get().isBlank()) {
         if (this.open == null) {
            return this.category;
         }

         if (!(this.open instanceof Theme)) {
            return this.open.category();
         }
      }

      return null;
   }

   /**
    * Draws the tab bar on the side Theme > Tab Bar Position picks and returns the content area left over, as
    * {x, y, width, height} relative to the window. Switching sides slides the bar in from its new edge.
    */
   private float[] tabBar(Theme theme, float s, int accent) {
      String pos = theme.tabBar.get();
      if (!pos.equals(this.lastBar)) {
         if (!this.lastBar.isEmpty()) {
            GuiAnim.set(BAR_IN, 0.0F);
            GuiAnim.set(PAGE_FADE, 0.0F);
         }

         this.lastBar = pos;
      }

      float in = GuiAnim.ease(GuiAnim.approach(BAR_IN, 1.0F, 7.0F));
      float x = ImGui.getWindowPosX();
      float y = ImGui.getWindowPosY();
      float w = ImGui.getWindowWidth();
      float h = ImGui.getWindowHeight();
      switch (pos) {
         case "Bottom" -> {
            float t = TOP_BAR * s;
            this.horizontalBar(theme, s, accent, x, y + h - t + (1.0F - in) * t, w, t, false);
            this.contentCorners = ImDrawFlags.RoundCornersTop;
            return new float[]{0.0F, 0.0F, w, h - t};
         }
         case "Left", "Right" -> {
            boolean left = pos.equals("Left");
            boolean compact = w < SIDE_COMPACT_BELOW * s;
            float t = GuiAnim.approach(SIDE_W, (compact ? SIDE_BAR_COMPACT : SIDE_BAR) * s, 14.0F);
            float bx = left ? x - (1.0F - in) * t : x + w - t + (1.0F - in) * t;
            this.verticalBar(theme, s, accent, bx, y, t, h, left, !compact && t > (SIDE_BAR - 8.0F) * s);
            this.contentCorners = left ? ImDrawFlags.RoundCornersTopRight : ImDrawFlags.RoundCornersTopLeft;
            return new float[]{left ? t : 0.0F, 0.0F, w - t, h};
         }
         default -> {
            float t = TOP_BAR * s;
            this.horizontalBar(theme, s, accent, x, y - (1.0F - in) * t, w, t, true);
            this.contentCorners = ImDrawFlags.RoundCornersNone;
            return new float[]{0.0F, t, w, h - t};
         }
      }
   }

   /** The brand mark, name and subtitle, laid out from the bar's corner exactly as the top bar always had them. */
   private static void brand(ImDrawList dl, float x, float y, float s, int accent, boolean withName) {
      float markX = x + 22.0F * s;
      float markY = y + 26.0F * s;
      dl.addCircleFilled(markX, markY, 9.0F * s, withAlphaAbgr(accent, 0.25F), 20);
      dl.addCircle(markX, markY, 9.0F * s, accent, 20, 1.5F * s);
      dl.addLine(markX - 4.0F * s, markY - 3.0F * s, markX, markY + 4.0F * s, accent, 1.8F * s);
      dl.addLine(markX, markY + 4.0F * s, markX + 4.0F * s, markY - 3.0F * s, accent, 1.8F * s);
      if (withName) {
         dl.addText(ImGuiManager.getInstance().categoryFont(), Math.round(18.0F * s), x + 38.0F * s, y + 14.0F * s, abgr(TEXT), "Venti");
         dl.addText(ImGuiManager.getInstance().smallFont(), Math.round(12.0F * s), x + 38.0F * s, y + 33.0F * s, abgr(TEXT_DIM), "Client");
      }
   }

   /** The top or bottom bar; {@code top} puts the accent strip on the lower edge, otherwise on the upper one. */
   private void horizontalBar(Theme theme, float s, int accent, float x, float y, float w, float h, boolean top) {
      ImDrawList dl = ImGui.getWindowDrawList();
      dl.addRectFilled(x, y, x + w, y + h, abgr(0x38000000), theme.rounding.get() * s, top ? ImDrawFlags.RoundCornersTop : ImDrawFlags.RoundCornersBottom);
      // A soft accent strip along the edge facing the content, brightest in the middle.
      float mid = x + w * 0.5F;
      int clear = withAlphaAbgr(accent, 0.0F);
      int glow = withAlphaAbgr(accent, 0.55F);
      float sy = top ? y + h - 1.5F * s : y;
      dl.addRectFilledMultiColor(x, sy, mid, sy + 1.5F * s, clear, glow, glow, clear);
      dl.addRectFilledMultiColor(mid, sy, x + w, sy + 1.5F * s, glow, clear, clear, glow);
      float ly = top ? y + h - 0.5F : y + 0.5F;
      dl.addLine(x, ly, x + w, ly, abgr(DIVIDER));
      brand(dl, x, y, s, accent, true);
      float brandEnd = x + 108.0F * s;
      dl.addLine(brandEnd, y + 16.0F * s, brandEnd, y + h - 16.0F * s, abgr(DIVIDER));
      // Category tabs; a single highlight pill slides to the selected one.
      ImFont font = ImGuiManager.getInstance().categoryFont();
      float fontPx = 14.5F * s;
      ModuleCategory[] cats = ModuleCategory.values();
      float iconsW = 2.0F * 34.0F * s + 8.0F * s + 16.0F * s;
      float room = x + w - iconsW - (brandEnd + 14.0F * s);
      float full = 0.0F;
      for (ModuleCategory each : cats) {
         full += tabWidth(font, fontPx, each.label, true, s) + 4.0F * s;
      }

      boolean labels = full <= room;
      ModuleCategory selectedCat = this.selectedCategory();
      float tx = brandEnd + 14.0F * s;
      float tabH = 32.0F * s;
      float ty = y + (h - tabH) * 0.5F;
      float selX = Float.NaN;
      float selW = 0.0F;
      float[] xs = new float[cats.length];
      float[] ws = new float[cats.length];
      for (int i = 0; i < cats.length; i++) {
         ModuleCategory each = cats[i];
         boolean selected = each == selectedCat;
         float tw = tabWidth(font, fontPx, each.label, labels || selected, s);
         xs[i] = tx;
         ws[i] = tw;
         if (selected) {
            selX = tx;
            selW = tw;
         }

         tx += tw + 4.0F * s;
      }

      float pillA = GuiAnim.approach(TAB_A, Float.isNaN(selX) ? 0.0F : 1.0F, 12.0F);
      if (!Float.isNaN(selX)) {
         float px = GuiAnim.approach(TAB_X, selX - x, 14.0F) + x;
         float pw = GuiAnim.approach(TAB_W, selW, 14.0F);
         dl.addRectFilled(px, ty, px + pw, ty + tabH, withAlphaAbgr(accent, 0.18F * pillA), 9.0F * s);
         dl.addRect(px, ty, px + pw, ty + tabH, withAlphaAbgr(accent, 0.35F * pillA), 9.0F * s, 0, 1.0F);
      } else if (pillA > 0.01F) {
         float px = GuiAnim.approach(TAB_X, 0.0F, 0.0F) + x;
         float pw = GuiAnim.approach(TAB_W, 0.0F, 0.0F);
         dl.addRectFilled(px, ty, px + pw, ty + tabH, withAlphaAbgr(accent, 0.18F * pillA), 9.0F * s);
      }

      for (int i = 0; i < cats.length; i++) {
         this.tab(cats[i], cats[i] == selectedCat, labels, xs[i], ty, ws[i], tabH, font, fontPx, s, accent);
      }

      // Theme and Configs as round icon buttons on the right.
      float bx = x + w - 16.0F * s - 34.0F * s;
      this.configsButton(bx, ty - 1.0F * s, s, accent);
      bx -= 34.0F * s + 8.0F * s;
      this.themeButton(theme, bx, ty - 1.0F * s, s, accent);
   }

   /**
    * The left or right bar: the brand at the top, the category tabs stacked under it and Theme and Configs at the
    * bottom. Without {@code labels} (narrow windows) it is a slim icon rail and the tabs name themselves on hover.
    */
   private void verticalBar(Theme theme, float s, int accent, float x, float y, float w, float h, boolean left, boolean labels) {
      ImDrawList dl = ImGui.getWindowDrawList();
      dl.addRectFilled(x, y, x + w, y + h, abgr(0x38000000), theme.rounding.get() * s, left ? ImDrawFlags.RoundCornersLeft : ImDrawFlags.RoundCornersRight);
      // The accent strip runs down the edge facing the content, brightest halfway down.
      float mid = y + h * 0.5F;
      int clear = withAlphaAbgr(accent, 0.0F);
      int glow = withAlphaAbgr(accent, 0.55F);
      float sx = left ? x + w - 1.5F * s : x;
      dl.addRectFilledMultiColor(sx, y, sx + 1.5F * s, mid, clear, clear, glow, glow);
      dl.addRectFilledMultiColor(sx, mid, sx + 1.5F * s, y + h, glow, glow, clear, clear);
      float lx = left ? x + w - 0.5F : x + 0.5F;
      dl.addLine(lx, y, lx, y + h, abgr(DIVIDER));
      // Brand in the top corner (the mark alone, centred, on the slim rail).
      brand(dl, labels ? x : x + w * 0.5F - 22.0F * s, y, s, accent, labels);
      float brandEnd = y + 54.0F * s;
      dl.addLine(x + 16.0F * s, brandEnd, x + w - 16.0F * s, brandEnd, abgr(DIVIDER));
      ImFont font = ImGuiManager.getInstance().categoryFont();
      float fontPx = 14.5F * s;
      ModuleCategory[] cats = ModuleCategory.values();
      ModuleCategory selectedCat = this.selectedCategory();
      float tabH = 32.0F * s;
      float tabW = labels ? w - 20.0F * s : 34.0F * s;
      float tx = labels ? x + 10.0F * s : x + (w - tabW) * 0.5F;
      float ty = brandEnd + 12.0F * s;
      float selY = Float.NaN;
      for (int i = 0; i < cats.length; i++) {
         if (cats[i] == selectedCat) {
            selY = ty + i * (tabH + 4.0F * s);
         }
      }

      float pillA = GuiAnim.approach(TAB_A, Float.isNaN(selY) ? 0.0F : 1.0F, 12.0F);
      if (!Float.isNaN(selY)) {
         float py = GuiAnim.approach(TAB_Y, selY - y, 14.0F) + y;
         dl.addRectFilled(tx, py, tx + tabW, py + tabH, withAlphaAbgr(accent, 0.18F * pillA), 9.0F * s);
         dl.addRect(tx, py, tx + tabW, py + tabH, withAlphaAbgr(accent, 0.35F * pillA), 9.0F * s, 0, 1.0F);
      } else if (pillA > 0.01F) {
         float py = GuiAnim.approach(TAB_Y, 0.0F, 0.0F) + y;
         dl.addRectFilled(tx, py, tx + tabW, py + tabH, withAlphaAbgr(accent, 0.18F * pillA), 9.0F * s);
      }

      for (int i = 0; i < cats.length; i++) {
         this.tab(cats[i], cats[i] == selectedCat, labels, tx, ty + i * (tabH + 4.0F * s), tabW, tabH, font, fontPx, s, accent);
      }

      // Theme and Configs at the bottom: side by side, or stacked on the slim rail.
      float size = 34.0F * s;
      float by = y + h - 16.0F * s - size;
      if (labels) {
         float cx = x + w * 0.5F;
         this.themeButton(theme, cx - 4.0F * s - size, by, s, accent);
         this.configsButton(cx + 4.0F * s, by, s, accent);
      } else {
         float bx = x + (w - size) * 0.5F;
         this.configsButton(bx, by, s, accent);
         this.themeButton(theme, bx, by - size - 8.0F * s, s, accent);
      }
   }

   /** One category tab: hover wash, icon and (if {@code labels} or selected and room allows) its name. */
   private void tab(ModuleCategory each, boolean selected, boolean labels, float x, float y, float w, float h, ImFont font, float fontPx, float s, int accent) {
      ImDrawList dl = ImGui.getWindowDrawList();
      ImGui.setCursorScreenPos(x, y);
      String id = "##tab_" + each.name();
      if (ImGui.invisibleButton(id, w, h)) {
         this.category = each;
         this.open = null;
         this.configs = false;
         this.search.set("");
      }

      boolean named = labels || selected && w > 40.0F * s;
      boolean hovered = ImGui.isItemHovered();
      if (hovered && !named) {
         ImGui.setTooltip(each.label);
      }

      float hover = GuiAnim.approach(id + "#hover", hovered && !selected ? 1.0F : 0.0F, 16.0F);
      if (hover > 0.01F) {
         dl.addRectFilled(x, y, x + w, y + h, withAlphaAbgr(abgr(0xFFFFFFFF), 0.05F * hover), 9.0F * s);
      }

      float pick = GuiAnim.approach(id + "#sel", selected ? 1.0F : 0.0F, 12.0F);
      int ink = GuiAnim.mix(abgr(TEXT_DIM), abgr(TEXT), Math.max(pick, hover * 0.7F));
      PanelsGui.drawIcon(dl, PanelsGui.iconFor(each), x + 17.0F * s, y + h * 0.5F, 6.0F * s, GuiAnim.mix(ink, accent, pick));
      if (named) {
         dl.addText(font, Math.round(fontPx), x + 31.0F * s, y + (h - fontPx) * 0.5F, ink, each.label);
      }
   }

   private void configsButton(float x, float y, float s, int accent) {
      if (this.barIcon("##bar_configs", PanelsGui.Icon.FOLDER, "Configs", this.configs, x, y, s, accent)) {
         this.configs = true;
         this.open = null;
      }
   }

   private void themeButton(Theme theme, float x, float y, float s, int accent) {
      if (this.barIcon("##bar_theme", PanelsGui.Icon.MENU, "Theme", this.open instanceof Theme && !this.configs, x, y, s, accent)) {
         this.open = theme;
         this.configs = false;
      }
   }

   private static float tabWidth(ImFont font, float px, String label, boolean withLabel, float s) {
      return withLabel ? 31.0F * s + font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, label) + 14.0F * s : 34.0F * s;
   }

   private boolean barIcon(String id, PanelsGui.Icon icon, String tip, boolean selected, float x, float y, float s, int accent) {
      float size = 34.0F * s;
      ImGui.setCursorScreenPos(x, y);
      boolean clicked = ImGui.invisibleButton(id, size, size);
      boolean hovered = ImGui.isItemHovered();
      if (hovered) {
         ImGui.setTooltip(tip);
      }

      ImDrawList dl = ImGui.getWindowDrawList();
      float hover = GuiAnim.approach(id + "#hover", hovered ? 1.0F : 0.0F, 16.0F);
      float pick = GuiAnim.approach(id + "#sel", selected ? 1.0F : 0.0F, 12.0F);
      int fill = GuiAnim.mix(withAlphaAbgr(abgr(0xFFFFFFFF), 0.04F + 0.05F * hover), withAlphaAbgr(accent, 0.22F), pick);
      dl.addRectFilled(x, y, x + size, y + size, fill, size * 0.5F);
      if (pick > 0.01F) {
         dl.addRect(x, y, x + size, y + size, withAlphaAbgr(accent, 0.4F * pick), size * 0.5F, 0, 1.0F);
      }

      int ink = GuiAnim.mix(GuiAnim.mix(abgr(TEXT_DIM), abgr(TEXT), hover), accent, pick);
      PanelsGui.drawIcon(dl, icon, x + size * 0.5F, y + size * 0.5F, 6.0F * s, ink);
      return clicked;
   }

   /** A faint "V" in the lower right of the content area (stays put while the page scrolls). */
   private void watermark(float s, int accent) {
      float wx = ImGui.getWindowPosX() + ImGui.getWindowWidth();
      float wy = ImGui.getWindowPosY() + ImGui.getWindowHeight();
      float size = 120.0F * s;
      float cx = wx - size * 0.75F;
      float top = wy - size * 1.05F;
      int ink = withAlphaAbgr(accent, 0.045F);
      ImDrawList dl = ImGui.getWindowDrawList();
      float t = 16.0F * s;
      dl.addLine(cx - size * 0.42F, top, cx, top + size * 0.82F, ink, t);
      dl.addLine(cx, top + size * 0.82F, cx + size * 0.42F, top, ink, t);
   }

   // ---- module list ----

   private void moduleList(Theme theme, float s, int accent) {
      float pad = 24.0F * s;
      String query = this.search.get().strip().toLowerCase(Locale.ROOT);
      boolean searching = !query.isEmpty();
      List<Module> shown = new ArrayList<>();
      int enabled = 0;
      for (Module module : theme.ordered()) {
         boolean match = searching
            ? module.name().toLowerCase(Locale.ROOT).contains(query) || module.description().toLowerCase(Locale.ROOT).contains(query)
            : module.category() == this.category;
         if (match && !(module instanceof Theme)) {
            shown.add(module);
            enabled += module.isEnabled() ? 1 : 0;
         }
      }

      // Header: a glyph tile, the page title over a count line; search and the view switch on the right.
      ImGui.setCursorPos(pad, 20.0F * s);
      float hx = ImGui.getCursorScreenPosX();
      float hy = ImGui.getCursorScreenPosY();
      float avail = ImGui.getContentRegionAvailX() - pad;
      ImDrawList dl = ImGui.getWindowDrawList();
      float tile = 40.0F * s;
      dl.addRectFilled(hx, hy, hx + tile, hy + tile, withAlphaAbgr(accent, 0.16F), 11.0F * s);
      dl.addRect(hx, hy, hx + tile, hy + tile, withAlphaAbgr(accent, 0.30F), 11.0F * s, 0, 1.0F);
      if (searching) {
         drawMagnifier(dl, hx + tile * 0.5F, hy + tile * 0.5F, 7.0F * s, accent, s);
      } else {
         PanelsGui.drawIcon(dl, PanelsGui.iconFor(this.category), hx + tile * 0.5F, hy + tile * 0.5F, 8.0F * s, accent);
      }

      ImFont title = ImGuiManager.getInstance().titleFont();
      String heading = searching ? "Search" : this.category.label;
      dl.addText(title, Math.round(22.0F * s), hx + tile + 14.0F * s, hy - 1.0F * s, abgr(TEXT), heading);
      ImFont small = ImGuiManager.getInstance().smallFont();
      float lineY = hy + 25.0F * s;
      float lx = hx + tile + 14.0F * s;
      String count = shown.size() + (shown.size() == 1 ? " module" : " modules");
      lx = this.chip(dl, lx, lineY, count, abgr(TEXT_DIM), abgr(0x12FFFFFF), s);
      this.chip(dl, lx + 6.0F * s, lineY, enabled + " on", enabled > 0 ? accent : abgr(TEXT_DIM), enabled > 0 ? withAlphaAbgr(accent, 0.16F) : abgr(0x12FFFFFF), s);
      float viewW = 62.0F * s;
      float searchW = Math.min(240.0F * s, avail * 0.42F);
      float controlsY = hy + (tile - 32.0F * s) * 0.5F;
      ImGui.setCursorScreenPos(hx + avail - viewW - 10.0F * s - searchW, controlsY);
      this.searchBox(searchW, s, accent);
      boolean grid = theme.moduleView.is("Grid");
      String picked = this.viewSwitch(hx + avail - viewW, controlsY, viewW, grid, s, accent);
      if (picked != null) {
         theme.moduleView.set(picked);
         grid = picked.equals("Grid");
      }

      ImGui.setCursorScreenPos(hx, hy + tile + 22.0F * s);
      ImGui.dummy(0.0F, 0.0F);
      if (shown.isEmpty()) {
         this.emptyState(searching, s, accent);
         return;
      }

      float width = ImGui.getContentRegionAvailX() - pad * 2.0F;
      // Sections: pinned modules first; while searching, one section per category.
      List<String> labels = new ArrayList<>();
      List<List<Module>> groups = new ArrayList<>();
      for (Module module : shown) {
         String label = searching ? module.category().label : theme.isFavorite(module) ? "Pinned" : "All modules";
         if (labels.isEmpty() || !labels.get(labels.size() - 1).equals(label)) {
            labels.add(label);
            groups.add(new ArrayList<>());
         }

         groups.get(groups.size() - 1).add(module);
      }

      boolean showLabels = searching || labels.contains("Pinned");
      for (int g = 0; g < groups.size(); g++) {
         if (showLabels) {
            ImGui.setCursorPosX(pad);
            this.sectionLabel(labels.get(g), groups.get(g).size(), s, labels.get(g).equals("Pinned") ? abgr(theme.starArgb(true, 0.0F)) : abgr(TEXT_FAINT));
         }

         this.cards(groups.get(g), theme, s, accent, pad, width, grid);
         ImGui.dummy(0.0F, 6.0F * s);
      }

      ImGui.dummy(0.0F, 12.0F * s);
   }

   private void cards(List<Module> shown, Theme theme, float s, int accent, float pad, float width, boolean grid) {
      if (grid) {
         float gap = 10.0F * s;
         int columns = width >= 3.0F * 200.0F * s + 2.0F * gap ? 3 : 2;
         float cardW = (width - gap * (columns - 1)) / columns;
         for (int i = 0; i < shown.size(); i++) {
            int col = i % columns;
            ImGui.setCursorPosX(pad + col * (cardW + gap));
            float rowY = ImGui.getCursorPosY();
            this.gridCard(shown.get(i), theme, s, accent, cardW);
            if (col < columns - 1 && i + 1 < shown.size()) {
               ImGui.setCursorPosY(rowY);
            } else {
               ImGui.dummy(0.0F, gap);
            }
         }
      } else {
         for (Module module : shown) {
            ImGui.setCursorPosX(pad);
            this.listCard(module, theme, s, accent, width);
            ImGui.dummy(0.0F, 7.0F * s);
         }
      }
   }

   private void sectionLabel(String label, int count, float s, int ink) {
      float x = ImGui.getCursorScreenPosX();
      float y = ImGui.getCursorScreenPosY();
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont small = ImGuiManager.getInstance().smallFont();
      String upper = label.toUpperCase(Locale.ROOT);
      float px = 11.0F * s;
      dl.addText(small, Math.round(px), x + 2.0F * s, y + 4.0F * s, ink, upper);
      float tw = small.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, upper);
      dl.addText(small, Math.round(px), x + tw + 10.0F * s, y + 4.0F * s, abgr(TEXT_FAINT), String.valueOf(count));
      ImGui.dummy(0.0F, 22.0F * s);
   }

   /** A small rounded label; returns its right edge. */
   private float chip(ImDrawList dl, float x, float y, String label, int ink, int fill, float s) {
      ImFont small = ImGuiManager.getInstance().smallFont();
      float px = 11.5F * s;
      float tw = small.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, label);
      float h = 18.0F * s;
      dl.addRectFilled(x, y, x + tw + 14.0F * s, y + h, fill, h * 0.5F);
      dl.addText(small, Math.round(px), x + 7.0F * s, y + (h - px) * 0.5F - 0.5F * s, ink, label);
      return x + tw + 14.0F * s;
   }

   private void searchBox(float width, float s, int accent) {
      float x = ImGui.getCursorScreenPosX();
      float y = ImGui.getCursorScreenPosY();
      ImGui.setNextItemWidth(width);
      ImGui.pushStyleVar(ImGuiStyleVar.FramePadding, 30.0F * s, 8.0F * s);
      ImGui.pushStyleVar(ImGuiStyleVar.FrameRounding, 16.0F * s);
      ImGui.pushStyleColor(ImGuiCol.FrameBg, abgr(0x14FFFFFF));
      ImGui.pushStyleColor(ImGuiCol.FrameBgHovered, abgr(0x1EFFFFFF));
      ImGui.pushStyleColor(ImGuiCol.FrameBgActive, abgr(0x1EFFFFFF));
      if (this.focusSearch) {
         ImGui.setKeyboardFocusHere();
         this.focusSearch = false;
      }

      ImGui.inputTextWithHint("##search", "Search modules", this.search);
      this.searchActive = ImGui.isItemActive();
      float h = ImGui.getItemRectSizeY();
      ImGui.popStyleColor(3);
      ImGui.popStyleVar(2);
      ImDrawList dl = ImGui.getWindowDrawList();
      float focus = GuiAnim.approach("##search#focus", this.searchActive ? 1.0F : 0.0F, 14.0F);
      if (focus > 0.01F) {
         dl.addRect(x, y, x + width, y + h, withAlphaAbgr(accent, 0.55F * focus), 16.0F * s, 0, 1.2F * s);
      }

      drawMagnifier(dl, x + 15.0F * s, y + h * 0.5F, 4.5F * s, GuiAnim.mix(abgr(TEXT_DIM), accent, focus), s);
   }

   static void drawMagnifier(ImDrawList dl, float cx, float cy, float r, int color, float s) {
      float ox = cx - r * 0.25F;
      float oy = cy - r * 0.25F;
      dl.addCircle(ox, oy, r, color, 16, 1.6F * s);
      dl.addLine(ox + r * 0.72F, oy + r * 0.72F, ox + r * 1.6F, oy + r * 1.6F, color, 1.8F * s);
   }

   /** One rounded track with List and Grid halves and a highlight that slides between them; returns the picked view. */
   private String viewSwitch(float x, float y, float w, boolean grid, float s, int accent) {
      float h = 32.0F * s;
      ImDrawList dl = ImGui.getWindowDrawList();
      dl.addRectFilled(x, y, x + w, y + h, abgr(0x14FFFFFF), h * 0.5F);
      float t = GuiAnim.ease(GuiAnim.approach("##view#pos", grid ? 1.0F : 0.0F, 14.0F));
      float half = w * 0.5F;
      float kx = x + 2.0F * s + t * (half - 0.0F);
      dl.addRectFilled(kx, y + 2.0F * s, kx + half - 4.0F * s, y + h - 2.0F * s, withAlphaAbgr(accent, 0.28F), (h - 4.0F * s) * 0.5F);
      String picked = null;
      ImGui.setCursorScreenPos(x, y);
      if (ImGui.invisibleButton("##view_list", half, h)) {
         picked = "List";
      }

      if (ImGui.isItemHovered()) {
         ImGui.setTooltip("List");
      }

      ImGui.setCursorScreenPos(x + half, y);
      if (ImGui.invisibleButton("##view_grid", half, h)) {
         picked = "Grid";
      }

      if (ImGui.isItemHovered()) {
         ImGui.setTooltip("Grid");
      }

      int listInk = GuiAnim.mix(accent, abgr(TEXT_DIM), t);
      int gridInk = GuiAnim.mix(abgr(TEXT_DIM), accent, t);
      float cx = x + half * 0.5F;
      float cy = y + h * 0.5F;
      float r = 5.5F * s;
      for (int i = -1; i <= 1; i++) {
         dl.addLine(cx - r, cy + i * r * 0.62F, cx + r, cy + i * r * 0.62F, listInk, 1.6F * s);
      }

      cx = x + half * 1.5F;
      float c = 2.4F * s;
      for (int gx = -1; gx <= 1; gx += 2) {
         for (int gy = -1; gy <= 1; gy += 2) {
            dl.addRectFilled(cx + gx * c - c * 0.9F, cy + gy * c - c * 0.9F, cx + gx * c + c * 0.9F, cy + gy * c + c * 0.9F, gridInk, 1.0F * s);
         }
      }

      return picked;
   }

   private void emptyState(boolean searching, float s, int accent) {
      float w = ImGui.getContentRegionAvailX();
      float x = ImGui.getCursorScreenPosX();
      float y = ImGui.getCursorScreenPosY() + 40.0F * s;
      float cx = x + w * 0.5F;
      ImDrawList dl = ImGui.getWindowDrawList();
      dl.addCircleFilled(cx, y + 30.0F * s, 30.0F * s, withAlphaAbgr(accent, 0.10F), 32);
      dl.addCircle(cx, y + 30.0F * s, 30.0F * s, withAlphaAbgr(accent, 0.25F), 32, 1.0F);
      drawMagnifier(dl, cx, y + 30.0F * s, 10.0F * s, accent, s * 1.3F);
      ImFont name = ImGuiManager.getInstance().categoryFont();
      ImFont small = ImGuiManager.getInstance().smallFont();
      String headline = searching ? "Nothing matches \"" + ellipsize(this.search.get().strip(), 220.0F * s, 15.0F * s) + "\"" : "No modules here yet";
      float hw = name.calcTextSizeAX(16.0F * s, Float.MAX_VALUE, 0.0F, headline);
      dl.addText(name, Math.round(16.0F * s), cx - hw * 0.5F, y + 76.0F * s, abgr(TEXT), headline);
      String hint = searching ? "Try part of a name, or a word from a description." : "Modules in this category will show up here.";
      float sw = small.calcTextSizeAX(12.5F * s, Float.MAX_VALUE, 0.0F, hint);
      dl.addText(small, Math.round(12.5F * s), cx - sw * 0.5F, y + 100.0F * s, abgr(TEXT_DIM), hint);
      if (searching) {
         float bw = 110.0F * s;
         ImGui.setCursorScreenPos(cx - bw * 0.5F, y + 128.0F * s);
         ImGui.pushStyleVar(ImGuiStyleVar.FramePadding, 10.0F * s, 6.0F * s);
         if (ImGui.button("Clear search", bw, 0.0F)) {
            this.search.set("");
         }

         ImGui.popStyleVar();
      }

      ImGui.setCursorScreenPos(x, y + 180.0F * s);
      ImGui.dummy(0.0F, 0.0F);
   }

   /** Card background, the status edge and the enabled glow; returns the hover amount. */
   private float cardFrame(Module module, float x, float y, float w, float h, float s, int accent, float rounding) {
      ImDrawList dl = ImGui.getWindowDrawList();
      boolean hovered = ImGui.isMouseHoveringRect(x, y, x + w, y + h) && ImGui.isWindowHovered();
      float hover = GuiAnim.approach("##card_" + module.id() + "#hover", hovered ? 1.0F : 0.0F, 14.0F);
      float press = GuiAnim.approach("##card_" + module.id() + "#press", hovered && ImGui.isMouseDown(0) ? 1.0F : 0.0F, 22.0F);
      float lit = GuiAnim.approach("##card_" + module.id() + "#on", module.isEnabled() ? 1.0F : 0.0F, 10.0F);
      float inset = press * 1.5F * s;
      float x0 = x + inset;
      float y0 = y + inset;
      float x1 = x + w - inset;
      float y1 = y + h - inset;
      int base = GuiAnim.mix(abgr(0x0CFFFFFF), abgr(0x17FFFFFF), hover);
      dl.addRectFilled(x0, y0, x1, y1, GuiAnim.mix(base, withAlphaAbgr(accent, 0.11F + 0.05F * hover), lit), rounding);
      if (lit > 0.01F) {
         float gw = Math.min(w * 0.45F, 220.0F * s);
         int glow = withAlphaAbgr(accent, 0.16F * lit);
         int clear = withAlphaAbgr(accent, 0.0F);
         dl.addRectFilledMultiColor(x0 + 3.0F * s, y0 + 1.0F, x0 + gw, y1 - 1.0F, glow, clear, clear, glow);
      }

      dl.addRect(x0, y0, x1, y1, GuiAnim.mix(abgr(0x12FFFFFF), withAlphaAbgr(accent, 0.45F), lit), rounding, 0, 1.0F);
      // Status edge: a short bar on the left that lights up in the accent colour.
      float edgeH = (h - 20.0F * s) * (0.55F + 0.45F * lit);
      float ey = y + (h - edgeH) * 0.5F;
      dl.addRectFilled(x0 + 1.0F, ey, x0 + 4.0F * s, ey + edgeH, GuiAnim.mix(abgr(0x30FFFFFF), accent, lit), 2.0F * s, ImDrawFlags.RoundCornersRight);
      return hover;
   }

   private void glyphTile(Module module, float x, float y, float size, float s, int accent) {
      float lit = GuiAnim.approach("##card_" + module.id() + "#on", module.isEnabled() ? 1.0F : 0.0F, 10.0F);
      ImDrawList dl = ImGui.getWindowDrawList();
      dl.addRectFilled(x, y, x + size, y + size, GuiAnim.mix(abgr(0x10FFFFFF), withAlphaAbgr(accent, 0.22F), lit), Math.min(9.0F * s, size * 0.3F));
      PanelsGui.drawIcon(dl, PanelsGui.iconFor(module.category()), x + size * 0.5F, y + size * 0.5F, size * 0.22F, GuiAnim.mix(abgr(TEXT_DIM), accent, lit));
   }

   private void listCard(Module module, Theme theme, float s, int accent, float width) {
      float x = ImGui.getCursorScreenPosX();
      float y = ImGui.getCursorScreenPosY();
      float h = 60.0F * s;
      float rounding = Math.max(4.0F * s, theme.rounding.get() * s);
      this.cardFrame(module, x, y, width, h, s, accent, rounding);
      ImDrawList dl = ImGui.getWindowDrawList();
      float tile = 34.0F * s;
      this.glyphTile(module, x + 16.0F * s, y + (h - tile) * 0.5F, tile, s, accent);
      float textX = x + 16.0F * s + tile + 14.0F * s;
      float right = x + width - 16.0F * s;
      // Right side, from the edge inwards: switch, star, key chip.
      float toggleW = 38.0F * s;
      float toggleH = 20.0F * s;
      ImGui.setCursorScreenPos(right - toggleW, y + (h - toggleH) * 0.5F);
      if (this.toggle("##on_" + module.id(), module.isEnabled(), toggleW, toggleH, accent)) {
         module.toggle();
      }

      float starSize = 22.0F * s;
      float starX = right - toggleW - 12.0F * s - starSize;
      this.starButton(module, theme, starX, y + (h - starSize) * 0.5F, starSize, s);
      float chipRight = starX - 8.0F * s;
      String key = module.settings().bind > 0 ? keyName(module.settings().bind) : null;
      float chipLeft = chipRight;
      if (key != null) {
         chipLeft = this.keyChip(dl, chipRight, y + h * 0.5F, key, s, accent);
      }

      ImFont name = ImGuiManager.getInstance().categoryFont();
      float textRoom = chipLeft - textX - 12.0F * s;
      dl.addText(name, Math.round(15.5F * s), textX, y + 12.0F * s, abgr(TEXT), ellipsizeWith(name, module.name(), textRoom, 15.5F * s));
      dl.addText(ImGuiManager.getInstance().smallFont(), Math.round(12.5F * s), textX, y + 33.0F * s, abgr(TEXT_DIM), ellipsize(module.description(), textRoom, 12.5F * s));
      ImGui.setCursorScreenPos(x, y);
      ImGui.invisibleButton("##open_" + module.id(), Math.max(1.0F, chipLeft - x - 4.0F * s), h);
      if (ImGui.isItemClicked()) {
         this.open = module;
      }

      ImGui.setCursorScreenPos(x, y + h);
      ImGui.dummy(0.0F, 0.0F);
   }

   private void gridCard(Module module, Theme theme, float s, int accent, float width) {
      float x = ImGui.getCursorScreenPosX();
      float y = ImGui.getCursorScreenPosY();
      float h = 104.0F * s;
      float rounding = Math.max(4.0F * s, theme.rounding.get() * s);
      this.cardFrame(module, x, y, width, h, s, accent, rounding);
      ImDrawList dl = ImGui.getWindowDrawList();
      float tile = 32.0F * s;
      this.glyphTile(module, x + 14.0F * s, y + 14.0F * s, tile, s, accent);
      float right = x + width - 14.0F * s;
      float toggleW = 36.0F * s;
      float toggleH = 19.0F * s;
      ImGui.setCursorScreenPos(right - toggleW, y + 14.0F * s + (tile - toggleH) * 0.5F);
      if (this.toggle("##on_" + module.id(), module.isEnabled(), toggleW, toggleH, accent)) {
         module.toggle();
      }

      float starSize = 22.0F * s;
      this.starButton(module, theme, right - toggleW - 8.0F * s - starSize, y + 14.0F * s + (tile - starSize) * 0.5F, starSize, s);
      ImFont name = ImGuiManager.getInstance().categoryFont();
      float room = width - 28.0F * s;
      String key = module.settings().bind > 0 ? keyName(module.settings().bind) : null;
      float nameRoom = room;
      if (key != null) {
         float chipLeft = this.keyChip(dl, right, y + 61.0F * s, key, s, accent);
         nameRoom = chipLeft - (x + 14.0F * s) - 8.0F * s;
      }

      dl.addText(name, Math.round(15.0F * s), x + 14.0F * s, y + 53.0F * s, abgr(TEXT), ellipsizeWith(name, module.name(), nameRoom, 15.0F * s));
      dl.addText(ImGuiManager.getInstance().smallFont(), Math.round(12.0F * s), x + 14.0F * s, y + 76.0F * s, abgr(TEXT_DIM), ellipsize(module.description(), room, 12.0F * s));
      ImGui.setCursorScreenPos(x, y + 50.0F * s);
      ImGui.invisibleButton("##open_" + module.id(), width, h - 50.0F * s);
      if (ImGui.isItemClicked()) {
         this.open = module;
      }

      ImGui.setCursorScreenPos(x + 14.0F * s + tile, y);
      ImGui.invisibleButton("##open2_" + module.id(), Math.max(1.0F, right - toggleW - 8.0F * s - starSize - (x + 14.0F * s + tile) - 4.0F * s), 50.0F * s);
      if (ImGui.isItemClicked()) {
         this.open = module;
      }

      ImGui.setCursorScreenPos(x, y + h);
      ImGui.dummy(0.0F, 0.0F);
   }

   /** The bound key as a small keycap, right-aligned at {@code right}; returns its left edge. */
   private float keyChip(ImDrawList dl, float right, float cy, String key, float s, int accent) {
      ImFont small = ImGuiManager.getInstance().smallFont();
      float px = 11.0F * s;
      String label = ellipsizeWith(small, key, 80.0F * s, px);
      float tw = small.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, label);
      float w = tw + 14.0F * s;
      float h = 19.0F * s;
      float x = right - w;
      float y = cy - h * 0.5F;
      dl.addRectFilled(x, y, right, y + h, abgr(0x14FFFFFF), 5.0F * s);
      dl.addLine(x + 3.0F * s, y + h - 0.5F, right - 3.0F * s, y + h - 0.5F, abgr(0x26FFFFFF), 1.0F);
      dl.addText(small, Math.round(px), x + 7.0F * s, y + (h - px) * 0.5F - 0.5F * s, abgr(TEXT_DIM), label);
      return x;
   }

   /** The pin star: filled in the favourite colour when pinned, an outline otherwise. */
   private void starButton(Module module, Theme theme, float x, float y, float size, float s) {
      ImGui.setCursorScreenPos(x, y);
      if (ImGui.invisibleButton("##star_" + module.id(), size, size)) {
         theme.toggleFavorite(module);
      }

      boolean hovered = ImGui.isItemHovered();
      boolean pinned = theme.isFavorite(module);
      if (hovered) {
         ImGui.setTooltip(pinned ? "Unpin" : "Pin to top");
      }

      float hover = GuiAnim.approach("##star_" + module.id() + "#hover", hovered ? 1.0F : 0.0F, 16.0F);
      float pop = GuiAnim.approach("##star_" + module.id() + "#pin", pinned ? 1.0F : 0.0F, 12.0F);
      int ink = abgr(theme.starArgb(pinned, hover));
      drawStar(ImGui.getWindowDrawList(), x + size * 0.5F, y + size * 0.5F, size * (0.34F + 0.03F * hover + 0.02F * pop), ink, pinned, s);
   }

   static void drawStar(ImDrawList dl, float cx, float cy, float r, int color, boolean filled, float s) {
      float inner = r * 0.45F;
      float[] px = new float[10];
      float[] py = new float[10];
      for (int i = 0; i < 10; i++) {
         double a = -Math.PI / 2.0 + i * Math.PI / 5.0;
         float rr = i % 2 == 0 ? r : inner;
         px[i] = cx + (float)Math.cos(a) * rr;
         py[i] = cy + (float)Math.sin(a) * rr;
      }

      if (filled) {
         for (int i = 0; i < 10; i++) {
            int j = (i + 1) % 10;
            dl.addTriangleFilled(cx, cy, px[i], py[i], px[j], py[j], color);
         }
      } else {
         for (int i = 0; i < 10; i++) {
            dl.pathLineTo(px[i], py[i]);
         }

         dl.pathStroke(color, ImDrawFlags.Closed, 1.4F * s);
      }
   }

   // ---- module page ----

   private void modulePage(Module module, Theme theme, float s, int accent) {
      float pad = 24.0F * s;
      this.pageHeader(module, theme, s, accent);
      float width = ImGui.getContentRegionAvailX() - pad * 2.0F;
      if (module instanceof SpotifyHud) {
         ImGui.setCursorPosX(pad);
         this.note("While this page is open you can drag the card to move it and scroll over it to resize.", width, s, accent);
      }

      CustomPage custom = module instanceof CustomPage page ? page : null;
      if (custom != null && custom.pageFirst()) {
         ImGui.setCursorPosX(pad);
         custom.renderPage(width, s, accent);
         ImGui.dummy(0.0F, 10.0F * s);
      }

      boolean settingsShown = custom == null || custom.showSettings();
      if (!settingsShown) {
         ImGui.dummy(0.0F, 16.0F * s);
         return;
      }

      // "Settings" title with Reset all on the right, then the settings in grouped cards.
      ImGui.setCursorPosX(pad);
      float sx = ImGui.getCursorScreenPosX();
      float sy = ImGui.getCursorScreenPosY();
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont small = ImGuiManager.getInstance().smallFont();
      dl.addText(small, Math.round(11.0F * s), sx + 2.0F * s, sy + 8.0F * s, abgr(TEXT_FAINT), "SETTINGS");
      ImGui.setCursorScreenPos(sx + width - 78.0F * s, sy);
      ImGui.pushStyleVar(ImGuiStyleVar.FramePadding, 8.0F * s, 4.0F * s);
      ImGui.pushStyleColor(ImGuiCol.Button, abgr(0x10FFFFFF));
      if (ImGui.button("Reset all", 78.0F * s, 0.0F)) {
         String pins = theme.favorites.get();
         module.settings().resetAll();
         if (module instanceof Theme) {
            theme.favorites.set(pins);
         }

         if (module instanceof SpotifyHud) {
            module.settings().hudX = Float.NaN;
            module.settings().hudY = Float.NaN;
            module.settings().hudScale = 1.0F;
         }

         module.settings().save();
      }

      ImGui.popStyleColor();
      ImGui.popStyleVar();
      ImGui.setCursorScreenPos(sx, sy + 30.0F * s);
      ImGui.dummy(0.0F, 0.0F);
      List<Setting<?>> visible = new ArrayList<>();
      for (Setting<?> setting : module.settings().all()) {
         if (setting.visible()) {
            visible.add(setting);
         }
      }

      int i = 0;
      while (i < visible.size()) {
         String group = groupOf(module, visible.get(i));
         int end = i;
         while (end < visible.size() && groupOf(module, visible.get(end)).equals(group)) {
            end++;
         }

         ImGui.setCursorPosX(pad);
         this.settingsGroup(module, group, visible.subList(i, end), theme, s, accent, width);
         i = end;
      }

      if (custom != null && !custom.pageFirst()) {
         ImGui.dummy(0.0F, 4.0F * s);
         ImGui.setCursorPosX(pad);
         custom.renderPage(width, s, accent);
      }

      ImGui.dummy(0.0F, 18.0F * s);
   }

   /** Groups settings by a "Group: Name" prefix (e.g. "Particle: Blood"); the Theme page has fixed groups. */
   private static String groupOf(Module module, Setting<?> setting) {
      if (module instanceof Theme) {
         return Theme.groupOf(setting.key());
      }

      if (setting instanceof StringListSetting) {
         return setting.name();
      }

      String name = setting.name();
      int colon = name.indexOf(": ");
      return colon > 0 ? name.substring(0, colon) : "General";
   }

   private void settingsGroup(Module module, String group, List<Setting<?>> settings, Theme theme, float s, int accent, float width) {
      float x = ImGui.getCursorScreenPosX();
      float y = ImGui.getCursorScreenPosY();
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont small = ImGuiManager.getInstance().smallFont();
      dl.addCircleFilled(x + 4.0F * s, y + 10.0F * s, 2.5F * s, accent);
      dl.addText(small, Math.round(12.5F * s), x + 13.0F * s, y + 2.5F * s, abgr(TEXT), group);
      ImGui.setCursorScreenPos(x, y + 24.0F * s);
      float top = ImGui.getCursorScreenPosY();
      float rounding = Math.max(4.0F * s, theme.rounding.get() * s);
      dl.channelsSplit(2);
      dl.channelsSetCurrent(1);
      float inner = width - 24.0F * s;
      for (int i = 0; i < settings.size(); i++) {
         ImGui.setCursorScreenPos(x + 12.0F * s, ImGui.getCursorScreenPosY());
         this.row(module, settings.get(i), s, accent, inner, i < settings.size() - 1);
      }

      float bottom = ImGui.getCursorScreenPosY();
      dl.channelsSetCurrent(0);
      dl.addRectFilled(x, top, x + width, bottom, abgr(0x0BFFFFFF), rounding);
      dl.addRect(x, top, x + width, bottom, abgr(0x12FFFFFF), rounding, 0, 1.0F);
      dl.channelsMerge();
      ImGui.setCursorScreenPos(x, bottom + 14.0F * s);
      ImGui.dummy(0.0F, 0.0F);
   }

   private void note(String message, float width, float s, int accent) {
      float x = ImGui.getCursorScreenPosX();
      float y = ImGui.getCursorScreenPosY();
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont small = ImGuiManager.getInstance().smallFont();
      float h = 30.0F * s;
      dl.addRectFilled(x, y, x + width, y + h, withAlphaAbgr(accent, 0.10F), 8.0F * s);
      dl.addRectFilled(x, y, x + 3.0F * s, y + h, accent, 2.0F * s, ImDrawFlags.RoundCornersLeft);
      dl.addText(small, Math.round(12.5F * s), x + 14.0F * s, y + (h - 12.5F * s) * 0.5F, abgr(TEXT), ellipsize(message, width - 24.0F * s, 12.5F * s));
      ImGui.setCursorScreenPos(x, y + h + 12.0F * s);
      ImGui.dummy(0.0F, 0.0F);
   }

   /**
    * The page header: the picture banner (Theme > Header Image) if one is set, then back, the module's glyph, name and
    * category, with the key chip, pin star and switch on the right and the description underneath.
    */
   private void pageHeader(Module module, Theme theme, float s, int accent) {
      float x = ImGui.getCursorScreenPosX();
      float y = ImGui.getCursorScreenPosY();
      float w = ImGui.getContentRegionAvailX();
      float pad = 24.0F * s;
      ThemeImages.Texture texture = ThemeImages.get().texture(theme.headerImage.get());
      ImDrawList dl = ImGui.getWindowDrawList();
      float headTop = y + 20.0F * s;
      if (texture != null) {
         float bh = theme.headerHeight.get() * s;
         float[] uv = cover(texture, w, bh, theme.headerX.get(), theme.headerY.get());
         // Without a bar above it the banner meets the window's own corners, so it rounds those.
         float corner = this.contentCorners == ImDrawFlags.RoundCornersNone || ImGui.getScrollY() > 0.5F ? 0.0F : theme.rounding.get() * s;
         dl.addImageRounded(texture.id(), x, y, x + w, y + bh, uv[0], uv[1], uv[2], uv[3], 0xFFFFFFFF, corner, this.contentCorners);
         int panel = abgr(withAlpha(theme.panel.argb(), theme.panelOpacity.get()));
         int clear = panel & 0x00FFFFFF;
         dl.addRectFilledMultiColor(x, y + bh * 0.3F, x + w, y + bh + 1.0F, clear, clear, panel, panel);
         headTop = y + bh - 46.0F * s;
      }

      boolean toggleable = !(module instanceof Theme);
      // Back button.
      float backX = x + pad;
      float bs = 30.0F * s;
      ImGui.setCursorScreenPos(backX, headTop + 5.0F * s);
      boolean back = ImGui.invisibleButton("##back", bs, bs);
      float backHover = GuiAnim.approach("##back#hover", ImGui.isItemHovered() ? 1.0F : 0.0F, 16.0F);
      float cx = backX + bs * 0.5F;
      float cy = headTop + 5.0F * s + bs * 0.5F;
      dl.addRectFilled(backX, headTop + 5.0F * s, backX + bs, headTop + 5.0F * s + bs, GuiAnim.mix(abgr(0x18FFFFFF), withAlphaAbgr(accent, 0.3F), backHover), 9.0F * s);
      dl.addLine(cx + 2.5F * s, cy - 5.0F * s, cx - 2.5F * s, cy, abgr(TEXT), 1.8F * s);
      dl.addLine(cx - 2.5F * s, cy, cx + 2.5F * s, cy + 5.0F * s, abgr(TEXT), 1.8F * s);
      if (back) {
         this.open = null;
      }

      // Glyph tile, name and category chip.
      float tile = 40.0F * s;
      float tileX = backX + bs + 12.0F * s;
      if (toggleable) {
         this.glyphTile(module, tileX, headTop, tile, s, accent);
      } else {
         dl.addRectFilled(tileX, headTop, tileX + tile, headTop + tile, withAlphaAbgr(accent, 0.22F), 9.0F * s);
         PanelsGui.drawIcon(dl, PanelsGui.Icon.MENU, tileX + tile * 0.5F, headTop + tile * 0.5F, 8.0F * s, accent);
      }

      ImFont title = ImGuiManager.getInstance().titleFont();
      float nameX = tileX + tile + 12.0F * s;
      dl.addText(title, Math.round(22.0F * s), nameX, headTop - 2.0F * s, abgr(TEXT), module.name());
      String tag = toggleable ? module.category().label : "Appearance";
      float chipEnd = this.chip(dl, nameX, headTop + 24.0F * s, tag, accent, withAlphaAbgr(accent, 0.16F), s);
      if (toggleable) {
         String state = module.isEnabled() ? "Enabled" : "Disabled";
         this.chip(dl, chipEnd + 6.0F * s, headTop + 24.0F * s, state, module.isEnabled() ? abgr(TEXT) : abgr(TEXT_DIM), abgr(0x12FFFFFF), s);
      }

      // Right side: switch, star, key bind.
      float right = x + w - pad;
      if (toggleable) {
         float tw = 44.0F * s;
         float th = 24.0F * s;
         ImGui.setCursorScreenPos(right - tw, headTop + (tile - th) * 0.5F);
         if (this.toggle("##page_on", module.isEnabled(), tw, th, accent)) {
            module.toggle();
         }

         float star = 26.0F * s;
         float starX = right - tw - 10.0F * s - star;
         this.starButton(module, theme, starX, headTop + (tile - star) * 0.5F, star, s);
         this.bindButton(module, starX - 10.0F * s, headTop + tile * 0.5F, s, accent);
      }

      // Description and a divider that fades out to the right.
      float descY = headTop + tile + 14.0F * s;
      ImGui.setCursorScreenPos(x + pad, descY);
      ImGui.pushStyleColor(ImGuiCol.Text, abgr(TEXT_DIM));
      ImGui.pushTextWrapPos(ImGui.getCursorPosX() + w - pad * 2.0F);
      ImGui.textWrapped(module.description());
      ImGui.popTextWrapPos();
      ImGui.popStyleColor();
      float lineY = ImGui.getCursorScreenPosY() + 14.0F * s;
      dl.addRectFilledMultiColor(x + pad, lineY, x + w - pad, lineY + 1.0F, withAlphaAbgr(accent, 0.5F), withAlphaAbgr(accent, 0.0F), withAlphaAbgr(accent, 0.0F), withAlphaAbgr(accent, 0.5F));
      ImGui.setCursorScreenPos(x, lineY + 16.0F * s);
      ImGui.dummy(0.0F, 0.0F);
   }

   /** The key bind as a keycap button ("Key  R"), right-aligned at {@code right}; click, then press a key. */
   private void bindButton(Module module, float right, float cy, float s, int accent) {
      ImFont small = ImGuiManager.getInstance().smallFont();
      boolean listening = this.binding == module;
      String key = listening ? "Press a key..." : keyName(module.settings().bind);
      float px = 12.0F * s;
      float labelW = small.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, "Key");
      float keyW = small.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, key);
      float h = 26.0F * s;
      float w = labelW + keyW + 34.0F * s;
      float x = right - w;
      float y = cy - h * 0.5F;
      ImGui.setCursorScreenPos(x, y);
      if (ImGui.invisibleButton("##bind_" + module.id(), w, h)) {
         this.binding = module;
         this.keysAtBindStart = keysDown();
      }

      boolean hovered = ImGui.isItemHovered();
      if (hovered && !listening) {
         ImGui.setTooltip("Click, then press a key. Escape or Backspace clears it.");
      }

      ImDrawList dl = ImGui.getWindowDrawList();
      float hover = GuiAnim.approach("##bind#hover", hovered ? 1.0F : 0.0F, 16.0F);
      float pulse = listening ? 0.5F + 0.5F * (float)Math.sin(ImGui.getTime() * 6.0) : 0.0F;
      dl.addRectFilled(x, y, x + w, y + h, listening ? withAlphaAbgr(accent, 0.18F + 0.12F * pulse) : GuiAnim.mix(abgr(0x12FFFFFF), abgr(0x1EFFFFFF), hover), 7.0F * s);
      dl.addRect(x, y, x + w, y + h, listening ? accent : abgr(0x1AFFFFFF), 7.0F * s, 0, 1.0F);
      dl.addText(small, Math.round(px), x + 10.0F * s, y + (h - px) * 0.5F - 0.5F * s, abgr(TEXT_FAINT), "Key");
      float kx = x + 10.0F * s + labelW + 8.0F * s;
      dl.addRectFilled(kx - 4.0F * s, y + 4.0F * s, x + w - 5.0F * s, y + h - 4.0F * s, abgr(0x1CFFFFFF), 4.0F * s);
      dl.addText(small, Math.round(px), kx + 1.0F * s, y + (h - px) * 0.5F - 0.5F * s, listening ? accent : abgr(TEXT), key);
   }

   private void row(Module module, Setting<?> setting, float s, int accent, float width, boolean divider) {
      float rowH = 40.0F * s;
      float x = ImGui.getCursorScreenPosX();
      float y = ImGui.getCursorScreenPosY();
      ImDrawList dl = ImGui.getWindowDrawList();
      if (setting instanceof StringListSetting list) {
         this.listRows(list, s, accent, width);
         return;
      }

      boolean hovered = ImGui.isMouseHoveringRect(x - 12.0F * s, y, x + width + 12.0F * s, y + rowH) && ImGui.isWindowHovered();
      float hover = GuiAnim.approach("##row_" + module.id() + "/" + setting.key(), hovered ? 1.0F : 0.0F, 16.0F);
      if (hover > 0.01F) {
         dl.addRectFilled(x - 6.0F * s, y + 3.0F * s, x + width + 6.0F * s, y + rowH - 3.0F * s, withAlphaAbgr(abgr(0xFFFFFFFF), 0.05F * hover), 7.0F * s);
      }

      ImGui.pushID(module.id() + "/" + setting.key());
      float textY = y + (rowH - ImGui.getTextLineHeight()) * 0.5F;
      String label = setting.name();
      int colon = label.indexOf(": ");
      if (colon > 0 && !(module instanceof Theme)) {
         label = label.substring(colon + 2);
      }

      dl.addText(x + 4.0F * s, textY, abgr(TEXT), label);
      if (!setting.isDefault()) {
         float lw = ImGui.calcTextSize(label).x;
         dl.addCircleFilled(x + 4.0F * s + lw + 8.0F * s, y + rowH * 0.5F, 2.5F * s, accent);
      }

      if (setting instanceof BooleanSetting toggle) {
         ImGui.setCursorScreenPos(x + width - 40.0F * s, y + (rowH - 21.0F * s) * 0.5F);
         if (this.toggle("##v", toggle.get(), 40.0F * s, 21.0F * s, accent)) {
            toggle.set(!toggle.get());
         }
      } else if (setting instanceof ModeSetting mode) {
         this.placeControl(x, y, width, rowH, 150.0F * s);
         if (ImGui.beginCombo("##v", mode.get())) {
            for (String option : mode.modes()) {
               if (ImGui.selectable(option, option.equals(mode.get()))) {
                  mode.set(option);
               }
            }

            ImGui.endCombo();
         }
      } else if (setting instanceof NumberSetting slider) {
         this.placeControl(x, y, width, rowH, 200.0F * s);
         this.number[0] = slider.get();
         String format = slider.stepSize() >= 1.0F ? "%.0f" : "%.2f";
         if (ImGui.sliderFloat("##v", this.number, slider.min(), slider.max(), format)) {
            slider.set(this.number[0]);
         }
      } else if (setting instanceof ColorSetting swatch) {
         int argb = swatch.argb();
         this.color[0] = (argb >> 16 & 0xFF) / 255.0F;
         this.color[1] = (argb >> 8 & 0xFF) / 255.0F;
         this.color[2] = (argb & 0xFF) / 255.0F;
         this.color[3] = (argb >>> 24) / 255.0F;
         ImGui.setCursorScreenPos(x + width - 26.0F * s, y + (rowH - 22.0F * s) * 0.5F);
         float swatchPad = Math.max(0.0F, (22.0F * s - ImGui.getFontSize()) * 0.5F);
         ImGui.pushStyleVar(ImGuiStyleVar.FramePadding, swatchPad, swatchPad);
         if (ImGui.colorEdit4("##v", this.color, ImGuiColorEditFlags.NoInputs | ImGuiColorEditFlags.NoLabel | ImGuiColorEditFlags.AlphaBar)) {
            swatch.set(
               Math.round(this.color[3] * 255.0F) << 24 | Math.round(this.color[0] * 255.0F) << 16 | Math.round(this.color[1] * 255.0F) << 8 | Math.round(this.color[2] * 255.0F)
            );
         }

         ImGui.popStyleVar();
         String hex = String.format(Locale.ROOT, "#%06X", argb & 0xFFFFFF);
         float hw = ImGui.calcTextSize(hex).x;
         dl.addText(x + width - 34.0F * s - hw, textY, abgr(TEXT_FAINT), hex);
      } else if (setting instanceof StringSetting field && field.isFile()) {
         this.fileControl(field, x, y, width, rowH, s);
      } else if (setting instanceof StringSetting field) {
         this.placeControl(x, y, width, rowH, 220.0F * s);
         this.text.set(field.get());
         if (ImGui.inputText("##v", this.text)) {
            field.set(this.text.get());
         }
      } else if (setting instanceof ActionSetting action) {
         this.placeControl(x, y, width, rowH, 110.0F * s);
         if (ImGui.button("Run", 110.0F * s, 0.0F)) {
            action.run();
         }
      }

      ImGui.popID();
      ImGui.setCursorScreenPos(x, y + rowH);
      if (divider) {
         dl.addLine(x, y + rowH - 0.5F, x + width, y + rowH - 0.5F, abgr(0x0FFFFFFF));
      }

      ImGui.dummy(0.0F, 0.0F);
   }

   /** A picked picture: a small preview, its file name, and Browse / Clear. */
   private void fileControl(StringSetting field, float x, float y, float width, float rowH, float s) {
      String current = field.get();
      ThemeImages.Texture preview = current.isBlank() ? null : ThemeImages.get().preview(current);
      float controlW = 250.0F * s;
      float left = x + width - controlW;
      ImDrawList dl = ImGui.getWindowDrawList();
      float thumb = 28.0F * s;
      float ty = y + (rowH - thumb) * 0.5F;
      if (preview != null) {
         float[] uv = cover(preview, thumb, thumb, 0.5F, 0.5F);
         dl.addImageRounded(preview.id(), left, ty, left + thumb, ty + thumb, uv[0], uv[1], uv[2], uv[3], 0xFFFFFFFF, 5.0F * s);
      } else {
         dl.addRectFilled(left, ty, left + thumb, ty + thumb, abgr(CONTROL), 5.0F * s);
      }

      String label = current.isBlank() ? "None" : ellipsize(current, 96.0F * s, 14.0F * s);
      dl.addText(left + thumb + 8.0F * s, y + (rowH - ImGui.getTextLineHeight()) * 0.5F, abgr(current.isBlank() ? TEXT_DIM : TEXT), label);
      float buttonY = y + (rowH - ImGui.getFrameHeight()) * 0.5F;
      ImGui.setCursorScreenPos(x + width - 112.0F * s, buttonY);
      if (ImGui.button(this.picking == field ? "..." : "Browse", 62.0F * s, 0.0F) && this.picking == null) {
         this.picking = field;
         ThemeImages.get().browseAsync();
      }

      ImGui.setCursorScreenPos(x + width - 44.0F * s, buttonY);
      if (ImGui.button("X", 44.0F * s, 0.0F)) {
         field.set("");
      }
   }

   private void listRows(StringListSetting list, float s, int accent, float width) {
      List<String> lines = list.get();
      ImGui.pushID(list.key());
      float x = ImGui.getCursorScreenPosX();
      ImGui.dummy(0.0F, 10.0F * s);
      float fieldX = x + 4.0F * s;
      float fieldW = width - 44.0F * s;
      int remove = -1;

      for (int i = 0; i < lines.size(); i++) {
         ImGui.pushID(i);
         ImGui.setCursorScreenPos(fieldX, ImGui.getCursorScreenPosY());
         ImGui.setNextItemWidth(fieldW);
         this.text.set(lines.get(i));
         if (ImGui.inputText("##line", this.text)) {
            lines.set(i, this.text.get());
            list.edited();
         }

         ImGui.sameLine(0.0F, 6.0F * s);
         if (ImGui.button("-", 30.0F * s, 0.0F)) {
            remove = i;
         }

         ImGui.popID();
         ImGui.dummy(0.0F, 4.0F * s);
      }

      if (remove >= 0) {
         lines.remove(remove);
         list.edited();
      }

      ImGui.setCursorScreenPos(fieldX, ImGui.getCursorScreenPosY());
      if (ImGui.button("Add", fieldW, 0.0F)) {
         lines.add("");
         list.edited();
      }

      ImGui.dummy(0.0F, 10.0F * s);
      ImGui.popID();
   }

   /** Takes the next fresh key press as the module's toggle key; Escape or Backspace clears it. */
   private void listenForBind() {
      if (this.binding != null) {
         boolean[] now = keysDown();
         //? if >=26.3 {
         /*for (int key = Keys.GLFW_KEY_SPACE; key < now.length; key++) {
            if (now[key] && !this.keysAtBindStart[key]) {
               this.binding.settings().bind = key == Keys.GLFW_KEY_ESCAPE || key == Keys.GLFW_KEY_BACKSPACE ? -1 : key;
         *///?} else {
         for (int key = GLFW.GLFW_KEY_SPACE; key < now.length; key++) {
            if (now[key] && !this.keysAtBindStart[key]) {
               this.binding.settings().bind = key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_BACKSPACE ? -1 : key;
         //?}
               this.binding.settings().save();
               this.binding = null;
               return;
            }
         }

         this.keysAtBindStart = now;
      }
   }

   /** Opens the picture picker for this setting (shared with the Panels style). */
   void startPick(StringSetting field) {
      if (this.picking == null) {
         this.picking = field;
         ThemeImages.get().browseAsync();
      }
   }

   boolean isPicking(StringSetting field) {
      return this.picking == field;
   }

   /** Waits for the next key press to become this module's toggle key (shared with the Panels style). */
   void startBind(Module module) {
      this.binding = module;
      this.keysAtBindStart = keysDown();
   }

   boolean isBinding(Module module) {
      return this.binding == module;
   }

   /** Opens a folder in the system file manager. */
   static void openFolder(Path dir) {
      try {
         java.nio.file.Files.createDirectories(dir);
         //? if >=26.3 {
         /*com.mojang.blaze3d.Blaze3D.openPath(dir);
         *///?} else {
         net.minecraft.util.Util.getPlatform().openFile(dir.toFile());
         //?}
      } catch (java.io.IOException | RuntimeException ignored) {
      }
   }

   private static boolean[] keysDown() {
      //? if >=26.3 {
      /*return Keys.glfwKeysDown();
      *///?} else {
      long window = Minecraft.getInstance().getWindow().handle();
      boolean[] down = new boolean[GLFW.GLFW_KEY_LAST + 1];
      for (int key = GLFW.GLFW_KEY_SPACE; key <= GLFW.GLFW_KEY_LAST; key++) {
         down[key] = GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS;
      }

      return down;
      //?}
   }

   static String keyName(int key) {
      //? if >=26.3 {
      /*return key <= 0 ? "None" : Keys.name(key);
      *///?} else {
      return key <= 0 ? "None" : InputConstants.Type.KEYSYM.getOrCreate(key).getDisplayName().getString().toUpperCase(Locale.ROOT);
      //?}
   }

   private void takePickedFile() {
      Path picked = ThemeImages.get().takePendingImport();
      if (picked != null && this.picking != null) {
         String name = ThemeImages.get().importFile(picked);
         if (name != null) {
            this.picking.set(name);
         }

         this.picking = null;
      } else if (this.picking != null && !ThemeImages.get().dialogOpen()) {
         this.picking = null;
      }
   }

   private void placeControl(float x, float y, float width, float rowH, float controlW) {
      ImGui.setCursorScreenPos(x + width - controlW, y + (rowH - ImGui.getFrameHeight()) * 0.5F);
      ImGui.setNextItemWidth(controlW);
   }

   /** A pill switch with a sliding knob; returns true when clicked. */
   private boolean toggle(String id, boolean on, float w, float h, int accent) {
      float x = ImGui.getCursorScreenPosX();
      float y = ImGui.getCursorScreenPosY();
      boolean clicked = ImGui.invisibleButton(id, w, h);
      boolean hovered = ImGui.isItemHovered();
      ImDrawList dl = ImGui.getWindowDrawList();
      float t = GuiAnim.ease(GuiAnim.approach(id, on ? 1.0F : 0.0F, 14.0F));
      float hover = GuiAnim.approach(id + "#hover", hovered ? 1.0F : 0.0F, 16.0F);
      int off = GuiAnim.mix(abgr(0xFF2A2840), abgr(0xFF35324E), hover);
      dl.addRectFilled(x, y, x + w, y + h, GuiAnim.mix(off, accent, t), h * 0.5F);
      if (t > 0.01F) {
         dl.addRect(x - 1.0F, y - 1.0F, x + w + 1.0F, y + h + 1.0F, withAlphaAbgr(accent, 0.25F * t), h * 0.5F + 1.0F, 0, 2.0F);
      }

      float pad = Math.max(2.0F, h * 0.14F);
      float knob = h * 0.5F - pad;
      float cx = x + h * 0.5F + (w - h) * t;
      dl.addCircleFilled(cx, y + h * 0.5F, knob, GuiAnim.mix(abgr(0xFFB9B5C9), abgr(0xFFFFFFFF), Math.max(t, hover * 0.5F)));
      return clicked;
   }

   /** UVs that fill a w×h box with the texture, cropping around the focus point instead of stretching. */
   static float[] cover(ThemeImages.Texture texture, float w, float h, float focusX, float focusY) {
      float imageAspect = (float)texture.width() / Math.max(1, texture.height());
      float boxAspect = w / Math.max(1.0F, h);
      float u0 = 0.0F;
      float v0 = 0.0F;
      float u1 = 1.0F;
      float v1 = 1.0F;
      if (imageAspect > boxAspect) {
         float span = boxAspect / imageAspect;
         u0 = (1.0F - span) * focusX;
         u1 = u0 + span;
      } else {
         float span = imageAspect / boxAspect;
         v0 = (1.0F - span) * focusY;
         v1 = v0 + span;
      }

      return new float[]{u0, v0, u1, v1};
   }

   static String ellipsize(String text, float maxW, float size) {
      return ellipsizeWith(ImGuiManager.getInstance().smallFont(), text, maxW, size);
   }

   static String ellipsizeWith(ImFont font, String text, float maxW, float size) {
      if (font == null || font.calcTextSizeAX(size, Float.MAX_VALUE, 0.0F, text) <= maxW) {
         return text;
      } else {
         String cut = text;
         while (cut.length() > 1 && font.calcTextSizeAX(size, Float.MAX_VALUE, 0.0F, cut + "...") > maxW) {
            cut = cut.substring(0, cut.length() - 1);
         }

         return cut.strip() + "...";
      }
   }

   static int withAlpha(int argb, float alpha) {
      return argb & 0xFFFFFF | Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F) << 24;
   }

   static int withAlphaAbgr(int abgr, float alpha) {
      return abgr & 0xFFFFFF | Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F) << 24;
   }

   static int abgr(int argb) {
      return argb & 0xFF00FF00 | argb >> 16 & 0xFF | (argb & 0xFF) << 16;
   }
}
