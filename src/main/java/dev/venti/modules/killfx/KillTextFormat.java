package dev.venti.modules.killfx;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/**
 * Turns a Kill Text template into a styled component.
 * Supports Minecraft {@code &} codes ({@code &c}, {@code &l}, {@code &r} ...), hex colours ({@code &#RRGGBB})
 * and gradients ({@code &#RRGGBB-#RRGGBB}, spread over the text up to the next colour code).
 */
@Environment(EnvType.CLIENT)
final class KillTextFormat {
   private KillTextFormat() {
   }

   static Component parse(String template) {
      MutableComponent out = Component.empty();
      StringBuilder run = new StringBuilder();
      Style style = Style.EMPTY;
      int[] gradient = null;
      int length = template.length();

      for (int i = 0; i < length; i++) {
         char c = template.charAt(i);
         if (c == '&' && i + 1 < length) {
            char code = template.charAt(i + 1);
            if (code == '#' && isHex(template, i + 2)) {
               flush(out, run, style, gradient);
               int from = Integer.parseInt(template.substring(i + 2, i + 8), 16);
               if (i + 9 < length && template.charAt(i + 8) == '-' && template.charAt(i + 9) == '#' && isHex(template, i + 10)) {
                  gradient = new int[]{from, Integer.parseInt(template.substring(i + 10, i + 16), 16)};
                  style = Style.EMPTY;
                  i += 15;
               } else {
                  gradient = null;
                  style = Style.EMPTY.withColor(TextColor.fromRgb(from));
                  i += 7;
               }

               continue;
            }

            ChatFormatting format = ChatFormatting.getByCode(Character.toLowerCase(code));
            if (format != null) {
               flush(out, run, style, gradient);
               // Legacy rules: a colour or &r clears the formats before it (and ends a gradient).
               if (format == ChatFormatting.RESET || TextColor.fromLegacyFormat(format) != null) {
                  gradient = null;
               }

               style = style.applyLegacyFormat(format);

               i++;
               continue;
            }
         }

         run.append(c);
      }

      flush(out, run, style, gradient);
      return out;
   }

   private static boolean isHex(String s, int start) {
      if (start + 6 > s.length()) {
         return false;
      }

      for (int i = start; i < start + 6; i++) {
         if (Character.digit(s.charAt(i), 16) < 0) {
            return false;
         }
      }

      return true;
   }

   private static void flush(MutableComponent out, StringBuilder run, Style style, int[] gradient) {
      if (run.isEmpty()) {
         return;
      }

      if (gradient == null) {
         out.append(Component.literal(run.toString()).setStyle(style));
      } else {
         int[] points = run.codePoints().toArray();
         for (int i = 0; i < points.length; i++) {
            float t = points.length == 1 ? 0.0F : (float)i / (points.length - 1);
            int rgb = lerp(gradient[0], gradient[1], t);
            out.append(Component.literal(new String(points, i, 1)).setStyle(style.withColor(TextColor.fromRgb(rgb))));
         }
      }

      run.setLength(0);
   }

   private static int lerp(int a, int b, float t) {
      int r = (int)((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
      int g = (int)((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
      int bl = (int)((a & 255) + ((b & 255) - (a & 255)) * t);
      return r << 16 | g << 8 | bl;
   }
}
