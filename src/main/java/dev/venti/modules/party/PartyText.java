package dev.venti.modules.party;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Argument parsing and command building for the whisper and party commands. Plain Java (no Minecraft classes) so it
 * can be checked offline: tools/party-check.
 */
public final class PartyText {
   /** Minecraft's chat box limit, including the leading "/". */
   public static final int MAX_COMMAND = 256;
   public static final String DEFAULT_COMMAND = "msg";

   private PartyText() {
   }

   /** "Steve hello there" split into the player and the message, as typed; null when either is missing. */
   public static String[] splitTarget(String rest) {
      String text = rest == null ? "" : rest.strip();
      int end = 0;
      while (end < text.length() && !Character.isWhitespace(text.charAt(end))) {
         end++;
      }

      String player = text.substring(0, end);
      String message = text.substring(end).strip();
      if (player.isEmpty() || message.isEmpty()) {
         return null;
      }

      return new String[]{player, message};
   }

   /**
    * The server's private-message command name from the setting: the first word, without a leading "/", or "msg"
    * when the setting is blank.
    */
   public static String commandName(String setting) {
      String c = setting == null ? "" : setting.strip();
      while (c.startsWith("/")) {
         c = c.substring(1).strip();
      }

      int space = 0;
      while (space < c.length() && !Character.isWhitespace(c.charAt(space))) {
         space++;
      }

      c = c.substring(0, space);
      return c.isEmpty() ? DEFAULT_COMMAND : c;
   }

   /** A command to send (without the "/") and whether the message had to be shortened to fit the chat limit. */
   public record Built(String command, boolean shortened) {
   }

   /** "msg Steve hello" from the command setting, a player and a message; shortened to fit 256 characters with "/". */
   public static Built whisper(String commandSetting, String player, String message) {
      String head = commandName(commandSetting) + " " + player + " ";
      String msg = message.strip();
      int room = MAX_COMMAND - 1 - head.length();
      boolean shortened = false;
      if (msg.length() > room) {
         int cut = Math.max(0, room);
         // Don't split a surrogate pair.
         if (cut > 0 && Character.isHighSurrogate(msg.charAt(cut - 1))) {
            cut--;
         }

         msg = msg.substring(0, cut).strip();
         shortened = true;
      }

      return new Built(head + msg, shortened);
   }

   /** The text a party message carries: "[PC] hello". */
   public static String tagged(String tag, String message) {
      String t = tag == null ? "" : tag.strip();
      return t.isEmpty() ? message.strip() : t + " " + message.strip();
   }

   /** Who a party message goes to: online members (as the tab list spells them), the ones skipped, and over-cap ones. */
   public record Plan(List<String> send, List<String> offline, List<String> overCap) {
   }

   /**
    * Splits the party into members to send to (in the tab list, not you, at most {@code cap}), offline members and
    * members left out by the cap.
    */
   public static Plan plan(List<String> party, List<String> online, String self, int cap) {
      List<String> send = new ArrayList<>();
      List<String> offline = new ArrayList<>();
      List<String> overCap = new ArrayList<>();
      for (String member : party) {
         if (self != null && member.equalsIgnoreCase(self)) {
            continue;
         }

         String spelled = null;
         for (String name : online) {
            if (name.equalsIgnoreCase(member)) {
               spelled = name;
               break;
            }
         }

         if (spelled == null) {
            offline.add(member);
         } else if (containsIgnoreCase(send, spelled)) {
            continue;
         } else if (send.size() >= Math.max(1, cap)) {
            overCap.add(spelled);
         } else {
            send.add(spelled);
         }
      }

      return new Plan(send, offline, overCap);
   }

   public static boolean containsIgnoreCase(List<String> list, String value) {
      for (String each : list) {
         if (each.equalsIgnoreCase(value)) {
            return true;
         }
      }

      return false;
   }

   /** "on", "off" or null for anything else. */
   public static Boolean onOff(String word) {
      if (word == null) {
         return null;
      }

      return switch (word.toLowerCase(Locale.ROOT)) {
         case "on", "true", "enable", "1", "yes" -> Boolean.TRUE;
         case "off", "false", "disable", "0", "no" -> Boolean.FALSE;
         default -> null;
      };
   }
}
