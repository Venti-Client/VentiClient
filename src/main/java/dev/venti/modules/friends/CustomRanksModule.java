package dev.venti.modules.friends;

import dev.venti.config.BooleanSetting;
import dev.venti.config.ModeSetting;
import dev.venti.gui.CustomPage;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.util.VentiRanks;
import imgui.ImGui;
import java.util.List;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public final class CustomRanksModule extends Module implements CustomPage {
   public static final String VENTI_FIRST = "Venti First";
   public static final String CUSTOM_FIRST = "Custom First";
   public static final String BOTH = "Both";
   private final BooleanSetting whispers = this.add("show-whispers", new BooleanSetting("Show in Whispers", true));
   private final BooleanSetting chat = this.add("show-chat", new BooleanSetting("Show in Chat", true));
   private final BooleanSetting nametags = this.add("show-nametags", new BooleanSetting("Show on Nametags", true));
   private final BooleanSetting tab = this.add("show-tab", new BooleanSetting("Show in Tab List", true));
   private final ModeSetting priority = this.add("priority", new ModeSetting("If Both Have a Rank", VENTI_FIRST, VENTI_FIRST, CUSTOM_FIRST, BOTH));
   private final RankEditor editor = new RankEditor("", "Player name");

   public CustomRanksModule() {
      super(
         "custom-ranks",
         "Custom Ranks",
         "Make your own rank tags with gradients and give them to any player. Only you see them, in whispers, chat, nametags and the tab list.",
         ModuleCategory.MISC
      );
      this.group("Custom Ranks/Where", this.whispers, this.chat, this.nametags, this.tab);
      this.group("Custom Ranks/Priority", this.priority);
   }

   public static CustomRanksModule get() {
      return Modules.get(CustomRanksModule.class);
   }

   public boolean shows(RankDisplay.Where where) {
      return switch (where) {
         case WHISPER -> this.whispers.get();
         case CHAT -> this.chat.get();
         case NAMETAG -> this.nametags.get();
         case TAB -> this.tab.get();
      };
   }

   public String priority() {
      return this.priority.get();
   }

   @Override
   protected void onEnable() {
      CustomRanks.ensureLoaded();
   }

   @Override
   public boolean pageFirst() {
      return true;
   }

   @Override
   public void renderPage(float width, float scale, int accent) {
      float x0 = ImGui.getCursorPosX();
      if (!this.editor.loaded()) {
         this.reload();
      }

      ImGui.setCursorPosX(x0);
      ImGui.textWrapped("Your own private ranks. Only you can see them; nothing is sent to anyone.");
      ImGui.dummy(0.0F, 6.0F * scale);
      this.editor.ranksSection(x0, width, scale);
      ImGui.dummy(0.0F, 10.0F * scale);
      this.editor.playersSection(x0, width, scale, false, this::give);
      this.editor.status(x0);
      ImGui.dummy(0.0F, 8.0F * scale);
      if (this.editor.dirty && !ImGui.isAnyItemActive()) {
         CustomRanks.save(this.editor.ranks, this.editor.holders);
         this.editor.dirty = false;
      }
   }

   private void reload() {
      this.editor.load(CustomRanks.ranks(), CustomRanks.holders());
   }

   private void give(String who, String rank) {
      if (!Friends.validName(who)) {
         this.editor.status = "\"" + who + "\" isn't a valid player name.";
         return;
      }

      this.editor.status = this.editor.put(who.toLowerCase(Locale.ROOT), who, rank);
   }

   public String giveNow(String name, String rank) {
      if (this.editor.loaded() && this.editor.dirty) {
         CustomRanks.save(this.editor.ranks, this.editor.holders);
         this.editor.dirty = false;
      }

      List<VentiRanks.Rank> ranks = CustomRanks.ranks();
      List<VentiRanks.Holder> holders = CustomRanks.holders();
      String result = RankEditor.putHolder(holders, name.toLowerCase(Locale.ROOT), name, rank);
      CustomRanks.save(ranks, holders);
      this.reload();
      return result;
   }

   public VentiRanks.Holder removeNow(String name) {
      if (this.editor.loaded() && this.editor.dirty) {
         CustomRanks.save(this.editor.ranks, this.editor.holders);
         this.editor.dirty = false;
      }

      List<VentiRanks.Rank> ranks = CustomRanks.ranks();
      List<VentiRanks.Holder> holders = CustomRanks.holders();
      VentiRanks.Holder removed = RankEditor.removeHolder(holders, name);
      if (removed != null) {
         CustomRanks.save(ranks, holders);
         this.reload();
      }

      return removed;
   }
}
