package dev.venti.modules.chatformat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.venti.compat.Mc;
import dev.venti.gui.Profiles;
import dev.venti.imgui.ImGuiManager;
import dev.venti.modules.party.PartyModule;
import dev.venti.util.VentiChat;
import dev.venti.util.VentiRanks;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import imgui.flag.ImGuiCol;
import imgui.flag.ImGuiColorEditFlags;
import imgui.type.ImString;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

final class ChatFormatPage {
   private static final int TEXT = 0xFFEDEDED;
   private static final int TEXT_DIM = 0xFF9C979E;
   private static final int TEXT_FAINT = 0xFF6E6A82;
   private static final int OK_INK = 0xFF7EE0A0;
   private static final int ERROR_INK = 0xFFF0707A;
   private final ChatFormatModule module;
   private final ImString presetName = new ImString(40);
   private final ImString ruleName = new ImString(64);
   private final ImString ruleMatch = new ImString(256);
   private final ImString ruleReplace = new ImString(256);
   private final ImString rulePrefix = new ImString(64);
   private final ImString ruleTest = new ImString("[Server] A diamond was found by Steve!", 256);
   private final Map<String, JsonObject> resolved = new HashMap<>();
   private String selected;
   private String currentName;
   private long checkedAt;
   private long scannedAt;
   private String status;
   private boolean statusGood;
   private String armed;
   private long armedAt;
   private int editing = -1;
   private int armedRule = -1;
   private long armedRuleAt;
   private boolean rulesDirty;
   private long rulesEditedAt;

   ChatFormatPage(ChatFormatModule module) {
      this.module = module;
   }

   private static void text(ImDrawList dl, ImFont font, float size, float x, float y, int col, String text) {
      dl.addText(font, Math.round(size), x, y, col, text);
   }

   static int abgr(int argb) {
      return argb & 0xFF00FF00 | argb >> 16 & 0xFF | (argb & 0xFF) << 16;
   }

   static int alpha(int abgr, float a) {
      return abgr & 0xFFFFFF | Math.round(Math.max(0.0F, Math.min(1.0F, a)) * 255.0F) << 24;
   }

   void render(float width, float s, int accent) {
      long now = System.currentTimeMillis();
      if (now - this.scannedAt > 3000L) {
         this.scannedAt = now;
         ChatPresets.scan();
         ChatRules.ensureLoaded();
         this.resolved.clear();
      }

      if (now - this.checkedAt > 250L) {
         this.checkedAt = now;
         ChatPresets.Preset current = this.module.isEnabled() ? ChatPresets.current() : null;
         this.currentName = current == null ? null : current.name();
      }

      if (this.rulesDirty && now - this.rulesEditedAt > 400L) {
         this.rulesDirty = false;
         ChatRules.save();
      }

      float x = ImGui.getCursorScreenPosX();
      this.preview(x, width, s, accent);
      ImGui.setCursorScreenPos(x, ImGui.getCursorScreenPosY());
      this.presets(x, width, s, accent);
      ImGui.setCursorScreenPos(x, ImGui.getCursorScreenPosY());
      this.rules(x, width, s, accent);
      ImGui.setCursorScreenPos(x, ImGui.getCursorScreenPosY());
      ImGui.dummy(0.0F, 0.0F);
   }

   private float header(ImDrawList dl, float x, float y, float s, int accent, String title, String sub) {
      ImFont small = ImGuiManager.getInstance().smallFont();
      dl.addCircleFilled(x + 4.0F * s, y + 10.0F * s, 2.5F * s, accent);
      text(dl, small, 12.5F * s, x + 13.0F * s, y + 2.5F * s, abgr(TEXT), title);
      float tw = small.calcTextSizeAX(12.5F * s, Float.MAX_VALUE, 0.0F, title);
      text(dl, small, 11.5F * s, x + 22.0F * s + tw, y + 3.5F * s, abgr(TEXT_FAINT), sub);
      return y + 24.0F * s;
   }

   private void cardBackground(ImDrawList dl, float x, float top, float width, float bottom, float s) {
      dl.channelsSetCurrent(0);
      dl.addRectFilled(x, top, x + width, bottom, abgr(0x0BFFFFFF), 8.0F * s);
      dl.addRect(x, top, x + width, bottom, abgr(0x12FFFFFF), 8.0F * s, 0, 1.0F);
      dl.channelsMerge();
      ImGui.setCursorScreenPos(x, bottom + 14.0F * s);
      ImGui.dummy(0.0F, 0.0F);
   }

   private JsonObject resolved(ChatPresets.Preset preset) {
      return this.resolved.computeIfAbsent((preset.builtin() ? "b:" : "u:") + preset.name(), k -> ChatPresets.resolve(preset));
   }

   private void presets(float x, float width, float s, int accent) {
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont small = ImGuiManager.getInstance().smallFont();
      float y = ImGui.getCursorScreenPosY();
      String sub = this.module.isEnabled() ? (this.currentName != null ? "current: " + this.currentName : "current: your own mix") : "click one to turn Chat Format on";
      float top = this.header(dl, x, y, s, accent, "Presets", sub);
      dl.channelsSplit(2);
      dl.channelsSetCurrent(1);
      float pad = 12.0F * s;
      float inner = width - pad * 2.0F;
      int cols = Math.max(2, Math.min(5, (int)(inner / (170.0F * s))));
      float gap = 8.0F * s;
      float tileW = (inner - gap * (cols - 1)) / cols;
      float tileH = 58.0F * s;
      List<ChatPresets.Preset> all = ChatPresets.all();
      float gy = top + pad;
      ChatPresets.Preset clicked = null;
      for (int i = 0; i < all.size(); i++) {
         ChatPresets.Preset preset = all.get(i);
         int col = i % cols;
         int row = i / cols;
         float tx = x + pad + col * (tileW + gap);
         float ty = gy + row * (tileH + gap);
         ImGui.setCursorScreenPos(tx, ty);
         if (ImGui.invisibleButton("##fmt_preset_" + i, tileW, tileH)) {
            clicked = preset;
         }

         boolean hovered = ImGui.isItemHovered();
         boolean current = preset.name().equals(this.currentName);
         boolean chosen = preset.name().equals(this.selected);
         dl.addRectFilled(tx, ty, tx + tileW, ty + tileH, current ? alpha(accent, 0.18F) : abgr(hovered ? 0x16FFFFFF : 0x0DFFFFFF), 7.0F * s);
         if (current || chosen) {
            dl.addRect(tx, ty, tx + tileW, ty + tileH, current ? alpha(accent, 0.85F) : abgr(0x40FFFFFF), 7.0F * s, 0, 1.5F * s);
         }

         JsonObject values = this.resolved(preset);
         text(dl, small, 13.0F * s, tx + 10.0F * s, ty + 8.0F * s, abgr(TEXT), preset.name());
         String tag = preset.builtin() ? "" : "yours";
         if (current) {
            tag = "active";
         }

         if (!tag.isEmpty()) {
            float tw = small.calcTextSizeAX(10.5F * s, Float.MAX_VALUE, 0.0F, tag);
            text(dl, small, 10.5F * s, tx + tileW - 10.0F * s - tw, ty + 9.0F * s, current ? alpha(accent, 1.0F) : abgr(TEXT_FAINT), tag);
         }

         dl.pushClipRect(tx, ty, tx + tileW - 6.0F * s, ty + tileH, true);
         float lx = tx + 10.0F * s;
         float ly = ty + 32.0F * s;
         lx += drawRuns(dl, small, 13.0F * s, lx, ly, prefixRuns(values), tx + tileW);
         int whisper = color(values, "party.whisper-color", 0xB794F4);
         if (!"Custom".equals(str(values, "party.whisper-color-mode"))) {
            whisper = accentRgb();
         }

         float dot = 4.0F * s;
         float dx = tx + tileW - 14.0F * s;
         dl.addCircleFilled(dx, ly + 7.0F * s, dot, abgr(0xFF000000 | color(values, "party.party-color", 0x4FD1C5)));
         dl.addCircleFilled(dx - dot * 2.6F, ly + 7.0F * s, dot, abgr(0xFF000000 | whisper));
         dl.addCircleFilled(dx - dot * 5.2F, ly + 7.0F * s, dot, abgr(0xFF000000 | color(values, "commands.message-color", 0xE4E0F5)));
         dl.popClipRect();
      }

      int rows = (all.size() + cols - 1) / cols;
      float after = gy + rows * (tileH + gap) + 4.0F * s;
      if (clicked != null) {
         this.selected = clicked.name();
         ChatFormatCommands.load(clicked);
         this.checkedAt = 0L;
         this.report(true, "Applied " + clicked.name() + ".");
      }

      ImGui.setCursorScreenPos(x + pad, after);
      float saveW = 150.0F * s;
      ImGui.setNextItemWidth(inner - saveW - 8.0F * s);
      ImGui.inputTextWithHint("##fmt_name", "Name for your look, e.g. Night Mode", this.presetName);
      ImGui.sameLine(0.0F, 8.0F * s);
      ImGui.pushStyleColor(ImGuiCol.Button, alpha(accent, 0.22F));
      ImGui.pushStyleColor(ImGuiCol.ButtonHovered, alpha(accent, 0.36F));
      if (ImGui.button("Save current look##fmt_save", saveW, 0.0F)) {
         String name = ChatPresets.cleanName(this.presetName.get());
         String error = ChatPresets.saveCurrent(name);
         this.resolved.clear();
         if (error == null) {
            this.selected = name;
            this.presetName.set("");
            this.report(true, "Saved \"" + name + "\" to chat-formats/" + ChatPresets.fileName(name) + ".");
         } else {
            this.report(false, error);
         }
      }

      ImGui.popStyleColor(2);
      ChatPresets.Preset chosen = this.selected == null ? null : ChatPresets.find(this.selected);
      ImGui.setCursorScreenPos(x + pad, ImGui.getCursorScreenPosY() + 4.0F * s);
      if (chosen != null) {
         ImGui.alignTextToFramePadding();
         ImGui.textColored(abgr(TEXT_DIM), chosen.name() + ":");
         ImGui.sameLine(0.0F, 8.0F * s);
         if (!chosen.builtin()) {
            if (ImGui.button("Rename to typed name##fmt_rename")) {
               String name = ChatPresets.cleanName(this.presetName.get());
               String error = ChatPresets.rename(chosen, name);
               this.resolved.clear();
               if (error == null) {
                  this.report(true, "Renamed to \"" + name + "\".");
                  this.selected = name;
                  this.presetName.set("");
               } else {
                  this.report(false, error);
               }
            }

            ImGui.sameLine(0.0F, 6.0F * s);
            boolean isArmed = chosen.name().equals(this.armed) && System.currentTimeMillis() - this.armedAt < 5000L;
            if (isArmed) {
               ImGui.pushStyleColor(ImGuiCol.Button, alpha(abgr(ERROR_INK), 0.35F));
            }

            if (ImGui.button((isArmed ? "Click to delete" : "Delete") + "##fmt_delete")) {
               if (isArmed) {
                  String error = ChatPresets.delete(chosen);
                  this.armed = null;
                  this.resolved.clear();
                  this.report(error == null, error == null ? "Deleted \"" + chosen.name() + "\"." : error);
                  if (error == null) {
                     this.selected = null;
                  }
               } else {
                  this.armed = chosen.name();
                  this.armedAt = System.currentTimeMillis();
               }
            }

            if (isArmed) {
               ImGui.popStyleColor();
            }

            ImGui.sameLine(0.0F, 6.0F * s);
         } else {
            if (ImGui.button("Export to file##fmt_export")) {
               String file = ChatPresets.export(chosen);
               this.resolved.clear();
               this.report(file != null, file != null ? "Exported to " + file + "." : "Could not export.");
            }

            ImGui.sameLine(0.0F, 6.0F * s);
         }

         if (ImGui.button("Copy JSON##fmt_copy")) {
            ImGui.setClipboardText(ChatPresets.json(chosen));
            this.report(true, "Copied " + chosen.name() + " as JSON.");
         }

         ImGui.sameLine(0.0F, 6.0F * s);
      }

      if (ImGui.button("Import from clipboard##fmt_import")) {
         String error = ChatPresets.importJson(ImGui.getClipboardText());
         this.resolved.clear();
         this.report(error == null, error == null ? "Imported a preset from the clipboard." : error);
      }

      ImGui.sameLine(0.0F, 6.0F * s);
      if (ImGui.button("Open folder##fmt_folder")) {
         Profiles.openFolder(ChatPresets.dir());
      }

      if (this.status != null) {
         ImGui.setCursorScreenPos(x + pad, ImGui.getCursorScreenPosY() + 2.0F * s);
         ImGui.textColored(abgr(this.statusGood ? OK_INK : ERROR_INK), this.status);
      }

      ImGui.dummy(0.0F, 6.0F * s);
      this.cardBackground(dl, x, top, width, ImGui.getCursorScreenPosY(), s);
   }

   private void report(boolean good, String message) {
      this.statusGood = good;
      this.status = message;
   }

   static List<Component> previewLines() {
      List<Component> lines = new ArrayList<>();
      PartyModule party = PartyModule.get();
      int whisper = party == null ? accentRgb() : party.whisperRgb();
      int partyColor = party == null ? 0x4FD1C5 : party.partyRgb();
      List<VentiRanks.Rank> ranks = VentiRanks.ranks();
      MutableComponent rank = ranks.isEmpty() ? Component.empty() : ChatLook.rankTag(ranks.get(0));
      lines.add(VentiChat.line(Component.literal("Waypoint ").append(Component.literal("Home").withStyle(VentiChat.color(VentiChat.accentLight()))).append(Component.literal(" saved."))));
      lines.add(VentiChat.line(ChatLook.toggled("Fullbright", true)));
      lines.add(ChatLook.incoming(rank, name("Steve", ChatLook.nameRgb(whisper, 0.4F)), "gg! want to duo next round?", whisper));
      lines.add(ChatLook.outgoing(Component.empty(), name("Steve", ChatLook.nameRgb(whisper, 0.4F)), "sure, invite me", whisper));
      lines.add(ChatLook.party(name("Alex", ChatLook.nameRgb(partyColor, 0.45F)), "meet at the portal", partyColor));
      return lines;
   }

   private static MutableComponent name(String name, int rgb) {
      return Component.literal(name).withStyle(VentiChat.color(rgb));
   }

   private void preview(float x, float width, float s, int accent) {
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont small = ImGuiManager.getInstance().smallFont();
      float y = ImGui.getCursorScreenPosY();
      float top = this.header(dl, x, y, s, accent, "Live preview", this.module.isEnabled() ? "updates as you change any setting" : "Chat Format is off: this is the plain Venti look");
      dl.channelsSplit(2);
      dl.channelsSetCurrent(1);
      float pad = 12.0F * s;
      List<Component> lines = previewLines();
      float size = 14.0F * s;
      float lineH = 20.0F * s;
      float bx = x + pad;
      float by = top + pad;
      float bw = width - pad * 2.0F;
      float bh = lines.size() * lineH + 12.0F * s;
      dl.addRectFilled(bx, by, bx + bw, by + bh, abgr(0xFF15141C), 6.0F * s);
      dl.pushClipRect(bx, by, bx + bw, by + bh, true);
      for (int i = 0; i < lines.size(); i++) {
         float ly = by + 6.0F * s + i * lineH;
         dl.addRectFilled(bx + 6.0F * s, ly, bx + bw - 6.0F * s, ly + lineH - 2.0F * s, abgr(0x66000000), 2.0F * s);
         drawComponent(dl, small, size, bx + 12.0F * s, ly + (lineH - 2.0F * s - size) * 0.5F, lines.get(i), bx + bw - 8.0F * s, s);
      }

      dl.popClipRect();
      ImGui.setCursorScreenPos(bx, by + bh + 8.0F * s);
      if (ImGui.button("Show in chat##fmt_preview_chat")) {
         for (Component line : lines) {
            Mc.chatMessage(line);
         }
      }

      ImGui.sameLine(0.0F, 10.0F * s);
      ImGui.alignTextToFramePadding();
      ImGui.textColored(abgr(TEXT_FAINT), "Chat fonts (Geist, Silkscreen...) only show in the real chat.");
      ImGui.dummy(0.0F, 6.0F * s);
      this.cardBackground(dl, x, top, width, ImGui.getCursorScreenPosY(), s);
   }

   private void rules(float x, float width, float s, int accent) {
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont small = ImGuiManager.getInstance().smallFont();
      float y = ImGui.getCursorScreenPosY();
      List<ChatRules.Rule> list = ChatRules.rules();
      float top = this.header(dl, x, y, s, accent, "Format rules", "restyle or hide other chat lines  ·  also editable as chat-rules.json on the Configs page");
      dl.channelsSplit(2);
      dl.channelsSetCurrent(1);
      float pad = 12.0F * s;
      float inner = width - pad * 2.0F;
      ImGui.setCursorScreenPos(x + pad, top + pad);
      ImGui.pushStyleColor(ImGuiCol.Button, alpha(accent, 0.22F));
      ImGui.pushStyleColor(ImGuiCol.ButtonHovered, alpha(accent, 0.36F));
      if (ImGui.button("+ Add rule##fmt_add_rule")) {
         ChatRules.Rule rule = new ChatRules.Rule();
         rule.name = "Rule " + (list.size() + 1);
         rule.match = "diamond";
         rule.color = "Gradient";
         rule.target = "Match";
         rule.from = "#55FFFF";
         rule.to = "#AA77FF";
         rule.bold = true;
         list.add(rule);
         this.edit(list.size() - 1, list);
         this.touchRules();
      }

      ImGui.popStyleColor(2);
      ImGui.sameLine(0.0F, 10.0F * s);
      ImGui.alignTextToFramePadding();
      if (!this.module.isEnabled()) {
         ImGui.textColored(abgr(ERROR_INK), "Turn Chat Format on to apply rules.");
      } else if (!this.module.rulesSetting()) {
         ImGui.textColored(abgr(ERROR_INK), "Format Rules is off in the settings below.");
      } else {
         ImGui.textColored(abgr(TEXT_FAINT), list.isEmpty() ? "No rules yet." : list.size() + (list.size() == 1 ? " rule" : " rules") + ", checked top to bottom");
      }

      int remove = -1;
      for (int i = 0; i < list.size(); i++) {
         ChatRules.Rule rule = list.get(i);
         ImGui.pushID("fmt_rule_" + i);
         float ry = ImGui.getCursorScreenPosY() + 4.0F * s;
         float rowH = 30.0F * s;
         dl.addLine(x + pad, ry, x + width - pad, ry, abgr(0x0CFFFFFF));
         ImGui.setCursorScreenPos(x + pad, ry + (rowH - ImGui.getFrameHeight()) * 0.5F);
         if (ImGui.checkbox("##on", rule.enabled)) {
            rule.enabled = !rule.enabled;
            this.touchRules();
         }

         float ty = ry + (rowH - 13.0F * s) * 0.5F;
         float nx = x + pad + ImGui.getFrameHeight() + 8.0F * s;
         text(dl, small, 13.0F * s, nx, ty, abgr(rule.enabled ? TEXT : TEXT_FAINT), rule.name);
         float nw = small.calcTextSizeAX(13.0F * s, Float.MAX_VALUE, 0.0F, rule.name);
         String problem = ChatRules.problem(rule);
         text(dl, small, 11.5F * s, nx + nw + 10.0F * s, ty + 1.0F * s, abgr(problem != null ? ERROR_INK : TEXT_FAINT), problem != null ? problem : summary(rule));
         boolean open = this.editing == i;
         boolean isArmed = this.armedRule == i && System.currentTimeMillis() - this.armedRuleAt < 5000L;
         float delW = (isArmed ? 118.0F : 64.0F) * s;
         float editW = 64.0F * s;
         float by = ry + (rowH - ImGui.getFrameHeight()) * 0.5F;
         ImGui.setCursorScreenPos(x + width - pad - delW, by);
         if (isArmed) {
            ImGui.pushStyleColor(ImGuiCol.Button, alpha(abgr(ERROR_INK), 0.35F));
         }

         if (ImGui.button(isArmed ? "Click to delete" : "Delete", delW, 0.0F)) {
            if (isArmed) {
               remove = i;
               this.armedRule = -1;
            } else {
               this.armedRule = i;
               this.armedRuleAt = System.currentTimeMillis();
            }
         }

         if (isArmed) {
            ImGui.popStyleColor();
         }

         ImGui.setCursorScreenPos(x + width - pad - delW - 6.0F * s - editW, by);
         if (ImGui.button(open ? "Close" : "Edit", editW, 0.0F)) {
            if (open) {
               this.editing = -1;
            } else {
               this.edit(i, list);
            }
         }

         ImGui.setCursorScreenPos(x + pad, ry + rowH);
         ImGui.dummy(0.0F, 0.0F);
         if (this.editing == i) {
            this.editor(rule, x + pad, inner, s, accent);
         }

         ImGui.popID();
      }

      if (remove >= 0) {
         list.remove(remove);
         if (this.editing == remove) {
            this.editing = -1;
         } else if (this.editing > remove) {
            this.editing--;
         }

         this.touchRules();
      }

      ImGui.dummy(0.0F, 8.0F * s);
      this.cardBackground(dl, x, top, width, ImGui.getCursorScreenPosY(), s);
   }

   private void edit(int index, List<ChatRules.Rule> list) {
      this.editing = index;
      ChatRules.Rule rule = list.get(index);
      this.ruleName.set(rule.name);
      this.ruleMatch.set(rule.match);
      this.ruleReplace.set(rule.replace);
      this.rulePrefix.set(rule.prefix);
   }

   private void touchRules() {
      this.rulesDirty = true;
      this.rulesEditedAt = System.currentTimeMillis();
   }

   private static String summary(ChatRules.Rule rule) {
      StringBuilder out = new StringBuilder(rule.regex ? "regex " : "contains ").append('"').append(rule.match).append('"').append("  →  ");
      if (rule.hide) {
         return out.append("hide the line").toString();
      }

      List<String> parts = new ArrayList<>();
      if (rule.replaceText) {
         parts.add("replace with \"" + rule.replace + "\"");
      }

      if (!"None".equals(rule.color)) {
         parts.add(rule.color.toLowerCase() + " " + ("Line".equals(rule.target) ? "line" : "match"));
      }

      if (rule.bold) {
         parts.add("bold");
      }

      if (rule.italic) {
         parts.add("italic");
      }

      if (!rule.prefix.isEmpty()) {
         parts.add("prefix \"" + rule.prefix + "\"");
      }

      return out.append(parts.isEmpty() ? "nothing yet" : String.join(", ", parts)).toString();
   }

   private void editor(ChatRules.Rule rule, float x, float width, float s, int accent) {
      ImDrawList dl = ImGui.getWindowDrawList();
      ImFont small = ImGuiManager.getInstance().smallFont();
      float top = ImGui.getCursorScreenPosY();
      float left = x + 10.0F * s;
      float labelW = 92.0F * s;
      float fieldW = Math.max(120.0F * s, width - 20.0F * s - labelW);
      dl.addRectFilled(x, top, x + width, top + 2.0F * s, alpha(accent, 0.5F));
      ImGui.setCursorScreenPos(left, top + 10.0F * s);
      this.label("Name", labelW);
      ImGui.setNextItemWidth(fieldW);
      if (ImGui.inputText("##name", this.ruleName)) {
         rule.name = this.ruleName.get();
         this.touchRules();
      }

      ImGui.setCursorScreenPos(left, ImGui.getCursorScreenPosY());
      this.label("Match", labelW);
      ImGui.setNextItemWidth(fieldW);
      if (ImGui.inputTextWithHint("##match", rule.regex ? "Java regex, e.g. ^\\[VIP\\] (\\w+)" : "Text the line contains", this.ruleMatch)) {
         rule.match = this.ruleMatch.get();
         this.touchRules();
      }

      ImGui.setCursorScreenPos(left + labelW, ImGui.getCursorScreenPosY());
      if (ImGui.checkbox("Regex", rule.regex)) {
         rule.regex = !rule.regex;
         this.touchRules();
      }

      ImGui.sameLine(0.0F, 14.0F * s);
      if (ImGui.checkbox("Ignore case", rule.ignoreCase)) {
         rule.ignoreCase = !rule.ignoreCase;
         this.touchRules();
      }

      ImGui.sameLine(0.0F, 14.0F * s);
      if (ImGui.checkbox("Hide the line", rule.hide)) {
         rule.hide = !rule.hide;
         this.touchRules();
      }

      if (!rule.hide) {
         ImGui.setCursorScreenPos(left, ImGui.getCursorScreenPosY());
         this.label("Color", labelW);
         ImGui.setNextItemWidth(110.0F * s);
         String color = this.combo("##color", rule.color, ChatRules.COLOR_MODES);
         if (!color.equals(rule.color)) {
            rule.color = color;
            this.touchRules();
         }

         if (!"None".equals(rule.color)) {
            ImGui.sameLine(0.0F, 8.0F * s);
            ImGui.setNextItemWidth(90.0F * s);
            String target = this.combo("##target", rule.target, ChatRules.TARGETS);
            if (!target.equals(rule.target)) {
               rule.target = target;
               this.touchRules();
            }

            ImGui.sameLine(0.0F, 8.0F * s);
            String from = this.colorEdit("##from", rule.from);
            if (from != null) {
               rule.from = from;
               this.touchRules();
            }

            if ("Gradient".equals(rule.color)) {
               ImGui.sameLine(0.0F, 4.0F * s);
               String to = this.colorEdit("##to", rule.to);
               if (to != null) {
                  rule.to = to;
                  this.touchRules();
               }
            }
         }

         ImGui.setCursorScreenPos(left + labelW, ImGui.getCursorScreenPosY());
         if (ImGui.checkbox("Bold", rule.bold)) {
            rule.bold = !rule.bold;
            this.touchRules();
         }

         ImGui.sameLine(0.0F, 14.0F * s);
         if (ImGui.checkbox("Italic", rule.italic)) {
            rule.italic = !rule.italic;
            this.touchRules();
         }

         ImGui.sameLine(0.0F, 14.0F * s);
         if (ImGui.checkbox("Replace text", rule.replaceText)) {
            rule.replaceText = !rule.replaceText;
            this.touchRules();
         }

         if (rule.replaceText) {
            ImGui.setCursorScreenPos(left, ImGui.getCursorScreenPosY());
            this.label("Replace with", labelW);
            ImGui.setNextItemWidth(fieldW);
            if (ImGui.inputTextWithHint("##replace", rule.regex ? "$1 inserts group 1" : "New text (empty removes it)", this.ruleReplace)) {
               rule.replace = this.ruleReplace.get();
               this.touchRules();
            }
         }

         ImGui.setCursorScreenPos(left, ImGui.getCursorScreenPosY());
         this.label("Prefix", labelW);
         ImGui.setNextItemWidth(Math.max(80.0F * s, fieldW - ImGui.getFrameHeight() - 8.0F * s));
         if (ImGui.inputTextWithHint("##prefix", "Optional text in front, e.g. ★", this.rulePrefix)) {
            rule.prefix = this.rulePrefix.get();
            this.touchRules();
         }

         ImGui.sameLine(0.0F, 8.0F * s);
         String prefixColor = this.colorEdit("##prefix_color", rule.prefixColor);
         if (prefixColor != null) {
            rule.prefixColor = prefixColor;
            this.touchRules();
         }
      }

      ImGui.setCursorScreenPos(left, ImGui.getCursorScreenPosY() + 4.0F * s);
      this.label("Test line", labelW);
      ImGui.setNextItemWidth(fieldW);
      ImGui.inputText("##test", this.ruleTest);
      float py = ImGui.getCursorScreenPosY() + 2.0F * s;
      float size = 14.0F * s;
      float bh = 22.0F * s;
      dl.addRectFilled(left + labelW, py, left + labelW + fieldW, py + bh, abgr(0xAA000000), 4.0F * s);
      Component result = ChatRules.preview(rule, Component.literal(this.ruleTest.get()));
      if (result == null) {
         text(dl, small, 12.0F * s, left + labelW + 8.0F * s, py + (bh - 12.0F * s) * 0.5F, abgr(TEXT_FAINT), "(this line would be hidden)");
      } else {
         dl.pushClipRect(left + labelW, py, left + labelW + fieldW, py + bh, true);
         drawComponent(dl, small, size, left + labelW + 8.0F * s, py + (bh - size) * 0.5F, result, left + labelW + fieldW - 6.0F * s, s);
         dl.popClipRect();
      }

      ImGui.setCursorScreenPos(x, py + bh + 10.0F * s);
      ImGui.dummy(0.0F, 0.0F);
   }

   private void label(String text, float width) {
      float sx = ImGui.getCursorScreenPosX();
      ImGui.alignTextToFramePadding();
      ImGui.textColored(abgr(TEXT_DIM), text);
      ImGui.sameLine();
      ImGui.setCursorScreenPos(sx + width, ImGui.getCursorScreenPosY());
   }

   private String combo(String id, String value, String[] options) {
      String out = value;
      if (ImGui.beginCombo(id, value)) {
         for (String option : options) {
            if (ImGui.selectable(option, option.equals(value))) {
               out = option;
            }
         }

         ImGui.endCombo();
      }

      return out;
   }

   private String colorEdit(String id, String hex) {
      int c = ChatRules.parse(hex, 0xFFFFFF);
      float[] rgb = {(c >> 16 & 0xFF) / 255.0F, (c >> 8 & 0xFF) / 255.0F, (c & 0xFF) / 255.0F};
      if (ImGui.colorEdit3(id, rgb, ImGuiColorEditFlags.NoInputs)) {
         return ChatRules.hex(Math.round(rgb[0] * 255.0F) << 16 | Math.round(rgb[1] * 255.0F) << 8 | Math.round(rgb[2] * 255.0F));
      }

      return null;
   }

   static float drawComponent(ImDrawList dl, ImFont font, float size, float x, float y, Component component, float maxX, float s) {
      float[] pen = {x};
      component.visit((style, text) -> {
         if (text.isEmpty() || pen[0] > maxX) {
            return Optional.empty();
         }

         TextColor color = style.getColor();
         int rgb = color == null ? 0xFFFFFF : color.getValue() & 0xFFFFFF;
         pen[0] += drawText(dl, font, size, pen[0], y, text, rgb, style.isBold(), style.isUnderlined() || style.isStrikethrough(), s);
         return Optional.empty();
      }, Style.EMPTY);
      return pen[0] - x;
   }

   private static float drawText(ImDrawList dl, ImFont font, float size, float x, float y, String text, int rgb, boolean bold, boolean line, float s) {
      int shadow = (rgb >> 16 & 0xFF) / 4 << 16 | (rgb >> 8 & 0xFF) / 4 << 8 | (rgb & 0xFF) / 4;
      float off = Math.max(1.0F, 1.0F * s);
      float space = size * 0.3F;
      float pen = x;
      int i = 0;
      while (i < text.length()) {
         if (text.charAt(i) == ' ') {
            pen += space;
            i++;
            continue;
         }

         int end = text.indexOf(' ', i);
         if (end < 0) {
            end = text.length();
         }

         String word = text.substring(i, end);
         text(dl, font, size, pen + off, y + off, abgr(0xFF000000 | shadow), word);
         text(dl, font, size, pen, y, abgr(0xFF000000 | rgb), word);
         if (bold) {
            text(dl, font, size, pen + 0.8F * s, y, abgr(0xFF000000 | rgb), word);
         }

         pen += width(font, size, word) + (bold ? 0.8F * s : 0.0F);
         i = end;
      }

      if (line) {
         dl.addLine(x, y + size, pen, y + size, abgr(0xFF000000 | rgb), 1.0F * s);
      }

      return pen - x;
   }

   private static float width(ImFont font, float size, String text) {
      return font.calcTextSizeAX(size, Float.MAX_VALUE, 0.0F, text);
   }

   private record Run(String text, int rgb, boolean bold) {
   }

   private static float drawRuns(ImDrawList dl, ImFont font, float size, float x, float y, List<Run> runs, float maxX) {
      float pen = x;
      for (Run run : runs) {
         if (pen > maxX) {
            break;
         }

         pen += drawText(dl, font, size, pen, y, run.text, run.rgb, run.bold, false, size / 14.0F);
      }

      return pen - x;
   }

   private static List<Run> prefixRuns(JsonObject values) {
      List<Run> runs = new ArrayList<>();
      String text = str(values, "commands.prefix-text").strip();
      if (text.isEmpty()) {
         text = "Venti Client";
      }

      String mode = str(values, "commands.prefix-style");
      String brackets = str(values, "commands.brackets");
      boolean bold = !"false".equals(str(values, "commands.bold"));
      int bracket = color(values, "commands.bracket-color", VentiChat.MUTED);
      int from = color(values, "commands.prefix-color", VentiChat.BLUE);
      int to = color(values, "commands.gradient-end", VentiChat.ICE);
      if ("Theme Accent".equals(mode)) {
         from = accentRgb();
         to = ChatLook.mix(from, 0xFFFFFF, 0.55F);
      }

      String open = switch (brackets) {
         case "[ ]" -> "[";
         case "< >" -> "⟨";
         case "« »" -> "«";
         case "( )" -> "(";
         default -> "";
      };
      String close = switch (brackets) {
         case "[ ]" -> "]";
         case "< >" -> "⟩";
         case "« »" -> "»";
         case "( )" -> ")";
         case "Arrow »" -> " »";
         default -> "";
      };
      if (!open.isEmpty()) {
         runs.add(new Run(open, bracket, false));
      }

      int[] cps = text.codePoints().toArray();
      int letters = 0;
      for (int cp : cps) {
         if (!Character.isWhitespace(cp)) {
            letters++;
         }
      }

      int index = 0;
      for (int cp : cps) {
         String ch = new String(Character.toChars(cp));
         if (Character.isWhitespace(cp)) {
            runs.add(new Run(ch, from, false));
            continue;
         }

         float t = letters <= 1 ? 0.0F : index / (float)(letters - 1);
         int rgb = switch (mode) {
            case "Solid" -> from;
            case "Rainbow" -> java.awt.Color.HSBtoRGB(t * 0.83F, 0.5F, 1.0F) & 0xFFFFFF;
            default -> ChatLook.mix(from, to, t);
         };
         runs.add(new Run(ch, rgb, bold));
         index++;
      }

      if (!close.isEmpty()) {
         runs.add(new Run(close, bracket, false));
      }

      return runs;
   }

   private static String str(JsonObject values, String key) {
      JsonElement value = values.get(key);
      return value == null || !value.isJsonPrimitive() ? "" : value.getAsString();
   }

   private static int color(JsonObject values, String key, int fallback) {
      String value = str(values, key);
      return value.isEmpty() ? fallback : ChatRules.parse(value, fallback);
   }

   private static int accentRgb() {
      dev.venti.gui.Theme theme = dev.venti.gui.Theme.get();
      return theme == null ? VentiChat.BLUE : theme.accentRgb();
   }
}
