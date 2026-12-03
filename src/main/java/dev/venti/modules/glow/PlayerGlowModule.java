package dev.venti.modules.glow;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.venti.compat.Mc;
import dev.venti.config.BooleanSetting;
import dev.venti.config.ColorSetting;
import dev.venti.config.ModeSetting;
import dev.venti.config.NumberSetting;
import dev.venti.gui.Theme;
import dev.venti.module.Module;
import dev.venti.module.ModuleCategory;
import dev.venti.modules.friends.Friends;
import dev.venti.modules.world.WorldQuads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Player Glow: a glowing outline around other players' models (and optionally a hitbox outline), in a friend colour
 * for friends.
 *
 * <p>Fair by construction. It only outlines models vanilla itself submitted for drawing this frame (so vanilla's
 * distance, frustum and visibility rules apply), never invisible players ({@code isInvisibleTo} you) or spectators,
 * and it does not use vanilla's glowing effect. The outline is built from a mask of the model drawn depth-tested
 * against the world, so only the parts you can already see get an outline: a player behind a wall gets none.
 */
public final class PlayerGlowModule extends Module {
   static volatile PlayerGlowModule active;
   private static PlayerGlowModule instance;
   private static final String COLOR_THEME = "Theme";
   private static final String COLOR_MANUAL = "Manual";
   private static final int DEFAULT_FRIEND = 0xFF5BE37D;
   private final ModeSetting colorMode = this.add("color", new ModeSetting("Color", COLOR_THEME, COLOR_THEME, COLOR_MANUAL));
   private final ColorSetting glowColor = this.add("glow-color", new ColorSetting("Glow Color", 0xFF6FA8FF));
   private final ColorSetting friendColor = this.add("friend-color", new ColorSetting("Friend Color", DEFAULT_FRIEND));
   private final BooleanSetting self = this.add("self", new BooleanSetting("Self", false));
   private final BooleanSetting playersOnly = this.add("players-only", new BooleanSetting("Players Only", true));
   private final ColorSetting mobColor = this.add("mob-color", new ColorSetting("Mob Color", 0xFFFF9F43));
   private final NumberSetting width = this.add("width", new NumberSetting("Outline Width", 2.0F, 1.0F, 6.0F).step(0.5F));
   private final NumberSetting softness = this.add("softness", new NumberSetting("Glow Softness", 40.0F, 0.0F, 100.0F).step(5.0F));
   private final BooleanSetting hitbox = this.add("hitbox", new BooleanSetting("Hitbox Outline", false));

   public PlayerGlowModule() {
      super("player-glow", "Player Glow", "Glowing outlines around players you can see (never through walls), friends in their own colour.", ModuleCategory.VISUALS);
      instance = this;
      this.glowColor.visibleWhen(() -> this.colorMode.is(COLOR_MANUAL));
      this.mobColor.visibleWhen(() -> !this.playersOnly.get());
   }

   @Override
   protected void onEnable() {
      active = this;
   }

   @Override
   protected void onDisable() {
      active = null;
      GlowCapture.reset();
      if (RenderSystem.isOnRenderThread()) {
         GlowPass.release();
      } else {
         Minecraft.getInstance().execute(() -> {
            if (active == null) {
               GlowPass.release();
            }
         });
      }
   }

   /** Friend colour for other modules (the nametag star); the default green when this module was never set up. */
   public static int friendArgb() {
      PlayerGlowModule module = instance;
      return module == null ? DEFAULT_FRIEND : module.friendColor.argb() | 0xFF000000;
   }

   /**
    * Called at the end of LivingEntityRenderer.extractRenderState: decides this entity's outline colour (0 for none)
    * and keeps its bounding box for the hitbox outline.
    */
   public static void extract(LivingEntity entity, EntityRenderState state) {
      GlowState glow = (GlowState)state;
      PlayerGlowModule module = active;
      int color = module == null ? 0 : module.colorFor(entity);
      if (color == 0) {
         glow.venti$setGlow(0, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
         return;
      }

      AABB box = entity.getBoundingBox();
      double x = entity.getX();
      double y = entity.getY();
      double z = entity.getZ();
      glow.venti$setGlow(
         color, (float)(box.minX - x), (float)(box.minY - y), (float)(box.minZ - z), (float)(box.maxX - x), (float)(box.maxY - y), (float)(box.maxZ - z)
      );
   }

   private int colorFor(LivingEntity entity) {
      LocalPlayer me = Minecraft.getInstance().player;
      if (me == null || entity.isRemoved()) {
         return 0;
      }

      // Never anyone vanilla hides from you, and never spectators.
      if (entity.isInvisibleTo(me)) {
         return 0;
      }

      if (entity == me && !this.self.get()) {
         return 0;
      }

      if (entity instanceof Player player) {
         if (player.isSpectator()) {
            return 0;
         }

         return (Friends.isFriend(player) ? this.friendColor.argb() : this.glowArgb()) | 0xFF000000;
      }

      return this.playersOnly.get() ? 0 : this.mobColor.argb() | 0xFF000000;
   }

   private int glowArgb() {
      if (this.colorMode.is(COLOR_MANUAL)) {
         return this.glowColor.argb();
      }

      Theme theme = Theme.get();
      return theme == null ? this.glowColor.argb() : theme.accentRgb();
   }

   /**
    * End of the world's main pass (after entities and terrain): draws the outlines of this frame's captured models and
    * queues the hitbox lines. {@code viewRotation} and {@code projection} are the camera's.
    */
   public static void renderEndMain(Matrix4f viewRotation, Matrix4f projection) {
      PlayerGlowModule module = active;
      if (module == null) {
         GlowCapture.reset();
         return;
      }

      try {
         float scale = Math.max(1.0F, Mc.mainTarget().height / 1080.0F);
         float widthPx = module.width.get() * scale;
         float soft = module.softness.get() / 100.0F;
         GlowPass.render(viewRotation, projection, widthPx, soft, (3.0F + 14.0F * soft) * scale + widthPx);
         if (module.hitbox.get()) {
            module.hitboxes(viewRotation, projection, scale);
         }
      } catch (RuntimeException e) {
         LOGGER.error("[Venti] Player Glow failed to render", e);
      } finally {
         GlowCapture.reset();
      }
   }

   /** Thin box outlines for this frame's outlined entities, drawn depth-tested with the world quads. */
   private void hitboxes(Matrix4f viewRotation, Matrix4f projection, float scale) {
      int boxes = GlowCapture.boxCount();
      if (boxes == 0) {
         return;
      }

      Vec3 eye = Mc.camera().position();
      int screenHeight = Math.max(1, Mc.mainTarget().height);
      // World size of one pixel at distance 1 along the view axis.
      double pixel = 2.0 / (Math.abs(projection.m11()) * screenHeight);
      HitboxLines.begin(WorldQuads.layer(false), eye, viewRotation, pixel);
      double[] data = GlowCapture.boxData();
      int[] colors = GlowCapture.boxColors();
      for (int i = 0; i < boxes; i++) {
         int o = i * 6;
         HitboxLines.box(data[o], data[o + 1], data[o + 2], data[o + 3], data[o + 4], data[o + 5], colors[i], 1.5F * scale);
      }
   }
}
