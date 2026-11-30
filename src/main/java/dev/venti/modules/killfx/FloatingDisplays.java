package dev.venti.modules.killfx;

import com.mojang.math.Transformation;
import dev.venti.mixin.killfx.BlockDisplayInvoker;
import dev.venti.mixin.killfx.DisplayInvoker;
import dev.venti.mixin.killfx.TextDisplayInvoker;
import java.util.function.DoubleUnaryOperator;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Client-only text and block displays for Kill Text and Tombstone. Vanilla draws them (billboarded or fixed,
 * depth-tested so they never show through walls); these subclasses only move and fade them each tick and
 * remove themselves when done.
 */
@Environment(EnvType.CLIENT)
final class FloatingDisplays {
   /** Text display flag: draw a drop shadow. Without the see-through flag the text is depth-tested. */
   private static final byte FLAG_SHADOW = 1;

   private FloatingDisplays() {
   }

   static Transformation scaled(float sx, float sy, float sz, float tx, float ty, float tz) {
      return new Transformation(new Vector3f(tx, ty, tz), new Quaternionf(), new Vector3f(sx, sy, sz), new Quaternionf());
   }

   /** Text that follows {@code lift(t)} (blocks above its start) and {@code alpha(t)} (0..1) over its life. */
   static final class Text extends Display.TextDisplay {
      private final int life;
      private final DoubleUnaryOperator lift;
      private final DoubleUnaryOperator alpha;
      private double baseX;
      private double baseY;
      private double baseZ;
      private int age;
      private int lastOpacity = -1;

      Text(ClientLevel level, Component text, float scale, boolean billboard, boolean fullBright, int life, DoubleUnaryOperator lift, DoubleUnaryOperator alpha) {
         super(KillTypes.TEXT_DISPLAY, level);
         this.life = life;
         this.lift = lift;
         this.alpha = alpha;
         TextDisplayInvoker text0 = (TextDisplayInvoker)(Object)this;
         text0.venti$setText(text);
         text0.venti$setBackgroundColor(0);
         text0.venti$setFlags(FLAG_SHADOW);
         text0.venti$setLineWidth(400);
         DisplayInvoker display = (DisplayInvoker)(Object)this;
         display.venti$setBillboardConstraints(billboard ? Display.BillboardConstraints.CENTER : Display.BillboardConstraints.FIXED);
         display.venti$setTransformation(scaled(scale, scale, scale, 0.0F, 0.0F, 0.0F));
         if (fullBright) {
            display.venti$setBrightnessOverride(Brightness.FULL_BRIGHT);
         }

         this.applyOpacity(0.0F);
      }

      void start() {
         this.baseX = this.getX();
         this.baseY = this.getY();
         this.baseZ = this.getZ();
         this.setPos(this.baseX, this.baseY + this.lift.applyAsDouble(0.0), this.baseZ);
         this.setOldPosAndRot();
      }

      @Override
      public void tick() {
         super.tick();
         this.age++;
         double t = Math.min(1.0, (double)this.age / this.life);
         this.setPos(this.baseX, this.baseY + this.lift.applyAsDouble(t), this.baseZ);
         this.applyOpacity((float)this.alpha.applyAsDouble(t));
         if (this.age >= this.life) {
            LocalEntities.remove(this);
         }
      }

      private void applyOpacity(float a) {
         // Alpha under 4 is drawn fully opaque and the text shader drops alpha under ~0.1, so 26 is the faintest useful step.
         int opacity = Math.round(26 + Math.max(0.0F, Math.min(1.0F, a)) * 229);
         if (opacity != this.lastOpacity) {
            this.lastOpacity = opacity;
            ((TextDisplayInvoker)(Object)this).venti$setTextOpacity((byte)opacity);
         }
      }
   }

   /** A block that follows {@code lift(t)} over its life. */
   static final class Block extends Display.BlockDisplay {
      private final int life;
      private final DoubleUnaryOperator lift;
      private double baseX;
      private double baseY;
      private double baseZ;
      private int age;

      Block(ClientLevel level, BlockState state, Transformation shape, int life, DoubleUnaryOperator lift) {
         super(KillTypes.BLOCK_DISPLAY, level);
         this.life = life;
         this.lift = lift;
         ((BlockDisplayInvoker)(Object)this).venti$setBlockState(state);
         DisplayInvoker display = (DisplayInvoker)(Object)this;
         display.venti$setBillboardConstraints(Display.BillboardConstraints.FIXED);
         display.venti$setTransformation(shape);
      }

      void start() {
         this.baseX = this.getX();
         this.baseY = this.getY();
         this.baseZ = this.getZ();
         this.setPos(this.baseX, this.baseY + this.lift.applyAsDouble(0.0), this.baseZ);
         this.setOldPosAndRot();
      }

      @Override
      public void tick() {
         super.tick();
         this.age++;
         double t = Math.min(1.0, (double)this.age / this.life);
         this.setPos(this.baseX, this.baseY + this.lift.applyAsDouble(t), this.baseZ);
         if (this.age >= this.life) {
            LocalEntities.remove(this);
         }
      }
   }
}
