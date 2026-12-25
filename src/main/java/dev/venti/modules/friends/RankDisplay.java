package dev.venti.modules.friends;

import dev.venti.compat.Mc;
import com.mojang.authlib.GameProfile;
import dev.venti.modules.party.WhisperParser;
import dev.venti.util.SafeChat;
import dev.venti.util.VentiRanks;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;

@Environment(EnvType.CLIENT)
public final class RankDisplay {
   public enum Where {
      WHISPER,
      CHAT,
      NAMETAG,
      TAB
   }

   private static final Identifier PHASE = Identifier.fromNamespaceAndPath("venti", "ranks");
   private static final String[] SEPARATORS = {": ", " » ", "» ", " > ", "> ", " >> ", " | "};
   private static final Pattern NUMERIC = Pattern.compile("^[0-9:./\\s-]+$");
   private static final Pattern CAPS = Pattern.compile("^[A-Z0-9+*★✦✧✪⚡♦◆-]{2,12}$");
   private static final Set<String> CHANNELS = Set.of(
      "party", "guild", "team", "global", "local", "g", "l", "p", "msg", "pm", "dm", "w", "whisper", "from", "to", "discord", "all", "shout",
      "trade", "help", "pc", "gc", "sc", "staff chat", "me", "you", "chat", "server", "info", "broadcast", "alert", "announcement"
   );
   private static final Set<String> RANK_WORDS = Set.of(
      "owner", "co-owner", "coowner", "admin", "administrator", "mod", "moderator", "helper", "staff", "builder", "dev", "developer", "vip", "vip+",
      "mvp", "mvp+", "mvp++", "member", "default", "guest", "elite", "legend", "hero", "god", "king", "queen", "youtube", "youtuber", "yt", "media",
      "streamer", "twitch", "partner", "founder", "manager", "srmod", "sr.mod", "jrmod", "jr.mod", "trial", "trialmod", "supporter", "donator", "donor",
      "premium", "pro", "ultra", "titan", "master", "champion", "knight", "noble", "lord", "emperor", "sponsor", "booster", "famous", "creator"
   );
   private static List<Pattern> whisperPatterns;
   private static boolean registered;

   private RankDisplay() {
   }

   static void register() {
      if (registered) {
         return;
      }

      registered = true;
      ClientReceiveMessageEvents.MODIFY_GAME.addPhaseOrdering(Event.DEFAULT_PHASE, PHASE);
      ClientReceiveMessageEvents.MODIFY_GAME.register(PHASE, (message, overlay) -> overlay ? message : SafeChat.modify("Venti Ranks", message, () -> game(message)));
   }

   public static List<VentiRanks.Rank> ranksFor(UUID uuid, String name, Where where) {
      VentiRanksModule venti = VentiRanksModule.get();
      CustomRanksModule custom = CustomRanksModule.get();
      boolean ventiOn = venti != null && venti.isEnabled() && venti.shows(where);
      boolean customOn = custom != null && custom.isEnabled() && custom.shows(where) && CustomRanks.any();
      if (!ventiOn && !customOn || uuid == null && (name == null || name.isBlank())) {
         return List.of();
      }

      if (venti != null && !venti.showSelf() && isSelf(uuid, name)) {
         return List.of();
      }

      VentiRanks.Rank v = ventiOn ? VentiRanks.of(uuid, name) : null;
      VentiRanks.Rank c = customOn ? CustomRanks.of(name != null ? name : nameOf(uuid)) : null;
      if (v == null) {
         return c == null ? List.of() : List.of(c);
      }

      if (c == null) {
         return List.of(v);
      }

      return switch (custom.priority()) {
         case CustomRanksModule.CUSTOM_FIRST -> List.of(c);
         case CustomRanksModule.BOTH -> List.of(v, c);
         default -> List.of(v);
      };
   }

   public static MutableComponent tags(List<VentiRanks.Rank> ranks) {
      MutableComponent out = Component.empty();
      for (VentiRanks.Rank rank : ranks) {
         out.append(VentiRanks.tag(rank));
      }

      return out;
   }

   public static MutableComponent tags(String name, Where where) {
      return tags(ranksForName(name, where));
   }

   public static List<VentiRanks.Rank> ranksForName(String name, Where where) {
      if (name == null) {
         return List.of();
      }

      String clean = name.strip();
      int space = clean.lastIndexOf(' ');
      clean = (space >= 0 ? clean.substring(space + 1) : clean).replaceAll("[^A-Za-z0-9_]", "");
      return clean.isEmpty() ? List.of() : ranksFor(null, clean, where);
   }

   private static String tagText(List<VentiRanks.Rank> ranks) {
      StringBuilder sb = new StringBuilder();
      for (VentiRanks.Rank rank : ranks) {
         sb.append(rank.label).append(' ');
      }

      return sb.toString();
   }

   private static boolean isSelf(UUID uuid, String name) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         if (uuid != null) {
            return uuid.equals(mc.player.getUUID());
         }

         return name != null && name.equalsIgnoreCase(mc.player.getGameProfile().name());
      }

      return name != null && mc.getUser() != null && name.equalsIgnoreCase(mc.getUser().getName());
   }

   private static String nameOf(UUID uuid) {
      Minecraft mc = Minecraft.getInstance();
      if (uuid == null || mc.getConnection() == null) {
         return null;
      }

      PlayerInfo info = mc.getConnection().getPlayerInfo(uuid);
      return info == null ? null : info.getProfile().name();
   }

   public static Component chat(Component decorated, PlayerChatMessage signed, GameProfile sender) {
      if (decorated == null || sender == null) {
         return decorated;
      }

      Where where = isWhisperKey(decorated) ? Where.WHISPER : Where.CHAT;
      List<VentiRanks.Rank> ranks = ranksFor(sender.id(), sender.name(), where);
      if (ranks.isEmpty()) {
         return decorated;
      }

      String text = decorated.getString();
      int headerEnd = -1;
      if (signed != null) {
         String body = signed.decoratedContent().getString();
         if (!body.isEmpty() && text.endsWith(body)) {
            headerEnd = text.length() - body.length();
         }
      }

      if (headerEnd < 0) {
         headerEnd = separator(text);
      }

      return insert(decorated, text, ranks, sender.name(), headerEnd < 0 ? Math.min(80, text.length()) : headerEnd, false);
   }

   public static Component nametag(AbstractClientPlayer player, Component original) {
      if (original == null || player == null) {
         return original;
      }

      String name = player.getGameProfile().name();
      List<VentiRanks.Rank> ranks = ranksFor(player.getUUID(), name, Where.NAMETAG);
      return ranks.isEmpty() ? original : insert(original, original.getString(), ranks, name, -1, true);
   }

   public static Component tab(PlayerInfo info, Component original) {
      if (original == null || info == null) {
         return original;
      }

      String name = info.getProfile().name();
      List<VentiRanks.Rank> ranks = ranksFor(info.getProfile().id(), name, Where.TAB);
      return ranks.isEmpty() ? original : insert(original, original.getString(), ranks, name, -1, true);
   }

   public static boolean showOwnNametag(Object entity) {
      Minecraft mc = Minecraft.getInstance();
      if (entity != mc.player || mc.player == null || mc.options.getCameraType() == CameraType.FIRST_PERSON || Mc.hudHidden() || mc.player.isInvisible()) {
         return false;
      }

      VentiRanksModule venti = VentiRanksModule.get();
      return venti != null && venti.showSelf() && !ranksFor(mc.player.getUUID(), mc.player.getGameProfile().name(), Where.NAMETAG).isEmpty();
   }

   private static Component game(Component message) {
      String text = message.getString();
      int sep = separator(text);
      if (sep < 0) {
         return message;
      }

      String prefix = text.substring(0, sep);
      Where where = isWhisperKey(message) || prefix.startsWith("✉ ") || prefix.startsWith("◆ Party ") || isWhisperLine(text) ? Where.WHISPER : Where.CHAT;
      String name = null;
      UUID uuid = null;
      Minecraft mc = Minecraft.getInstance();
      if (mc.getConnection() != null) {
         for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
            String n = info.getProfile().name();
            if ((name == null || n.length() > name.length()) && word(prefix, n, prefix.length()) >= 0) {
               name = n;
               uuid = info.getProfile().id();
            }
         }
      }

      List<String> known = new ArrayList<>(VentiRanks.holderNames());
      known.addAll(CustomRanks.names());
      for (String n : known) {
         if ((name == null || n.length() > name.length()) && word(prefix, n, prefix.length()) >= 0) {
            name = n;
            uuid = null;
         }
      }

      if (name == null) {
         return message;
      }

      List<VentiRanks.Rank> ranks = ranksFor(uuid, name, where);
      return ranks.isEmpty() ? message : insert(message, text, ranks, name, sep, false);
   }

   private static boolean isWhisperKey(Component message) {
      return message.getContents() instanceof TranslatableContents t && t.getKey().startsWith("commands.message.display.");
   }

   private static boolean isWhisperLine(String text) {
      if (whisperPatterns == null) {
         whisperPatterns = WhisperParser.compile(List.of(WhisperParser.DEFAULT_PATTERNS), (source, error) -> {
         });
      }

      return WhisperParser.parse(text, whisperPatterns) != null;
   }

   private static int separator(String text) {
      int split = -1;
      for (String separator : SEPARATORS) {
         int at = text.indexOf(separator);
         if (at > 0 && at <= 80 && (split < 0 || at < split)) {
            split = at;
         }
      }

      return split;
   }

   private static int word(String text, String name, int limit) {
      if (name == null || name.isEmpty()) {
         return -1;
      }

      String lower = text.toLowerCase(Locale.ROOT);
      String n = name.toLowerCase(Locale.ROOT);
      int from = 0;
      while (true) {
         int at = lower.indexOf(n, from);
         if (at < 0 || at + n.length() > limit) {
            return -1;
         }

         boolean startOk = at == 0 || !nameChar(lower.charAt(at - 1));
         boolean endOk = at + n.length() >= lower.length() || !nameChar(lower.charAt(at + n.length()));
         if (startOk && endOk) {
            return at;
         }

         from = at + 1;
      }
   }

   private static boolean nameChar(char c) {
      return c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_';
   }

   private static Component insert(Component original, String text, List<VentiRanks.Rank> ranks, String name, int limit, boolean prependIfMissing) {
      int at = word(text, name, limit < 0 ? text.length() : Math.min(limit, text.length()));
      VentiRanksModule venti = VentiRanksModule.get();
      boolean replace = venti != null && venti.replaceServerRank();
      int cut;
      int resume;
      if (at < 0) {
         if (!prependIfMissing) {
            return original;
         }

         cut = 0;
         resume = 0;
      } else {
         String before = text.substring(0, at);
         cut = at - serverRank(before);
         String tag = tagText(ranks);
         if (before.endsWith(tag) || before.substring(0, cut).endsWith(tag)) {
            return original;
         }

         resume = replace ? at : cut;
      }

      List<String> parts = new ArrayList<>();
      List<Style> styles = new ArrayList<>();
      original.visit((style, part) -> {
         if (!part.isEmpty()) {
            parts.add(part);
            styles.add(style);
         }

         return Optional.empty();
      }, Style.EMPTY);
      MutableComponent out = Component.empty();
      int pos = 0;
      boolean placed = false;
      for (int i = 0; i < parts.size(); i++) {
         String part = parts.get(i);
         Style style = styles.get(i);
         int start = pos;
         int end = pos + part.length();
         pos = end;
         if (start < cut) {
            out.append(Component.literal(part.substring(0, Math.min(end, cut) - start)).setStyle(style));
         }

         if (!placed && cut <= end) {
            out.append(tags(ranks));
            placed = true;
         }

         if (end > resume) {
            out.append(Component.literal(part.substring(Math.max(resume, start) - start)).setStyle(style));
         }
      }

      if (!placed) {
         out.append(tags(ranks));
      }

      return out;
   }

   static int serverRank(String before) {
      int end = before.length();
      int start = end;
      while (true) {
         int p = end;
         while (p > 0 && (Character.isWhitespace(before.charAt(p - 1)) || before.charAt(p - 1) == '|')) {
            p--;
         }

         if (p == 0) {
            break;
         }

         char last = before.charAt(p - 1);
         int q;
         boolean ok;
         if (last == ']' || last == ')' || last == '}') {
            char open = last == ']' ? '[' : last == ')' ? '(' : '{';
            q = before.lastIndexOf(open, p - 2);
            if (q < 0 || p - q > 24) {
               break;
            }

            String inner = before.substring(q + 1, p - 1).strip();
            ok = !inner.isEmpty() && !NUMERIC.matcher(inner).matches() && !CHANNELS.contains(inner.toLowerCase(Locale.ROOT)) && inner.indexOf(open) < 0;
         } else {
            q = p;
            while (q > 0 && p - q < 14 && !Character.isWhitespace(before.charAt(q - 1)) && "[](){}<>:|".indexOf(before.charAt(q - 1)) < 0) {
               q--;
            }

            String word = before.substring(q, p);
            boolean boundary = q == 0 || Character.isWhitespace(before.charAt(q - 1)) || "[](){}<>:|".indexOf(before.charAt(q - 1)) >= 0;
            ok = boundary && isRankWord(word);
         }

         if (!ok) {
            break;
         }

         start = q;
         end = q;
      }

      return before.length() - start;
   }

   private static boolean isRankWord(String word) {
      if (word.isEmpty() || CHANNELS.contains(word.toLowerCase(Locale.ROOT))) {
         return false;
      }

      if (RANK_WORDS.contains(word.toLowerCase(Locale.ROOT))) {
         return true;
      }

      boolean letter = false;
      for (int i = 0; i < word.length(); i++) {
         if (Character.isLetter(word.charAt(i))) {
            letter = true;
            break;
         }
      }

      return letter && CAPS.matcher(word).matches();
   }
}
