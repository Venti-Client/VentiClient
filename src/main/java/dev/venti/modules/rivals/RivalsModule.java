package dev.venti.modules.rivals;

import com.mojang.blaze3d.opengl.GlTexture;
import dev.venti.compat.Mc;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ColorSetting;
import dev.venti.config.NumberSetting;
import dev.venti.gui.CustomPage;
import dev.venti.imgui.ImGuiManager;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.modules.combat.KillTracker;
import dev.venti.modules.spotify.SpotifyHud;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import java.util.Locale;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Rivals: your head-to-head record against every player you fight (your kills on them / their kills on you).
 * Kills come from the shared {@link KillTracker}, the same attribution as Kill Effects; your deaths are credited to
 * the player named in the death message, else the last player who hit you in the last 10 s.
 * A HUD card shows the record against your current opponent; the page lists everyone. Totals are kept per server
 * and combined; nothing is sent anywhere, the record lives in config/venti/rivals.json.
 */
@Environment(EnvType.CLIENT)
public final class RivalsModule extends Module implements KillTracker.Listener, CustomPage {
   private static final long FIGHT_MS = 10000L;
   private static final float PAD = 10.0F;
   private static final float FACE = 44.0F;
   private static final float NAME_PX = 15.0F;
   private static final float SCORE_PX = 26.0F;
   private static final float SMALL_PX = 12.0F;
   private static RivalsModule instance;
   final RivalStore store = new RivalStore();
   private final RivalsPage page = new RivalsPage(this);
   private final BooleanSetting card = this.add("card", new BooleanSetting("HUD Card", true));
   private final BooleanSetting thisServer = this.add("this-server", new BooleanSetting("This Server Only", false));
   private final NumberSetting lookRange = this.add("look-range", new NumberSetting("Look Range", 32.0F, 4.0F, 96.0F).step(1.0F));
   private final NumberSetting hideAfter = this.add("hide-after", new NumberSetting("Hide After (s)", 20.0F, 3.0F, 120.0F).step(1.0F));
   final ColorSetting yourColor = this.add("your-color", new ColorSetting("Your Kills Color", 0xFF5BE37D));
   final ColorSetting theirColor = this.add("their-color", new ColorSetting("Their Kills Color", 0xFFFF5C5C));
   private final BooleanSetting nametag = this.add("nametag", new BooleanSetting("Show On Nametags", true));
   private final BooleanSetting announce = this.add("announce", new BooleanSetting("Announce Record", false));
   private final NumberSetting forgetDays = this.add("forget-days", new NumberSetting("Forget After Days (0 = Off)", 0.0F, 0.0F, 365.0F).step(1.0F));
   private final NumberSetting posX = this.add("x", new NumberSetting("Position X %", 84.0F, 0.0F, 100.0F).step(0.5F));
   private final NumberSetting posY = this.add("y", new NumberSetting("Position Y %", 32.0F, 0.0F, 100.0F).step(0.5F));
   private final NumberSetting scale = this.add("scale", new NumberSetting("Scale", 1.0F, 0.5F, 2.5F).step(0.05F));
   private UUID shownUuid;
   private String shownName;
   private long shownUntil;
   private long lastPrune;
   private boolean dragging;
   private float dragDX;
   private float dragDY;

   public RivalsModule() {
      super(
         "rivals",
         "Rivals",
         "Your head-to-head record against each player you fight, on a HUD card and a searchable stats page. Show On Nametags needs Nametags on.",
         ModuleCategory.HUD
      );
      instance = this;
      for (NumberSetting hudOnly : new NumberSetting[]{this.lookRange, this.hideAfter, this.posX, this.posY, this.scale}) {
         hudOnly.visibleWhen(this.card::get);
      }

      KillTracker.register(this);
   }

   public static RivalsModule get() {
      return Modules.get(RivalsModule.class);
   }

   // ---- recording ----

   @Override
   public boolean listening() {
      return this.isEnabled();
   }

   static String server() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.getSingleplayerServer() != null) {
         return "singleplayer";
      }

      ServerData data = mc.getCurrentServer();
      return data != null && data.ip != null && !data.ip.isBlank() ? data.ip.trim().toLowerCase(Locale.ROOT) : "unknown";
   }

   @Override
   public void onKill(LivingEntity victim) {
      Minecraft mc = Minecraft.getInstance();
      if (victim instanceof Player player && player != mc.player) {
         RivalStore.Rival rival = this.store.record(player.getUUID(), player.getGameProfile().name(), server(), true);
         this.show(rival.uuid, rival.name);
         this.announce(rival);
      }
   }

   @Override
   public void onDeath(UUID killer, String killerName) {
      if (killer != null || killerName != null) {
         RivalStore.Rival rival = this.store.record(killer, killerName, server(), false);
         this.show(rival.uuid, rival.name);
         this.announce(rival);
      }
   }

   private void announce(RivalStore.Rival rival) {
      if (this.announce.get()) {
         int[] kd = this.score(rival);
         MutableComponent line = Component.literal("You ").withStyle(ChatFormatting.WHITE)
            .append(Component.literal(Integer.toString(kd[0])).withStyle(s -> s.withColor(TextColor.fromRgb(this.yourColor.argb() & 0xFFFFFF))))
            .append(Component.literal(" – ").withStyle(ChatFormatting.GRAY))
            .append(Component.literal(Integer.toString(kd[1])).withStyle(s -> s.withColor(TextColor.fromRgb(this.theirColor.argb() & 0xFFFFFF))))
            .append(Component.literal(" " + rival.name).withStyle(ChatFormatting.WHITE));
         this.chat(line);
      }
   }

   /** {your kills, their kills}: combined, or on this server with This Server Only. */
   int[] score(RivalStore.Rival rival) {
      if (rival == null) {
         return new int[2];
      }

      return this.thisServer.get() ? rival.on(server()) : new int[]{rival.kills, rival.deaths};
   }

   // ---- current opponent ----

   private void show(UUID uuid, String name) {
      this.shownUuid = uuid;
      this.shownName = name;
      this.shownUntil = System.currentTimeMillis() + Math.round(this.hideAfter.get() * 1000.0F);
   }

   @Override
   protected void onDisable() {
      this.store.saveNow();
      this.shownUuid = null;
      this.shownName = null;
   }

   @Override
   protected void onTick() {
      this.store.tick();
      long now = System.currentTimeMillis();
      if (now - this.lastPrune > 600_000L) {
         this.lastPrune = now;
         this.store.forgetOlderThan(Math.round(this.forgetDays.get()));
      }

      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null) {
         return;
      }

      // 1. Whoever you are fighting: the most recent hit either way in the last 10 s.
      KillTracker.Fighter hit = KillTracker.lastHit();
      KillTracker.Fighter hitBy = KillTracker.lastHitBy();
      KillTracker.Fighter fight = hit == null ? hitBy : hitBy == null ? hit : hit.time() >= hitBy.time() ? hit : hitBy;
      if (fight != null && now - fight.time() <= FIGHT_MS) {
         this.show(fight.uuid(), fight.name());
         return;
      }

      // 2. Else the player you are looking at, in range and in sight.
      Player looked = this.lookedAt(mc);
      if (looked != null) {
         this.show(looked.getUUID(), looked.getGameProfile().name());
      }
      // 3. Else the last opponent stays until Hide After runs out.
   }

   private Player lookedAt(Minecraft mc) {
      Vec3 eye = mc.player.getEyePosition();
      Vec3 look = mc.player.getLookAngle();
      double range = this.lookRange.get();
      Player best = null;
      double bestDot = Math.cos(Math.toRadians(5.0));
      for (Player player : mc.level.players()) {
         if (player == mc.player || player.isSpectator() || player.isInvisible()) {
            continue;
         }

         Vec3 to = player.getBoundingBox().getCenter().subtract(eye);
         double distance = to.length();
         if (distance > range || distance < 0.01) {
            continue;
         }

         double dot = to.scale(1.0 / distance).dot(look);
         if (dot > bestDot && mc.player.hasLineOfSight(player)) {
            bestDot = dot;
            best = player;
         }
      }

      return best;
   }

   // ---- nametag line ----

   /** The "3–1" line for a player's nametag, or null (module or option off, or never fought). */
   public static Component nametagLine(UUID uuid, String name) {
      RivalsModule module = instance;
      if (module == null || !module.isEnabled() || !module.nametag.get()) {
         return null;
      }

      RivalStore.Rival rival = module.store.get(uuid, name);
      if (rival == null || rival.fights() == 0) {
         return null;
      }

      int[] kd = module.score(rival);
      return Component.literal(Integer.toString(kd[0])).withStyle(s -> s.withColor(TextColor.fromRgb(module.yourColor.argb() & 0xFFFFFF)))
         .append(Component.literal("–").withStyle(ChatFormatting.GRAY))
         .append(Component.literal(Integer.toString(kd[1])).withStyle(s -> s.withColor(TextColor.fromRgb(module.theirColor.argb() & 0xFFFFFF))));
   }

   // ---- HUD card ----

   public boolean hasWork(boolean editing) {
      Minecraft mc = Minecraft.getInstance();
      if (!this.isEnabled() || !this.card.get()) {
         return false;
      }

      return editing || mc.level != null && !Mc.hudHidden() && this.shownName != null && System.currentTimeMillis() < this.shownUntil;
   }

   public void render(boolean editing) {
      if (!this.hasWork(editing)) {
         this.dragging = false;
         return;
      }

      UUID uuid = this.shownUuid;
      String name = this.shownName;
      RivalStore.Rival rival = name != null || uuid != null ? this.store.get(uuid, name) : null;
      if (name == null) {
         // Editing with nobody shown yet: preview with your most recent rival, or a sample.
         RivalStore.Rival latest = null;
         for (RivalStore.Rival r : this.store.all()) {
            if (latest == null || r.last > latest.last) {
               latest = r;
            }
         }

         rival = latest;
         uuid = latest != null ? latest.uuid : null;
         name = latest != null ? latest.name : "Opponent";
      }

      int[] kd = this.score(rival);
      ImGuiManager gui = ImGuiManager.getInstance();
      float s = gui.uiScale() * this.scale.get();
      ImFont text = gui.hudTextFont();
      ImFont small = gui.smallFont();
      int namePx = Math.round(NAME_PX * s);
      int scorePx = Math.round(SCORE_PX * s);
      int smallPx = Math.round(SMALL_PX * s);
      String you = Integer.toString(kd[0]);
      // ImGui's fonts have no en dash; a spaced hyphen reads the same at this size.
      String dash = " - ";
      String them = Integer.toString(kd[1]);
      String detail = String.format(Locale.ROOT, "K/D %.1f", kd[1] == 0 ? (double)kd[0] : (double)kd[0] / kd[1])
         + (rival != null && rival.last > 0 ? "  ·  last fight " + ago(rival.last) : "  ·  no fights yet");
      float nameW = width(text, namePx, name);
      float youW = width(text, scorePx, you);
      float dashW = width(text, scorePx, dash);
      float scoreW = youW + dashW + width(text, scorePx, them);
      float detailW = width(small, smallPx, detail);
      int face = PlayerFace.glId(uuid);
      float faceSize = face != 0 ? FACE * s : 0.0F;
      float gap = face != 0 ? 10.0F * s : 0.0F;
      float pad = PAD * s;
      float contentH = namePx + scorePx + smallPx + 4.0F * s;
      float w = pad * 2.0F + faceSize + gap + Math.max(nameW, Math.max(scoreW, detailW));
      float h = pad * 2.0F + Math.max(faceSize, contentH);
      float screenW = ImGui.getIO().getDisplaySizeX();
      float screenH = ImGui.getIO().getDisplaySizeY();
      float x = this.posX.get() / 100.0F * screenW - w * 0.5F;
      float y = this.posY.get() / 100.0F * screenH;
      x = Math.max(0.0F, Math.min(screenW - w, x));
      y = Math.max(0.0F, Math.min(screenH - h, y));
      if (editing) {
         this.drag(x, y, w, h, screenW, screenH);
      }

      ImDrawList dl = ImGui.getBackgroundDrawList();
      // The FPS Counter / Spotify card look: same background, opacity, corner radius, shadow and hairline.
      SpotifyHud spotify = SpotifyHud.get();
      int bg = spotify != null ? spotify.backgroundColor() : 0xFF161E1D;
      float opacity = spotify != null ? spotify.backgroundOpacity() : 0.85F;
      float r = Math.min(h * 0.5F, (spotify != null ? spotify.cornerRadius() : 8.0F) * s);
      if (spotify == null || spotify.shadow()) {
         float k = Math.max(1.0F, s);
         dl.addRectFilled(x - k, y - 0.5F * k, x + w + k, y + h + 1.5F * k, 0x2E000000, r + k);
         dl.addRectFilled(x - 2.0F * k, y + 0.5F * k, x + w + 2.0F * k, y + h + 3.5F * k, 0x17000000, r + 2.0F * k);
      }

      dl.addRectFilled(x, y, x + w, y + h, abgr(withAlpha(bg, opacity)), r);
      dl.addRect(x, y, x + w, y + h, editing && this.dragging ? 0xC0FFFFFF : 0x18FFFFFF, r, 0, 1.0F);
      float cx = x + pad;
      if (face != 0) {
         float fy = y + (h - faceSize) * 0.5F;
         PlayerFace.draw(dl, face, cx, fy, faceSize, 4.0F * s);
         cx += faceSize + gap;
      }

      float cy = y + (h - contentH) * 0.5F;
      addText(dl, text, namePx, cx, cy, 0xFFE6E6E6, name);
      cy += namePx + 1.0F * s;
      addText(dl, text, scorePx, cx, cy, this.yourColor.argb(), you);
      addText(dl, text, scorePx, cx + youW, cy, 0xFF9A9A9A, dash);
      addText(dl, text, scorePx, cx + youW + dashW, cy, this.theirColor.argb(), them);
      cy += scorePx + 3.0F * s;
      addText(dl, small, smallPx, cx, cy, 0xFFB4AFB6, detail);
   }

   static String ago(long time) {
      long seconds = Math.max(0L, (System.currentTimeMillis() - time) / 1000L);
      if (seconds < 60L) {
         return seconds + "s ago";
      } else if (seconds < 3600L) {
         return seconds / 60L + "m ago";
      } else if (seconds < 86400L) {
         return seconds / 3600L + "h ago";
      }

      return seconds / 86400L + "d ago";
   }

   private static float width(ImFont font, int px, String text) {
      return font != null ? font.calcTextSizeA(px, Float.MAX_VALUE, 0.0F, text).x : text.length() * px * 0.55F;
   }

   private static void addText(ImDrawList dl, ImFont font, int px, float x, float y, int argb, String text) {
      if (font != null) {
         dl.addText(font, px, x, y, abgr(argb), text);
      } else {
         dl.addText(x, y, abgr(argb), text);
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

   static int withAlpha(int argb, float alpha) {
      return argb & 0xFFFFFF | Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F) << 24;
   }

   static int abgr(int argb) {
      return argb & 0xFF00FF00 | argb >> 16 & 0xFF | (argb & 0xFF) << 16;
   }

   // ---- page ----

   /** The stats come first; the settings rows follow below them. */
   @Override
   public boolean pageFirst() {
      return true;
   }

   @Override
   public void renderPage(float width, float scale, int accent) {
      this.page.render(width, scale, accent);
   }

   /** Player faces from the tab list skins, for the ImGui card and page (OpenGL only, like the rest of ImGui). */
   static final class PlayerFace {
      private PlayerFace() {
      }

      /** The GL texture of the player's skin, or 0 when unknown (offline, not in the tab list, not OpenGL). */
      static int glId(UUID uuid) {
         Minecraft mc = Minecraft.getInstance();
         if (uuid == null || mc.getConnection() == null || !Mc.openGl()) {
            return 0;
         }

         try {
            PlayerInfo info = mc.getConnection().getPlayerInfo(uuid);
            if (info == null) {
               return 0;
            }

            AbstractTexture texture = mc.getTextureManager().getTexture(info.getSkin().body().texturePath());
            return texture != null && texture.getTexture() instanceof GlTexture gl ? gl.glId() : 0;
         } catch (RuntimeException e) {
            return 0;
         }
      }

      /** The face, then the hat layer over it (64x64 skin: face at 8,8 and hat at 40,8). */
      static void draw(ImDrawList dl, int texture, float x, float y, float size, float rounding) {
         float u = 1.0F / 64.0F;
         dl.addImageRounded(texture, x, y, x + size, y + size, 8 * u, 8 * u, 16 * u, 16 * u, 0xFFFFFFFF, rounding);
         dl.addImage(texture, x, y, x + size, y + size, 40 * u, 8 * u, 48 * u, 16 * u, 0xFFFFFFFF);
      }
   }
}
