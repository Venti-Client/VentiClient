package dev.venti.modules.totem;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.venti.config.BooleanSetting;
import dev.venti.config.NumberSetting;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

@Environment(EnvType.CLIENT)
public final class SmallTotemModule extends Module {
   private static final float VIEW_TAN = 0.7F;
   private static volatile SmallTotemModule instance;
   private final BooleanSetting pop = this.add("pop", new BooleanSetting("Smaller Pop Animation", true));
   private final NumberSetting popSize = this.add("pop-size", new NumberSetting("Pop Size", 0.5F, 0.15F, 1.0F).step(0.05F));
   private final NumberSetting popX = this.add("pop-x", new NumberSetting("Pop Offset X %", 0.0F, -45.0F, 45.0F).step(1.0F));
   private final NumberSetting popY = this.add("pop-y", new NumberSetting("Pop Offset Y %", 0.0F, -45.0F, 45.0F).step(1.0F));
   private final BooleanSetting hand = this.add("hand", new BooleanSetting("Smaller Held Totem", true));
   private final NumberSetting handSize = this.add("hand-size", new NumberSetting("Held Size", 0.7F, 0.3F, 1.0F).step(0.05F));
   private final NumberSetting handX = this.add("hand-x", new NumberSetting("Held Offset X", 0.0F, -0.5F, 0.5F).step(0.01F));
   private final NumberSetting handY = this.add("hand-y", new NumberSetting("Held Offset Y", -0.05F, -0.6F, 0.3F).step(0.01F));
   private final NumberSetting handZ = this.add("hand-z", new NumberSetting("Held Offset Z", 0.0F, -0.5F, 0.5F).step(0.01F));

   public SmallTotemModule() {
      super("small-totem", "Small Totem", "Shrinks the totem pop animation and the totem you hold in first person.", ModuleCategory.RENDER);
      instance = this;
      this.popSize.visibleWhen(this.pop::get);
      this.popX.visibleWhen(this.pop::get);
      this.popY.visibleWhen(this.pop::get);
      this.handSize.visibleWhen(this.hand::get);
      this.handX.visibleWhen(this.hand::get);
      this.handY.visibleWhen(this.hand::get);
      this.handZ.visibleWhen(this.hand::get);
      this.group("Pop Animation/Pop Animation", this.pop, this.popSize, this.popX, this.popY);
      this.group("In Hand/In Hand", this.hand, this.handSize, this.handX, this.handY, this.handZ);
   }

   public static SmallTotemModule get() {
      return Modules.get(SmallTotemModule.class);
   }

   public static boolean popActive() {
      SmallTotemModule module = instance;
      return module != null && module.isEnabled() && module.pop.get();
   }

   public static float popScale() {
      SmallTotemModule module = instance;
      return module == null ? 1.0F : module.popSize.get();
   }

   public static float[] popOffset(float x, float y, float z) {
      SmallTotemModule module = instance;
      if (module == null) {
         return new float[]{x, y, z};
      }

      Minecraft mc = Minecraft.getInstance();
      float aspect = 16.0F / 9.0F;
      if (mc.getWindow() != null && mc.getWindow().getHeight() > 0) {
         aspect = (float)mc.getWindow().getWidth() / (float)mc.getWindow().getHeight();
      }

      float depth = Math.max(1.0F, -z);
      float ox = module.popX.get() / 100.0F * 2.0F * aspect * depth * VIEW_TAN;
      float oy = module.popY.get() / 100.0F * 2.0F * depth * VIEW_TAN;
      return new float[]{x + ox, y + oy, z};
   }

   public static boolean handActive(ItemStack stack) {
      SmallTotemModule module = instance;
      return module != null && module.isEnabled() && module.hand.get() && stack != null && stack.is(Items.TOTEM_OF_UNDYING);
   }

   public static void shapeHand(PoseStack pose, int side) {
      SmallTotemModule module = instance;
      if (module == null) {
         return;
      }

      float s = module.handSize.get();
      pose.translate(side * module.handX.get(), module.handY.get(), module.handZ.get());
      pose.scale(s, s, s);
   }
}
