package dev.venti.modules.hud;

import dev.venti.util.SafeChat;
import com.mojang.authlib.GameProfile;
import dev.venti.config.BooleanSetting;
import dev.venti.config.NumberSetting;
import dev.venti.config.StringListSetting;
import dev.venti.config.StringSetting;
import dev.venti.module.Modules;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;

@Environment(EnvType.CLIENT)
public final class MentionsModule extends PopupModule {
   private static final String[] SEPARATORS = {": ", " » ", "» ", " > ", "> ", " >> ", " | "};
   private final BooleanSetting username = this.add("match-username", new BooleanSetting("Match My Username", true));
   private final StringListSetting nicknames = this.add("nicknames", new StringListSetting("Nicknames"));
   private final NumberSetting cooldown = this.add("cooldown", new NumberSetting("Cooldown Seconds", 2.0F, 0.0F, 15.0F).step(0.5F));
   private final StringSetting titleText = this.add("popup-title", new StringSetting("Title Text", "{player} mentioned you"));
   private final StringSetting subtitle = this.add("popup-subtitle", new StringSetting("Subtitle", "Open chat to see what they said"));
   private long lastShown;

   public MentionsModule() {
      super("mentions", "Mentions", "Shows a popup and plays a ding when someone says your name or one of your nicknames in chat.", 0xFFB46BFF, 0xFF6BD8FF, 0xFF8FE3FF, "Ding");
      this.group("Mentions/Mentions", this.username, this.cooldown);
      this.group("Mentions/Nicknames", this.nicknames);
      this.group("Mentions/Popup Text", this.titleText, this.subtitle);
      this.groupPopupSettings();
      ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, timestamp) -> {
         MentionsModule m = Modules.get(MentionsModule.class);
         if (m != null && m.isEnabled()) {
            SafeChat.run("Mentions", () -> m.onChat(message, signed, sender));
         }
      });
      ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
         MentionsModule m = Modules.get(MentionsModule.class);
         if (m != null && m.isEnabled() && !overlay) {
            SafeChat.run("Mentions", () -> m.onGame(message));
         }
      });
   }

   @Override
   protected void preview() {
      this.lastShown = 0L;
      this.show("Steve");
   }

   private void onChat(Component message, PlayerChatMessage signed, GameProfile sender) {
      String me = this.me();
      if (me == null) {
         return;
      }

      if (sender != null) {
         if (sender.name().equalsIgnoreCase(me)) {
            return;
         }

         String body = signed != null ? signed.signedContent() : message.getString();
         if (this.mentions(body, me)) {
            this.show(sender.name());
         }
      } else {
         this.onGame(message);
      }
   }

   private void onGame(Component message) {
      String me = this.me();
      if (me == null) {
         return;
      }

      String text = message.getString();
      int split = -1;
      int length = 0;
      for (String separator : SEPARATORS) {
         int at = text.indexOf(separator);
         if (at > 0 && at <= 80 && (split < 0 || at < split)) {
            split = at;
            length = separator.length();
         }
      }

      if (split < 0) {
         return;
      }

      String prefix = text.substring(0, split);
      String body = text.substring(split + length);
      String sender = this.senderIn(prefix);
      if (sender != null ? sender.equalsIgnoreCase(me) : prefix.toLowerCase(Locale.ROOT).contains(me.toLowerCase(Locale.ROOT))) {
         return;
      }

      if (this.mentions(body, me)) {
         this.show(sender != null ? sender : lastWord(prefix));
      }
   }

   private boolean mentions(String body, String me) {
      String lower = body.toLowerCase(Locale.ROOT);
      for (String term : this.terms(me)) {
         if (lower.contains(term)) {
            return true;
         }
      }

      return false;
   }

   private List<String> terms(String me) {
      List<String> terms = new ArrayList<>();
      if (this.username.get()) {
         terms.add(me.toLowerCase(Locale.ROOT));
      }

      for (String nickname : this.nicknames.get()) {
         String clean = nickname.strip().toLowerCase(Locale.ROOT);
         if (!clean.isEmpty()) {
            terms.add(clean);
         }
      }

      return terms;
   }

   private String senderIn(String prefix) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.getConnection() == null) {
         return null;
      }

      String lower = prefix.toLowerCase(Locale.ROOT);
      String best = null;
      for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
         String name = info.getProfile().name();
         if (lower.contains(name.toLowerCase(Locale.ROOT)) && (best == null || name.length() > best.length())) {
            best = name;
         }
      }

      return best;
   }

   private static String lastWord(String prefix) {
      String[] words = prefix.strip().split("\\s+");
      String word = words.length == 0 ? "" : words[words.length - 1].replaceAll("[^A-Za-z0-9_]", "");
      return word.isEmpty() ? "someone" : word;
   }

   private String me() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         return mc.player.getGameProfile().name();
      }

      return mc.getUser() != null ? mc.getUser().getName() : null;
   }

   private void show(String sender) {
      long now = System.currentTimeMillis();
      if (now - this.lastShown < this.cooldown.get() * 1000.0F) {
         return;
      }

      this.lastShown = now;
      String head = (this.titleText.get().isBlank() ? "{player} mentioned you" : this.titleText.get()).replace("{player}", sender);
      this.popup(this.title(head), this.subtitle.get().isBlank() ? null : this.template(this.subtitle.get(), "{player}", sender), 1.4F);
   }
}
