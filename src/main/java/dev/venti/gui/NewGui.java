package dev.venti.gui;

import dev.venti.config.BooleanSetting;
import dev.venti.config.ColorSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.config.Setting;
import dev.venti.gui.image.ThemeImages;
import dev.venti.imgui.ImGuiManager;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.modules.spotify.SpotifyHud;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import imgui.flag.ImDrawFlags;
import imgui.flag.ImGuiCond;
import imgui.flag.ImGuiStyleVar;
import imgui.flag.ImGuiWindowFlags;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

import static dev.venti.gui.ClickGui.TEXT;
import static dev.venti.gui.ClickGui.TEXT_DIM;
import static dev.venti.gui.ClickGui.TEXT_FAINT;
import static dev.venti.gui.ClickGui.abgr;
import static dev.venti.gui.ClickGui.ellipsize;
import static dev.venti.gui.ClickGui.ellipsizeWith;
import static dev.venti.gui.ClickGui.withAlphaAbgr;

final class NewGui {
   private static final float TOP = 62.0F;
   private static final int PAGE_FADE = "venti.v2.page".hashCode();
   private final ClickGui owner;
   private final Map<String, String> tabs = new HashMap<>();
   private boolean advanced;
   private final Map<String, Boolean> folded = new HashMap<>();
   private final float[] color = new float[4];
   private String lastView = "";
   private final String version;

   NewGui(ClickGui owner) {
      this.owner = owner;
      this.version = FabricLoader.getInstance().getModContainer("venti").map(c -> {
         String v = c.getMetadata().getVersion().getFriendlyString();
         int plus = v.indexOf('+');
         return plus > 0 ? v.substring(0, plus) : v;
      }).orElse("");
   }

   void render(Theme theme, float s, int accent) {
      int accent2 = abgr(theme.accent2.argb());
      ImGui.setNextWindowPos(ImGui.getIO().getDisplaySizeX() * 0.5F, ImGui.getIO().getDisplaySizeY() * 0.5F, ImGuiCond.FirstUseEver, 0.5F, 0.5F);
      ImGui.setNextWindowSize(940.0F * s, 600.0F * s, ImGuiCond.FirstUseEver);
      ImGui.setNextWindowSizeConstraints(640.0F * s, 420.0F * s, 4000.0F, 4000.0F);
      float r = Math.max(8.0F, theme.rounding.get() * 1.6F) * s;
      ImGui.pushStyleVar(ImGuiStyleVar.WindowRounding, r);
      if (ImGui.begin("Venti##venti_gui_v2", ImGuiWindowFlags.NoTitleBar | ImGuiWindowFlags.NoCollapse | ImGuiWindowFlags.NoScrollbar | ImGuiWindowFlags.NoScrollWithMouse)) {
         this.owner.backgroundImage(theme, r);
         float ww = ImGui.getWindowWidth();
         float wh = ImGui.getWindowHeight();
         float side = ww < 780.0F * s ? 68.0F * s : 212.0F * s;
         this.sidebar(theme, side, wh, r, s, accent, accent2);
         if (this.owner.configs && this.owner.searchActive && !this.owner.search.get().isBlank()) {
            this.owner.configs = false;
         }

         this.owner.searchHint = this.owner.open != null && !this.owner.configs ? "Search settings..." : "Search modules";
         if (ImGui.getIO().getKeyCtrl() && ImGui.isKeyPressed(imgui.flag.ImGuiKey.F)) {
            this.owner.focusSearch = true;
         }

         this.topBar(theme, side, ww, s, accent);
         String view = this.owner.configs ? "cfg" : this.owner.open != null ? "m:" + this.owner.open.id() : this.owner.search.get().isBlank() ? "c:" + this.owner.category.name() : "s";
         if (!view.equals(this.lastView)) {
            this.lastView = view;
            GuiAnim.set(PAGE_FADE, 0.0F);
         }

         float page = GuiAnim.ease(GuiAnim.approach(PAGE_FADE, 1.0F, 9.0F));
         float slide = (1.0F - page) * 10.0F * s;
         ImGui.setCursorPos(side, TOP * s + slide);
         ImGui.pushStyleVar(ImGuiStyleVar.Alpha, Math.max(0.02F, page));
         ImGui.beginChild("##v2_body", Math.max(1.0F, ww - side), Math.max(1.0F, wh - TOP * s - slide), false);
         float pad = 22.0F * s;
         float width = ImGui.getContentRegionAvailX() - pad * 2.0F;
         if (this.owner.configs) {
            this.owner.configsPage.render(this.owner, s, accent);
         } else if (this.owner.open == null) {
            this.moduleList(theme, s, accent, accent2, pad, width);
         } else {
            this.modulePage(this.owner.open, theme, s, accent, accent2, pad, width);
         }

         ImGui.endChild();
         ImGui.popStyleVar();
      }

      ImGui.end();
      ImGui.popStyleVar();
   }

   private void sidebar(Theme theme, float w, float h, float r, float s, int accent, int accent2) {
      float x = ImGui.getWindowPosX();
      float y = ImGui.getWindowPosY();
      ImDrawList dl = ImGui.getWindowDrawList();
      boolean compact = w < 100.0F * s;
      dl.addRectFilled(x, y, x + w, y + h, abgr(0x07FFFFFF), r, ImDrawFlags.RoundCornersLeft);
      dl.addLine(x + w, y + 18.0F * s, x + w, y + h - 18.0F * s, abgr(0x10FFFFFF));
      float t = 36.0F * s;
      float bx = compact ? x + (w - t) * 0.5F : x + 20.0F * s;
      float by = y + 20.0F * s;
      drawLogo(dl, bx, by, t, s, accent, accent2);
      if (!compact) {
         dl.addText(ImGuiManager.getInstance().categoryFont(), Math.round(16.5F * s), bx + t + 11.0F * s, by + 1.0F * s, abgr(0xFFE6DEFF), "Venti");
         dl.addText(ImGuiManager.getInstance().smallFont(), Math.round(11.0F * s), bx + t + 11.0F * s, by + 21.0F * s, abgr(TEXT_FAINT), this.version.isEmpty() ? "Client" : "Client · " + this.version);
      }

      float cy = by + t + 26.0F * s;
      if (!compact) {
         this.sideLabel(dl, x + 24.0F * s, cy, "CATEGORIES", s);
         cy += 20.0F * s;
      }

      for (ModuleCategory category : ModuleCategory.values()) {
         int count = 0;
         for (Module module : theme.ordered()) {
            if (module.category() == category && !(module instanceof Theme)) {
               count++;
            }
         }

         boolean selected = this.selected(category);
         if (this.sideRow("cat_" + category.name(), category.label, String.valueOf(count), PanelsGui.iconFor(category), null, selected, x, cy, w, compact, s, accent, accent2)) {
            this.owner.category = category;
            this.owner.open = null;
            this.owner.configs = false;
            this.owner.search.set("");
         }

         cy += 40.0F * s;
      }

      if (!compact) {
         List<Module> pinned = new ArrayList<>();
         for (Module module : theme.ordered()) {
            if (theme.isFavorite(module) && !(module instanceof Theme)) {
               pinned.add(module);
            }
         }

         float bottomTop = y + h - 104.0F * s;
         if (!pinned.isEmpty() && cy + 60.0F * s < bottomTop) {
            cy += 14.0F * s;
            this.sideLabel(dl, x + 24.0F * s, cy, "PINNED", s);
            cy += 18.0F * s;
            for (Module module : pinned) {
               if (cy + 30.0F * s > bottomTop) {
                  break;
               }

               if (this.pinnedRow(module, theme, x, cy, w, s, accent)) {
                  this.openModule(module);
               }

               cy += 30.0F * s;
            }
         }
      }

      float rowY = y + h - 92.0F * s;
      if (this.sideRow("theme", "Theme", null, PanelsGui.Icon.MENU, null, this.owner.open instanceof Theme && !this.owner.configs, x, rowY, w, compact, s, accent, accent2)) {
         this.owner.open = theme;
         this.owner.configs = false;
         this.owner.search.set("");
      }

      if (this.sideRow("configs", "Configs", null, PanelsGui.Icon.FOLDER, null, this.owner.configs, x, rowY + 42.0F * s, w, compact, s, accent, accent2)) {
         this.owner.configs = true;
         this.owner.open = null;
         this.owner.search.set("");
      }
   }

   private boolean selected(ModuleCategory category) {
      if (this.owner.configs || !this.owner.search.get().isBlank()) {
         return false;
      }

      Module open = this.owner.open;
      return open == null ? this.owner.category == category : !(open instanceof Theme) && open.category() == category;
   }

   private void sideLabel(ImDrawList dl, float x, float y, String label, float s) {
      dl.addText(ImGuiManager.getInstance().smallFont(), Math.round(10.5F * s), x, y, abgr(0xFF5E5A7E), label);
   }

   private boolean sideRow(String id, String label, String count, PanelsGui.Icon icon, Integer dot, boolean selected, float wx, float y, float w, boolean compact, float s, int accent, int accent2) {
      float x = wx + 12.0F * s;
      float rw = w - 24.0F * s;
      float h = 36.0F * s;
      ImGui.setCursorScreenPos(x, y);
      boolean clicked = ImGui.invisibleButton("##side_" + id, rw, h);
      boolean hovered = ImGui.isItemHovered();
      if (hovered && compact) {
         ImGui.setTooltip(label);
      }

      ImDrawList dl = ImGui.getWindowDrawList();
      float hover = GuiAnim.approach("##side_" + id + "#h", hovered ? 1.0F : 0.0F, 16.0F);
      float sel = GuiAnim.ease(GuiAnim.approach("##side_" + id + "#s", selected ? 1.0F : 0.0F, 12.0F));
      if (hover > 0.01F || sel > 0.01F) {
         int fill = GuiAnim.mix(withAlphaAbgr(abgr(0xFFFFFFFF), 0.05F * hover), withAlphaAbgr(GuiAnim.mix(accent, accent2, 0.25F), 0.20F), sel);
         dl.addRectFilled(x, y, x + rw, y + h, fill, 10.0F * s);
      }

      if (sel > 0.01F) {
         float bh = (h - 14.0F * s) * sel;
         float by = y + (h - bh) * 0.5F;
         dl.addRectFilledMultiColor(x, by, x + 3.0F * s, by + bh, accent, accent, accent2, accent2);
      }

      int ink = GuiAnim.mix(GuiAnim.mix(abgr(TEXT_DIM), abgr(TEXT), hover), abgr(0xFFFFFFFF), sel);
      int iconInk = GuiAnim.mix(GuiAnim.mix(abgr(0xFF7D7899), abgr(TEXT), hover), GuiAnim.mix(accent2, abgr(0xFFFFFFFF), 0.35F), sel);
      float iconX = compact ? x + rw * 0.5F : x + 22.0F * s;
      PanelsGui.drawIcon(dl, icon, iconX, y + h * 0.5F, 6.5F * s, iconInk);
      if (!compact) {
         dl.addText(ImGuiManager.getInstance().categoryFont(), Math.round(14.0F * s), x + 42.0F * s, y + (h - 14.0F * s) * 0.5F - 1.0F * s, ink, label);
         if (count != null) {
            ImFont small = ImGuiManager.getInstance().smallFont();
            float cw = small.calcTextSizeAX(11.0F * s, Float.MAX_VALUE, 0.0F, count);
            int countInk = GuiAnim.mix(abgr(0xFF5E5A7E), GuiAnim.mix(accent2, abgr(0xFFFFFFFF), 0.4F), sel);
            dl.addText(small, Math.round(11.0F * s), x + rw - 12.0F * s - cw, y + (h - 11.0F * s) * 0.5F, countInk, count);
         }
      }

      return clicked;
   }

   private boolean pinnedRow(Module module, Theme theme, float wx, float y, float w, float s, int accent) {
      float x = wx + 12.0F * s;
      float rw = w - 24.0F * s;
      float h = 28.0F * s;
      ImGui.setCursorScreenPos(x, y);
      boolean clicked = ImGui.invisibleButton("##pin_" + module.id(), rw, h);
      boolean hovered = ImGui.isItemHovered();
      ImDrawList dl = ImGui.getWindowDrawList();
      float hover = GuiAnim.approach("##pin_" + module.id() + "#h", hovered ? 1.0F : 0.0F, 16.0F);
      if (hover > 0.01F) {
         dl.addRectFilled(x, y, x + rw, y + h, withAlphaAbgr(abgr(0xFFFFFFFF), 0.05F * hover), 8.0F * s);
      }

      ClickGui.drawStar(dl, x + 14.0F * s, y + h * 0.5F, 5.5F * s, abgr(theme.starArgb(true, hover)), true, s);
      ImFont small = ImGuiManager.getInstance().smallFont();
      dl.addText(small, Math.round(13.0F * s), x + 30.0F * s, y + (h - 13.0F * s) * 0.5F, GuiAnim.mix(abgr(TEXT_DIM), abgr(TEXT), hover),
         ellipsize(module.name(), rw - 52.0F * s, 13.0F * s));
      dl.addCircleFilled(x + rw - 12.0F * s, y + h * 0.5F, 3.5F * s, module.isEnabled() ? accent : abgr(0xFF3A3652), 12);
      return clicked;
   }

   static void drawLogo(ImDrawList dl, float x, float y, float size, float s, int accent, int accent2) {
      dl.addRectFilled(x, y, x + size, y + size, abgr(0x0AFFFFFF), size * 0.28F);
      dl.addRect(x, y, x + size, y + size, withAlphaAbgr(GuiAnim.mix(accent, accent2, 0.4F), 0.45F), size * 0.28F, 0, 1.2F * s);
      int ink = GuiAnim.mix(abgr(0xFFFFFFFF), GuiAnim.mix(accent, accent2, 0.5F), 0.3F);
      float th = Math.max(1.6F, size * 0.07F);
      dl.addLine(x + size * 0.29F, y + size * 0.31F, x + size * 0.5F, y + size * 0.71F, ink, th);
      dl.addLine(x + size * 0.5F, y + size * 0.71F, x + size * 0.71F, y + size * 0.31F, ink, th);
   }

   private void topBar(Theme theme, float side, float ww, float s, int accent) {
      float x = ImGui.getWindowPosX() + side + 22.0F * s;
      float y = ImGui.getWindowPosY();
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont small = ImGuiManager.getInstance().smallFont();
      String parent;
      String current;
      Module open = this.owner.open;
      if (this.owner.configs) {
         parent = null;
         current = "Configs";
      } else if (open != null) {
         parent = open instanceof Theme ? "Appearance" : open.category().label;
         current = open.name();
      } else if (!this.owner.search.get().isBlank()) {
         parent = null;
         current = "Search";
      } else {
         parent = "Modules";
         current = this.owner.category.label;
      }

      float px = 12.5F * s;
      float ty = y + (TOP * s - px) * 0.5F;
      float cx = x;
      if (parent != null) {
         float pw = small.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, parent);
         boolean back = open != null || this.owner.configs;
         float hover = 0.0F;
         if (back) {
            ImGui.setCursorScreenPos(cx - 4.0F * s, ty - 4.0F * s);
            if (ImGui.invisibleButton("##v2_crumb", pw + 8.0F * s, px + 8.0F * s)) {
               if (open != null && !(open instanceof Theme)) {
                  this.owner.category = open.category();
               }

               this.owner.open = null;
               this.owner.configs = false;
               this.owner.search.set("");
            }

            hover = GuiAnim.approach("##v2_crumb#h", ImGui.isItemHovered() ? 1.0F : 0.0F, 16.0F);
         }

         dl.addText(small, Math.round(px), cx, ty, GuiAnim.mix(abgr(0xFF6B6790), abgr(TEXT), hover), parent);
         cx += pw + 8.0F * s;
         float my = ty + px * 0.5F;
         dl.addLine(cx, my - 3.0F * s, cx + 3.0F * s, my, abgr(0xFF6B6790), 1.4F * s);
         dl.addLine(cx + 3.0F * s, my, cx, my + 3.0F * s, abgr(0xFF6B6790), 1.4F * s);
         cx += 11.0F * s;
      }

      dl.addText(small, Math.round(px), cx, ty, abgr(0xFFD8D2EE), current);
      float right = ImGui.getWindowPosX() + ww - 18.0F * s;
      float cs = 30.0F * s;
      float closeX = right - cs;
      float closeY = y + (TOP * s - cs) * 0.5F;
      ImGui.setCursorScreenPos(closeX, closeY);
      if (ImGui.invisibleButton("##v2_close", cs, cs)) {
         this.owner.closeRequested = true;
      }

      float ch = GuiAnim.approach("##v2_close#h", ImGui.isItemHovered() ? 1.0F : 0.0F, 16.0F);
      dl.addRectFilled(closeX, closeY, closeX + cs, closeY + cs, GuiAnim.mix(abgr(0x0DFFFFFF), abgr(0x22FFFFFF), ch), 9.0F * s);
      float mx = closeX + cs * 0.5F;
      float myc = closeY + cs * 0.5F;
      float a = 4.5F * s;
      int ink = GuiAnim.mix(abgr(0xFF8A85A8), abgr(0xFFFFFFFF), ch);
      dl.addLine(mx - a, myc - a, mx + a, myc + a, ink, 1.6F * s);
      dl.addLine(mx - a, myc + a, mx + a, myc - a, ink, 1.6F * s);
      float searchRight = closeX - 12.0F * s;
      float searchW = Math.min(300.0F * s, (ww - side) * 0.42F);
      float sy = y + (TOP * s - 34.0F * s) * 0.5F;
      ImGui.setCursorScreenPos(searchRight - searchW, sy);
      this.owner.searchBox(searchW, s, accent);
      if (this.owner.search.get().isEmpty() && !this.owner.searchActive) {
         String key = "Ctrl F";
         float kw = small.calcTextSizeAX(11.0F * s, Float.MAX_VALUE, 0.0F, key) + 14.0F * s;
         float kh = 20.0F * s;
         float sh = ImGui.getItemRectSizeY();
         float kx = searchRight - 8.0F * s - kw;
         float ky = sy + (sh - kh) * 0.5F;
         dl.addRectFilled(kx, ky, kx + kw, ky + kh, abgr(0x14FFFFFF), 6.0F * s);
         dl.addRect(kx, ky, kx + kw, ky + kh, abgr(0x1FFFFFFF), 6.0F * s, 0, 1.0F);
         dl.addText(small, Math.round(11.0F * s), kx + 7.0F * s, ky + (kh - 11.0F * s) * 0.5F, abgr(0xFF8A85A8), key);
      }

      dl.addLine(x - 22.0F * s + 12.0F * s, y + TOP * s - 0.5F, right + 6.0F * s, y + TOP * s - 0.5F, abgr(0x0CFFFFFF));
   }

   private void openModule(Module module) {
      this.owner.open = module;
      this.owner.configs = false;
      this.owner.search.set("");
   }

   private void moduleList(Theme theme, float s, int accent, int accent2, float pad, float width) {
      String query = this.owner.search.get().strip().toLowerCase(Locale.ROOT);
      boolean searching = !query.isEmpty();
      List<Module> shown = new ArrayList<>();
      int enabled = 0;
      for (Module module : theme.ordered()) {
         boolean match = searching
            ? module.name().toLowerCase(Locale.ROOT).contains(query) || module.description().toLowerCase(Locale.ROOT).contains(query)
            : module.category() == this.owner.category;
         if (match && !(module instanceof Theme)) {
            shown.add(module);
            enabled += module.isEnabled() ? 1 : 0;
         }
      }

      ImGui.setCursorPos(pad, 18.0F * s);
      float hx = ImGui.getCursorScreenPosX();
      float hy = ImGui.getCursorScreenPosY();
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont title = ImGuiManager.getInstance().titleFont();
      String heading = searching ? "Search" : this.owner.category.label;
      dl.addText(title, Math.round(24.0F * s), hx, hy, abgr(TEXT), heading);
      float hw = title.calcTextSizeAX(24.0F * s, Float.MAX_VALUE, 0.0F, heading);
      float lx = this.owner.chip(dl, hx + hw + 14.0F * s, hy + 6.0F * s, shown.size() + (shown.size() == 1 ? " module" : " modules"), abgr(TEXT_DIM), abgr(0x10FFFFFF), s);
      this.owner.chip(dl, lx + 6.0F * s, hy + 6.0F * s, enabled + " on", enabled > 0 ? abgr(0xFFFFFFFF) : abgr(TEXT_DIM),
         enabled > 0 ? withAlphaAbgr(GuiAnim.mix(accent, accent2, 0.3F), 0.30F) : abgr(0x10FFFFFF), s);
      ImGui.setCursorScreenPos(hx, hy + 44.0F * s);
      ImGui.dummy(0.0F, 0.0F);
      if (shown.isEmpty()) {
         this.owner.emptyState(searching, s, accent);
         return;
      }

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

      boolean grid = theme.moduleView.is("Grid");
      boolean showLabels = searching || labels.contains("Pinned");
      for (int g = 0; g < groups.size(); g++) {
         if (showLabels) {
            ImGui.setCursorPosX(pad);
            float sx = ImGui.getCursorScreenPosX();
            float sy = ImGui.getCursorScreenPosY();
            String upper = labels.get(g).toUpperCase(Locale.ROOT);
            int ink = labels.get(g).equals("Pinned") ? abgr(theme.starArgb(true, 0.0F)) : abgr(0xFF6B6790);
            dl.addText(ImGuiManager.getInstance().smallFont(), Math.round(11.0F * s), sx + 2.0F * s, sy + 2.0F * s, ink, upper);
            ImGui.dummy(0.0F, 22.0F * s);
         }

         List<Module> list = groups.get(g);
         float gap = 12.0F * s;
         int columns = grid ? (width >= 3.0F * 210.0F * s + 2.0F * gap ? 3 : 2) : 1;
         float cardW = (width - gap * (columns - 1)) / columns;
         float cardH = grid ? 114.0F * s : 64.0F * s;
         for (int i = 0; i < list.size(); i++) {
            int col = i % columns;
            ImGui.setCursorPosX(pad + col * (cardW + gap));
            float rowY = ImGui.getCursorPosY();
            this.card(list.get(i), theme, cardW, cardH, grid, s, accent, accent2);
            if (col < columns - 1 && i + 1 < list.size()) {
               ImGui.setCursorPosY(rowY);
            } else {
               ImGui.dummy(0.0F, gap);
            }
         }

         ImGui.dummy(0.0F, 6.0F * s);
      }

      ImGui.dummy(0.0F, 12.0F * s);
   }

   private void card(Module module, Theme theme, float w, float h, boolean grid, float s, int accent, int accent2) {
      float x = ImGui.getCursorScreenPosX();
      float y = ImGui.getCursorScreenPosY();
      ImDrawList dl = ImGui.getWindowDrawList();
      String id = "##v2card_" + module.id();
      boolean hovered = ImGui.isMouseHoveringRect(x, y, x + w, y + h) && ImGui.isWindowHovered();
      float hover = GuiAnim.approach(id + "#h", hovered ? 1.0F : 0.0F, 14.0F);
      float lit = GuiAnim.approach(id + "#on", module.isEnabled() ? 1.0F : 0.0F, 10.0F);
      float rounding = 14.0F * s;
      int base = GuiAnim.mix(abgr(0x09FFFFFF), abgr(0x13FFFFFF), hover);
      dl.addRectFilled(x, y, x + w, y + h, GuiAnim.mix(base, withAlphaAbgr(accent, 0.10F + 0.04F * hover), lit), rounding);
      dl.addRect(x, y, x + w, y + h, GuiAnim.mix(GuiAnim.mix(abgr(0x10FFFFFF), abgr(0x1CFFFFFF), hover), withAlphaAbgr(GuiAnim.mix(accent, accent2, 0.35F), 0.45F), lit), rounding, 0, 1.0F);
      float tile = grid ? 34.0F * s : 36.0F * s;
      float tx = x + 14.0F * s;
      float ty = grid ? y + 14.0F * s : y + (h - tile) * 0.5F;
      dl.addRectFilled(tx, ty, tx + tile, ty + tile, GuiAnim.mix(abgr(0x10FFFFFF), withAlphaAbgr(GuiAnim.mix(accent, accent2, 0.3F), 0.28F), lit), 10.0F * s);
      PanelsGui.drawIcon(dl, PanelsGui.iconFor(module.category()), tx + tile * 0.5F, ty + tile * 0.5F, tile * 0.21F,
         GuiAnim.mix(abgr(0xFF8D88A8), abgr(0xFFFFFFFF), lit));
      float right = x + w - 14.0F * s;
      float toggleW = 36.0F * s;
      float toggleH = 20.0F * s;
      float controlsY = grid ? ty + (tile - toggleH) * 0.5F : y + (h - toggleH) * 0.5F;
      ImGui.setCursorScreenPos(right - toggleW, controlsY);
      if (gradToggle(id + "#t", module.isEnabled(), toggleW, toggleH, s, accent, accent2)) {
         module.toggle();
      }

      float star = 22.0F * s;
      float starX = right - toggleW - 8.0F * s - star;
      this.owner.starButton(module, theme, starX, controlsY + (toggleH - star) * 0.5F, star, s);
      String key = module.settings().bind > 0 ? ClickGui.keyName(module.settings().bind) : null;
      ImFont name = ImGuiManager.getInstance().categoryFont();
      ImFont small = ImGuiManager.getInstance().smallFont();
      float clickRight;
      if (grid) {
         float room = w - 28.0F * s;
         float nameRoom = room;
         if (key != null) {
            float chipLeft = this.owner.keyChip(dl, right, y + 64.0F * s, key, s, accent);
            nameRoom = chipLeft - tx - 8.0F * s;
         }

         dl.addText(name, Math.round(15.0F * s), tx, y + 56.0F * s, abgr(TEXT), ellipsizeWith(name, module.name(), nameRoom, 15.0F * s));
         dl.addText(small, Math.round(12.0F * s), tx, y + 80.0F * s, abgr(TEXT_DIM), ellipsize(module.description(), room, 12.0F * s));
         ImGui.setCursorScreenPos(x, y + 50.0F * s);
         if (ImGui.invisibleButton(id + "#o1", w, h - 50.0F * s)) {
            this.openModule(module);
         }

         clickRight = starX - 4.0F * s;
         ImGui.setCursorScreenPos(tx + tile, y);
         if (ImGui.invisibleButton(id + "#o2", Math.max(1.0F, clickRight - tx - tile), 50.0F * s)) {
            this.openModule(module);
         }
      } else {
         float chipRight = starX - 8.0F * s;
         float chipLeft = key != null ? this.owner.keyChip(dl, chipRight, y + h * 0.5F, key, s, accent) : chipRight;
         float textX = tx + tile + 14.0F * s;
         float room = chipLeft - textX - 12.0F * s;
         dl.addText(name, Math.round(15.0F * s), textX, y + 13.0F * s, abgr(TEXT), ellipsizeWith(name, module.name(), room, 15.0F * s));
         dl.addText(small, Math.round(12.5F * s), textX, y + 35.0F * s, abgr(TEXT_DIM), ellipsize(module.description(), room, 12.5F * s));
         ImGui.setCursorScreenPos(x, y);
         if (ImGui.invisibleButton(id + "#o1", Math.max(1.0F, chipLeft - x - 4.0F * s), h)) {
            this.openModule(module);
         }
      }

      ImGui.setCursorScreenPos(x, y + h);
      ImGui.dummy(0.0F, 0.0F);
   }

   static String tabOf(Module module, Setting<?> setting) {
      String group = setting.group();
      if (group == null) {
         return ClickGui.groupOf(module, setting);
      }

      int slash = group.indexOf('/');
      return slash >= 0 ? group.substring(0, slash) : group;
   }

   static String cardOf(Module module, Setting<?> setting) {
      return ClickGui.groupOf(module, setting);
   }

   private void modulePage(Module module, Theme theme, float s, int accent, int accent2, float pad, float width) {
      ImGui.setCursorPos(pad, 18.0F * s);
      this.banner(module, theme, width, s, accent, accent2);
      CustomPage custom = module instanceof CustomPage page ? page : null;
      if (custom != null && custom.pageFirst()) {
         ImGui.setCursorPosX(pad);
         custom.renderPage(width, s, accent);
         ImGui.dummy(0.0F, 10.0F * s);
      }

      if (custom != null && !custom.showSettings()) {
         ImGui.dummy(0.0F, 16.0F * s);
         return;
      }

      String query = this.owner.search.get().strip().toLowerCase(Locale.ROOT);
      boolean searching = !query.isEmpty();
      boolean anyAdvanced = false;
      Map<String, Map<String, List<Setting<?>>>> tabs = new LinkedHashMap<>();
      for (Setting<?> setting : module.settings().all()) {
         if (!setting.visible()) {
            continue;
         }

         if (setting.advanced()) {
            anyAdvanced = true;
            if (!this.advanced && !searching) {
               continue;
            }
         }

         if (searching && !setting.name().toLowerCase(Locale.ROOT).contains(query)) {
            continue;
         }

         String tab = searching ? "Results" : tabOf(module, setting);
         String card = searching ? "Matching settings" : cardOf(module, setting);
         tabs.computeIfAbsent(tab, k -> new LinkedHashMap<>()).computeIfAbsent(card, k -> new ArrayList<>()).add(setting);
      }

      boolean tabbed = !searching && tabs.size() >= 3;
      if (tabbed) {
         Map<String, List<Setting<?>>> general = tabs.remove("General");
         if (general != null) {
            tabs.put("General", general);
         }
      }

      String current = null;
      if (tabbed) {
         current = this.tabs.get(module.id());
         if (current == null || !tabs.containsKey(current)) {
            current = tabs.keySet().iterator().next();
         }
      }

      ImGui.setCursorPosX(pad);
      float rx = ImGui.getCursorScreenPosX();
      float ry = ImGui.getCursorScreenPosY();
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont small = ImGuiManager.getInstance().smallFont();
      float rightEdge = rx + width;
      String resetLabel = tabbed ? "Reset section" : "Reset all";
      float resetW = small.calcTextSizeAX(12.5F * s, Float.MAX_VALUE, 0.0F, resetLabel);
      ImGui.setCursorScreenPos(rightEdge - resetW, ry + 7.0F * s);
      boolean reset = ImGui.invisibleButton("##v2_reset", resetW, 18.0F * s);
      float resetHover = GuiAnim.approach("##v2_reset#h", ImGui.isItemHovered() ? 1.0F : 0.0F, 16.0F);
      dl.addText(small, Math.round(12.5F * s), rightEdge - resetW, ry + 9.0F * s, GuiAnim.mix(GuiAnim.mix(accent2, abgr(0xFFFFFFFF), 0.25F), abgr(0xFFFFFFFF), resetHover), resetLabel);
      float controlsLeft = rightEdge - resetW - 26.0F * s;
      if (anyAdvanced) {
         float tw = 40.0F * s;
         float th = 20.0F * s;
         float advW = small.calcTextSizeAX(12.5F * s, Float.MAX_VALUE, 0.0F, "Advanced");
         float basicW = small.calcTextSizeAX(12.5F * s, Float.MAX_VALUE, 0.0F, "Basic");
         float advX = controlsLeft - advW;
         float tx = advX - 10.0F * s - tw;
         float bx = tx - 10.0F * s - basicW;
         ImGui.setCursorScreenPos(tx, ry + 6.0F * s);
         if (gradToggle("##v2_adv", this.advanced, tw, th, s, accent, accent2)) {
            this.advanced = !this.advanced;
         }

         if (ImGui.isItemHovered()) {
            ImGui.setTooltip("Advanced shows the rarely needed options too");
         }

         dl.addText(small, Math.round(12.5F * s), bx, ry + 9.0F * s, this.advanced ? abgr(0xFF6B6790) : abgr(TEXT), "Basic");
         dl.addText(small, Math.round(12.5F * s), advX, ry + 9.0F * s, this.advanced ? abgr(TEXT) : abgr(0xFF6B6790), "Advanced");
         controlsLeft = bx - 18.0F * s;
      }

      if (tabbed) {
         float tx = rx;
         float ty = ry;
         float th = 32.0F * s;
         for (String name : tabs.keySet()) {
            float tw = small.calcTextSizeAX(13.0F * s, Float.MAX_VALUE, 0.0F, name) + 34.0F * s;
            if (tx + tw > controlsLeft && tx > rx) {
               tx = rx;
               ty += th + 8.0F * s;
            }

            boolean on = name.equals(current);
            ImGui.setCursorScreenPos(tx, ty);
            if (ImGui.invisibleButton("##v2_tab_" + name, tw, th)) {
               this.tabs.put(module.id(), name);
               current = name;
               on = true;
            }

            float hover = GuiAnim.approach("##v2_tab_" + module.id() + name + "#h", ImGui.isItemHovered() ? 1.0F : 0.0F, 16.0F);
            float sel = GuiAnim.ease(GuiAnim.approach("##v2_tab_" + module.id() + name + "#s", on ? 1.0F : 0.0F, 14.0F));
            dl.addRectFilled(tx, ty, tx + tw, ty + th, GuiAnim.mix(abgr(0x0DFFFFFF), abgr(0x17FFFFFF), hover), th * 0.5F);
            if (sel > 0.01F) {
               gradPill(dl, tx, ty, tw, th, withAlphaAbgr(accent, sel), withAlphaAbgr(accent2, sel));
            }

            ImFont font = sel > 0.5F ? ImGuiManager.getInstance().categoryFont() : small;
            float lw = font.calcTextSizeAX(13.0F * s, Float.MAX_VALUE, 0.0F, name);
            dl.addText(font, Math.round(13.0F * s), tx + (tw - lw) * 0.5F, ty + (th - 13.0F * s) * 0.5F - 0.5F * s,
               GuiAnim.mix(GuiAnim.mix(abgr(0xFFA8A3C6), abgr(TEXT), hover), abgr(0xFFFFFFFF), sel), name);
            tx += tw + 8.0F * s;
         }

         ImGui.setCursorScreenPos(rx, ty + th + 16.0F * s);
      } else {
         String label = searching ? "MATCHING SETTINGS" : "SETTINGS";
         dl.addText(small, Math.round(11.0F * s), rx + 2.0F * s, ry + 10.0F * s, abgr(0xFF6B6790), label);
         ImGui.setCursorScreenPos(rx, ry + 38.0F * s);
      }

      ImGui.dummy(0.0F, 0.0F);
      if (reset) {
         List<Setting<?>> section = null;
         if (tabbed) {
            section = new ArrayList<>();
            for (List<Setting<?>> list : tabs.get(current).values()) {
               section.addAll(list);
            }
         }

         this.reset(module, theme, section);
      }

      SpotifyHud spotify = module instanceof SpotifyHud hud ? hud : null;
      boolean preview = spotify != null && width >= 640.0F * s;
      float gap = 18.0F * s;
      float previewW = preview ? Math.min(380.0F * s, width * 0.4F) : 0.0F;
      float leftW = preview ? width - previewW - gap : width;
      float colX = ImGui.getCursorScreenPosX() + pad;
      float colY = ImGui.getCursorScreenPosY();
      float previewBottom = colY;
      if (preview) {
         previewBottom = this.spotifyPreview(spotify, colX + leftW + gap, colY, previewW, s, accent, accent2);
      }

      ImGui.setCursorScreenPos(colX, colY);
      if (tabs.isEmpty()) {
         ImGui.setCursorScreenPos(colX + 4.0F * s, colY);
         ImGui.textDisabled(searching ? "No settings match \"" + query + "\"." : "No options to show.");
      } else {
         Map<String, Map<String, List<Setting<?>>>> shown = tabbed ? Map.of(current, tabs.get(current)) : tabs;
         int index = 0;
         for (Map<String, List<Setting<?>>> cards : shown.values()) {
            for (Map.Entry<String, List<Setting<?>>> card : cards.entrySet()) {
               ImGui.setCursorScreenPos(colX, ImGui.getCursorScreenPosY());
               boolean foldedByDefault = tabbed && index >= 2;
               this.card(module, card.getKey(), card.getValue(), colX, leftW, foldedByDefault, s, accent, accent2);
               index++;
            }
         }
      }

      if (ImGui.getCursorScreenPosY() < previewBottom) {
         ImGui.setCursorScreenPos(colX, previewBottom);
      }

      ImGui.dummy(0.0F, 0.0F);
      if (custom != null && !custom.pageFirst()) {
         ImGui.dummy(0.0F, 4.0F * s);
         ImGui.setCursorPosX(pad);
         custom.renderPage(width, s, accent);
      }

      ImGui.dummy(0.0F, 18.0F * s);
   }

   private void reset(Module module, Theme theme, List<Setting<?>> section) {
      if (section != null) {
         for (Setting<?> setting : section) {
            setting.reset();
         }
      } else {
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
      }

      module.settings().save();
   }

   private void card(Module module, String title, List<Setting<?>> settings, float x, float width, boolean foldedByDefault, float s, int accent, int accent2) {
      String key = module.id() + "/" + title;
      boolean folded = this.folded.getOrDefault(key, foldedByDefault);
      float y = ImGui.getCursorScreenPosY();
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont small = ImGuiManager.getInstance().smallFont();
      float headH = 50.0F * s;
      dl.channelsSplit(2);
      dl.channelsSetCurrent(1);
      ImGui.setCursorScreenPos(x, y);
      if (ImGui.invisibleButton("##v2_fold_" + key, width, headH)) {
         this.folded.put(key, !folded);
         folded = !folded;
      }

      float hover = GuiAnim.approach("##v2_fold_" + key + "#h", ImGui.isItemHovered() ? 1.0F : 0.0F, 16.0F);
      ImFont name = ImGuiManager.getInstance().categoryFont();
      dl.addText(name, Math.round(14.5F * s), x + 22.0F * s, y + (headH - 14.5F * s) * 0.5F - 1.0F * s, folded ? GuiAnim.mix(abgr(0xFFA8A3C6), abgr(TEXT), hover) : abgr(0xFFFFFFFF), title);
      float tw = name.calcTextSizeAX(14.5F * s, Float.MAX_VALUE, 0.0F, title);
      float chevX = x + width - 24.0F * s;
      float cy = y + headH * 0.5F;
      float t = GuiAnim.ease(GuiAnim.approach("##v2_fold_" + key + "#t", folded ? 1.0F : 0.0F, 12.0F));
      float a = 4.0F * s;
      float tip = a * 0.6F * (2.0F * t - 1.0F);
      int chev = GuiAnim.mix(abgr(0xFF6B6790), abgr(TEXT), hover);
      dl.addLine(chevX - a, cy - tip, chevX, cy + tip, chev, 1.6F * s);
      dl.addLine(chevX, cy + tip, chevX + a, cy - tip, chev, 1.6F * s);
      if (folded) {
         String count = settings.size() + (settings.size() == 1 ? " option" : " options");
         dl.addText(small, Math.round(12.0F * s), x + 22.0F * s + tw + 14.0F * s, y + (headH - 12.0F * s) * 0.5F, abgr(0xFF5E5A7E), count);
         float dx = chevX - 22.0F * s;
         int dots = 0;
         for (int i = settings.size() - 1; i >= 0 && dots < 4; i--) {
            if (settings.get(i) instanceof ColorSetting color) {
               dl.addCircleFilled(dx, cy, 8.0F * s, abgr(color.argb() | 0xFF000000), 20);
               dl.addCircle(dx, cy, 8.0F * s, abgr(0x30FFFFFF), 20, 1.0F);
               dx -= 20.0F * s;
               dots++;
            }
         }
      }

      float bottom = y + headH;
      if (!folded) {
         boolean chips = settings.size() >= 3;
         for (Setting<?> setting : settings) {
            chips &= setting instanceof BooleanSetting;
         }

         ImGui.setCursorScreenPos(x, y + headH - 6.0F * s);
         if (chips) {
            this.chips(module, settings, x + 22.0F * s, width - 44.0F * s, s, accent, accent2);
         } else {
            float inner = width - 44.0F * s;
            for (int i = 0; i < settings.size(); i++) {
               this.v2Row(module, settings.get(i), x + 22.0F * s, inner, s, accent, accent2, i < settings.size() - 1);
            }
         }

         bottom = ImGui.getCursorScreenPosY() + 12.0F * s;
      }

      dl.channelsSetCurrent(0);
      dl.addRectFilled(x, y, x + width, bottom, folded ? abgr(0x06FFFFFF) : abgr(0x09FFFFFF), 16.0F * s);
      dl.addRect(x, y, x + width, bottom, folded ? abgr(0x0FFFFFFF) : abgr(0x12FFFFFF), 16.0F * s, 0, 1.0F);
      dl.channelsMerge();
      ImGui.setCursorScreenPos(x, bottom + 14.0F * s);
      ImGui.dummy(0.0F, 0.0F);
   }

   private void chips(Module module, List<Setting<?>> settings, float x, float width, float s, int accent, int accent2) {
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont font = ImGuiManager.getInstance().smallFont();
      float px = 13.0F * s;
      float h = 34.0F * s;
      float gap = 10.0F * s;
      float cx = x;
      float cy = ImGui.getCursorScreenPosY() + 4.0F * s;
      for (Setting<?> setting : settings) {
         BooleanSetting toggle = (BooleanSetting)setting;
         String label = chipLabel(setting.name());
         boolean on = toggle.get();
         float tw = font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, label);
         float w = tw + (on ? 46.0F : 32.0F) * s;
         if (cx + w > x + width && cx > x) {
            cx = x;
            cy += h + gap;
         }

         ImGui.setCursorScreenPos(cx, cy);
         if (ImGui.invisibleButton("##chip_" + module.id() + setting.key(), w, h)) {
            toggle.set(!on);
            on = !on;
         }

         float hover = GuiAnim.approach("##chip_" + module.id() + setting.key() + "#h", ImGui.isItemHovered() ? 1.0F : 0.0F, 16.0F);
         float lit = GuiAnim.ease(GuiAnim.approach("##chip_" + module.id() + setting.key() + "#on", on ? 1.0F : 0.0F, 14.0F));
         int fill = GuiAnim.mix(GuiAnim.mix(abgr(0x0AFFFFFF), abgr(0x14FFFFFF), hover), withAlphaAbgr(GuiAnim.mix(accent, accent2, 0.3F), 0.24F + 0.08F * hover), lit);
         int border = GuiAnim.mix(abgr(0x1AFFFFFF), withAlphaAbgr(GuiAnim.mix(accent, accent2, 0.5F), 0.7F), lit);
         dl.addRectFilled(cx, cy, cx + w, cy + h, fill, 10.0F * s);
         dl.addRect(cx, cy, cx + w, cy + h, border, 10.0F * s, 0, 1.0F);
         float textX = cx + 16.0F * s;
         if (on) {
            float kx = cx + 15.0F * s;
            float ky = cy + h * 0.5F;
            dl.addLine(kx, ky, kx + 3.5F * s, ky + 3.5F * s, abgr(0xFFFFFFFF), 1.8F * s);
            dl.addLine(kx + 3.5F * s, ky + 3.5F * s, kx + 10.0F * s, ky - 4.0F * s, abgr(0xFFFFFFFF), 1.8F * s);
            textX += 16.0F * s;
         }

         dl.addText(font, Math.round(px), textX, cy + (h - px) * 0.5F, GuiAnim.mix(abgr(0xFF8A8FA8), abgr(0xFFFFFFFF), lit), label);
         cx += w + gap;
      }

      ImGui.setCursorScreenPos(x, cy + h + 6.0F * s);
      ImGui.dummy(0.0F, 0.0F);
   }

   private static String chipLabel(String name) {
      int colon = name.indexOf(": ");
      String label = colon > 0 ? name.substring(colon + 2) : name;
      return label.startsWith("Show ") && !label.startsWith("Show When") ? label.substring(5) : label;
   }

   private void v2Row(Module module, Setting<?> setting, float x, float width, float s, int accent, int accent2, boolean divider) {
      boolean custom = setting instanceof BooleanSetting || setting instanceof NumberSetting || setting instanceof ModeSetting || setting instanceof ColorSetting;
      if (!custom) {
         ImGui.setCursorScreenPos(x, ImGui.getCursorScreenPosY());
         this.owner.row(module, setting, s, accent, width, divider);
         return;
      }

      float rowH = 46.0F * s;
      float y = ImGui.getCursorScreenPosY();
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont font = ImGuiManager.getInstance().smallFont();
      float px = 13.5F * s;
      String label = setting.name();
      int colon = label.indexOf(": ");
      if (colon > 0 && !(module instanceof Theme)) {
         label = label.substring(colon + 2);
      }

      dl.addText(font, Math.round(px), x, y + (rowH - px) * 0.5F, abgr(0xFFD3CFE6), label);
      if (!setting.isDefault()) {
         float lw = font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, label);
         dl.addCircleFilled(x + lw + 9.0F * s, y + rowH * 0.5F, 2.5F * s, accent2, 10);
      }

      ImGui.pushID(module.id() + "/" + setting.key());
      float right = x + width;
      if (setting instanceof BooleanSetting toggle) {
         ImGui.setCursorScreenPos(right - 42.0F * s, y + (rowH - 22.0F * s) * 0.5F);
         if (gradToggle("##v", toggle.get(), 42.0F * s, 22.0F * s, s, accent, accent2)) {
            toggle.set(!toggle.get());
         }
      } else if (setting instanceof ModeSetting mode) {
         this.modeControl(mode, right, y, rowH, s, accent, accent2);
      } else if (setting instanceof NumberSetting number) {
         this.slider(number, right, y, rowH, width, s, accent, accent2);
      } else if (setting instanceof ColorSetting color) {
         this.colorControl(color, right, y, rowH, s);
      }

      ImGui.popID();
      if (divider) {
         dl.addLine(x, y + rowH - 0.5F, right, y + rowH - 0.5F, abgr(0x0DFFFFFF));
      }

      ImGui.setCursorScreenPos(x, y + rowH);
      ImGui.dummy(0.0F, 0.0F);
   }

   private void modeControl(ModeSetting mode, float right, float y, float rowH, float s, int accent, int accent2) {
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont font = ImGuiManager.getInstance().smallFont();
      float px = 12.5F * s;
      List<String> options = Arrays.asList(mode.modes());
      float total = 0.0F;
      for (String option : options) {
         total += font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, option) + 30.0F * s;
      }

      float h = 30.0F * s;
      float top = y + (rowH - h) * 0.5F;
      if (options.size() <= 3 && total <= 260.0F * s) {
         float x = right - total - 4.0F * s;
         dl.addRectFilled(x, top, right, top + h, abgr(0x4D000000), 10.0F * s);
         float sx = x + 2.0F * s;
         for (String option : options) {
            float w = font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, option) + 30.0F * s;
            ImGui.setCursorScreenPos(sx, top + 2.0F * s);
            if (ImGui.invisibleButton("##seg_" + option, w, h - 4.0F * s)) {
               mode.set(option);
            }

            boolean on = option.equals(mode.get());
            float hover = GuiAnim.approach("##seg_" + mode.key() + option + "#h", ImGui.isItemHovered() ? 1.0F : 0.0F, 16.0F);
            if (on) {
               float ih = h - 4.0F * s;
               gradPill(dl, sx, top + 2.0F * s, w, ih, accent, accent2);
            }

            dl.addText(font, Math.round(px), sx + 15.0F * s, top + (h - px) * 0.5F, on ? abgr(0xFFFFFFFF) : GuiAnim.mix(abgr(0xFF8A8FA8), abgr(TEXT), hover), option);
            sx += w;
         }
      } else {
         float w = 190.0F * s;
         ImGui.setCursorScreenPos(right - w, top);
         ImGui.setNextItemWidth(w);
         ImGui.pushStyleVar(ImGuiStyleVar.FrameRounding, 10.0F * s);
         ImGui.pushStyleVar(ImGuiStyleVar.FramePadding, 12.0F * s, (h - ImGui.getFontSize()) * 0.5F);
         ImGui.pushStyleColor(imgui.flag.ImGuiCol.FrameBg, abgr(0x4D000000));
         ImGui.pushStyleColor(imgui.flag.ImGuiCol.FrameBgHovered, abgr(0x66000000));
         ImGui.pushStyleColor(imgui.flag.ImGuiCol.Button, abgr(0x4D000000));
         if (ImGui.beginCombo("##v", mode.get())) {
            for (String option : options) {
               if (ImGui.selectable(option, option.equals(mode.get()))) {
                  mode.set(option);
               }
            }

            ImGui.endCombo();
         }

         ImGui.popStyleColor(3);
         ImGui.popStyleVar(2);
      }
   }

   private void slider(NumberSetting number, float right, float y, float rowH, float width, float s, int accent, int accent2) {
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont font = ImGuiManager.getInstance().smallFont();
      float px = 12.5F * s;
      float valueW = 44.0F * s;
      float trackW = Math.min(210.0F * s, width * 0.42F);
      float tx = right - valueW - 12.0F * s - trackW;
      float cy = y + rowH * 0.5F;
      ImGui.setCursorScreenPos(tx - 8.0F * s, cy - 11.0F * s);
      ImGui.invisibleButton("##slide", trackW + 16.0F * s, 22.0F * s);
      boolean hovered = ImGui.isItemHovered();
      float min = number.min();
      float max = number.max();
      if (ImGui.isItemActive()) {
         float t = Math.max(0.0F, Math.min(1.0F, (ImGui.getMousePosX() - tx) / trackW));
         float value = min + t * (max - min);
         float step = number.stepSize();
         if (step > 0.0F) {
            value = Math.round(value / step) * step;
         }

         number.set(Math.max(min, Math.min(max, value)));
      }

      float t = max > min ? Math.max(0.0F, Math.min(1.0F, (number.get() - min) / (max - min))) : 0.0F;
      float th = 5.0F * s;
      dl.addRectFilled(tx, cy - th * 0.5F, tx + trackW, cy + th * 0.5F, abgr(0x1AFFFFFF), th * 0.5F);
      float fill = trackW * t;
      if (fill > th) {
         gradPill(dl, tx, cy - th * 0.5F, fill, th, accent, accent2);
      } else if (fill > 0.0F) {
         dl.addCircleFilled(tx + th * 0.5F, cy, th * 0.5F, accent, 10);
      }

      float hover = GuiAnim.approach("##slide" + number.key() + "#h", hovered || ImGui.isItemActive() ? 1.0F : 0.0F, 16.0F);
      float kx = tx + fill;
      dl.addCircleFilled(kx, cy + 1.0F * s, (8.0F + 1.5F * hover) * s, abgr(0x40000000), 20);
      dl.addCircleFilled(kx, cy, (8.0F + 1.5F * hover) * s, abgr(0xFFFFFFFF), 20);
      String format = number.stepSize() >= 1.0F ? "%.0f" : "%.2f";
      String value = String.format(Locale.ROOT, format, number.get());
      float vw = font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, value);
      dl.addText(font, Math.round(px), right - vw, cy - px * 0.5F, abgr(0xFFFFFFFF), value);
   }

   private void colorControl(ColorSetting color, float right, float y, float rowH, float s) {
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont font = ImGuiManager.getInstance().smallFont();
      float px = 12.0F * s;
      float r = 10.0F * s;
      float cx = right - r;
      float cy = y + rowH * 0.5F;
      int argb = color.argb();
      ImGui.setCursorScreenPos(cx - r - 2.0F * s, cy - r - 2.0F * s);
      if (ImGui.invisibleButton("##swatch", r * 2.0F + 4.0F * s, r * 2.0F + 4.0F * s)) {
         ImGui.openPopup("##picker");
      }

      boolean hovered = ImGui.isItemHovered();
      dl.addCircleFilled(cx, cy, r, abgr(argb | 0xFF000000), 24);
      dl.addCircle(cx, cy, r + (hovered ? 2.0F * s : 0.0F), abgr(hovered ? 0x80FFFFFF : 0x30FFFFFF), 24, 1.2F * s);
      String hex = String.format(Locale.ROOT, "#%06X", argb & 0xFFFFFF);
      float hw = font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, hex);
      dl.addText(font, Math.round(px), cx - r - 10.0F * s - hw, cy - px * 0.5F, abgr(0xFF6B6790), hex);
      if (ImGui.beginPopup("##picker")) {
         this.color[0] = (argb >> 16 & 0xFF) / 255.0F;
         this.color[1] = (argb >> 8 & 0xFF) / 255.0F;
         this.color[2] = (argb & 0xFF) / 255.0F;
         this.color[3] = (argb >>> 24) / 255.0F;
         ImGui.setNextItemWidth(220.0F * s);
         if (ImGui.colorPicker4("##pick", this.color, imgui.flag.ImGuiColorEditFlags.AlphaBar | imgui.flag.ImGuiColorEditFlags.NoSidePreview)) {
            color.set(Math.round(this.color[3] * 255.0F) << 24 | Math.round(this.color[0] * 255.0F) << 16 | Math.round(this.color[1] * 255.0F) << 8 | Math.round(this.color[2] * 255.0F));
         }

         ImGui.endPopup();
      }
   }

   private float spotifyPreview(SpotifyHud hud, float x, float y, float w, float s, int accent, int accent2) {
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont small = ImGuiManager.getInstance().smallFont();
      ImFont bold = ImGuiManager.getInstance().categoryFont();
      float pad = 20.0F * s;
      float inner = w - pad * 2.0F;
      float h = 460.0F * s;
      dl.addRectFilled(x, y, x + w, y + h, abgr(0x38000000), 16.0F * s);
      dl.addRect(x, y, x + w, y + h, abgr(0x12FFFFFF), 16.0F * s, 0, 1.0F);
      dl.addText(small, Math.round(11.0F * s), x + pad, y + 22.0F * s, abgr(0xFF6B6790), "LIVE PREVIEW");
      dl.addCircleFilled(x + w - pad - 4.0F * s, y + 28.0F * s, 4.0F * s, GuiAnim.mix(accent2, abgr(0xFFFFFFFF), 0.2F), 12);
      float gx = x + pad;
      float gy = y + 46.0F * s;
      float gh = 200.0F * s;
      dl.pushClipRect(gx, gy, gx + inner, gy + gh, true);
      int skyTop = abgr(0xFF3B5A7A);
      int skyLow = abgr(0xFF6E92B8);
      dl.addRectFilledMultiColor(gx, gy, gx + inner, gy + gh * 0.62F, skyTop, skyTop, skyLow, skyLow);
      dl.addRectFilled(gx, gy + gh * 0.62F, gx + inner, gy + gh * 0.9F, abgr(0xFF3F6B2E));
      dl.addRectFilled(gx, gy + gh * 0.9F, gx + inner, gy + gh, abgr(0xFF5A3F26));
      boolean minimal = hud.minimalStyle();
      float cardW = Math.min(inner - 32.0F * s, hud.cardWidth() * 0.7F * s);
      float cardH = hud.showAlbumArt() ? 62.0F * s : 50.0F * s;
      float cx = gx + 16.0F * s;
      float cy = gy + 18.0F * s;
      float radius = Math.min(14.0F, hud.cornerRadius()) * s;
      int bg = minimal ? abgr(hud.minimalBackgroundColor() | 0xFF000000) : withAlphaAbgr(abgr(hud.backgroundColor() | 0xFF000000), hud.backgroundOpacity());
      if (hud.shadow()) {
         dl.addRectFilled(cx + 2.0F * s, cy + 4.0F * s, cx + cardW + 2.0F * s, cy + cardH + 4.0F * s, abgr(0x40000000), radius);
      }

      dl.addRectFilled(cx, cy, cx + cardW, cy + cardH, bg, radius);
      if (minimal) {
         dl.addRect(cx, cy, cx + cardW, cy + cardH, abgr(hud.minimalBorderColor()), radius, 0, 1.0F);
      }

      int accentInk = abgr((minimal ? hud.minimalAccentColor() : hud.accentColor()) | 0xFF000000);
      float textX = cx + 12.0F * s;
      if (hud.showAlbumArt()) {
         float art = cardH - 16.0F * s;
         dl.addRectFilledMultiColor(cx + 8.0F * s, cy + 8.0F * s, cx + 8.0F * s + art, cy + 8.0F * s + art, abgr(0xFFFF6AA8), accentInk, abgr(0xFF7C5CFF), abgr(0xFFFF6AA8));
         textX = cx + 16.0F * s + art;
      }

      dev.venti.modules.spotify.spotify.NowPlaying now = hud.nowPlaying();
      boolean real = now != null && now.title() != null && !now.title().isBlank();
      String song = real ? now.title() : "Midnight Drive";
      String artist = real && now.artist() != null ? now.artist() : "Neon Coast";
      float room = cx + cardW - textX - 10.0F * s;
      int titleInk = abgr((minimal ? hud.minimalTitleColor() : hud.titleColor()) | 0xFF000000);
      int artistInk = abgr((minimal ? hud.minimalTextColor() : hud.artistColor()) | 0xFF000000);
      dl.addText(bold, Math.round(13.0F * s), textX, cy + 10.0F * s, titleInk, ellipsizeWith(bold, song, room, 13.0F * s));
      if (hud.showArtist()) {
         dl.addText(small, Math.round(11.0F * s), textX, cy + 27.0F * s, artistInk, ellipsize(artist, room, 11.0F * s));
      }

      if (hud.showProgress()) {
         float py = cy + cardH - 13.0F * s;
         float progress = 0.42F;
         if (real && now.durationMs() > 0L) {
            long position = now.positionMs() + (long)((System.currentTimeMillis() - now.sampledAtMs()) * now.rate());
            progress = Math.max(0.0F, Math.min(1.0F, position / (float)now.durationMs()));
         }

         dl.addRectFilled(textX, py, textX + room, py + 4.0F * s, abgr(0x22FFFFFF), 2.0F * s);
         dl.addRectFilled(textX, py, textX + room * progress, py + 4.0F * s, accentInk, 2.0F * s);
      }

      if (hud.showLyrics()) {
         String first = "city lights";
         String rest = " are calling";
         float lw = bold.calcTextSizeAX(14.0F * s, Float.MAX_VALUE, 0.0F, first + rest);
         float lx = gx + (inner - lw) * 0.5F;
         float ly = gy + gh * 0.45F;
         dl.addText(bold, Math.round(14.0F * s), lx, ly, abgr(hud.highlightColor() | 0xFF000000), first);
         float fw = bold.calcTextSizeAX(14.0F * s, Float.MAX_VALUE, 0.0F, first);
         dl.addText(bold, Math.round(14.0F * s), lx + fw, ly, abgr(hud.lyricsColor() | 0xFF000000), rest);
      }

      dl.popClipRect();
      float ty = gy + gh + 18.0F * s;
      dl.addText(small, Math.round(12.0F * s), x + pad, ty, abgr(0xFF8A8FA8), "Drag the card on screen to move it.");
      dl.addText(small, Math.round(12.0F * s), x + pad, ty + 18.0F * s, abgr(0xFF8A8FA8), "Scroll on it to resize.");
      float py = ty + 54.0F * s;
      dl.addText(small, Math.round(11.0F * s), x + pad, py, abgr(0xFF6B6790), "QUICK PRESETS");
      String[] names = {"Default", "Minimal Pink", "Karaoke"};
      String active = minimal ? "Minimal Pink" : hud.screenLyrics() && hud.lyricHighlight() == SpotifyHud.LyricHighlight.KARAOKE ? "Karaoke" : "Default";
      float bw = (inner - 2.0F * 10.0F * s) / 3.0F;
      float bh = 46.0F * s;
      float by = py + 20.0F * s;
      for (int i = 0; i < names.length; i++) {
         float bx = x + pad + i * (bw + 10.0F * s);
         ImGui.setCursorScreenPos(bx, by);
         if (ImGui.invisibleButton("##preset_" + i, bw, bh)) {
            this.applyPreset(hud, names[i]);
         }

         boolean on = names[i].equals(active);
         float hover = GuiAnim.approach("##preset_" + i + "#h", ImGui.isItemHovered() ? 1.0F : 0.0F, 16.0F);
         dl.addRectFilled(bx, by, bx + bw, by + bh, GuiAnim.mix(abgr(0x0DFFFFFF), abgr(0x18FFFFFF), hover), 10.0F * s);
         if (on) {
            dl.addRect(bx, by, bx + bw, by + bh, GuiAnim.mix(accent, accent2, 0.5F), 10.0F * s, 0, 1.4F * s);
         } else {
            dl.addRect(bx, by, bx + bw, by + bh, abgr(0x1AFFFFFF), 10.0F * s, 0, 1.0F);
         }

         float nw = small.calcTextSizeAX(12.0F * s, Float.MAX_VALUE, 0.0F, names[i]);
         dl.addText(small, Math.round(12.0F * s), bx + (bw - nw) * 0.5F, by + (bh - 12.0F * s) * 0.5F, on ? abgr(0xFFFFFFFF) : abgr(0xFFC9CCDF), names[i]);
      }

      int count = hud.settings().all().size();
      dl.addText(small, Math.round(11.0F * s), x + pad, by + bh + 22.0F * s, abgr(0xFF5E5A7E), count + " options split into tabs · Advanced hides rare ones");
      return y + h + 14.0F * s;
   }

   private void applyPreset(SpotifyHud hud, String preset) {
      Map<String, Setting<?>> byKey = new HashMap<>();
      for (Setting<?> setting : hud.settings().all()) {
         byKey.put(setting.key(), setting);
      }

      switch (preset) {
         case "Default" -> {
            for (Setting<?> setting : hud.settings().all()) {
               if (setting.group() != null && setting.group().startsWith("Card/")) {
                  setting.reset();
               }
            }
         }
         case "Minimal Pink" -> {
            for (Setting<?> setting : hud.settings().all()) {
               if (setting.key().startsWith("minimal-")) {
                  setting.reset();
               }
            }

            set(byKey, "card-style", "Minimal");
            set(byKey, "minimal-tint", false);
         }
         case "Karaoke" -> {
            set(byKey, "show-lyrics", true);
            set(byKey, "lyric-highlight", "Karaoke");
            set(byKey, "lyric-lines", "2");
            set(byKey, "word-highlight", true);
            set(byKey, "screen-lyrics", true);
         }
         default -> {
         }
      }

      hud.settings().save();
   }

   private static void set(Map<String, Setting<?>> byKey, String key, Object value) {
      Setting<?> setting = byKey.get(key);
      if (setting instanceof BooleanSetting toggle && value instanceof Boolean on) {
         toggle.set(on);
      } else if (setting instanceof ModeSetting mode && value instanceof String option && Arrays.asList(mode.modes()).contains(option)) {
         mode.set(option);
      }
   }

   private void banner(Module module, Theme theme, float width, float s, int accent, int accent2) {
      float x = ImGui.getCursorScreenPosX();
      float y = ImGui.getCursorScreenPosY();
      float h = 108.0F * s;
      float rounding = 18.0F * s;
      ImDrawList dl = ImGui.getWindowDrawList();
      ThemeImages.Texture texture = theme.v2HeaderImage.get() ? ThemeImages.get().texture(theme.headerImage.get()) : null;
      if (texture != null) {
         float[] uv = ClickGui.cover(texture, width, h, theme.headerX.get(), theme.headerY.get());
         dl.addImageRounded(texture.id(), x, y, x + width, y + h, uv[0], uv[1], uv[2], uv[3], 0xFFFFFFFF, rounding);
         dl.addRectFilled(x, y, x + width, y + h, abgr(0x66000000), rounding);
      } else {
         int left = GuiAnim.mix(abgr(0xFF120E22), accent, 0.62F);
         int mid = GuiAnim.mix(abgr(0xFF120E22), GuiAnim.mix(accent, accent2, 0.5F), 0.40F);
         int end = abgr(0xFF161029);
         dl.addRectFilled(x, y, x + rounding, y + h, left, rounding, ImDrawFlags.RoundCornersLeft);
         dl.addRectFilled(x + width - rounding, y, x + width, y + h, end, rounding, ImDrawFlags.RoundCornersRight);
         float midX = x + rounding + (width - rounding * 2.0F) * 0.6F;
         dl.addRectFilledMultiColor(x + rounding, y, midX, y + h, left, mid, mid, left);
         dl.addRectFilledMultiColor(midX, y, x + width - rounding, y + h, mid, end, end, mid);
         dl.pushClipRect(x, y, x + width, y + h, true);
         for (int i = 0; i < 6; i++) {
            float k = 1.0F - i / 6.0F;
            dl.addCircleFilled(x + width - 110.0F * s, y + h * 0.2F, (30.0F + 16.0F * i) * s, withAlphaAbgr(accent2, 0.03F * k + 0.008F), 40);
         }

         dl.popClipRect();
      }

      dl.addRect(x, y, x + width, y + h, abgr(0x14FFFFFF), rounding, 0, 1.0F);
      boolean toggleable = !(module instanceof Theme);
      float tile = 60.0F * s;
      float tileX = x + 22.0F * s;
      float tileY = y + (h - tile) * 0.5F;
      dl.addRectFilled(tileX, tileY, tileX + tile, tileY + tile, abgr(0x40000000), 15.0F * s);
      PanelsGui.Icon icon = toggleable ? PanelsGui.iconFor(module.category()) : PanelsGui.Icon.MENU;
      PanelsGui.drawIcon(dl, icon, tileX + tile * 0.5F, tileY + tile * 0.5F, 11.0F * s, GuiAnim.mix(accent2, abgr(0xFFFFFFFF), 0.45F));
      float right = x + width - 26.0F * s;
      float controlsLeft = right;
      ImFont small = ImGuiManager.getInstance().smallFont();
      if (toggleable) {
         float tw = 56.0F * s;
         float th = 30.0F * s;
         float ty = y + (h - th) * 0.5F - 8.0F * s;
         ImGui.setCursorScreenPos(right - tw, ty);
         if (gradToggle("##v2_page_on", module.isEnabled(), tw, th, s, accent, accent2)) {
            module.toggle();
         }

         String caption = module.isEnabled() ? "ENABLED" : "DISABLED";
         float capW = small.calcTextSizeAX(10.5F * s, Float.MAX_VALUE, 0.0F, caption);
         dl.addText(small, Math.round(10.5F * s), right - tw * 0.5F - capW * 0.5F, ty + th + 7.0F * s, abgr(0xFFE3D6FF), caption);
         boolean listening = this.owner.binding == module;
         String bind = listening ? "Press a key..." : "Bind: " + ClickGui.keyName(module.settings().bind);
         float bw = small.calcTextSizeAX(12.5F * s, Float.MAX_VALUE, 0.0F, bind) + 28.0F * s;
         float bh = 28.0F * s;
         float bx = right - tw - 20.0F * s - bw;
         float by = ty + (th - bh) * 0.5F;
         ImGui.setCursorScreenPos(bx, by);
         if (ImGui.invisibleButton("##v2_bind", bw, bh)) {
            this.owner.binding = module;
         }

         if (ImGui.isItemHovered() && !listening) {
            ImGui.setTooltip("Click, then press a key. Escape or Backspace clears it.");
         }

         float bhov = GuiAnim.approach("##v2_bind#h", ImGui.isItemHovered() ? 1.0F : 0.0F, 16.0F);
         dl.addRectFilled(bx, by, bx + bw, by + bh, GuiAnim.mix(abgr(0x40000000), abgr(0x60000000), bhov), 9.0F * s);
         dl.addRect(bx, by, bx + bw, by + bh, listening ? accent2 : abgr(0x1FFFFFFF), 9.0F * s, 0, 1.0F);
         dl.addText(small, Math.round(12.5F * s), bx + 14.0F * s, by + (bh - 12.5F * s) * 0.5F, abgr(0xFFE3DDF5), bind);
         controlsLeft = bx;
      }

      float nameX = tileX + tile + 18.0F * s;
      float room = Math.max(60.0F * s, controlsLeft - nameX - 16.0F * s);
      ImFont title = ImGuiManager.getInstance().titleFont();
      dl.addText(title, Math.round(25.0F * s), nameX, y + h * 0.5F - 26.0F * s, abgr(0xFFFFFFFF), ellipsizeWith(title, module.name(), room, 25.0F * s));
      dl.addText(small, Math.round(13.0F * s), nameX, y + h * 0.5F + 7.0F * s, abgr(0xFFC9BDE6), ellipsize(module.description(), room, 13.0F * s));
      ImGui.setCursorScreenPos(x, y + h + 18.0F * s);
      ImGui.dummy(0.0F, 0.0F);
   }

   static void gradPill(ImDrawList dl, float x, float y, float w, float h, int from, int to) {
      float r = h * 0.5F;
      if (w <= h) {
         dl.addCircleFilled(x + w * 0.5F, y + r, r, GuiAnim.mix(from, to, 0.5F), 24);
         return;
      }

      dl.addCircleFilled(x + r, y + r, r, from, 24);
      dl.addCircleFilled(x + w - r, y + r, r, to, 24);
      dl.addRectFilledMultiColor(x + r, y, x + w - r, y + h, from, to, to, from);
   }

   static boolean gradToggle(String id, boolean on, float w, float h, float s, int accent, int accent2) {
      float x = ImGui.getCursorScreenPosX();
      float y = ImGui.getCursorScreenPosY();
      boolean clicked = ImGui.invisibleButton(id, w, h);
      boolean hovered = ImGui.isItemHovered();
      ImDrawList dl = ImGui.getWindowDrawList();
      float t = GuiAnim.ease(GuiAnim.approach(id + "#pos", on ? 1.0F : 0.0F, 14.0F));
      float hover = GuiAnim.approach(id + "#hov", hovered ? 1.0F : 0.0F, 16.0F);
      dl.addRectFilled(x, y, x + w, y + h, GuiAnim.mix(abgr(0x1CFFFFFF), abgr(0x28FFFFFF), hover), h * 0.5F);
      if (t > 0.01F) {
         gradPill(dl, x, y, w, h, withAlphaAbgr(accent, t), withAlphaAbgr(accent2, t));
      }

      float knob = h * 0.5F - 3.0F * s;
      float kx = x + h * 0.5F + (w - h) * t;
      dl.addCircleFilled(kx, y + h * 0.5F, knob, GuiAnim.mix(abgr(0xFF9C97B8), abgr(0xFFFFFFFF), t), 20);
      return clicked;
   }
}
