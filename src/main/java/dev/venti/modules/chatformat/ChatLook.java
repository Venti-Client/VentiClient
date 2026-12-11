package dev.venti.modules.chatformat;

import dev.venti.util.VentiChat;
import dev.venti.util.VentiRanks;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

public final class ChatLook {
   public static final int TEXT = 0xE6E4EE;
   public static final String[] LAYOUTS = {"Arrow", "Compact", "Classic"};
   public static final String[] ICONS = {"✉", "✦", "➤", "●", "❀", "▸", "»", "None"};
   public static final String[] ARROWS = {"→", "»", "➜", "▸", "⇢", "-"};
   public static final String[] SEPARATORS = {":", "»", "▸", "|", "—"};
   public static final String[] WRAPS = {"None", "[ ]", "( )", "⟨ ⟩", "« »"};
   public static final String[] NAMES = {"Tinted", "Accent", "White"};
   public static final String[] RANKS = {"Gradient", "Solid", "Muted", "Hidden"};
   public static final String[] TOGGLES = {"Toggled Name on", "Name » on", "Name: Enabled", "✔ Name", "Name [ON]"};

   private ChatLook() {
   }

   private static ChatFormatModule active() {
      ChatFormatModule m = ChatFormatModule.get();
      return m != null && m.isEnabled() ? m : null;
   }

   static String layout() {
      ChatFormatModule m = active();
      return m == null ? "Arrow" : m.layout();
   }

   private static String icon() {
      ChatFormatModule m = active();
      String icon = m == null ? "✉" : m.icon();
      return "None".equals(icon) ? "" : icon;
   }

   private static String arrow() {
      ChatFormatModule m = active();
      return m == null ? "→" : m.arrow();
   }

   private static String separator() {
      ChatFormatModule m = active();
      String sep = m == null ? ":" : m.separator();
      return ":".equals(sep) ? ": " : " " + sep + " ";
   }

   private static String[] wrap() {
      ChatFormatModule m = active();
      String wrap = m == null ? "None" : m.wrap();
      return switch (wrap) {
         case "[ ]" -> new String[]{"[", "]"};
         case "( )" -> new String[]{"(", ")"};
         case "⟨ ⟩" -> new String[]{"⟨", "⟩"};
         case "« »" -> new String[]{"«", "»"};
         default -> null;
      };
   }

   public static int text() {
      ChatFormatModule m = active();
      return m == null ? TEXT : m.textColor();
   }

   public static int muted() {
      ChatFormatModule m = active();
      return m == null ? VentiChat.MUTED : m.mutedColor();
   }

   private static boolean italic() {
      ChatFormatModule m = active();
      return m != null && m.italic();
   }

   public static int nameRgb(int color, float tint) {
      ChatFormatModule m = active();
      String mode = m == null ? "Tinted" : m.names();
      return switch (mode) {
         case "Accent" -> color;
         case "White" -> 0xFFFFFF;
         default -> mix(color, 0xFFFFFF, tint);
      };
   }

   public static MutableComponent rankTag(VentiRanks.Rank rank) {
      if (rank == null) {
         return Component.empty();
      }

      ChatFormatModule m = active();
      String mode = m == null ? "Gradient" : m.rankTags();
      Style hover = Style.EMPTY.withHoverEvent(new HoverEvent.ShowText(Component.literal(rank.title == null ? rank.label : rank.title)));
      return switch (mode) {
         case "Hidden" -> Component.empty();
         case "Solid" -> Component.literal(rank.label).withStyle(hover.withBold(rank.bold).withColor(TextColor.fromRgb(rank.colorAt(0.0F))))
            .append(Component.literal(" ").withStyle(hover));
         case "Muted" -> Component.literal(rank.label).withStyle(hover.withColor(TextColor.fromRgb(muted())))
            .append(Component.literal(" ").withStyle(hover));
         default -> VentiRanks.tag(rank);
      };
   }

   public static MutableComponent party(MutableComponent name, String body, int color) {
      ChatFormatModule m = active();
      String label = m == null ? "◆ Party" : m.partyLabel().strip();
      boolean bold = m == null || m.partyBold();
      MutableComponent out = Component.empty();
      if (!label.isEmpty()) {
         String[] wrap = wrap();
         Style labelStyle = Style.EMPTY.withColor(TextColor.fromRgb(color)).withBold(bold);
         if (wrap != null) {
            out.append(Component.literal(wrap[0]).withStyle(VentiChat.color(muted())));
            out.append(Component.literal(label).withStyle(labelStyle));
            out.append(Component.literal(wrap[1] + " ").withStyle(VentiChat.color(muted())));
         } else {
            out.append(Component.literal(label + " ").withStyle(labelStyle));
         }
      }

      return out.append(name).append(Component.literal(separator()).withStyle(VentiChat.color(muted()))).append(Component.literal(body).withStyle(VentiChat.color(text())));
   }

   public static MutableComponent partyTo(String name) {
      return Component.literal(" · to " + name).withStyle(VentiChat.color(muted()));
   }

   public static MutableComponent incoming(MutableComponent rank, MutableComponent name, String body, int color) {
      MutableComponent out = root();
      String icon = icon();
      switch (layout()) {
         case "Classic" -> {
            Style c = VentiChat.color(color);
            return out.append(rank).append(name).append(Component.literal(" whispers to you: ").withStyle(c)).append(Component.literal(body).withStyle(c));
         }
         case "Compact" -> {
            if (!icon.isEmpty()) {
               out.append(Component.literal(icon + " ").withStyle(VentiChat.color(color)));
            }

            return out.append(rank).append(name).append(Component.literal(separator()).withStyle(VentiChat.color(muted()))).append(Component.literal(body).withStyle(VentiChat.color(text())));
         }
         default -> {
            if (!icon.isEmpty()) {
               out.append(Component.literal(icon + " ").withStyle(VentiChat.color(color)));
            }

            String[] wrap = wrap();
            if (wrap != null) {
               out.append(Component.literal(wrap[0]).withStyle(VentiChat.color(muted())));
            }

            out.append(rank).append(name)
               .append(Component.literal(" " + arrow() + " ").withStyle(VentiChat.color(color)))
               .append(Component.literal("you").withStyle(VentiChat.color(muted())));
            if (wrap != null) {
               out.append(Component.literal(wrap[1] + " ").withStyle(VentiChat.color(muted())));
            } else {
               out.append(Component.literal(separator()).withStyle(VentiChat.color(muted())));
            }

            return out.append(Component.literal(body).withStyle(VentiChat.color(text())));
         }
      }
   }

   public static MutableComponent outgoing(MutableComponent rank, MutableComponent name, String body, int color) {
      MutableComponent out = root();
      String icon = icon();
      switch (layout()) {
         case "Classic" -> {
            Style c = VentiChat.color(color);
            return out.append(Component.literal("You whisper to ").withStyle(c)).append(rank).append(name).append(Component.literal(": ").withStyle(c)).append(Component.literal(body).withStyle(c));
         }
         case "Compact" -> {
            out.append(Component.literal((icon.isEmpty() ? "" : icon + " ") + arrow() + " ").withStyle(VentiChat.color(color)));
            return out.append(rank).append(name).append(Component.literal(separator()).withStyle(VentiChat.color(muted()))).append(Component.literal(body).withStyle(VentiChat.color(text())));
         }
         default -> {
            if (!icon.isEmpty()) {
               out.append(Component.literal(icon + " ").withStyle(VentiChat.color(color)));
            }

            String[] wrap = wrap();
            if (wrap != null) {
               out.append(Component.literal(wrap[0]).withStyle(VentiChat.color(muted())));
            }

            out.append(Component.literal("you").withStyle(VentiChat.color(muted())))
               .append(Component.literal(" " + arrow() + " ").withStyle(VentiChat.color(color)))
               .append(rank).append(name);
            if (wrap != null) {
               out.append(Component.literal(wrap[1] + " ").withStyle(VentiChat.color(muted())));
            } else {
               out.append(Component.literal(separator()).withStyle(VentiChat.color(muted())));
            }

            return out.append(Component.literal(body).withStyle(VentiChat.color(text())));
         }
      }
   }

   private static MutableComponent root() {
      return italic() || "Classic".equals(layout()) ? Component.empty().withStyle(Style.EMPTY.withItalic(true)) : Component.empty();
   }

   public static MutableComponent toggled(String moduleName, boolean on) {
      ChatFormatModule m = active();
      String mode = m == null ? TOGGLES[0] : m.toggleStyle();
      Style name = Style.EMPTY.withColor(TextColor.fromRgb(VentiChat.accentLight()));
      Style state = VentiChat.color(on ? VentiChat.GREEN : VentiChat.RED);
      Style dim = VentiChat.color(muted());
      return switch (mode) {
         case "Name » on" -> Component.literal(moduleName).withStyle(name).append(Component.literal(" » ").withStyle(dim)).append(Component.literal(on ? "on" : "off").withStyle(state));
         case "Name: Enabled" -> Component.literal(moduleName).withStyle(name).append(Component.literal(": ").withStyle(dim)).append(Component.literal(on ? "Enabled" : "Disabled").withStyle(state));
         case "✔ Name" -> Component.literal(on ? "✔ " : "✖ ").withStyle(state).append(Component.literal(moduleName).withStyle(name));
         case "Name [ON]" -> Component.literal(moduleName).withStyle(name).append(Component.literal(" [").withStyle(dim)).append(Component.literal(on ? "ON" : "OFF").withStyle(state.withBold(true))).append(Component.literal("]").withStyle(dim));
         default -> Component.literal("Toggled ").append(Component.literal(moduleName).withStyle(name)).append(Component.literal(" ")).append(Component.literal(on ? "on" : "off").withStyle(state));
      };
   }

   static int mix(int a, int b, float t) {
      int r = Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
      int g = Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
      int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
      return r << 16 | g << 8 | bl;
   }
}
