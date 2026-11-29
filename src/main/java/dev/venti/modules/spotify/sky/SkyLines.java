package dev.venti.modules.spotify.sky;

import java.util.ArrayList;
import java.util.List;

/**
 * Breaks a lyric line into 1 to 3 shorter rows for the poster-style sky layout, and into the word units the sky
 * effects move. Pure text logic with no game classes, so it can be checked on its own.
 *
 * <p>Words are split at spaces. Scripts written without spaces (Chinese, Japanese, and Korean when the line has no
 * spaces at all) are split into single characters instead, keeping closing punctuation and small kana with the
 * character before them and opening brackets with the character after them.
 */
public final class SkyLines {
   /** How much one spaceless character counts against "max words per row". */
   private static final float CHAR_WEIGHT = 0.5F;
   private static final int MAX_ROWS = 3;

   private SkyLines() {
   }

   /** A range of characters, {@code start} inclusive and {@code end} exclusive, in the original text. */
   public record Span(int start, int end) {
   }

   /** Measures how wide some text draws; used to balance the rows. */
   @FunctionalInterface
   public interface Measure {
      float width(String text);
   }

   /**
    * Splits {@code text} at word (or character, for spaceless scripts) boundaries into up to three rows of about
    * {@code maxWords} words each, as balanced in width as possible. Short lines come back as one row. The spans skip
    * the spaces between rows.
    */
   public static List<Span> split(String text, int maxWords, Measure measure) {
      List<Span> units = units(text, 0, text.length());
      List<Span> rows = new ArrayList<>();
      if (units.isEmpty()) {
         rows.add(new Span(0, text.length()));
         return rows;
      }

      float weight = 0.0F;
      for (Span unit : units) {
         weight += spaceless(text, unit) ? CHAR_WEIGHT : 1.0F;
      }

      int count = Math.min(MAX_ROWS, Math.min(units.size(), (int)Math.ceil(weight / Math.max(1, maxWords) - 1.0E-4F)));
      int n = units.size();
      if (count <= 1) {
         rows.add(new Span(units.get(0).start(), units.get(n - 1).end()));
         return rows;
      }

      float[][] widths = new float[n + 1][n + 1];
      for (int a = 0; a < n; a++) {
         for (int b = a + 1; b <= n; b++) {
            widths[a][b] = measure.width(text.substring(units.get(a).start(), units.get(b - 1).end()));
         }
      }

      int bestFirst = 1;
      int bestSecond = n;
      float bestMax = Float.MAX_VALUE;
      float bestSquares = Float.MAX_VALUE;
      if (count == 2) {
         for (int first = 1; first < n; first++) {
            float w0 = widths[0][first];
            float w1 = widths[first][n];
            float max = Math.max(w0, w1);
            float squares = w0 * w0 + w1 * w1;
            if (max < bestMax - 1.0E-3F || Math.abs(max - bestMax) <= 1.0E-3F && squares < bestSquares) {
               bestMax = max;
               bestSquares = squares;
               bestFirst = first;
            }
         }

         rows.add(new Span(units.get(0).start(), units.get(bestFirst - 1).end()));
         rows.add(new Span(units.get(bestFirst).start(), units.get(n - 1).end()));
         return rows;
      }

      for (int first = 1; first < n - 1; first++) {
         for (int second = first + 1; second < n; second++) {
            float w0 = widths[0][first];
            float w1 = widths[first][second];
            float w2 = widths[second][n];
            float max = Math.max(w0, Math.max(w1, w2));
            float squares = w0 * w0 + w1 * w1 + w2 * w2;
            if (max < bestMax - 1.0E-3F || Math.abs(max - bestMax) <= 1.0E-3F && squares < bestSquares) {
               bestMax = max;
               bestSquares = squares;
               bestFirst = first;
               bestSecond = second;
            }
         }
      }

      rows.add(new Span(units.get(0).start(), units.get(bestFirst - 1).end()));
      rows.add(new Span(units.get(bestFirst).start(), units.get(bestSecond - 1).end()));
      rows.add(new Span(units.get(bestSecond).start(), units.get(n - 1).end()));
      return rows;
   }

   /**
    * The word units between {@code from} and {@code to}: runs of non-space characters, with spaceless-script
    * characters each made their own unit. Spaces belong to no unit.
    */
   public static List<Span> units(String text, int from, int to) {
      List<Span> units = new ArrayList<>();
      boolean noSpaces = text.chars().noneMatch(Character::isWhitespace);
      int i = from;
      while (i < to) {
         int cp = text.codePointAt(i);
         if (Character.isWhitespace(cp)) {
            i += Character.charCount(cp);
            continue;
         }

         int start = i;
         while (i < to && opening(text.codePointAt(i))) {
            i += Character.charCount(text.codePointAt(i));
         }

         if (i < to && perChar(text.codePointAt(i), noSpaces)) {
            // one spaceless character, with any opening brackets before it
            i += Character.charCount(text.codePointAt(i));
         } else {
            // a run of letters (Latin, Hangul with spaces, digits...) up to a space, a spaceless character or a bracket
            while (i < to) {
               int c = text.codePointAt(i);
               if (Character.isWhitespace(c) || perChar(c, noSpaces) || opening(c) && i > start) {
                  break;
               }

               i += Character.charCount(c);
            }
         }

         while (i < to && closing(text.codePointAt(i))) {
            i += Character.charCount(text.codePointAt(i));
         }

         units.add(new Span(start, i));
      }

      return units;
   }

   private static boolean spaceless(String text, Span unit) {
      int cp = text.codePointAt(unit.start());
      while (opening(cp) && unit.start() + Character.charCount(cp) < unit.end()) {
         cp = text.codePointAt(unit.start() + Character.charCount(cp));
      }

      return perChar(cp, text.chars().noneMatch(Character::isWhitespace));
   }

   private static boolean perChar(int cp, boolean noSpaces) {
      Character.UnicodeScript script = Character.UnicodeScript.of(cp);
      return switch (script) {
         case HAN, HIRAGANA, KATAKANA, THAI, LAO, KHMER, MYANMAR -> !closing(cp);
         case HANGUL -> noSpaces;
         default -> false;
      };
   }

   private static boolean opening(int cp) {
      return "「『（【〈《〔［｛([{\"“‘".indexOf(cp) >= 0;
   }

   private static boolean closing(int cp) {
      return "、。，．・：；！？」』）】〉》〕］｝ーぁぃぅぇぉっゃゅょゎァィゥェォッャュョヮヵヶ〜…,.!?:;)]}\"”’'".indexOf(cp) >= 0;
   }
}
