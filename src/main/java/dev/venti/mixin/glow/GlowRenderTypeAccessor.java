package dev.venti.mixin.glow;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderType.class)
public interface GlowRenderTypeAccessor {
   @Accessor("state")
   RenderSetup venti$state();
}
