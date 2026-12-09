package dev.venti.mixin.combatfx;

import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(OverlayTexture.class)
public interface CombatFxOverlayTextureAccessor {
   @Accessor("texture")
   DynamicTexture venti$texture();
}
