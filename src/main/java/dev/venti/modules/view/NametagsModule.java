package dev.venti.modules.view;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.venti.compat.Mc;
import dev.venti.config.BooleanSetting;
import dev.venti.config.NumberSetting;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.modules.friends.Friends;
import dev.venti.modules.friends.FriendsModule;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font.DisplayMode;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
//? if >=26.1 {
import net.minecraft.util.LightCoordsUtil;
//?} else {
/*import net.minecraft.client.renderer.LightTexture;
*///?}
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
//? if >=26.1 {
import net.minecraft.client.renderer.state.level.CameraRenderState;
//?} else {
/*import net.minecraft.client.renderer.state.CameraRenderState;
*///?}
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix4f;

public final class NametagsModule extends Module {
   private static final int PANEL_RGB = 0x16181D;
   private static final int BORDER = 0x18FFFFFF;
   private static final int TEXT_NAME = 0xFFE9EAEE;
   private static final int TEXT_LABEL = 0xFFA3A3AB;
   private static final int STATUS_GOOD = 0xFF31D158;
   private static final int STATUS_WARN = 0xFFFFD60A;
   private static final int STATUS_BAD = 0xFFFF453A;
   private static final int PADDING = 4;
   private static final int ROW_GAP = 3;
   private static final int ICON_SIZE = 10;
   private static final int TEXT_GAP = 4;
   private static final int ARMOR_GAP = 2;
   private static NametagsModule instance;
   private final BooleanSetting ping = this.add("ping", new BooleanSetting("Ping", true));
   private final BooleanSetting heldItem = this.add("held-item", new BooleanSetting("Held Item", true));
   private final BooleanSetting hideHolograms = this.add("hide-holograms", new BooleanSetting("Hide Server Name Holograms", true));
   private final BooleanSetting distance = this.add("distance", new BooleanSetting("Distance", true));
   private final NumberSetting scale = this.add("scale", new NumberSetting("Scale", 1.0F, 0.5F, 2.0F).step(0.1F));
   private final NumberSetting backgroundAlpha = this.add("background-alpha", new NumberSetting("Background Alpha", 0.45F, 0.0F, 1.0F).step(0.05F));

   public NametagsModule() {
      super("nametags", "Nametags", "Restyles vanilla player nametags with held item, ping and distance. Never shows through walls.", ModuleCategory.VISUALS);
      instance = this;
   }

   public static boolean active() {
      NametagsModule module = instance;
      return module != null && (module.isEnabled() || HideArmorModule.armorInNametag());
   }

   public static final class Tag {
      boolean visible;
      Component name;
      String pingText;
      int pingColor;
      String distanceText;
      ItemStackRenderState item;
      List<ItemStackRenderState> armor;
      Component rival;
      boolean friend;

      public boolean visible() {
         return this.visible;
      }
   }

   public static Tag capture(AbstractClientPlayer player, AvatarRenderState state, float tickProgress) {
      NametagsModule module = instance;
      Minecraft mc = Minecraft.getInstance();
      if (module == null || !active() || state.nameTag == null || mc.level == null) {
         return null;
      }

      Tag tag = new Tag();
      Camera camera = Mc.camera();
      Vec3 eye = camera.position();
      tag.visible = canSee(mc.level, eye, player, tickProgress);
      if (!tag.visible) {
         return tag;
      }

      if (HideArmorModule.armorInNametag()) {
         List<ItemStackRenderState> armor = new ArrayList<>(4);
         for (EquipmentSlot slot : HideArmorModule.SLOTS) {
            ItemStack plain = HideArmorModule.plainArmor(player, slot);
            if (!plain.isEmpty()) {
               ItemStackRenderState icon = new ItemStackRenderState();
               mc.getItemModelResolver().updateForLiving(icon, plain, ItemDisplayContext.GUI, player);
               if (!icon.isEmpty()) {
                  armor.add(icon);
               }
            }
         }

         if (!armor.isEmpty()) {
            tag.armor = armor;
         }
      }

      if (!module.isEnabled()) {
         return tag;
      }

      tag.friend = FriendsModule.nametagStar() && Friends.isFriend(player);
      tag.rival = dev.venti.modules.rivals.RivalsModule.nametagLine(player.getUUID(), player.getGameProfile().name());

      if (module.ping.get() && mc.getConnection() != null) {
         PlayerInfo info = mc.getConnection().getPlayerInfo(player.getUUID());
         if (info != null) {
            int latency = info.getLatency();
            tag.pingText = latency + "ms";
            tag.pingColor = latency < 60 ? STATUS_GOOD : (latency < 130 ? STATUS_WARN : STATUS_BAD);
         }
      }

      if (module.distance.get()) {
         tag.distanceText = Math.round((float)Math.sqrt(state.distanceToCameraSq)) + "m";
      }

      if (module.heldItem.get() && handVisible(player, eye, tickProgress)) {
         ItemStack main = player.getMainHandItem();
         if (!main.isEmpty()) {
            ItemStackRenderState item = new ItemStackRenderState();
            mc.getItemModelResolver().updateForLiving(item, main, ItemDisplayContext.GUI, player);
            if (!item.isEmpty()) {
               tag.item = item;
            }
         }
      }

      return tag;
   }

   private static boolean canSee(Level world, Vec3 from, AbstractClientPlayer player, float tickProgress) {
      Vec3 base = player.getPosition(tickProgress);
      double height = player.getBbHeight();
      Vec3[] targets = {
         base.add(0.0, height + 0.1, 0.0),
         base.add(0.0, player.getEyeHeight(), 0.0),
         base.add(0.0, height * 0.5, 0.0)
      };
      Minecraft mc = Minecraft.getInstance();
      for (Vec3 to : targets) {
         ClipContext context = new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.getCameraEntity() != null ? mc.getCameraEntity() : player);
         if (world.clip(context).getType() == HitResult.Type.MISS) {
            return true;
         }
      }

      return false;
   }

   private static boolean handVisible(AbstractClientPlayer player, Vec3 eye, float tickProgress) {
      double px = Mth.lerp(tickProgress, player.xo, player.getX());
      double py = Mth.lerp(tickProgress, player.yo, player.getY()) + player.getBbHeight() * 0.6;
      double pz = Mth.lerp(tickProgress, player.zo, player.getZ());
      double dx = eye.x - px;
      double dy = eye.y - py;
      double dz = eye.z - pz;
      double flat = Math.sqrt(dx * dx + dz * dz);
      if (flat < 1.0E-4 || Math.abs(dy) > flat * 1.7) {
         return true;
      }

      float yaw = Mth.rotLerp(tickProgress, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
      double fx = -Math.sin(yaw);
      double fz = Math.cos(yaw);
      double rx = -fz;
      double rz = fx;
      boolean leftHanded = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
      double side = (dx * rx + dz * rz) / flat * (leftHanded ? -1.0 : 1.0);
      double front = (dx * fx + dz * fz) / flat;
      return front > -0.2 || side > 0.55;
   }

   public static boolean hidesHologram(net.minecraft.world.entity.Display.TextDisplay display) {
      NametagsModule module = instance;
      if (module == null || !module.isEnabled() || !module.hideHolograms.get()) {
         return false;
      }

      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) {
         return false;
      }

      String text = display.getText().getString().toLowerCase(java.util.Locale.ROOT);
      if (text.isBlank()) {
         return false;
      }

      net.minecraft.world.entity.Entity vehicle = display.getVehicle();
      for (int depth = 0; vehicle != null && depth < 4; depth++) {
         if (vehicle instanceof net.minecraft.world.entity.player.Player rider) {
            return text.contains(rider.getGameProfile().name().toLowerCase(java.util.Locale.ROOT));
         }

         vehicle = vehicle.getVehicle();
      }

      for (net.minecraft.world.entity.player.Player player : mc.level.players()) {
         double dx = display.getX() - player.getX();
         double dz = display.getZ() - player.getZ();
         double dy = display.getY() - player.getY();
         if (dx * dx + dz * dz < 0.36 && dy > player.getBbHeight() - 0.6 && dy < player.getBbHeight() + 1.4
            && text.contains(player.getGameProfile().name().toLowerCase(java.util.Locale.ROOT))) {
            return true;
         }
      }

      return false;
   }

   public static void takeName(Tag tag, AbstractClientPlayer player, AvatarRenderState state) {
      if (state.nameTag == null) {
         return;
      }

      Component name = state.nameTag;
      try {
         name = dev.venti.modules.friends.RankDisplay.nametag(player, name);
      } catch (RuntimeException ignored) {
      }

      tag.name = name;
      state.nameTag = null;
   }

   public static void render(AvatarRenderState state, Tag tag, PoseStack matrices, SubmitNodeCollector queue, CameraRenderState cameraState) {
      NametagsModule module = instance;
      if (module == null || state.nameTagAttachment == null) {
         return;
      }

      Minecraft mc = Minecraft.getInstance();
      Font font = mc.font;
      Component base = tag.name != null ? tag.name : state.nameTag;
      if (base == null) {
         return;
      }

      Component name = base;
      if (tag.friend) {
         name = Component.empty()
            .append(Component.literal("★ ").withStyle(Style.EMPTY.withColor(TextColor.fromRgb(FriendsModule.friendColor() & 0xFFFFFF))))
            .append(base);
      }

      int nameW = font.width(name);
      int pingW = tag.pingText != null ? font.width(tag.pingText) : 0;
      int distW = tag.distanceText != null ? font.width(tag.distanceText) : 0;
      boolean hasItem = tag.item != null;
      boolean secondRow = hasItem || tag.distanceText != null;
      int armorCount = tag.armor != null ? tag.armor.size() : 0;
      int rivalW = tag.rival != null ? font.width(tag.rival) : 0;
      int rivalShift = tag.rival != null ? 9 + ROW_GAP : 0;
      int row1W = nameW + (tag.pingText != null ? 5 + pingW : 0);
      int row2W = (hasItem ? ICON_SIZE : 0) + (hasItem && distW > 0 ? TEXT_GAP : 0) + distW;
      int armorIcon = Math.round(ICON_SIZE * HideArmorModule.iconScale());
      int armorW = armorCount > 0 ? armorCount * armorIcon + (armorCount - 1) * ARMOR_GAP : 0;
      int panelW = Math.max(Math.max(Math.max(row1W, row2W), armorW), rivalW) + PADDING * 2;
      int panelH = PADDING * 2 + 9 + rivalShift + (secondRow ? ROW_GAP + ICON_SIZE : 0) + (armorCount > 0 ? ROW_GAP + armorIcon : 0);
      float fade = state.isDiscrete ? 0.5F : 1.0F;
      float surface = Math.max(0.0F, Math.min(1.0F, module.backgroundAlpha.get())) * fade;
      float chrome = Math.min(1.0F, surface * 2.0F);
      boolean shadow = surface < 0.55F;
      //? if >=26.1 {
      int light = LightCoordsUtil.lightCoordsWithEmission(state.lightCoords, 2);
      //?} else {
      /*int light = LightTexture.lightCoordsWithEmission(state.lightCoords, 2);
      *///?}
      float s = 0.025F * Math.max(0.5F, Math.min(2.0F, module.scale.get()));

      matrices.pushPose();
      matrices.translate(state.nameTagAttachment.x, state.nameTagAttachment.y + 0.5, state.nameTagAttachment.z);
      //? if >=26.3 {
      /*matrices.rotate(cameraState.orientation);
      *///?} else {
      matrices.mulPose(cameraState.orientation);
      //?}
      matrices.scale(s, -s, s);
      int x = -panelW / 2;
      int y = 9 + PADDING - panelH;

      matrices.pushPose();
      matrices.translate(0.0F, 0.0F, -0.5F);
      int panel = Math.round(surface * 255.0F) << 24 | PANEL_RGB;
      int border = scaleAlpha(BORDER, chrome);
      //? if >=26.3 {
      /*      Quads quads = (qx1, qy1, qx2, qy2, color) -> queue.submitTextBackground(matrices, qx1, qy1, qx2, qy2, color, DisplayMode.NORMAL, light);
      roundedRect(quads, x, y, x + panelW, y + panelH, panel);
      roundedBorder(quads, x, y, x + panelW, y + panelH, border);
      *///?} else {
      queue.submitCustomGeometry(matrices, RenderTypes.textBackground(), (entry, vc) -> {
         Matrix4f m = entry.pose();
         roundedRect(vc, m, x, y, x + panelW, y + panelH, panel, light);
         roundedBorder(vc, m, x, y, x + panelW, y + panelH, border, light);
      });
      //?}
      matrices.popPose();

      int left = x + PADDING;
      int textY = y + PADDING;
      queue.submitText(matrices, left, textY, name.getVisualOrderText(), shadow, DisplayMode.NORMAL, light, scaleAlpha(TEXT_NAME, fade), 0, 0);
      if (tag.pingText != null) {
         queue.submitText(matrices, left + nameW + 5, textY, Component.literal(tag.pingText).getVisualOrderText(), shadow, DisplayMode.NORMAL, light, scaleAlpha(tag.pingColor, fade), 0, 0);
      }

      if (tag.rival != null) {
         queue.submitText(matrices, left, textY + 9 + ROW_GAP, tag.rival.getVisualOrderText(), shadow, DisplayMode.NORMAL, light, scaleAlpha(TEXT_NAME, fade), 0, 0);
      }

      if (secondRow) {
         int rowY = textY + 9 + ROW_GAP + rivalShift;
         int cursor = left;
         if (hasItem) {
            submitIcon(tag.item, matrices, queue, light, cursor, rowY, ICON_SIZE);
            cursor += ICON_SIZE + TEXT_GAP;
         }

         if (tag.distanceText != null) {
            queue.submitText(matrices, cursor, rowY + 2, Component.literal(tag.distanceText).getVisualOrderText(), shadow, DisplayMode.NORMAL, light, scaleAlpha(TEXT_LABEL, fade), 0, 0);
         }
      }

      if (armorCount > 0) {
         int rowY = textY + 9 + ROW_GAP + rivalShift + (secondRow ? ICON_SIZE + ROW_GAP : 0);
         int cursor = -armorW / 2;
         for (ItemStackRenderState icon : tag.armor) {
            submitIcon(icon, matrices, queue, light, cursor, rowY, armorIcon);
            cursor += armorIcon + ARMOR_GAP;
         }
      }

      NametagBadgesModule.submitCard(state, matrices, queue, light, x, x + panelW, y, textY + 4.0F, fade);
      matrices.popPose();
   }

   private static void submitIcon(ItemStackRenderState icon, PoseStack matrices, SubmitNodeCollector queue, int light, int x, int y, int size) {
      matrices.pushPose();
      matrices.translate(x + size / 2.0F, y + size / 2.0F, 0.5F);

      matrices.scale(size, -size, 0.5F);
      icon.submit(matrices, queue, light, OverlayTexture.NO_OVERLAY, 0);
      matrices.popPose();
   }

   private static int scaleAlpha(int argb, float factor) {
      int alpha = Math.round((argb >>> 24 & 0xFF) * Math.max(0.0F, Math.min(1.0F, factor)));
      return alpha << 24 | argb & 0xFFFFFF;
   }

   private static void quad(VertexConsumer vc, Matrix4f m, float x1, float y1, float x2, float y2, int color, int light) {
      if (x2 <= x1 || y2 <= y1) {
         return;
      }

      vc.addVertex(m, x1, y1, 0.0F).setColor(color).setLight(light);
      vc.addVertex(m, x1, y2, 0.0F).setColor(color).setLight(light);
      vc.addVertex(m, x2, y2, 0.0F).setColor(color).setLight(light);
      vc.addVertex(m, x2, y1, 0.0F).setColor(color).setLight(light);
   }

   private static void roundedRect(VertexConsumer vc, Matrix4f m, int x1, int y1, int x2, int y2, int color, int light) {
      if (color >>> 24 != 0) {
         quad(vc, m, x1 + 4, y1, x2 - 4, y1 + 1, color, light);
         quad(vc, m, x1 + 2, y1 + 1, x2 - 2, y1 + 2, color, light);
         quad(vc, m, x1 + 1, y1 + 2, x2 - 1, y1 + 4, color, light);
         quad(vc, m, x1, y1 + 4, x2, y2 - 4, color, light);
         quad(vc, m, x1 + 1, y2 - 4, x2 - 1, y2 - 2, color, light);
         quad(vc, m, x1 + 2, y2 - 2, x2 - 2, y2 - 1, color, light);
         quad(vc, m, x1 + 4, y2 - 1, x2 - 4, y2, color, light);
      }
   }

   //? if >=26.3 {
   /*@FunctionalInterface
   private interface Quads {
      void quad(int x1, int y1, int x2, int y2, int color);
   }

   private static void roundedRect(Quads q, int x1, int y1, int x2, int y2, int color) {
      if (color >>> 24 != 0) {
         q.quad(x1 + 4, y1, x2 - 4, y1 + 1, color);
         q.quad(x1 + 2, y1 + 1, x2 - 2, y1 + 2, color);
         q.quad(x1 + 1, y1 + 2, x2 - 1, y1 + 4, color);
         q.quad(x1, y1 + 4, x2, y2 - 4, color);
         q.quad(x1 + 1, y2 - 4, x2 - 1, y2 - 2, color);
         q.quad(x1 + 2, y2 - 2, x2 - 2, y2 - 1, color);
         q.quad(x1 + 4, y2 - 1, x2 - 4, y2, color);
      }
   }

   private static void roundedBorder(Quads q, int x1, int y1, int x2, int y2, int color) {
      if (color >>> 24 != 0) {
         q.quad(x1 + 4, y1, x2 - 4, y1 + 1, color);
         q.quad(x1 + 4, y2 - 1, x2 - 4, y2, color);
         q.quad(x1, y1 + 4, x1 + 1, y2 - 4, color);
         q.quad(x2 - 1, y1 + 4, x2, y2 - 4, color);
         q.quad(x1 + 2, y1 + 1, x1 + 4, y1 + 2, color);
         q.quad(x1 + 1, y1 + 2, x1 + 2, y1 + 4, color);
         q.quad(x2 - 4, y1 + 1, x2 - 2, y1 + 2, color);
         q.quad(x2 - 2, y1 + 2, x2 - 1, y1 + 4, color);
         q.quad(x1 + 1, y2 - 4, x1 + 2, y2 - 2, color);
         q.quad(x1 + 2, y2 - 2, x1 + 4, y2 - 1, color);
         q.quad(x2 - 2, y2 - 4, x2 - 1, y2 - 2, color);
         q.quad(x2 - 4, y2 - 2, x2 - 2, y2 - 1, color);
      }
   }

   *///?}
   private static void roundedBorder(VertexConsumer vc, Matrix4f m, int x1, int y1, int x2, int y2, int color, int light) {
      if (color >>> 24 != 0) {
         quad(vc, m, x1 + 4, y1, x2 - 4, y1 + 1, color, light);
         quad(vc, m, x1 + 4, y2 - 1, x2 - 4, y2, color, light);
         quad(vc, m, x1, y1 + 4, x1 + 1, y2 - 4, color, light);
         quad(vc, m, x2 - 1, y1 + 4, x2, y2 - 4, color, light);
         quad(vc, m, x1 + 2, y1 + 1, x1 + 4, y1 + 2, color, light);
         quad(vc, m, x1 + 1, y1 + 2, x1 + 2, y1 + 4, color, light);
         quad(vc, m, x2 - 4, y1 + 1, x2 - 2, y1 + 2, color, light);
         quad(vc, m, x2 - 2, y1 + 2, x2 - 1, y1 + 4, color, light);
         quad(vc, m, x1 + 1, y2 - 4, x1 + 2, y2 - 2, color, light);
         quad(vc, m, x1 + 2, y2 - 2, x1 + 4, y2 - 1, color, light);
         quad(vc, m, x2 - 2, y2 - 4, x2 - 1, y2 - 2, color, light);
         quad(vc, m, x2 - 4, y2 - 2, x2 - 2, y2 - 1, color, light);
      }
   }
}
