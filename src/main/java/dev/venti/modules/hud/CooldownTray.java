package dev.venti.modules.hud;

import dev.venti.imgui.ImGuiManager;
import dev.venti.mixin.hud.CooldownEntryAccessor;
import dev.venti.mixin.hud.ItemCooldownManagerAccessor;
import imgui.ImDrawList;
import imgui.ImFont;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The cooldown HUD element: every group in the local player's {@link ItemCooldowns} (ender pearl, chorus fruit, a shield
 * disabled by an axe, goat horns, wind charges, items with a {@code use_cooldown} component and anything a server or
 * datapack sets), sorted by time left and drawn in one of five styles.
 */
final class CooldownTray {
   /** Light blue Venti V and glow shown once a cooldown is over. */
   private static final int READY_MARK = 0xFF7FD4FF;
   /** Ink on top of a light blue (ready) chip. */
   private static final int READY_INK = 0xFF0B2230;
   private static final float APPEAR_TIME = 0.18F;
   private static final float READY_TIME = 0.45F;
   private static final float VANISH_TIME = 0.22F;
   private static final float LOOKUP_INTERVAL = 0.5F;
   private static final float MOVE_RATE = 18.0F;
   private static final int CHIP_COLUMNS = 4;
   private static final float TAU = (float) (Math.PI * 2);
   private static final float TOP = (float) (-Math.PI / 2);
   private static final String[] TENTHS = new String[100];
   private static final String[] SECONDS = new String[100];
   private static final String[] MINUTES = new String[100];
   private static final String[] TENTHS_BARE = new String[100];
   private static final String[] SECONDS_BARE = new String[100];
   private static final String[] MINUTES_BARE = new String[100];
   private static final Comparator<CooldownTray.Slot> BY_TIME_LEFT = (a, b) -> Float.compare(a.sortKey, b.sortKey);
   private final List<CooldownTray.Slot> slots = new ArrayList<>();
   private final List<CooldownTray.Slot> pool = new ArrayList<>();
   private final CooldownTray.Slot[] samples = new CooldownTray.Slot[4];
   private final List<CooldownTray.Slot> sampleView;
   private LocalPlayer owner;
   private boolean sampling;
   private CooldownTray.Style style = CooldownTray.Style.RADIAL;
   private boolean names = true;
   private int maxEntries = 6;
   private float clock;
   private float dt;
   private float tickRate = 20.0F;
   private float planW = 1.0F;
   private float planH = 1.0F;
   private float chipW = -1.0F;
   private float chipH = -1.0F;

   CooldownTray() {
      Item[] items = new Item[]{Items.ENDER_PEARL, Items.CHORUS_FRUIT, Items.SHIELD, Items.WIND_CHARGE};
      float[] seconds = new float[]{20.0F, 1.0F, 5.0F, 0.5F};

      for (int i = 0; i < this.samples.length; i++) {
         CooldownTray.Slot sample = new CooldownTray.Slot();
         sample.item = items[i];
         sample.total = seconds[i] * 20.0F;
         sample.presence = 1.0F;
         sample.vis = 1.0F;
         sample.resolved = true;
         this.samples[i] = sample;
      }

      this.sampleView = List.of(this.samples);
   }

   enum Style {
      RADIAL,
      BARS,
      CHIPS,
      HALO,
      SANDBAR;

      boolean row() {
         return this == RADIAL || this == HALO || this == SANDBAR;
      }
   }

   void reset() {
      for (CooldownTray.Slot slot : this.slots) {
         slot.group = null;
         slot.item = null;
         slot.name = null;
         this.pool.add(slot);
      }

      this.slots.clear();
      this.owner = null;
   }

   boolean visible() {
      return this.sampling || !this.slots.isEmpty();
   }

   void update(Minecraft mc, HudModule hud, boolean active, boolean editMode, float dt) {
      this.clock += dt;
      this.dt = dt;
      this.style = hud.cooldownStyle();
      this.names = hud.cooldownNames();
      this.maxEntries = hud.cooldownMaxEntries();
      float rate = mc.level == null ? 20.0F : mc.level.tickRateManager().tickrate();
      this.tickRate = rate > 0.0F ? rate : 20.0F;
      LocalPlayer player = mc.player;
      if (player != this.owner) {
         this.reset();
         this.owner = player;
      }

      for (CooldownTray.Slot slot : this.slots) {
         slot.live = false;
      }

      if (active && player != null) {
         this.collect(mc, player);
      }

      for (int i = this.slots.size() - 1; i >= 0; i--) {
         CooldownTray.Slot slot = this.slots.get(i);
         slot.ready = Math.max(0.0F, slot.ready - dt / READY_TIME);
         if (slot.live) {
            slot.presence = Math.min(1.0F, slot.presence + dt / APPEAR_TIME);
            if (!slot.resolved && this.clock >= slot.lookupAt && player != null) {
               this.resolve(player, slot);
               slot.lookupAt = this.clock + LOOKUP_INTERVAL;
            }
         } else {
            if (!slot.done) {
               slot.done = true;
               slot.remaining = 0.0F;
               slot.complete = active;
               slot.ready = active ? 1.0F : 0.0F;
            }

            if (slot.ready <= 0.0F) {
               slot.presence -= dt / VANISH_TIME;
               if (slot.presence <= 0.0F) {
                  this.slots.remove(i);
                  slot.group = null;
                  slot.item = null;
                  slot.name = null;
                  this.pool.add(slot);
               }
            }
         }
      }

      // Finished entries keep their last key, so they stay put while they flash and fade.
      this.slots.sort(BY_TIME_LEFT);
      this.sampling = editMode && this.slots.isEmpty();
      if (this.sampling) {
         for (int ix = 0; ix < this.samples.length; ix++) {
            CooldownTray.Slot sample = this.samples[ix];
            float phase = (this.clock * 0.3F + ix * 0.27F) % 1.0F;
            boolean wasReady = sample.complete;
            sample.complete = phase >= 0.84F;
            sample.done = sample.complete;
            sample.remaining = sample.complete ? 0.0F : (1.0F - phase / 0.84F) * sample.total;
            if (sample.complete && !wasReady) {
               sample.ready = 1.0F;
            }

            sample.ready = Math.max(0.0F, sample.ready - dt / READY_TIME);
            if (sample.name == null) {
               sample.name = new ItemStack(sample.item).getHoverName().getString();
            }
         }
      }

      int shown = 0;

      for (CooldownTray.Slot slot : this.view()) {
         boolean in = shown < this.maxEntries;
         if (in) {
            shown++;
         }

         slot.vis = in ? Math.min(1.0F, slot.vis + dt / APPEAR_TIME) : Math.max(0.0F, slot.vis - dt / VANISH_TIME);
      }
   }

   private List<CooldownTray.Slot> view() {
      return this.sampling ? this.sampleView : this.slots;
   }

   private void collect(Minecraft mc, LocalPlayer player) {
      ItemCooldowns cooldowns = player.getCooldowns();
      ItemCooldownManagerAccessor access = (ItemCooldownManagerAccessor)cooldowns;
      int tick = access.venti$TickCount();
      float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);

      // Keyed by cooldown group, so a use_cooldown group shared by several items shows once.
      for (Entry<Identifier, ?> entry : access.venti$Cooldowns().entrySet()) {
         CooldownEntryAccessor span = (CooldownEntryAccessor)entry.getValue();
         int start = span.venti$StartTime();
         int end = span.venti$EndTime();
         float left = end - (tick + partial);
         if (left > 0.0F) {
            CooldownTray.Slot slot = this.find(entry.getKey());
            if (slot == null) {
               slot = this.open(entry.getKey());
            }

            slot.live = true;
            slot.done = false;
            slot.complete = false;
            slot.remaining = left;
            slot.total = Math.max(1.0F, (float)(end - start));
            slot.sortKey = left;
         }
      }
   }

   private CooldownTray.Slot find(Identifier group) {
      for (CooldownTray.Slot slot : this.slots) {
         if (group.equals(slot.group)) {
            return slot;
         }
      }

      return null;
   }

   private CooldownTray.Slot open(Identifier group) {
      CooldownTray.Slot slot = this.pool.isEmpty() ? new CooldownTray.Slot() : this.pool.remove(this.pool.size() - 1);
      slot.group = group;
      slot.item = null;
      slot.name = null;
      slot.fitted = null;
      slot.resolved = false;
      slot.lookupAt = 0.0F;
      slot.presence = 0.0F;
      slot.vis = 0.0F;
      slot.ready = 0.0F;
      slot.done = false;
      slot.complete = false;
      slot.placed = false;
      this.slots.add(slot);
      return slot;
   }

   /** Finds a stack in that cooldown group for the icon and name; falls back to the item whose id is the group id. */
   private void resolve(LocalPlayer player, CooldownTray.Slot slot) {
      Inventory inventory = player.getInventory();
      ItemCooldowns cooldowns = player.getCooldowns();

      for (int i = 0; i < inventory.getContainerSize(); i++) {
         ItemStack stack = inventory.getItem(i);
         if (!stack.isEmpty() && slot.group.equals(cooldowns.getCooldownGroup(stack))) {
            slot.item = stack.getItem();
            slot.name = stack.getHoverName().getString();
            slot.fitted = null;
            slot.resolved = true;
            return;
         }
      }

      // Not in the inventory (thrown, dropped, or a custom group): keep looking now and then, and show what we can meanwhile.
      if (BuiltInRegistries.ITEM.containsKey(slot.group)) {
         if (slot.item == null) {
            slot.item = (Item)BuiltInRegistries.ITEM.getValue(slot.group);
            slot.name = new ItemStack(slot.item).getHoverName().getString();
            slot.fitted = null;
         }
      } else if (slot.name == null) {
         slot.name = prettify(slot.group.getPath());
         slot.fitted = null;
      }
   }

   private static String prettify(String path) {
      String base = path.substring(path.lastIndexOf('/') + 1);
      StringBuilder out = new StringBuilder(base.length());
      boolean upper = true;

      for (int i = 0; i < base.length(); i++) {
         char c = base.charAt(i);
         if (c == '_' || c == '-' || c == '.') {
            out.append(' ');
            upper = true;
         } else {
            out.append(upper ? Character.toUpperCase(c) : c);
            upper = false;
         }
      }

      return out.toString();
   }

   // ---------------------------------------------------------------- layout

   private static float weight(CooldownTray.Slot slot) {
      return HudGlyphs.easeOutQuint(slot.presence) * HudGlyphs.easeOutQuint(slot.vis);
   }

   private static float pad(float s) {
      return Math.round(6.0F * s);
   }

   private float columnWidth(float s) {
      return this.style == CooldownTray.Style.RADIAL
         ? (this.names ? Math.max(radialTile(s), Math.round(56.0F * s)) : radialTile(s))
         : 32.0F * s;
   }

   private float columnGap(float s) {
      return this.style == CooldownTray.Style.RADIAL ? Math.round(6.0F * s) : 5.0F * s;
   }

   private static float radialTile(float s) {
      return Math.round(30.0F * s);
   }

   private static float barHeight(float s) {
      return Math.max(2.0F, (float)Math.round(3.0F * s));
   }

   private static float barRow(float s) {
      return Math.round(18.0F * s);
   }

   private static float barGap(float s) {
      return Math.round(4.0F * s);
   }

   private static float pillWidth(float s) {
      return Math.round(64.0F * s);
   }

   private static int valuePx(float s) {
      return HudChrome.px(13.0F, s);
   }

   private static int namePx(float s) {
      return HudChrome.px(11.0F, s);
   }

   private static ImFont valueFont() {
      return ImGuiManager.getInstance().hudTextFont();
   }

   private static ImFont labelFont() {
      return ImGuiManager.getInstance().hudLabelFont();
   }

   private static float valueWidth(float s) {
      ImFont font = valueFont();
      int px = valuePx(s);
      return Math.max(HudChrome.tabularWidth(font, px, "9.9s"), HudChrome.tabularWidth(font, px, "99s"));
   }

   private static float chipWidth(float s) {
      return Math.round(5.0F * s + GameIcons.pixels(16.0F * s) + 4.0F * s + valueWidth(s) + 7.0F * s);
   }

   private static float chipHeight(float s) {
      return Math.round(22.0F * s);
   }

   private float rowHeight(float s) {
      return switch (this.style) {
         case RADIAL -> radialTile(s) + (this.names ? Math.round(3.0F * s) + namePx(s) : 0.0F);
         case SANDBAR -> GameIcons.pixels(18.0F * s) + 3.0F * s + barHeight(s) + 2.0F * s + HudChrome.px(14.0F, s);
         default -> Math.round(26.0F * s) + 2.0F * s + HudChrome.px(14.0F, s);
      };
   }

   float planWidth(float s) {
      this.plan(s);
      return this.planW;
   }

   float planHeight(float s) {
      return this.planH;
   }

   /** Works out where each entry goes and the element's size; positions glide so re-sorting and removals never jump. */
   private void plan(float s) {
      if (!this.visible()) {
         this.planW = 1.0F;
         this.planH = 1.0F;
         this.chipW = -1.0F;
         return;
      }

      List<CooldownTray.Slot> shown = this.view();
      float pad = pad(s);
      float w;
      float h;
      switch (this.style) {
         case BARS: {
            float row = barRow(s);
            float gap = barGap(s);
            float y = pad;

            for (CooldownTray.Slot slot : shown) {
               this.target(slot, pad, y);
               y += weight(slot) * (row + gap);
            }

            w = pad * 2.0F + GameIcons.pixels(16.0F * s) + Math.round(6.0F * s) + pillWidth(s) + Math.round(6.0F * s) + valueWidth(s);
            h = pad * 2.0F + Math.max(0.0F, y - pad - gap);
            break;
         }
         case CHIPS: {
            float cw = chipWidth(s);
            float ch = chipHeight(s);
            float gap = Math.round(4.0F * s);
            int columns = Math.max(1, Math.min(CHIP_COLUMNS, this.maxEntries));
            int index = 0;

            for (CooldownTray.Slot slot : shown) {
               if (slot.vis > 0.0F) {
                  this.target(slot, index % columns * (cw + gap), index / columns * (ch + gap));
                  index++;
               }
            }

            int used = Math.max(1, index);
            int cols = Math.min(columns, used);
            int rows = (used + columns - 1) / columns;
            float tw = cols * cw + (cols - 1) * gap;
            float th = rows * ch + (rows - 1) * gap;
            if (this.chipW < 0.0F) {
               this.chipW = tw;
               this.chipH = th;
            } else {
               this.chipW = HudGlyphs.approach(this.chipW, tw, MOVE_RATE, this.dt);
               this.chipH = HudGlyphs.approach(this.chipH, th, MOVE_RATE, this.dt);
            }

            w = this.chipW;
            h = this.chipH;
            break;
         }
         default: {
            float col = this.columnWidth(s);
            float gap = this.columnGap(s);
            float x = pad;

            for (CooldownTray.Slot slot : shown) {
               this.target(slot, x, pad);
               x += weight(slot) * (col + gap);
            }

            w = pad * 2.0F + Math.max(0.0F, x - pad - gap);
            h = pad * 2.0F + this.rowHeight(s);
         }
      }

      if (this.style != CooldownTray.Style.CHIPS) {
         this.chipW = -1.0F;
      }

      this.planW = Math.max(1.0F, (float)Math.round(w));
      this.planH = Math.max(1.0F, (float)Math.round(h));
   }

   private void target(CooldownTray.Slot slot, float tx, float ty) {
      if (!slot.placed || slot.style != this.style) {
         slot.x = tx;
         slot.y = ty;
         slot.placed = true;
         slot.style = this.style;
      } else {
         slot.x = HudGlyphs.approach(slot.x, tx, MOVE_RATE, this.dt);
         slot.y = HudGlyphs.approach(slot.y, ty, MOVE_RATE, this.dt);
      }
   }

   // ---------------------------------------------------------------- drawing

   void draw(ImDrawList dl, HudLayoutStore.HudElementState state, float x, float y, float alpha, boolean shadow, int accent) {
      if (alpha <= 0.004F || !this.visible()) {
         return;
      }

      List<CooldownTray.Slot> shown = this.view();
      float total = 0.0F;

      for (CooldownTray.Slot slot : shown) {
         total += slot.presence * slot.vis;
      }

      float cardAlpha = alpha * HudGlyphs.easeOutQuint(Math.min(1.0F, total));
      if (cardAlpha <= 0.004F) {
         return;
      }

      float s = HudRenderer.scaleOf(state);
      float w = state.width;
      float h = state.height;
      int surface = HudRenderer.fill(state);
      boolean guard = HudChrome.needsTextGuard(surface);
      float rounding = HudRenderer.hudRounding() * s;
      if (this.style != CooldownTray.Style.CHIPS) {
         HudChrome.card(dl, surface, x, y, w, h, rounding, cardAlpha, shadow, s);
      }

      float bleed = 10.0F * s;
      if (this.style.row()) {
         dl.pushClipRect(x, y - bleed, x + w, y + h + bleed, true);
      } else {
         dl.pushClipRect(x - bleed, y - bleed, x + w + bleed, y + h + bleed, true);
      }

      for (CooldownTray.Slot slot : shown) {
         float a = alpha * weight(slot);
         if (a <= 0.004F) {
            continue;
         }

         float sx = x + slot.x;
         float sy = y + slot.y;
         switch (this.style) {
            case RADIAL -> this.drawRadial(dl, slot, sx, sy, s, a, accent, guard);
            case BARS -> this.drawBar(dl, slot, sx, sy, w - pad(s) * 2.0F, s, a, accent, guard);
            case CHIPS -> this.drawChip(dl, slot, Math.round(sx), Math.round(sy), s, a, accent, surface, rounding, shadow);
            case HALO -> {
               float tile = 32.0F * s;
               this.drawHalo(dl, slot, sx + tile * 0.5F, sy + Math.round(26.0F * s) * 0.5F, s, a, accent);
               this.drawCaption(dl, slot, sx + tile * 0.5F, Math.round(sy + Math.round(26.0F * s) + 2.0F * s), s, a, guard);
            }
            case SANDBAR -> {
               float tile = 32.0F * s;
               this.drawSandbar(dl, slot, Math.round(sx), sy, tile, s, a, accent);
               float body = GameIcons.pixels(18.0F * s) + 3.0F * s + barHeight(s);
               this.drawCaption(dl, slot, sx + tile * 0.5F, Math.round(sy + body + 2.0F * s), s, a, guard);
            }
         }
      }

      dl.popClipRect();
   }

   /** Radial: a rounded tile with the item, a dark wedge over the time left sweeping clockwise, the seconds on top. */
   private void drawRadial(ImDrawList dl, CooldownTray.Slot slot, float cx0, float ty, float s, float a, int accent, boolean guard) {
      float tile = radialTile(s);
      float col = this.columnWidth(s);
      float tx = Math.round(cx0 + (col - tile) * 0.5F);
      ty = Math.round(ty);
      float half = tile * 0.5F;
      float cx = tx + half;
      float cy = ty + half;
      float r = Math.min(half - 1.0F, Math.max(2.0F * s, HudRenderer.hudRounding() * s * 0.75F));
      boolean ready = slot.complete;
      float glow = slot.ready;
      float stroke = Math.max(1.0F, 1.5F * s);
      if (glow > 0.0F) {
         float grow = (1.0F - glow) * 6.0F * s;
         dl.addRect(tx - grow, ty - grow, tx + tile + grow, ty + tile + grow, HudGlyphs.ink(READY_MARK, a * glow * 0.85F), r + grow, 0, stroke);
      }

      dl.addRectFilled(tx, ty, tx + tile, ty + tile, HudChrome.scaleAlpha(0x26FFFFFF, a), r);
      int icon = (int)GameIcons.pixels(16.0F * s);
      drawItem(dl, slot, cx - icon * 0.5F, cy - icon * 0.5F, icon, s, a);
      float left = ready ? 0.0F : fraction(slot);
      if (left > 0.0F) {
         wedge(dl, cx, cy, half - 0.5F, Math.max(0.0F, r - 0.5F), TOP + TAU * (1.0F - left), TAU * left, HudChrome.scaleAlpha(0x99000000, a));
      }

      if (ready || glow > 0.0F) {
         float tint = Math.max(ready ? 0.2F : 0.0F, glow * 0.55F);
         dl.addRectFilled(tx, ty, tx + tile, ty + tile, HudGlyphs.ink(READY_MARK, a * tint), r);
      }

      int border = HudChrome.mix(accent | 0xFF000000, HudChrome.abgr(READY_MARK), ready ? 1.0F : glow);
      dl.addRect(tx, ty, tx + tile, ty + tile, HudChrome.scaleAlpha(border, a), r, 0, stroke);
      if (ready) {
         HudGlyphs.vee(dl, cx, cy, tile * 0.4F, HudGlyphs.ink(READY_MARK, a));
      } else {
         ImFont font = valueFont();
         int px = valuePx(s);
         String value = seconds(slot.remaining / this.tickRate, false);
         float vw = HudChrome.tabularWidth(font, px, value);
         float vy = Math.round(cy - HudChrome.ascent(font, px) * 0.62F);
         HudChrome.tabular(dl, font, px, Math.round(cx - vw * 0.5F), vy, HudChrome.scaleAlpha(HudChrome.TEXT_VALUE, a), value, true);
      }

      if (this.names) {
         ImFont label = labelFont();
         int px = namePx(s);
         String name = this.fitted(slot, label, px, col + 2.0F * s);
         if (!name.isEmpty()) {
            float nw = HudChrome.width(label, px, name);
            int color = ready ? HudGlyphs.ink(READY_MARK, a) : HudChrome.scaleAlpha(HudChrome.TEXT_LABEL, a);
            HudChrome.text(dl, label, px, Math.round(cx - nw * 0.5F), ty + tile + Math.round(3.0F * s), color, name, guard);
         }
      }
   }

   /** Fills the part of a rounded square around (cx, cy) between two angles, as one concave polygon. */
   private static void wedge(ImDrawList dl, float cx, float cy, float half, float r, float from, float sweep, int abgr) {
      if (sweep < 0.002F || (abgr >>> 24 & 0xFF) == 0) {
         return;
      }

      int steps = Math.max(2, (int)Math.ceil(sweep / TAU * 72.0F));
      dl.pathClear();
      if (sweep < TAU - 0.001F) {
         dl.pathLineTo(cx, cy);
      }

      for (int i = 0; i <= steps; i++) {
         if (i == steps && sweep >= TAU - 0.001F) {
            break;
         }

         float ang = from + sweep * i / steps;
         float dx = (float)Math.cos(ang);
         float dy = (float)Math.sin(ang);
         float t = half / Math.max(Math.abs(dx), Math.abs(dy));
         float px = dx * t;
         float py = dy * t;
         float c = half - r;
         if (r > 0.0F && Math.abs(px) > c && Math.abs(py) > c) {
            float ox = Math.signum(px) * c;
            float oy = Math.signum(py) * c;
            float b = dx * ox + dy * oy;
            float disc = b * b - (ox * ox + oy * oy - r * r);
            t = b + (float)Math.sqrt(Math.max(0.0F, disc));
            px = dx * t;
            py = dy * t;
         }

         dl.pathLineTo(cx + px, cy + py);
      }

      dl.pathFillConcave(abgr);
   }

   /** Bars: icon, a rounded pill that shrinks with the time left, and the seconds right-aligned. */
   private void drawBar(ImDrawList dl, CooldownTray.Slot slot, float rx, float ry, float rowW, float s, float a, int accent, boolean guard) {
      float row = barRow(s);
      rx = Math.round(rx);
      ry = Math.round(ry);
      int icon = (int)GameIcons.pixels(16.0F * s);
      drawItem(dl, slot, rx, ry + Math.round((row - icon) * 0.5F), icon, s, a);
      float p0 = rx + icon + Math.round(6.0F * s);
      float p1 = p0 + pillWidth(s);
      float ph = Math.max(3.0F, (float)Math.round(6.0F * s));
      float py = ry + Math.round((row - ph) * 0.5F);
      boolean ready = slot.complete;
      float glow = slot.ready;
      int solid = accent | 0xFF000000;
      int track = HudChrome.mix(solid, 0xFF000000, 0.62F);
      dl.addRectFilled(p0, py, p1, py + ph, HudChrome.scaleAlpha(track, a * 0.8F), ph * 0.5F);
      float left = ready ? 1.0F : fraction(slot);
      float fw = (p1 - p0) * left;
      if (fw > 0.5F) {
         int fill = ready ? HudChrome.abgr(READY_MARK) : solid;
         dl.addRectFilled(p0, py, p0 + fw, py + ph, HudChrome.scaleAlpha(fill, a), Math.min(ph * 0.5F, fw * 0.5F));
      }

      if (glow > 0.0F) {
         float grow = (1.0F - glow) * 3.0F * s;
         dl.addRectFilled(p0 - grow, py - grow, p1 + grow, py + ph + grow, HudGlyphs.ink(READY_MARK, a * glow * 0.45F), ph * 0.5F + grow);
      }

      float right = rx + rowW;
      ImFont font = valueFont();
      int px = valuePx(s);
      if (ready) {
         float vh = px * 0.8F;
         HudGlyphs.vee(dl, right - vh * 0.5F - 1.0F * s, ry + row * 0.5F, vh, HudGlyphs.ink(READY_MARK, a));
      } else {
         String value = seconds(slot.remaining / this.tickRate, true);
         float vw = HudChrome.tabularWidth(font, px, value);
         float vy = Math.round(ry + (row - HudChrome.ascent(font, px) * 1.25F) * 0.5F);
         HudChrome.tabular(dl, font, px, Math.round(right - vw), vy, HudChrome.scaleAlpha(HudChrome.TEXT_VALUE, a), value, guard);
      }
   }

   /** Chips: a small pill per cooldown with the icon and seconds; an accent tint behind shrinks with the time left. */
   private void drawChip(ImDrawList dl, CooldownTray.Slot slot, float cx, float cy, float s, float a, int accent, int surface, float rounding, boolean shadow) {
      float cw = chipWidth(s);
      float ch = chipHeight(s);
      float r = Math.min(ch * 0.5F, rounding * 1.4F);
      boolean ready = slot.complete;
      float glow = slot.ready;
      int solid = accent | 0xFF000000;
      if (glow > 0.0F) {
         float grow = (1.0F - glow) * 5.0F * s;
         dl.addRect(cx - grow, cy - grow, cx + cw + grow, cy + ch + grow, HudGlyphs.ink(READY_MARK, a * glow * 0.8F), r + grow, 0, Math.max(1.0F, 1.5F * s));
      }

      int fill = ready ? HudChrome.abgr(READY_MARK) & 0xFFFFFF | 0xF2000000 : surface;
      HudChrome.card(dl, fill, cx, cy, cw, ch, r, a, shadow, s);
      if (!ready) {
         float left = fraction(slot);
         if (left > 0.0F) {
            dl.pushClipRect(cx, cy, cx + cw * left, cy + ch, true);
            dl.addRectFilled(cx, cy, cx + cw, cy + ch, HudChrome.scaleAlpha(solid, a * 0.34F), r);
            dl.popClipRect();
         }

         dl.addRect(cx, cy, cx + cw, cy + ch, HudChrome.scaleAlpha(solid, a * 0.55F), r, 0, 1.0F);
      }

      int icon = (int)GameIcons.pixels(16.0F * s);
      float ix = cx + Math.round(5.0F * s);
      drawItem(dl, slot, ix, cy + Math.round((ch - icon) * 0.5F), icon, s, a);
      float tx = ix + icon + Math.round(4.0F * s);
      ImFont font = valueFont();
      int px = valuePx(s);
      if (ready) {
         float vh = px * 0.8F;
         HudGlyphs.vee(dl, tx + vh * 0.5F + 2.0F * s, cy + ch * 0.5F, vh, HudGlyphs.ink(READY_INK, a));
      } else {
         String value = seconds(slot.remaining / this.tickRate, true);
         float vy = Math.round(cy + (ch - HudChrome.ascent(font, px) * 1.25F) * 0.5F);
         HudChrome.tabular(dl, font, px, tx, vy, HudChrome.scaleAlpha(HudChrome.TEXT_VALUE, a), value, HudChrome.needsTextGuard(surface));
      }
   }

   private void drawHalo(ImDrawList dl, CooldownTray.Slot slot, float cx, float cy, float s, float a, int accent) {
      float r = Math.round(26.0F * s) * 0.5F - 2.0F * s * 0.5F;
      float stroke = Math.max(1.5F, 2.0F * s);
      float left = slot.complete ? 0.0F : fraction(slot);
      dl.addCircle(cx, cy, r, HudChrome.scaleAlpha(HudChrome.TRACK, a), 0, stroke);
      if (left > 0.0F) {
         int tone = HudChrome.mix(accent, HudChrome.abgr(-871878), 1.0F - left);
         HudGlyphs.arc(dl, cx, cy, r, TOP, TAU * left, stroke, HudChrome.scaleAlpha(tone, a));
      }

      int icon = (int)GameIcons.pixels(16.0F * s);
      drawItem(dl, slot, cx - icon * 0.5F, cy - icon * 0.5F, icon, s, a * (0.62F + 0.38F * (1.0F - left)));
      if (slot.ready > 0.0F) {
         float grow = (1.0F - slot.ready) * 7.0F * s;
         dl.addCircle(cx, cy, r + grow, HudGlyphs.ink(-871878, a * slot.ready * 0.9F), 0, stroke);
      }
   }

   private void drawSandbar(ImDrawList dl, CooldownTray.Slot slot, float tx, float ty, float tile, float s, float a, int accent) {
      int icon = (int)GameIcons.pixels(18.0F * s);
      float left = slot.complete ? 0.0F : fraction(slot);
      float ix = Math.round(tx + (tile - icon) * 0.5F);
      drawItem(dl, slot, ix, ty, icon, s, a * (0.62F + 0.38F * (1.0F - left)));
      float by = ty + icon + 3.0F * s;
      float bh = barHeight(s);
      float inset = Math.round(3.0F * s);
      float bl = tx + inset;
      float br = tx + tile - inset;
      dl.addRectFilled(bl, by, br, by + bh, HudChrome.scaleAlpha(HudChrome.TRACK, a), bh * 0.5F);
      if (left > 0.0F) {
         int tone = HudChrome.mix(accent, HudChrome.abgr(-871878), 1.0F - left);
         float fill = (br - bl) * left;
         dl.addRectFilled(bl, by, bl + fill, by + bh, HudChrome.scaleAlpha(tone, a), Math.min(bh * 0.5F, fill * 0.5F));
      }

      if (slot.ready > 0.0F) {
         dl.addRectFilled(bl, by, br, by + bh, HudGlyphs.ink(-11654, a * slot.ready), bh * 0.5F);
      }
   }

   private static void drawItem(ImDrawList dl, CooldownTray.Slot slot, float x, float y, int icon, float s, float a) {
      if (slot.item == Items.SHIELD && GameIcons.item(slot.item) == null) {
         // The shield has no flat inventory sprite (it is drawn as a model), so draw a small one.
         shield(dl, Math.round(x), Math.round(y), GameIcons.pixels(icon), a);
      } else if (slot.item != null) {
         GameIcons.draw(dl, slot.item, x, y, (float)icon, a);
      } else {
         HudGlyphs.hourglass(dl, x + icon * 0.5F, y + icon * 0.5F, icon * 0.8F, Math.max(1.0F, 1.3F * s), HudGlyphs.ink(-2513573, a));
      }
   }

   private static void shield(ImDrawList dl, float x, float y, float size, float a) {
      float l = x + size * 0.16F;
      float r = x + size * 0.84F;
      float top = y + size * 0.06F;
      float mid = y + size * 0.55F;
      float tip = y + size * 0.96F;
      float cx = x + size * 0.5F;
      int wood = HudGlyphs.ink(0xFFB0834F, a);
      int rim = HudGlyphs.ink(0xFF6B6F78, a);
      dl.addRectFilled(l, top, r, mid, wood, size * 0.08F, 48);
      dl.addTriangleFilled(l, mid - 0.5F, r, mid - 0.5F, cx, tip, wood);
      dl.addRectFilled(cx - size * 0.05F, top, cx + size * 0.05F, tip - size * 0.12F, HudGlyphs.ink(0xFF8A643A, a));
      float t = Math.max(1.0F, size / 16.0F);
      dl.pathClear();
      dl.pathLineTo(l, top);
      dl.pathLineTo(r, top);
      dl.pathLineTo(r, mid);
      dl.pathLineTo(cx, tip);
      dl.pathLineTo(l, mid);
      dl.pathStroke(rim, 1, t);
   }

   private void drawCaption(ImDrawList dl, CooldownTray.Slot slot, float centerX, float top, float s, float a, boolean guard) {
      ImFont label = labelFont();
      int labelPx = HudChrome.px(14.0F, s);
      if (slot.complete) {
         float h = labelPx * 0.85F;
         HudGlyphs.vee(dl, centerX, top + labelPx * 0.5F, h, HudGlyphs.ink(READY_MARK, a * Math.max(slot.ready, 0.4F)));
      } else {
         String value = seconds(slot.remaining / this.tickRate, true);
         float vw = HudChrome.tabularWidth(label, labelPx, value);
         HudChrome.tabular(dl, label, labelPx, Math.round(centerX - vw * 0.5F), top, HudChrome.scaleAlpha(HudChrome.TEXT_LABEL, a), value, guard);
      }
   }

   /** The slot's name cut to fit a width (cached per size). */
   private String fitted(CooldownTray.Slot slot, ImFont font, int px, float maxW) {
      if (slot.fitted != null && slot.fittedPx == px && slot.fittedW == maxW) {
         return slot.fitted;
      }

      String name = slot.name == null ? "" : slot.name;
      String out = name;
      if (HudChrome.width(font, px, name) > maxW) {
         int end = name.length();
         while (end > 1 && HudChrome.width(font, px, name.substring(0, end).trim() + "..") > maxW) {
            end--;
         }

         out = name.substring(0, end).trim() + "..";
      }

      slot.fitted = out;
      slot.fittedPx = px;
      slot.fittedW = maxW;
      return out;
   }

   private static float fraction(CooldownTray.Slot slot) {
      return slot.total <= 0.0F ? 0.0F : Math.max(0.0F, Math.min(1.0F, slot.remaining / slot.total));
   }

   /** One decimal under 10 s, whole seconds up to 99 s, then minutes; {@code suffix} adds the "s". */
   private static String seconds(float seconds, boolean suffix) {
      String[] tenthsCache = suffix ? TENTHS : TENTHS_BARE;
      String[] secondsCache = suffix ? SECONDS : SECONDS_BARE;
      String[] minutesCache = suffix ? MINUTES : MINUTES_BARE;
      if (seconds < 9.95F) {
         int tenths = Math.max(1, Math.min(99, (int)Math.ceil(seconds * 10.0F)));
         String cached = tenthsCache[tenths];
         if (cached == null) {
            cached = tenths / 10 + "." + tenths % 10 + (suffix ? "s" : "");
            tenthsCache[tenths] = cached;
         }

         return cached;
      } else {
         int whole = (int)Math.ceil(seconds);
         if (whole < 100) {
            String cached = secondsCache[whole];
            if (cached == null) {
               cached = whole + (suffix ? "s" : "");
               secondsCache[whole] = cached;
            }

            return cached;
         } else {
            int minutes = Math.min(99, (int)Math.ceil(seconds / 60.0F));
            String cached = minutesCache[minutes];
            if (cached == null) {
               cached = minutes + "m";
               minutesCache[minutes] = cached;
            }

            return cached;
         }
      }
   }

   private static final class Slot {
      Identifier group;
      Item item;
      String name;
      String fitted;
      int fittedPx;
      float fittedW;
      boolean resolved;
      float lookupAt;
      float remaining;
      float total;
      float sortKey;
      float presence;
      float vis;
      float ready;
      float x;
      float y;
      boolean placed;
      CooldownTray.Style style;
      boolean live;
      boolean done;
      boolean complete;
   }
}
