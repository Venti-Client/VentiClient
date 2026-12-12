//? if <26.1 {
/*package dev.venti.mixin.hud;

import dev.venti.compat.Gfx;
import dev.venti.modules.hud.FoodPreviewModule;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class HudFoodPreviewMixin {
   @Inject(method = "renderFood", at = @At("HEAD"))
   private void venti$foodPreviewBack(GuiGraphics graphics, Player player, int top, int right, CallbackInfo ci) {
      FoodPreviewModule module = FoodPreviewModule.active;
      if (module != null) {
         module.renderBack(new Gfx(graphics), player, top, right);
      }
   }

   @Inject(method = "renderFood", at = @At("TAIL"))
   private void venti$foodPreviewFront(GuiGraphics graphics, Player player, int top, int right, CallbackInfo ci) {
      FoodPreviewModule module = FoodPreviewModule.active;
      if (module != null) {
         module.renderFront(new Gfx(graphics), player, top, right);
      }
   }
}
*///?}
