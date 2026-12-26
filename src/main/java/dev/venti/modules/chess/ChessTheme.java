package dev.venti.modules.chess;

import dev.venti.gui.Theme;
import java.util.List;

record ChessTheme(String name, int light, int dark, int lastMove, int selected, int panel, int accent, int frame, String pieces) {
   static final List<ChessTheme> ALL = List.of(
      new ChessTheme("Moss", 0xFFE8EACB, 0xFF71995A, 0x78F6E35A, 0x98F6E35A, 0xF2121411, 0xFF6FA650, 0xFF2F4524, "Classic"),
      new ChessTheme("Walnut", 0xFFEDD6AE, 0xFFB3805A, 0x70F4D35E, 0x90F4D35E, 0xF2161210, 0xFFC08A55, 0xFF4A2F1B, "Classic"),
      new ChessTheme("Glacier", 0xFFDFE8EF, 0xFF7C9CB7, 0x709BE3FF, 0x909BE3FF, 0xF20F1419, 0xFF6FA8D8, 0xFF2A4258, "Frost"),
      new ChessTheme("Dusk", 0xFFE9E0F0, 0xFF8C72A9, 0x70F7A8E0, 0x90F7A8E0, 0xF2141019, 0xFFA07CD0, 0xFF35264A, "Classic"),
      new ChessTheme("Slate", 0xFFDADBDC, 0xFF6E747C, 0x70F3D46A, 0x90F3D46A, 0xF2121314, 0xFF8A939E, 0xFF26292D, "Flat"),
      new ChessTheme("Ocean", 0xFFD7EFEB, 0xFF3F8C8A, 0x70F0E36A, 0x90F0E36A, 0xF20D1515, 0xFF3FB5AE, 0xFF173A39, "Classic"),
      new ChessTheme("Cherry", 0xFFF7E3E3, 0xFFC46A73, 0x70FFD36A, 0x90FFD36A, 0xF2181011, 0xFFE07A86, 0xFF4E2228, "Classic"),
      new ChessTheme("Royal", 0xFFF0E2C0, 0xFF8E2F3A, 0x70FFE08A, 0x90FFE08A, 0xF2160E0F, 0xFFD9A441, 0xFF2E0E13, "Royal"),
      new ChessTheme("Midnight", 0xFF5C6C8C, 0xFF29324E, 0x70A0C4FF, 0x90A0C4FF, 0xF20B0E16, 0xFF7FA6FF, 0xFF141A2C, "Frost"),
      new ChessTheme("Neon", 0xFF232838, 0xFF131622, 0x5045E0FF, 0x8045E0FF, 0xF2090B12, 0xFF45E0FF, 0xFF45E0FF, "Neon"),
      new ChessTheme("Venti", 0xFFE9E6F2, 0, 0x70F6E35A, 0x90F6E35A, 0xF2141116, 0, 0xFF241E2C, "Classic")
   );
   static final List<String> PIECE_STYLES = List.of("Classic", "Flat", "Frost", "Royal", "Neon");

   static String[] names() {
      return ALL.stream().map(ChessTheme::name).toArray(String[]::new);
   }

   static ChessTheme byName(String name) {
      ChessTheme pick = ALL.get(0);
      for (ChessTheme t : ALL) {
         if (t.name.equals(name)) {
            pick = t;
         }
      }

      if (pick.name.equals("Venti")) {
         int accent = Theme.get().guiAccentArgb() | 0xFF000000;
         int dark = 0xFF000000 | (int)((accent >> 16 & 255) * 0.72F) << 16 | (int)((accent >> 8 & 255) * 0.72F) << 8 | (int)((accent & 255) * 0.72F);
         return new ChessTheme(pick.name, pick.light, dark, pick.lastMove, pick.selected, pick.panel, accent, pick.frame, pick.pieces);
      }

      return pick;
   }

   boolean darkBoard() {
      return this.name.equals("Neon");
   }
}
