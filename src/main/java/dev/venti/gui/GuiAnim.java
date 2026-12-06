package dev.venti.gui;

import imgui.ImGui;
import it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap;

final class GuiAnim {
   private static final Int2FloatOpenHashMap VALUES = new Int2FloatOpenHashMap();

   private GuiAnim() {
   }

   static float approach(int id, float target, float speed) {
      float value = VALUES.containsKey(id) ? VALUES.get(id) : target;
      float dt = Math.min(Math.max(ImGui.getIO().getDeltaTime(), 0.0F), 0.1F);
      value += (target - value) * (1.0F - (float)Math.exp(-speed * dt));
      if (Math.abs(target - value) < 0.002F) {
         value = target;
      }

      VALUES.put(id, value);
      return value;
   }

   static float approach(String id, float target, float speed) {
      return approach(ImGui.getID(id), target, speed);
   }

   static void set(int id, float value) {
      VALUES.put(id, value);
   }

   static float ease(float t) {
      t = Math.max(0.0F, Math.min(1.0F, t));
      return t * t * (3.0F - 2.0F * t);
   }

   static int mix(int from, int to, float t) {
      t = Math.max(0.0F, Math.min(1.0F, t));
      int out = 0;
      for (int shift = 0; shift < 32; shift += 8) {
         int a = from >>> shift & 0xFF;
         int b = to >>> shift & 0xFF;
         out |= Math.round(a + (b - a) * t) << shift;
      }

      return out;
   }
}
