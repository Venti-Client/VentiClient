package dev.venti.modules.player;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.venti.config.BooleanSetting;
import dev.venti.config.NumberSetting;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.ShieldItem;

public final class LowShieldModule extends Module {
   public static volatile LowShieldModule live;
   private static final float SETTLED = 0.0005F;
   private static final float MAX_STEP = 0.1F;
   private static final float RATE = 16.0F;
   private final NumberSetting offsetY = this.add("offset-y", new NumberSetting("Offset Y", -0.15F, -0.8F, 0.2F).step(0.01F));
   private final NumberSetting offsetX = this.add("offset-x", new NumberSetting("Offset X", 0.0F, -0.5F, 0.5F).step(0.01F));
   private final NumberSetting offsetZ = this.add("offset-z", new NumberSetting("Offset Z", 0.0F, -0.5F, 0.5F).step(0.01F));
   private final NumberSetting scale = this.add("scale", new NumberSetting("Scale", 0.85F, 0.4F, 1.2F).step(0.05F));
   private final BooleanSetting whileHolding = this.add("while-holding", new BooleanSetting("While Holding", true));
   private final BooleanSetting whileBlocking = this.add("while-blocking", new BooleanSetting("While Blocking", true));
   private final HandState mainState = new HandState();
   private final HandState offState = new HandState();

   public LowShieldModule() {
      super("low-shield", "Low Shield", "Lowers your first-person shield, held or raised, so it covers less of the screen.", ModuleCategory.RENDER);
      this.group("Shield/Position", this.offsetY, this.offsetX, this.offsetZ, this.scale);
      this.group("Shield/Apply", this.whileHolding, this.whileBlocking);
   }

   public static LowShieldModule get() {
      return Modules.get(LowShieldModule.class);
   }

   @Override
   protected void onEnable() {
      this.mainState.stamp = 0L;
      this.offState.stamp = 0L;
      live = this;
   }

   public static boolean isShield(ItemStack stack) {
      return stack != null && !stack.isEmpty() && stack.getItem() instanceof ShieldItem;
   }

   public static void shape(PoseStack pose, LivingEntity entity, InteractionHand hand, ItemStack stack, int side) {
      LowShieldModule module = live;
      if (module != null) {
         module.shapeHand(pose, entity, hand, stack, side);
      }
   }

   private void shapeHand(PoseStack pose, LivingEntity entity, InteractionHand hand, ItemStack stack, int side) {
      boolean mainHand = hand == InteractionHand.MAIN_HAND;
      boolean blocking = entity != null
         && entity.isUsingItem()
         && entity.getUsedItemHand() == hand
         && stack.getUseAnimation() == ItemUseAnimation.BLOCK;
      boolean on = this.isEnabled() && (blocking ? this.whileBlocking.get() : this.whileHolding.get());
      HandState state = mainHand ? this.mainState : this.offState;
      state.step(on ? this.offsetX.get() : 0.0F, on ? this.offsetY.get() : 0.0F, on ? this.offsetZ.get() : 0.0F, on ? this.scale.get() : 1.0F);
      if (!this.isEnabled() && this.mainState.rested && this.offState.rested) {
         live = null;
      }

      if (!state.rested) {
         float[] v = state.value;
         pose.translate(side * v[0], v[1], v[2]);
         pose.scale(v[3], v[3], v[3]);
      }
   }

   private static final class HandState {
      final float[] value = new float[]{0.0F, 0.0F, 0.0F, 1.0F};
      final float[] goal = new float[4];
      long stamp;
      boolean rested = true;

      void step(float x, float y, float z, float scale) {
         long now = System.nanoTime();
         float dt = this.stamp == 0L ? 0.0F : Math.min(MAX_STEP, (float)(now - this.stamp) / 1.0E9F);
         this.stamp = now;
         float k = 1.0F - (float)Math.exp(-RATE * dt);
         float[] goal = this.goal;
         goal[0] = x;
         goal[1] = y;
         goal[2] = z;
         goal[3] = scale;
         boolean settled = true;

         for (int i = 0; i < this.value.length; i++) {
            float next = this.value[i] + (goal[i] - this.value[i]) * k;
            if (Math.abs(goal[i] - next) < SETTLED) {
               next = goal[i];
            }

            this.value[i] = next;
            if (next != (i == 3 ? 1.0F : 0.0F)) {
               settled = false;
            }
         }

         this.rested = settled;
      }
   }
}
