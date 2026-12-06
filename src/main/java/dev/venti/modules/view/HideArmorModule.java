package dev.venti.modules.view;

import dev.venti.config.BooleanSetting;
import dev.venti.config.NumberSetting;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class HideArmorModule extends Module {
   public static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
   private static HideArmorModule instance;
   private final BooleanSetting others = this.add("others", new BooleanSetting("Other Players", true));
   private final BooleanSetting self = this.add("self", new BooleanSetting("Yourself", false));
   private final BooleanSetting keepElytra = this.add("keep-elytra", new BooleanSetting("Keep Elytra", true));
   private final BooleanSetting inNametag = this.add("in-nametag", new BooleanSetting("Armor In Nametag", true));
   private final NumberSetting iconSize = this.add("icon-size", new NumberSetting("Armor Icon Size", 1.0F, 0.5F, 2.5F).step(0.05F));

   public HideArmorModule() {
      super("hide-armor", "Hide Armor", "Hides players' armor so you see their skin, and shows the armor as plain icons in their nametag (no enchants or durability).", ModuleCategory.VISUALS);
      instance = this;
      this.iconSize.visibleWhen(this.inNametag::get);
   }

   public static float iconScale() {
      HideArmorModule module = instance;
      return module == null ? 1.0F : Math.max(0.5F, Math.min(2.5F, module.iconSize.get()));
   }

   public static HideArmorModule get() {
      return Modules.get(HideArmorModule.class);
   }

   public static boolean armorInNametag() {
      HideArmorModule module = instance;
      return module != null && module.isEnabled() && module.inNametag.get();
   }

   public static void strip(Player player, AvatarRenderState state) {
      HideArmorModule module = instance;
      if (module == null || !module.isEnabled()) {
         return;
      }

      boolean isSelf = player == Minecraft.getInstance().player;
      if (isSelf ? !module.self.get() : !module.others.get()) {
         return;
      }

      state.headEquipment = ItemStack.EMPTY;
      if (!(module.keepElytra.get() && state.chestEquipment.has(DataComponents.GLIDER))) {
         state.chestEquipment = ItemStack.EMPTY;
      }

      state.legsEquipment = ItemStack.EMPTY;
      state.feetEquipment = ItemStack.EMPTY;
   }

   public static ItemStack plainArmor(Player player, EquipmentSlot slot) {
      ItemStack worn = player.getItemBySlot(slot);
      return worn.isEmpty() ? ItemStack.EMPTY : plain(worn);
   }

   private static ItemStack plain(ItemStack worn) {
      ItemStack copy = worn.copyWithCount(1);
      copy.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
      copy.remove(DataComponents.DAMAGE);
      return copy;
   }
}
