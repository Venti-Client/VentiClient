package dev.venti.modules.friends;

import dev.venti.config.BooleanSetting;
import dev.venti.gui.CustomPage;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.util.VentiRanks;
import imgui.ImGui;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;

@Environment(EnvType.CLIENT)
public final class VentiRanksModule extends Module implements CustomPage {
   private final BooleanSetting whispers = this.add("show-whispers", new BooleanSetting("Show in Whispers", true));
   private final BooleanSetting chat = this.add("show-chat", new BooleanSetting("Show in Chat", true));
   private final BooleanSetting nametags = this.add("show-nametags", new BooleanSetting("Show on Nametags", true));
   private final BooleanSetting tab = this.add("show-tab", new BooleanSetting("Show in Tab List", true));
   private final BooleanSetting self = this.add("show-self", new BooleanSetting("Show My Own Rank", true));
   private final BooleanSetting replace = this.add("replace-server-rank", new BooleanSetting("Replace Server Rank", false));
   private final RankEditor editor = new RankEditor("Venti Client ", "Player name or UUID");
   private boolean busy;

   public VentiRanksModule() {
      super(
         "venti-ranks",
         "Venti Ranks",
         "Shows Venti Client rank tags (like OWNER) in front of names in whispers, chat, nametags and the tab list. The owner can create ranks and give them to players here.",
         ModuleCategory.MISC,
         true
      );
      this.group("Venti Ranks/Where", this.whispers, this.chat, this.nametags, this.tab);
      this.group("Venti Ranks/Display", this.self, this.replace);
      RankDisplay.register();
   }

   public static VentiRanksModule get() {
      return Modules.get(VentiRanksModule.class);
   }

   public static boolean showTags() {
      VentiRanksModule m = get();
      return m == null || m.isEnabled();
   }

   public boolean shows(RankDisplay.Where where) {
      return switch (where) {
         case WHISPER -> this.whispers.get();
         case CHAT -> this.chat.get();
         case NAMETAG -> this.nametags.get();
         case TAB -> this.tab.get();
      };
   }

   public boolean showSelf() {
      return this.self.get();
   }

   public boolean replaceServerRank() {
      return this.isEnabled() && this.replace.get();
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
         ImGui.textWrapped("Ranks are given by the Venti Client owner. When this is on, their tags show in front of names in whispers, chat, nametags and the tab list.");
         ImGui.dummy(0.0F, 6.0F * scale);
         for (VentiRanks.Rank rank : VentiRanks.ranks()) {
            ImGui.setCursorPosX(x0);
            RankEditor.preview(rank, scale);
            ImGui.sameLine();
            ImGui.textDisabled(rank.title);
         }

         ImGui.dummy(0.0F, 6.0F * scale);
         return;
      }

      if (!this.editor.loaded()) {
         this.reload();
      }

      this.editor.ranksSection(x0, width, scale);
      ImGui.dummy(0.0F, 10.0F * scale);
      this.editor.playersSection(x0, width, scale, this.busy, this::give);
      ImGui.dummy(0.0F, 10.0F * scale);
      ImGui.setCursorPosX(x0);
      if (ImGui.button(this.editor.dirty ? "Save changes" : "Saved")) {
         VentiRanks.save(this.editor.ranks, this.editor.holders);
         this.editor.dirty = false;
         this.editor.status = "Saved. You see the new tags now; others see them once ranks.json on GitHub is updated.";
      }

      ImGui.sameLine();
      if (ImGui.button("Copy ranks.json")) {
         ImGui.setClipboardText(VentiRanks.json(this.editor.ranks, this.editor.holders));
         this.editor.status = "Copied. Put it in ranks.json in the VentiClient repo so every Venti user gets it.";
      }

      ImGui.sameLine();
      if (ImGui.button("Undo changes")) {
         this.reload();
         this.editor.status = "";
      }

      if (VentiRanks.hasLocal()) {
         ImGui.sameLine();
         if (ImGui.button("Use published list")) {
            VentiRanks.dropLocal();
            this.reload();
            this.editor.status = "Using the ranks from GitHub again.";
         }
      }

      this.editor.status(x0);
      ImGui.dummy(0.0F, 8.0F * scale);
   }

   private void reload() {
      this.editor.load(VentiRanks.ranks(), VentiRanks.holders());
   }

   private void give(String who, String rank) {
      String key = VentiRanks.normalizeKey(who);
      if (VentiRanks.isUuid(key)) {
         this.editor.status = this.editor.put(key, null, rank) + " Press Save changes.";
         return;
      }

      this.busy = true;
      this.editor.status = "Looking up " + who + "...";
      VentiRanks.lookup(who).thenAccept(found -> Minecraft.getInstance().execute(() -> {
         this.busy = false;
         if (found == null) {
            this.editor.status = "Couldn't find a Minecraft account called " + who + ".";
         } else {
            this.editor.status = this.editor.put(found[0], found[1], rank) + " Press Save changes.";
         }
      }));
   }

   public String giveNow(String key, String name, String rank) {
      List<VentiRanks.Rank> ranks = VentiRanks.ranks();
      List<VentiRanks.Holder> holders = VentiRanks.holders();
      String result = RankEditor.putHolder(holders, key, name, rank);
      VentiRanks.save(ranks, holders);
      if (this.editor.loaded()) {
         if (this.editor.dirty) {
            RankEditor.putHolder(this.editor.holders, key, name, rank);
         } else {
            this.reload();
         }
      }

      return result;
   }

   public VentiRanks.Holder removeNow(String who) {
      List<VentiRanks.Rank> ranks = VentiRanks.ranks();
      List<VentiRanks.Holder> holders = VentiRanks.holders();
      VentiRanks.Holder removed = RankEditor.removeHolder(holders, who);
      if (removed == null) {
         return null;
      }

      VentiRanks.save(ranks, holders);
      if (this.editor.loaded()) {
         if (this.editor.dirty) {
            RankEditor.removeHolder(this.editor.holders, removed.key);
         } else {
            this.reload();
         }
      }

      return removed;
   }

   public String publishJson() {
      return this.editor.loaded() && this.editor.dirty ? VentiRanks.json(this.editor.ranks, this.editor.holders) : VentiRanks.json(VentiRanks.ranks(), VentiRanks.holders());
   }
}
