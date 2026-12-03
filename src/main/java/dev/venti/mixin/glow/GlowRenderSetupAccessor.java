package dev.venti.mixin.glow;

import java.util.Map;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The sampler-name to texture bindings of a render setup (Player Glow mask). */
@Mixin(RenderSetup.class)
public interface GlowRenderSetupAccessor {
   @Accessor("textures")
   Map<String, ?> venti$textures();
}
