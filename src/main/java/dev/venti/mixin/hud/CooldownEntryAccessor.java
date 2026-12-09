package dev.venti.mixin.hud;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.world.item.ItemCooldowns$CooldownInstance")
public interface CooldownEntryAccessor {
   @Accessor("startTime")
   int venti$StartTime();

   @Accessor("endTime")
   int venti$EndTime();
}
