package dev.venti.modules.screenshot;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Platform;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.platform.win32.BaseTSD.SIZE_T;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.image.BufferedImage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class ShotClipboard {
   private static final Logger LOGGER = LoggerFactory.getLogger("Venti");
   private static final int CF_DIB = 8;
   private static final int GMEM_MOVEABLE = 2;

   private ShotClipboard() {
   }

   interface User32Clip extends Library {
      boolean OpenClipboard(Pointer owner);

      boolean CloseClipboard();

      boolean EmptyClipboard();

      Pointer SetClipboardData(int format, Pointer memory);

      Pointer GetClipboardData(int format);

      int RegisterClipboardFormatW(WString name);
   }

   interface Kernel32Clip extends Library {
      Pointer GlobalAlloc(int flags, SIZE_T bytes);

      Pointer GlobalLock(Pointer memory);

      boolean GlobalUnlock(Pointer memory);

      Pointer GlobalFree(Pointer memory);

      SIZE_T GlobalSize(Pointer memory);
   }

   private static final class Native32 {
      static final User32Clip USER = Native.load("user32", User32Clip.class);
      static final Kernel32Clip KERNEL = Native.load("kernel32", Kernel32Clip.class);
      static final int PNG = USER.RegisterClipboardFormatW(new WString("PNG"));

      private Native32() {
      }
   }

   static boolean copy(int[] abgr, int width, int height, byte[] png, long window) {
      if (abgr == null || width <= 0 || height <= 0 || abgr.length < width * height) {
         return false;
      }

      try {
         if (Platform.isWindows()) {
            return copyWindows(abgr, width, height, png, window);
         }

         return copyAwt(abgr, width, height);
      } catch (Throwable e) {
         LOGGER.warn("[Venti] Screenshot Plus could not copy the screenshot", e);
         return false;
      }
   }

   private static boolean copyWindows(int[] abgr, int width, int height, byte[] png, long window) throws InterruptedException {
      byte[] dib = dib(abgr, width, height);
      User32Clip user = Native32.USER;
      Pointer owner = window != 0L ? new Pointer(window) : null;
      boolean open = false;
      for (int attempt = 0; attempt < 20 && !open; attempt++) {
         open = user.OpenClipboard(owner);
         if (!open) {
            Thread.sleep(25L);
         }
      }

      if (!open) {
         return false;
      }

      try {
         if (!user.EmptyClipboard()) {
            return false;
         }

         boolean ok = put(CF_DIB, dib);
         if (png != null && png.length > 0 && Native32.PNG != 0) {
            put(Native32.PNG, png);
         }

         return ok;
      } finally {
         user.CloseClipboard();
      }
   }

   private static boolean put(int format, byte[] data) {
      Kernel32Clip kernel = Native32.KERNEL;
      Pointer memory = kernel.GlobalAlloc(GMEM_MOVEABLE, new SIZE_T(data.length));
      if (memory == null) {
         return false;
      }

      Pointer locked = kernel.GlobalLock(memory);
      if (locked == null) {
         kernel.GlobalFree(memory);
         return false;
      }

      locked.write(0L, data, 0, data.length);
      kernel.GlobalUnlock(memory);
      if (Native32.USER.SetClipboardData(format, memory) == null) {
         kernel.GlobalFree(memory);
         return false;
      }

      return true;
   }

   private static byte[] dib(int[] abgr, int width, int height) {
      int stride = width * 4;
      byte[] out = new byte[40 + stride * height];
      le32(out, 0, 40);
      le32(out, 4, width);
      le32(out, 8, height);
      out[12] = 1;
      out[14] = 32;
      le32(out, 20, stride * height);
      int o = 40;
      for (int y = height - 1; y >= 0; y--) {
         int row = y * width;
         for (int x = 0; x < width; x++) {
            int p = abgr[row + x];
            out[o++] = (byte)(p >> 16);
            out[o++] = (byte)(p >> 8);
            out[o++] = (byte)p;
            out[o++] = (byte)0xFF;
         }
      }

      return out;
   }

   private static void le32(byte[] out, int at, int value) {
      out[at] = (byte)value;
      out[at + 1] = (byte)(value >> 8);
      out[at + 2] = (byte)(value >> 16);
      out[at + 3] = (byte)(value >> 24);
   }

   private static boolean copyAwt(int[] abgr, int width, int height) {
      if (GraphicsEnvironment.isHeadless()) {
         return false;
      }

      BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
      int[] rgb = new int[width * height];
      for (int i = 0; i < rgb.length; i++) {
         int p = abgr[i];
         rgb[i] = (p & 0xFF) << 16 | p & 0xFF00 | p >> 16 & 0xFF;
      }

      image.setRGB(0, 0, width, height, rgb, 0, width);
      Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new ImageTransfer(image), null);
      return true;
   }

   private record ImageTransfer(Image image) implements Transferable {
      @Override
      public DataFlavor[] getTransferDataFlavors() {
         return new DataFlavor[]{DataFlavor.imageFlavor};
      }

      @Override
      public boolean isDataFlavorSupported(DataFlavor flavor) {
         return DataFlavor.imageFlavor.equals(flavor);
      }

      @Override
      public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
         if (!this.isDataFlavorSupported(flavor)) {
            throw new UnsupportedFlavorException(flavor);
         }

         return this.image;
      }
   }
}
