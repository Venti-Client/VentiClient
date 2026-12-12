//? if <26.1 {
/*package dev.venti.mixin.waypoints;

import dev.venti.modules.waypoints.WaypointShare;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class MixinWaypointsChatClick {
   @Inject(method = "defaultHandleGameClickEvent", at = @At("HEAD"), cancellable = true)
   private static void venti$waypointClick(ClickEvent event, Minecraft minecraft, Screen screen, CallbackInfo ci) {
      if (event instanceof ClickEvent.Custom && WaypointShare.handleClick(event)) {
         ci.cancel();
      }
   }
}
*///?}
