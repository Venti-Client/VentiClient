package dev.venti.mixin.view;

import dev.venti.modules.view.BadgeState;
import dev.venti.modules.view.NametagBadges;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(AvatarRenderState.class)
public abstract class ViewBadgeRenderStateMixin implements BadgeState {
   @Unique
   private NametagBadges.Badge venti$badge;

   @Override
   public NametagBadges.Badge venti$badge() {
      return this.venti$badge;
   }

   @Override
   public void venti$setBadge(NametagBadges.Badge badge) {
      this.venti$badge = badge;
   }
}
