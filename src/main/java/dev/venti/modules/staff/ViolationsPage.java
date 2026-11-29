package dev.venti.modules.staff;

import dev.venti.compat.Mc;
import dev.venti.imgui.ImGuiManager;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import imgui.flag.ImDrawFlags;
import imgui.flag.ImGuiCol;
import imgui.flag.ImGuiStyleVar;
import imgui.type.ImString;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;

/**
 * The Staff Helper page: a Violations / Settings tab strip, the recent (or selected) violation card with the copy
 * buttons, and the searchable list. Drawn in both GUI styles; below ~320 px (the Panels style) it stacks into a
 * compact layout. Colours follow the click GUI (ARGB here, converted to ImGui's ABGR when drawn).
 */
final class ViolationsPage {
   private static final int TEXT = 0xFFEDEDED;
   private static final int TEXT_DIM = 0xFF9C979E;
   private static final int TEXT_FAINT = 0xFF6E6A82;
   private static final int CONTROL = 0xFF2C282E;
   private static final int CONTROL_HOVER = 0xFF39343C;
   private static final int CARD = 0x12FFFFFF;
   private static final int CARD_BORDER = 0x1AFFFFFF;
   private static final int ROW_HOVER = 0x14FFFFFF;
   private static final int DIVIDER = 0x14FFFFFF;
   private static final int GOOD = 0xFF4FE3A8;
   private static final int WARN = 0xFFFFB347;
   private static final int MAX_ROWS = 300;
   private static final String ALL_CATEGORIES = "All categories";
   private static final String ALL_HISTORY = "All history";
   private static final String THIS_SESSION = "This session";

   private final StaffHelperModule module;
   private final ImString search = new ImString(64);
   private final Set<Long> revealed = new HashSet<>();
   private boolean settingsTab;
   private long selectedId = -1L;
   private String categoryFilter = ALL_CATEGORIES;
   private String scope = ALL_HISTORY;
   private boolean hideHandled;
   private String copiedKey = "";
   private long copiedAt;
   private List<Violation> filtered = List.of();
   private String filterState = "";
   private int unhandledVersion = -1;
   private int unhandled;

   ViolationsPage(StaffHelperModule module) {
      this.module = module;
   }

   boolean settingsTab() {
      return this.settingsTab;
   }

   int unhandled() {
      if (this.unhandledVersion != this.module.store.version()) {
         this.unhandledVersion = this.module.store.version();
         this.unhandled = this.module.store.unhandled();
      }

      return this.unhandled;
   }

   void render(float width, float s, int accent) {
      ImGui.pushStyleVar(ImGuiStyleVar.ItemSpacing, 6.0F * s, 6.0F * s);
      ImGui.pushStyleVar(ImGuiStyleVar.FramePadding, 8.0F * s, 4.0F * s);
      float left = ImGui.getCursorScreenPosX();
      boolean narrow = width < 320.0F * s;
      this.tabs(left, width, s, accent, narrow);
      if (this.settingsTab) {
         this.settingsHelp(left, width, s);
      } else {
         Violation shown = this.selectedId >= 0 ? this.module.store.byId(this.selectedId) : null;
         if (shown == null) {
            this.selectedId = -1L;
            shown = this.module.store.newest();
         }

         this.card(shown, left, width, s, accent, narrow);
         this.list(left, width, s, accent, narrow);
      }

      ImGui.popStyleVar(2);
   }

   // ---- tabs ----

   private void tabs(float left, float width, float s, int accent, boolean narrow) {
      float h = 30.0F * s;
      float w = narrow ? width : Math.min(width, 300.0F * s);
      float x = left;
      float y = ImGui.getCursorScreenPosY();
      ImDrawList dl = ImGui.getWindowDrawList();
      dl.addRectFilled(x, y, x + w, y + h, abgr(CONTROL), 8.0F * s);
      int n = this.unhandled();
      String[] labels = {n > 0 ? "Violations  " + n : "Violations", "Settings"};
      float seg = w / 2.0F;
      for (int i = 0; i < 2; i++) {
         float sx = x + seg * i;
         ImGui.setCursorScreenPos(sx, y);
         if (ImGui.invisibleButton("##staff_tab" + i, seg, h)) {
            this.settingsTab = i == 1;
         }

         boolean on = this.settingsTab == (i == 1);
         boolean hover = ImGui.isItemHovered();
         if (on) {
            dl.addRectFilled(sx + 3.0F * s, y + 3.0F * s, sx + seg - 3.0F * s, y + h - 3.0F * s, withAlpha(accent, 0.85F), 6.0F * s);
         } else if (hover) {
            dl.addRectFilled(sx + 3.0F * s, y + 3.0F * s, sx + seg - 3.0F * s, y + h - 3.0F * s, abgr(CONTROL_HOVER), 6.0F * s);
         }

         float tw = ImGui.calcTextSizeX(labels[i]);
         dl.addText(sx + (seg - tw) * 0.5F, y + (h - ImGui.getTextLineHeight()) * 0.5F, abgr(on ? 0xFFFFFFFF : TEXT_DIM), labels[i]);
      }

      ImGui.setCursorScreenPos(left, y + h + 10.0F * s);
      ImGui.dummy(0.0F, 0.0F);
   }

   private void settingsHelp(float left, float width, float s) {
      String help = switch (this.module.section.get()) {
         case StaffHelperModule.DETECTION -> "Word lists: \"word\" matches the whole word (and its plural), \"word*\" any word starting with it, "
            + "\"*word*\" anywhere, and several words a phrase. Ignore Words: \"word\" or \"word*\". Sender Patterns are regexes with "
            + "(?<name>...) and (?<msg>...) groups for servers that send chat as system messages.";
         case StaffHelperModule.ALERTS -> "Alerts only reach you: the chat line, toast and highlight are local and nothing is sent to the server.";
         case StaffHelperModule.COMMANDS -> "Placeholders: " + placeholderList() + ". Short aliases: {user} {reason} {word} {message} {count}. "
            + "{player.count} counts this session, {player.total} all history. {duration} steps through the category's Durations "
            + "(first offence, second, third and later). Unknown names stay as written. A blank category Command or Mute uses the main "
            + "template; First Offence (optional) replaces it for a first violation. Commands are only ever copied, never sent.";
         default -> "History is saved to config/venti/staff-violations.json. Export writes a text log next to it.";
      };
      ImGui.setCursorScreenPos(left, ImGui.getCursorScreenPosY());
      ImGui.pushStyleColor(ImGuiCol.Text, abgr(TEXT_DIM));
      ImGui.pushTextWrapPos(ImGui.getCursorPosX() + width);
      ImGui.textWrapped(help);
      ImGui.popTextWrapPos();
      ImGui.popStyleColor();
      ImGui.dummy(0.0F, 2.0F * s);
   }

   static String placeholderList() {
      StringBuilder b = new StringBuilder();
      for (String p : ChatRules.PLACEHOLDERS) {
         b.append(b.length() == 0 ? "" : " ").append('{').append(p).append('}');
      }

      return b.toString();
   }

   // ---- recent violation card ----

   private void card(Violation v, float left, float width, float s, int accent, boolean narrow) {
      ImDrawList dl = ImGui.getWindowDrawList();
      float pad = (narrow ? 9.0F : 14.0F) * s;
      float x = left;
      float y = ImGui.getCursorScreenPosY();
      float inner = width - pad * 2.0F;
      float ix = x + pad;
      dl.channelsSplit(2);
      dl.channelsSetCurrent(1);
      ImGui.setCursorScreenPos(ix, y + pad);
      boolean selected = v != null && this.selectedId == v.id;
      this.smallLabel(dl, ix, selected ? "SELECTED VIOLATION" : "RECENT VIOLATION", s);
      if (selected) {
         String back = "Show latest";
         float bw = ImGui.calcTextSizeX(back);
         ImGui.setCursorScreenPos(ix + inner - bw, y + pad - 2.0F * s);
         ImGui.pushStyleColor(ImGuiCol.Text, accent);
         ImGui.text(back);
         ImGui.popStyleColor();
         if (ImGui.isItemClicked()) {
            this.selectedId = -1L;
         }
      }

      ImGui.setCursorScreenPos(ix, y + pad + 18.0F * s);
      int stripe;
      if (v == null) {
         stripe = abgr(CARD_BORDER);
         ImGui.text("No violations yet.");
         ImGui.setCursorScreenPos(ix, ImGui.getCursorScreenPosY());
         ImGui.pushStyleColor(ImGuiCol.Text, abgr(TEXT_DIM));
         ImGui.pushTextWrapPos(ImGui.getCursorPosX() + inner);
         ImGui.textWrapped(this.module.isEnabled()
            ? "Chat is being watched. Flagged messages show up here with a ready-to-copy command."
            : "Turn Staff Helper on to start watching chat.");
         ImGui.popTextWrapPos();
         ImGui.popStyleColor();
      } else {
         stripe = abgr(v.category.color);
         this.cardBody(v, ix, inner, s, accent, narrow);
      }

      float end = ImGui.getCursorScreenPosY() + pad - 6.0F * s;
      dl.channelsSetCurrent(0);
      dl.addRectFilled(x, y, x + width, end, abgr(CARD), 10.0F * s);
      dl.addRect(x, y, x + width, end, v != null && v.open() ? withAlpha(stripe, 0.55F) : abgr(CARD_BORDER), 10.0F * s, 0, 1.0F);
      dl.addRectFilled(x, y, x + 3.5F * s, end, stripe, 10.0F * s, ImDrawFlags.RoundCornersLeft);
      dl.channelsMerge();
      ImGui.setCursorScreenPos(left, end + 14.0F * s);
      ImGui.dummy(0.0F, 0.0F);
   }

   private void cardBody(Violation v, float ix, float inner, float s, int accent, boolean narrow) {
      ImDrawList dl = ImGui.getWindowDrawList();
      boolean reveal = this.revealed.contains(v.id);
      int count = this.module.store.count(v.player);
      // Player, offence count and repeat-offender badge; category chip on the right.
      float y = ImGui.getCursorScreenPosY();
      ImFont nameFont = ImGuiManager.getInstance().categoryFont();
      float namePx = Math.round((narrow ? 15.0F : 18.0F) * s);
      dl.addText(nameFont, (int)namePx, ix, y, abgr(TEXT), v.player);
      float cx = ix + nameFont.calcTextSizeAX(namePx, Float.MAX_VALUE, 0.0F, v.player) + 8.0F * s;
      float chipY = y + (namePx - chipHeight(s)) * 0.5F;
      if (count > 1) {
         cx += this.chip(dl, cx, chipY, "x" + count, TEXT_DIM, s) + 4.0F * s;
      }

      if (count >= Math.round(this.module.repeatOffender.get()) && !narrow) {
         this.chip(dl, cx, chipY, "Repeat offender", WARN, s);
      }

      float catW = chipWidth(v.category.label, s);
      if (!narrow) {
         this.chip(dl, ix + inner - catW, chipY, v.category.label, v.category.color, s);
      }

      ImGui.setCursorScreenPos(ix, y + namePx + 6.0F * s);
      if (narrow) {
         float ny = ImGui.getCursorScreenPosY();
         float w = this.chip(dl, ix, ny, v.category.label, v.category.color, s);
         if (count >= Math.round(this.module.repeatOffender.get())) {
            this.chip(dl, ix + w + 4.0F * s, ny, "Repeat", WARN, s);
         }

         ImGui.setCursorScreenPos(ix, ny + chipHeight(s) + 6.0F * s);
      }

      // Time, server, status.
      String meta = v.shortTime() + "  ·  " + Violation.ago(v.time) + (v.server.isBlank() ? "" : "  ·  " + v.server) + "  ·  " + v.status.label;
      this.wrapped(meta, inner, TEXT_DIM);
      // Matched word (masked until revealed) or the rule that fired.
      ImGui.setCursorScreenPos(ix, ImGui.getCursorScreenPosY());
      if (!v.word.isBlank()) {
         ImGui.alignTextToFramePadding();
         ImGui.textColored(abgr(TEXT_DIM), "Matched");
         ImGui.sameLine();
         ImGui.alignTextToFramePadding();
         ImGui.textColored(abgr(v.category.color), reveal ? v.word : StaffMatcher.mask(v.word));
         ImGui.sameLine();
         if (ImGui.smallButton((reveal ? "Hide" : "Reveal") + "##reveal")) {
            if (!this.revealed.remove(v.id)) {
               this.revealed.add(v.id);
            }
         }

         if (!v.detail.isBlank() && !v.detail.equalsIgnoreCase(v.word) && !"advert".equals(v.detail) && !narrow) {
            ImGui.sameLine();
            ImGui.alignTextToFramePadding();
            ImGui.textColored(abgr(TEXT_FAINT), "(" + (reveal ? v.detail : StaffMatcher.mask(v.detail)) + ")");
         }
      } else if (!v.detail.isBlank()) {
         ImGui.textColored(abgr(TEXT_DIM), "Rule");
         ImGui.sameLine();
         ImGui.textColored(abgr(v.category.color), v.detail);
      }

      // The message itself.
      ImGui.setCursorScreenPos(ix, ImGui.getCursorScreenPosY() + 2.0F * s);
      String message = reveal ? v.message : StaffMatcher.maskIn(v.message, v.word);
      this.wrapped("“" + message + "”", inner, TEXT);
      // Command preview, then the actions.
      String command = this.module.command(v);
      ImGui.setCursorScreenPos(ix, ImGui.getCursorScreenPosY() + 2.0F * s);
      this.wrapped("Command: " + (reveal ? command : StaffMatcher.maskIn(command, v.word)), inner, TEXT_FAINT);
      if (ImGui.isItemHovered()) {
         ImGui.setTooltip("Filled in from the template: exactly what Copy command puts on the clipboard.\nPlaceholders: " + placeholderList());
      }
      ImGui.setCursorScreenPos(ix, ImGui.getCursorScreenPosY() + 4.0F * s);
      int perRow = narrow ? 2 : 3;
      float bw = (inner - ImGui.getStyle().getItemSpacingX() * (perRow - 1)) / perRow;
      ImGui.pushStyleColor(ImGuiCol.Button, withAlpha(accent, 0.85F));
      ImGui.pushStyleColor(ImGuiCol.ButtonHovered, accent);
      ImGui.pushStyleColor(ImGuiCol.Text, abgr(0xFFFFFFFF));
      this.copyButton(narrow ? "Command" : "Copy command", "cmd" + v.id, command, bw);
      ImGui.popStyleColor(3);
      ImGui.sameLine();
      this.copyButton(narrow ? "Mute" : "Copy mute", "mute" + v.id, this.module.mute(v), bw);
      if (narrow) {
         ImGui.setCursorScreenPos(ix, ImGui.getCursorScreenPosY());
      } else {
         ImGui.sameLine();
      }

      this.copyButton(narrow ? "Evidence" : "Copy evidence", "ev" + v.id, v.evidence(), bw);
      if (narrow) {
         ImGui.sameLine();
      } else {
         ImGui.setCursorScreenPos(ix, ImGui.getCursorScreenPosY());
      }

      if (ImGui.button((v.status == Violation.Status.HANDLED ? "Reopen" : narrow ? "Handled" : "Mark handled") + "##handled", bw, 0.0F)) {
         v.status = v.status == Violation.Status.HANDLED ? Violation.Status.OPEN : Violation.Status.HANDLED;
         this.module.store.changed();
      }

      ImGui.setCursorScreenPos(ix, ImGui.getCursorScreenPosY());
      if (!narrow) {
         ImGui.setCursorScreenPos(ix + bw + ImGui.getStyle().getItemSpacingX(), ImGui.getCursorScreenPosY() - ImGui.getFrameHeight() - ImGui.getStyle().getItemSpacingY());
      }

      if (ImGui.button((v.status == Violation.Status.FALSE_POSITIVE ? "Undo false +" : "False positive") + "##fp", bw, 0.0F)) {
         v.status = v.status == Violation.Status.FALSE_POSITIVE ? Violation.Status.OPEN : Violation.Status.FALSE_POSITIVE;
         this.module.store.changed();
      }

      if (ImGui.isItemHovered()) {
         ImGui.setTooltip("Dismiss: the message was fine. Doesn't count towards the player's total.");
      }

      ImGui.sameLine();
      boolean canIgnore = !v.word.isBlank() && v.category != StaffCategory.SPAM && v.category != StaffCategory.CAPS;
      if (!canIgnore) {
         ImGui.beginDisabled();
      }

      if (ImGui.button((narrow ? "Ignore" : v.category == StaffCategory.ADVERTISING ? "Allow domain" : "Ignore word") + "##ignore", bw, 0.0F)) {
         this.module.ignoreWord(v);
         this.flash("ignore" + v.id);
      }

      if (!canIgnore) {
         ImGui.endDisabled();
      } else if (ImGui.isItemHovered()) {
         ImGui.setTooltip(v.category == StaffCategory.ADVERTISING
            ? "False positive: add this domain to Allowed Domains."
            : "False positive: add this word to Ignore Words so it isn't flagged again.");
      }

      if (this.flashing("ignore" + v.id)) {
         ImGui.setCursorScreenPos(ix, ImGui.getCursorScreenPosY());
         ImGui.textColored(abgr(GOOD), v.category == StaffCategory.ADVERTISING ? "Added to Allowed Domains." : "Added to Ignore Words.");
      }
   }

   private void copyButton(String label, String key, String text, float width) {
      boolean done = this.flashing(key);
      if (ImGui.button((done ? "Copied!" : label) + "##" + key, width, 0.0F)) {
         StaffHelperModule.copy(text);
         this.flash(key);
      }

      if (ImGui.isItemHovered() && !text.isBlank()) {
         ImGui.setTooltip(text);
      }
   }

   private void flash(String key) {
      this.copiedKey = key;
      this.copiedAt = System.currentTimeMillis();
   }

   private boolean flashing(String key) {
      return key.equals(this.copiedKey) && System.currentTimeMillis() - this.copiedAt < 1400L;
   }

   // ---- list ----

   private void list(float left, float width, float s, int accent, boolean narrow) {
      ImDrawList dl = ImGui.getWindowDrawList();
      List<Violation> rows = this.filtered();
      float y = ImGui.getCursorScreenPosY();
      ImFont head = ImGuiManager.getInstance().categoryFont();
      float headPx = Math.round(16.0F * s);
      dl.addText(head, (int)headPx, left, y, abgr(TEXT), "All violations");
      String sub = rows.size() + " shown  ·  " + this.unhandled() + " unhandled";
      float headW = head.calcTextSizeAX(headPx, Float.MAX_VALUE, 0.0F, "All violations ");
      if (!narrow) {
         dl.addText(left + headW + 6.0F * s, y + (headPx - ImGui.getTextLineHeight()) * 0.5F + 1.0F * s, abgr(TEXT_DIM), sub);
         ImGui.setCursorScreenPos(left, y + headPx + 8.0F * s);
      } else {
         ImGui.setCursorScreenPos(left, y + headPx + 4.0F * s);
         ImGui.textColored(abgr(TEXT_DIM), sub);
         ImGui.setCursorScreenPos(left, ImGui.getCursorScreenPosY());
      }

      // Search, category, scope, hide handled.
      float sp = ImGui.getStyle().getItemSpacingX();
      if (narrow) {
         ImGui.setNextItemWidth(width);
         ImGui.inputTextWithHint("##staff_search", "Search player or word", this.search);
         ImGui.setCursorScreenPos(left, ImGui.getCursorScreenPosY());
         this.combo("##staff_cat", width, this.categoryOptions(), true);
         ImGui.setCursorScreenPos(left, ImGui.getCursorScreenPosY());
         this.combo("##staff_scope", width, new String[]{ALL_HISTORY, THIS_SESSION}, false);
         ImGui.setCursorScreenPos(left, ImGui.getCursorScreenPosY());
      } else {
         float searchW = (width - sp * 2.0F) * 0.44F;
         float comboW = (width - sp * 2.0F - searchW) * 0.5F;
         ImGui.setNextItemWidth(searchW);
         ImGui.inputTextWithHint("##staff_search", "Search player or word", this.search);
         ImGui.sameLine();
         this.combo("##staff_cat", comboW, this.categoryOptions(), true);
         ImGui.sameLine();
         this.combo("##staff_scope", comboW, new String[]{ALL_HISTORY, THIS_SESSION}, false);
         ImGui.setCursorScreenPos(left, ImGui.getCursorScreenPosY());
      }

      if (ImGui.checkbox("Hide handled and false positives##staff_hide", this.hideHandled)) {
         this.hideHandled = !this.hideHandled;
      }

      ImGui.setCursorScreenPos(left, ImGui.getCursorScreenPosY() + 2.0F * s);
      if (rows.isEmpty()) {
         ImGui.textColored(abgr(TEXT_DIM), this.module.store.all().isEmpty() ? "Nothing logged yet." : "No violations match.");
         ImGui.dummy(0.0F, 4.0F * s);
         return;
      }

      float top = ImGui.getCursorScreenPosY();
      dl.addLine(left, top - 3.0F * s, left + width, top - 3.0F * s, abgr(DIVIDER));
      int shown = Math.min(rows.size(), MAX_ROWS);
      for (int i = 0; i < shown; i++) {
         ImGui.pushID("staff_row" + rows.get(i).id);
         this.row(rows.get(i), left, width, s, accent, narrow);
         ImGui.popID();
      }

      if (rows.size() > shown) {
         ImGui.setCursorScreenPos(left, ImGui.getCursorScreenPosY());
         ImGui.textColored(abgr(TEXT_DIM), (rows.size() - shown) + " more; search to narrow the list.");
      }

      ImGui.dummy(0.0F, 4.0F * s);
   }

   private String[] categoryOptions() {
      StaffCategory[] all = StaffCategory.values();
      String[] options = new String[all.length + 1];
      options[0] = ALL_CATEGORIES;
      for (int i = 0; i < all.length; i++) {
         options[i + 1] = all[i].label;
      }

      return options;
   }

   private void combo(String id, float width, String[] options, boolean category) {
      String current = category ? this.categoryFilter : this.scope;
      ImGui.setNextItemWidth(width);
      if (ImGui.beginCombo(id, current)) {
         for (String option : options) {
            if (ImGui.selectable(option, option.equals(current))) {
               if (category) {
                  this.categoryFilter = option;
               } else {
                  this.scope = option;
               }
            }
         }

         ImGui.endCombo();
      }
   }

   private void row(Violation v, float left, float width, float s, int accent, boolean narrow) {
      ImDrawList dl = ImGui.getWindowDrawList();
      float x = left;
      float y = ImGui.getCursorScreenPosY();
      float h = (narrow ? 44.0F : 36.0F) * s;
      float sp = ImGui.getStyle().getItemSpacingX();
      String copyLabel = "Copy";
      String doneLabel = v.status == Violation.Status.HANDLED ? "Reopen" : "Done";
      String fpLabel = "False +";
      float pad = ImGui.getStyle().getFramePaddingX() * 2.0F;
      float copyW = ImGui.calcTextSizeX(copyLabel) + pad;
      float doneW = ImGui.calcTextSizeX("Reopen") + pad;
      float fpW = ImGui.calcTextSizeX(fpLabel) + pad;
      float buttonsW = narrow ? 0.0F : copyW + doneW + fpW + sp * 2.0F;
      boolean selected = this.selectedId == v.id;
      ImGui.setCursorScreenPos(x, y);
      if (ImGui.invisibleButton("##select", Math.max(1.0F, width - buttonsW - (narrow ? 0.0F : sp)), h)) {
         this.selectedId = selected ? -1L : v.id;
      }

      boolean hovered = ImGui.isItemHovered();
      if (selected) {
         dl.addRectFilled(x - 4.0F * s, y + 1.0F * s, x + width + 4.0F * s, y + h - 1.0F * s, withAlpha(accent, 0.16F), 7.0F * s);
      } else if (hovered) {
         dl.addRectFilled(x - 4.0F * s, y + 1.0F * s, x + width + 4.0F * s, y + h - 1.0F * s, abgr(ROW_HOVER), 7.0F * s);
      }

      boolean open = v.open();
      int dot = open ? v.category.color : v.status == Violation.Status.HANDLED ? GOOD : TEXT_FAINT;
      int ink = open ? TEXT : TEXT_DIM;
      float lineH = ImGui.getTextLineHeight();
      int count = this.module.store.count(v.player);
      boolean repeat = count >= Math.round(this.module.repeatOffender.get());
      String word = v.word.isBlank() ? v.detail : this.revealed.contains(v.id) ? v.word : StaffMatcher.mask(v.word);
      if (narrow) {
         float ty = y + 5.0F * s;
         dl.addCircleFilled(x + 4.0F * s, ty + lineH * 0.5F, 3.0F * s, abgr(dot));
         dl.addText(x + 13.0F * s, ty, abgr(ink), v.player);
         float px = x + 13.0F * s + ImGui.calcTextSizeX(v.player) + 5.0F * s;
         if (count > 1) {
            dl.addText(px, ty, abgr(repeat ? WARN : TEXT_DIM), "x" + count);
         }

         String time = v.shortTime();
         dl.addText(x + width - ImGui.calcTextSizeX(time), ty, abgr(TEXT_FAINT), time);
         float ly = ty + lineH + 4.0F * s;
         float cw = this.chip(dl, x + 13.0F * s, ly - 1.0F * s, v.category.label, v.category.color, s);
         dl.addText(x + 13.0F * s + cw + 5.0F * s, ly, abgr(TEXT_DIM), clip(word, width - cw - 20.0F * s));
      } else {
         float ty = y + (h - lineH) * 0.5F;
         dl.addCircleFilled(x + 5.0F * s, y + h * 0.5F, 3.5F * s, abgr(dot));
         String time = v.shortTime();
         dl.addText(x + 16.0F * s, ty, abgr(TEXT_FAINT), time);
         float px = x + 16.0F * s + Math.max(ImGui.calcTextSizeX("00:00:00"), ImGui.calcTextSizeX(time)) + 12.0F * s;
         dl.addText(px, ty, abgr(ink), v.player);
         float bx = px + ImGui.calcTextSizeX(v.player) + 6.0F * s;
         float chipY = y + (h - chipHeight(s)) * 0.5F;
         if (count > 1) {
            bx += this.chip(dl, bx, chipY, repeat ? "x" + count + " repeat" : "x" + count, repeat ? WARN : TEXT_DIM, s) + 6.0F * s;
         }

         float catX = Math.max(bx, x + width * 0.42F);
         float cw = this.chip(dl, catX, chipY, v.category.label, v.category.color, s);
         float wx = catX + cw + 8.0F * s;
         float room = x + width - buttonsW - sp - wx - 6.0F * s;
         if (room > 20.0F * s) {
            dl.addText(wx, ty, abgr(open ? TEXT_DIM : TEXT_FAINT), clip(word, room));
         }

         // Inline actions on the right.
         float by = y + (h - ImGui.getFrameHeight()) * 0.5F;
         ImGui.setCursorScreenPos(x + width - buttonsW, by);
         boolean copied = this.flashing("row" + v.id);
         if (ImGui.button((copied ? "Done!" : copyLabel) + "##copy", copyW, 0.0F)) {
            StaffHelperModule.copy(this.module.command(v));
            this.flash("row" + v.id);
         }

         if (ImGui.isItemHovered()) {
            ImGui.setTooltip("Copy: " + this.module.command(v));
         }

         ImGui.sameLine();
         if (ImGui.button(doneLabel + "##done", doneW, 0.0F)) {
            v.status = v.status == Violation.Status.HANDLED ? Violation.Status.OPEN : Violation.Status.HANDLED;
            this.module.store.changed();
         }

         ImGui.sameLine();
         if (ImGui.button(fpLabel + "##fp", fpW, 0.0F)) {
            v.status = v.status == Violation.Status.FALSE_POSITIVE ? Violation.Status.OPEN : Violation.Status.FALSE_POSITIVE;
            this.module.store.changed();
         }

         if (ImGui.isItemHovered()) {
            ImGui.setTooltip(v.status == Violation.Status.FALSE_POSITIVE ? "Undo false positive" : "Dismiss as a false positive");
         }
      }

      dl.addLine(x, y + h - 0.5F, x + width, y + h - 0.5F, abgr(DIVIDER));
      ImGui.setCursorScreenPos(x, y + h);
      ImGui.dummy(0.0F, 0.0F);
      ImGui.setCursorScreenPos(x, y + h);
   }

   /** Newest first, filtered by the search text, category, scope and the hide-handled switch. Rebuilt only when something changed. */
   private List<Violation> filtered() {
      String query = this.search.get().strip().toLowerCase(Locale.ROOT);
      String state = this.module.store.version() + "|" + query + "|" + this.categoryFilter + "|" + this.scope + "|" + this.hideHandled;
      if (!state.equals(this.filterState)) {
         this.filterState = state;
         List<Violation> out = new ArrayList<>();
         List<Violation> all = this.module.store.all();
         for (int i = all.size() - 1; i >= 0; i--) {
            Violation v = all.get(i);
            if (this.hideHandled && !v.open()
               || THIS_SESSION.equals(this.scope) && !v.session
               || !ALL_CATEGORIES.equals(this.categoryFilter) && !v.category.label.equals(this.categoryFilter)) {
               continue;
            }

            if (!query.isEmpty()
               && !v.player.toLowerCase(Locale.ROOT).contains(query)
               && !v.word.toLowerCase(Locale.ROOT).contains(query)
               && !StaffMatcher.leet(v.word).contains(StaffMatcher.leet(query))) {
               continue;
            }

            out.add(v);
         }

         this.filtered = out;
      }

      return this.filtered;
   }

   // ---- HUD counter ----

   boolean hudVisible() {
      Minecraft mc = Minecraft.getInstance();
      return mc.level != null && !Mc.hudHidden() && (Mc.screen() == null || Mc.screen() instanceof ChatScreen);
   }

   /** A small pill with the number of unhandled violations, in the chosen screen corner. */
   void renderHudCounter() {
      if (!this.module.hasHudWork()) {
         return;
      }

      int n = this.unhandled();
      float s = ImGuiManager.getInstance().uiScale();
      ImDrawList dl = ImGui.getBackgroundDrawList();
      String text = n + (n == 1 ? " violation" : " violations");
      float tw = ImGui.calcTextSizeX(text);
      float h = 22.0F * s;
      float w = tw + 30.0F * s;
      float margin = 8.0F * s;
      float sw = ImGui.getIO().getDisplaySizeX();
      float sh = ImGui.getIO().getDisplaySizeY();
      String corner = this.module.counterPosition();
      float x = corner.endsWith("Right") ? sw - w - margin : margin;
      float y = corner.startsWith("Bottom") ? sh - h - margin - (corner.equals("Bottom Left") ? 40.0F * s : 0.0F) : margin;
      dl.addRectFilled(x, y, x + w, y + h, abgr(0xD0141216), h * 0.5F);
      dl.addRect(x, y, x + w, y + h, abgr(0x40FF5C6C), h * 0.5F, 0, 1.0F);
      float pulse = 0.65F + 0.35F * (float)Math.sin(System.currentTimeMillis() / 260.0);
      dl.addCircleFilled(x + 12.0F * s, y + h * 0.5F, 4.0F * s, withAlpha(abgr(0xFFFF5C6C), pulse));
      dl.addText(x + 22.0F * s, y + (h - ImGui.getTextLineHeight()) * 0.5F, abgr(TEXT), text);
   }

   // ---- drawing helpers ----

   private void smallLabel(ImDrawList dl, float x, String text, float s) {
      ImFont small = ImGuiManager.getInstance().smallFont();
      dl.addText(small, Math.round(11.0F * s), x, ImGui.getCursorScreenPosY(), abgr(TEXT_FAINT), text);
   }

   private void wrapped(String text, float width, int argb) {
      ImGui.pushStyleColor(ImGuiCol.Text, abgr(argb));
      ImGui.pushTextWrapPos(ImGui.getCursorPosX() + width);
      ImGui.textWrapped(text.replace("%", "%%"));
      ImGui.popTextWrapPos();
      ImGui.popStyleColor();
   }

   private static float chipHeight(float s) {
      return ImGui.getTextLineHeight() + 4.0F * s;
   }

   private static float chipWidth(String text, float s) {
      return ImGui.calcTextSizeX(text) + 14.0F * s;
   }

   /** A rounded tag: tinted fill, coloured text. Returns its width. */
   private float chip(ImDrawList dl, float x, float y, String text, int argb, float s) {
      float w = chipWidth(text, s);
      float h = chipHeight(s);
      dl.addRectFilled(x, y, x + w, y + h, withAlpha(abgr(argb), 0.18F), h * 0.5F);
      dl.addText(x + 7.0F * s, y + 2.0F * s, abgr(argb), text);
      return w;
   }

   private static String clip(String text, float width) {
      if (ImGui.calcTextSizeX(text) <= width) {
         return text;
      }

      String cut = text;
      while (cut.length() > 1 && ImGui.calcTextSizeX(cut + "...") > width) {
         cut = cut.substring(0, cut.length() - 1);
      }

      return cut + "...";
   }

   private static int abgr(int argb) {
      return argb & 0xFF00FF00 | argb >> 16 & 0xFF | (argb & 0xFF) << 16;
   }

   private static int withAlpha(int abgr, float alpha) {
      return abgr & 0xFFFFFF | Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F) << 24;
   }
}
