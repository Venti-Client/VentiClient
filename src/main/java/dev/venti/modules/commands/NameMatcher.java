package dev.venti.modules.commands;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Finds a module (or anything with an id and a display name) from what was typed: case, spaces, dashes, underscores
 * and quotes are ignored, so "hitfx", "Hit FX" and "hit-fx" all match. Plain Java, checked outside the game.
 */
public final class NameMatcher {
   private NameMatcher() {
   }

   public static String normalize(String text) {
      StringBuilder out = new StringBuilder(text.length());
      for (int i = 0; i < text.length(); i++) {
         char c = text.charAt(i);
         if (!Character.isWhitespace(c) && c != '-' && c != '_' && c != '"' && c != '\'' && c != '.') {
            out.append(Character.toLowerCase(c));
         }
      }

      return out.toString().toLowerCase(Locale.ROOT);
   }

   /** The outcome of a lookup: the item, or the closest name to suggest when nothing matched. */
   public record Result<T>(T match, List<T> ambiguous, T suggestion) {
   }

   public static <T> Result<T> find(String query, List<T> items, Function<T, String> id, Function<T, String> name) {
      String q = normalize(query);
      if (q.isEmpty()) {
         return new Result<>(null, List.of(), null);
      }

      for (T item : items) {
         if (normalize(id.apply(item)).equals(q) || normalize(name.apply(item)).equals(q)) {
            return new Result<>(item, List.of(), null);
         }
      }

      // Otherwise a unique start: "-t weath" finds Weather Notifier.
      List<T> starts = new ArrayList<>();
      for (T item : items) {
         if (normalize(id.apply(item)).startsWith(q) || normalize(name.apply(item)).startsWith(q)) {
            starts.add(item);
         }
      }

      if (starts.size() == 1) {
         return new Result<>(starts.get(0), List.of(), null);
      } else if (starts.size() > 1) {
         return new Result<>(null, starts, null);
      }

      T best = null;
      int bestDistance = Integer.MAX_VALUE;
      for (T item : items) {
         int d = Math.min(distance(q, normalize(id.apply(item))), distance(q, normalize(name.apply(item))));
         if (d < bestDistance) {
            bestDistance = d;
            best = item;
         }
      }

      int allowed = Math.max(2, q.length() / 3);
      return new Result<>(null, List.of(), bestDistance <= allowed ? best : null);
   }

   /** Levenshtein distance with adjacent swaps counted as one edit ("hitxf" is one away from "hitfx"). */
   public static int distance(String a, String b) {
      int[][] d = new int[a.length() + 1][b.length() + 1];
      for (int i = 0; i <= a.length(); i++) {
         d[i][0] = i;
      }

      for (int j = 0; j <= b.length(); j++) {
         d[0][j] = j;
      }

      for (int i = 1; i <= a.length(); i++) {
         for (int j = 1; j <= b.length(); j++) {
            int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
            d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
            if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
               d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
            }
         }
      }

      return d[a.length()][b.length()];
   }
}
