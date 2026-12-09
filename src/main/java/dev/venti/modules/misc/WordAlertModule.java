package dev.venti.modules.misc;

import com.mojang.authlib.GameProfile;
import dev.venti.config.BooleanSetting;
import dev.venti.config.NumberSetting;
import dev.venti.config.StringListSetting;
import dev.venti.config.StringSetting;
import dev.venti.module.Modules;
import dev.venti.modules.hud.PopupModule;
import dev.venti.util.SafeChat;
import java.util.Locale;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.PlayerChatMessage;

public final class WordAlertModule extends PopupModule {
   private static final String[] SEPARATORS = {": ", " » ", "» ", " > ", "> ", " >> ", " | "};
   private final StringListSetting words = this.add("words", new StringListSetting("Words", "giveaway", "trade", "event"));
   private final BooleanSetting wholeWords = this.add("whole-words", new BooleanSetting("Whole Words Only", true));
   private final BooleanSetting ignoreSelf = this.add("ignore-self", new BooleanSetting("Ignore My Messages", true));
   private final BooleanSetting chatLine = this.add("chat-line", new BooleanSetting("Chat Message", true));
   private final NumberSetting cooldown = this.add("cooldown", new NumberSetting("Cooldown (s)", 3.0F, 0.0F, 30.0F).step(0.5F));
   private final StringSetting titleText = this.add("popup-title", new StringSetting("Title Text", "{word} spotted"));
   private final StringSetting subtitle = this.add("popup-subtitle", new StringSetting("Subtitle", "{player} said it in chat"));
   private long lastShown;

   public WordAlertModule() {
      super("word-alert", "Word Alert", "Shows a popup and plays a ding when a chat message contains one of your words.", 0xFFFFB547, 0xFFFF6B9A, 0xFFFFD27A, "Ding");
      this.group("Word Alert/Words", this.words, this.wholeWords, this.ignoreSelf);
      this.group("Word Alert/Alert", this.chatLine, this.cooldown);
      this.group("Word Alert/Popup Text", this.titleText, this.subtitle);
      this.groupPopupSettings();
      ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, timestamp) -> {
         WordAlertModule m = Modules.get(WordAlertModule.class);
         if (m != null && m.isEnabled()) {
            SafeChat.run("Word Alert", () -> m.onChat(message, signed, sender));
         }
      });
      ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
         WordAlertModule m = Modules.get(WordAlertModule.class);
         if (m != null && m.isEnabled() && !overlay) {
            SafeChat.run("Word Alert", () -> m.onGame(message));
         }
      });
   }

   @Override
   protected void preview() {
      this.lastShown = 0L;
      this.show(this.words.get().stream().filter(w -> !w.isBlank()).findFirst().orElse("trade").strip(), "Steve");
   }

   private void onChat(Component message, PlayerChatMessage signed, GameProfile sender) {
      if (sender == null) {
         this.onGame(message);
         return;
      }

      if (this.ignoreSelf.get() && sender.name().equalsIgnoreCase(me())) {
         return;
      }

      String body = signed != null ? signed.signedContent() : message.getString();
      String word = this.find(body);
      if (word != null) {
         this.show(word, sender.name());
      }
   }

   private void onGame(Component message) {
      String text = message.getString();
      String body = text;
      String sender = null;
      int split = -1;
      int length = 0;
      for (String separator : SEPARATORS) {
         int at = text.indexOf(separator);
         if (at > 0 && at <= 80 && (split < 0 || at < split)) {
            split = at;
            length = separator.length();
         }
      }

      if (split >= 0) {
         String prefix = text.substring(0, split);
         body = text.substring(split + length);
         sender = senderIn(prefix);
         String me = me();
         if (this.ignoreSelf.get() && me != null && (sender != null ? sender.equalsIgnoreCase(me) : prefix.toLowerCase(Locale.ROOT).contains(me.toLowerCase(Locale.ROOT)))) {
            return;
         }
      }

      String word = this.find(body);
      if (word != null) {
         this.show(word, sender != null ? sender : "Someone");
      }
   }

   private String find(String body) {
      String lower = body.toLowerCase(Locale.ROOT);
      for (String entry : this.words.get()) {
         String word = entry.strip();
         if (word.isEmpty()) {
            continue;
         }

         String target = word.toLowerCase(Locale.ROOT);
         boolean hit = this.wholeWords.get()
            ? Pattern.compile("(?<![\\p{L}\\p{N}_])" + Pattern.quote(target) + "(?![\\p{L}\\p{N}_])").matcher(lower).find()
            : lower.contains(target);
         if (hit) {
            return word;
         }
      }

      return null;
   }

   private void show(String word, String sender) {
      long now = System.currentTimeMillis();
      if (now - this.lastShown < this.cooldown.get() * 1000.0F) {
         return;
      }

      this.lastShown = now;
      String head = this.titleText.get().isBlank() ? "{word} spotted" : this.titleText.get();
      head = head.replace("{word}", capitalize(word)).replace("{player}", sender);
      MutableComponent sub = null;
      if (!this.subtitle.get().isBlank()) {
         sub = this.template(this.subtitle.get().replace("{word}", word), "{player}", sender);
      }

      this.popup(this.title(head), sub, 1.2F);
      if (this.chatLine.get()) {
         this.chat(Component.literal(sender + " said \"" + word + "\""));
      }
   }

   private static String senderIn(String prefix) {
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

   private static String me() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         return mc.player.getGameProfile().name();
      }

      return mc.getUser() != null ? mc.getUser().getName() : null;
   }

   private static String capitalize(String word) {
      return word.isEmpty() ? word : Character.toUpperCase(word.charAt(0)) + word.substring(1);
   }
}
