package dev.venti.modules.rivals;

import dev.venti.imgui.ImGuiManager;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import imgui.flag.ImGuiStyleVar;
import imgui.type.ImString;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * The Rivals stats page: search, sort, a Name / You / Them / K/D / Last fight table, a details panel for the clicked
 * row (per-server record, first and last fight, reset) and Clear all. Both resets ask for a second click.
 * Below ~340 px (the Panels style) the K/D column is left out.
 */
@Environment(EnvType.CLIENT)
final class RivalsPage {
   private static final int TEXT = 0xFFEDEDED;
   private static final int TEXT_DIM = 0xFF9C979E;
   private static final int TEXT_FAINT = 0xFF6E6A82;
   private static final int CARD = 0x12FFFFFF;
   private static final int ROW_HOVER = 0x14FFFFFF;
   private static final int DIVIDER = 0x14FFFFFF;
   private static final int DANGER = 0xFFFF5C6C;
   private static final int MAX_ROWS = 300;
   private static final long CONFIRM_MS = 3000L;
   private static final String[] SORTS = {"Most fights", "Most kills", "Most deaths", "Best K/D", "Last fight", "Name"};
   private static final SimpleDateFormat DATE = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT);

   private final RivalsModule module;
   private final ImString search = new ImString(48);
   private String sort = SORTS[0];
   private String selected;
   private String confirm = "";
   private long confirmAt;
   private List<RivalStore.Rival> rows = List.of();
   private String rowsState = "";

   RivalsPage(RivalsModule module) {
      this.module = module;
   }

   void render(float width, float s, int accent) {
      ImGui.pushStyleVar(ImGuiStyleVar.ItemSpacing, 6.0F * s, 6.0F * s);
      ImGui.pushStyleVar(ImGuiStyleVar.FramePadding, 8.0F * s, 4.0F * s);
      try {
         this.draw(width, s, accent);
      } finally {
         ImGui.popStyleVar(2);
      }
   }

   private void draw(float width, float s, int accent) {
      ImDrawList dl = ImGui.getWindowDrawList();
      float left = ImGui.getCursorScreenPosX();
      float y = ImGui.getCursorScreenPosY();
      boolean narrow = width < 340.0F * s;
      List<RivalStore.Rival> list = this.rows();
      int fights = 0;
      for (RivalStore.Rival r : this.module.store.all()) {
         fights += r.fights();
      }

      ImFont head = ImGuiManager.getInstance().categoryFont();
      int headPx = Math.round(16.0F * s);
      dl.addText(head, headPx, left, y, abgr(TEXT), "Head-to-head");
      String sub = this.module.store.all().size() + " players  ·  " + fights + " fights";
      float headW = head.calcTextSizeAX(headPx, Float.MAX_VALUE, 0.0F, "Head-to-head ");
      dl.addText(left + headW + 6.0F * s, y + (headPx - ImGui.getTextLineHeight()) * 0.5F + 1.0F * s, abgr(TEXT_DIM), sub);
      ImGui.setCursorScreenPos(left, y + headPx + 8.0F * s);

      float sp = ImGui.getStyle().getItemSpacingX();
      float searchW = narrow ? width : (width - sp) * 0.6F;
      ImGui.setNextItemWidth(searchW);
      ImGui.inputTextWithHint("##rivals_search", "Search player", this.search);
      if (!narrow) {
         ImGui.sameLine();
      } else {
         ImGui.setCursorScreenPos(left, ImGui.getCursorScreenPosY());
      }

      ImGui.setNextItemWidth(narrow ? width : width - searchW - sp);
      if (ImGui.beginCombo("##rivals_sort", "Sort: " + this.sort)) {
         for (String option : SORTS) {
            if (ImGui.selectable(option, option.equals(this.sort))) {
               this.sort = option;
            }
         }

         ImGui.endCombo();
      }

      ImGui.setCursorScreenPos(left, ImGui.getCursorScreenPosY() + 2.0F * s);
      if (list.isEmpty()) {
         ImGui.textColored(abgr(TEXT_DIM), this.module.store.all().isEmpty()
            ? (this.module.isEnabled() ? "No fights yet. Kill or get killed by a player to start a record." : "Turn Rivals on to start keeping records.")
            : "Nobody matches.");
      } else {
         float[] cols = columns(width, narrow);
         float hy = ImGui.getCursorScreenPosY();
         ImFont small = ImGuiManager.getInstance().smallFont();
         int smallPx = Math.round(11.0F * s);
         String[] titles = {"NAME", "YOU", "THEM", "K/D", "LAST FIGHT"};
         for (int i = 0; i < titles.length; i++) {
            if (cols[i] >= 0.0F) {
               dl.addText(small, smallPx, left + cols[i], hy, abgr(TEXT_FAINT), titles[i]);
            }
         }

         float top = hy + smallPx + 6.0F * s;
         dl.addLine(left, top - 3.0F * s, left + width, top - 3.0F * s, abgr(DIVIDER));
         ImGui.setCursorScreenPos(left, top);
         int shown = Math.min(list.size(), MAX_ROWS);
         for (int i = 0; i < shown; i++) {
            RivalStore.Rival rival = list.get(i);
            ImGui.pushID("rival_" + rival.key);
            this.row(rival, left, width, s, accent, cols);
            if (rival.key.equals(this.selected)) {
               this.details(rival, left, width, s);
            }

            ImGui.popID();
         }

         if (list.size() > shown) {
            ImGui.setCursorScreenPos(left, ImGui.getCursorScreenPosY());
            ImGui.textColored(abgr(TEXT_DIM), (list.size() - shown) + " more; search to narrow the list.");
         }
      }

      ImGui.setCursorScreenPos(left, ImGui.getCursorScreenPosY() + 6.0F * s);
      if (!this.module.store.all().isEmpty()) {
         boolean armed = this.armed("clear");
         ImGui.pushStyleColor(imgui.flag.ImGuiCol.Text, abgr(armed ? DANGER : TEXT));
         if (ImGui.button(armed ? "Click again to clear every record##clear" : "Clear all##clear")) {
            if (armed) {
               this.module.store.clear();
               this.selected = null;
               this.confirm = "";
            } else {
               this.arm("clear");
            }
         }

         ImGui.popStyleColor();
      }

      ImGui.setCursorScreenPos(left, ImGui.getCursorScreenPosY());
      ImGui.pushStyleColor(imgui.flag.ImGuiCol.Text, abgr(TEXT_FAINT));
      ImGui.pushTextWrapPos(ImGui.getCursorPosX() + width);
      ImGui.textWrapped("Saved to config/venti/rivals.json. Totals only; nothing is sent anywhere.");
      ImGui.popTextWrapPos();
      ImGui.popStyleColor();
      ImGui.dummy(0.0F, 4.0F * s);
   }

   /** Column x offsets: name, you, them, k/d (-1 when hidden), last fight. */
   private static float[] columns(float width, boolean narrow) {
      return narrow
         ? new float[]{0.0F, width * 0.46F, width * 0.6F, -1.0F, width * 0.74F}
         : new float[]{0.0F, width * 0.44F, width * 0.54F, width * 0.65F, width * 0.77F};
   }

   private void row(RivalStore.Rival rival, float left, float width, float s, int accent, float[] cols) {
      ImDrawList dl = ImGui.getWindowDrawList();
      float y = ImGui.getCursorScreenPosY();
      float h = 26.0F * s;
      boolean selected = rival.key.equals(this.selected);
      ImGui.setCursorScreenPos(left, y);
      if (ImGui.invisibleButton("##row", Math.max(1.0F, width), h)) {
         this.selected = selected ? null : rival.key;
      }

      if (selected) {
         dl.addRectFilled(left - 4.0F * s, y + 1.0F * s, left + width + 4.0F * s, y + h - 1.0F * s, withAlpha(accent, 0.16F), 7.0F * s);
      } else if (ImGui.isItemHovered()) {
         dl.addRectFilled(left - 4.0F * s, y + 1.0F * s, left + width + 4.0F * s, y + h - 1.0F * s, abgr(ROW_HOVER), 7.0F * s);
      }

      float ty = y + (h - ImGui.getTextLineHeight()) * 0.5F;
      float nameX = left + cols[0];
      int face = RivalsModule.PlayerFace.glId(rival.uuid);
      if (face != 0) {
         float size = 16.0F * s;
         RivalsModule.PlayerFace.draw(dl, face, nameX, y + (h - size) * 0.5F, size, 3.0F * s);
         nameX += size + 6.0F * s;
      }

      int[] kd = this.module.score(rival);
      String name = rival.name != null ? rival.name : "?";
      dl.addText(nameX, ty, abgr(TEXT), clip(name, left + cols[1] - nameX - 8.0F * s));
      dl.addText(left + cols[1], ty, abgr(this.module.yourColor.argb()), Integer.toString(kd[0]));
      dl.addText(left + cols[2], ty, abgr(this.module.theirColor.argb()), Integer.toString(kd[1]));
      if (cols[3] >= 0.0F) {
         dl.addText(left + cols[3], ty, abgr(TEXT_DIM), String.format(Locale.ROOT, "%.2f", kd[1] == 0 ? (double)kd[0] : (double)kd[0] / kd[1]));
      }

      dl.addText(left + cols[4], ty, abgr(TEXT_DIM), clip(RivalsModule.ago(rival.last), left + width - (left + cols[4])));
      ImGui.setCursorScreenPos(left, y + h);
   }

   private void details(RivalStore.Rival rival, float left, float width, float s) {
      ImDrawList dl = ImGui.getWindowDrawList();
      float pad = 10.0F * s;
      float y = ImGui.getCursorScreenPosY() + 2.0F * s;
      dl.channelsSplit(2);
      dl.channelsSetCurrent(1);
      ImGui.setCursorScreenPos(left + pad, y + pad);
      ImGui.textColored(abgr(TEXT_DIM), "First fight  " + date(rival.first));
      ImGui.setCursorScreenPos(left + pad, ImGui.getCursorScreenPosY());
      ImGui.textColored(abgr(TEXT_DIM), "Last fight   " + date(rival.last));
      for (Map.Entry<String, int[]> server : rival.servers.entrySet()) {
         ImGui.setCursorScreenPos(left + pad, ImGui.getCursorScreenPosY());
         ImGui.text(server.getKey());
         ImGui.sameLine();
         ImGui.textColored(abgr(this.module.yourColor.argb()), Integer.toString(server.getValue()[0]));
         ImGui.sameLine(0.0F, 4.0F * s);
         ImGui.textColored(abgr(TEXT_DIM), "-");
         ImGui.sameLine(0.0F, 4.0F * s);
         ImGui.textColored(abgr(this.module.theirColor.argb()), Integer.toString(server.getValue()[1]));
      }

      ImGui.setCursorScreenPos(left + pad, ImGui.getCursorScreenPosY() + 2.0F * s);
      String id = "reset:" + rival.key;
      boolean armed = this.armed(id);
      ImGui.pushStyleColor(imgui.flag.ImGuiCol.Text, abgr(armed ? DANGER : TEXT));
      if (ImGui.button(armed ? "Click again to reset " + safe(rival.name) + "##reset" : "Reset this player##reset")) {
         if (armed) {
            this.module.store.remove(rival.key);
            this.selected = null;
            this.confirm = "";
         } else {
            this.arm(id);
         }
      }

      ImGui.popStyleColor();
      float bottom = ImGui.getCursorScreenPosY() + pad - 6.0F * s;
      dl.channelsSetCurrent(0);
      dl.addRectFilled(left, y, left + width, bottom, abgr(CARD), 8.0F * s);
      dl.channelsMerge();
      ImGui.setCursorScreenPos(left, bottom + 6.0F * s);
      ImGui.dummy(0.0F, 0.0F);
   }

   private static String safe(String name) {
      return name == null ? "?" : name.replace("#", "");
   }

   private boolean armed(String id) {
      return id.equals(this.confirm) && System.currentTimeMillis() - this.confirmAt < CONFIRM_MS;
   }

   private void arm(String id) {
      this.confirm = id;
      this.confirmAt = System.currentTimeMillis();
   }

   private List<RivalStore.Rival> rows() {
      String query = this.search.get().trim().toLowerCase(Locale.ROOT);
      String state = this.module.store.version() + "|" + query + "|" + this.sort;
      if (!state.equals(this.rowsState)) {
         this.rowsState = state;
         List<RivalStore.Rival> list = new ArrayList<>();
         for (RivalStore.Rival r : this.module.store.all()) {
            if (query.isEmpty() || r.name != null && r.name.toLowerCase(Locale.ROOT).contains(query)) {
               list.add(r);
            }
         }

         Comparator<RivalStore.Rival> order = switch (this.sort) {
            case "Most kills" -> Comparator.comparingInt((RivalStore.Rival r) -> r.kills).reversed();
            case "Most deaths" -> Comparator.comparingInt((RivalStore.Rival r) -> r.deaths).reversed();
            case "Best K/D" -> Comparator.comparingDouble(RivalStore.Rival::kd).reversed();
            case "Last fight" -> Comparator.comparingLong((RivalStore.Rival r) -> r.last).reversed();
            case "Name" -> Comparator.comparing((RivalStore.Rival r) -> r.name == null ? "" : r.name.toLowerCase(Locale.ROOT));
            default -> Comparator.comparingInt(RivalStore.Rival::fights).reversed();
         };
         list.sort(order.thenComparing(Comparator.comparingLong((RivalStore.Rival r) -> r.last).reversed()));
         this.rows = list;
      }

      return this.rows;
   }

   private static String date(long time) {
      return time <= 0L ? "-" : DATE.format(new Date(time));
   }

   private static String clip(String text, float width) {
      if (ImGui.calcTextSizeX(text) <= width) {
         return text;
      }

      String cut = text;
      while (cut.length() > 1 && ImGui.calcTextSizeX(cut + "...") > width) {
         cut = cut.substring(0, cut.length() - 1);
      }

      return cut + "...";
   }

   private static int abgr(int argb) {
      return RivalsModule.abgr(argb);
   }

   private static int withAlpha(int abgr, float alpha) {
      return abgr & 0xFFFFFF | Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F) << 24;
   }
}
