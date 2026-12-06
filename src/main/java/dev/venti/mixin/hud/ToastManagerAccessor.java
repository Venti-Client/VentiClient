package dev.venti.mixin.hud;

import java.util.List;
import net.minecraft.client.toast.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ToastManager.class)
public interface ToastManagerAccessor {
   @Accessor("visibleEntries")
   List<?> venti$VisibleToasts();
}
