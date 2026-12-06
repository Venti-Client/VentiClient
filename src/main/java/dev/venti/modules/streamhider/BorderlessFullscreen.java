package dev.venti.modules.streamhider;

import com.mojang.blaze3d.platform.Window;
import com.sun.jna.Platform;
import net.minecraft.client.Minecraft;

public final class BorderlessFullscreen {
   private BorderlessFullscreen() {
   }

   public static boolean wanted() {
      return Platform.isWindows() && StreamHiderModule.wantsBorderless();
   }

   public static void tick() {
      Minecraft mc = Minecraft.getInstance();
      if (mc == null) {
         return;
      }

      //? if >=26.3 {
      /*      Window window = mc.getWindow();
      if (window != null) {
         ((Switchable)(Object)window).venti$sync(wanted());
      }
      *///?} else {
      Window window = mc.getWindow();
      if (window != null && window.isFullscreen()) {
         Switchable switchable = (Switchable)(Object)window;
         if (wanted() != switchable.venti$isBorderless()) {
            switchable.venti$reapplyMode();
         }
      }
      //?}
   }

   public interface Switchable {
      boolean venti$isBorderless();

      void venti$reapplyMode();
      //? if >=26.3 {

      /*      void venti$sync(boolean wanted);
      *///?}
   }
}
