//? if >=26.3 {
/*package dev.venti.compat;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public final class Keys {
   public static final int GLFW_KEY_COUNT = 349;
   public static final int GLFW_KEY_SPACE = 32;
   public static final int GLFW_KEY_ESCAPE = 256;
   public static final int GLFW_KEY_BACKSPACE = 259;
   private static final int[] TO_SCANCODE = new int[GLFW_KEY_COUNT];
   private static final int[] TO_GLFW = new int[512];

   static {
      map(32, 44);
      map(39, 52);
      map(44, 54);
      map(45, 45);
      map(46, 55);
      map(47, 56);
      map(48, 39);
      for (int i = 1; i <= 9; i++) {
         map(48 + i, 29 + i);
      }

      map(59, 51);
      map(61, 46);
      for (int i = 0; i < 26; i++) {
         map(65 + i, 4 + i);
      }

      map(91, 47);
      map(92, 49);
      map(93, 48);
      map(96, 53);
      map(161, 100);
      map(256, 41);
      map(257, 40);
      map(258, 43);
      map(259, 42);
      map(260, 73);
      map(261, 76);
      map(262, 79);
      map(263, 80);
      map(264, 81);
      map(265, 82);
      map(266, 75);
      map(267, 78);
      map(268, 74);
      map(269, 77);
      map(280, 57);
      map(281, 71);
      map(282, 83);
      map(283, 70);
      map(284, 72);
      for (int i = 0; i < 12; i++) {
         map(290 + i, 58 + i);
         map(302 + i, 104 + i);
      }

      map(320, 98);
      for (int i = 1; i <= 9; i++) {
         map(320 + i, 88 + i);
      }

      map(330, 99);
      map(331, 84);
      map(332, 85);
      map(333, 86);
      map(334, 87);
      map(335, 88);
      map(336, 103);
      map(340, 225);
      map(341, 224);
      map(342, 226);
      map(343, 227);
      map(344, 229);
      map(345, 228);
      map(346, 230);
      map(347, 231);
      map(348, 101);
   }

   private Keys() {
   }

   private static void map(int glfw, int scancode) {
      TO_SCANCODE[glfw] = scancode;
      TO_GLFW[scancode] = glfw;
   }

   public static int scancode(int glfwKey) {
      return glfwKey > 0 && glfwKey < GLFW_KEY_COUNT ? TO_SCANCODE[glfwKey] : 0;
   }

   public static int glfwKey(int scancode) {
      int glfw = scancode > 0 && scancode < TO_GLFW.length ? TO_GLFW[scancode] : 0;
      return glfw > 0 ? glfw : -1;
   }

   public static boolean isDown(int glfwKey) {
      int scancode = scancode(glfwKey);
      return scancode > 0 && InputConstants.isKeyDown(scancode);
   }

   public static boolean[] glfwKeysDown() {
      boolean[] down = new boolean[GLFW_KEY_COUNT];
      for (int key = GLFW_KEY_SPACE; key < GLFW_KEY_COUNT; key++) {
         down[key] = isDown(key);
      }

      return down;
   }

   public static String name(int glfwKey) {
      int scancode = scancode(glfwKey);
      return InputConstants.Type.KEYSYM.getOrCreate(scancode).getDisplayName().getString().toUpperCase(Locale.ROOT);
   }
}
*///?}
