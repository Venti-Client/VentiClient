package dev.venti.modules.hud;

import dev.venti.compat.Mc;
import dev.venti.config.ActionSetting;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.imgui.ImGuiManager;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.modules.combat.KillTracker;
import dev.venti.util.VentiChat;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import java.util.Locale;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

@Environment(EnvType.CLIENT)
public final class SessionStatsModule extends Module implements KillTracker.Listener {
   private static final long TRACK_MS = 1500L;
   private final ModeSetting style = this.add("style", new ModeSetting("Style", "Card", "Card", "Compact"));
   private final BooleanSetting playersOnly = this.add("players-only", new BooleanSetting("Count Players Only", true));
   private final BooleanSetting showStreak = this.add("show-streak", new BooleanSetting("Show Kill Streak", true));
   private final BooleanSetting showPlaytime = this.add("show-playtime", new BooleanSetting("Show Playtime", true));
   private final BooleanSetting showBlocks = this.add("show-blocks", new BooleanSetting("Show Blocks", false));
   private final BooleanSetting showDamage = this.add("show-damage", new BooleanSetting("Show Damage Dealt", false));
   private final ModeSetting resetWhen = this.add("reset-when", new ModeSetting("New Session On", "Server Change", "Server Change", "Every Join", "Manual Only"));
   private final ActionSetting resetNow = this.add("reset-now", new ActionSetting("Reset Session", this::resetFromButton));
   private final NumberSetting posX = this.add("x", new NumberSetting("Position X %", 8.0F, 0.0F, 100.0F).step(0.5F));
   private final NumberSetting posY = this.add("y", new NumberSetting("Position Y %", 38.0F, 0.0F, 100.0F).step(0.5F));
   private final NumberSetting scale = this.add("scale", new NumberSetting("Scale", 1.0F, 0.5F, 2.5F).step(0.05F));
   private int kills;
   private int deaths;
   private int streak;
   private int bestStreak;
   private int broken;
   private int placed;
   private float damage;
   private long playMs;
   private long lastTick;
   private String serverKey;
   private String serverLabel = "";
   private int trackedId = -1;
   private float trackedHealth;
   private long trackedUntil;
   private boolean dragging;
   private float dragDX;
   private float dragDY;

   public SessionStatsModule() {
      super("session-stats", "Session Stats", "This session's kills, deaths, K/D, kill streak and playtime on a HUD card. Drag it while this page is open. -stats shows them in chat, -stats reset starts over.", ModuleCategory.HUD);
      this.group("Card/Look", this.style, this.showStreak, this.showPlaytime, this.showBlocks, this.showDamage);
      this.group("Card/Session", this.playersOnly, this.resetWhen, this.resetNow);
      this.group("Card/Position", this.posX, this.posY, this.scale);
      KillTracker.register(this);
      ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(this::joined));
      ClientPlayerBlockBreakEvents.AFTER.register((level, player, pos, state) -> {
         if (this.isEnabled() && player == Minecraft.getInstance().player) {
            this.broken++;
         }
      });
      AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
         if (this.isEnabled() && level.isClientSide() && player == Minecraft.getInstance().player && entity instanceof LivingEntity living) {
            this.track(living);
         }

         return InteractionResult.PASS;
      });
      ClientTickEvents.END_CLIENT_TICK.register(client -> {
         try {
            this.clientTick(client);
         } catch (RuntimeException e) {
            LOGGER.error("[Venti] Session Stats tick failed", e);
         }
      });
   }

   public static SessionStatsModule get() {
      return Modules.get(SessionStatsModule.class);
   }

   public static void placed(Player player, InteractionResult result) {
      SessionStatsModule m = get();
      if (m != null && m.isEnabled() && player != null && player == Minecraft.getInstance().player && result != null && result.consumesAction()) {
         m.placed++;
      }
   }

   @Override
   public boolean listening() {
      return this.isEnabled();
   }

   @Override
   public void onKill(LivingEntity victim) {
      if (this.playersOnly.get() && !(victim instanceof Player)) {
         return;
      }

      this.kills++;
      this.streak++;
      this.bestStreak = Math.max(this.bestStreak, this.streak);
   }

   @Override
   public void onDeath(UUID killer, String killerName) {
      this.deaths++;
      this.streak = 0;
   }

   private void joined() {
      String key = server();
      boolean fresh = switch (this.resetWhen.get()) {
         case "Every Join" -> true;
         case "Manual Only" -> this.serverKey == null;
         default -> !key.equals(this.serverKey);
      };
      if (fresh) {
         this.reset();
      }

      this.serverKey = key;
      this.serverLabel = label(key);
   }

   private void clientTick(Minecraft client) {
      long now = System.currentTimeMillis();
      if (this.isEnabled() && client.level != null && client.player != null && this.lastTick != 0L) {
         this.playMs += Math.min(1000L, Math.max(0L, now - this.lastTick));
      }

      this.lastTick = now;
      if (this.trackedId >= 0) {
         if (now > this.trackedUntil || client.level == null) {
            this.trackedId = -1;
         } else if (client.level.getEntity(this.trackedId) instanceof LivingEntity living) {
            float health = living.getHealth();
            if (health < this.trackedHealth) {
               this.damage += Math.min(this.trackedHealth - health, living.getMaxHealth());
            }

            this.trackedHealth = health;
         } else {
            this.trackedId = -1;
         }
      }
   }

   private void track(LivingEntity living) {
      if (this.trackedId != living.getId()) {
         this.trackedId = living.getId();
         this.trackedHealth = living.getHealth();
      }

      this.trackedUntil = System.currentTimeMillis() + TRACK_MS;
   }


   public void reset() {
      this.kills = 0;
      this.deaths = 0;
      this.streak = 0;
      this.bestStreak = 0;
      this.broken = 0;
      this.placed = 0;
      this.damage = 0.0F;
      this.playMs = 0L;
      this.trackedId = -1;
   }

   private void resetFromButton() {
      this.reset();
      VentiChat.success("Session stats reset.");
   }

   public static void command(String prefix, String arg) {
      SessionStatsModule m = get();
      if (m == null) {
         return;
      }

      String a = arg == null ? "" : arg.strip();
      if (a.equalsIgnoreCase("reset")) {
         m.resetFromButton();
         return;
      }

      int white = 0xFFFFFF;
      MutableComponent msg = Component.literal("Session stats").withStyle(VentiChat.color(white));
      if (!m.serverLabel.isEmpty()) {
         msg.append(Component.literal("  " + m.serverLabel).withStyle(VentiChat.color(VentiChat.MUTED)));
      }

      msg.append(row("Kills", Integer.toString(m.kills), VentiChat.GREEN))
         .append(row("Deaths", Integer.toString(m.deaths), VentiChat.RED))
         .append(row("K/D", m.kd(), VentiChat.accentLight()))
         .append(row("Kill streak", m.streak + "  (best " + m.bestStreak + ")", white))
         .append(row("Playtime", duration(m.playMs), white))
         .append(row("Blocks", m.broken + " broken, " + m.placed + " placed", white))
         .append(row("Damage dealt", hearts(m.damage), white));
      if (!m.isEnabled()) {
         msg.append(Component.literal("\n   Turn on Session Stats to keep counting.").withStyle(VentiChat.color(VentiChat.MUTED)));
      }

      msg.append(Component.literal("\n   ")).append(dev.venti.modules.commands.ChatCommands.suggest(prefix + "stats reset", "[Reset]"));
      VentiChat.send(msg);
   }

   private static MutableComponent row(String name, String value, int color) {
      return Component.literal("\n   " + name + ": ").withStyle(VentiChat.color(VentiChat.MUTED))
         .append(Component.literal(value).withStyle(VentiChat.color(color)));
   }

   private String kd() {
      return String.format(Locale.ROOT, "%.2f", this.deaths == 0 ? (double)this.kills : (double)this.kills / this.deaths);
   }

   private static String hearts(float damage) {
      return String.format(Locale.ROOT, "%.1f", damage / 2.0F) + " hearts";
   }

   static String duration(long ms) {
      long minutes = ms / 60000L;
      long hours = minutes / 60L;
      if (hours > 0L) {
         return hours + "h " + minutes % 60L + "m";
      }

      return minutes + "m " + ms / 1000L % 60L + "s";
   }

   private static String server() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.getSingleplayerServer() != null) {
         return "singleplayer";
      }

      ServerData data = mc.getCurrentServer();
      return data != null && data.ip != null && !data.ip.isBlank() ? data.ip.trim().toLowerCase(Locale.ROOT) : "unknown";
   }

   private static String label(String key) {
      return key.equals("singleplayer") ? "Singleplayer" : key.equals("unknown") ? "" : key;
   }

   public boolean hasWork(boolean editing) {
      Minecraft mc = Minecraft.getInstance();
      return this.isEnabled() && (editing || mc.level != null && !Mc.hudHidden());
   }

   public void render(boolean editing) {
      if (!this.hasWork(editing)) {
         this.dragging = false;
         return;
      }

      ImGuiManager gui = ImGuiManager.getInstance();
      float s = gui.uiScale() * this.scale.get();
      HudModule hud = HudModule.get();
      int accent = HudChrome.abgr(hud != null ? hud.accentArgb() : HudModule.themeAccent());
      int accent2 = HudChrome.abgr(hud != null ? hud.accent2Argb() : HudModule.themeAccent2());
      float phase = hud != null && hud.wave() ? (float)(ImGui.getTime() * 0.22) : 0.0F;
      int fill = hud != null ? hud.fill() : HudChrome.abgr(0xE0140F22);
      boolean shadow = hud == null || hud.shadow();
      if (this.style.is("Compact")) {
         this.renderCompact(gui, s, accent, accent2, phase, fill, shadow, editing);
      } else {
         this.renderCard(gui, s, accent, accent2, phase, fill, shadow, editing);
      }
   }

   private void renderCard(ImGuiManager gui, float s, int accent, int accent2, float phase, int fill, boolean shadow, boolean editing) {
      ImFont value = gui.hudValueFont();
      ImFont text = gui.hudTextFont();
      int headPx = HudChrome.px(12.0F, s);
      int bigPx = HudChrome.px(25.0F, s);
      int labPx = HudChrome.px(11.0F, s);
      int rowPx = HudChrome.px(14.0F, s);
      float pad = 12.0F * s;
      String[] bigValues = {Integer.toString(this.kills), Integer.toString(this.deaths), this.kd()};
      String[] bigLabels = {"KILLS", "DEATHS", "K/D"};
      float colW = 0.0F;
      for (int i = 0; i < 3; i++) {
         colW = Math.max(colW, Math.max(HudChrome.tabularWidth(value, bigPx, bigValues[i]), HudChrome.width(text, labPx, bigLabels[i])));
      }

      colW += 14.0F * s;
      String[][] rows = this.detailRows();
      float rowsW = 0.0F;
      for (String[] row : rows) {
         rowsW = Math.max(rowsW, HudChrome.width(text, rowPx, row[0]) + 34.0F * s + HudChrome.tabularWidth(value, rowPx, row[1]));
      }

      String title = "SESSION";
      String time = this.showPlaytime.get() ? duration(this.playMs) : "";
      float headW = 8.0F * s + HudChrome.width(text, headPx, title) + 12.0F * s + HudChrome.width(text, headPx, time);
      float innerW = Math.max(Math.max(colW * 3.0F, rowsW), headW);
      innerW = Math.max(innerW, 190.0F * s);
      float w = Math.round(innerW + pad * 2.0F);
      float headH = headPx + 10.0F * s;
      float bigH = bigPx + labPx + 6.0F * s;
      float rowH = rowPx + 7.0F * s;
      float h = Math.round(pad * 0.8F + headH + 8.0F * s + bigH + (rows.length > 0 ? 10.0F * s + rows.length * rowH : 0.0F) + pad);
      float screenW = ImGui.getIO().getDisplaySizeX();
      float screenH = ImGui.getIO().getDisplaySizeY();
      float x = Math.round(Math.max(0.0F, Math.min(screenW - w, this.posX.get() / 100.0F * screenW - w * 0.5F)));
      float y = Math.round(Math.max(0.0F, Math.min(screenH - h, this.posY.get() / 100.0F * screenH)));
      if (editing) {
         this.drag(x, y, w, h, screenW, screenH);
      }

      ImDrawList dl = ImGui.getBackgroundDrawList();
      float r = 12.0F * s;
      int tone = HudChrome.wave(accent, accent2, phase);
      if (shadow) {
         HudChrome.shadow(dl, x, y, w, h, r, 1.0F, s);
      }

      dl.addRectFilled(x, y, x + w, y + h, fill, r);
      dl.addRectFilledMultiColor(x + r * 0.5F, y + 1.0F, x + w - r * 0.5F, y + h * 0.45F, 0x10FFFFFF, 0x10FFFFFF, 0x00FFFFFF, 0x00FFFFFF);
      dl.addRectFilledMultiColor(x, y, x + w, y + h, HudChrome.scaleAlpha(accent, 0.10F), HudChrome.scaleAlpha(accent2, 0.06F), HudChrome.scaleAlpha(accent2, 0.0F), HudChrome.scaleAlpha(accent, 0.0F));
      dl.addRect(x, y, x + w, y + h, editing && this.dragging ? 0xC0FFFFFF : HudChrome.scaleAlpha(tone, 0.34F), r, 0, 1.0F);
      boolean guard = HudChrome.needsTextGuard(fill);
      float cx = x + pad;
      float cy = y + pad * 0.8F;
      float dot = 3.0F * s;
      float pulse = 0.5F + 0.5F * (float)Math.sin(ImGui.getTime() * 2.4);
      float headMid = cy + headPx * 0.5F + 1.0F * s;
      dl.addCircleFilled(cx + dot, headMid, dot * (1.9F + 0.5F * pulse), HudChrome.scaleAlpha(tone, 0.14F + 0.08F * pulse), 20);
      dl.addCircleFilled(cx + dot, headMid, dot, tone, 20);
      HudChrome.text(dl, text, headPx, cx + dot * 2.0F + 7.0F * s, cy, HudChrome.lift(tone, 0.55F), title, guard);
      if (!time.isEmpty()) {
         float tw = HudChrome.tabularWidth(text, headPx, time);
         HudChrome.tabular(dl, text, headPx, x + w - pad - tw, cy, HudChrome.TEXT_LABEL, time, guard);
      }

      float lineY = cy + headH;
      dl.addRectFilledMultiColor(cx, lineY, x + w - pad, lineY + Math.max(1.0F, 1.5F * s), accent, accent2, accent2, accent);
      float by = lineY + 8.0F * s;
      float slot = innerW / 3.0F;
      int[] colors = {HudChrome.abgr(0xFF6EE7A0), HudChrome.abgr(0xFFFF6B7A), HudChrome.lift(tone, 0.25F)};
      for (int i = 0; i < 3; i++) {
         float sx = cx + slot * i;
         float vw = HudChrome.tabularWidth(value, bigPx, bigValues[i]);
         float lw = HudChrome.width(text, labPx, bigLabels[i]);
         HudChrome.tabular(dl, value, bigPx, sx + (slot - vw) * 0.5F, by, i == 2 ? colors[2] : HudChrome.TEXT_VALUE, bigValues[i], guard);
         HudChrome.text(dl, text, labPx, sx + (slot - lw) * 0.5F, by + bigPx + 3.0F * s, HudChrome.scaleAlpha(colors[i], 0.85F), bigLabels[i], guard);
         if (i > 0) {
            HudChrome.divider(dl, sx, by + bigH * 0.5F, bigH * 0.75F, 1.0F);
         }
      }

      float ry = by + bigH + 10.0F * s;
      for (String[] row : rows) {
         dl.addRectFilled(cx, ry, x + w - pad, ry + rowH - 2.0F * s, 0x0CFFFFFF, 6.0F * s);
         float ty = ry + (rowH - 2.0F * s - rowPx) * 0.5F;
         HudChrome.text(dl, text, rowPx, cx + 8.0F * s, ty, HudChrome.TEXT_LABEL, row[0], guard);
         float vw = HudChrome.tabularWidth(value, rowPx, row[1]);
         HudChrome.tabular(dl, value, rowPx, x + w - pad - 8.0F * s - vw, ty, HudChrome.TEXT_VALUE, row[1], guard);
         ry += rowH;
      }
   }

   private String[][] detailRows() {
      int n = (this.showStreak.get() ? 1 : 0) + (this.showBlocks.get() ? 1 : 0) + (this.showDamage.get() ? 1 : 0);
      String[][] rows = new String[n][];
      int i = 0;
      if (this.showStreak.get()) {
         rows[i++] = new String[]{"Streak", this.streak + "  /  best " + this.bestStreak};
      }

      if (this.showBlocks.get()) {
         rows[i++] = new String[]{"Blocks", this.broken + " broken  " + this.placed + " placed"};
      }

      if (this.showDamage.get()) {
         rows[i] = new String[]{"Damage", hearts(this.damage)};
      }

      return rows;
   }

   private void renderCompact(ImGuiManager gui, float s, int accent, int accent2, float phase, int fill, boolean shadow, boolean editing) {
      ImFont value = gui.hudValueFont();
      ImFont text = gui.hudTextFont();
      int valPx = HudChrome.px(15.0F, s);
      int labPx = HudChrome.px(10.5F, s);
      String[] values = this.showStreak.get()
         ? new String[]{Integer.toString(this.kills), Integer.toString(this.deaths), this.kd(), Integer.toString(this.streak)}
         : new String[]{Integer.toString(this.kills), Integer.toString(this.deaths), this.kd()};
      String[] labels = {"K", "D", "K/D", "STREAK"};
      float gap = 12.0F * s;
      float pad = 13.0F * s;
      float w = pad * 2.0F;
      for (int i = 0; i < values.length; i++) {
         w += HudChrome.tabularWidth(value, valPx, values[i]) + 4.0F * s + HudChrome.width(text, labPx, labels[i]) + (i > 0 ? gap : 0.0F);
      }

      String time = this.showPlaytime.get() ? duration(this.playMs) : "";
      if (!time.isEmpty()) {
         w += gap + HudChrome.tabularWidth(text, labPx + 1, time);
      }

      w = Math.round(w);
      float h = Math.round(30.0F * s);
      float screenW = ImGui.getIO().getDisplaySizeX();
      float screenH = ImGui.getIO().getDisplaySizeY();
      float x = Math.round(Math.max(0.0F, Math.min(screenW - w, this.posX.get() / 100.0F * screenW - w * 0.5F)));
      float y = Math.round(Math.max(0.0F, Math.min(screenH - h, this.posY.get() / 100.0F * screenH)));
      if (editing) {
         this.drag(x, y, w, h, screenW, screenH);
      }

      ImDrawList dl = ImGui.getBackgroundDrawList();
      float r = h * 0.5F;
      int tone = HudChrome.wave(accent, accent2, phase);
      if (shadow) {
         HudChrome.shadow(dl, x, y, w, h, r, 1.0F, s);
      }

      dl.addRectFilled(x, y, x + w, y + h, fill, r);
      dl.addRect(x, y, x + w, y + h, editing && this.dragging ? 0xC0FFFFFF : HudChrome.scaleAlpha(tone, 0.32F), r, 0, 1.0F);
      boolean guard = HudChrome.needsTextGuard(fill);
      float tx = x + pad;
      float vy = y + (h - valPx) * 0.5F;
      float off = HudChrome.baselineOffset(value, valPx, text, labPx);
      int[] colors = {HudChrome.abgr(0xFF6EE7A0), HudChrome.abgr(0xFFFF6B7A), HudChrome.lift(tone, 0.25F), HudChrome.lift(tone, 0.45F)};
      for (int i = 0; i < values.length; i++) {
         if (i > 0) {
            HudChrome.divider(dl, tx + gap * 0.5F - gap, y + h * 0.5F, h * 0.45F, 1.0F);
         }

         HudChrome.tabular(dl, value, valPx, tx, vy, HudChrome.TEXT_VALUE, values[i], guard);
         tx += HudChrome.tabularWidth(value, valPx, values[i]) + 4.0F * s;
         HudChrome.text(dl, text, labPx, tx, vy + off, HudChrome.scaleAlpha(colors[i], 0.9F), labels[i], guard);
         tx += HudChrome.width(text, labPx, labels[i]) + gap;
      }

      if (!time.isEmpty()) {
         HudChrome.divider(dl, tx - gap * 0.5F, y + h * 0.5F, h * 0.45F, 1.0F);
         HudChrome.tabular(dl, text, labPx + 1, tx, y + (h - labPx - 1) * 0.5F, HudChrome.TEXT_LABEL, time, guard);
      }
   }

   private void drag(float x, float y, float w, float h, float screenW, float screenH) {
      float mx = ImGui.getMousePosX();
      float my = ImGui.getMousePosY();
      boolean over = mx >= x && mx <= x + w && my >= y && my <= y + h;
      boolean overUi = ImGui.isWindowHovered(1 | 2 | 4 | 8 | 32);
      if (this.dragging) {
         if (ImGui.isMouseDown(0)) {
            this.posX.set((mx - this.dragDX + w * 0.5F) / screenW * 100.0F);
            this.posY.set(Math.max(0.0F, my - this.dragDY) / screenH * 100.0F);
         } else {
            this.dragging = false;
            this.settings().save();
         }
      } else if (over && !overUi && ImGui.isMouseClicked(0)) {
         this.dragging = true;
         this.dragDX = mx - x;
         this.dragDY = my - y;
      }
   }
}
