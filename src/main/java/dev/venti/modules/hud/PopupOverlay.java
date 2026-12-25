package dev.venti.modules.hud;

import dev.venti.compat.Gfx;
import dev.venti.compat.Mc;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import org.joml.Matrix3x2fStack;

@Environment(EnvType.CLIENT)
public final class PopupOverlay {
   private record Popup(Component title, Component subtitle, float scale, float seconds, boolean shadow, String effect, boolean animateSub, float speed, long start) {
   }

   private record Glyph(Component text, int width) {
   }

   public static final String[] EFFECTS = {"None", "Swirl", "Wave", "Bounce", "Typewriter", "Shake"};

   private static Popup current;

   private PopupOverlay() {
   }

   private record Drop(String emoji, float x, float speed, float size, float wobble, float delay, float spin) {
   }

   private static final java.util.List<Drop> RAIN = new java.util.ArrayList<>();
   private static long rainStart;
   private static float rainSeconds;

   public static void rain(String[] emojis, int count, float seconds) {
      java.util.Random random = new java.util.Random();
      RAIN.clear();
      for (int i = 0; i < count; i++) {
         RAIN.add(new Drop(
            emojis[random.nextInt(emojis.length)], random.nextFloat(), 0.55F + random.nextFloat() * 0.7F, 1.6F + random.nextFloat() * 2.2F,
            random.nextFloat() * 6.2832F, random.nextFloat() * 0.9F, (random.nextFloat() - 0.5F) * 0.8F
         ));
      }

      rainStart = System.currentTimeMillis();
      rainSeconds = seconds;
   }

   private static void drawRain(Gfx g) {
      if (RAIN.isEmpty()) {
         return;
      }

      float t = (System.currentTimeMillis() - rainStart) / 1000.0F;
      if (t >= rainSeconds) {
         RAIN.clear();
         return;
      }

      Font font = Minecraft.getInstance().font;
      Matrix3x2fStack pose = g.pose();
      float w = g.guiWidth();
      float h = g.guiHeight();
      for (Drop drop : RAIN) {
         float life = t - drop.delay();
         if (life <= 0.0F) {
            continue;
         }

         float span = rainSeconds - drop.delay();
         float k = life / span;
         float alpha = Math.min(1.0F, life / 0.25F) * Math.min(1.0F, (span - life) / 0.6F);
         int a = Math.round(Math.max(0.0F, alpha) * 255.0F);
         if (a < 10) {
            continue;
         }

         float x = drop.x() * w + (float)Math.sin(drop.wobble() + life * 3.0F) * 14.0F;
         float y = h + 20.0F - k * (h + 60.0F) * drop.speed() * 1.4F;
         Component text = Component.literal(drop.emoji()).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(0xFFD84D)));
         pose.pushMatrix();
         pose.translate(x, y);
         pose.rotate(drop.spin() * (float)Math.sin(life * 4.0F + drop.wobble()));
         pose.scale(drop.size(), drop.size());
         g.text(font, text, -font.width(text) / 2, -4, a << 24 | 0xFFFFFF, true);
         pose.popMatrix();
      }
   }

   public static boolean showing(Component title) {
      Popup popup = current;
      return popup != null && popup.title() == title;
   }

   public static void hold(Component title, float secondsLeft) {
      Popup popup = current;
      if (popup != null && popup.title() == title) {
         float elapsed = (System.currentTimeMillis() - popup.start()) / 1000.0F;
         float wanted = elapsed + secondsLeft;
         if (wanted > popup.seconds()) {
            current = new Popup(popup.title(), popup.subtitle(), popup.scale(), wanted, popup.shadow(), popup.effect(), popup.animateSub(), popup.speed(), popup.start());
         }
      }
   }

   public static void show(Component title, Component subtitle, float scale, float seconds, boolean shadow, String effect, boolean animateSub, float speed) {
      current = new Popup(title, subtitle, scale, seconds, shadow, effect, animateSub, speed, System.currentTimeMillis());
   }

   public static void render(Gfx g) {
      if (!Mc.hudHidden()) {
         drawRain(g);
      }

      Popup popup = current;
      if (popup == null || Mc.hudHidden()) {
         return;
      }

      float t = (System.currentTimeMillis() - popup.start()) / 1000.0F;
      if (t >= popup.seconds()) {
         current = null;
         return;
      }

      float fadeIn = Math.min(1.0F, t / 0.15F);
      float fadeOut = Math.min(1.0F, (popup.seconds() - t) / 0.45F);
      float alpha = Math.min(fadeIn, fadeOut);
      int a = Math.round(alpha * 255.0F);
      if (a < 10) {
         return;
      }

      float grow = Math.min(1.0F, t / 0.22F);
      float ease = 1.0F - (1.0F - grow) * (1.0F - grow) * (1.0F - grow);
      boolean plain = "None".equals(popup.effect());
      float pop = plain ? 1.0F + 0.35F * (1.0F - ease) : 1.0F;
      Font font = Minecraft.getInstance().font;
      Matrix3x2fStack pose = g.pose();
      pose.pushMatrix();
      pose.translate(g.guiWidth() / 2.0F, g.guiHeight() / 2.0F);
      pose.pushMatrix();
      float titleScale = 3.0F * popup.scale() * pop;
      pose.scale(titleScale, titleScale);
      if (plain) {
         draw(g, font, popup.title(), -font.width(popup.title()) / 2, -11, a, popup.shadow());
      } else {
         animated(g, font, popup.title(), -11, alpha, popup, t, 0.0F);
      }

      pose.popMatrix();
      if (popup.subtitle() != null) {
         pose.pushMatrix();
         float subScale = 2.25F * popup.scale();
         pose.scale(subScale, subScale);
         if (plain || !popup.animateSub()) {
            draw(g, font, popup.subtitle(), -font.width(popup.subtitle()) / 2, 5, a, popup.shadow());
         } else {
            animated(g, font, popup.subtitle(), 5, alpha, popup, t, 0.18F);
         }

         pose.popMatrix();
      }

      pose.popMatrix();
   }

   private static void animated(Gfx g, Font font, Component text, int y, float alpha, Popup popup, float t, float delay) {
      List<Glyph> glyphs = glyphs(font, text);
      int total = 0;
      for (Glyph glyph : glyphs) {
         total += glyph.width();
      }

      float sp = popup.speed();
      float time = Math.max(0.0F, t - delay) * sp;
      float left = (popup.seconds() - t) * sp;
      int n = glyphs.size();
      float x = -total / 2.0F;
      Matrix3x2fStack pose = g.pose();
      for (int i = 0; i < n; i++) {
         Glyph glyph = glyphs.get(i);
         float w = glyph.width();
         float dx = 0.0F;
         float dy = 0.0F;
         float rot = 0.0F;
         float k = 1.0F;
         switch (popup.effect()) {
            case "Swirl" -> {
               float in = clamp((time - i * 0.035F) / 0.6F);
               float out = clamp((left - (n - 1 - i) * 0.02F) / 0.45F);
               float e = 1.0F - cube(1.0F - Math.min(in, out));
               float angle = (1.0F - e) * 5.5F + i * 0.6F;
               float radius = (1.0F - e) * 30.0F;
               float spin = time * 2.6F + i * 0.55F;
               dx = (float)Math.cos(angle) * radius + (float)Math.cos(spin) * 0.8F;
               dy = (float)Math.sin(angle) * radius + (float)Math.sin(spin) * 0.8F;
               rot = (1.0F - e) * -6.2832F + (float)Math.sin(spin) * 0.07F;
               k = Math.min(in, out);
            }
            case "Wave" -> dy = (float)Math.sin(time * 6.0F - i * 0.45F) * 1.4F;
            case "Bounce" -> {
               float in = clamp((time - i * 0.05F) / 0.5F);
               dy = -(1.0F - bounce(in)) * 14.0F;
               k = Math.min(1.0F, in * 3.0F);
            }
            case "Typewriter" -> {
               float shown = time * 22.0F - i;
               k = clamp(shown);
               dy = (1.0F - clamp(shown * 0.5F)) * -2.0F;
            }
            case "Shake" -> {
               float strength = 0.25F + 0.9F * (1.0F - clamp(time / 0.5F));
               dx = (float)Math.sin(time * 41.0F + i * 7.3F) * strength;
               dy = (float)Math.cos(time * 37.0F + i * 4.1F) * strength;
               rot = (float)Math.sin(time * 29.0F + i * 3.7F) * 0.04F * strength;
            }
            default -> {
            }
         }

         int a = Math.round(alpha * k * 255.0F);
         if (a >= 10) {
            pose.pushMatrix();
            pose.translate(x + w / 2.0F + dx, y + 4.0F + dy);
            if (rot != 0.0F) {
               pose.rotate(rot);
            }

            pose.translate(-w / 2.0F, -4.0F);
            draw(g, font, glyph.text(), 0, 0, a, popup.shadow());
            pose.popMatrix();
         }

         x += w;
      }
   }

   private static List<Glyph> glyphs(Font font, Component text) {
      List<Glyph> out = new ArrayList<>();
      text.visit((style, part) -> {
         part.codePoints().forEach(cp -> {
            Component one = Component.literal(new String(Character.toChars(cp))).withStyle(style);
            out.add(new Glyph(one, font.width(one)));
         });
         return Optional.empty();
      }, Style.EMPTY);
      return out;
   }

   private static float clamp(float v) {
      return Math.max(0.0F, Math.min(1.0F, v));
   }

   private static float cube(float v) {
      return v * v * v;
   }

   private static float bounce(float v) {
      if (v < 0.3636F) {
         return 7.5625F * v * v;
      } else if (v < 0.7273F) {
         v -= 0.5454F;
         return 7.5625F * v * v + 0.75F;
      } else if (v < 0.9091F) {
         v -= 0.8182F;
         return 7.5625F * v * v + 0.9375F;
      } else {
         v -= 0.9545F;
         return 7.5625F * v * v + 0.984375F;
      }
   }

   private static void draw(Gfx g, Font font, Component text, int x, int y, int a, boolean shadow) {
      if (shadow) {
         Component dark = tint(text, 0x0A0612);
         Matrix3x2fStack pose = g.pose();
         float[][] offsets = {
            {0.3F, 0.0F, 0.22F}, {-0.3F, 0.0F, 0.22F}, {0.0F, 0.3F, 0.22F}, {0.0F, -0.3F, 0.22F},
            {0.22F, 0.22F, 0.18F}, {-0.22F, 0.22F, 0.18F}, {0.22F, -0.22F, 0.18F}, {-0.22F, -0.22F, 0.18F},
            {0.35F, 0.6F, 0.45F}, {0.55F, 0.9F, 0.2F}
         };
         for (float[] o : offsets) {
            pose.pushMatrix();
            pose.translate(o[0], o[1]);
            g.text(font, dark, x, y, Math.round(a * o[2]) << 24 | 0x0A0612, false);
            pose.popMatrix();
         }
      }

      g.text(font, text, x, y, a << 24 | 0xFFFFFF, false);
   }

   private static Component tint(Component text, int rgb) {
      MutableComponent out = Component.empty();
      text.visit((style, part) -> {
         out.append(Component.literal(part).withStyle(style.withColor(TextColor.fromRgb(rgb))));
         return Optional.empty();
      }, Style.EMPTY);
      return out;
   }
}
