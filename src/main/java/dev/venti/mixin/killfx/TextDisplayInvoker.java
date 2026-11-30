package dev.venti.mixin.killfx;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Display.TextDisplay.class)
public interface TextDisplayInvoker {
   @Invoker("setText")
   void venti$setText(Component text);

   @Invoker("setTextOpacity")
   void venti$setTextOpacity(byte opacity);

   @Invoker("setBackgroundColor")
   void venti$setBackgroundColor(int argb);

   @Invoker("setFlags")
   void venti$setFlags(byte flags);

   @Invoker("setLineWidth")
   void venti$setLineWidth(int width);
}
