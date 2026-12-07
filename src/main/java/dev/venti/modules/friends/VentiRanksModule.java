package dev.venti.modules.friends;

import dev.venti.gui.CustomPage;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.util.VentiRanks;
import imgui.ImDrawList;
import imgui.ImGui;
import imgui.flag.ImGuiCol;
import imgui.flag.ImGuiColorEditFlags;
import imgui.flag.ImGuiInputTextFlags;
import imgui.type.ImString;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;

@Environment(EnvType.CLIENT)
public final class VentiRanksModule extends Module implements CustomPage {
   private static final int MAX_STOPS = 8;
   private List<VentiRanks.Rank> ranks;
   private List<VentiRanks.Holder> holders;
   private boolean dirty;
   private String status = "";
   private boolean busy;
   private final ImString newRank = new ImString(24);
   private final ImString newPlayer = new ImString(36);
   private int newPlayerRank;

   public VentiRanksModule() {
      super("venti-ranks", "Venti Ranks", "Shows Venti Client rank tags (like OWNER) next to names in whispers. The owner can create ranks and give them to players here.", ModuleCategory.MISC, true);
   }

   public static boolean showTags() {
      VentiRanksModule m = Modules.get(VentiRanksModule.class);
      return m == null || m.isEnabled();
   }

   @Override
   public boolean pageFirst() {
      return true;
   }

   @Override
   public void renderPage(float width, float scale, int accent) {
      float x0 = ImGui.getCursorPosX();
      if (!VentiRanks.isOwner()) {
         ImGui.setCursorPosX(x0);
         ImGui.textWrapped("Ranks are given by the Venti Client owner. When this is on, their tags show next to names in whispers.");
         ImGui.dummy(0.0F, 6.0F * scale);
         for (VentiRanks.Rank rank : VentiRanks.ranks()) {
            ImGui.setCursorPosX(x0);
            this.preview(rank, scale);
            ImGui.sameLine();
            ImGui.textDisabled(rank.title);
         }

         return;
      }

      if (this.ranks == null) {
         this.reload();
      }

      ImGui.setCursorPosX(x0);
      ImGui.textDisabled("RANKS");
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
         this.preview(rank, scale);
         ImGui.sameLine();
         ImGui.textDisabled(rank.id + "  ·  " + this.count(rank.id) + " player" + (this.count(rank.id) == 1 ? "" : "s"));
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

      ImGui.dummy(0.0F, 10.0F * scale);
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
            this.preview(rank, scale);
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
      boolean give = ImGui.inputTextWithHint("##newplayer", "Player name or UUID", this.newPlayer, ImGuiInputTextFlags.EnterReturnsTrue);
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
         if ((ImGui.button("Give rank") || give) && !this.busy) {
            this.give(this.newPlayer.get().strip(), names[this.newPlayerRank]);
         }
      }

      ImGui.dummy(0.0F, 10.0F * scale);
      ImGui.setCursorPosX(x0);
      if (ImGui.button(this.dirty ? "Save changes" : "Saved")) {
         VentiRanks.save(this.ranks, this.holders);
         this.dirty = false;
         this.status = "Saved. You see the new tags now; others see them once ranks.json on GitHub is updated.";
      }

      ImGui.sameLine();
      if (ImGui.button("Copy ranks.json")) {
         ImGui.setClipboardText(VentiRanks.json(this.ranks, this.holders));
         this.status = "Copied. Put it in ranks.json in the VentiClient repo so every Venti user gets it.";
      }

      ImGui.sameLine();
      if (ImGui.button("Undo changes")) {
         this.reload();
         this.status = "";
      }

      if (VentiRanks.hasLocal()) {
         ImGui.sameLine();
         if (ImGui.button("Use published list")) {
            VentiRanks.dropLocal();
            this.reload();
            this.status = "Using the ranks from GitHub again.";
         }
      }

      if (!this.status.isEmpty()) {
         ImGui.setCursorPosX(x0);
         ImGui.textWrapped(this.status);
      }

      ImGui.dummy(0.0F, 8.0F * scale);
   }

   private void reload() {
      this.ranks = VentiRanks.ranks();
      this.holders = VentiRanks.holders();
      this.dirty = false;
   }

   private int count(String id) {
      int n = 0;
      for (VentiRanks.Holder h : this.holders) {
         if (h.rank.equals(id)) {
            n++;
         }
      }

      return n;
   }

   private VentiRanks.Rank find(String id) {
      for (VentiRanks.Rank r : this.ranks) {
         if (r.id.equals(id)) {
            return r;
         }
      }

      return null;
   }

   private String[] rankIds() {
      String[] out = new String[this.ranks.size()];
      for (int i = 0; i < out.length; i++) {
         out[i] = this.ranks.get(i).id;
      }

      return out;
   }

   private void addRank(String name) {
      String id = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
      if (id.isEmpty()) {
         this.status = "Type a rank name first.";
         return;
      }

      if (this.find(id) != null) {
         this.status = "There's already a rank called " + id + ".";
         return;
      }

      String label = name.toUpperCase(Locale.ROOT);
      this.ranks.add(new VentiRanks.Rank(id, label, List.of(0x7A4DFF, 0xD06BFF), true, "Venti Client " + name));
      this.newRank.set("");
      this.dirty = true;
      this.status = "Added " + label + ". Open it to pick its colors.";
   }

   private void give(String who, String rank) {
      if (who.isEmpty()) {
         this.status = "Type a player name first.";
         return;
      }

      String key = VentiRanks.normalizeKey(who);
      if (VentiRanks.isUuid(key)) {
         this.put(key, null, rank);
         return;
      }

      this.busy = true;
      this.status = "Looking up " + who + "...";
      VentiRanks.lookup(who).thenAccept(found -> Minecraft.getInstance().execute(() -> {
         this.busy = false;
         if (found == null) {
            this.status = "Couldn't find a Minecraft account called " + who + ".";
         } else {
            this.put(found[0], found[1], rank);
         }
      }));
   }

   private void put(String key, String name, String rank) {
      for (VentiRanks.Holder h : this.holders) {
         if (h.key.equals(key)) {
            h.rank = rank;
            if (name != null) {
               h.name = name;
            }

            this.dirty = true;
            this.newPlayer.set("");
            this.status = "Changed " + (name != null ? name : key) + " to " + rank + ". Press Save changes.";
            return;
         }
      }

      this.holders.add(new VentiRanks.Holder(key, name, rank));
      this.dirty = true;
      this.newPlayer.set("");
      this.status = "Gave " + (name != null ? name : key) + " the " + rank + " rank. Press Save changes.";
   }

   private void preview(VentiRanks.Rank rank, float scale) {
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
