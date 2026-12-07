package dev.venti.modules.hud;

import dev.venti.config.ActionSetting;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ColorSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.modules.hitfx.HitFxSound;
import dev.venti.util.VentiChat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

@Environment(EnvType.CLIENT)
public abstract class PopupModule extends Module {
   private final ModeSetting font = this.add("popup-font", new ModeSetting("Font", "Manrope", VentiChat.FONTS));
   private final NumberSetting scale = this.add("popup-scale", new NumberSetting("Popup Scale", 1.0F, 0.4F, 2.0F).step(0.05F));
   private final NumberSetting duration = this.add("popup-duration", new NumberSetting("Popup Duration", 2.5F, 1.0F, 6.0F).step(0.25F));
   private final BooleanSetting shadow = this.add("shadow", new BooleanSetting("Text Shadow", true));
   private final ModeSetting effect = this.add("effect", new ModeSetting("Text Effect", "None", PopupOverlay.EFFECTS));
   private final BooleanSetting effectSub = this.add("effect-subtitle", new BooleanSetting("Animate Subtitle", true));
   private final NumberSetting effectSpeed = this.add("effect-speed", new NumberSetting("Effect Speed", 1.0F, 0.4F, 2.5F).step(0.05F));
   private final ColorSetting titleColor;
   private final BooleanSetting gradient = this.add("gradient", new BooleanSetting("Gradient Title", true));
   private final ColorSetting titleColor2;
   private final ColorSetting textColor = this.add("text-color", new ColorSetting("Text Color", 0xFFF2EEFF));
   private final ColorSetting nameColor;
   private final ModeSetting sound;
   private final NumberSetting volume = this.add("volume", new NumberSetting("Sound Volume %", 100.0F, 0.0F, 200.0F).step(5.0F));
   private final ActionSetting preview = this.add("preview", new ActionSetting("Preview Popup", this::preview));

   protected PopupModule(String id, String name, String description, int title, int title2, int highlight, String defaultSound) {
      super(id, name, description, ModuleCategory.HUD);
      this.titleColor = this.add("title-color", new ColorSetting("Title Color", title));
      this.titleColor2 = this.add("title-color-2", new ColorSetting("Title Gradient End", title2));
      this.nameColor = this.add("name-color", new ColorSetting("Name Color", highlight));
      this.sound = this.add("sound", new ModeSetting("Sound", defaultSound, "Ding", "Pling", "Chime", "Experience Orb", "Pop", "None"));
      this.titleColor2.visibleWhen(this.gradient::get);
      this.effectSub.visibleWhen(() -> !this.effect.is("None"));
      this.effectSpeed.visibleWhen(() -> !this.effect.is("None"));
   }

   protected final void groupPopupSettings() {
      this.group("Look/Text", this.font, this.scale, this.duration, this.shadow);
      this.group("Look/Effect", this.effect, this.effectSub, this.effectSpeed);
      this.group("Look/Colors", this.titleColor, this.gradient, this.titleColor2, this.textColor, this.nameColor);
      this.group("Sound/Sound", this.sound, this.volume);
      this.group("Look/Preview", this.preview);
   }

   protected abstract void preview();

   protected final MutableComponent title(String text) {
      Style base = VentiChat.popupStyle(Style.EMPTY, this.font.get(), true);
      int from = this.titleColor.argb() & 0xFFFFFF;
      if (!this.gradient.get() || text.length() < 2) {
         return Component.literal(text).withStyle(base.withColor(TextColor.fromRgb(from)));
      }

      int to = this.titleColor2.argb() & 0xFFFFFF;
      MutableComponent out = Component.empty();
      int n = text.length();
      for (int i = 0; i < n; i++) {
         int rgb = mix(from, to, i / (float)(n - 1));
         out.append(Component.literal(String.valueOf(text.charAt(i))).withStyle(base.withColor(TextColor.fromRgb(rgb))));
      }

      return out;
   }

   protected final MutableComponent text(String text) {
      return Component.literal(text).withStyle(VentiChat.popupStyle(Style.EMPTY, this.font.get(), false).withColor(TextColor.fromRgb(this.textColor.argb() & 0xFFFFFF)));
   }

   protected final MutableComponent name(String text) {
      return Component.literal(text).withStyle(VentiChat.popupStyle(Style.EMPTY, this.font.get(), false).withColor(TextColor.fromRgb(this.nameColor.argb() & 0xFFFFFF)));
   }

   protected final MutableComponent template(String template, String key, String value) {
      MutableComponent out = Component.empty();
      int at = template.indexOf(key);
      if (at < 0) {
         return out.append(this.text(template));
      }

      if (at > 0) {
         out.append(this.text(template.substring(0, at)));
      }

      out.append(this.name(value));
      String rest = template.substring(at + key.length());
      if (!rest.isEmpty()) {
         out.append(this.text(rest));
      }

      return out;
   }

   protected final void popup(Component title, Component subtitle, float pitch) {
      PopupOverlay.show(title, subtitle, this.scale.get(), this.duration.get(), this.shadow.get(), this.effect.get(), this.effectSub.get(), this.effectSpeed.get());
      this.ding(pitch);
   }

   private void ding(float pitch) {
      float vol = this.volume.get() / 100.0F;
      if (vol <= 0.0F || this.sound.is("None")) {
         return;
      }

      SoundEvent event = switch (this.sound.get()) {
         case "Pling" -> SoundEvents.NOTE_BLOCK_PLING.value();
         case "Chime" -> SoundEvents.NOTE_BLOCK_CHIME.value();
         case "Experience Orb" -> SoundEvents.EXPERIENCE_ORB_PICKUP;
         case "Pop" -> HitFxSound.POP.random();
         default -> SoundEvents.NOTE_BLOCK_BELL.value();
      };
      Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, vol));
   }

   private static int mix(int a, int b, float t) {
      int r = Math.round((a >> 16 & 0xFF) + ((b >> 16 & 0xFF) - (a >> 16 & 0xFF)) * t);
      int g = Math.round((a >> 8 & 0xFF) + ((b >> 8 & 0xFF) - (a >> 8 & 0xFF)) * t);
      int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
      return r << 16 | g << 8 | bl;
   }
}
