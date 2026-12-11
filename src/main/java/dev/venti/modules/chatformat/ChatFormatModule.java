package dev.venti.modules.chatformat;

import dev.venti.config.BooleanSetting;
import dev.venti.config.ColorSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.StringSetting;
import dev.venti.gui.CustomPage;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.util.SafeChat;
import dev.venti.util.VentiChat;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;

public final class ChatFormatModule extends Module implements CustomPage {
   private final ModeSetting layout = this.add("layout", new ModeSetting("Whisper Layout", "Arrow", ChatLook.LAYOUTS));
   private final ModeSetting icon = this.add("icon", new ModeSetting("Whisper Icon", "✉", ChatLook.ICONS));
   private final ModeSetting arrow = this.add("arrow", new ModeSetting("Arrow", "→", ChatLook.ARROWS));
   private final ModeSetting separator = this.add("separator", new ModeSetting("Separator", ":", ChatLook.SEPARATORS));
   private final ModeSetting wrap = this.add("wrap", new ModeSetting("Brackets", "None", ChatLook.WRAPS));
   private final ModeSetting names = this.add("names", new ModeSetting("Name Color", "Tinted", ChatLook.NAMES));
   private final ModeSetting rankTags = this.add("rank-tags", new ModeSetting("Rank Tags", "Gradient", ChatLook.RANKS));
   private final BooleanSetting italic = this.add("italic", new BooleanSetting("Italic Whispers", false));
   private final StringSetting partyLabel = this.add("party-label", new StringSetting("Party Label", "◆ Party"));
   private final BooleanSetting partyBold = this.add("party-bold", new BooleanSetting("Bold Party Label", true));
   private final ModeSetting toggleStyle = this.add("toggle-style", new ModeSetting("Toggle Messages", ChatLook.TOGGLES[0], ChatLook.TOGGLES));
   private final ColorSetting textColor = this.add("text-color", new ColorSetting("Text Color", 0xFF000000 | ChatLook.TEXT));
   private final ColorSetting mutedColor = this.add("muted-color", new ColorSetting("Muted Color", 0xFF000000 | VentiChat.MUTED));
   private final BooleanSetting rules = this.add("rules", new BooleanSetting("Format Rules", true));
   private final ChatFormatPage page = new ChatFormatPage(this);
   private int ticks;

   public ChatFormatModule() {
      super(
         "chat-format",
         "Chat Format",
         "Pick a look for every Venti chat line at once (prefix, whispers, party chat, toggle messages), save your own presets, and add rules that restyle or hide other chat lines.",
         ModuleCategory.MISC
      );
      this.arrow.visibleWhen(() -> !this.layout.is("Classic"));
      this.icon.visibleWhen(() -> !this.layout.is("Classic"));
      this.separator.visibleWhen(() -> !this.layout.is("Classic"));
      this.wrap.visibleWhen(() -> this.layout.is("Arrow"));
      this.group("Look/Whispers", this.layout, this.icon, this.arrow, this.separator, this.wrap, this.names, this.rankTags, this.italic);
      this.group("Look/Party & Toggles", this.partyLabel, this.partyBold, this.toggleStyle);
      this.group("Look/Colors", this.textColor, this.mutedColor);
      this.group("Rules/Rules", this.rules);
      ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
         ChatFormatModule m = get();
         return m == null || overlay || !m.rulesOn() || SafeChat.allow("Chat Format", () -> !ChatRules.hides(message));
      });
      ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
         ChatFormatModule m = get();
         return m == null || overlay || !m.rulesOn() ? message : SafeChat.modify("Chat Format", message, () -> ChatRules.restyle(message));
      });
      ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, timestamp) -> {
         ChatFormatModule m = get();
         return m == null || !m.rulesOn() || SafeChat.allow("Chat Format", () -> !ChatRules.hides(message));
      });
   }

   public static ChatFormatModule get() {
      return Modules.get(ChatFormatModule.class);
   }

   @Override
   protected void onEnable() {
      ChatRules.ensureLoaded();
      ChatPresets.scan();
   }

   @Override
   protected void onTick() {
      if (++this.ticks >= 20) {
         this.ticks = 0;
         ChatRules.checkFile();
      }
   }

   boolean rulesOn() {
      return this.isEnabled() && this.rules.get() && ChatRules.active();
   }

   boolean rulesSetting() {
      return this.rules.get();
   }

   @Override
   public void renderPage(float width, float scale, int accent) {
      this.page.render(width, scale, accent);
   }

   @Override
   public boolean pageFirst() {
      return true;
   }

   public String layout() {
      return this.layout.get();
   }

   public String icon() {
      return this.icon.get();
   }

   public String arrow() {
      return this.arrow.get();
   }

   public String separator() {
      return this.separator.get();
   }

   public String wrap() {
      return this.wrap.get();
   }

   public String names() {
      return this.names.get();
   }

   public String rankTags() {
      return this.rankTags.get();
   }

   public boolean italic() {
      return this.italic.get();
   }

   public String partyLabel() {
      return this.partyLabel.get();
   }

   public boolean partyBold() {
      return this.partyBold.get();
   }

   public String toggleStyle() {
      return this.toggleStyle.get();
   }

   public int textColor() {
      return this.textColor.argb() & 0xFFFFFF;
   }

   public int mutedColor() {
      return this.mutedColor.argb() & 0xFFFFFF;
   }
}
