package dev.venti.modules.combatfx;

import dev.venti.compat.Mc;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ColorSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.imgui.ImGuiManager;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.modules.waypoints.WaypointRenderer;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

@Environment(EnvType.CLIENT)
public final class DamageNumbersModule extends Module {
   private static final String YOUR_HITS = "Your Hits";
   private static final String PLAYERS = "Players";
   private static final String MOBS = "Mobs";
   private static final String ALL = "All";
   private static final int MAX_POPUPS = 64;
   private static DamageNumbersModule instance;
   private final ModeSetting showFor = this.add("show-for", new ModeSetting("Show For", YOUR_HITS, YOUR_HITS, PLAYERS, MOBS, ALL));
   private final NumberSetting maxDistance = this.add("max-distance", new NumberSetting("Max Distance", 24.0F, 4.0F, 64.0F).step(1.0F));
   private final BooleanSetting showHeals = this.add("show-heals", new BooleanSetting("Show Heals", false));
   private final ModeSetting format = this.add("format", new ModeSetting("Format", "Health", "Health", "Hearts"));
   private final NumberSetting decimals = this.add("decimals", new NumberSetting("Decimals", 1.0F, 0.0F, 2.0F).step(1.0F));
   private final NumberSetting size = this.add("size", new NumberSetting("Size", 1.0F, 0.5F, 2.5F).step(0.05F));
   private final NumberSetting duration = this.add("duration", new NumberSetting("Duration (s)", 1.1F, 0.4F, 3.0F).step(0.1F));
   private final ColorSetting normalColor = this.add("normal-color", new ColorSetting("Normal Color", 0xFFF4F1FA));
   private final ColorSetting critColor = this.add("crit-color", new ColorSetting("Crit Color", 0xFFFFB547));
   private final ColorSetting healColor = this.add("heal-color", new ColorSetting("Heal Color", 0xFF5BE37D));
   private final BooleanSetting bigHits = this.add("big-hits", new BooleanSetting("Big Hits As Crits", false));
   private final NumberSetting bigHitAt = this.add("big-hit-at", new NumberSetting("Big Hit At", 8.0F, 1.0F, 40.0F).step(0.5F));
   private final Map<Integer, Float> health = new HashMap<>();
   private final Set<Integer> seen = new HashSet<>();
   private final List<Popup> popups = new ArrayList<>();
   private final float[] screen = new float[2];
   private ClientLevel level;

   public DamageNumbersModule() {
      super("damage-numbers", "Damage Numbers", "Pops up the damage dealt above entities, with bigger crits and optional heals. Never shows through walls.", ModuleCategory.RENDER);
      instance = this;
      this.healColor.visibleWhen(this.showHeals::get);
      this.bigHitAt.visibleWhen(this.bigHits::get);
      this.group("Numbers/Who", this.showFor, this.maxDistance, this.showHeals);
      this.group("Numbers/Format", this.format, this.decimals);
      this.group("Look/Style", this.size, this.duration);
      this.group("Look/Colors", this.normalColor, this.critColor, this.healColor);
      this.group("Look/Crits", this.bigHits, this.bigHitAt);
      CombatHits.hook();
      ImGuiManager.getInstance().addHudRenderer(this::render, this::hasWork);
   }

   static boolean active() {
      DamageNumbersModule module = instance;
      return module != null && module.isEnabled();
   }

   @Override
   protected void onDisable() {
      this.health.clear();
      this.popups.clear();
      this.level = null;
   }

   @Override
   protected void onTick() {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      ClientLevel world = mc.level;
      if (player == null || world == null) {
         this.onDisable();
         return;
      }

      if (world != this.level) {
         this.health.clear();
         this.popups.clear();
         this.level = world;
      }

      CombatHits.prune();
      Vec3 eye = Mc.camera().position();
      double range = this.maxDistance.get();
      this.seen.clear();
      for (Entity entity : world.entitiesForRendering()) {
         if (!(entity instanceof LivingEntity living) || living == player || living instanceof ArmorStand) {
            continue;
         }

         int id = living.getId();
         float hp = living.getHealth() + living.getAbsorptionAmount();
         this.seen.add(id);
         Float before = this.health.put(id, hp);
         if (before == null) {
            continue;
         }

         float delta = hp - before;
         if (Math.abs(delta) < 0.05F || delta > 0.0F && (!this.showHeals.get() || before <= 0.0F)) {
            continue;
         }

         if (living.distanceToSqr(player) > range * range || !this.wants(living) || living.isInvisibleTo(player)) {
            continue;
         }

         if (!clear(world, player, eye, living.getBoundingBox().getCenter()) && !clear(world, player, eye, living.getEyePosition())) {
            continue;
         }

         this.spawn(living, delta);
      }

      this.health.keySet().retainAll(this.seen);
      long now = System.currentTimeMillis();
      long life = Math.round(this.duration.get() * 1000.0F);
      Iterator<Popup> it = this.popups.iterator();
      while (it.hasNext()) {
         Popup popup = it.next();
         if (now - popup.born > life) {
            it.remove();
         } else {
            float t = (now - popup.born) / (float)life;
            popup.clear = clear(world, player, eye, new Vec3(popup.x, popup.y + rise(t), popup.z));
         }
      }
   }

   private boolean wants(LivingEntity living) {
      return switch (this.showFor.get()) {
         case PLAYERS -> living instanceof Player;
         case MOBS -> !(living instanceof Player);
         case ALL -> true;
         default -> CombatHits.ownTarget(living.getId());
      };
   }

   private void spawn(LivingEntity living, float delta) {
      ThreadLocalRandom random = ThreadLocalRandom.current();
      float amount = Math.abs(delta);
      int kind = delta > 0.0F ? Popup.HEAL : CombatHits.recentCrit(living.getId()) || this.bigHits.get() && amount >= this.bigHitAt.get() ? Popup.CRIT : Popup.NORMAL;
      double spread = Math.max(0.25, living.getBbWidth() * 0.55);
      double x = living.getX() + (random.nextDouble() * 2.0 - 1.0) * spread;
      double z = living.getZ() + (random.nextDouble() * 2.0 - 1.0) * spread;
      double y = living.getY() + living.getBbHeight() * 0.8 + random.nextDouble() * 0.3;
      if (this.popups.size() >= MAX_POPUPS) {
         this.popups.remove(0);
      }

      Popup popup = new Popup(x, y, z, this.label(amount, kind), kind, System.currentTimeMillis(), random.nextFloat() * 2.0F - 1.0F);
      popup.clear = true;
      popup.shown = 1.0F;
      this.popups.add(popup);
   }

   private String label(float amount, int kind) {
      float value = this.format.is("Hearts") ? amount / 2.0F : amount;
      int places = Math.max(Math.round(this.decimals.get()), value < 0.95F ? 1 : 0);
      String text = String.format(Locale.ROOT, "%." + places + "f", value);
      if (text.contains(".")) {
         text = text.replaceAll("0+$", "").replaceAll("\\.$", "");
      }

      return kind == Popup.HEAL ? "+" + text : text;
   }

   private static boolean clear(ClientLevel world, Entity viewer, Vec3 from, Vec3 to) {
      return world.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, viewer)).getType() == HitResult.Type.MISS;
   }

   private static double rise(float t) {
      return 0.75 * CombatDraw.easeOut(t);
   }

   private boolean hasWork() {
      return this.isEnabled() && !this.popups.isEmpty() && Minecraft.getInstance().level != null && !Mc.hudHidden()
         && (Mc.screen() == null || Mc.screen() instanceof ChatScreen);
   }

   private void render() {
      if (!this.hasWork()) {
         return;
      }

      try {
         this.draw();
      } catch (RuntimeException e) {
         LOGGER.error("[Venti] Damage Numbers failed to draw", e);
         this.popups.clear();
      }
   }

   private void draw() {
      ImDrawList dl = ImGui.getBackgroundDrawList();
      ImGuiManager gui = ImGuiManager.getInstance();
      ImFont font = gui.hudValueFont();
      float sw = ImGui.getIO().getDisplaySizeX();
      float sh = ImGui.getIO().getDisplaySizeY();
      float dt = Math.max(0.0F, Math.min(0.1F, gui.frameDelta()));
      float base = 34.0F * gui.uiScale() * this.size.get();
      long now = System.currentTimeMillis();
      float life = this.duration.get() * 1000.0F;
      Vec3 cam = WaypointRenderer.cameraPos();
      boolean hearts = this.format.is("Hearts");
      for (Popup p : this.popups) {
         float age = now - p.born;
         float t = CombatDraw.clamp(age / life);
         p.shown += ((p.clear ? 1.0F : 0.0F) - p.shown) * Math.min(1.0F, dt * 14.0F);
         float alpha = Math.min(CombatDraw.clamp(age / 90.0F), 1.0F - CombatDraw.clamp((t - 0.55F) / 0.45F)) * p.shown;
         if (alpha <= 0.01F) {
            continue;
         }

         double y = p.y + rise(t);
         if (!WaypointRenderer.project(p.x, y, p.z, sw, sh, this.screen)) {
            continue;
         }

         double dx = p.x - cam.x;
         double dy = y - cam.y;
         double dz = p.z - cam.z;
         float dist = (float)Math.sqrt(dx * dx + dy * dy + dz * dz);
         float perspective = Math.max(0.5F, Math.min(1.35F, 6.0F / Math.max(0.5F, dist)));
         float pop = p.kind == Popup.CRIT ? 1.32F : 1.0F;
         float spring = p.kind == Popup.CRIT ? CombatDraw.easeOutBack(age / 260.0F) : 0.55F + 0.45F * CombatDraw.easeOutBack(age / 200.0F);
         float px = Math.max(7.0F, base * perspective * pop * Math.max(0.2F, spring));
         int color = switch (p.kind) {
            case Popup.CRIT -> this.critColor.argb();
            case Popup.HEAL -> this.healColor.argb();
            default -> this.normalColor.argb();
         };
         float textW = CombatDraw.width(font, px, p.text);
         float icon = hearts ? px * 0.62F : 0.0F;
         float gap = hearts ? px * 0.14F : 0.0F;
         float w = textW + gap + icon;
         float sx = this.screen[0] + p.drift * px * 0.6F * CombatDraw.easeOut(t) - w * 0.5F;
         float sy = this.screen[1] - px * 0.5F;
         if (sx + w < -50.0F || sx > sw + 50.0F || sy + px < -50.0F || sy > sh + 50.0F) {
            continue;
         }

         if (p.kind == Popup.CRIT) {
            float glow = alpha * 0.35F * (1.0F - CombatDraw.clamp(age / 500.0F));
            if (glow > 0.01F) {
               float r = px * 0.06F;
               int g = CombatDraw.ink(color, glow);
               CombatDraw.text(dl, font, px, sx - r, sy, g, p.text);
               CombatDraw.text(dl, font, px, sx + r, sy, g, p.text);
               CombatDraw.text(dl, font, px, sx, sy - r, g, p.text);
               CombatDraw.text(dl, font, px, sx, sy + r, g, p.text);
            }
         }

         int fill = p.kind == Popup.CRIT && age < 120.0F ? CombatDraw.lighten(color, 0.6F * (1.0F - age / 120.0F)) : color;
         CombatDraw.outlinedText(dl, font, px, sx, sy, fill, alpha, p.text);
         if (hearts) {
            float hx = sx + textW + gap + icon * 0.5F;
            float hy = sy + px * 0.54F;
            float o = Math.max(1.0F, px / 18.0F);
            CombatDraw.heart(dl, hx, hy + o, icon + o * 2.0F, CombatDraw.ink(0xFF000000, 0.5F * alpha));
            CombatDraw.heart(dl, hx, hy, icon, CombatDraw.ink(p.kind == Popup.HEAL ? color : 0xFFFF4D5E, alpha));
         }
      }
   }

   private static final class Popup {
      static final int NORMAL = 0;
      static final int CRIT = 1;
      static final int HEAL = 2;
      final double x;
      final double y;
      final double z;
      final String text;
      final int kind;
      final long born;
      final float drift;
      boolean clear;
      float shown;

      Popup(double x, double y, double z, String text, int kind, long born, float drift) {
         this.x = x;
         this.y = y;
         this.z = z;
         this.text = text;
         this.kind = kind;
         this.born = born;
         this.drift = drift;
      }
   }
}
