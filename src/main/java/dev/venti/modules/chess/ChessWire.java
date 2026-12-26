package dev.venti.modules.chess;

import java.util.Locale;

final class ChessWire {
   static final String TAG = "#vc1";

   private ChessWire() {
   }

   static int find(String text) {
      int at = text.indexOf(TAG);
      while (at >= 0) {
         int end = at + TAG.length();
         if (end < text.length() && Character.isWhitespace(text.charAt(end))) {
            return at;
         }

         at = text.indexOf(TAG, end);
      }

      return -1;
   }

   static String[] parse(String text) {
      int at = find(text);
      if (at < 0) {
         return null;
      }

      String[] raw = text.substring(at + TAG.length()).trim().split("\\s+");
      if (raw.length < 4) {
         return new String[0];
      }

      String[] p = raw.clone();
      p[0] = p[0].replaceAll("[^A-Za-z0-9]", "");
      p[1] = name(p[1]);
      p[2] = name(p[2]);
      p[3] = p[3].toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
      return p;
   }

   static String tag(String name) {
      long h = 1125899906842597L;
      for (char ch : name.toLowerCase(Locale.ROOT).toCharArray()) {
         h = 31L * h + ch;
      }

      return Long.toString(h & 0x3FFFFFFFL | 0x40000000L, 36);
   }

   static String name(String raw) {
      return raw.replaceAll("[^A-Za-z0-9_]", "");
   }

   static boolean contains(String prefix, String name) {
      return prefix.toLowerCase(Locale.ROOT).contains(name.toLowerCase(Locale.ROOT));
   }
}
