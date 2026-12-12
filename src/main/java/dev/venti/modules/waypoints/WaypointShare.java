package dev.venti.modules.waypoints;

import com.mojang.authlib.GameProfile;
import dev.venti.compat.Mc;
import dev.venti.util.SafeChat;
import dev.venti.util.VentiChat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

public final class WaypointShare {
   public static final Identifier CLICK_ID = Identifier.fromNamespaceAndPath("venti", "add_waypoint");
   private static final Identifier PHASE = Identifier.fromNamespaceAndPath("venti", "waypoint_share");
   private static final String NUM = "(-?\\d{1,8}(?:\\.\\d+)?)";
   private static final String SEP = "(?:\\s*[,/]\\s*|\\s+)";
   private static final Pattern LABELED = Pattern.compile(
      "(?i)(?<![\\w])x\\s*[:=]?\\s*" + NUM + "\\s*[,/;]?\\s*(?:y\\s*[:=]?\\s*" + NUM + "\\s*[,/;]?\\s*)?z\\s*[:=]?\\s*" + NUM + "(?![\\w.])"
   );
   private static final Pattern XYZ = Pattern.compile("(?i)(?<![\\w])xyz\\s*[:=]?\\s*" + NUM + "\\s*[,/]?\\s*" + NUM + "\\s*[,/]?\\s*" + NUM + "(?![\\w.])");
   private static final Pattern TRIPLE = Pattern.compile("(?<![\\w.\\-])" + NUM + SEP + NUM + SEP + NUM + "(?![\\w.])");
   private static final Pattern PAIR = Pattern.compile("(?<![\\w.\\-])" + NUM + SEP + NUM + "(?![\\w.])");
   private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
   private static final Pattern AXIS = Pattern.compile("(?i)(?:^|[^\\w])(?:x|y|z|xyz|-?\\d+)$");
   private static final String[] SEPARATORS = {": ", " » ", " > ", "> ", " >> ", " | ", " - "};
   private static final List<Component> PENDING_LINES = new ArrayList<>();
   private static String pendingInput;

   private WaypointShare() {
   }

   public record Match(int start, int end, int x, int y, int z, boolean flat) {
      public String coords() {
         return this.flat ? this.x + " " + this.z : this.x + " " + this.y + " " + this.z;
      }
   }

   public static void register() {
      ClientReceiveMessageEvents.MODIFY_GAME.addPhaseOrdering(Event.DEFAULT_PHASE, PHASE);
      ClientReceiveMessageEvents.MODIFY_GAME.register(PHASE, (message, overlay) -> {
         WaypointsModule m = WaypointsModule.get();
         if (overlay || m == null || !m.isEnabled() || !m.shareClickable()) {
            return message;
         }

         return SafeChat.modify("Waypoint Share", message, () -> linkify(message, guessSender(message.getString()), m.share2D()));
      });
      ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, timestamp) -> {
         WaypointsModule m = WaypointsModule.get();
         if (m != null && m.isEnabled() && m.shareChatLine()) {
            SafeChat.run("Waypoint Share", () -> onChat(m, message, signed, sender));
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(client -> SafeChat.run("Waypoint Share", WaypointShare::drain));
   }

   private static void drain() {
      if (!PENDING_LINES.isEmpty()) {
         List<Component> lines = List.copyOf(PENDING_LINES);
         PENDING_LINES.clear();
         for (Component line : lines) {
            Mc.chatMessage(line);
         }
      }

      if (pendingInput != null && Mc.screen() == null) {
         String text = pendingInput;
         pendingInput = null;
         if (Minecraft.getInstance().player != null) {
            Mc.setScreen(new ChatScreen(text, false));
         }
      }
   }

   public static void openChatWith(String text) {
      pendingInput = text;
   }

   private static void onChat(WaypointsModule m, Component message, PlayerChatMessage signed, GameProfile sender) {
      Minecraft mc = Minecraft.getInstance();
      if (sender != null && mc.player != null && sender.id().equals(mc.player.getUUID())) {
         return;
      }

      String body = signed != null ? signed.signedContent() : message.getString();
      List<Match> found = find(body, m.share2D());
      if (found.isEmpty()) {
         return;
      }

      String name = sender != null ? sender.name() : guessSender(message.getString());
      for (int i = 0; i < found.size() && i < 3; i++) {
         PENDING_LINES.add(chatLine(found.get(i), name));
      }
   }

   public static MutableComponent chatLine(Match match, String name) {
      MutableComponent line = Component.empty();
      line.append(Component.literal("[+ Waypoint]").withStyle(clickStyle(VentiChat.color(VentiChat.accentLight()).withBold(true), match, name)));
      line.append(Component.literal(" " + match.coords()).withStyle(clickStyle(VentiChat.color(0xE4E0F5), match, name)));
      if (name != null) {
         line.append(Component.literal(" from " + name).withStyle(VentiChat.color(VentiChat.MUTED)));
      }

      return VentiChat.line(line);
   }

   public static List<Match> find(String text, boolean allowFlat) {
      List<Match> out = new ArrayList<>();
      if (text == null || text.isEmpty() || text.length() > 1024) {
         return out;
      }

      scan(LABELED, text, out, 0);
      scan(XYZ, text, out, 1);
      scan(TRIPLE, text, out, 2);
      if (allowFlat) {
         scan(PAIR, text, out, 3);
      }

      out.sort((a, b) -> Integer.compare(a.start, b.start));
      return out;
   }

   private static void scan(Pattern pattern, String text, List<Match> out, int kind) {
      Matcher m = pattern.matcher(text);
      while (m.find()) {
         int start = m.start();
         int end = m.end();
         if (overlaps(out, start, end)) {
            continue;
         }

         Match match = build(m, kind, start, end);
         if (match != null) {
            out.add(match);
         }
      }
   }

   private static Match build(Matcher m, int kind, int start, int end) {
      try {
         if (kind == 3) {
            int x = parse(m.group(1));
            int z = parse(m.group(2));
            if (m.group(1).contains(".") || m.group(2).contains(".") || Math.max(Math.abs(x), Math.abs(z)) < 100) {
               return null;
            }

            return new Match(start, end, x, 0, z, true);
         }

         int x = parse(m.group(1));
         boolean flat = m.group(2) == null;
         int y = flat ? 0 : parse(m.group(2));
         int z = parse(m.group(3));
         if (Math.abs(x) > 30000000 || Math.abs(z) > 30000000) {
            return null;
         }

         if (kind == 2 && (y < -64 || y > 320 || Math.max(Math.abs(x), Math.abs(z)) < 10)) {
            return null;
         }

         return new Match(start, end, x, y, z, flat);
      } catch (RuntimeException e) {
         return null;
      }
   }

   private static int parse(String raw) {
      return (int)Math.floor(Double.parseDouble(raw));
   }

   private static boolean overlaps(List<Match> list, int start, int end) {
      for (Match m : list) {
         if (start < m.end && end > m.start) {
            return true;
         }
      }

      return false;
   }

   public static Component linkify(Component message, String sender, boolean allowFlat) {
      String plain = message.getString();
      List<Match> found = find(plain, allowFlat);
      if (found.isEmpty()) {
         return message;
      }

      MutableComponent out = Component.empty();
      int[] cursor = {0};
      message.visit((style, text) -> {
         int segStart = cursor[0];
         int segEnd = segStart + text.length();
         cursor[0] = segEnd;
         int at = segStart;
         for (Match match : found) {
            if (match.end <= at || match.start >= segEnd) {
               continue;
            }

            int from = Math.max(at, match.start);
            int to = Math.min(segEnd, match.end);
            if (from > at) {
               out.append(Component.literal(text.substring(at - segStart, from - segStart)).withStyle(style));
            }

            Style linked = style.getClickEvent() != null ? style : clickStyle(style.withUnderlined(true), match, sender);
            out.append(Component.literal(text.substring(from - segStart, to - segStart)).withStyle(linked));
            at = to;
         }

         if (at < segEnd) {
            out.append(Component.literal(text.substring(at - segStart)).withStyle(style));
         }

         return Optional.empty();
      }, Style.EMPTY);
      return out;
   }

   private static Style clickStyle(Style base, Match match, String sender) {
      CompoundTag tag = new CompoundTag();
      tag.putInt("x", match.x);
      tag.putInt("y", match.y);
      tag.putInt("z", match.z);
      tag.putBoolean("flat", match.flat);
      tag.putString("name", sender == null ? "" : sender);
      Component hover = Component.literal("Click to add waypoint").withStyle(VentiChat.color(VentiChat.accentLight()))
         .append(Component.literal("\n" + match.coords() + (sender == null ? "" : " (" + sender + ")")).withStyle(VentiChat.color(VentiChat.MUTED)));
      return base.withClickEvent(new ClickEvent.Custom(CLICK_ID, Optional.of(tag))).withHoverEvent(new HoverEvent.ShowText(hover));
   }

   public static boolean handleClick(ClickEvent event) {
      if (!(event instanceof ClickEvent.Custom custom) || !CLICK_ID.equals(custom.id())) {
         return false;
      }

      SafeChat.run("Waypoint Share", () -> {
         Optional<Tag> payload = custom.payload();
         if (payload.isEmpty() || !(payload.get() instanceof CompoundTag tag)) {
            return;
         }

         WaypointsModule m = WaypointsModule.get();
         if (m != null) {
            m.addShared(
               tag.getStringOr("name", ""), tag.getIntOr("x", 0), tag.getIntOr("y", 64), tag.getIntOr("z", 0), tag.getBooleanOr("flat", false)
            );
         }
      });
      return true;
   }

   static String guessSender(String text) {
      if (text == null) {
         return null;
      }

      int split = -1;
      for (String separator : SEPARATORS) {
         int at = text.indexOf(separator);
         if (at > 0 && at <= 64 && (split < 0 || at < split) && !AXIS.matcher(text.substring(0, at)).find()) {
            split = at;
         }
      }

      if (split < 0) {
         return null;
      }

      String prefix = text.substring(0, split).replaceAll("[<>\\[\\]()]", " ").trim();
      String[] words = prefix.split("\\s+");
      for (int i = words.length - 1; i >= 0; i--) {
         String w = words[i].replaceAll("[^A-Za-z0-9_]", "");
         if (NAME.matcher(w).matches() && !w.toLowerCase(Locale.ROOT).matches("x|y|z|xyz")) {
            return w;
         }
      }

      return null;
   }
}
