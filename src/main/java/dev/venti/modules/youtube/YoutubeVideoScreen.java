package dev.venti.modules.youtube;

import dev.venti.compat.Mc;
import dev.venti.imgui.ImGuiManager;
import imgui.ImDrawList;
import imgui.ImGui;
import net.dimaskama.mcef.api.MCEFBrowser;
import net.minecraft.client.Minecraft;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class YoutubeVideoScreen extends Screen {
   private final Screen back;
   private long openedAt;

   YoutubeVideoScreen(Screen back) {
      super(Component.literal("YouTube Video"));
      this.back = back;
   }

   @Override
   protected void init() {
      this.openedAt = System.currentTimeMillis();
      Minecraft mc = Minecraft.getInstance();
      YoutubeVideo.get().resize(mc.getWindow().getWidth(), mc.getWindow().getHeight());
      MCEFBrowser browser = YoutubeVideo.get().browser();
      if (browser != null) {
         browser.setFocus(true);
      }

      ImGuiManager.getInstance().activate(this::draw);
   }

   private void draw() {
      ImDrawList dl = ImGui.getBackgroundDrawList();
      float w = ImGui.getIO().getDisplaySizeX();
      float h = ImGui.getIO().getDisplaySizeY();
      dl.addRectFilled(0.0F, 0.0F, w, h, 0xFF000000);
      int texture = YoutubeVideo.get().textureId();
      if (texture != 0) {
         dl.addImage(texture, 0.0F, 0.0F, w, h);
      }

      long shown = System.currentTimeMillis() - this.openedAt;
      if (shown < 3000L) {
         float alpha = shown < 2200L ? 1.0F : 1.0F - (shown - 2200L) / 800.0F;
         int a = Math.round(alpha * 200.0F);
         String hint = "Press Esc to leave fullscreen";
         float px = 16.0F * ImGuiManager.getInstance().uiScale();
         float tw = ImGuiManager.getInstance().moduleFont().calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, hint);
         float x = (w - tw) * 0.5F;
         float y = 24.0F * ImGuiManager.getInstance().uiScale();
         dl.addRectFilled(x - 14.0F, y - 8.0F, x + tw + 14.0F, y + px + 8.0F, a * 3 / 4 << 24, 10.0F);
         dl.addText(ImGuiManager.getInstance().moduleFont(), Math.round(px), x, y, a << 24 | 0xFFFFFF, hint);
      }
   }

   private double scale() {
      return Minecraft.getInstance().getWindow().getGuiScale();
   }

   private MouseButtonEvent toBrowser(MouseButtonEvent event) {
      double s = this.scale();
      return new MouseButtonEvent(event.x() * s, event.y() * s, event.buttonInfo());
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
      MCEFBrowser browser = YoutubeVideo.get().browser();
      if (browser != null) {
         browser.onMouseClicked(this.toBrowser(event), doubled);
      }

      return true;
   }

   @Override
   public boolean mouseReleased(MouseButtonEvent event) {
      MCEFBrowser browser = YoutubeVideo.get().browser();
      if (browser != null) {
         browser.onMouseReleased(this.toBrowser(event));
      }

      return true;
   }

   @Override
   public void mouseMoved(double x, double y) {
      MCEFBrowser browser = YoutubeVideo.get().browser();
      if (browser != null) {
         browser.onMouseMoved((int)(x * this.scale()), (int)(y * this.scale()));
      }
   }

   @Override
   public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
      this.mouseMoved(event.x(), event.y());
      return true;
   }

   @Override
   public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
      MCEFBrowser browser = YoutubeVideo.get().browser();
      if (browser != null) {
         browser.onMouseScrolled((int)(x * this.scale()), (int)(y * this.scale()), scrollY);
      }

      return true;
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      if (event.key() == 256) {
         this.onClose();
         return true;
      }

      if (event.key() == 262 || event.key() == 263) {
         YoutubeVideo.get().control("skip", event.key() == 262 ? 5.0 : -5.0);
         return true;
      }

      MCEFBrowser browser = YoutubeVideo.get().browser();
      if (browser != null) {
         browser.onKeyPressed(event);
      }

      return true;
   }

   @Override
   public boolean keyReleased(KeyEvent event) {
      if (event.key() == 262 || event.key() == 263) {
         return true;
      }

      MCEFBrowser browser = YoutubeVideo.get().browser();
      if (browser != null) {
         browser.onKeyReleased(event);
      }

      return true;
   }

   @Override
   public boolean charTyped(CharacterEvent event) {
      MCEFBrowser browser = YoutubeVideo.get().browser();
      if (browser != null) {
         browser.onCharTyped(event);
      }

      return true;
   }

   @Override
   public void onClose() {
      Mc.setScreen(this.back);
   }

   @Override
   public void removed() {
      MCEFBrowser browser = YoutubeVideo.get().browser();
      if (browser != null) {
         browser.setFocus(false);
      }

      YoutubeVideo.get().resize(YoutubeVideo.BASE_W, YoutubeVideo.BASE_H);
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
