package dev.venti.module;

import dev.venti.compat.Mc;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
//? if >=26.3 {
/*import dev.venti.compat.Keys;
*///?} else {
import org.lwjgl.glfw.GLFW;
//?}

/** Every module, in GUI order. Register in {@link dev.venti.VentiClient}. */
public final class Modules {
   private static final List<Module> ALL = new ArrayList<>();
   private static boolean[] bindDown = new boolean[0];

   private Modules() {
   }

   public static <M extends Module> M register(M module) {
      ALL.add(module);
      module.settings().load();
      bindDown = new boolean[ALL.size()];
      return module;
   }

   public static List<Module> all() {
      return Collections.unmodifiableList(ALL);
   }

   /** How menus and lists show modules: by category (in {@link ModuleCategory} order), then A to Z by display name. */
   public static final Comparator<Module> DISPLAY_ORDER = Comparator.<Module>comparingInt(module -> module.category().ordinal())
      .thenComparing(Module::name, String.CASE_INSENSITIVE_ORDER);

   /** Every module in {@link #DISPLAY_ORDER}, independent of registration order. */
   public static List<Module> sorted() {
      List<Module> out = new ArrayList<>(ALL);
      out.sort(DISPLAY_ORDER);
      return out;
   }

   @SuppressWarnings("unchecked")
   public static <M extends Module> M get(Class<M> type) {
      for (Module module : ALL) {
         if (type.isInstance(module)) {
            return (M)module;
         }
      }

      return null;
   }

   public static void startAll() {
      ALL.forEach(Module::sync);
   }

   public static void stopAll() {
      ALL.forEach(Module::shutdown);
   }

   public static void tick(Minecraft client) {
      boolean acceptBinds = Mc.screen() == null && client.isWindowActive();
      long window = client.getWindow().handle();

      for (int i = 0; i < ALL.size(); i++) {
         Module module = ALL.get(i);
         int key = module.settings().bind;
         //? if >=26.3 {
         /*boolean down = key > 0 && Keys.isDown(key);
         *///?} else {
         boolean down = key > 0 && GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS;
         //?}
         if (down && !bindDown[i] && acceptBinds) {
            module.toggle();
         }

         bindDown[i] = down;
         module.tick();
      }
   }
}
