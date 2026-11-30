package dev.venti.mixin.killfx;

import com.mojang.math.Transformation;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets Kill Effects set up its client-only display entities (the setters are private, normally fed by the server). */
@Mixin(Display.class)
public interface DisplayInvoker {
   @Invoker("setTransformation")
   void venti$setTransformation(Transformation transformation);

   @Invoker("setBillboardConstraints")
   void venti$setBillboardConstraints(Display.BillboardConstraints constraints);

   @Invoker("setBrightnessOverride")
   void venti$setBrightnessOverride(Brightness brightness);
}
