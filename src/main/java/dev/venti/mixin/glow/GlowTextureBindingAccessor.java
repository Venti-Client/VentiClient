package dev.venti.mixin.glow;

import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The texture of one render setup binding (a package-private record). */
@Mixin(targets = "net.minecraft.client.renderer.rendertype.RenderSetup$TextureBinding")
public interface GlowTextureBindingAccessor {
   @Accessor("location")
   Identifier venti$location();
}
