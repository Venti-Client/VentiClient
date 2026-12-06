package dev.venti.mixin.hud;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.entity.player.ItemCooldownManager$Entry")
public interface CooldownEntryAccessor {
   @Accessor("startTick")
   int venti$StartTime();

   @Accessor("endTick")
   int venti$EndTime();
}
