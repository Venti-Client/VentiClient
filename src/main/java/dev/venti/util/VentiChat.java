package dev.venti.util;

import dev.venti.compat.Mc;
import dev.venti.gui.Theme;
import dev.venti.modules.commands.CommandsModule;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;

public final class VentiChat {
   public static final int BLUE = 0x3D6FE8;
   public static final int ICE = 0xA9C4FF;
   public static final int GREEN = 0x6EE7A0;
   public static final int RED = 0xFF6B7A;
   public static final int MUTED = 0x8C88A3;
   public static final String[] FONTS = {"Minecraft", "Geist", "Manrope", "Rajdhani", "Silkscreen", "Jersey 10"};
   private static final String[][] FONT_FILES = {
      null,
      {"chat_geist", "chat_geist_bold"},
      {"chat_manrope", "chat_manrope_bold"},
      {"chat_rajdhani", "chat_rajdhani_bold"},
      {"chat_silkscreen", "chat_silkscreen_bold"},
      {"chat_jersey", "chat_jersey"}
   };

   private VentiChat() {
   }

   public static void send(Component message) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.gui != null) {
         Mc.chatMessage(line(message));
      }
   }

   public static void info(String text) {
      send(Component.literal(text));
   }

   public static void error(String text) {
      send(Component.literal(text).withStyle(color(RED)));
   }

   public static void success(String text) {
      send(Component.literal(text).withStyle(color(GREEN)));
   }

   public static void module(String moduleName, Component message) {
      send(Component.literal(moduleName).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(accentLight()))).append(Component.literal(" ")).append(message));
   }

   public static void toggled(String moduleName, boolean on) {
      send(
         Component.literal("Toggled ")
            .append(Component.literal(moduleName).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(accentLight()))))
            .append(Component.literal(" "))
            .append(Component.literal(on ? "on" : "off").withStyle(color(on ? GREEN : RED)))
      );
   }

   public static boolean toggleMessages() {
      CommandsModule c = CommandsModule.get();
      return c == null || c.toggleMessages();
   }

   public static MutableComponent line(Component message) {
      CommandsModule c = CommandsModule.get();
      int font = c == null ? 0 : c.fontIndex();
      boolean wholeMessage = c != null && c.fontOnWholeMessage();
      int messageColor = c == null ? 0xE4E0F5 : c.messageColor();
      MutableComponent body = Component.empty().withStyle(Style.EMPTY.withColor(TextColor.fromRgb(messageColor)));
      if (wholeMessage) {
         body = body.withStyle(style -> withFont(style, font, false));
      }

      body.append(message);
      return Component.empty().append(prefix()).append(Component.literal(" ").withStyle(color(messageColor))).append(body);
   }

   public static MutableComponent prefix() {
      CommandsModule c = CommandsModule.get();
      String text = c == null ? "Venti Client" : c.prefixText();
      String mode = c == null ? "Gradient" : c.prefixStyle();
      String brackets = c == null ? "[ ]" : c.bracketStyle();
      boolean bold = c == null || c.boldPrefix();
      int font = c == null ? 0 : c.fontIndex();
      int bracketColor = c == null ? MUTED : c.bracketColor();
      int from = c == null ? BLUE : c.colorFrom();
      int to = c == null ? ICE : c.colorTo();
      if ("Theme Accent".equals(mode)) {
         from = accent();
         to = mix(from, 0xFFFFFF, 0.55F);
      }

      boolean boldFile = bold && font > 0 && FONT_FILES[font][1] != null;
      Style base = withFont(Style.EMPTY, font, boldFile);
      Style bracketStyle = base.withColor(TextColor.fromRgb(bracketColor));
      MutableComponent out = Component.empty().withStyle(base);
      String open = "";
      String close = "";
      switch (brackets) {
         case "[ ]" -> {
            open = "[";
            close = "]";
         }
         case "⟨ ⟩" -> {
            open = "⟨";
            close = "⟩";
         }
         case "« »" -> {
            open = "«";
            close = "»";
         }
         case "» Arrow" -> close = " »";
         default -> {
         }
      }

      if (!open.isEmpty()) {
         out.append(Component.literal(open).withStyle(bracketStyle));
      }

      int[] codePoints = text.codePoints().toArray();
      int letters = 0;
      for (int cp : codePoints) {
         if (!Character.isWhitespace(cp)) {
            letters++;
         }
      }

      int index = 0;
      for (int cp : codePoints) {
         String ch = new String(Character.toChars(cp));
         if (Character.isWhitespace(cp)) {
            out.append(Component.literal(ch));
            continue;
         }

         float t = letters <= 1 ? 0.0F : index / (float)(letters - 1);
         int rgb = switch (mode) {
            case "Solid" -> from;
            case "Rainbow" -> hue(t * 0.83F, 0.5F);
            default -> mix(from, to, t);
         };
         Style style = Style.EMPTY.withColor(TextColor.fromRgb(rgb));
         if (bold && !boldFile) {
            style = style.withBold(true);
         }

         out.append(Component.literal(ch).withStyle(style));
         index++;
      }

      if (!close.isEmpty()) {
         out.append(Component.literal(close).withStyle(bracketStyle));
      }

      return out;
   }

   public static Style fontStyle(Style style, String fontName, boolean bold) {
      return withFont(style, java.util.Arrays.asList(FONTS).indexOf(fontName), bold);
   }

   public static Style popupStyle(Style style, String fontName, boolean bold) {
      int font = java.util.Arrays.asList(FONTS).indexOf(fontName);
      if (font <= 0 || font >= FONT_FILES.length) {
         return style.withBold(bold);
      }

      String file = bold && FONT_FILES[font][1] != null ? FONT_FILES[font][1] : FONT_FILES[font][0];
      return style.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("venti", "popup_" + file.substring(5))));
   }

   private static Style withFont(Style style, int font, boolean bold) {
      if (font <= 0 || font >= FONT_FILES.length) {
         return style;
      }

      String file = bold && FONT_FILES[font][1] != null ? FONT_FILES[font][1] : FONT_FILES[font][0];
      return style.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("venti", file)));
   }

   public static Style color(int rgb) {
      return Style.EMPTY.withColor(TextColor.fromRgb(rgb));
   }

   public static int accentLight() {
      return mix(accent(), 0xFFFFFF, 0.35F);
   }

   private static int accent() {
      Theme theme = Theme.get();
      return theme == null ? BLUE : theme.accentRgb();
   }

   static int mix(int a, int b, float t) {
      int r = Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
      int g = Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
      int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
      return r << 16 | g << 8 | bl;
   }

   static int hue(float h, float saturation) {
      float x = (h - (float)Math.floor(h)) * 6.0F;
      int sector = (int)x;
      float f = x - sector;
      float p = 1.0F - saturation;
      float q = 1.0F - saturation * f;
      float u = 1.0F - saturation * (1.0F - f);
      float[] rgb = switch (sector) {
         case 0 -> new float[]{1.0F, u, p};
         case 1 -> new float[]{q, 1.0F, p};
         case 2 -> new float[]{p, 1.0F, u};
         case 3 -> new float[]{p, q, 1.0F};
         case 4 -> new float[]{u, p, 1.0F};
         default -> new float[]{1.0F, p, q};
      };
      return Math.round(rgb[0] * 255.0F) << 16 | Math.round(rgb[1] * 255.0F) << 8 | Math.round(rgb[2] * 255.0F);
   }
}
