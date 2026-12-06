package dev.venti.gui;

import dev.venti.config.Setting;
import dev.venti.gui.image.ThemeImages;
import dev.venti.imgui.ImGuiManager;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import imgui.flag.ImGuiCol;
import imgui.flag.ImGuiCond;
import imgui.flag.ImGuiStyleVar;
import imgui.flag.ImGuiWindowFlags;
import imgui.type.ImString;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;

import static dev.venti.gui.ClickGui.TEXT;
import static dev.venti.gui.ClickGui.TEXT_DIM;
import static dev.venti.gui.ClickGui.abgr;
import static dev.venti.gui.ClickGui.ellipsize;
import static dev.venti.gui.ClickGui.withAlpha;
import static dev.venti.gui.ClickGui.withAlphaAbgr;

final class NewPanelsGui {
   private static final float PANEL_W = 236.0F;
   private static final int[] SWATCHES = {0xFF7A4DFF, 0xFFB45CFF, 0xFFFF5FA2, 0xFF4F7CFF, 0xFF33C8B4};
   private static final int[] SWATCH_ENDS = {0xFFD06BFF, 0xFFFF7BD5, 0xFFFFA36B, 0xFF9C6BFF, 0xFF7B9CFF};
   private final ClickGui owner;
   private final PanelsGui old;
   private final Set<String> expanded = new HashSet<>();
   private final Set<String> folded = new HashSet<>();
   private final Map<String, String> tabs = new HashMap<>();
   private final Map<Integer, Float> heights = new HashMap<>();
   private final ImString search = new ImString(64);
   private float placedScale = -1.0F;
   private int placeCond = ImGuiCond.FirstUseEver;

   NewPanelsGui(ClickGui owner, PanelsGui old) {
      this.owner = owner;
      this.old = old;
   }

   void render(Theme theme, float s, int accent) {
      int accent2 = abgr(theme.accent2.argb());
      this.placeCond = Math.abs(s - this.placedScale) > 0.01F ? ImGuiCond.Always : ImGuiCond.FirstUseEver;
      this.placedScale = s;
      float gap = 16.0F * s;
      float x = 24.0F * s;
      float y = 24.0F * s;
      float step = PANEL_W * s + gap;
      int column = 0;
      for (ModuleCategory category : ModuleCategory.values()) {
         this.categoryPanel(category, x + column * step, y, theme, s, accent, accent2);
         column++;
      }

      this.configsPanel(x + column * step, y, s, accent, accent2);
      this.menuPanel(x + column * step, y + 210.0F * s, theme, s, accent, accent2);
      this.dock(theme, s, accent, accent2);
   }

   private boolean begin(String id, float x, float y, float s, Theme theme) {
      ImGui.setNextWindowPos(x, y, this.placeCond);
      float maxH = ImGui.getIO().getDisplaySizeY() * 0.86F;
      ImGui.setNextWindowSizeConstraints(PANEL_W * s, 0.0F, PANEL_W * s, maxH);
      ImGui.pushStyleVar(ImGuiStyleVar.WindowRounding, 16.0F * s);
      ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, 0.0F, 0.0F);
      ImGui.pushStyleVar(ImGuiStyleVar.ItemSpacing, 6.0F * s, 0.0F);
      ImGui.pushStyleVar(ImGuiStyleVar.FramePadding, 6.0F * s, 3.0F * s);
      ImGui.pushStyleVar(ImGuiStyleVar.WindowBorderSize, 1.0F);
      ImGui.pushStyleColor(ImGuiCol.WindowBg, abgr(withAlpha(theme.guiPanelArgb(), Math.min(1.0F, theme.panelOpacity.get()))));
      ImGui.pushStyleColor(ImGuiCol.Border, abgr(0x14FFFFFF));
      boolean open = ImGui.begin(id + "##venti_v2_panel_" + id, ImGuiWindowFlags.NoTitleBar | ImGuiWindowFlags.NoCollapse | ImGuiWindowFlags.AlwaysAutoResize);
      ImGui.popStyleColor(2);
      return open;
   }

   private void end() {
      ImGui.end();
      ImGui.popStyleVar(5);
   }

   private void header(String id, String title, PanelsGui.Icon icon, String count, float s, int accent, int accent2) {
      float x = ImGui.getCursorScreenPosX();
      float y = ImGui.getCursorScreenPosY();
      float w = ImGui.getWindowWidth();
      float h = 48.0F * s;
      ImDrawList dl = ImGui.getWindowDrawList();
      int top = GuiAnim.mix(abgr(0xFF15112A), accent, 0.42F);
      int end = GuiAnim.mix(abgr(0xFF15112A), accent, 0.20F);
      dl.addRectFilled(x, y, x + w, y + h, top, 16.0F * s, imgui.flag.ImDrawFlags.RoundCornersTop);
      dl.addRectFilledMultiColor(x + 16.0F * s, y, x + w, y + h, withAlphaAbgr(top, 0.0F), end, end, withAlphaAbgr(top, 0.0F));
      dl.addRectFilledMultiColor(x, y + h - 1.5F * s, x + w, y + h, accent, accent2, accent2, accent);
      float tile = 28.0F * s;
      dl.addRectFilled(x + 12.0F * s, y + (h - tile) * 0.5F, x + 12.0F * s + tile, y + (h + tile) * 0.5F, abgr(0x38000000), 8.0F * s);
      PanelsGui.drawIcon(dl, icon, x + 12.0F * s + tile * 0.5F, y + h * 0.5F, 6.5F * s, GuiAnim.mix(accent2, abgr(0xFFFFFFFF), 0.55F));
      dl.addText(ImGuiManager.getInstance().categoryFont(), Math.round(15.0F * s), x + 50.0F * s, y + (h - 15.0F * s) * 0.5F - 1.0F * s, abgr(0xFFFFFFFF), title);
      ImFont small = ImGuiManager.getInstance().smallFont();
      boolean isFolded = this.folded.contains(id);
      float chevX = x + w - 20.0F * s;
      float cy = y + h * 0.5F;
      if (count != null) {
         float cw = small.calcTextSizeAX(11.0F * s, Float.MAX_VALUE, 0.0F, count);
         dl.addText(small, Math.round(11.0F * s), chevX - 16.0F * s - cw, cy - 6.0F * s, abgr(0xFFC8B8F4), count);
      }

      ImGui.setCursorScreenPos(chevX - 12.0F * s, y + 8.0F * s);
      if (ImGui.invisibleButton("##fold_" + id, 24.0F * s, h - 16.0F * s)) {
         if (!this.folded.remove(id)) {
            this.folded.add(id);
         }
      }

      float t = GuiAnim.ease(GuiAnim.approach("##fold_" + id + "#t", isFolded ? 1.0F : 0.0F, 12.0F));
      float a = 4.0F * s;
      float tip = a * 0.6F * (1.0F - 2.0F * t);
      int ink = GuiAnim.mix(abgr(0xFFC8B8F4), abgr(0xFFFFFFFF), GuiAnim.approach("##fold_" + id + "#h", ImGui.isItemHovered() ? 1.0F : 0.0F, 16.0F));
      dl.addLine(chevX - a, cy - tip, chevX, cy + tip, ink, 1.7F * s);
      dl.addLine(chevX, cy + tip, chevX + a, cy - tip, ink, 1.7F * s);
      ImGui.setCursorScreenPos(x, y);
      ImGui.dummy(w, h);
      ImGui.dummy(0.0F, isFolded ? 0.0F : 6.0F * s);
   }

   private boolean matches(Module module) {
      String query = this.search.get().strip().toLowerCase(Locale.ROOT);
      return query.isEmpty() || module.name().toLowerCase(Locale.ROOT).contains(query) || module.description().toLowerCase(Locale.ROOT).contains(query);
   }

   private void categoryPanel(ModuleCategory category, float x, float y, Theme theme, float s, int accent, int accent2) {
      if (this.begin(category.label, x, y, s, theme)) {
         List<Module> modules = new ArrayList<>();
         int on = 0;
         for (Module module : theme.ordered()) {
            if (module.category() == category && !(module instanceof Theme)) {
               modules.add(module);
               on += module.isEnabled() ? 1 : 0;
            }
         }

         this.header(category.label, category.label, PanelsGui.iconFor(category), on + "/" + modules.size(), s, accent, accent2);
         if (!this.folded.contains(category.label)) {
            int shown = 0;
            for (Module module : modules) {
               if (this.matches(module)) {
                  this.moduleRow(module, theme, s, accent, accent2);
                  shown++;
               }
            }

            if (shown == 0) {
               ImGui.setCursorPosX(16.0F * s);
               ImGui.textDisabled("No matches");
               ImGui.dummy(0.0F, 4.0F * s);
            }

            ImGui.dummy(0.0F, 6.0F * s);
         }
      }

      this.end();
   }

   private void moduleRow(Module module, Theme theme, float s, int accent, int accent2) {
      float w = ImGui.getWindowWidth();
      float x = ImGui.getCursorScreenPosX() + 6.0F * s;
      float y = ImGui.getCursorScreenPosY();
      float rw = w - 12.0F * s;
      float h = 30.0F * s;
      boolean isOpen = this.expanded.contains(module.id());
      ImDrawList dl = ImGui.getWindowDrawList();
      ImGui.pushID(module.id());
      ImGui.setCursorScreenPos(x, y);
      ImGui.invisibleButton("##row", rw - 30.0F * s, h);
      boolean hovered = ImGui.isItemHovered();
      if (ImGui.isItemClicked(0)) {
         module.toggle();
      }

      if (ImGui.isItemClicked(1)) {
         this.toggleOpen(module);
      }

      if (hovered && theme.descriptions.is("Mouse")) {
         ImGui.setTooltip(module.description());
      }

      ImGui.sameLine(0.0F, 0.0F);
      if (ImGui.invisibleButton("##arrow", 30.0F * s, h)) {
         this.toggleOpen(module);
      }

      boolean arrowHover = ImGui.isItemHovered();
      float hover = GuiAnim.approach("##rowhover", hovered || arrowHover ? 1.0F : 0.0F, 16.0F);
      float lit = GuiAnim.ease(GuiAnim.approach("##rowon", module.isEnabled() ? 1.0F : 0.0F, 12.0F));
      float inner = h - 2.0F * s;
      if (hover > 0.01F) {
         dl.addRectFilled(x, y, x + rw, y + inner, withAlphaAbgr(abgr(0xFFFFFFFF), 0.05F * hover), 8.0F * s);
      }

      if (lit > 0.01F) {
         dl.addRectFilled(x, y, x + rw, y + inner, withAlphaAbgr(GuiAnim.mix(accent, accent2, 0.3F), 0.16F * lit), 8.0F * s);
         float bh = (inner - 14.0F * s) * lit;
         float by = y + (inner - bh) * 0.5F;
         dl.addRectFilledMultiColor(x, by, x + 3.0F * s, by + bh, accent, accent, accent2, accent2);
      }

      ImFont font = lit > 0.5F ? ImGuiManager.getInstance().categoryFont() : ImGuiManager.getInstance().smallFont();
      int ink = GuiAnim.mix(GuiAnim.mix(abgr(0xFFA39CBD), abgr(TEXT), hover), abgr(0xFFFFFFFF), lit);
      dl.addText(font, Math.round(13.5F * s), x + 12.0F * s, y + (inner - 13.5F * s) * 0.5F, ink, ellipsize(module.name(), rw - 50.0F * s, 13.5F * s));
      float openT = GuiAnim.ease(GuiAnim.approach("##open", isOpen ? 1.0F : 0.0F, 11.0F));
      float cx = x + rw - 15.0F * s;
      float cy = y + inner * 0.5F;
      float a = 3.5F * s;
      int arrowInk = GuiAnim.mix(GuiAnim.mix(abgr(0xFF5F587A), abgr(TEXT), GuiAnim.approach("##arrowhover", arrowHover ? 1.0F : 0.0F, 16.0F)), accent2, openT * 0.6F);
      float ang = (float)(Math.PI * 0.5 * openT);
      float dx = (float)Math.cos(ang);
      float dy = (float)Math.sin(ang);
      dl.addLine(cx - a * dx * 0.6F - a * dy, cy + a * dy * 0.6F - a * dx, cx + a * dx * 0.6F, cy - a * dy * 0.6F, arrowInk, 1.6F * s);
      dl.addLine(cx + a * dx * 0.6F, cy - a * dy * 0.6F, cx - a * dx * 0.6F + a * dy, cy + a * dy * 0.6F + a * dx, arrowInk, 1.6F * s);
      ImGui.setCursorScreenPos(x - 6.0F * s, y + h);
      ImGui.dummy(0.0F, 0.0F);
      if (openT > 0.001F) {
         int key = ImGui.getID("##settings");
         float full = this.heights.getOrDefault(key, 0.0F);
         float shown = full <= 0.0F ? 1.0F : full * openT;
         ImGui.pushStyleVar(ImGuiStyleVar.Alpha, Math.max(0.02F, openT));
         ImGui.beginChild("##settings", w, Math.max(1.0F, shown), false, ImGuiWindowFlags.NoScrollbar | ImGuiWindowFlags.NoScrollWithMouse);
         this.settingsBlock(module, s, accent, accent2);
         this.heights.put(key, ImGui.getCursorPosY());
         ImGui.endChild();
         ImGui.popStyleVar();
      }

      ImGui.popID();
   }

   private void toggleOpen(Module module) {
      if (!this.expanded.remove(module.id())) {
         this.expanded.add(module.id());
      }
   }

   private void settingsBlock(Module module, float s, int accent, int accent2) {
      float boxX = ImGui.getCursorScreenPosX() + 10.0F * s;
      float boxY = ImGui.getCursorScreenPosY() + 2.0F * s;
      float boxW = ImGui.getWindowWidth() - 20.0F * s;
      ImDrawList dl = ImGui.getWindowDrawList();
      dl.channelsSplit(2);
      dl.channelsSetCurrent(1);
      float pad = 20.0F * s;
      float width = ImGui.getWindowWidth() - pad * 2.0F;
      ImGui.dummy(0.0F, 10.0F * s);
      CustomPage custom = module instanceof CustomPage page ? page : null;
      boolean settingsShown = custom == null || custom.showSettings();
      if (custom != null && custom.pageFirst()) {
         ImGui.setCursorPosX(pad);
         custom.renderPage(width, s, accent);
         ImGui.dummy(0.0F, 6.0F * s);
      }

      if (settingsShown) {
         Map<String, List<Setting<?>>> groups = new LinkedHashMap<>();
         for (Setting<?> setting : module.settings().all()) {
            if (setting.visible()) {
               groups.computeIfAbsent(NewGui.tabOf(module, setting), k -> new ArrayList<>()).add(setting);
            }
         }

         List<Setting<?>> shown;
         if (groups.size() >= 3) {
            List<Setting<?>> general = groups.remove("General");
            if (general != null) {
               groups.put("General", general);
            }

            String current = this.tabs.get(module.id());
            if (current == null || !groups.containsKey(current)) {
               current = groups.keySet().iterator().next();
            }

            current = this.miniTabs(module, groups.keySet(), current, pad, width, s, accent, accent2);
            shown = groups.get(current);
         } else {
            shown = new ArrayList<>();
            for (List<Setting<?>> list : groups.values()) {
               shown.addAll(list);
            }
         }

         for (Setting<?> setting : shown) {
            ImGui.setCursorPosX(pad);
            this.old.setting(module, setting, width, s, accent);
         }
      }

      if (custom != null && !custom.pageFirst()) {
         ImGui.setCursorPosX(pad);
         custom.renderPage(width, s, accent);
      }

      ImGui.dummy(0.0F, 4.0F * s);
      ImGui.setCursorPosX(pad);
      String label = this.owner.isBinding(module) ? "Press a key..." : ClickGui.keyName(module.settings().bind);
      ImGui.textColored(abgr(TEXT_DIM), "Bind");
      ImGui.sameLine(pad + width * 0.45F);
      ImGui.pushStyleColor(ImGuiCol.Button, abgr(0x14FFFFFF));
      if (ImGui.button(label + "##bind", width * 0.55F, 0.0F)) {
         this.owner.startBind(module);
      }

      ImGui.dummy(0.0F, 4.0F * s);
      ImGui.setCursorPosX(pad);
      if (ImGui.button("Reset##reset", width, 0.0F)) {
         module.settings().resetAll();
         module.settings().save();
      }

      ImGui.popStyleColor();
      ImGui.dummy(0.0F, 12.0F * s);
      float boxBottom = ImGui.getCursorScreenPosY() - 4.0F * s;
      dl.channelsSetCurrent(0);
      dl.addRectFilled(boxX, boxY, boxX + boxW, boxBottom, abgr(0x38000000), 10.0F * s);
      dl.addRect(boxX, boxY, boxX + boxW, boxBottom, withAlphaAbgr(GuiAnim.mix(accent, accent2, 0.4F), 0.28F), 10.0F * s, 0, 1.0F);
      dl.channelsMerge();
      ImGui.dummy(0.0F, 2.0F * s);
   }

   private String miniTabs(Module module, Set<String> names, String current, float pad, float width, float s, int accent, int accent2) {
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont small = ImGuiManager.getInstance().smallFont();
      float left = ImGui.getWindowPosX() + pad;
      float tx = left;
      float ty = ImGui.getCursorScreenPosY();
      float th = 20.0F * s;
      String picked = current;
      for (String name : names) {
         float tw = small.calcTextSizeAX(11.0F * s, Float.MAX_VALUE, 0.0F, name) + 18.0F * s;
         if (tx + tw > left + width && tx > left) {
            tx = left;
            ty += th + 5.0F * s;
         }

         ImGui.setCursorScreenPos(tx, ty);
         if (ImGui.invisibleButton("##mt_" + name, tw, th)) {
            this.tabs.put(module.id(), name);
            picked = name;
         }

         boolean on = name.equals(picked);
         float hover = GuiAnim.approach("##mt_" + module.id() + name + "#h", ImGui.isItemHovered() ? 1.0F : 0.0F, 16.0F);
         if (on) {
            NewGui.gradPill(dl, tx, ty, tw, th, accent, accent2);
         } else {
            dl.addRectFilled(tx, ty, tx + tw, ty + th, GuiAnim.mix(abgr(0x0FFFFFFF), abgr(0x1AFFFFFF), hover), th * 0.5F);
         }

         dl.addText(small, Math.round(11.0F * s), tx + 9.0F * s, ty + (th - 11.0F * s) * 0.5F, on ? abgr(0xFFFFFFFF) : abgr(0xFFA39CBD), name);
         tx += tw + 5.0F * s;
      }

      ImGui.setCursorScreenPos(left - pad, ty + th + 10.0F * s);
      ImGui.dummy(0.0F, 0.0F);
      return picked;
   }

   private void configsPanel(float x, float y, float s, int accent, int accent2) {
      Theme theme = Theme.get();
      if (this.begin("Configs", x, y, s, theme)) {
         this.header("Configs", "Configs", PanelsGui.Icon.FOLDER, null, s, accent, accent2);
         if (!this.folded.contains("Configs")) {
            float pad = 14.0F * s;
            float width = ImGui.getWindowWidth() - pad * 2.0F;
            if (this.wideButton("Browse Configs", pad, width, s, accent, accent2, false)) {
               PanelsGui.open(FabricLoader.getInstance().getConfigDir().resolve("venti"));
            }

            if (this.wideButton("Browse Pictures", pad, width, s, accent, accent2, false)) {
               PanelsGui.open(ThemeImages.dir());
            }

            if (this.wideButton("Save All", pad, width, s, accent, accent2, true)) {
               this.owner.saveAll();
            }

            ImGui.dummy(0.0F, 6.0F * s);
         }
      }

      this.end();
   }

   private boolean wideButton(String label, float pad, float width, float s, int accent, int accent2, boolean primary) {
      float x = ImGui.getWindowPosX() + pad;
      float y = ImGui.getCursorScreenPosY();
      float h = 28.0F * s;
      ImGui.setCursorScreenPos(x, y);
      boolean clicked = ImGui.invisibleButton("##wb_" + label, width, h);
      float hover = GuiAnim.approach("##wb_" + label + "#h", ImGui.isItemHovered() ? 1.0F : 0.0F, 16.0F);
      ImDrawList dl = ImGui.getWindowDrawList();
      if (primary) {
         dl.addRectFilled(x, y, x + width, y + h, withAlphaAbgr(GuiAnim.mix(accent, accent2, 0.3F), 0.22F + 0.12F * hover), 8.0F * s);
         dl.addRect(x, y, x + width, y + h, withAlphaAbgr(accent2, 0.5F), 8.0F * s, 0, 1.0F);
      } else {
         dl.addRectFilled(x, y, x + width, y + h, GuiAnim.mix(abgr(0x0DFFFFFF), abgr(0x18FFFFFF), hover), 8.0F * s);
      }

      ImFont small = ImGuiManager.getInstance().smallFont();
      float tw = small.calcTextSizeAX(12.5F * s, Float.MAX_VALUE, 0.0F, label);
      dl.addText(small, Math.round(12.5F * s), x + (width - tw) * 0.5F, y + (h - 12.5F * s) * 0.5F, primary ? abgr(0xFFFFFFFF) : abgr(0xFFD8D0F0), label);
      ImGui.setCursorScreenPos(x - pad, y + h + 6.0F * s);
      ImGui.dummy(0.0F, 0.0F);
      return clicked;
   }

   private void menuPanel(float x, float y, Theme theme, float s, int accent, int accent2) {
      if (this.begin("Menu", x, y, s, theme)) {
         this.header("Menu", "Menu", PanelsGui.Icon.MENU, null, s, accent, accent2);
         if (!this.folded.contains("Menu")) {
            float pad = 14.0F * s;
            float width = ImGui.getWindowWidth() - pad * 2.0F;
            ImDrawList dl = ImGui.getWindowDrawList();
            ImFont small = ImGuiManager.getInstance().smallFont();
            ImGui.setCursorPosX(pad);
            float lx = ImGui.getCursorScreenPosX();
            float ly = ImGui.getCursorScreenPosY();
            dl.addText(small, Math.round(12.0F * s), lx, ly, abgr(0xFFCFC6EA), "Menu Key");
            String key = PanelsGui.menuKeyName();
            float kw = small.calcTextSizeAX(12.0F * s, Float.MAX_VALUE, 0.0F, key);
            dl.addText(small, Math.round(12.0F * s), lx + width - kw, ly, abgr(0xFFFFFFFF), key);
            ImGui.dummy(0.0F, 24.0F * s);
            ImGui.setCursorPosX(pad);
            ly = ImGui.getCursorScreenPosY();
            dl.addText(small, Math.round(12.0F * s), lx, ly, abgr(0xFFCFC6EA), "Menu Color");
            ImGui.dummy(0.0F, 20.0F * s);
            float sy = ImGui.getCursorScreenPosY();
            float r = 9.0F * s;
            for (int i = 0; i < SWATCHES.length; i++) {
               float cx = lx + r + i * (r * 2.0F + 9.0F * s);
               ImGui.setCursorScreenPos(cx - r, sy);
               if (ImGui.invisibleButton("##sw" + i, r * 2.0F, r * 2.0F)) {
                  theme.v2Accent.set(SWATCHES[i]);
                  theme.accent2.set(SWATCH_ENDS[i]);
                  theme.settings().save();
               }

               boolean picked = (theme.v2Accent.argb() | 0xFF000000) == SWATCHES[i];
               int c1 = abgr(SWATCHES[i]);
               int c2 = abgr(SWATCH_ENDS[i]);
               dl.addCircleFilled(cx, sy + r, r, GuiAnim.mix(c1, c2, 0.35F), 24);
               if (picked) {
                  dl.addCircle(cx, sy + r, r + 2.5F * s, abgr(0xFFFFFFFF), 24, 1.6F * s);
               }
            }

            ImGui.setCursorScreenPos(lx - pad, sy + r * 2.0F + 12.0F * s);
            ImGui.dummy(0.0F, 0.0F);
            ImGui.setCursorPosX(pad);
            this.old.setting(theme, theme.panelOpacity, width, s, accent);
            ImGui.setCursorPosX(pad);
            this.old.setting(theme, theme.descriptions, width, s, accent);
            ImGui.setCursorPosX(pad);
            this.old.setting(theme, theme.oldGui, width, s, accent);
            ImGui.dummy(0.0F, 4.0F * s);
            if (this.wideButton("All Theme Settings", pad, width, s, accent, accent2, false)) {
               theme.guiStyle.set("Venti");
               this.owner.open = theme;
               this.owner.configs = false;
            }

            ImGui.dummy(0.0F, 4.0F * s);
         }
      }

      this.end();
   }

   private void dock(Theme theme, float s, int accent, int accent2) {
      float w = 540.0F * s;
      float h = 52.0F * s;
      float dx = (ImGui.getIO().getDisplaySizeX() - w) * 0.5F;
      float dy = ImGui.getIO().getDisplaySizeY() - h - 24.0F * s;
      ImGui.setNextWindowPos(dx, dy, ImGuiCond.Always);
      ImGui.setNextWindowSize(w, h, ImGuiCond.Always);
      ImGui.pushStyleVar(ImGuiStyleVar.WindowRounding, h * 0.5F);
      ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, 0.0F, 0.0F);
      ImGui.pushStyleVar(ImGuiStyleVar.WindowBorderSize, 1.0F);
      ImGui.pushStyleColor(ImGuiCol.WindowBg, abgr(0xEE16112A));
      ImGui.pushStyleColor(ImGuiCol.Border, abgr(0x16FFFFFF));
      if (ImGui.begin("##venti_v2_dock", ImGuiWindowFlags.NoTitleBar | ImGuiWindowFlags.NoResize | ImGuiWindowFlags.NoMove | ImGuiWindowFlags.NoScrollbar
         | ImGuiWindowFlags.NoCollapse | ImGuiWindowFlags.NoSavedSettings)) {
         ImDrawList dl = ImGui.getWindowDrawList();
         float x = ImGui.getWindowPosX();
         float y = ImGui.getWindowPosY();
         float logo = 32.0F * s;
         NewGui.drawLogo(dl, x + 12.0F * s, y + (h - logo) * 0.5F, logo, s, accent, accent2);
         float sx = x + 56.0F * s;
         float sw = 262.0F * s;
         float sh = 32.0F * s;
         ImGui.setCursorScreenPos(sx, y + (h - sh) * 0.5F);
         ImGui.setNextItemWidth(sw);
         ImGui.pushStyleVar(ImGuiStyleVar.FramePadding, 30.0F * s, (sh - ImGui.getFontSize()) * 0.5F);
         ImGui.pushStyleVar(ImGuiStyleVar.FrameRounding, sh * 0.5F);
         ImGui.pushStyleColor(ImGuiCol.FrameBg, abgr(0x12FFFFFF));
         ImGui.pushStyleColor(ImGuiCol.FrameBgHovered, abgr(0x1AFFFFFF));
         ImGui.pushStyleColor(ImGuiCol.FrameBgActive, abgr(0x1AFFFFFF));
         ImGui.inputTextWithHint("##v2_dock_search", "Search modules", this.search);
         ImGui.popStyleColor(3);
         ImGui.popStyleVar(2);
         ClickGui.drawMagnifier(dl, sx + 15.0F * s, y + h * 0.5F, 4.5F * s, abgr(0xFF8D86A8), s);
         float vx = sx + sw + 14.0F * s;
         float vw = 156.0F * s;
         float vh = 32.0F * s;
         float vy = y + (h - vh) * 0.5F;
         dl.addRectFilled(vx, vy, vx + vw, vy + vh, abgr(0x40000000), vh * 0.5F);
         NewGui.gradPill(dl, vx + 2.0F * s, vy + 2.0F * s, vw * 0.5F - 2.0F * s, vh - 4.0F * s, accent, accent2);
         ImFont small = ImGuiManager.getInstance().smallFont();
         float pw = small.calcTextSizeAX(12.5F * s, Float.MAX_VALUE, 0.0F, "Panels");
         dl.addText(small, Math.round(12.5F * s), vx + vw * 0.25F - pw * 0.5F, vy + (vh - 12.5F * s) * 0.5F, abgr(0xFFFFFFFF), "Panels");
         ImGui.setCursorScreenPos(vx + vw * 0.5F, vy);
         boolean window = ImGui.invisibleButton("##v2_to_window", vw * 0.5F, vh);
         float hover = GuiAnim.approach("##v2_to_window#h", ImGui.isItemHovered() ? 1.0F : 0.0F, 16.0F);
         float ww = small.calcTextSizeAX(12.5F * s, Float.MAX_VALUE, 0.0F, "Window");
         dl.addText(small, Math.round(12.5F * s), vx + vw * 0.75F - ww * 0.5F, vy + (vh - 12.5F * s) * 0.5F, GuiAnim.mix(abgr(0xFFA39CBD), abgr(0xFFFFFFFF), hover), "Window");
         if (window) {
            theme.guiStyle.set("Venti");
            theme.settings().save();
         }

         float cr = 14.0F * s;
         float ccx = x + w - 26.0F * s;
         float ccy = y + h * 0.5F;
         ImGui.setCursorScreenPos(ccx - cr, ccy - cr);
         if (ImGui.invisibleButton("##v2_close", cr * 2.0F, cr * 2.0F)) {
            this.owner.closeRequested = true;
         }

         float ch = GuiAnim.approach("##v2_close#h", ImGui.isItemHovered() ? 1.0F : 0.0F, 16.0F);
         dl.addCircleFilled(ccx, ccy, cr, GuiAnim.mix(abgr(0x0DFFFFFF), abgr(0x22FFFFFF), ch), 20);
         float k = 4.5F * s;
         int ink = GuiAnim.mix(abgr(0xFFA39CBD), abgr(TEXT), ch);
         dl.addLine(ccx - k, ccy - k, ccx + k, ccy + k, ink, 1.7F * s);
         dl.addLine(ccx + k, ccy - k, ccx - k, ccy + k, ink, 1.7F * s);
      }

      ImGui.end();
      ImGui.popStyleColor(2);
      ImGui.popStyleVar(3);
   }
}
