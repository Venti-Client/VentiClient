package dev.venti.modules.glow;

/**
 * Player Glow data carried on an entity's render state (implemented by a mixin on EntityRenderState): the outline
 * colour (0 = not outlined) and the bounding box relative to the entity's position, for the hitbox outline.
 */
public interface GlowState {
   int venti$glowColor();

   /** Box corner {@code i}: 0..2 = min x, y, z and 3..5 = max x, y, z, relative to the render position. */
   float venti$glowBox(int i);

   void venti$setGlow(int color, float minX, float minY, float minZ, float maxX, float maxY, float maxZ);
}
