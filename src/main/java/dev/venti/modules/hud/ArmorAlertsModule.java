package dev.venti.modules.hud;

import dev.venti.compat.Mc;
import dev.venti.config.BooleanSetting;
import dev.venti.config.NumberSetting;
import dev.venti.imgui.ImGuiManager;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.util.VentiChat;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class ArmorAlertsModule extends Module {
   private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
   private static final int WARN = 0xFFB54D;
   private static final int DANGER = 0xFF5C6C;

   private final NumberSetting first = this.add("threshold", new NumberSetting("Warn At %", 10.0F, 1.0F, 50.0F).step(1.0F));
   private final NumberSetting second = this.add("second-threshold", new NumberSetting("Second Warning At % (0 = off)", 5.0F, 0.0F, 50.0F).step(1.0F));
   private final BooleanSetting held = this.add("held", new BooleanSetting("Held Tools & Weapons", false));
   private final BooleanSetting elytra = this.add("elytra", new BooleanSetting("Elytra", true));
   private final BooleanSetting toast = this.add("toast", new BooleanSetting("Toast", true));
   private final BooleanSetting sound = this.add("sound", new BooleanSetting("Sound", true));
   private final BooleanSetting chatLine = this.add("chat-line", new BooleanSetting("Chat Message", true));
   private final BooleanSetting hudIcon = this.add("hud-icon", new BooleanSetting("Blinking HUD Icon", true));
   private final NumberSetting posX = this.add("x", new NumberSetting("Icon Position X %", 50.0F, 0.0F, 100.0F).step(0.5F));
   private final NumberSetting posY = this.add("y", new NumberSetting("Icon Position Y %", 80.0F, 0.0F, 100.0F).step(0.5F));
   private final NumberSetting scale = this.add("scale", new NumberSetting("Icon Scale", 1.0F, 0.5F, 2.5F).step(0.05F));
   private final Map<String, State> states = new HashMap<>();
   private final List<Low> low = new ArrayList<>();

   public ArmorAlertsModule() {
      super(
         "armor-alerts",
         "Armor Alerts",
         "Warns you with a notification, a sound and a chat line when a piece of armor (or a held tool) is about to break.",
         ModuleCategory.HUD
      );
      this.posX.visibleWhen(this.hudIcon::get);
      this.posY.visibleWhen(this.hudIcon::get);
      this.scale.visibleWhen(this.hudIcon::get);
      this.group("Alerts/Thresholds", this.first, this.second);
      this.group("Alerts/Items", this.elytra, this.held);
      this.group("Alerts/Warning", this.toast, this.sound, this.chatLine);
      this.group("Alerts/HUD Icon", this.hudIcon, this.posX, this.posY, this.scale);
   }

   public static ArmorAlertsModule get() {
      return Modules.get(ArmorAlertsModule.class);
   }

   @Override
   protected void onEnable() {
      this.states.clear();
      this.low.clear();
   }

   @Override
   protected void onDisable() {
      this.states.clear();
      this.low.clear();
   }

   @Override
   protected void onTick() {
      LocalPlayer player = Minecraft.getInstance().player;
      this.low.clear();
      if (player == null) {
         this.states.clear();
         return;
      }

      for (EquipmentSlot slot : ARMOR) {
         this.check(slot.getName(), player.getItemBySlot(slot), true);
      }

      if (this.held.get()) {
         this.check("hotbar" + player.getInventory().getSelectedSlot(), player.getMainHandItem(), false);
         this.check("offhand", player.getOffhandItem(), false);
      } else {
         this.states.keySet().removeIf(key -> key.startsWith("hotbar") || key.equals("offhand"));
      }
   }

   private void check(String key, ItemStack stack, boolean armor) {
      if (stack.isEmpty() || !stack.isDamageableItem() || stack.getMaxDamage() <= 0 || !this.elytra.get() && stack.has(DataComponents.GLIDER)) {
         this.states.remove(key);
         return;
      }

      int max = stack.getMaxDamage();
      int left = max - stack.getDamageValue();
      float percent = left * 100.0F / max;
      int level = this.second.get() > 0.0F && percent <= this.second.get() ? 2 : percent <= this.first.get() ? 1 : 0;
      State state = this.states.get(key);
      if (state == null || state.item != stack.getItem()) {
         state = new State(stack.getItem());
         this.states.put(key, state);
      }

      if (level > state.level) {
         state.level = level;
         this.alert(stack, armor, level, percent, left);
      } else if (level < state.level) {
         state.level = level;
      }

      if (level > 0) {
         this.low.add(new Low(stack.copy(), level, percent));
      }
   }

   private void alert(ItemStack stack, boolean armor, int level, float percent, int left) {
      String name = stack.getHoverName().getString();
      String pct = Math.max(0, Math.round(percent)) + "%";
      int color = level == 2 ? DANGER : WARN;
      String what = armor ? (stack.has(DataComponents.GLIDER) ? "Elytra" : "Armor") : "Tool";
      if (this.toast.get()) {
         String title = level == 2 ? what + " almost broken" : "Low durability";
         AlertToasts.show(stack, title, name + "  " + pct + "  (" + left + " left)", color, level == 2 ? 5.0F : 3.6F);
      }

      if (this.sound.get()) {
         Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), level == 2 ? 0.7F : 1.2F, 0.8F));
      }

      if (this.chatLine.get()) {
         VentiChat.send(Component.literal(name).withStyle(VentiChat.color(0xF4F1FA))
            .append(Component.literal(" is at ").withStyle(VentiChat.color(VentiChat.MUTED)))
            .append(Component.literal(pct).withStyle(VentiChat.color(color).withBold(true)))
            .append(Component.literal(" durability (" + left + " left)" + (level == 2 ? ", repair or swap it!" : ".")).withStyle(VentiChat.color(VentiChat.MUTED))));
      }
   }

   public boolean hasWork() {
      return this.isEnabled() && this.hudIcon.get() && !this.low.isEmpty() && Minecraft.getInstance().level != null && !Mc.hudHidden();
   }

   public void render() {
      if (!this.hasWork()) {
         return;
      }

      ImGuiManager gui = ImGuiManager.getInstance();
      ImDrawList dl = ImGui.getForegroundDrawList();
      ImFont font = gui.hudValueFont();
      float s = gui.uiScale() * 1.4F * this.scale.get();
      float icon = 40.0F * s;
      float gap = 14.0F * s;
      List<Low> items = List.copyOf(this.low);
      float total = items.size() * icon + (items.size() - 1) * gap;
      float screenW = ImGui.getIO().getDisplaySizeX();
      float screenH = ImGui.getIO().getDisplaySizeY();
      float x = Math.max(0.0F, Math.min(screenW - total, this.posX.get() / 100.0F * screenW - total * 0.5F));
      float y = Math.max(0.0F, Math.min(screenH - icon - 16.0F * s, this.posY.get() / 100.0F * screenH));
      double t = System.currentTimeMillis() % 100000L / 1000.0;
      int px = Math.round(16.0F * s);
      for (Low item : items) {
         int color = item.level == 2 ? DANGER : WARN;
         float blink = (float)(0.5 + 0.5 * Math.sin(t * Math.PI * (item.level == 2 ? 4.0 : 2.0)));
         float a = 0.45F + 0.55F * blink;
         float pad = 6.0F * s;
         dl.addRectFilled(x - pad, y - pad, x + icon + pad, y + icon + pad, ToggleToastModule.ink(0x16111C, 0.72F), 7.0F * s);
         dl.addRectFilled(x - pad, y - pad, x + icon + pad, y + icon + pad, ToggleToastModule.ink(color, 0.10F + 0.22F * blink), 7.0F * s);
         dl.addRect(x - pad + 0.5F, y - pad + 0.5F, x + icon + pad - 0.5F, y + icon + pad - 0.5F, ToggleToastModule.ink(color, 0.35F + 0.55F * blink), 7.0F * s, 0, Math.max(1.0F, 1.5F * s));
         GameIcons.draw(dl, item.stack, x, y, icon, a);
         String pct = Math.max(0, Math.round(item.percent)) + "%";
         float tw = font != null ? font.calcTextSizeA(px, Float.MAX_VALUE, 0.0F, pct).x : pct.length() * px * 0.55F;
         float tx = x + (icon - tw) * 0.5F;
         float ty = y + icon + pad + 2.0F * s;
         if (font != null) {
            dl.addText(font, px, tx + 1.0F, ty + 1.0F, ToggleToastModule.ink(0x000000, 0.6F), pct);
            dl.addText(font, px, tx, ty, ToggleToastModule.ink(color, 0.95F), pct);
         } else {
            dl.addText(tx, ty, ToggleToastModule.ink(color, 0.95F), pct);
         }

         x += icon + gap;
      }
   }

   private static final class State {
      private final Item item;
      private int level;

      private State(Item item) {
         this.item = item;
      }
   }

   private record Low(ItemStack stack, int level, float percent) {
   }
}
