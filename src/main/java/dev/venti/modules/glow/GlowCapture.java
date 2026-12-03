package dev.venti.modules.glow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.venti.mixin.glow.GlowRenderSetupAccessor;
import dev.venti.mixin.glow.GlowRenderTypeAccessor;
import dev.venti.mixin.glow.GlowTextureBindingAccessor;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
//? if >=26.3 {
/*import net.minecraft.client.renderer.texture.UvMapping;
*///?} else {
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
//?}

/**
 * Collects, while vanilla submits the level's entities, the models of the entities Player Glow outlines: the model,
 * its render state, its pose and its texture. Only entities vanilla itself submits are seen, and only while the level's
 * entities are being submitted (not GUI previews). Entries are pooled; nothing is allocated per frame once warm.
 */
public final class GlowCapture {
   private static final Identifier NO_TEXTURE = Identifier.fromNamespaceAndPath("venti", "glow/no_texture");
   private static final Map<RenderType, Identifier> TEXTURES = new IdentityHashMap<>();
   private static boolean inLevel;
   private static int current;
   private static Entry[] entries = new Entry[32];
   private static int count;
   private static double[] boxes = new double[6 * 16];
   private static int[] boxColors = new int[16];
   private static int boxCount;

   private GlowCapture() {
   }

   /** One captured model (or, up to 1.21.11, a lone model part) to draw into the mask. */
   static final class Entry {
      final PoseStack pose = new PoseStack();
      Model<?> model;
      ModelPart part;
      Object state;
      Object uv;
      Identifier texture;
      int color;

      @SuppressWarnings({"unchecked", "rawtypes"})
      void render(VertexConsumer buffer) {
         VertexConsumer out = buffer;
         if (this.uv != null) {
            //? if >=26.3 {
            /*out = ((UvMapping)this.uv).wrap(buffer);
            *///?} else {
            out = ((TextureAtlasSprite)this.uv).wrap(buffer);
            //?}
         }

         if (this.model != null) {
            ((Model)this.model).setupAnim(this.state);
            this.model.renderToBuffer(this.pose, out, 15728880, OverlayTexture.NO_OVERLAY, this.color);
         } else if (this.part != null) {
            this.part.render(this.pose, out, 15728880, OverlayTexture.NO_OVERLAY, this.color);
         }
      }
   }

   /** Start of LevelRenderer.submitEntities: a new frame's capture. */
   public static void beginLevel() {
      clearEntries();
      boxCount = 0;
      current = 0;
      inLevel = PlayerGlowModule.active != null;
   }

   public static void endLevel() {
      inLevel = false;
      current = 0;
   }

   /** Start of EntityRenderDispatcher.submit for one entity. */
   public static void beginEntity(EntityRenderState state) {
      current = inLevel ? ((GlowState)state).venti$glowColor() : 0;
      if (current != 0) {
         addBox(state);
      }
   }

   public static void endEntity() {
      current = 0;
   }

   /** SubmitNodeCollection.submitModel while an outlined entity is being submitted. */
   public static void model(Model<?> model, Object state, PoseStack poseStack, RenderType renderType, Object uv) {
      if (current == 0 || renderType == null || renderType.isOutline()) {
         return;
      }

      Identifier texture = textureOf(renderType);
      if (texture != null) {
         Entry e = next();
         e.model = model;
         e.part = null;
         e.state = state;
         e.uv = uv;
         e.texture = texture;
         e.color = current;
         e.pose.last().set(poseStack.last());
      }
   }

   /** SubmitNodeCollection.submitModelPart (1.21.11; later versions route parts through submitModel). */
   public static void part(ModelPart part, PoseStack poseStack, RenderType renderType, Object uv) {
      if (current == 0 || renderType == null || renderType.isOutline()) {
         return;
      }

      Identifier texture = textureOf(renderType);
      if (texture != null) {
         Entry e = next();
         e.model = null;
         e.part = part;
         e.state = null;
         e.uv = uv;
         e.texture = texture;
         e.color = current;
         e.pose.last().set(poseStack.last());
      }
   }

   static int count() {
      return count;
   }

   static Entry entry(int i) {
      return entries[i];
   }

   static int boxCount() {
      return boxCount;
   }

   /** Six numbers per box (min x, y, z, max x, y, z in world space). */
   static double[] boxData() {
      return boxes;
   }

   static int[] boxColors() {
      return boxColors;
   }

   /** Drops this frame's capture (after drawing, or when the module turns off). */
   public static void reset() {
      clearEntries();
      boxCount = 0;
   }

   private static void clearEntries() {
      for (int i = 0; i < count; i++) {
         Entry e = entries[i];
         e.model = null;
         e.part = null;
         e.state = null;
         e.uv = null;
      }

      count = 0;
   }

   private static Entry next() {
      if (count == entries.length) {
         entries = Arrays.copyOf(entries, count * 2);
      }

      Entry e = entries[count];
      if (e == null) {
         e = new Entry();
         entries[count] = e;
      }

      count++;
      return e;
   }

   private static void addBox(EntityRenderState state) {
      if (boxCount == boxColors.length) {
         boxColors = Arrays.copyOf(boxColors, boxCount * 2);
         boxes = Arrays.copyOf(boxes, boxCount * 12);
      }

      GlowState glow = (GlowState)state;
      int o = boxCount * 6;
      boxes[o] = state.x + glow.venti$glowBox(0);
      boxes[o + 1] = state.y + glow.venti$glowBox(1);
      boxes[o + 2] = state.z + glow.venti$glowBox(2);
      boxes[o + 3] = state.x + glow.venti$glowBox(3);
      boxes[o + 4] = state.y + glow.venti$glowBox(4);
      boxes[o + 5] = state.z + glow.venti$glowBox(5);
      boxColors[boxCount++] = current;
   }

   /** The texture a render type samples as Sampler0 (cached per render type), or null. */
   private static Identifier textureOf(RenderType type) {
      Identifier id = TEXTURES.get(type);
      if (id == null) {
         id = lookup(type);
         if (TEXTURES.size() > 2048) {
            TEXTURES.clear();
         }

         TEXTURES.put(type, id == null ? NO_TEXTURE : id);
      }

      return id == NO_TEXTURE ? null : id;
   }

   private static Identifier lookup(RenderType type) {
      try {
         Map<String, ?> textures = ((GlowRenderSetupAccessor)(Object)((GlowRenderTypeAccessor)type).venti$state()).venti$textures();
         Object binding = textures.get("Sampler0");
         return binding == null ? null : ((GlowTextureBindingAccessor)binding).venti$location();
      } catch (RuntimeException e) {
         return null;
      }
   }
}
