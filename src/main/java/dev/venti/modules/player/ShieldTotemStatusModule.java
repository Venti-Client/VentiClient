package dev.venti.modules.player;

import dev.venti.compat.Mc;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.gui.image.ThemeImages;
import dev.venti.imgui.ImGuiManager;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.modules.friends.Friends;
import dev.venti.modules.hud.GameIcons;
import dev.venti.modules.waypoints.WaypointRenderer;
import dev.venti.modules.world.WorldQuads;
import imgui.ImDrawList;
import imgui.ImGui;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

public final class ShieldTotemStatusModule extends Module {
   private static final String ABOVE_HEAD = "Above Head";
   private static final String RING = "Ring";
   private static final String BOTH = "Both";
   private static final int SHIELD_RGB = 0x4FA8FF;
   private static final int TOTEM_RGB = 0xFFC53D;
   private static final Identifier SHIELD_TEXTURE = Identifier.withDefaultNamespace("textures/entity/shield_base_nopattern.png");
   private static final float FADE_RATE = 12.0F;
   private static final float HOLD_LEVEL = 0.5F;
   private static final int SEGMENTS = 48;
   private final ModeSetting style = this.add("style", new ModeSetting("Style", ABOVE_HEAD, ABOVE_HEAD, RING, BOTH));
   private final NumberSetting range = this.add("range", new NumberSetting("Range", 32.0F, 8.0F, 64.0F).step(1.0F));
   private final BooleanSetting showShield = this.add("show-shield", new BooleanSetting("Show Shield", true));
   private final BooleanSetting shieldHeld = this.add("shield-held", new BooleanSetting("Shield While Held", false));
   private final BooleanSetting showTotem = this.add("show-totem", new BooleanSetting("Show Totem", true));
   private final BooleanSetting showFriends = this.add("show-friends", new BooleanSetting("Friends & Teammates", true));
   private final NumberSetting iconSize = this.add("icon-size", new NumberSetting("Icon Size", 1.0F, 0.6F, 2.0F).step(0.05F));
   private final Int2ObjectOpenHashMap<Tracked> tracked = new Int2ObjectOpenHashMap<>();
   private final float[] screen = new float[3];
   private long animStamp;

   public ShieldTotemStatusModule() {
      super(
         "shield-totem-status",
         "Shield & Totem Status",
         "Small indicators on players you can see: a shield when they block and a totem when they hold one.",
         ModuleCategory.RENDER
      );
      this.shieldHeld.visibleWhen(this.showShield::get);
      this.iconSize.visibleWhen(() -> !this.style.is(RING));
      this.group("Status/Display", this.style, this.iconSize, this.range);
      this.group("Status/Show", this.showShield, this.shieldHeld, this.showTotem, this.showFriends);
   }

   public static ShieldTotemStatusModule get() {
      return Modules.get(ShieldTotemStatusModule.class);
   }

   @Override
   protected void onEnable() {
      this.tracked.clear();
      this.animStamp = 0L;
   }

   @Override
   protected void onDisable() {
      this.tracked.clear();
   }

   @Override
   protected void onTick() {
      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc.level;
      LocalPlayer self = mc.player;
      if (level == null || self == null) {
         this.tracked.clear();
         return;
      }

      Vec3 eye = Mc.camera().position();
      double maxRange = this.range.get();
      double maxSqr = maxRange * maxRange;
      for (Tracked t : this.tracked.values()) {
         t.seen = false;
      }

      for (Player player : level.players()) {
         if (player == self || player == mc.getCameraEntity() || player.isSpectator() || !player.isAlive() || player.isInvisibleTo(self)) {
            continue;
         }

         if (player.distanceToSqr(eye) > maxSqr || !player.shouldRender(eye.x, eye.y, eye.z)) {
            continue;
         }

         if (!this.showFriends.get() && (Friends.isFriend(player) || player.isAlliedTo(self))) {
            continue;
         }

         Tracked t = this.tracked.get(player.getId());
         if (t == null) {
            t = new Tracked(player);
            this.tracked.put(player.getId(), t);
         }

         t.player = player;
         t.seen = true;
         t.visible = canSee(level, eye, player);
         t.blocking = player.isBlocking();
         t.holdingShield = isShield(player.getMainHandItem()) || isShield(player.getOffhandItem());
         t.holdingTotem = player.getMainHandItem().is(Items.TOTEM_OF_UNDYING) || player.getOffhandItem().is(Items.TOTEM_OF_UNDYING);
      }

      ObjectIterator<Tracked> it = this.tracked.values().iterator();
      while (it.hasNext()) {
         Tracked t = it.next();
         if (!t.seen) {
            t.visible = false;
            if (t.player.isRemoved() || t.player.level() != level || t.alpha() <= 0.004F) {
               it.remove();
            }
         }
      }
   }

   private static boolean isShield(ItemStack stack) {
      return !stack.isEmpty() && stack.getItem() instanceof ShieldItem;
   }

   private static boolean canSee(ClientLevel level, Vec3 eye, Player target) {
      Vec3 head = target.getEyePosition();
      Vec3 body = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
      return clear(level, eye, head) || clear(level, eye, body);
   }

   private static boolean clear(ClientLevel level, Vec3 from, Vec3 to) {
      return level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty())).getType() == HitResult.Type.MISS;
   }

   private void animate() {
      long now = System.nanoTime();
      float dt = this.animStamp == 0L ? 0.0F : Math.min(0.1F, (float)(now - this.animStamp) / 1.0E9F);
      this.animStamp = now;
      float k = 1.0F - (float)Math.exp(-FADE_RATE * dt);
      boolean shield = this.showShield.get();
      boolean held = this.shieldHeld.get();
      boolean totem = this.showTotem.get();
      for (Tracked t : this.tracked.values()) {
         float shieldGoal = !shield ? 0.0F : t.blocking ? 1.0F : held && t.holdingShield ? HOLD_LEVEL : 0.0F;
         t.vis += ((t.visible ? 1.0F : 0.0F) - t.vis) * k;
         t.shield += (shieldGoal - t.shield) * k;
         t.raise += ((shield && t.blocking ? 1.0F : 0.0F) - t.raise) * k;
         t.totem += ((totem && t.holdingTotem ? 1.0F : 0.0F) - t.totem) * k;
      }
   }

   public void render3D(float partialTick) {
      this.animate();
      if (this.style.is(ABOVE_HEAD) || this.tracked.isEmpty()) {
         return;
      }

      WorldQuads layer = WorldQuads.layer(false);
      float time = (System.nanoTime() % 4_000_000_000L) / 1.0E9F;
      for (Tracked t : this.tracked.values()) {
         float vis = t.vis;
         if (vis <= 0.004F || t.player.isRemoved()) {
            continue;
         }

         Vec3 pos = t.player.getPosition(partialTick);
         double base = t.player.getBbWidth() * 0.5 + 0.3;
         double y = pos.y + 0.03;
         float shieldA = vis * t.shield * (0.75F + 0.25F * t.raise * (0.5F + 0.5F * (float)Math.sin(time * Math.PI * 2.0)));
         float totemA = vis * t.totem;
         boolean both = shieldA > 0.004F && totemA > 0.004F;
         if (shieldA > 0.004F) {
            ring(layer, pos.x, y, pos.z, base, SHIELD_RGB, shieldA);
         }

         if (totemA > 0.004F) {
            ring(layer, pos.x, y + 0.002, pos.z, both ? base - 0.13 : base, TOTEM_RGB, totemA);
         }
      }
   }

   private static void ring(WorldQuads layer, double cx, double y, double cz, double radius, int rgb, float alpha) {
      band(layer, cx, y, cz, radius - 0.035, radius + 0.035, rgb, alpha);
      band(layer, cx, y, cz, radius + 0.035, radius + 0.075, rgb, alpha * 0.35F);
      band(layer, cx, y, cz, radius + 0.075, radius + 0.13, rgb, alpha * 0.14F);
      band(layer, cx, y, cz, radius - 0.08, radius - 0.035, rgb, alpha * 0.22F);
   }

   private static void band(WorldQuads layer, double cx, double y, double cz, double inner, double outer, int rgb, float alpha) {
      int a = Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F);
      if (a < 3) {
         return;
      }

      int argb = a << 24 | rgb;
      double step = Math.PI * 2.0 / SEGMENTS;
      double c0 = 1.0;
      double s0 = 0.0;
      for (int i = 1; i <= SEGMENTS; i++) {
         double c1 = Math.cos(step * i);
         double s1 = Math.sin(step * i);
         layer.quad(
            cx + c0 * inner, y, cz + s0 * inner,
            cx + c0 * outer, y, cz + s0 * outer,
            cx + c1 * outer, y, cz + s1 * outer,
            cx + c1 * inner, y, cz + s1 * inner,
            argb
         );
         c0 = c1;
         s0 = s1;
      }
   }

   public boolean hasWork() {
      Minecraft mc = Minecraft.getInstance();
      return this.isEnabled()
         && !this.style.is(RING)
         && !this.tracked.isEmpty()
         && mc.level != null
         && mc.player != null
         && !Mc.hudHidden()
         && (Mc.screen() == null || Mc.screen() instanceof ChatScreen);
   }

   public void render() {
      if (!this.hasWork()) {
         return;
      }

      this.animate();
      Minecraft mc = Minecraft.getInstance();
      float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      ImDrawList dl = ImGui.getBackgroundDrawList();
      float ui = ImGuiManager.getInstance().uiScale();
      float base = 26.0F * ui * this.iconSize.get();
      for (Tracked t : this.tracked.values()) {
         float vis = t.vis;
         float shieldA = vis * t.shield;
         float totemA = vis * t.totem;
         if (shieldA <= 0.004F && totemA <= 0.004F || t.player.isRemoved()) {
            continue;
         }

         Vec3 pos = t.player.getPosition(partial);
         double lift = t.player.isCrouching() ? 0.5 : 0.72;
         if (!WaypointRenderer.project(pos.x, pos.y + t.player.getBbHeight() + lift, pos.z, this.screen)) {
            continue;
         }

         float sx = this.screen[0];
         float sy = this.screen[1];
         float near = Math.max(0.0F, Math.min(1.0F, this.screen[2] * 0.42F / base));
         float size = base * (0.62F + 0.38F * near);
         float gap = size * 0.28F;
         boolean drawShield = shieldA > 0.004F;
         boolean drawTotem = totemA > 0.004F;
         float wShield = drawShield ? size : 0.0F;
         float wTotem = drawTotem ? size : 0.0F;
         float total = wShield + wTotem + (drawShield && drawTotem ? gap : 0.0F);
         float x = sx - total * 0.5F;
         float y = sy - size;
         if (sx < -total || sx > ImGui.getIO().getDisplaySizeX() + total || sy < -size * 2.0F || sy > ImGui.getIO().getDisplaySizeY() + size) {
            continue;
         }

         if (drawShield) {
            this.chip(dl, x, y - (1.0F - shieldA) * size * 0.25F, size, SHIELD_RGB, shieldA, t.raise * vis, true);
            x += wShield + gap;
         }

         if (drawTotem) {
            this.chip(dl, x, y - (1.0F - totemA) * size * 0.25F, size, TOTEM_RGB, totemA, totemA, false);
         }
      }
   }

   private void chip(ImDrawList dl, float x, float y, float size, int rgb, float alpha, float glow, boolean shield) {
      float r = size * 0.3F;
      float x0 = Math.round(x);
      float y0 = Math.round(y);
      float x1 = x0 + Math.round(size);
      float y1 = y0 + Math.round(size);
      if (glow > 0.01F) {
         float g = size * 0.12F;
         dl.addRectFilled(x0 - g * 2.0F, y0 - g * 2.0F, x1 + g * 2.0F, y1 + g * 2.0F, abgr(rgb, 0.07F * glow), r + g * 2.0F);
         dl.addRectFilled(x0 - g, y0 - g, x1 + g, y1 + g, abgr(rgb, 0.16F * glow), r + g);
      }

      dl.addRectFilled(x0, y0 + 1.0F, x1, y1 + 2.0F, abgr(0x000000, 0.35F * alpha), r);
      dl.addRectFilled(x0, y0, x1, y1, abgr(0x14161C, 0.86F * alpha), r);
      dl.addRect(x0 + 0.5F, y0 + 0.5F, x1 - 0.5F, y1 - 0.5F, abgr(rgb, alpha * (0.45F + 0.55F * glow)), r, 0, Math.max(1.0F, size * 0.07F));
      if (shield) {
         this.shieldIcon(dl, x0, y0, x1 - x0, alpha);
      } else {
         this.totemIcon(dl, x0, y0, x1 - x0, alpha);
      }
   }

   private void shieldIcon(ImDrawList dl, float x, float y, float size, float alpha) {
      float h = Math.round(size * 0.7F);
      float w = Math.round(h * 12.0F / 22.0F);
      float ix = Math.round(x + (size - w) * 0.5F);
      float iy = Math.round(y + (size - h) * 0.5F);
      ThemeImages.Texture texture = GameIcons.texture(SHIELD_TEXTURE);
      if (texture != null) {
         float unit = 1.0F / 64.0F;
         dl.addImage(texture.id(), ix, iy, ix + w, iy + h, unit, unit, 13.0F * unit, 23.0F * unit, abgr(0xFFFFFF, alpha));
      } else {
         float cx = x + size * 0.5F;
         dl.addRectFilled(ix, iy, ix + w, iy + h * 0.6F, abgr(SHIELD_RGB, alpha), w * 0.2F);
         dl.addTriangleFilled(ix, iy + h * 0.55F, ix + w, iy + h * 0.55F, cx, iy + h, abgr(SHIELD_RGB, alpha));
      }
   }

   private void totemIcon(ImDrawList dl, float x, float y, float size, float alpha) {
      float s = Math.round(size * 0.78F);
      float ix = Math.round(x + (size - s) * 0.5F);
      float iy = Math.round(y + (size - s) * 0.5F);
      ThemeImages.Texture texture = GameIcons.item(Items.TOTEM_OF_UNDYING);
      if (texture != null) {
         float v1 = texture.height() > texture.width() ? (float)texture.width() / texture.height() : 1.0F;
         dl.addImage(texture.id(), ix, iy, ix + s, iy + s, 0.0F, 0.0F, 1.0F, v1, abgr(0xFFFFFF, alpha));
      } else {
         float cx = x + size * 0.5F;
         dl.addCircleFilled(cx, iy + s * 0.3F, s * 0.22F, abgr(TOTEM_RGB, alpha));
         dl.addRectFilled(cx - s * 0.2F, iy + s * 0.5F, cx + s * 0.2F, iy + s, abgr(TOTEM_RGB, alpha), s * 0.08F);
      }
   }

   private static int abgr(int rgb, float alpha) {
      int a = Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F);
      return a << 24 | (rgb & 0xFF) << 16 | rgb & 0xFF00 | rgb >> 16 & 0xFF;
   }

   private static final class Tracked {
      Player player;
      boolean seen;
      boolean visible;
      boolean blocking;
      boolean holdingShield;
      boolean holdingTotem;
      float vis;
      float shield;
      float raise;
      float totem;

      Tracked(Player player) {
         this.player = player;
      }

      float alpha() {
         return this.vis * Math.max(this.shield, this.totem);
      }
   }
}
