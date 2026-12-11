package dev.venti.modules.misc;

import com.mojang.authlib.GameProfile;
import dev.venti.compat.Mc;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.config.StringListSetting;
import dev.venti.gui.CustomPage;
import dev.venti.gui.Theme;
import dev.venti.imgui.ImGuiManager;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.util.SafeChat;
import dev.venti.util.VentiChat;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import imgui.type.ImString;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.sounds.SoundEvents;

@Environment(EnvType.CLIENT)
public final class WordCounterModule extends Module implements CustomPage {
   private static final String[] SEPARATORS = {": ", " » ", "» ", " > ", "> ", " >> ", " | "};
   private static final int WHITE = 0xFFFFFF;
   private final StringListSetting words = this.add("words", new StringListSetting("Words", "trade", "giveaway"));
   private final BooleanSetting wholeWords = this.add("whole-words", new BooleanSetting("Whole Words Only", true));
   private final BooleanSetting ignoreSelf = this.add("ignore-self", new BooleanSetting("Ignore My Messages", true));
   private final BooleanSetting notify = this.add("notify", new BooleanSetting("Notification", true));
   private final ModeSetting position = this.add("position", new ModeSetting("Position", "Top", "Top", "Bottom"));
   private final NumberSetting scale = this.add("scale", new NumberSetting("Scale", 1.0F, 0.6F, 2.0F).step(0.05F));
   private final NumberSetting duration = this.add("duration", new NumberSetting("Duration (s)", 1.8F, 0.6F, 5.0F).step(0.1F));
   private final BooleanSetting chatLine = this.add("chat-line", new BooleanSetting("Chat Message", true));
   private final BooleanSetting sound = this.add("sound", new BooleanSetting("Sound", true));
   private final NumberSetting volume = this.add("volume", new NumberSetting("Sound Volume %", 60.0F, 0.0F, 200.0F).step(5.0F));
   private final NumberSetting keep = this.add("keep", new NumberSetting("Saved Messages", 500.0F, 50.0F, 5000.0F).step(50.0F));
   private final WordLog log = new WordLog();
   private final ImString search = new ImString(64);
   private final List<Pattern> patterns = new ArrayList<>();
   private final List<String> patternWords = new ArrayList<>();
   private String patternKey = "";
   private String toastWord;
   private int toastCount;
   private long toastAt;
   private long clearArmedAt;
   private long resetArmedAt;
   private String status = "";
   private long statusAt;

   public WordCounterModule() {
      super("word-counter", "Word Counter", "Counts how often your words are said in chat, by whom, and saves every message that said them.", ModuleCategory.MISC);
      this.position.visibleWhen(this.notify::get);
      this.scale.visibleWhen(this.notify::get);
      this.duration.visibleWhen(this.notify::get);
      this.volume.visibleWhen(this.sound::get);
      this.group("Words/Words", this.words, this.wholeWords, this.ignoreSelf, this.keep);
      this.group("Alerts/Notification", this.notify, this.position, this.scale, this.duration);
      this.group("Alerts/Chat & Sound", this.chatLine, this.sound, this.volume);
      ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, timestamp) -> {
         WordCounterModule m = get();
         if (m != null && m.isEnabled()) {
            SafeChat.run("Word Counter", () -> m.onChat(message, signed, sender));
         }
      });
      ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
         WordCounterModule m = get();
         if (m != null && m.isEnabled() && !overlay) {
            SafeChat.run("Word Counter", () -> m.onGame(message));
         }
      });
   }

   public static WordCounterModule get() {
      return Modules.get(WordCounterModule.class);
   }

   @Override
   protected void onTick() {
      this.log.tick();
   }

   @Override
   protected void onDisable() {
      this.log.saveNow();
      this.toastWord = null;
   }

   public void onChat(Component message, PlayerChatMessage signed, GameProfile sender) {
      if (sender == null) {
         this.onGame(message);
         return;
      }

      String me = me();
      if (this.ignoreSelf.get() && me != null && sender.name().equalsIgnoreCase(me)) {
         return;
      }

      String body = signed != null ? signed.signedContent() : message.getString();
      this.count(sender.name(), body, message.getString());
   }

   public void onGame(Component message) {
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

      this.count(sender != null ? sender : "Unknown", body, text);
   }

   private void count(String sender, String body, String full) {
      this.compile();
      String lower = body.toLowerCase(Locale.ROOT);
      String server = server();
      String lastWord = null;
      int lastCount = 0;
      for (int i = 0; i < this.patterns.size(); i++) {
         if (this.patterns.get(i).matcher(lower).find()) {
            lastWord = this.patternWords.get(i);
            lastCount = this.log.record(lastWord, sender, full.strip(), server, Math.round(this.keep.get()));
            if (this.chatLine.get()) {
               VentiChat.send(this.line(lastWord, sender, lastCount));
            }
         }
      }

      if (lastWord != null) {
         if (this.notify.get()) {
            this.toastWord = lastWord;
            this.toastCount = lastCount;
            this.toastAt = System.currentTimeMillis();
         }

         if (this.sound.get() && this.volume.get() > 0.0F) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.6F, this.volume.get() / 100.0F));
         }
      }
   }

   private MutableComponent line(String word, String sender, int count) {
      return Component.literal("\"" + word + "\"").withStyle(VentiChat.color(VentiChat.accentLight()))
         .append(Component.literal(" said by ").withStyle(VentiChat.color(VentiChat.MUTED)))
         .append(Component.literal(sender).withStyle(VentiChat.color(WHITE)))
         .append(Component.literal(" (" + count + (count == 1 ? " time)" : " times)")).withStyle(VentiChat.color(VentiChat.MUTED)));
   }

   private void compile() {
      List<String> list = this.words.get();
      String key = this.wholeWords.get() + "|" + String.join("\n", list);
      if (key.equals(this.patternKey)) {
         return;
      }

      this.patternKey = key;
      this.patterns.clear();
      this.patternWords.clear();
      List<String> seen = new ArrayList<>();
      for (String entry : list) {
         String word = entry == null ? "" : entry.strip();
         String target = word.toLowerCase(Locale.ROOT);
         if (word.isEmpty() || seen.contains(target)) {
            continue;
         }

         seen.add(target);
         this.patternWords.add(word);
         this.patterns.add(this.wholeWords.get()
            ? Pattern.compile("(?<![\\p{L}\\p{N}_])" + Pattern.quote(target) + "(?![\\p{L}\\p{N}_])")
            : Pattern.compile(Pattern.quote(target)));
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

   private static String server() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.isLocalServer()) {
         return "singleplayer";
      }

      ServerData entry = mc.getCurrentServer();
      return entry == null ? "" : entry.ip;
   }

   public static List<String> completions() {
      List<String> out = new ArrayList<>();
      out.add("reset");
      WordCounterModule m = get();
      if (m != null) {
         for (WordLog.Stats stats : m.log.stats()) {
            out.add(stats.word);
         }
      }

      return out;
   }

   public static void command(String prefix, String arg) {
      WordCounterModule m = get();
      if (m == null) {
         return;
      }

      String a = arg == null ? "" : arg.strip();
      if (a.equalsIgnoreCase("reset")) {
         m.resetAll();
         VentiChat.send(Component.literal("Word Counter reset: counts and saved messages were cleared.").withStyle(VentiChat.color(VentiChat.GREEN)));
         return;
      }

      if (!a.isEmpty()) {
         WordLog.Stats stats = m.log.stats(a);
         if (stats == null) {
            VentiChat.send(Component.literal("Nobody has said \"" + a + "\" yet.").withStyle(VentiChat.color(VentiChat.MUTED)));
            return;
         }

         MutableComponent msg = Component.literal("\"" + stats.word + "\"").withStyle(VentiChat.color(VentiChat.accentLight()))
            .append(Component.literal(" said " + stats.total + (stats.total == 1 ? " time" : " times")).withStyle(VentiChat.color(WHITE)));
         int rank = 1;
         for (Map.Entry<String, Integer> p : stats.top(5)) {
            msg.append(Component.literal("\n   " + rank++ + ". ").withStyle(VentiChat.color(VentiChat.MUTED)))
               .append(Component.literal(p.getKey()).withStyle(VentiChat.color(WHITE)))
               .append(Component.literal("  " + p.getValue()).withStyle(VentiChat.color(VentiChat.MUTED)));
         }

         VentiChat.send(msg);
         return;
      }

      List<WordLog.Stats> all = m.log.stats();
      if (all.isEmpty()) {
         VentiChat.send(Component.literal("No words counted yet." + (m.isEnabled() ? "" : " Turn on Word Counter to start counting.")).withStyle(VentiChat.color(VentiChat.MUTED)));
         return;
      }

      MutableComponent msg = Component.literal("Word Counter totals").withStyle(VentiChat.color(WHITE));
      for (WordLog.Stats stats : all) {
         msg.append(Component.literal("\n   \"" + stats.word + "\" ").withStyle(VentiChat.color(VentiChat.accentLight())))
            .append(Component.literal(String.valueOf(stats.total)).withStyle(VentiChat.color(WHITE)));
         List<Map.Entry<String, Integer>> top = stats.top(1);
         if (!top.isEmpty()) {
            msg.append(Component.literal("  top: " + top.get(0).getKey() + " (" + top.get(0).getValue() + ")").withStyle(VentiChat.color(VentiChat.MUTED)));
         }
      }

      msg.append(Component.literal("\n   " + prefix + "words <word>  ·  " + prefix + "words reset").withStyle(VentiChat.color(VentiChat.MUTED)));
      VentiChat.send(msg);
   }

   private void resetAll() {
      this.log.resetCounts();
      this.log.clearLog();
      this.log.saveNow();
   }

   public boolean hasWork() {
      if (!this.isEnabled() || this.toastWord == null) {
         return false;
      }

      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && Mc.hudHidden()) {
         return false;
      }

      return System.currentTimeMillis() - this.toastAt < this.duration.get() * 1000.0F + 400L;
   }

   public void render() {
      if (!this.hasWork()) {
         return;
      }

      float t = (System.currentTimeMillis() - this.toastAt) / 1000.0F;
      float in = Math.min(1.0F, t / 0.2F);
      float out = clamp((this.duration.get() + 0.35F - t) / 0.35F);
      float a = Math.min(easeOut(in), out);
      if (a <= 0.01F) {
         return;
      }

      ImGuiManager gui = ImGuiManager.getInstance();
      ImDrawList dl = ImGui.getForegroundDrawList();
      ImFont label = gui.hudTextFont();
      ImFont bold = gui.hudValueFont();
      float s = gui.uiScale() * this.scale.get();
      float screenW = ImGui.getIO().getDisplaySizeX();
      float screenH = ImGui.getIO().getDisplaySizeY();
      int accent = accent();
      int px = Math.round(18.0F * s);
      String prefix = "Saved ";
      String word = "\"" + this.toastWord + "\"";
      String count = String.valueOf(this.toastCount);
      String sep = "  ·  ";
      float prefixW = width(label, px, prefix);
      float wordW = width(bold, px, word);
      float sepW = width(label, px, sep);
      float countW = width(bold, px, count);
      float dot = 8.0F * s;
      float padX = 24.0F * s;
      float h = Math.round(46.0F * s);
      float w = Math.round(padX * 2.0F + dot + 10.0F * s + prefixW + wordW + sepW + countW);
      float x = Math.round((screenW - w) * 0.5F);
      float slide = (1.0F - easeOut(in)) * 10.0F * s;
      float y = Math.round(this.position.is("Top") ? screenH * 0.17F - slide : screenH - h - screenH * 0.24F + slide);
      float r = h * 0.5F;
      dl.addRectFilled(x - 1.0F, y + 2.0F * s, x + w + 1.0F, y + h + 4.0F * s, ink(0x000000, 0.28F * a), r + 1.0F);
      dl.addRectFilled(x, y, x + w, y + h, ink(0x16111C, 0.86F * a), r);
      dl.addRectFilledMultiColor(x + r * 0.6F, y + 1.0F, x + w - r * 0.6F, y + h * 0.5F, ink(WHITE, 0.07F * a), ink(WHITE, 0.07F * a), ink(WHITE, 0.0F), ink(WHITE, 0.0F));
      dl.addRect(x + 0.5F, y + 0.5F, x + w - 0.5F, y + h - 0.5F, ink(WHITE, 0.16F * a), r, 0, Math.max(1.0F, s));
      float tx = x + padX;
      float ty = y + (h - px) * 0.5F;
      float pulse = 1.0F + 0.35F * (1.0F - easeOut(clamp(t / 0.5F)));
      dl.addCircleFilled(tx + dot * 0.5F, y + h * 0.5F, dot * 1.25F * pulse, ink(accent, 0.22F * a), 20);
      dl.addCircleFilled(tx + dot * 0.5F, y + h * 0.5F, dot * 0.5F, ink(accent, a), 20);
      tx += dot + 10.0F * s;
      text(dl, label, px, tx, ty, ink(0xB9B4C8, a), prefix);
      tx += prefixW;
      text(dl, bold, px, tx, ty, ink(mix(0xF4F1FA, accent, 0.45F), a), word);
      tx += wordW;
      text(dl, label, px, tx, ty, ink(0x8C88A3, a), sep);
      tx += sepW;
      text(dl, bold, px, tx, ty, ink(0xF4F1FA, a), count);
   }

   @Override
   public boolean pageFirst() {
      return true;
   }

   @Override
   public void renderPage(float width, float scale, int accentColor) {
      float x0 = ImGui.getCursorPosX();
      List<WordLog.Stats> all = this.log.stats();
      ImGui.setCursorPosX(x0);
      ImGui.textDisabled("TOTALS");
      if (all.isEmpty()) {
         ImGui.setCursorPosX(x0);
         ImGui.textWrapped(this.isEnabled() ? "Nobody has said one of your words yet." : "Turn the module on to start counting your words in chat.");
      }

      int accent = accent();
      for (WordLog.Stats stats : all) {
         ImGui.pushID("wc_" + stats.word);
         ImGui.setCursorPosX(x0);
         boolean open = ImGui.treeNode("##word");
         ImGui.sameLine();
         ImGui.textColored(abgr(accent), "\"" + stats.word + "\"");
         ImGui.sameLine();
         ImGui.text(stats.total + (stats.total == 1 ? " time" : " times"));
         List<Map.Entry<String, Integer>> top = stats.top(open ? 10 : 3);
         if (!open && !top.isEmpty()) {
            StringBuilder b = new StringBuilder();
            for (Map.Entry<String, Integer> p : top) {
               b.append(b.length() == 0 ? "" : "   ").append(p.getKey()).append(' ').append(p.getValue());
            }

            ImGui.sameLine();
            ImGui.textDisabled("   " + b);
         }

         if (open) {
            int rank = 1;
            for (Map.Entry<String, Integer> p : top) {
               ImGui.textDisabled(rank++ + ".");
               ImGui.sameLine();
               ImGui.text(p.getKey());
               ImGui.sameLine();
               ImGui.textDisabled(String.valueOf(p.getValue()));
            }

            ImGui.treePop();
         }

         ImGui.popID();
      }

      ImGui.dummy(0.0F, 8.0F * scale);
      ImGui.setCursorPosX(x0);
      ImGui.textDisabled("RECENT MESSAGES");
      ImGui.setCursorPosX(x0);
      float buttons = 3.0F * 96.0F * scale + 2.0F * ImGui.getStyle().getItemSpacingX();
      ImGui.setNextItemWidth(Math.max(120.0F * scale, width - buttons - ImGui.getStyle().getItemSpacingX()));
      ImGui.inputTextWithHint("##wc_search", "Search player, word or message", this.search);
      ImGui.sameLine();
      if (ImGui.button("Export##wc_export", 96.0F * scale, 0.0F)) {
         this.export();
      }

      ImGui.sameLine();
      long now = System.currentTimeMillis();
      boolean clearArmed = now - this.clearArmedAt < 4000L;
      if (ImGui.button((clearArmed ? "Sure?" : "Clear log") + "##wc_clear", 96.0F * scale, 0.0F)) {
         if (clearArmed) {
            this.clearArmedAt = 0L;
            this.log.clearLog();
            this.log.saveNow();
            this.status("Saved messages cleared.");
         } else {
            this.clearArmedAt = now;
         }
      }

      ImGui.sameLine();
      boolean resetArmed = now - this.resetArmedAt < 4000L;
      if (ImGui.button((resetArmed ? "Sure?" : "Reset counts") + "##wc_reset", 96.0F * scale, 0.0F)) {
         if (resetArmed) {
            this.resetArmedAt = 0L;
            this.log.resetCounts();
            this.log.saveNow();
            this.status("Counts reset.");
         } else {
            this.resetArmedAt = now;
         }
      }

      if (!this.status.isEmpty() && now - this.statusAt < 5000L) {
         ImGui.setCursorPosX(x0);
         ImGui.textDisabled(this.status);
      }

      String query = this.search.get().strip().toLowerCase(Locale.ROOT);
      List<WordLog.Entry> entries = this.log.entries();
      ImGui.setCursorPosX(x0);
      ImGui.beginChild("##wc_log", width, 300.0F * scale, true);
      int shown = 0;
      for (int i = entries.size() - 1; i >= 0 && shown < 300; i--) {
         WordLog.Entry e = entries.get(i);
         if (!query.isEmpty()
            && !e.sender().toLowerCase(Locale.ROOT).contains(query)
            && !e.word().toLowerCase(Locale.ROOT).contains(query)
            && !e.text().toLowerCase(Locale.ROOT).contains(query)) {
            continue;
         }

         shown++;
         ImGui.textDisabled(WordLog.shortStamp(e.time()));
         ImGui.sameLine();
         ImGui.text(e.sender());
         ImGui.sameLine();
         ImGui.textColored(abgr(accent), e.word());
         ImGui.pushTextWrapPos(0.0F);
         ImGui.textWrapped(e.text());
         ImGui.popTextWrapPos();
         ImGui.separator();
      }

      if (shown == 0) {
         ImGui.textDisabled(entries.isEmpty() ? "No saved messages yet." : "Nothing matches your search.");
      }

      ImGui.endChild();
      ImGui.dummy(0.0F, 6.0F * scale);
   }

   private void status(String text) {
      this.status = text;
      this.statusAt = System.currentTimeMillis();
   }

   private void export() {
      try {
         Path out = this.log.export();
         this.status("Exported to config/venti/" + out.getFileName());
         VentiChat.send(Component.literal("Exported Word Counter to ").withStyle(VentiChat.color(VentiChat.MUTED))
            .append(Component.literal(out.getFileName().toString()).withStyle(VentiChat.color(WHITE)))
            .append(Component.literal(" in config/venti.").withStyle(VentiChat.color(VentiChat.MUTED))));
      } catch (IOException e) {
         this.status("Could not export: " + e.getMessage());
      }
   }

   private static int accent() {
      Theme theme = Theme.get();
      return (theme != null ? theme.guiAccentArgb() : 0xFF7AB8FF) & 0xFFFFFF;
   }

   private static int abgr(int rgb) {
      return 0xFF000000 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | rgb >> 16 & 0xFF;
   }

   private static float width(ImFont font, int px, String text) {
      return font != null ? font.calcTextSizeA(px, Float.MAX_VALUE, 0.0F, text).x : text.length() * px * 0.55F;
   }

   private static void text(ImDrawList dl, ImFont font, int px, float x, float y, int color, String text) {
      if (font != null) {
         dl.addText(font, px, x, y, color, text);
      } else {
         dl.addText(x, y, color, text);
      }
   }

   private static float clamp(float v) {
      return Math.max(0.0F, Math.min(1.0F, v));
   }

   private static float easeOut(float t) {
      float k = 1.0F - t;
      return 1.0F - k * k * k;
   }

   private static int mix(int from, int to, float k) {
      int r = Math.round((from >> 16 & 0xFF) + ((to >> 16 & 0xFF) - (from >> 16 & 0xFF)) * k);
      int g = Math.round((from >> 8 & 0xFF) + ((to >> 8 & 0xFF) - (from >> 8 & 0xFF)) * k);
      int b = Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * k);
      return r << 16 | g << 8 | b;
   }

   private static int ink(int rgb, float alpha) {
      int al = Math.round(clamp(alpha) * 255.0F);
      return al << 24 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | rgb >> 16 & 0xFF;
   }
}
