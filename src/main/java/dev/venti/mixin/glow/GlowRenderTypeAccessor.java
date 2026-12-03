package dev.venti.mixin.glow;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Player Glow reads which texture a model's render type samples, to cut the mask out of transparent skin pixels. */
@Mixin(RenderType.class)
public interface GlowRenderTypeAccessor {
   @Accessor("state")
   RenderSetup venti$state();
}
