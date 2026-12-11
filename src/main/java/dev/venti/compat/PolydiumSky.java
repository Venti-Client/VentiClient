package dev.venti.compat;

import dev.venti.modules.sky.CustomSkyModule;
import dev.venti.modules.spotify.SpotifyHud;
import dev.venti.modules.world.AuroraSkyModule;
import dev.venti.util.VentiChat;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;

@Environment(EnvType.CLIENT)
public final class PolydiumSky {
   private static final String SKY_FAR_PLANE = "org.polyfrost.polydium.client.perf.SkyFarPlane";
   private static final MethodHandle BLOCK_NEXT_DEFER = find("blockNextDefer", void.class);
   private static final MethodHandle IS_DRAWING = find("isDrawing", boolean.class);
   private static boolean warned;

   private PolydiumSky() {
   }

   private static MethodHandle find(String name, Class<?> returns) {
      if (!FabricLoader.getInstance().isModLoaded("polydium")) {
         return null;
      }

      try {
         Class<?> owner = Class.forName(SKY_FAR_PLANE, false, PolydiumSky.class.getClassLoader());
         return MethodHandles.publicLookup().findStatic(owner, name, MethodType.methodType(returns));
      } catch (Throwable e) {
         return null;
      }
   }

   public static void keepSkyInOrder() {
      if (BLOCK_NEXT_DEFER != null && drawsInSky()) {
         try {
            BLOCK_NEXT_DEFER.invokeExact();
         } catch (Throwable ignored) {
         }
      }
   }

   public static boolean skyDeferred() {
      if (IS_DRAWING == null) {
         return false;
      }

      boolean deferred;
      try {
         deferred = (boolean)IS_DRAWING.invokeExact();
      } catch (Throwable e) {
         return false;
      }

      if (deferred && !warned) {
         warned = true;
         VentiChat.info("Polydium's Deferred Sky is drawing the sky after the world, so Venti's sky effects are paused. Turn off Deferred Sky in Polydium to use them.");
      }

      return deferred;
   }

   private static boolean drawsInSky() {
      if (CustomSkyModule.active() != null || AuroraSkyModule.get() != null) {
         return true;
      }

      SpotifyHud spotify = SpotifyHud.active();
      return spotify != null && spotify.skyLyrics();
   }
}
