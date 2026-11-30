package dev.venti.modules.commands;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Key names for "-bind". Module binds are stored as GLFW key codes on every Minecraft version (26.3 translates them to
 * SDL scancodes in {@code compat/Keys}), so this table is plain Java and the same everywhere.
 */
public final class KeyNames {
   /** Returned by {@link #parse} for "none", "clear" and the like. */
   public static final int NONE = -1;
   /** Returned by {@link #parse} for names that aren't keys. */
   public static final int UNKNOWN = Integer.MIN_VALUE;
   /** Returned by {@link #parse} for mouse buttons, which module binds don't support. */
   public static final int MOUSE = Integer.MIN_VALUE + 1;
   private static final Map<String, Integer> BY_NAME = new HashMap<>();
   private static final Map<Integer, String> NAMES = new LinkedHashMap<>();

   private KeyNames() {
   }

   private static void key(int code, String name, String... aliases) {
      NAMES.put(code, name);
      BY_NAME.put(name, code);
      for (String alias : aliases) {
         BY_NAME.put(alias, code);
      }
   }

   static {
      for (char c = 'A'; c <= 'Z'; c++) {
         key(c, String.valueOf(c));
      }

      for (int i = 0; i <= 9; i++) {
         key(48 + i, String.valueOf(i));
      }

      for (int i = 1; i <= 25; i++) {
         key(289 + i, "F" + i);
      }

      key(32, "SPACE");
      key(257, "ENTER", "RETURN");
      key(258, "TAB");
      key(260, "INSERT", "INS");
      key(261, "DELETE", "DEL");
      key(262, "RIGHT", "RIGHTARROW", "ARROWRIGHT");
      key(263, "LEFT", "LEFTARROW", "ARROWLEFT");
      key(264, "DOWN", "DOWNARROW", "ARROWDOWN");
      key(265, "UP", "UPARROW", "ARROWUP");
      key(266, "PAGEUP", "PGUP");
      key(267, "PAGEDOWN", "PGDN", "PGDOWN");
      key(268, "HOME");
      key(269, "END");
      key(280, "CAPSLOCK", "CAPS");
      key(281, "SCROLLLOCK");
      key(282, "NUMLOCK");
      key(283, "PRINTSCREEN", "PRTSC", "PRINT");
      key(284, "PAUSE");
      for (int i = 0; i <= 9; i++) {
         key(320 + i, "KP" + i, "NUMPAD" + i, "NUM" + i);
      }

      key(330, "KPDECIMAL", "NUMPADDECIMAL", "KPPERIOD");
      key(331, "KPDIVIDE", "NUMPADDIVIDE");
      key(332, "KPMULTIPLY", "NUMPADMULTIPLY");
      key(333, "KPSUBTRACT", "KPMINUS", "NUMPADSUBTRACT");
      key(334, "KPADD", "KPPLUS", "NUMPADADD");
      key(335, "KPENTER", "NUMPADENTER");
      key(336, "KPEQUAL", "NUMPADEQUAL");
      key(340, "LSHIFT", "LEFTSHIFT", "SHIFT");
      key(341, "LCTRL", "LEFTCTRL", "LCONTROL", "LEFTCONTROL", "CTRL", "CONTROL");
      key(342, "LALT", "LEFTALT", "ALT");
      key(343, "LSUPER", "LWIN", "LEFTSUPER", "LCMD");
      key(344, "RSHIFT", "RIGHTSHIFT");
      key(345, "RCTRL", "RIGHTCTRL", "RCONTROL", "RIGHTCONTROL");
      key(346, "RALT", "RIGHTALT", "ALTGR");
      key(347, "RSUPER", "RWIN", "RIGHTSUPER", "RCMD");
      key(348, "MENU");
      key(39, "APOSTROPHE", "'", "QUOTE");
      key(44, "COMMA", ",");
      key(45, "MINUS", "-", "DASH");
      key(46, "PERIOD", ".", "DOT");
      key(47, "SLASH", "/");
      key(59, "SEMICOLON", ";");
      key(61, "EQUAL", "=", "EQUALS");
      key(91, "LBRACKET", "[", "LEFTBRACKET");
      key(92, "BACKSLASH", "\\");
      key(93, "RBRACKET", "]", "RIGHTBRACKET");
      key(96, "GRAVE", "`", "BACKTICK", "TILDE", "~");
      key(161, "WORLD1");
   }

   /** The GLFW key code for a typed name, or {@link #NONE}, {@link #MOUSE} or {@link #UNKNOWN}. */
   public static int parse(String typed) {
      if (typed == null) {
         return UNKNOWN;
      }

      String name = typed.strip().toUpperCase(Locale.ROOT);
      if (name.startsWith("KEY.KEYBOARD.")) {
         name = name.substring("KEY.KEYBOARD.".length());
      } else if (name.startsWith("KEY_")) {
         name = name.substring(4);
      }

      if (name.length() > 1) {
         name = name.replace("_", "").replace(" ", "").replace(".", "");
         if (name.length() > 1) {
            name = name.replace("-", "");
         }
      }

      switch (name) {
         case "NONE", "CLEAR", "UNBIND", "OFF", "NULL", "ESC", "ESCAPE", "BACKSPACE":
            return NONE;
         default:
            break;
      }

      if (name.startsWith("MOUSE") || name.startsWith("BUTTON") || name.equals("LMB") || name.equals("RMB") || name.equals("MMB")) {
         return MOUSE;
      }

      Integer code = BY_NAME.get(name);
      return code != null ? code : UNKNOWN;
   }

   /** The short name of a stored key code ("RSHIFT"), or "None". */
   public static String name(int code) {
      if (code <= 0) {
         return "None";
      }

      String name = NAMES.get(code);
      return name != null ? name : "KEY " + code;
   }

   /** Every canonical key name, for tab completion. */
   public static List<String> all() {
      List<String> out = new ArrayList<>(NAMES.values());
      out.add("none");
      return Collections.unmodifiableList(out);
   }
}
