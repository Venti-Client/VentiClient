package dev.venti.modules.view;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.venti.config.BooleanSetting;
import dev.venti.gui.CustomPage;
import dev.venti.imgui.ImGuiManager;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.module.Modules;
import dev.venti.modules.friends.Friends;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import imgui.flag.ImGuiColorEditFlags;
import imgui.flag.ImGuiInputTextFlags;
import imgui.type.ImString;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
//? if >=26.1 {
import net.minecraft.util.LightCoordsUtil;
//?} else {
/*import net.minecraft.client.renderer.LightTexture;
*///?}
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
//? if >=26.1 {
import net.minecraft.client.renderer.state.level.CameraRenderState;
//?} else {
/*import net.minecraft.client.renderer.state.CameraRenderState;
*///?}
import org.joml.Matrix4f;

@Environment(EnvType.CLIENT)
public final class NametagBadgesModule extends Module implements CustomPage {
   private static final float GAP = 2.0F;
   private static final String PREVIEW_NAME = "Centrio_";
   private static NametagBadgesModule instance;
   private final BooleanSetting onVenti = this.add("show-venti", new BooleanSetting("Show On Venti Nametags", true));
   private final BooleanSetting onOther = this.add("show-other", new BooleanSetting("Show On Other Nametags", true));
   private final ImString newBadge = new ImString(32);
   private final ImString newPlayer = new ImString(36);
   private final ImString nameEdit = new ImString(32);
   private NametagBadges.Badge selected;
   private NametagBadges.Badge editing;
   private int newPlayerBadge;
   private boolean dirty;
   private boolean picking;
   private String status = "";

   public NametagBadgesModule() {
      super("nametag-badges", "Nametag Badges", "Puts your own picture or animated GIF badge next to the nametags of players you choose. Only you see them.", ModuleCategory.VISUALS);
      this.group("Nametag Badges/Where", this.onVenti, this.onOther);
      instance = this;
   }

   public static NametagBadgesModule get() {
      return Modules.get(NametagBadgesModule.class);
   }

   @Override
   protected void onEnable() {
      NametagBadges.ensureLoaded();
   }

   public static NametagBadges.Badge badgeFor(AbstractClientPlayer player) {
      NametagBadgesModule module = instance;
      if (module == null || !module.isEnabled()) {
         return null;
      }

      try {
         return NametagBadges.forPlayer(player.getGameProfile().name());
      } catch (RuntimeException e) {
         return null;
      }
   }

   public static void submitCard(AvatarRenderState state, PoseStack matrices, SubmitNodeCollector queue, int light, float left, float right, float top, float centerY, float alpha) {
      NametagBadgesModule module = instance;
      if (module == null || !module.isEnabled() || !module.onVenti.get()) {
         return;
      }

      NametagBadges.Badge badge = ((BadgeState)state).venti$badge();
      if (badge != null) {
         try {
            draw(badge, matrices, queue, light, left, right, top, centerY, alpha);
         } catch (RuntimeException ignored) {
         }
      }
   }

   public static void submitVanilla(AvatarRenderState state, NametagBadges.Badge badge, PoseStack matrices, SubmitNodeCollector queue, CameraRenderState cameraState) {
      NametagBadgesModule module = instance;
      if (module == null || !module.isEnabled() || !module.onOther.get() || state.nameTagAttachment == null) {
         return;
      }

      try {
         //? if >=26.1 {
         int light = LightCoordsUtil.lightCoordsWithEmission(state.lightCoords, 2);
         //?} else {
         /*int light = LightTexture.lightCoordsWithEmission(state.lightCoords, 2);
         *///?}
         int width = Minecraft.getInstance().font.width(state.nameTag);
         float y = state.showExtraEars ? -10.0F : 0.0F;
         matrices.pushPose();
         if (state.scoreText != null) {
            matrices.translate(0.0F, 9.0F * 1.15F * 0.025F, 0.0F);
         }

         matrices.translate(state.nameTagAttachment.x, state.nameTagAttachment.y + 0.5, state.nameTagAttachment.z);
         //? if >=26.3 {
         /*matrices.rotate(cameraState.orientation);
         *///?} else {
         matrices.mulPose(cameraState.orientation);
         //?}
         matrices.scale(0.025F, -0.025F, 0.025F);
         draw(badge, matrices, queue, light, -width / 2.0F - 1.0F, width / 2.0F + 1.0F, y - 1.0F, y + 4.0F, state.isDiscrete ? 0.5F : 1.0F);
         matrices.popPose();
      } catch (RuntimeException ignored) {
      }
   }

   private static void draw(NametagBadges.Badge badge, PoseStack matrices, SubmitNodeCollector queue, int light, float left, float right, float top, float centerY, float alpha) {
      BadgeArt art = BadgeArt.of(badge);
      BadgeArt.Frame frame = art == null ? null : art.current();
      if (frame == null) {
         return;
      }

      float unit = badge.size / Math.max(frame.imageW(), frame.imageH());
      float imgW = frame.imageW() * unit;
      float imgH = frame.imageH() * unit;
      float cx;
      float cy;
      if (NametagBadges.RIGHT.equals(badge.position)) {
         cx = right + GAP + imgW / 2.0F;
         cy = centerY;
      } else if (NametagBadges.ABOVE.equals(badge.position)) {
         cx = (left + right) / 2.0F;
         cy = top - GAP - imgH / 2.0F;
      } else {
         cx = left - GAP - imgW / 2.0F;
         cy = centerY;
      }

      float halfW = frame.width() * unit / 2.0F;
      float halfH = frame.height() * unit / 2.0F;
      float x1 = cx - halfW;
      float y1 = cy - halfH;
      float x2 = cx + halfW;
      float y2 = cy + halfH;
      int color = Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F) << 24 | 0xFFFFFF;
      queue.submitCustomGeometry(matrices, RenderTypes.text(frame.texture()), (entry, vc) -> quad(vc, entry.pose(), x1, y1, x2, y2, color, light));
   }

   private static void quad(VertexConsumer vc, Matrix4f m, float x1, float y1, float x2, float y2, int color, int light) {
      vc.addVertex(m, x1, y1, 0.0F).setColor(color).setUv(0.0F, 0.0F).setLight(light);
      vc.addVertex(m, x1, y2, 0.0F).setColor(color).setUv(0.0F, 1.0F).setLight(light);
      vc.addVertex(m, x2, y2, 0.0F).setColor(color).setUv(1.0F, 1.0F).setLight(light);
      vc.addVertex(m, x2, y1, 0.0F).setColor(color).setUv(1.0F, 0.0F).setLight(light);
   }

   @Override
   public boolean pageFirst() {
      return true;
   }

   @Override
   public void renderPage(float width, float scale, int accent) {
      float s = scale;
      this.takePicked();
      List<NametagBadges.Badge> badges = NametagBadges.badges();
      if (this.selected != null && !badges.contains(this.selected)) {
         this.selected = null;
      }

      if (this.selected == null && !badges.isEmpty()) {
         this.selected = badges.get(0);
      }

      float x0 = ImGui.getCursorPosX();
      ImGui.textWrapped("Pictures or animated GIFs next to the names of players you choose. Only you see them; nothing is sent to anyone.");
      ImGui.dummy(0.0F, 6.0F * s);
      this.badgeList(badges, x0, width, s, accent);
      if (this.selected != null) {
         ImGui.dummy(0.0F, 6.0F * s);
         this.editor(this.selected, x0, width, s);
      }

      ImGui.dummy(0.0F, 10.0F * s);
      this.players(badges, x0, width, s);
      if (!this.status.isEmpty()) {
         ImGui.setCursorPosX(x0);
         ImGui.textDisabled(this.status);
      }

      ImGui.dummy(0.0F, 8.0F * s);
      if (this.dirty && !ImGui.isAnyItemActive()) {
         NametagBadges.changed();
         NametagBadges.save();
         this.dirty = false;
      }
   }

   private void badgeList(List<NametagBadges.Badge> badges, float x0, float width, float s, int accent) {
      ImGui.setCursorPosX(x0);
      ImGui.textDisabled("BADGES");
      if (badges.isEmpty()) {
         ImGui.setCursorPosX(x0);
         ImGui.textDisabled("No badges yet. Type a name below and press Add badge, or use Choose file.");
      }

      ImDrawList dl = ImGui.getWindowDrawList();
      float row = 26.0F * s;
      for (NametagBadges.Badge badge : badges) {
         ImGui.pushID("badge" + System.identityHashCode(badge));
         ImGui.setCursorPosX(x0);
         float sx = ImGui.getCursorScreenPosX();
         float sy = ImGui.getCursorScreenPosY();
         boolean chosen = badge == this.selected;
         if (ImGui.selectable("##pick", chosen, 0, Math.min(width, 420.0F * s), row)) {
            this.selected = badge;
         }

         if (chosen) {
            dl.addRect(sx, sy, sx + Math.min(width, 420.0F * s), sy + row, accent, 4.0F * s, 0, 1.5F * s);
         }

         this.thumb(dl, badge, sx + 3.0F * s, sy + 2.0F * s, row - 4.0F * s);
         int n = NametagBadges.count(badge);
         dl.addText(sx + row + 6.0F * s, sy + (row - ImGui.getTextLineHeight()) * 0.5F, abgr(0xFFE9EAEE), badge.name);
         String info = (badge.file.isBlank() ? "no picture" : badge.file) + "  ·  " + n + " player" + (n == 1 ? "" : "s");
         float nameW = ImGui.calcTextSize(badge.name).x;
         dl.addText(sx + row + 16.0F * s + nameW, sy + (row - ImGui.getTextLineHeight()) * 0.5F, abgr(0xFF8C88A3), info);
         ImGui.popID();
      }

      ImGui.setCursorPosX(x0);
      ImGui.setNextItemWidth(Math.min(200.0F * s, width * 0.4F));
      boolean add = ImGui.inputTextWithHint("##newbadge", "New badge name", this.newBadge, ImGuiInputTextFlags.EnterReturnsTrue);
      ImGui.sameLine();
      if (ImGui.button("Add badge") || add) {
         String name = this.newBadge.get().strip();
         if (name.isEmpty()) {
            this.status = "Type a badge name first.";
         } else {
            this.selected = NametagBadges.addBadge(name);
            this.newBadge.set("");
            this.status = "";
            this.dirty = true;
         }
      }
   }

   private void thumb(ImDrawList dl, NametagBadges.Badge badge, float x, float y, float box) {
      dl.addRectFilled(x, y, x + box, y + box, abgr(0xFF1B1D23), 3.0F);
      BadgeArt art = BadgeArt.of(badge);
      BadgeArt.Preview preview = art == null ? null : art.preview();
      if (preview == null) {
         return;
      }

      float fit = (box - 2.0F) / Math.max(preview.texture().width(), preview.texture().height());
      float w = preview.texture().width() * fit;
      float h = preview.texture().height() * fit;
      float ix = Math.round(x + (box - w) * 0.5F);
      float iy = Math.round(y + (box - h) * 0.5F);
      dl.addImage(preview.texture().id(), ix, iy, ix + w, iy + h);
   }

   private void editor(NametagBadges.Badge badge, float x0, float width, float s) {
      if (this.editing != badge) {
         this.editing = badge;
         this.nameEdit.set(badge.name);
      }

      ImDrawList dl = ImGui.getWindowDrawList();
      ImGui.setCursorPosX(x0);
      ImGui.textDisabled("EDIT BADGE   PNG, JPG OR GIF FROM CONFIG/VENTI/BADGES");
      ImGui.setCursorPosX(x0);
      float px = ImGui.getCursorScreenPosX();
      float py = ImGui.getCursorScreenPosY();
      float pw = Math.min(260.0F * s, width * 0.45F);
      float ph = 150.0F * s;
      this.preview(dl, badge, px, py, pw, ph, s);
      float cx = x0 + pw + 14.0F * s;
      float field = Math.max(120.0F * s, Math.min(240.0F * s, width - pw - 14.0F * s - 90.0F * s));
      ImGui.setCursorPos(cx, ImGui.getCursorPosY());
      ImGui.setNextItemWidth(field);
      ImGui.inputText("Name", this.nameEdit);
      if (ImGui.isItemDeactivatedAfterEdit()) {
         if (NametagBadges.rename(badge, this.nameEdit.get())) {
            this.dirty = true;
            this.status = "";
         } else if (!this.nameEdit.get().strip().equals(badge.name)) {
            this.status = "Another badge already has that name.";
         }

         this.nameEdit.set(badge.name);
      }

      ImGui.setCursorPosX(cx);
      ImGui.setNextItemWidth(field);
      if (ImGui.beginCombo("Picture", badge.file.isBlank() ? "None" : badge.file)) {
         List<String> files = BadgeFiles.files();
         if (files.isEmpty()) {
            ImGui.textDisabled("No pictures yet: use Choose file or Open folder");
         }

         for (String file : files) {
            if (ImGui.selectable(file, file.equals(badge.file))) {
               badge.file = file;
               this.dirty = true;
            }
         }

         ImGui.endCombo();
      }

      ImGui.setCursorPosX(cx);
      if (ImGui.button(this.picking ? "Choosing...##bd_choose" : "Choose file##bd_choose", 110.0F * s, 0.0F) && !this.picking) {
         this.picking = true;
         BadgeFiles.browse();
      }

      ImGui.sameLine(0.0F, 8.0F * s);
      if (ImGui.button("Open folder##bd_open", 110.0F * s, 0.0F)) {
         openFolder(BadgeFiles.dir());
      }

      ImGui.setCursorPosX(cx);
      ImGui.setNextItemWidth(field);
      float[] size = {badge.size};
      if (ImGui.sliderFloat("Size", size, NametagBadges.MIN_SIZE, NametagBadges.MAX_SIZE, "%.0f px")) {
         badge.size = Math.round(Math.max(NametagBadges.MIN_SIZE, Math.min(NametagBadges.MAX_SIZE, size[0])));
         this.dirty = true;
      }

      ImGui.setCursorPosX(cx);
      ImGui.setNextItemWidth(field);
      if (ImGui.beginCombo("Position", badge.position)) {
         for (String option : NametagBadges.POSITIONS) {
            if (ImGui.selectable(option, option.equals(badge.position))) {
               badge.position = option;
               this.dirty = true;
            }
         }

         ImGui.endCombo();
      }

      ImGui.setCursorPosX(cx);
      ImGui.setNextItemWidth(field);
      if (ImGui.beginCombo("Effect", badge.effect)) {
         for (String option : NametagBadges.EFFECTS) {
            if (ImGui.selectable(option, option.equals(badge.effect))) {
               badge.effect = option;
               this.dirty = true;
            }
         }

         ImGui.endCombo();
      }

      if (!NametagBadges.NONE.equals(badge.effect)) {
         ImGui.sameLine();
         int c = badge.color;
         float[] rgb = {(c >> 16 & 0xFF) / 255.0F, (c >> 8 & 0xFF) / 255.0F, (c & 0xFF) / 255.0F};
         if (ImGui.colorEdit3("##effectcolor", rgb, ImGuiColorEditFlags.NoInputs)) {
            badge.color = 0xFF000000 | Math.round(rgb[0] * 255.0F) << 16 | Math.round(rgb[1] * 255.0F) << 8 | Math.round(rgb[2] * 255.0F);
            this.dirty = true;
         }
      }

      ImGui.setCursorPosX(cx);
      if (ImGui.button("Delete badge")) {
         NametagBadges.removeBadge(badge);
         this.selected = null;
         this.dirty = true;
      }

      BadgeArt art = BadgeArt.of(badge);
      if (art != null) {
         ImGui.sameLine(0.0F, 12.0F * s);
         if (art.failed()) {
            ImGui.textDisabled("Can't read this picture");
         } else if (art.loading()) {
            ImGui.textDisabled("Loading...");
         } else if (art.frameCount() > 1) {
            ImGui.textDisabled("Animated GIF, " + art.frameCount() + " frames");
         }
      }

      float bottom = py + ph + 6.0F * s;
      if (ImGui.getCursorScreenPosY() < bottom) {
         ImGui.setCursorScreenPos(ImGui.getCursorScreenPosX(), bottom);
      }
   }

   private void preview(ImDrawList dl, NametagBadges.Badge badge, float x, float y, float w, float h, float s) {
      dl.addRectFilled(x, y, x + w, y + h, abgr(0xFF2A3A55), 6.0F * s);
      dl.addRectFilledMultiColor(x, y + h * 0.55F, x + w, y + h, abgr(0x00000000), abgr(0x00000000), abgr(0x66000000), abgr(0x66000000));
      ImFont font = ImGuiManager.getInstance().smallFont();
      float k = 3.0F * s;
      float fontSize = 9.0F * k;
      float textW = font.calcTextSizeAX(fontSize, Float.MAX_VALUE, 0.0F, PREVIEW_NAME);
      float cx = x + w / 2.0F;
      float cy = y + h * 0.56F;
      float left = cx - textW / 2.0F - k;
      float right = cx + textW / 2.0F + k;
      float top = cy - 5.5F * k;
      float bottom = cy + 5.5F * k;
      dl.addRectFilled(left, top, right, bottom, abgr(0x40000000));
      dl.addText(font, Math.round(fontSize), cx - textW / 2.0F, cy - fontSize / 2.0F, abgr(0xFFFFFFFF), PREVIEW_NAME);
      BadgeArt art = BadgeArt.of(badge);
      BadgeArt.Preview preview = art == null ? null : art.preview();
      if (preview == null) {
         String hint = art != null && art.failed() ? "Can't read this picture" : art == null ? "Pick a picture" : "Loading...";
         float hw = ImGui.calcTextSize(hint).x;
         dl.addText(cx - hw / 2.0F, y + 10.0F * s, abgr(0xFFA3A3AB), hint);
         return;
      }

      float unit = badge.size / Math.max(preview.imageW(), preview.imageH()) * k;
      float imgW = preview.imageW() * unit;
      float imgH = preview.imageH() * unit;
      float bx;
      float by;
      if (NametagBadges.RIGHT.equals(badge.position)) {
         bx = right + GAP * k + imgW / 2.0F;
         by = cy;
      } else if (NametagBadges.ABOVE.equals(badge.position)) {
         bx = cx;
         by = top - GAP * k - imgH / 2.0F;
      } else {
         bx = left - GAP * k - imgW / 2.0F;
         by = cy;
      }

      float hw = preview.texture().width() * unit / 2.0F;
      float hh = preview.texture().height() * unit / 2.0F;
      dl.pushClipRect(x, y, x + w, y + h, true);
      dl.addImage(preview.texture().id(), Math.round(bx - hw), Math.round(by - hh), Math.round(bx - hw) + hw * 2.0F, Math.round(by - hh) + hh * 2.0F);
      dl.popClipRect();
   }

   private void players(List<NametagBadges.Badge> badges, float x0, float width, float s) {
      ImGui.setCursorPosX(x0);
      ImGui.textDisabled("PLAYERS");
      List<NametagBadges.Holder> holders = NametagBadges.holders();
      if (holders.isEmpty()) {
         ImGui.setCursorPosX(x0);
         ImGui.textDisabled("Nobody has a badge yet. Type a player name below and press Give badge.");
      }

      ImDrawList dl = ImGui.getWindowDrawList();
      NametagBadges.Holder drop = null;
      for (int i = 0; i < holders.size(); i++) {
         NametagBadges.Holder holder = holders.get(i);
         ImGui.pushID("holder" + i);
         ImGui.setCursorPosX(x0);
         float sx = ImGui.getCursorScreenPosX();
         float sy = ImGui.getCursorScreenPosY();
         float box = ImGui.getFrameHeight();
         this.thumb(dl, NametagBadges.badge(holder.badge), sx, sy, box);
         ImGui.setCursorPosX(x0 + box + 6.0F * s);
         ImGui.alignTextToFramePadding();
         ImGui.text(holder.name);
         ImGui.sameLine();
         ImGui.setCursorPosX(x0 + Math.max(box + 140.0F * s, Math.min(width, 520.0F * s) - 260.0F * s));
         ImGui.setNextItemWidth(150.0F * s);
         if (ImGui.beginCombo("##badge", holder.badge)) {
            for (NametagBadges.Badge badge : badges) {
               if (ImGui.selectable(badge.name, badge.name.equalsIgnoreCase(holder.badge))) {
                  holder.badge = badge.name;
                  this.dirty = true;
               }
            }

            ImGui.endCombo();
         }

         ImGui.sameLine();
         if (ImGui.button("Remove")) {
            drop = holder;
         }

         ImGui.popID();
      }

      if (drop != null) {
         holders.remove(drop);
         this.dirty = true;
      }

      ImGui.setCursorPosX(x0);
      ImGui.setNextItemWidth(Math.min(200.0F * s, width * 0.4F));
      boolean submit = ImGui.inputTextWithHint("##newplayer", "Player name", this.newPlayer, ImGuiInputTextFlags.EnterReturnsTrue);
      ImGui.sameLine();
      if (badges.isEmpty()) {
         ImGui.textDisabled("Add a badge first.");
         return;
      }

      this.newPlayerBadge = Math.max(0, Math.min(this.newPlayerBadge, badges.size() - 1));
      ImGui.setNextItemWidth(130.0F * s);
      if (ImGui.beginCombo("##givebadge", badges.get(this.newPlayerBadge).name)) {
         for (int i = 0; i < badges.size(); i++) {
            if (ImGui.selectable(badges.get(i).name, i == this.newPlayerBadge)) {
               this.newPlayerBadge = i;
            }
         }

         ImGui.endCombo();
      }

      ImGui.sameLine();
      if (ImGui.button("Give badge") || submit) {
         String who = this.newPlayer.get().strip();
         if (who.isEmpty()) {
            this.status = "Type a player name first.";
         } else if (!Friends.validName(who)) {
            this.status = "\"" + who + "\" isn't a valid player name.";
         } else {
            this.status = NametagBadges.give(who, badges.get(this.newPlayerBadge));
            this.newPlayer.set("");
         }
      }
   }

   private void takePicked() {
      Path path = BadgeFiles.takePicked();
      if (path != null) {
         String name = BadgeFiles.importFile(path);
         if (name != null) {
            BadgeArt.reload(name);
            if (this.selected == null) {
               int dot = name.lastIndexOf('.');
               this.selected = NametagBadges.addBadge(dot > 0 ? name.substring(0, dot) : name);
            }

            this.selected.file = name;
            this.dirty = true;
         }

         this.picking = false;
      } else if (this.picking && !BadgeFiles.dialogOpen()) {
         this.picking = false;
      }
   }

   private static void openFolder(Path dir) {
      try {
         Files.createDirectories(dir);
         //? if >=26.3 {
         /*com.mojang.blaze3d.Blaze3D.openPath(dir);
         *///?} else {
         net.minecraft.util.Util.getPlatform().openFile(dir.toFile());
         //?}
      } catch (java.io.IOException | RuntimeException ignored) {
      }
   }

   private static int abgr(int argb) {
      return argb & 0xFF00FF00 | (argb & 0xFF) << 16 | argb >> 16 & 0xFF;
   }
}
