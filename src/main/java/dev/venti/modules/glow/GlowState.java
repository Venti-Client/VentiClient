package dev.venti.modules.glow;

public interface GlowState {
   int venti$glowColor();

   float venti$glowBox(int i);

   void venti$setGlow(int color, float minX, float minY, float minZ, float maxX, float maxY, float maxZ);
}
