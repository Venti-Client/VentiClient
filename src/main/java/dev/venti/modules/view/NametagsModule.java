package dev.venti.modules.view;

import dev.venti.config.BooleanSetting;
import dev.venti.config.NumberSetting;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
//? if >=1.21.11 {
import net.minecraft.client.render.RenderLayers;
//?} else {
/*import net.minecraft.client.render.RenderLayer;
*///?}
import net.minecraft.client.render.VertexConsumer;
//? if >=1.21.9 {
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
//?} else {
/*import net.minecraft.client.render.VertexConsumerProvider;
*///?}
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.render.item.ItemRenderState;
//? if >=1.21.9 {
import net.minecraft.client.render.state.CameraRenderState;
//?} else {
/*
*///?}
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.font.TextRenderer.TextLayerType;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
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
   private static NametagsModule instance;
   private final BooleanSetting ping = this.add("ping", new BooleanSetting("Ping", true));
   private final BooleanSetting heldItem = this.add("held-item", new BooleanSetting("Held Item", true));
   private final BooleanSetting distance = this.add("distance", new BooleanSetting("Distance", true));
   private final NumberSetting scale = this.add("scale", new NumberSetting("Scale", 1.0F, 0.5F, 2.0F).step(0.1F));
   private final NumberSetting backgroundAlpha = this.add("background-alpha", new NumberSetting("Background Alpha", 0.45F, 0.0F, 1.0F).step(0.05F));

   public NametagsModule() {
      super("nametags", "Nametags", "Restyles vanilla player nametags with held item, ping and distance. Never shows through walls.", ModuleCategory.VISUALS);
      instance = this;
   }

   public static boolean active() {
      NametagsModule module = instance;
      return module != null && module.isEnabled();
   }

   public static final class Tag {
      boolean visible;
      String pingText;
      int pingColor;
      String distanceText;
      ItemRenderState item;

      public boolean visible() {
         return this.visible;
      }
   }

   public static Tag capture(AbstractClientPlayerEntity player, PlayerEntityRenderState state, float tickProgress) {
      NametagsModule module = instance;
      MinecraftClient mc = MinecraftClient.getInstance();
      if (module == null || !module.isEnabled() || state.displayName == null || mc.world == null) {
         return null;
      }

      Tag tag = new Tag();
      Camera camera = mc.gameRenderer.getCamera();
      Vec3d eye = camera.getCameraPos();
      tag.visible = canSee(mc.world, eye, player, tickProgress);
      if (!tag.visible) {
         return tag;
      }

      if (module.ping.get() && mc.getNetworkHandler() != null) {
         PlayerListEntry info = mc.getNetworkHandler().getPlayerListEntry(player.getUuid());
         if (info != null) {
            int latency = info.getLatency();
            tag.pingText = latency + "ms";
            tag.pingColor = latency < 60 ? STATUS_GOOD : (latency < 130 ? STATUS_WARN : STATUS_BAD);
         }
      }

      if (module.distance.get()) {
         tag.distanceText = Math.round((float)Math.sqrt(state.squaredDistanceToCamera)) + "m";
      }

      if (module.heldItem.get()) {
         ItemStack main = player.getMainHandStack();
         if (!main.isEmpty()) {
            ItemRenderState item = new ItemRenderState();
            mc.getItemModelManager().updateForLivingEntity(item, main, ItemDisplayContext.GUI, player);
            if (!item.isEmpty()) {
               tag.item = item;
            }
         }
      }

      return tag;
   }

   private static boolean canSee(World world, Vec3d from, AbstractClientPlayerEntity player, float tickProgress) {
      Vec3d base = player.getLerpedPos(tickProgress);
      double height = player.getHeight();
      Vec3d[] targets = {
         base.add(0.0, height + 0.1, 0.0),
         base.add(0.0, player.getStandingEyeHeight(), 0.0),
         base.add(0.0, height * 0.5, 0.0)
      };
      MinecraftClient mc = MinecraftClient.getInstance();
      for (Vec3d to : targets) {
         RaycastContext context = new RaycastContext(from, to, RaycastContext.ShapeType.VISUAL, RaycastContext.FluidHandling.NONE, mc.getCameraEntity() != null ? mc.getCameraEntity() : player);
         if (world.raycast(context).getType() == HitResult.Type.MISS) {
            return true;
         }
      }

      return false;
   }

   //? if >=1.21.9 {
   public static void render(PlayerEntityRenderState state, Tag tag, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState cameraState) {
   //?} else {
   /*public static void render(PlayerEntityRenderState state, Tag tag, MatrixStack matrices, VertexConsumerProvider queue, int stateLight) {
   *///?}
      NametagsModule module = instance;
      if (module == null || state.nameLabelPos == null) {
         return;
      }

      MinecraftClient mc = MinecraftClient.getInstance();
      TextRenderer font = mc.textRenderer;
      Text name = state.displayName;
      int nameW = font.getWidth(name);
      int pingW = tag.pingText != null ? font.getWidth(tag.pingText) : 0;
      int distW = tag.distanceText != null ? font.getWidth(tag.distanceText) : 0;
      boolean hasItem = tag.item != null;
      boolean secondRow = hasItem || tag.distanceText != null;
      int row1W = nameW + (tag.pingText != null ? 5 + pingW : 0);
      int row2W = (hasItem ? ICON_SIZE : 0) + (hasItem && distW > 0 ? TEXT_GAP : 0) + distW;
      int panelW = Math.max(row1W, row2W) + PADDING * 2;
      int panelH = PADDING * 2 + 9 + (secondRow ? ROW_GAP + ICON_SIZE : 0);
      float fade = state.sneaking ? 0.5F : 1.0F;
      float surface = Math.max(0.0F, Math.min(1.0F, module.backgroundAlpha.get())) * fade;
      float chrome = Math.min(1.0F, surface * 2.0F);
      boolean shadow = surface < 0.55F;
      //? if >=1.21.9 {
      int light = LightmapTextureManager.applyEmission(state.light, 2);
      //?} else {
      /*int light = LightmapTextureManager.applyEmission(stateLight, 2);
      *///?}
      float s = 0.025F * Math.max(0.5F, Math.min(2.0F, module.scale.get()));

      matrices.push();
      matrices.translate(state.nameLabelPos.x, state.nameLabelPos.y + 0.5, state.nameLabelPos.z);
      //? if >=1.21.9 {
      matrices.multiply(cameraState.orientation);
      //?} else {
      /*matrices.multiply(mc.getEntityRenderDispatcher().getRotation());
      *///?}
      matrices.scale(s, -s, s);
      int x = -panelW / 2;
      int y = 9 + PADDING - panelH;

      matrices.push();
      matrices.translate(0.0F, 0.0F, -0.5F);
      int panel = Math.round(surface * 255.0F) << 24 | PANEL_RGB;
      int border = scaleAlpha(BORDER, chrome);
      //? if >=1.21.11 {
      queue.submitCustom(matrices, RenderLayers.textBackground(), (entry, vc) -> {
      //?} elif >=1.21.9 {
      /*queue.submitCustom(matrices, RenderLayer.getTextBackground(), (entry, vc) -> {
      *///?} else {
      /*{
         MatrixStack.Entry entry = matrices.peek();
         VertexConsumer vc = queue.getBuffer(RenderLayer.getTextBackground());
      *///?}
         Matrix4f m = entry.getPositionMatrix();
         roundedRect(vc, m, x, y, x + panelW, y + panelH, panel, light);
         roundedBorder(vc, m, x, y, x + panelW, y + panelH, border, light);
      //? if >=1.21.9 {
      });
      //?} else {
      /*}
      *///?}
      matrices.pop();

      int left = x + PADDING;
      int textY = y + PADDING;
      //? if >=1.21.9 {
      queue.submitText(matrices, left, textY, name.asOrderedText(), shadow, TextLayerType.NORMAL, light, scaleAlpha(TEXT_NAME, fade), 0, 0);
      //?} else {
      /*font.draw(name.asOrderedText(), left, textY, scaleAlpha(TEXT_NAME, fade), shadow, matrices.peek().getPositionMatrix(), queue, TextLayerType.NORMAL, 0, light);
      *///?}
      if (tag.pingText != null) {
         //? if >=1.21.9 {
         queue.submitText(matrices, left + nameW + 5, textY, Text.literal(tag.pingText).asOrderedText(), shadow, TextLayerType.NORMAL, light, scaleAlpha(tag.pingColor, fade), 0, 0);
         //?} else {
         /*font.draw(Text.literal(tag.pingText).asOrderedText(), left + nameW + 5, textY, scaleAlpha(tag.pingColor, fade), shadow, matrices.peek().getPositionMatrix(), queue, TextLayerType.NORMAL, 0, light);
         *///?}
      }

      if (secondRow) {
         int rowY = textY + 9 + ROW_GAP;
         int cursor = left;
         if (hasItem) {
            matrices.push();
            matrices.translate(cursor + ICON_SIZE / 2.0F, rowY + ICON_SIZE / 2.0F, 0.5F);
            matrices.scale(ICON_SIZE, -ICON_SIZE, 0.5F);
            //? if >=1.21.9 {
            tag.item.render(matrices, queue, light, OverlayTexture.DEFAULT_UV, 0);
            //?} else {
            /*tag.item.render(matrices, queue, light, OverlayTexture.DEFAULT_UV);
            *///?}
            matrices.pop();
            cursor += ICON_SIZE + TEXT_GAP;
         }

         if (tag.distanceText != null) {
            //? if >=1.21.9 {
            queue.submitText(matrices, cursor, rowY + 2, Text.literal(tag.distanceText).asOrderedText(), shadow, TextLayerType.NORMAL, light, scaleAlpha(TEXT_LABEL, fade), 0, 0);
            //?} else {
            /*font.draw(Text.literal(tag.distanceText).asOrderedText(), cursor, rowY + 2, scaleAlpha(TEXT_LABEL, fade), shadow, matrices.peek().getPositionMatrix(), queue, TextLayerType.NORMAL, 0, light);
            *///?}
         }
      }

      matrices.pop();
   }

   private static int scaleAlpha(int argb, float factor) {
      int alpha = Math.round((argb >>> 24 & 0xFF) * Math.max(0.0F, Math.min(1.0F, factor)));
      return alpha << 24 | argb & 0xFFFFFF;
   }

   private static void quad(VertexConsumer vc, Matrix4f m, float x1, float y1, float x2, float y2, int color, int light) {
      if (x2 <= x1 || y2 <= y1) {
         return;
      }

      vc.vertex(m, x1, y1, 0.0F).color(color).light(light);
      vc.vertex(m, x1, y2, 0.0F).color(color).light(light);
      vc.vertex(m, x2, y2, 0.0F).color(color).light(light);
      vc.vertex(m, x2, y1, 0.0F).color(color).light(light);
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
