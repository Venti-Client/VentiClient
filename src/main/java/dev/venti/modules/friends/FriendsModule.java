package dev.venti.modules.friends;

import dev.venti.config.BooleanSetting;
import dev.venti.gui.CustomPage;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.modules.glow.PlayerGlowModule;
import imgui.ImGui;
import imgui.flag.ImGuiInputTextFlags;
import imgui.type.ImString;
import java.util.List;

/**
 * Friends: a saved list of players other modules treat as friends (Player Glow's friend colour, a star on the Venti
 * nametag). Managed here or with the "-friend" chat command. Turning the module off keeps the list but stops
 * every module from treating anyone as a friend.
 */
public final class FriendsModule extends Module implements CustomPage {
   private static final long CONFIRM_NANOS = 5_000_000_000L;
   private static final int GREEN = 0xFF7DE35B;
   private static FriendsModule instance;
   private final BooleanSetting nametagStar = this.add("nametag-star", new BooleanSetting("Nametag Star", true));
   private final ImString addBuffer = new ImString(32);
   private String pageMessage = "";
   private long clearArmedAt;
   private int ticks;

   public FriendsModule() {
      super("friends", "Friends", "A friends list other modules use: friend colour in Player Glow, a star on nametags. Use -friend add <name>.", ModuleCategory.MISC, true);
      instance = this;
   }

   /** Whether friend features are on. */
   static boolean on() {
      FriendsModule module = instance;
      return module != null && module.isEnabled();
   }

   /** Whether the Venti nametag should mark friends with a star. */
   public static boolean nametagStar() {
      FriendsModule module = instance;
      return module != null && module.isEnabled() && module.nametagStar.get();
   }

   /** The colour friends are shown in (Player Glow's Friend Color). */
   public static int friendColor() {
      return PlayerGlowModule.friendArgb();
   }

   @Override
   protected void onEnable() {
      Friends.ensureLoaded();
   }

   @Override
   protected void onTick() {
      if (++this.ticks % 40 == 0) {
         Friends.resolveFromTabList();
      }
   }

   @Override
   public void renderPage(float width, float scale, int accent) {
      float startX = ImGui.getCursorPosX();
      List<Friends.Entry> all = Friends.all();
      ImGui.setCursorPosX(startX);
      ImGui.textDisabled(all.isEmpty() ? "No friends yet." : all.size() == 1 ? "1 friend" : all.size() + " friends");

      // Add box: Enter or the Add button.
      float addW = ImGui.calcTextSize("Add").x + ImGui.getStyle().getFramePaddingX() * 2.0F + 12.0F * scale;
      float spacing = ImGui.getStyle().getItemSpacingX();
      ImGui.setCursorPosX(startX);
      ImGui.setNextItemWidth(Math.max(60.0F * scale, width - addW - spacing));
      boolean submit = ImGui.inputTextWithHint("##friend-add", "Player name", this.addBuffer, ImGuiInputTextFlags.EnterReturnsTrue);
      ImGui.sameLine();
      if (ImGui.button("Add##friend-add-button", addW, 0.0F)) {
         submit = true;
      }

      if (submit) {
         this.addFromPage(this.addBuffer.get().strip());
      }

      if (!this.pageMessage.isEmpty()) {
         ImGui.setCursorPosX(startX);
         ImGui.textDisabled(this.pageMessage);
      }

      // The list, with a remove button on each row.
      Friends.Entry remove = null;
      float removeW = ImGui.calcTextSize("Remove").x + ImGui.getStyle().getFramePaddingX() * 2.0F;
      for (int i = 0; i < all.size(); i++) {
         Friends.Entry e = all.get(i);
         ImGui.pushID(i);
         ImGui.setCursorPosX(startX);
         ImGui.alignTextToFramePadding();
         ImGui.text(e.name());
         if (Friends.isOnline(e)) {
            ImGui.sameLine();
            ImGui.textColored(GREEN, "online");
         }

         ImGui.sameLine();
         ImGui.setCursorPosX(startX + width - removeW);
         if (ImGui.button("Remove", removeW, 0.0F)) {
            remove = e;
         }

         ImGui.popID();
      }

      if (remove != null) {
         Friends.remove(remove.name());
         this.pageMessage = "Removed " + remove.name() + ".";
      }

      // Players online now who are not friends yet: one click adds them.
      List<String> online = Friends.onlineNames();
      online.removeIf(Friends::isFriendName);
      if (!online.isEmpty()) {
         ImGui.dummy(0.0F, 4.0F * scale);
         ImGui.setCursorPosX(startX);
         ImGui.textDisabled("Online now");
         int shown = Math.min(online.size(), 24);
         for (int i = 0; i < shown; i++) {
            String name = online.get(i);
            ImGui.pushID("online-" + i);
            ImGui.setCursorPosX(startX);
            ImGui.alignTextToFramePadding();
            ImGui.text(name);
            ImGui.sameLine();
            float plusW = ImGui.calcTextSize("+ Friend").x + ImGui.getStyle().getFramePaddingX() * 2.0F;
            ImGui.setCursorPosX(startX + width - plusW);
            if (ImGui.button("+ Friend", plusW, 0.0F)) {
               this.addFromPage(name);
            }

            ImGui.popID();
         }
      }

      if (!all.isEmpty()) {
         ImGui.dummy(0.0F, 4.0F * scale);
         ImGui.setCursorPosX(startX);
         boolean armed = System.nanoTime() - this.clearArmedAt < CONFIRM_NANOS;
         if (ImGui.button(armed ? "Click again to clear all" : "Clear all", width, 0.0F)) {
            if (armed) {
               int n = Friends.clear();
               this.clearArmedAt = 0L;
               this.pageMessage = "Cleared " + n + (n == 1 ? " friend." : " friends.");
            } else {
               this.clearArmedAt = System.nanoTime();
            }
         }
      }
   }

   private void addFromPage(String name) {
      if (!Friends.validName(name)) {
         this.pageMessage = name.isEmpty() ? "" : "\"" + name + "\" isn't a valid player name.";
         return;
      }

      Friends.Entry added = Friends.add(name);
      this.pageMessage = added == null ? name + " is already a friend." : "Added " + added.name() + ".";
      this.addBuffer.set("");
   }
}
