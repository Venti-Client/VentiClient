package dev.venti.modules.commands;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class CommandLine {
   public static final String DEFAULT_PREFIX = "-";
   private final String name;
   private final List<String> args;
   private final String rest;

   private CommandLine(String name, List<String> args, String rest) {
      this.name = name;
      this.args = args;
      this.rest = rest;
   }

   public String name() {
      return this.name;
   }

   public List<String> args() {
      return this.args;
   }

   public String arg(int index) {
      return index < this.args.size() ? this.args.get(index) : null;
   }

   public String rest() {
      return this.rest;
   }

   public static String sanitizePrefix(String prefix) {
      String p = prefix == null ? "" : prefix.strip();
      if (p.isEmpty() || p.codePointCount(0, p.length()) > 3 || p.startsWith("/")) {
         return DEFAULT_PREFIX;
      }

      for (int i = 0; i < p.length(); i++) {
         char c = p.charAt(i);
         if (Character.isLetterOrDigit(c) || Character.isWhitespace(c) || Character.isISOControl(c)) {
            return DEFAULT_PREFIX;
         }
      }

      return p;
   }

   public static boolean isCommand(String message, String prefix) {
      return message != null
         && message.length() > prefix.length()
         && message.startsWith(prefix)
         && Character.isLetter(message.charAt(prefix.length()));
   }

   public static CommandLine parse(String body) {
      String text = body == null ? "" : body.strip();
      int end = 0;
      while (end < text.length() && !Character.isWhitespace(text.charAt(end))) {
         end++;
      }

      if (end == 0) {
         return null;
      }

      String name = text.substring(0, end).toLowerCase(Locale.ROOT);
      String rest = text.substring(end).strip();
      return new CommandLine(name, tokenize(rest), rest);
   }

   public static List<String> tokenize(String text) {
      List<String> out = new ArrayList<>();
      StringBuilder current = new StringBuilder();
      char quote = 0;
      boolean inToken = false;
      for (int i = 0; i < text.length(); i++) {
         char c = text.charAt(i);
         if (quote != 0) {
            if (c == quote) {
               quote = 0;
            } else {
               current.append(c);
            }
         } else if (c == '"' || c == '\'') {
            quote = c;
            inToken = true;
         } else if (Character.isWhitespace(c)) {
            if (inToken) {
               out.add(current.toString());
               current.setLength(0);
               inToken = false;
            }
         } else {
            current.append(c);
            inToken = true;
         }
      }

      if (inToken) {
         out.add(current.toString());
      }

      return out;
   }

   public static int[] currentWord(String text) {
      int words = 0;
      int start = 0;
      boolean inToken = false;
      char quote = 0;
      for (int i = 0; i < text.length(); i++) {
         char c = text.charAt(i);
         if (quote != 0) {
            if (c == quote) {
               quote = 0;
            }
         } else if (c == '"' || c == '\'') {
            if (!inToken) {
               start = i;
            }

            quote = c;
            inToken = true;
         } else if (Character.isWhitespace(c)) {
            if (inToken) {
               words++;
               inToken = false;
            }

            start = i + 1;
         } else if (!inToken) {
            start = i;
            inToken = true;
         }
      }

      return new int[]{start, words};
   }
}
