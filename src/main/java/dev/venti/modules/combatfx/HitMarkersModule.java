package dev.venti.modules.combatfx;

import dev.venti.compat.Mc;
import dev.venti.config.ColorSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.imgui.ImGuiManager;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import imgui.ImDrawList;
import imgui.ImGui;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

@Environment(EnvType.CLIENT)
public final class HitMarkersModule extends Module {
   private static final int NORMAL = 0;
   private static final int CRIT = 1;
   private static final int KILL = 2;
   private static final long KILL_WINDOW_MS = 600L;
   private static final long CRIT_WINDOW_MS = 200L;
   private static HitMarkersModule instance;
   private final ModeSetting style = this.add("style", new ModeSetting("Style", "X", "X", "Circle", "Brackets", "Dot Pulse"));
   private final NumberSetting size = this.add("size", new NumberSetting("Size", 1.0F, 0.5F, 2.5F).step(0.05F));
   private final NumberSetting thickness = this.add("thickness", new NumberSetting("Thickness", 2.0F, 1.0F, 5.0F).step(0.25F));
   private final NumberSetting duration = this.add("duration", new NumberSetting("Duration (s)", 0.35F, 0.1F, 1.5F).step(0.05F));
   private final ColorSetting hitColor = this.add("hit-color", new ColorSetting("Hit Color", 0xFFFFFFFF));
   private final ColorSetting critColor = this.add("crit-color", new ColorSetting("Crit Color", 0xFFFFB547));
   private final ColorSetting killColor = this.add("kill-color", new ColorSetting("Kill Color", 0xFFFF3B47));
   private final ModeSetting sound = this.add("sound", new ModeSetting("Hit Sound", "None", "None", "Click", "Tick", "Ding"));
   private final NumberSetting volume = this.add("volume", new NumberSetting("Volume %", 35.0F, 0.0F, 100.0F).step(5.0F));
   private int kind;
   private int targetId = -1;
   private long shownAt;
   private boolean showing;

   public HitMarkersModule() {
      super("hit-markers", "Hit Markers", "Flashes a marker around your crosshair when your hits land, with separate crit and kill looks.", ModuleCategory.RENDER);
      instance = this;
      this.volume.visibleWhen(() -> !this.sound.is("None"));
      this.group("Marker/Shape", this.style, this.size, this.thickness, this.duration);
      this.group("Marker/Colors", this.hitColor, this.critColor, this.killColor);
      this.group("Sound/Sound", this.sound, this.volume);
      CombatHits.hook();
      ImGuiManager.getInstance().addHudRenderer(this::render, this::hasWork);
   }

   static boolean active() {
      HitMarkersModule module = instance;
      return module != null && module.isEnabled();
   }

   static void landed(LivingEntity target) {
      HitMarkersModule module = instance;
      if (module != null && module.isEnabled()) {
         module.show(target.getId(), target.isDeadOrDying() ? KILL : CombatHits.recentCrit(target.getId()) ? CRIT : NORMAL);
      }
   }

   static void critical(int entityId) {
      HitMarkersModule module = instance;
      if (module != null && module.isEnabled() && module.showing && module.targetId == entityId && module.kind == NORMAL
         && System.currentTimeMillis() - module.shownAt < CRIT_WINDOW_MS) {
         module.kind = CRIT;
      }
   }

   private void show(int id, int kind) {
      this.targetId = id;
      this.kind = kind;
      this.shownAt = System.currentTimeMillis();
      this.showing = true;
      this.play(kind);
   }

   @Override
   protected void onDisable() {
      this.showing = false;
      this.targetId = -1;
   }

   @Override
   protected void onTick() {
      Minecraft mc = Minecraft.getInstance();
      if (!this.showing || this.kind == KILL || mc.level == null || System.currentTimeMillis() - this.shownAt > KILL_WINDOW_MS) {
         return;
      }

      Entity entity = mc.level.getEntity(this.targetId);
      if (entity instanceof LivingEntity living && living.isDeadOrDying()) {
         this.show(this.targetId, KILL);
      }
   }

   private void play(int kind) {
      SoundEvent event = switch (this.sound.get()) {
         case "Click" -> SoundEvents.UI_BUTTON_CLICK.value();
         case "Tick" -> SoundEvents.NOTE_BLOCK_HAT.value();
         case "Ding" -> SoundEvents.ARROW_HIT_PLAYER;
         default -> null;
      };
      float vol = this.volume.get() / 100.0F;
      if (event == null || vol <= 0.0F) {
         return;
      }

      float pitch = switch (kind) {
         case KILL -> 0.75F;
         case CRIT -> 1.45F;
         default -> 1.2F;
      };
      if (this.sound.is("Ding")) {
         pitch = kind == KILL ? 0.55F : kind == CRIT ? 0.85F : 0.7F;
      }

      Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, vol));
   }

   private float life() {
      float d = this.duration.get();
      return this.kind == KILL ? d * 1.7F + 0.1F : this.kind == CRIT ? d * 1.2F : d;
   }

   private boolean hasWork() {
      if (!this.isEnabled() || !this.showing) {
         return false;
      }

      if ((System.currentTimeMillis() - this.shownAt) / 1000.0F > this.life()) {
         this.showing = false;
         return false;
      }

      return Minecraft.getInstance().level != null && !Mc.hudHidden() && (Mc.screen() == null || Mc.screen() instanceof ChatScreen);
   }

   private void render() {
      if (!this.hasWork()) {
         return;
      }

      try {
         this.draw();
      } catch (RuntimeException e) {
         LOGGER.error("[Venti] Hit Markers failed to draw", e);
         this.showing = false;
      }
   }

   private void draw() {
      ImDrawList dl = ImGui.getForegroundDrawList();
      float s = 1.5F * ImGuiManager.getInstance().uiScale() * this.size.get() * (this.kind == KILL ? 1.3F : this.kind == CRIT ? 1.12F : 1.0F);
      float cx = Math.round(ImGui.getIO().getDisplaySizeX() * 0.5F);
      float cy = Math.round(ImGui.getIO().getDisplaySizeY() * 0.5F);
      float life = this.life();
      float t = CombatDraw.clamp((System.currentTimeMillis() - this.shownAt) / 1000.0F / life);
      float fadeStart = this.kind == KILL ? 0.6F : 0.45F;
      float alpha = Math.min(CombatDraw.clamp(t / 0.06F), 1.0F - CombatDraw.clamp((t - fadeStart) / (1.0F - fadeStart)));
      if (alpha <= 0.01F) {
         return;
      }

      int color = switch (this.kind) {
         case KILL -> this.killColor.argb();
         case CRIT -> this.critColor.argb();
         default -> this.hitColor.argb();
      };
      float punch = 1.0F + (this.kind == KILL ? 0.45F : 0.28F) * (1.0F - CombatDraw.easeOut(t / 0.35F));
      float th = Math.max(1.0F, this.thickness.get() * 1.25F * ImGuiManager.getInstance().uiScale());
      Marker m = new Marker(dl, cx, cy, s, punch, th, color, alpha, t);
      switch (this.style.get()) {
         case "Circle" -> circle(m);
         case "Brackets" -> brackets(m);
         case "Dot Pulse" -> dotPulse(m);
         default -> cross(m);
      }
   }

   private static void cross(Marker m) {
      float inner = 7.0F * m.s * m.punch;
      float outer = inner + 9.0F * m.s;
      float k = 0.70710677F;
      for (int i = 0; i < 4; i++) {
         float dx = (i == 0 || i == 3 ? -1.0F : 1.0F) * k;
         float dy = (i < 2 ? -1.0F : 1.0F) * k;
         stroke(m, m.cx + dx * inner, m.cy + dy * inner, m.cx + dx * outer, m.cy + dy * outer);
      }
   }

   private static void circle(Marker m) {
      float r = (10.0F + 4.0F * CombatDraw.easeOut(m.t)) * m.s * m.punch;
      m.dl.addCircle(m.cx, m.cy, r, CombatDraw.ink(0xFF000000, 0.45F * m.alpha), 40, m.th + 2.0F);
      m.dl.addCircle(m.cx, m.cy, r, CombatDraw.ink(m.color, m.alpha), 40, m.th);
   }

   private static void brackets(Marker m) {
      float gap = 11.0F * m.s * m.punch;
      float half = 8.0F * m.s;
      float arm = 4.5F * m.s;
      for (int side = -1; side <= 1; side += 2) {
         float x = m.cx + side * gap;
         float xi = x - side * arm;
         stroke(m, x, m.cy - half, x, m.cy + half);
         stroke(m, x, m.cy - half, xi, m.cy - half);
         stroke(m, x, m.cy + half, xi, m.cy + half);
      }
   }

   private static void dotPulse(Marker m) {
      float ring = (5.0F + 15.0F * CombatDraw.easeOut(m.t)) * m.s;
      float ringAlpha = m.alpha * (1.0F - CombatDraw.clamp(m.t * 1.15F));
      if (ringAlpha > 0.01F) {
         m.dl.addCircle(m.cx, m.cy, ring, CombatDraw.ink(m.color, ringAlpha), 40, Math.max(1.0F, m.th * (1.0F - m.t * 0.6F)));
      }

      float dot = Math.max(1.5F, (1.4F + m.th * 0.5F) * m.s * m.punch);
      m.dl.addCircleFilled(m.cx, m.cy, dot + 1.0F, CombatDraw.ink(0xFF000000, 0.45F * m.alpha), 20);
      m.dl.addCircleFilled(m.cx, m.cy, dot, CombatDraw.ink(m.color, m.alpha), 20);
   }

   private static void stroke(Marker m, float x1, float y1, float x2, float y2) {
      m.dl.addLine(x1, y1, x2, y2, CombatDraw.ink(0xFF000000, 0.45F * m.alpha), m.th + 2.0F);
      m.dl.addLine(x1, y1, x2, y2, CombatDraw.ink(m.color, m.alpha), m.th);
   }

   private record Marker(ImDrawList dl, float cx, float cy, float s, float punch, float th, int color, float alpha, float t) {
   }
}
