package dev.venti.modules.chess;

import dev.venti.imgui.ImGuiManager;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class ChessScreen extends Screen {
   private final ChessGui gui;

   ChessScreen() {
      super(Component.literal("Chess"));
      this.gui = new ChessGui();
   }

   @Override
   protected void init() {
      ImGuiManager.getInstance().activate(this.gui::render);
   }

   @Override
   public void tick() {
      if (this.gui.closeRequested()) {
         this.onClose();
      }
   }

   @Override
   public void removed() {
      ImGuiManager.getInstance().deactivate();
   }

   //? if >=26.1 {
   @Override
   public void extractBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float deltaTicks) {
   }
   //?} else {
   /*@Override
   public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float deltaTicks) {
   }
   *///?}

   @Override
   public boolean isPauseScreen() {
      return false;
   }
}
