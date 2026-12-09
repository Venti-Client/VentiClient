package dev.venti.modules.player;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.venti.config.NumberSetting;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;

public final class LowFireModule extends Module {
   private static final float FIRE_BOTTOM = -0.3F;
   private static final float VANILLA_ALPHA = 0.9F;
   private static LowFireModule instance;
   private final NumberSetting height = this.add("height", new NumberSetting("Height Offset", 0.05F, 0.0F, 0.4F).step(0.01F));
   private final NumberSetting scale = this.add("scale", new NumberSetting("Scale", 0.7F, 0.3F, 1.0F).step(0.05F));
   private final NumberSetting opacity = this.add("opacity", new NumberSetting("Opacity", 0.55F, 0.05F, 1.0F).step(0.05F));

   public LowFireModule() {
      super("low-fire", "Low Fire", "Shrinks and lowers the first-person fire overlay so it stays out of your way while burning.", ModuleCategory.RENDER);
      instance = this;
      this.group("Fire/Overlay", this.height, this.scale, this.opacity);
   }

   public static LowFireModule get() {
      return Modules.get(LowFireModule.class);
   }

   public static LowFireModule active() {
      LowFireModule module = instance;
      return module != null && module.isEnabled() ? module : null;
   }

   public void shape(PoseStack pose) {
      float s = this.scale.get();
      pose.translate(0.0F, FIRE_BOTTOM - this.height.get(), 0.0F);
      pose.scale(s, s, 1.0F);
      pose.translate(0.0F, -FIRE_BOTTOM, 0.0F);
   }

   public static float alpha(float vanilla) {
      LowFireModule module = active();
      return module == null ? vanilla : vanilla / VANILLA_ALPHA * module.opacity.get();
   }
}
