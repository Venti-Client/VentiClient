package dev.venti.modules.friends;

import dev.venti.util.VentiRanks;
import imgui.ImDrawList;
import imgui.ImGui;
import imgui.flag.ImGuiCol;
import imgui.flag.ImGuiColorEditFlags;
import imgui.flag.ImGuiInputTextFlags;
import imgui.type.ImString;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
final class RankEditor {
   static final int MAX_STOPS = 8;
   private final String titlePrefix;
   private final String playerHint;
   private final ImString newRank = new ImString(24);
   private final ImString newPlayer = new ImString(36);
   private int newPlayerRank;
   List<VentiRanks.Rank> ranks;
   List<VentiRanks.Holder> holders;
   boolean dirty;
   String status = "";

   RankEditor(String titlePrefix, String playerHint) {
      this.titlePrefix = titlePrefix;
      this.playerHint = playerHint;
   }

   void load(List<VentiRanks.Rank> ranks, List<VentiRanks.Holder> holders) {
      this.ranks = ranks;
      this.holders = holders;
      this.dirty = false;
   }

   boolean loaded() {
      return this.ranks != null;
   }

   void ranksSection(float x0, float width, float scale) {
      ImGui.setCursorPosX(x0);
      ImGui.textDisabled("RANKS");
      if (this.ranks.isEmpty()) {
         ImGui.setCursorPosX(x0);
         ImGui.textDisabled("No ranks yet. Type a name below and press Add rank.");
      }

      VentiRanks.Rank remove = null;
      for (int i = 0; i < this.ranks.size(); i++) {
         VentiRanks.Rank rank = this.ranks.get(i);
         ImGui.pushID("rank" + i);
         ImGui.setCursorPosX(x0);
         ImGui.pushStyleColor(ImGuiCol.Header, 0x22FFFFFF);
         ImGui.pushStyleColor(ImGuiCol.HeaderHovered, 0x40FF4D7A);
         ImGui.pushStyleColor(ImGuiCol.HeaderActive, 0x60FF4D7A);
         boolean open = ImGui.collapsingHeader("##head", 0);
         ImGui.popStyleColor(3);
         ImGui.sameLine();
         preview(rank, scale);
         ImGui.sameLine();
         int n = this.count(rank.id);
         ImGui.textDisabled(rank.id + "  ·  " + n + " player" + (n == 1 ? "" : "s"));
         if (open) {
            ImGui.indent(14.0F * scale);
            ImGui.setNextItemWidth(Math.min(260.0F * scale, width * 0.5F));
            ImString label = new ImString(rank.label, 32);
            if (ImGui.inputText("Tag text", label)) {
               rank.label = label.get();
               this.dirty = true;
            }

            ImGui.setNextItemWidth(Math.min(260.0F * scale, width * 0.5F));
            ImString title = new ImString(rank.title, 64);
            if (ImGui.inputText("Hover text", title)) {
               rank.title = title.get();
               this.dirty = true;
            }

            if (ImGui.checkbox("Bold", rank.bold)) {
               rank.bold = !rank.bold;
               this.dirty = true;
            }

            ImGui.alignTextToFramePadding();
            ImGui.text("Gradient");
            int drop = -1;
            for (int j = 0; j < rank.colors.size(); j++) {
               ImGui.sameLine();
               ImGui.pushID(j);
               int c = rank.colors.get(j);
               float[] rgb = {(c >> 16 & 0xFF) / 255.0F, (c >> 8 & 0xFF) / 255.0F, (c & 0xFF) / 255.0F};
               if (ImGui.colorEdit3("##stop", rgb, ImGuiColorEditFlags.NoInputs)) {
                  rank.colors.set(j, Math.round(rgb[0] * 255.0F) << 16 | Math.round(rgb[1] * 255.0F) << 8 | Math.round(rgb[2] * 255.0F));
                  this.dirty = true;
               }

               if (ImGui.beginPopupContextItem("##stopmenu")) {
                  if (rank.colors.size() > 1 && ImGui.menuItem("Remove this color")) {
                     drop = j;
                  }

                  ImGui.endPopup();
               }

               ImGui.popID();
            }

            if (drop >= 0) {
               rank.colors.remove(drop);
               this.dirty = true;
            }

            if (rank.colors.size() < MAX_STOPS) {
               ImGui.sameLine();
               if (ImGui.smallButton("+ Color")) {
                  rank.colors.add(rank.colors.get(rank.colors.size() - 1));
                  this.dirty = true;
               }
            }

            if (rank.colors.size() > 1) {
               ImGui.sameLine();
               if (ImGui.smallButton("- Color")) {
                  rank.colors.remove(rank.colors.size() - 1);
                  this.dirty = true;
               }
            }

            ImGui.textDisabled("Right-click a color to remove it. Colors blend left to right across the tag.");
            if (ImGui.button("Delete rank")) {
               remove = rank;
            }

            ImGui.unindent(14.0F * scale);
            ImGui.dummy(0.0F, 4.0F * scale);
         }

         ImGui.popID();
      }

      if (remove != null) {
         this.ranks.remove(remove);
         this.dirty = true;
      }

      ImGui.setCursorPosX(x0);
      ImGui.setNextItemWidth(Math.min(200.0F * scale, width * 0.4F));
      boolean add = ImGui.inputTextWithHint("##newrank", "New rank name", this.newRank, ImGuiInputTextFlags.EnterReturnsTrue);
      ImGui.sameLine();
      if (ImGui.button("Add rank") || add) {
         this.addRank(this.newRank.get().strip());
      }
   }

   void playersSection(float x0, float width, float scale, boolean busy, BiConsumer<String, String> give) {
      ImGui.setCursorPosX(x0);
      ImGui.textDisabled("PLAYERS");
      VentiRanks.Holder drop = null;
      String[] names = this.rankIds();
      for (int i = 0; i < this.holders.size(); i++) {
         VentiRanks.Holder h = this.holders.get(i);
         ImGui.pushID("holder" + i);
         ImGui.setCursorPosX(x0);
         ImGui.alignTextToFramePadding();
         VentiRanks.Rank rank = this.find(h.rank);
         if (rank != null) {
            preview(rank, scale);
            ImGui.sameLine();
         }

         ImGui.text(h.name != null ? h.name : h.key);
         if (ImGui.isItemHovered()) {
            ImGui.setTooltip(h.key);
         }

         ImGui.sameLine();
         ImGui.setCursorPosX(x0 + width - 260.0F * scale);
         ImGui.setNextItemWidth(150.0F * scale);
         if (ImGui.beginCombo("##rank", h.rank)) {
            for (String id : names) {
               if (ImGui.selectable(id, id.equals(h.rank))) {
                  h.rank = id;
                  this.dirty = true;
               }
            }

            ImGui.endCombo();
         }

         ImGui.sameLine();
         if (ImGui.button("Remove")) {
            drop = h;
         }

         ImGui.popID();
      }

      if (drop != null) {
         this.holders.remove(drop);
         this.dirty = true;
      }

      ImGui.setCursorPosX(x0);
      ImGui.setNextItemWidth(Math.min(200.0F * scale, width * 0.4F));
      boolean submit = ImGui.inputTextWithHint("##newplayer", this.playerHint, this.newPlayer, ImGuiInputTextFlags.EnterReturnsTrue);
      ImGui.sameLine();
      ImGui.setNextItemWidth(130.0F * scale);
      if (names.length > 0) {
         this.newPlayerRank = Math.min(this.newPlayerRank, names.length - 1);
         if (ImGui.beginCombo("##giverank", names[this.newPlayerRank])) {
            for (int i = 0; i < names.length; i++) {
               if (ImGui.selectable(names[i], i == this.newPlayerRank)) {
                  this.newPlayerRank = i;
               }
            }

            ImGui.endCombo();
         }

         ImGui.sameLine();
         if ((ImGui.button("Give rank") || submit) && !busy) {
            String who = this.newPlayer.get().strip();
            if (who.isEmpty()) {
               this.status = "Type a player name first.";
            } else {
               give.accept(who, names[this.newPlayerRank]);
            }
         }
      } else {
         ImGui.textDisabled("Add a rank first.");
      }
   }

   void status(float x0) {
      if (!this.status.isEmpty()) {
         ImGui.setCursorPosX(x0);
         ImGui.textWrapped(this.status);
      }
   }

   int count(String id) {
      int n = 0;
      for (VentiRanks.Holder h : this.holders) {
         if (h.rank.equals(id)) {
            n++;
         }
      }

      return n;
   }

   VentiRanks.Rank find(String id) {
      for (VentiRanks.Rank r : this.ranks) {
         if (r.id.equals(id)) {
            return r;
         }
      }

      return null;
   }

   String[] rankIds() {
      String[] out = new String[this.ranks.size()];
      for (int i = 0; i < out.length; i++) {
         out[i] = this.ranks.get(i).id;
      }

      return out;
   }

   private void addRank(String name) {
      String id = rankId(name);
      if (id.isEmpty()) {
         this.status = "Type a rank name first.";
         return;
      }

      if (this.find(id) != null) {
         this.status = "There's already a rank called " + id + ".";
         return;
      }

      String label = name.toUpperCase(Locale.ROOT);
      this.ranks.add(new VentiRanks.Rank(id, label, List.of(0x7A4DFF, 0xD06BFF), true, (this.titlePrefix + name).strip()));
      this.newRank.set("");
      this.dirty = true;
      this.status = "Added " + label + ". Open it to pick its colors.";
   }

   static String rankId(String name) {
      return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
   }

   String put(String key, String name, String rank) {
      this.newPlayer.set("");
      this.dirty = true;
      return putHolder(this.holders, key, name, rank);
   }

   static String putHolder(List<VentiRanks.Holder> holders, String key, String name, String rank) {
      String shown = name != null ? name : key;
      for (VentiRanks.Holder h : holders) {
         if (h.key.equals(key)) {
            h.rank = rank;
            if (name != null) {
               h.name = name;
            }

            return "Changed " + shown + " to " + rank + ".";
         }
      }

      holders.add(new VentiRanks.Holder(key, name, rank));
      return "Gave " + shown + " the " + rank + " rank.";
   }

   static VentiRanks.Holder removeHolder(List<VentiRanks.Holder> holders, String who) {
      String key = VentiRanks.normalizeKey(who);
      for (VentiRanks.Holder h : holders) {
         if (h.key.equals(key) || h.name != null && h.name.equalsIgnoreCase(key)) {
            holders.remove(h);
            return h;
         }
      }

      return null;
   }

   static void preview(VentiRanks.Rank rank, float scale) {
      ImDrawList dl = ImGui.getWindowDrawList();
      float x = ImGui.getCursorScreenPosX();
      float y = ImGui.getCursorScreenPosY() + ImGui.getStyle().getFramePaddingY();
      String label = rank.label.isEmpty() ? " " : rank.label;
      float w = ImGui.calcTextSize(label).x + (rank.bold ? 1.0F : 0.0F);
      int n = label.length();
      float cx = x;
      for (int i = 0; i < n; i++) {
         String ch = String.valueOf(label.charAt(i));
         int rgb = rank.colorAt(n < 2 ? 0.0F : i / (float)(n - 1));
         int col = 0xFF000000 | (rgb & 0xFF) << 16 | (rgb >> 8 & 0xFF) << 8 | rgb >> 16 & 0xFF;
         dl.addText(cx, y, col, ch);
         if (rank.bold) {
            dl.addText(cx + 1.0F, y, col, ch);
         }

         cx += ImGui.calcTextSize(ch).x;
      }

      ImGui.dummy(Math.max(w, 1.0F), ImGui.getFrameHeight());
   }
}
