package dev.venti.modules.view;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;

public final class ViewKeys {
   //? if >=1.21.9 {
   private static final KeyBinding.Category CATEGORY = new KeyBinding.Category(Identifier.of("venti", "keys"));
   //?} else {
   /*private static final String CATEGORY = "key.category.venti.keys";
   *///?}

   private ViewKeys() {
   }

   public static KeyBinding register(String translationKey, int glfwKey) {
      return KeyBindingHelper.registerKeyBinding(new KeyBinding(translationKey, InputUtil.Type.KEYSYM, glfwKey, CATEGORY));
   }
}
