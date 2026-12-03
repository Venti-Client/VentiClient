package dev.venti.mixin.glow;

import dev.venti.modules.glow.GlowState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Carries Player Glow's outline colour and bounding box on each entity's render state. */
@Mixin(EntityRenderState.class)
public abstract class GlowEntityRenderStateMixin implements GlowState {
   @Unique
   private int venti$glowColor;
   @Unique
   private float venti$minX;
   @Unique
   private float venti$minY;
   @Unique
   private float venti$minZ;
   @Unique
   private float venti$maxX;
   @Unique
   private float venti$maxY;
   @Unique
   private float venti$maxZ;

   @Override
   public int venti$glowColor() {
      return this.venti$glowColor;
   }

   @Override
   public float venti$glowBox(int i) {
      return switch (i) {
         case 0 -> this.venti$minX;
         case 1 -> this.venti$minY;
         case 2 -> this.venti$minZ;
         case 3 -> this.venti$maxX;
         case 4 -> this.venti$maxY;
         default -> this.venti$maxZ;
      };
   }

   @Override
   public void venti$setGlow(int color, float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
      this.venti$glowColor = color;
      this.venti$minX = minX;
      this.venti$minY = minY;
      this.venti$minZ = minZ;
      this.venti$maxX = maxX;
      this.venti$maxY = maxY;
      this.venti$maxZ = maxZ;
   }
}
