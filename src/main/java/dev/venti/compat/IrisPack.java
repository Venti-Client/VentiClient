package dev.venti.compat;

import dev.venti.util.VentiChat;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;

@Environment(EnvType.CLIENT)
public final class IrisPack {
   private static final MethodHandle IN_USE = find();
   private static final Set<String> WARNED = new HashSet<>();

   private IrisPack() {
   }

   private static MethodHandle find() {
      if (!FabricLoader.getInstance().isModLoaded("iris")) {
         return null;
      }

      try {
         Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi", false, IrisPack.class.getClassLoader());
         MethodHandles.Lookup lookup = MethodHandles.publicLookup();
         MethodHandle instance = lookup.findStatic(api, "getInstance", MethodType.methodType(api));
         MethodHandle inUse = lookup.findVirtual(api, "isShaderPackInUse", MethodType.methodType(boolean.class));
         return MethodHandles.filterReturnValue(instance, inUse);
      } catch (Throwable e) {
         return null;
      }
   }

   public static boolean inUse() {
      if (IN_USE == null) {
         return false;
      }

      try {
         return (boolean)IN_USE.invoke();
      } catch (Throwable e) {
         return false;
      }
   }

   public static boolean pauses(String feature) {
      if (!inUse()) {
         WARNED.clear();
         return false;
      }

      if (WARNED.add(feature)) {
         VentiChat.info(feature + " is paused while an Iris shader pack is on, because the shader pack draws its own sky. Turn shaders off to see it.");
      }

      return true;
   }
}
