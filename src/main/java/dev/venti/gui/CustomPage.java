package dev.venti.gui;

public interface CustomPage {
   void renderPage(float width, float scale, int accent);

   default boolean pageFirst() {
      return false;
   }

   default boolean showSettings() {
      return true;
   }
}
