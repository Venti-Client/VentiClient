package dev.venti.modules.hud;

import dev.venti.compat.Gfx;
import dev.venti.compat.Mc;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2fStack;

@Environment(EnvType.CLIENT)
public final class PopupOverlay {
   private record Popup(Component title, Component subtitle, float scale, float seconds, boolean shadow, long start) {
   }

   private static Popup current;

   private PopupOverlay() {
   }

   public static void show(Component title, Component subtitle, float scale, float seconds, boolean shadow) {
      current = new Popup(title, subtitle, scale, seconds, shadow, System.currentTimeMillis());
   }

   public static void render(Gfx g) {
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
      float pop = 1.0F + 0.35F * (1.0F - ease);
      Font font = Minecraft.getInstance().font;
      int color = a << 24 | 0xFFFFFF;
      Matrix3x2fStack pose = g.pose();
      pose.pushMatrix();
      pose.translate(g.guiWidth() / 2.0F, g.guiHeight() / 2.0F);
      pose.pushMatrix();
      float titleScale = 4.0F * popup.scale() * pop;
      pose.scale(titleScale, titleScale);
      g.text(font, popup.title(), -font.width(popup.title()) / 2, -10, color, popup.shadow());
      pose.popMatrix();
      if (popup.subtitle() != null) {
         pose.pushMatrix();
         float subScale = 2.0F * popup.scale();
         pose.scale(subScale, subScale);
         g.text(font, popup.subtitle(), -font.width(popup.subtitle()) / 2, 5, color, popup.shadow());
         pose.popMatrix();
      }

      pose.popMatrix();
   }
}
