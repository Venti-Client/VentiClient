package dev.venti.modules.view;

import com.mojang.blaze3d.platform.InputConstants;
import dev.venti.compat.Fapi;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public final class ViewKeys {
   private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Identifier.fromNamespaceAndPath("venti", "keys"));

   private ViewKeys() {
   }

   public static KeyMapping register(String translationKey, int glfwKey) {
      return Fapi.registerKey(new KeyMapping(translationKey, InputConstants.Type.KEYSYM, glfwKey, CATEGORY));
   }
}
