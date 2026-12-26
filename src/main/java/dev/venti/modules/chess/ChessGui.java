package dev.venti.modules.chess;

import static dev.venti.modules.chess.engine.Board.*;

import dev.venti.gui.Theme;
import dev.venti.imgui.ImGuiManager;
import dev.venti.modules.chess.engine.Analysis;
import dev.venti.modules.chess.engine.Board;
import dev.venti.modules.chess.engine.Game;
import dev.venti.modules.chess.engine.Search;
import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import imgui.flag.ImGuiCol;
import imgui.flag.ImGuiInputTextFlags;
import imgui.flag.ImGuiKey;
import imgui.flag.ImGuiStyleVar;
import imgui.flag.ImGuiWindowFlags;
import imgui.type.ImString;
import java.util.ArrayList;
import java.util.List;

final class ChessGui {
   private static final int CARD = 0xFF1E1A21;
   private static final int CARD_HOVER = 0xFF2A2430;
   private static final int TEXT = 0xFFEDEDED;
   private static final int TEXT_DIM = 0xFF9C979E;
   private static final int TEXT_FAINT = 0xFF6E6A82;
   private static final int PREMOVE = 0xA0D9483B;
   private static final int HINT = 0x2E000000;
   private static final long ANIM_MS = 150L;
   private static float panelX = Float.NaN;
   private static float panelY;
   private static float panelW;
   private static float panelH;
   private static boolean userFlip;
   private static boolean fullscreen;
   private final ChessMatch match = ChessMatch.get();
   private final ChessModule module = ChessModule.get();
   private static final int[] PEN_COLORS = {0xC8F3A23A, 0xC85FBF4A, 0xC8E0483C, 0xC84A90E2, 0xC8B46CE0};
   private static final float[] PEN_SIZES = {0.11F, 0.19F, 0.27F};
   private final java.util.Map<String, Annot> annots = new java.util.HashMap<>();
   private String annotKey = "";
   private boolean botOpen;
   private float evalFrac = 0.5F;
   private int promoColor = WHITE;

   private static final class Annot {
      final List<int[]> arrows = new ArrayList<>();
      final int[] marks = new int[64];
   }
   private int panelDrag;
   private float grabX;
   private float grabY;
   private int selected = -1;
   private int dragFrom = -1;
   private boolean dragging;
   private boolean dragWasSelected;
   private int arrowFrom = -1;
   private int promoFrom = -1;
   private int promoTo = -1;
   private float listScroll;
   private int seenMoves = -1;
   private boolean closeRequested;
   private boolean clickUsed;
   private float bx;
   private float by;
   private float cs;
   private boolean flipped;
   private ChessTheme theme;
   private int tex;
   private String confirm;
   private final ImString moveText = new ImString(24);
   private String moveError;
   private long moveErrorAt;
   private boolean focusMove;
   private boolean customizing;
   private boolean blockUi;
   private Game viewGame;
   private int viewGamePly = -1;
   private List<Integer> viewGameMoves;
   private float shakeX;
   private float shakeY;
   private int reviewSeen = -1;
   private long copiedAt;

   boolean closeRequested() {
      return this.closeRequested;
   }

   void render() {
      if (!this.match.started()) {
         this.match.newGame(WHITE);
      }

      this.match.update();
      this.theme = this.module.theme();
      this.tex = ChessPieces.texture(this.module.pieceStyle());
      ImGuiManager ui = ImGuiManager.getInstance();
      float s = ui.uiScale();
      float sw = ImGui.getIO().getDisplaySizeX();
      float sh = ImGui.getIO().getDisplaySizeY();
      float minW = Math.min(620.0F * s, sw);
      float minH = Math.min(440.0F * s, sh);
      if (Float.isNaN(panelX)) {
         panelH = Math.min(620.0F * s, sh - 40.0F);
         panelW = Math.min(panelH + 260.0F * s, sw - 40.0F);
         panelX = (sw - panelW) * 0.5F;
         panelY = (sh - panelH) * 0.5F;
      }

      if (!fullscreen) {
         this.movePanel(sw, sh, minW, minH);
      }

      panelW = Math.max(minW, Math.min(sw, panelW));
      panelH = Math.max(minH, Math.min(sh, panelH));
      panelX = Math.max(0.0F, Math.min(sw - panelW, panelX));
      panelY = Math.max(0.0F, Math.min(sh - panelH, panelY));
      float x = fullscreen ? 0.0F : panelX;
      float y = fullscreen ? 0.0F : panelY;
      float w = fullscreen ? sw : panelW;
      float h = fullscreen ? sh : panelH;
      float round = fullscreen ? 0.0F : 14.0F * s;
      this.clickUsed = false;
      ImGui.setNextWindowPos(x, y);
      ImGui.setNextWindowSize(w, h);
      ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, 0.0F, 0.0F);
      ImGui.pushStyleVar(ImGuiStyleVar.WindowBorderSize, 0.0F);
      int flags = ImGuiWindowFlags.NoTitleBar | ImGuiWindowFlags.NoResize | ImGuiWindowFlags.NoMove | ImGuiWindowFlags.NoCollapse
         | ImGuiWindowFlags.NoScrollbar | ImGuiWindowFlags.NoScrollWithMouse | ImGuiWindowFlags.NoBackground | ImGuiWindowFlags.NoSavedSettings;
      if (ImGui.begin("##venti_chess", flags)) {
         ImDrawList dl = ImGui.getWindowDrawList();
         dl.addRectFilled(x, y, x + w, y + h, c(fullscreen ? shade(this.theme.panel(), 0.85F) | 0xFF000000 : this.theme.panel()), round);
         int glowTop = c(this.theme.accent() & 0x00FFFFFF | 0x26000000);
         dl.addRectFilledMultiColor(x + round, y, x + w - round, y + 52.0F * s, glowTop, glowTop, c(0), c(0));
         if (!fullscreen) {
            dl.addRect(x, y, x + w, y + h, c(this.theme.accent() & 0x00FFFFFF | 0x40000000), round, 0, 1.0F);
         }

         this.header(dl, x, y, w, s, ui);
         float pad = (fullscreen ? 28.0F : 16.0F) * s;
         float headerH = 52.0F * s;
         float rowH = (fullscreen ? 36.0F : 30.0F) * s;
         float sideW = (fullscreen ? Math.min(380.0F, Math.max(280.0F, w / s * 0.27F)) : 240.0F) * s;
         boolean showEval = this.match.reviewing() || this.module.evalBar() && !ChessNet.online();
         float evW = showEval ? 14.0F * s : 0.0F;
         float evGap = showEval ? 10.0F * s : 0.0F;
         float avail = Math.min(h - headerH - pad - 2.0F * rowH - pad, w - pad * 3.0F - sideW - evW - evGap);
         this.cs = (float)Math.floor(Math.max(16.0F, avail) / 8.0F);
         float size = this.cs * 8.0F;
         this.bx = x + pad + evW + evGap;
         if (fullscreen) {
            float area = w - pad * 3.0F - sideW;
            this.bx = x + pad + Math.max(0.0F, (area - size - evW - evGap) * 0.5F) + evW + evGap;
         }

         this.by = y + headerH + rowH;
         this.flipped = this.match.playerColor() == BLACK ^ userFlip;
         int topColor = this.flipped ? WHITE : BLACK;
         this.playerRow(dl, this.bx, y + headerH, size, rowH, topColor, s, ui);
         this.playerRow(dl, this.bx, this.by + size, size, rowH, topColor ^ 1, s, ui);
         this.blockUi = this.customizing;
         if (showEval) {
            this.evalBar(dl, this.bx - evW - evGap, this.by, evW, size, s, ui);
         }

         this.board(dl, s, ui);
         float sideX = fullscreen ? x + w - pad - sideW : this.bx + size + pad;
         if (this.match.reviewing()) {
            this.reviewSide(dl, sideX, y + headerH, x + w - pad - sideX, h - headerH - pad, s, ui);
         } else {
            this.side(dl, sideX, y + headerH, x + w - pad - sideX, h - headerH - pad, s, ui);
         }

         this.blockUi = false;
         if (fullscreen) {
            ChessChat.watch();
            float chatLeft = x + pad;
            float chatRight = this.bx - evW - evGap - pad;
            float chatW = Math.min(340.0F * s, chatRight - chatLeft);
            if (chatW >= 120.0F * s) {
               float inputY = this.by + size - 34.0F * s;
               this.chatInput(dl, chatLeft, inputY, chatW, s, ui);
               ChessChat.render(dl, chatLeft, y + headerH + 8.0F * s, chatW, inputY - 10.0F * s, s);
            }
         }

         if (this.customizing) {
            this.customize(dl, x, y, w, h, s, ui);
         }

         float grip = 14.0F * s;
         int gc = this.panelDrag == 2 || this.overGrip(x, y, w, h, s) ? 0xFFFFFFFF : 0x55FFFFFF;
         if (!fullscreen) {
            dl.addTriangleFilled(x + w - 4.0F * s, y + h - grip, x + w - 4.0F * s, y + h - 4.0F * s, x + w - grip, y + h - 4.0F * s, c(gc));
         }

         if (!fullscreen && this.panelDrag == 0 && !this.clickUsed && ImGui.isMouseClicked(0) && this.dragFrom < 0) {
            float mx = ImGui.getMousePosX();
            float my = ImGui.getMousePosY();
            if (this.overGrip(x, y, w, h, s)) {
               this.panelDrag = 2;
               this.grabX = x + w - mx;
               this.grabY = y + h - my;
            } else if (mx >= x && mx <= x + w && my >= y && my <= y + headerH) {
               this.panelDrag = 1;
               this.grabX = mx - x;
               this.grabY = my - y;
            }
         }
      }

      ImGui.end();
      ImGui.popStyleVar(2);
   }

   private boolean overGrip(float x, float y, float w, float h, float s) {
      float mx = ImGui.getMousePosX();
      float my = ImGui.getMousePosY();
      float grip = 18.0F * s;
      return mx >= x + w - grip && mx <= x + w && my >= y + h - grip && my <= y + h;
   }

   private void movePanel(float sw, float sh, float minW, float minH) {
      if (this.panelDrag == 0) {
         return;
      }

      if (!ImGui.isMouseDown(0)) {
         this.panelDrag = 0;
         return;
      }

      float mx = ImGui.getMousePosX();
      float my = ImGui.getMousePosY();
      if (this.panelDrag == 1) {
         panelX = mx - this.grabX;
         panelY = my - this.grabY;
      } else {
         panelW = Math.max(minW, Math.min(sw - panelX, mx - panelX + this.grabX));
         panelH = Math.max(minH, Math.min(sh - panelY, my - panelY + this.grabY));
      }
   }

   private void header(ImDrawList dl, float x, float y, float w, float s, ImGuiManager ui) {
      float lx = x + 20.0F * s;
      float ly = y + 16.0F * s;
      float q = 10.0F * s;
      for (int i = 0; i < 4; i++) {
         int col = (i == 0 || i == 3) ? this.theme.light() : this.theme.dark();
         float ox = lx + (i % 2) * q;
         float oy = ly + (i / 2) * q;
         dl.addRectFilled(ox, oy, ox + q, oy + q, c(col));
      }

      dl.addText(ui.titleFont(), Math.round(20.0F * s), lx + 30.0F * s, ly - 1.0F * s, c(TEXT), "Chess");
      Game game = this.match.game();
      Game.Status status = game.status();
      String text;
      int col = TEXT_DIM;
      if (this.match.reviewing()) {
         Analysis an = this.match.analysis();
         text = an.finished() ? (this.match.inVariation() ? "Exploring a variation" : "Game review") : "Analyzing game... " + an.done() * 100 / Math.max(1, an.size()) + "%";
         col = this.match.inVariation() && an.finished() ? 0xFFB9A4FF : 0xFF7DB84A;
      } else if (this.match.historyPly() >= 0) {
         text = "Viewing move " + this.match.historyPly() + "/" + game.moves().size() + "  (End or click board for live)";
         col = 0xFF8FB8FF;
      } else if (status.over) {
         text = status.text;
         col = 0xFFF2C14E;
      } else if (this.match.playerTurn()) {
         text = game.board().inCheck() ? "Check! Your move" : "Your move";
         col = game.board().inCheck() ? 0xFFFF6B6B : 0xFF5BD68A;
      } else {
         text = ChessNet.online() ? ChessNet.opponent() + "'s move" : "Venti is thinking" + (this.match.liveDepth() > 0 ? "  (depth " + this.match.liveDepth() + ")" : "");
      }

      ImFont small = ui.smallFont();
      float px = 13.0F * s;
      dl.addText(small, Math.round(px), lx + 100.0F * s, ly + 3.0F * s, c(col), text);
      float bw = 26.0F * s;
      float bxx = x + w - 16.0F * s - bw;
      if (this.button(dl, bxx, ly - 4.0F * s, bw, bw, "x", s, ui, false)) {
         this.closeRequested = true;
      }

      float fw = 92.0F * s;
      if (this.button(dl, bxx - fw - 8.0F * s, ly - 4.0F * s, fw, bw, fullscreen ? "Windowed" : "Fullscreen", s, ui, false)) {
         fullscreen = !fullscreen;
      }

      String opening = this.match.reviewing() ? null : this.match.opening();
      if (opening != null) {
         float ow = small.calcTextSizeAX(12.0F * s, Float.MAX_VALUE, 0.0F, opening);
         float ox = bxx - fw - 20.0F * s - ow;
         float statusEnd = lx + 100.0F * s + small.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, text) + 16.0F * s;
         if (ox > statusEnd) {
            dl.addText(small, Math.round(12.0F * s), ox, ly + 3.5F * s, c(TEXT_FAINT), opening);
         }
      }
   }

   private void playerRow(ImDrawList dl, float x, float y, float w, float h, int color, float s, ImGuiManager ui) {
      boolean engine = color != this.match.playerColor();
      String name = engine ? (ChessNet.online() ? ChessNet.opponent() : ("Venti".equals(this.module.bot()) ? "Venti Engine" : this.module.bot()) + "  Lv " + this.module.level()) : "You";
      ImFont font = ui.moduleFont();
      float px = 14.0F * s;
      float cy = y + (h - px) * 0.5F;
      float dot = 9.0F * s;
      dl.addRectFilled(x, cy + 2.0F * s, x + dot, cy + 2.0F * s + dot, c(color == WHITE ? 0xFFF4F1EA : 0xFF2B2724), 2.0F * s);
      dl.addRect(x, cy + 2.0F * s, x + dot, cy + 2.0F * s + dot, c(0x80FFFFFF), 2.0F * s, 0, 1.0F);
      float tx = x + dot + 8.0F * s;
      String title = engine ? "" : this.module.title();
      if (!title.isEmpty()) {
         tx += this.titleTag(dl, tx, cy + px * 0.5F, title, s, ui) + 6.0F * s;
      }

      dl.addText(font, Math.round(px), tx, cy, c(TEXT), name);
      float nx = tx + 8.0F * s + font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, name);
      Game game = this.match.game();
      int tex = this.tex;
      float icon = 18.0F * s;
      float ix = nx;
      int enemy = color ^ 1;
      int[] order = {PAWN, KNIGHT, BISHOP, ROOK, QUEEN};
      for (int p : order) {
         int n = game.capturedBy(color, p);
         for (int i = 0; i < n; i++) {
            if (tex != 0) {
               dl.addImage(tex, ix, y + (h - icon) * 0.5F, ix + icon, y + (h + icon) * 0.5F, ChessPieces.u0(p), ChessPieces.v0(enemy), ChessPieces.u1(p), ChessPieces.v1(enemy));
            }

            ix += icon * 0.55F;
         }

         if (n > 0) {
            ix += icon * 0.4F;
         }
      }

      int diff = game.materialDiff() * (color == WHITE ? 1 : -1);
      if (diff > 0) {
         dl.addText(ui.smallFont(), Math.round(12.0F * s), ix + 4.0F * s, cy + 1.0F * s, c(TEXT_DIM), "+" + diff);
      }

      if (engine && this.match.thinking()) {
         String t = "thinking";
         int dots = (int)(System.currentTimeMillis() / 300L % 4L);
         t += ".".repeat(dots);
         float tw = ui.smallFont().calcTextSizeAX(12.0F * s, Float.MAX_VALUE, 0.0F, "thinking...");
         dl.addText(ui.smallFont(), Math.round(12.0F * s), x + w - tw, cy + 1.0F * s, c(TEXT_FAINT), t);
      }
   }

   private Game shownGame() {
      if (this.match.reviewing()) {
         return this.viewGame();
      }

      int hist = this.match.historyPly();
      return hist >= 0 ? this.gameAt(this.match.game().moves(), hist) : this.match.game();
   }

   private float titleTag(ImDrawList dl, float x, float cy, String title, float s, ImGuiManager ui) {
      ImFont font = ui.titleFont();
      float px = 11.5F * s;
      float tw = font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, title);
      float w = tw + 9.0F * s;
      float h = 16.0F * s;
      int col = title.startsWith("W") || title.startsWith("SW") ? 0xFFC2417A : 0xFFB33430;
      if ("SWGM".equals(title)) {
         dl.addRectFilledMultiColor(x, cy - h * 0.5F, x + w, cy + h * 0.5F, c(0xFFE0479A), c(0xFFF2B33D), c(0xFFF2B33D), c(0xFFE0479A));
         float t = (System.currentTimeMillis() % 1800L) / 1800.0F;
         float sx = x - h + (w + h * 2.0F) * t;
         dl.pushClipRect(x, cy - h * 0.5F, x + w, cy + h * 0.5F, true);
         dl.addQuadFilled(sx, cy - h * 0.5F, sx + h * 0.5F, cy - h * 0.5F, sx, cy + h * 0.5F, sx - h * 0.5F, cy + h * 0.5F, c(0x70FFFFFF));
         dl.popClipRect();
         dl.addRect(x, cy - h * 0.5F, x + w, cy + h * 0.5F, c(0xC0FFF1C2), 3.0F * s, 0, 1.0F);
      } else {
         dl.addRectFilled(x, cy - h * 0.5F, x + w, cy + h * 0.5F, c(col), 3.0F * s);
      }

      dl.addText(font, Math.round(px), x + (w - tw) * 0.5F, cy - px * 0.55F, c(0xFFFFFFFF), title);
      return w;
   }

   private void evalBar(ImDrawList dl, float x, float y, float w, float h, float s, ImGuiManager ui) {
      Game vg = this.shownGame();
      Game.Status st = vg.status();
      float frac;
      String label;
      int score;
      if (this.match.reviewing() && this.match.lineEvalReady(this.match.viewPly())) {
         score = this.match.lineEval(this.match.viewPly());
         if (Analysis.isMate(score)) {
            score = Integer.signum(score) * (Search.MATE - (3000 - Math.abs(score)) / 10);
         }
      } else {
         score = this.match.quickEval(vg.board());
      }

      if (st == Game.Status.WHITE_MATES || st == Game.Status.BLACK_RESIGNED) {
         frac = 1.0F;
         label = "1-0";
      } else if (st == Game.Status.BLACK_MATES || st == Game.Status.WHITE_RESIGNED) {
         frac = 0.0F;
         label = "0-1";
      } else if (st.over) {
         frac = 0.5F;
         label = "½";
      } else if (Math.abs(score) > Search.MATE - 200) {
         int plies = Search.MATE - Math.abs(score);
         frac = score > 0 ? 0.97F : 0.03F;
         label = "M" + Math.max(1, (plies + 1) / 2);
      } else {
         frac = (float)(1.0 / (1.0 + Math.exp(-score / 250.0)));
         frac = Math.max(0.03F, Math.min(0.97F, frac));
         label = String.format(java.util.Locale.ROOT, "%.1f", Math.abs(score) / 100.0);
      }

      float dt = Math.min(0.1F, ImGui.getIO().getDeltaTime());
      this.evalFrac += (frac - this.evalFrac) * Math.min(1.0F, dt * 12.0F);
      if (Math.abs(frac - this.evalFrac) < 0.001F) {
         this.evalFrac = frac;
      }

      float shown = this.evalFrac;
      dl.addRectFilled(x, y, x + w, y + h, c(0xFF3A3633), 3.0F * s);
      float whiteH = h * shown;
      if (!this.flipped) {
         dl.addRectFilled(x, y + h - whiteH, x + w, y + h, c(0xFFF1EEE6), 3.0F * s);
      } else {
         dl.addRectFilled(x, y, x + w, y + whiteH, c(0xFFF1EEE6), 3.0F * s);
      }

      ImFont small = ui.smallFont();
      float px = 9.5F * s;
      boolean whiteAhead = frac >= 0.5F;
      float tw = small.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, label);
      boolean atBottom = whiteAhead != this.flipped;
      float ty = atBottom ? y + h - px - 4.0F * s : y + 4.0F * s;
      dl.addText(small, Math.round(px), x + (w - tw) * 0.5F, ty, c(whiteAhead ? 0xFF2B2724 : 0xFFF1EEE6), label);
   }

   private int swatches(ImDrawList dl, float x, float cy, int current, float s) {
      float mx = ImGui.getMousePosX();
      float my = ImGui.getMousePosY();
      float r = 9.0F * s;
      int picked = -1;
      for (int i = 0; i < PEN_COLORS.length; i++) {
         float ccx = x + r + i * (r * 2.0F + 10.0F * s);
         boolean hover = !this.blockUi && Math.hypot(mx - ccx, my - cy) <= r + 3.0F * s;
         dl.addCircleFilled(ccx, cy, r, c(PEN_COLORS[i] | 0xFF000000), 24);
         if (i == current) {
            dl.addCircle(ccx, cy, r + 3.5F * s, c(0xFFFFFFFF), 28, 2.0F * s);
         } else if (hover) {
            dl.addCircle(ccx, cy, r + 3.0F * s, c(0x80FFFFFF), 28, 1.2F * s);
         }

         if (hover && ImGui.isMouseClicked(0) && !this.clickUsed) {
            this.clickUsed = true;
            picked = i;
         }
      }

      return picked;
   }

   private Annot annot() {
      return this.annots.computeIfAbsent(this.annotKey, k -> new Annot());
   }

   private void clearAnnot() {
      this.annots.remove(this.annotKey);
   }

   private float sqX(int sq) {
      int col = this.flipped ? 7 - (sq & 7) : sq & 7;
      return this.bx + col * this.cs;
   }

   private float sqY(int sq) {
      int row = this.flipped ? sq >> 3 : 7 - (sq >> 3);
      return this.by + row * this.cs;
   }

   private int squareAt(float mx, float my) {
      if (mx < this.bx || my < this.by || mx >= this.bx + this.cs * 8.0F || my >= this.by + this.cs * 8.0F) {
         return -1;
      }

      int col = (int)((mx - this.bx) / this.cs);
      int row = (int)((my - this.by) / this.cs);
      int f = this.flipped ? 7 - col : col;
      int r = this.flipped ? row : 7 - row;
      return r * 8 + f;
   }

   private void board(ImDrawList dl, float s, ImGuiManager ui) {
      Game game = this.match.game();
      boolean review = this.match.reviewing();
      if (review) {
         this.reviewKeys();
      } else {
         this.liveKeys();
      }

      int hist = review ? -1 : this.match.historyPly();
      Game shown = this.shownGame();
      Board b = shown.board();
      int[] colors = new int[64];
      int[] pieces;
      if (review || hist >= 0) {
         pieces = b.piece.clone();
         System.arraycopy(b.color, 0, colors, 0, 64);
      } else {
         pieces = this.match.displayPieces(colors);
      }

      this.annotKey = b.fen();
      this.input(game, shown, review, hist >= 0, pieces, colors);
      long nowMs = System.currentTimeMillis();
      this.shakeX = 0.0F;
      this.shakeY = 0.0F;
      if ("Arcade".equals(this.module.animation())) {
         for (ChessMatch.Burst burst : this.match.bursts()) {
            long age = nowMs - burst.start() - this.animMs();
            if ((burst.captured() != EMPTY || burst.check()) && age >= 0L && age < 170L) {
               float k = this.cs * 0.06F * (1.0F - age / 170.0F);
               this.shakeX = (float)Math.sin(nowMs * 0.09) * k;
               this.shakeY = (float)Math.cos(nowMs * 0.13) * k;
            }
         }
      }

      this.bx += this.shakeX;
      this.by += this.shakeY;
      if (!review && this.seenMoves != game.moves().size()) {
         this.seenMoves = game.moves().size();
         this.selected = this.selected >= 0 && colors[this.selected] == this.match.playerColor() ? this.selected : -1;
         this.listScroll = Float.MAX_VALUE;
      }

      int[] theme = {this.theme.light(), this.theme.dark()};
      float size = this.cs * 8.0F;
      float fr = 6.0F * s;
      for (int i = 6; i >= 1; i--) {
         float g = i * 2.5F * s;
         dl.addRectFilled(this.bx - fr - g, this.by - fr - g + 3.0F * s, this.bx + size + fr + g, this.by + size + fr + g + 3.0F * s, c((10 - i) << 24), 10.0F * s + g);
      }

      if (this.theme.darkBoard()) {
         for (int i = 4; i >= 1; i--) {
            dl.addRect(this.bx - fr - i * 2.0F, this.by - fr - i * 2.0F, this.bx + size + fr + i * 2.0F, this.by + size + fr + i * 2.0F, c(this.theme.frame() & 0x00FFFFFF | (28 << 24)), 10.0F * s + i * 2.0F, 0, 2.0F);
         }
      }

      dl.addRectFilled(this.bx - fr, this.by - fr, this.bx + size + fr, this.by + size + fr, c(this.theme.darkBoard() ? 0xFF0B0D14 : this.theme.frame()), 9.0F * s);
      dl.addRect(this.bx - fr, this.by - fr, this.bx + size + fr, this.by + size + fr, c(this.theme.darkBoard() ? this.theme.frame() : 0x30FFFFFF), 9.0F * s, 0, 1.0F);
      for (int sq = 0; sq < 64; sq++) {
         boolean light = ((sq & 7) + (sq >> 3)) % 2 == 1;
         float x = this.sqX(sq);
         float y = this.sqY(sq);
         int base = light ? theme[0] : theme[1];
         dl.addRectFilledMultiColor(x, y, x + this.cs, y + this.cs, c(shade(base, 1.04F)), c(shade(base, 1.04F)), c(shade(base, 0.95F)), c(shade(base, 0.95F)));
         if (this.theme.darkBoard()) {
            dl.addRect(x, y, x + this.cs, y + this.cs, c(this.theme.frame() & 0x00FFFFFF | (light ? 0x22000000 : 0x10000000)), 0.0F, 0, 1.0F);
         }
      }

      dl.addRect(this.bx, this.by, this.bx + size, this.by + size, c(0x30000000), 0.0F, 0, 1.0F);

      int last = review ? (this.match.viewPly() > 0 ? this.match.reviewMove(this.match.viewPly() - 1) : 0)
         : hist >= 0 ? (hist > 0 ? game.moves().get(hist - 1) : 0) : game.lastMove();
      if (last != 0) {
         this.fillSquare(dl, Board.from(last), this.theme.lastMove());
         this.fillSquare(dl, Board.to(last), this.theme.lastMove());
      }

      for (ChessMatch.Premove p : review || hist >= 0 ? List.<ChessMatch.Premove>of() : this.match.premoves()) {
         this.fillSquare(dl, p.from(), PREMOVE);
         this.fillSquare(dl, p.to(), PREMOVE);
      }

      if (this.selected >= 0) {
         this.fillSquare(dl, this.selected, this.theme.selected());
      }

      Annot an0 = this.annots.get(this.annotKey);
      if (an0 != null) {
         for (int sq = 0; sq < 64; sq++) {
            if (an0.marks[sq] != 0) {
               this.fillSquare(dl, sq, an0.marks[sq] & 0x00FFFFFF | 0xA8000000);
            }
         }
      }

      if (b.inCheck()) {
         this.checkGlow(dl, b.kingSquare(b.side));
      }

      if (this.module.coords()) {
         this.coordinates(dl, theme, s, ui);
      }

      int origin = this.dragging ? this.dragFrom : this.selected;
      if (origin >= 0 && this.module.legalDots() && pieces[origin] != EMPTY && hist < 0) {
         Game g = review ? shown : game;
         for (int sq = 0; sq < 64; sq++) {
            if (this.validTarget(g, review, pieces, colors, origin, sq)) {
               float cx = this.sqX(sq) + this.cs * 0.5F;
               float cy = this.sqY(sq) + this.cs * 0.5F;
               int hint = this.theme.darkBoard() ? this.theme.accent() & 0x00FFFFFF | 0x70000000 : HINT;
               if (pieces[sq] != EMPTY) {
                  dl.addCircle(cx, cy, this.cs * 0.455F, c(hint), 40, this.cs * 0.085F);
               } else {
                  dl.addCircleFilled(cx, cy, this.cs * 0.16F, c(hint), 28);
               }
            }
         }
      }

      float mx = ImGui.getMousePosX();
      float my = ImGui.getMousePosY();
      if (this.dragging) {
         int hover = this.squareAt(mx, my);
         if (hover >= 0) {
            float x = this.sqX(hover);
            float y = this.sqY(hover);
            dl.addRect(x + 1.0F, y + 1.0F, x + this.cs - 1.0F, y + this.cs - 1.0F, c(0xB0FFFFFF), 0.0F, 0, Math.max(2.0F, this.cs * 0.05F));
         }
      }

      int tex = this.tex;
      long now = System.currentTimeMillis();
      List<ChessMatch.Anim> anims = this.module.animate() ? this.match.anims() : List.of();
      String style = this.module.animation();
      long dur = this.animMs();
      if (this.module.animate()) {
         this.effectsBelow(dl, tex, now, dur, style);
      }

      for (int sq = 0; sq < 64; sq++) {
         if (pieces[sq] == EMPTY || this.dragging && sq == this.dragFrom) {
            continue;
         }

         float x = this.sqX(sq);
         float y = this.sqY(sq);
         float sx = 1.0F;
         float sy = 1.0F;
         for (ChessMatch.Anim a : anims) {
            if (a.to() != sq) {
               continue;
            }

            long age = now - a.start();
            float fx = this.sqX(a.from());
            float fy = this.sqY(a.from());
            if (age < dur) {
               float t = age / (float)dur;
               if ("Playful".equals(style)) {
                  float c1 = 1.70158F;
                  float u = t - 1.0F;
                  float e = 1.0F + (c1 + 1.0F) * u * u * u + c1 * u * u;
                  float dist = (float)Math.hypot(x - fx, y - fy) / this.cs;
                  float hop = (float)Math.sin(Math.PI * t) * this.cs * Math.min(0.45F, 0.12F + dist * 0.06F);
                  float grow = 1.0F + 0.16F * (float)Math.sin(Math.PI * t);
                  x = fx + (x - fx) * e;
                  y = fy + (y - fy) * e - hop;
                  sx = grow;
                  sy = grow;
               } else if ("Arcade".equals(style)) {
                  float e = t * t;
                  for (int k = 4; k >= 1; k--) {
                     float te = Math.max(0.0F, t - k * 0.09F);
                     float ee = te * te;
                     int alpha = 150 - k * 32;
                     this.pieceTinted(dl, tex, pieces[sq], colors[sq], fx + (x - fx) * ee, fy + (y - fy) * ee, this.cs, this.cs, alpha << 24 | 0xFFFFFF);
                  }

                  x = fx + (x - fx) * e;
                  y = fy + (y - fy) * e;
               } else {
                  float e = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
                  x = fx + (x - fx) * e;
                  y = fy + (y - fy) * e;
               }
            } else if ("Playful".equals(style) && age < dur + 220L) {
               float t = (age - dur) / 220.0F;
               float wob = (float)(Math.sin(t * Math.PI * 2.0) * Math.exp(-t * 3.0)) * 0.13F;
               sx = 1.0F + wob;
               sy = 1.0F - wob;
            } else if ("Arcade".equals(style) && age < dur + 110L) {
               float t = (age - dur) / 110.0F;
               sx = 1.0F + 0.1F * (1.0F - t);
               sy = 1.0F - 0.1F * (1.0F - t);
            }
         }

         float w0 = this.cs * sx;
         float h0 = this.cs * sy;
         this.pieceTinted(dl, tex, pieces[sq], colors[sq], x + (this.cs - w0) * 0.5F, y + this.cs - h0 - (this.cs - this.cs * sy) * 0.0F, w0, h0, 0xFFFFFFFF);
      }

      if (this.module.animate()) {
         this.effectsAbove(dl, now, dur, style, s, ui);
      }

      if (review) {
         this.reviewOverlay(dl, s, ui);
      }

      if (an0 != null) {
         for (int[] a : an0.arrows) {
            this.arrow(dl, a[0], a[1], a[2], PEN_SIZES[a[3]]);
         }
      }

      int hint = review || hist >= 0 ? 0 : this.match.hint();
      if (hint != 0) {
         this.arrow(dl, Board.from(hint), Board.to(hint), 0xB84A90E2);
      }

      if (this.arrowFrom >= 0 && ImGui.isMouseDown(1)) {
         int to = this.squareAt(mx, my);
         if (to >= 0 && to != this.arrowFrom) {
            this.arrow(dl, this.arrowFrom, to, PEN_COLORS[this.module.arrowColor()] & 0x00FFFFFF | 0x80000000, PEN_SIZES[this.module.arrowSize()]);
         }
      }

      if (this.dragging && this.dragFrom >= 0 && pieces[this.dragFrom] != EMPTY) {
         float ds = this.cs * 1.08F;
         this.piece(dl, tex, pieces[this.dragFrom], colors[this.dragFrom], mx - ds * 0.5F, my - ds * 0.5F, ds);
      }

      if (this.promoTo >= 0) {
         this.promotionPicker(dl, tex, s);
      }

      Game.Status status = game.status();
      if (this.confirm != null) {
         this.confirmCard(dl, s, ui);
      } else if (status.over && !this.dragging && !review && hist < 0) {
         this.gameOver(dl, status, s, ui);
      }

      this.bx -= this.shakeX;
      this.by -= this.shakeY;
   }

   private long animMs() {
      return switch (this.module.animation()) {
         case "Playful" -> 330L;
         case "Arcade" -> 190L;
         default -> ANIM_MS;
      };
   }

   private static float hash(int a, int b) {
      int h = a * 374761393 + b * 668265263;
      h = (h ^ h >>> 13) * 1274126177;
      return ((h ^ h >>> 16) & 0xFFFF) / 65535.0F;
   }

   private void effectsBelow(ImDrawList dl, int tex, long now, long dur, String style) {
      for (ChessMatch.Burst burst : this.match.bursts()) {
         long age = now - burst.start() - dur;
         if (age < 0L) {
            if (burst.captured() != EMPTY && !"Smooth".equals(style)) {
               float x = this.sqX(burst.square());
               float y = this.sqY(burst.square());
               this.pieceTinted(dl, tex, burst.captured(), burst.color() ^ 1, x, y, this.cs, this.cs, 0xFFFFFFFF);
            }

            continue;
         }

         float x = this.sqX(burst.square());
         float y = this.sqY(burst.square());
         if ("Arcade".equals(style) && age < 160L) {
            int a = (int)(140 * (1.0F - age / 160.0F));
            dl.addRectFilled(x, y, x + this.cs, y + this.cs, c(a << 24 | (burst.captured() != EMPTY ? 0xFFE15A : 0xFFFFFF)));
         } else if ("Playful".equals(style) && age < 380L) {
            float t = age / 380.0F;
            float r = this.cs * (0.3F + 0.5F * t);
            int a = (int)(110 * (1.0F - t));
            dl.addCircle(x + this.cs * 0.5F, y + this.cs * 0.62F, r, c(a << 24 | 0xFFFFFF), 40, this.cs * 0.06F * (1.0F - t) + 1.0F);
         }

         if (burst.captured() != EMPTY && "Playful".equals(style) && age < 220L) {
            float t = age / 220.0F;
            float k = 1.0F - t * t;
            float sz = this.cs * k;
            this.pieceTinted(dl, tex, burst.captured(), burst.color() ^ 1, x + (this.cs - sz) * 0.5F, y + (this.cs - sz) * 0.5F - this.cs * 0.3F * t, sz, sz, (int)(255 * k) << 24 | 0xFFFFFF);
         }
      }
   }

   private void effectsAbove(ImDrawList dl, long now, long dur, String style, float s, ImGuiManager ui) {
      if ("Smooth".equals(style)) {
         return;
      }

      int[] playful = {0xFFFF8FB1, 0xFFFFD166, 0xFF8FE3CF, 0xFF9DB7FF, 0xFFC9A7FF};
      int[] arcade = {0xFFFFE15A, 0xFFFF5A5A, 0xFF5AF0FF, 0xFFFFFFFF};
      for (ChessMatch.Burst burst : this.match.bursts()) {
         long age = now - burst.start() - dur;
         if (age < 0L || burst.captured() == EMPTY && !burst.check()) {
            continue;
         }

         float cx = this.sqX(burst.square()) + this.cs * 0.5F;
         float cy = this.sqY(burst.square()) + this.cs * 0.5F;
         float life = "Arcade".equals(style) ? 520.0F : 750.0F;
         if (age > life) {
            continue;
         }

         float t = age / 1000.0F;
         float fade = 1.0F - age / life;
         int count = burst.captured() != EMPTY ? ("Arcade".equals(style) ? 18 : 16) : 8;
         int seed = burst.square() * 131 + (int)(burst.start() & 0xFFFF);
         for (int k = 0; k < count; k++) {
            float ang = (float)(hash(seed, k) * Math.PI * 2.0);
            float speed = this.cs * (1.6F + hash(seed + 7, k) * 2.6F);
            float px = cx + (float)Math.cos(ang) * speed * t;
            float py = cy + (float)Math.sin(ang) * speed * t + this.cs * 6.0F * t * t - this.cs * 1.2F * t;
            if ("Arcade".equals(style)) {
               int col = arcade[k % arcade.length];
               float q = this.cs * 0.075F * (0.6F + fade * 0.6F);
               dl.addRectFilled(Math.round(px - q), Math.round(py - q), Math.round(px + q), Math.round(py + q), c((int)(255 * fade) << 24 | col & 0xFFFFFF));
            } else {
               int col = playful[k % playful.length];
               float r = this.cs * (0.035F + hash(seed + 3, k) * 0.04F);
               dl.addCircleFilled(px, py, r, c((int)(235 * fade) << 24 | col & 0xFFFFFF), 12);
            }
         }

         if ("Arcade".equals(style) && burst.captured() != EMPTY) {
            int[] value = {1, 3, 3, 5, 9, 0};
            String pop = "+" + value[burst.captured()];
            ImFont big = ui.titleFont();
            float px = this.cs * 0.42F;
            float tw = big.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, pop);
            float ty = cy - this.cs * 0.5F - this.cs * 0.9F * Math.min(1.0F, age / 400.0F);
            dl.addText(big, Math.round(px), cx - tw * 0.5F + 2.0F, ty + 2.0F, c((int)(200 * fade) << 24), pop);
            dl.addText(big, Math.round(px), cx - tw * 0.5F, ty, c((int)(255 * fade) << 24 | 0xFFE15A), pop);
         }
      }
   }

   private Game viewGame() {
      return this.gameAt(this.match.line(), this.match.viewPly());
   }

   private int cachedSize = -1;
   private int cachedLast;

   private Game gameAt(List<Integer> moves, int target) {
      int ply = Math.max(0, Math.min(target, moves.size()));
      int lastMove = ply > 0 ? moves.get(ply - 1) : 0;
      if (this.viewGame == null || this.viewGamePly != ply || this.viewGameMoves != moves || this.cachedSize != moves.size() || this.cachedLast != lastMove) {
         Game g = new Game();
         for (int i = 0; i < ply; i++) {
            g.play(moves.get(i));
         }

         this.viewGame = g;
         this.viewGamePly = ply;
         this.viewGameMoves = moves;
         this.cachedSize = moves.size();
         this.cachedLast = lastMove;
      }

      return this.viewGame;
   }

   private void stepAnim(Board vb, int m) {
      if (!this.module.animate()) {
         return;
      }

      int from = Board.from(m);
      int to = Board.to(m);
      long now = System.currentTimeMillis();
      int captured = (Board.flags(m) & FLAG_CAPTURE) != 0 ? ((Board.flags(m) & FLAG_EP) != 0 ? PAWN : vb.piece[to]) : EMPTY;
      this.match.anims().add(new ChessMatch.Anim(vb.piece[from], vb.color[from], from, to, now));
      if ((Board.flags(m) & FLAG_CASTLE) != 0) {
         this.match.anims().add(new ChessMatch.Anim(ROOK, vb.color[from], to > from ? from + 3 : from - 4, to > from ? from + 1 : from - 1, now));
      }

      this.match.bursts().add(new ChessMatch.Burst(to, Board.promo(m) != 0 ? Board.promo(m) : vb.piece[from], vb.color[from], captured, false, now));
   }

   private void step(int ply) {
      int cur = this.match.viewPly();
      List<Integer> moves = this.match.line();
      this.selected = -1;
      this.promoTo = -1;
      if (ply == cur + 1 && ply <= moves.size()) {
         this.stepAnim(this.viewGame().board(), moves.get(cur));
      } else {
         this.match.anims().clear();
         this.match.bursts().clear();
      }

      this.match.setViewPly(ply);
   }

   private void historyStep(int ply) {
      Game game = this.match.game();
      int n = game.moves().size();
      if (n == 0) {
         return;
      }

      int cur = this.match.historyPly() < 0 ? n : this.match.historyPly();
      int target = Math.max(0, Math.min(n, ply));
      if (target == cur) {
         return;
      }

      this.selected = -1;
      this.dragging = false;
      this.dragFrom = -1;
      this.match.anims().clear();
      this.match.bursts().clear();
      if (target == cur + 1) {
         int m = game.moves().get(cur);
         this.stepAnim(this.gameAt(game.moves(), cur).board(), m);
         ChessSounds.play((Board.flags(m) & FLAG_CAPTURE) != 0 ? ChessSounds.Kind.CAPTURE : ChessSounds.Kind.MOVE);
      } else {
         ChessSounds.play(ChessSounds.Kind.MOVE);
      }

      this.match.setHistoryPly(target);
   }

   private boolean keysFree() {
      return !this.customizing && this.confirm == null && !ImGui.getIO().getWantTextInput();
   }

   private void liveKeys() {
      if (!this.keysFree()) {
         return;
      }

      int n = this.match.game().moves().size();
      int cur = this.match.historyPly() < 0 ? n : this.match.historyPly();
      if (ImGui.isKeyPressed(ImGuiKey.LeftArrow)) {
         this.historyStep(cur - 1);
      } else if (ImGui.isKeyPressed(ImGuiKey.RightArrow)) {
         this.historyStep(cur + 1);
      } else if (ImGui.isKeyPressed(ImGuiKey.Home) || ImGui.isKeyPressed(ImGuiKey.UpArrow)) {
         this.historyStep(0);
      } else if (ImGui.isKeyPressed(ImGuiKey.End) || ImGui.isKeyPressed(ImGuiKey.DownArrow)) {
         this.historyStep(n);
      }
   }

   private void reviewKeys() {
      if (!this.keysFree()) {
         return;
      }

      int ply = this.match.viewPly();
      if (ImGui.isKeyPressed(ImGuiKey.RightArrow)) {
         this.step(ply + 1);
      } else if (ImGui.isKeyPressed(ImGuiKey.LeftArrow)) {
         this.step(ply - 1);
      } else if (ImGui.isKeyPressed(ImGuiKey.Home) || ImGui.isKeyPressed(ImGuiKey.UpArrow)) {
         this.step(0);
      } else if (ImGui.isKeyPressed(ImGuiKey.End) || ImGui.isKeyPressed(ImGuiKey.DownArrow)) {
         this.step(this.match.line().size());
      }
   }

   private void reviewOverlay(ImDrawList dl, float s, ImGuiManager ui) {
      int ply = this.match.viewPly();
      Analysis.MoveReview r = ply > 0 ? this.match.lineReview(ply - 1) : null;
      if (r == null) {
         return;
      }

      boolean showBest = r.best() != 0 && r.best() != r.played() && r.label().ordinal() >= Analysis.Label.EXCELLENT.ordinal() && r.label() != Analysis.Label.FORCED;
      if (showBest) {
         this.arrow(dl, Board.from(r.best()), Board.to(r.best()), 0xB070C048);
      }

      int to = Board.to(r.played());
      float rad = this.cs * 0.25F;
      float cx = Math.min(this.sqX(to) + this.cs - rad * 0.35F, this.bx + this.cs * 8.0F - rad - 1.0F);
      float cy = Math.max(this.sqY(to) + rad * 0.35F, this.by + rad + 1.0F);
      long age = System.currentTimeMillis() - this.badgeAt(ply);
      boolean fx = this.module.animate();
      if (fx && r.label() == Analysis.Label.TRICKY) {
         this.trickyFx(dl, to, age);
      }

      if (fx && r.label() == Analysis.Label.BRILLIANT && age < BRILLIANT_MS) {
         this.brilliantFx(dl, to, age, cx, cy, rad, s, ui);
         if (age < BRILLIANT_LAND) {
            return;
         }

         age -= BRILLIANT_LAND;
      }

      float pop = age < 0L ? 0.0F : age < 260L ? 0.6F + 0.4F * (float)Math.sin(Math.min(1.0F, age / 260.0F) * Math.PI * 0.5) + 0.12F * (float)Math.sin(age / 260.0F * Math.PI) : 1.0F;
      if (pop <= 0.0F) {
         return;
      }

      this.badge(dl, r.label(), cx, cy, rad * pop, ui, true);
   }

   private static final long BRILLIANT_MS = 1900L;
   private static final long BRILLIANT_LAND = 1050L;

   private void badge(ImDrawList dl, Analysis.Label label, float cx, float cy, float r, ImGuiManager ui, boolean shadow) {
      if (shadow) {
         dl.addCircleFilled(cx + r * 0.08F, cy + r * 0.14F, r, c(0x60000000), 32);
      }

      dl.addCircleFilled(cx, cy, r, c(label.color), 32);
      if (shadow) {
         dl.addCircle(cx, cy, r, c(0xD0FFFFFF), 32, Math.max(1.0F, r * 0.1F));
      }

      this.glyph(dl, label, cx, cy, r, ui);
   }

   private void glyph(ImDrawList dl, Analysis.Label label, float cx, float cy, float r, ImGuiManager ui) {
      int w = c(0xFFFFFFFF);
      switch (label) {
         case BEST -> {
            float outer = r * 0.68F;
            float inner = outer * 0.43F;
            float[] px = new float[10];
            float[] py = new float[10];
            for (int i = 0; i < 10; i++) {
               double a = -Math.PI / 2.0 + i * Math.PI / 5.0;
               float rr = i % 2 == 0 ? outer : inner;
               px[i] = cx + (float)Math.cos(a) * rr;
               py[i] = cy + r * 0.04F + (float)Math.sin(a) * rr;
            }

            for (int i = 0; i < 10; i++) {
               int j = (i + 1) % 10;
               dl.addTriangleFilled(cx, cy + r * 0.04F, px[i], py[i], px[j], py[j], w);
            }
         }
         case GOOD, EXCELLENT -> {
            float t = r * 0.2F;
            float ax = cx - r * 0.42F;
            float ay = cy + r * 0.02F;
            float bx0 = cx - r * 0.12F;
            float by0 = cy + r * 0.32F;
            float ex = cx + r * 0.44F;
            float ey = cy - r * 0.32F;
            dl.addLine(ax, ay, bx0, by0, w, t);
            dl.addLine(bx0, by0, ex, ey, w, t);
            dl.addCircleFilled(bx0, by0, t * 0.5F, w, 12);
            dl.addCircleFilled(ax, ay, t * 0.5F, w, 12);
            dl.addCircleFilled(ex, ey, t * 0.5F, w, 12);
         }
         case BOOK -> {
            float top = cy - r * 0.36F;
            float bot = cy + r * 0.38F;
            float sag = r * 0.1F;
            float g = r * 0.05F;
            dl.addQuadFilled(cx - r * 0.56F, top, cx - g, top + sag, cx - g, bot, cx - r * 0.56F, bot - sag, w);
            dl.addQuadFilled(cx + g, top + sag, cx + r * 0.56F, top, cx + r * 0.56F, bot - sag, cx + g, bot, w);
            int line = c(label.color);
            for (int k = 1; k <= 3; k++) {
               float ly = top + sag + k * r * 0.15F;
               dl.addLine(cx - r * 0.45F, ly - sag * 0.6F, cx - r * 0.12F, ly, line, Math.max(1.0F, r * 0.05F));
               dl.addLine(cx + r * 0.12F, ly, cx + r * 0.45F, ly - sag * 0.6F, line, Math.max(1.0F, r * 0.05F));
            }
         }
         case BRILLIANT -> {
            this.bang(dl, cx - r * 0.2F, cy, r, w);
            this.bang(dl, cx + r * 0.2F, cy, r, w);
         }
         case GREAT -> this.bang(dl, cx, cy, r, w);
         case MISS -> {
            float k = r * 0.34F;
            dl.addLine(cx - k, cy - k, cx + k, cy + k, w, r * 0.22F);
            dl.addLine(cx - k, cy + k, cx + k, cy - k, w, r * 0.22F);
         }
         case FORCED -> {
            float t = r * 0.2F;
            dl.addLine(cx - r * 0.45F, cy, cx + r * 0.05F, cy, w, t);
            dl.addTriangleFilled(cx + r * 0.5F, cy, cx + r * 0.02F, cy - r * 0.36F, cx + r * 0.02F, cy + r * 0.36F, w);
         }
         case TRICKY -> {
            float q = r * 0.17F;
            float gap = r * 0.06F;
            float start = -(q * 3.0F + gap * 2.0F) * 0.5F;
            for (int gx = 0; gx < 3; gx++) {
               for (int gy = 0; gy < 3; gy++) {
                  float x0 = cx + start + gx * (q + gap);
                  float y0 = cy + start + gy * (q + gap);
                  dl.addRectFilled(x0, y0, x0 + q, y0 + q, gx == 1 && gy == 1 ? w : c(0xC8FFFFFF), q * 0.25F);
               }
            }
         }
         default -> {
            ImFont font = ui.titleFont();
            String sym = label.symbol;
            float px = r * (sym.length() > 1 ? 1.12F : 1.4F);
            float tw = font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, sym);
            float tx = cx - tw * 0.5F;
            float ty = cy - px * 0.5F;
            float o = Math.max(0.5F, r * 0.035F);
            dl.addText(font, Math.round(px), tx - o, ty, w, sym);
            dl.addText(font, Math.round(px), tx + o, ty, w, sym);
         }
      }
   }

   private void bang(ImDrawList dl, float x, float cy, float r, int col) {
      float bw = r * 0.2F;
      dl.addRectFilled(x - bw * 0.5F, cy - r * 0.52F, x + bw * 0.5F, cy + r * 0.14F, col, bw * 0.5F);
      dl.addCircleFilled(x, cy + r * 0.38F, bw * 0.62F, col, 14);
   }

   private void trickyFx(ImDrawList dl, int to, long age) {
      if (age < 0L || age > 1300L) {
         return;
      }

      float t = age / 1300.0F;
      float pulse = (float)Math.abs(Math.sin(t * Math.PI * 2.0)) * (1.0F - t);
      int f0 = Math.max(0, (to & 7) - 1);
      int f1 = Math.min(7, (to & 7) + 1);
      int r0 = Math.max(0, (to >> 3) - 1);
      int r1 = Math.min(7, (to >> 3) + 1);
      float minX = Float.MAX_VALUE;
      float minY = Float.MAX_VALUE;
      float maxX = -Float.MAX_VALUE;
      float maxY = -Float.MAX_VALUE;
      for (int f = f0; f <= f1; f++) {
         for (int rk = r0; rk <= r1; rk++) {
            int sq = rk * 8 + f;
            float x = this.sqX(sq);
            float y = this.sqY(sq);
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            maxX = Math.max(maxX, x + this.cs);
            maxY = Math.max(maxY, y + this.cs);
            int a = (int)((sq == to ? 150 : 95) * pulse);
            dl.addRectFilled(x, y, x + this.cs, y + this.cs, c(a << 24 | 0xB46CE0));
         }
      }

      int edge = (int)(230 * pulse);
      dl.addRect(minX, minY, maxX, maxY, c(edge << 24 | 0xD9A6FF), 0.0F, 0, Math.max(2.0F, this.cs * 0.05F));
   }

   private void brilliantFx(ImDrawList dl, int to, long age, float badgeX, float badgeY, float badgeR, float s, ImGuiManager ui) {
      float size = this.cs * 8.0F;
      float sx = this.sqX(to) + this.cs * 0.5F;
      float sy = this.sqY(to) + this.cs * 0.5F;
      int teal = 0x22C3B5;
      dl.pushClipRect(this.bx, this.by, this.bx + size, this.by + size, true);
      if (age < 650L) {
         int a = (int)(95 * (1.0F - age / 650.0F));
         dl.addRectFilled(this.bx, this.by, this.bx + size, this.by + size, c(a << 24 | teal));
      }

      float rayLife = 1500.0F;
      if (age < rayLife) {
         float t = age / rayLife;
         float grow = 1.0F - (1.0F - Math.min(1.0F, t * 2.5F)) * (1.0F - Math.min(1.0F, t * 2.5F));
         float fade = t < 0.6F ? 1.0F : 1.0F - (t - 0.6F) / 0.4F;
         float len = this.cs * 6.0F * grow;
         double spin = age * 0.0011;
         for (int i = 0; i < 14; i++) {
            double a0 = spin + i * Math.PI * 2.0 / 14.0;
            double half = 0.075;
            int a = (int)((i % 2 == 0 ? 80 : 45) * fade);
            dl.addTriangleFilled(sx, sy, sx + (float)Math.cos(a0 - half) * len, sy + (float)Math.sin(a0 - half) * len,
               sx + (float)Math.cos(a0 + half) * len, sy + (float)Math.sin(a0 + half) * len, c(a << 24 | 0xBFFFF6));
         }
      }

      for (int k = 0; k < 3; k++) {
         long ra = age - k * 140L;
         if (ra >= 0L && ra < 700L) {
            float t = ra / 700.0F;
            float rr = this.cs * (0.4F + 3.2F * (1.0F - (1.0F - t) * (1.0F - t)));
            int a = (int)(210 * (1.0F - t));
            dl.addCircle(sx, sy, rr, c(a << 24 | (k == 1 ? 0xFFFFFF : 0x5FF2E3)), 64, this.cs * 0.09F * (1.0F - t) + 1.0F);
         }
      }

      int seed = to * 977 + 41;
      for (int k = 0; k < 28; k++) {
         float life = 900.0F + hash(seed, k) * 600.0F;
         if (age > life) {
            continue;
         }

         float t = age / life;
         double ang = hash(seed + 5, k) * Math.PI * 2.0;
         float dist = this.cs * (1.2F + hash(seed + 9, k) * 3.4F) * (1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t));
         float px = sx + (float)Math.cos(ang) * dist;
         float py = sy + (float)Math.sin(ang) * dist + this.cs * 0.8F * t * t;
         float q = this.cs * (0.05F + hash(seed + 13, k) * 0.06F) * (1.0F - t * 0.6F);
         float tw = 0.6F + 0.4F * (float)Math.sin(age * 0.03 + k);
         int a = (int)(255 * (1.0F - t) * tw);
         int col = k % 3 == 0 ? 0xFFFFFF : k % 3 == 1 ? 0x5FF2E3 : 0x22C3B5;
         dl.addQuadFilled(px, py - q * 1.6F, px + q, py, px, py + q * 1.6F, px - q, py, c(a << 24 | col));
      }

      dl.popClipRect();
      float cx = this.bx + size * 0.5F;
      float cy = this.by + size * 0.46F;
      float big = this.cs * 1.05F;
      float r;
      float x;
      float y;
      if (age < 380L) {
         float t = age / 380.0F;
         float c1 = 1.9F;
         float u = t - 1.0F;
         float e = 1.0F + (c1 + 1.0F) * u * u * u + c1 * u * u;
         r = big * e;
         x = sx + (cx - sx) * Math.min(1.0F, t * 1.4F);
         y = sy + (cy - sy) * Math.min(1.0F, t * 1.4F);
      } else if (age < 760L) {
         r = big * (1.0F + 0.04F * (float)Math.sin((age - 380L) * 0.02));
         x = cx;
         y = cy;
      } else if (age < BRILLIANT_LAND) {
         float t = (age - 760L) / (float)(BRILLIANT_LAND - 760L);
         float e = t * t * (3.0F - 2.0F * t);
         r = big + (badgeR - big) * e;
         x = cx + (badgeX - cx) * e;
         y = cy + (badgeY - cy) * e;
      } else {
         return;
      }

      if (age < 900L) {
         dl.addCircleFilled(x, y, r * 1.45F, c((int)(60 * Math.min(1.0F, age / 200.0F)) << 24 | teal), 48);
      }

      this.badge(dl, Analysis.Label.BRILLIANT, x, y, Math.max(1.0F, r), ui, true);
      if (age > 120L && age < 800L) {
         float ta = Math.min(1.0F, (age - 120L) / 160.0F) * (age > 640L ? 1.0F - (age - 640L) / 160.0F : 1.0F);
         ImFont font = ui.titleFont();
         float px = Math.max(14.0F * s, this.cs * 0.42F);
         String word = "Brilliant!";
         float tw = font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, word);
         float ty = cy + big + this.cs * 0.25F + (1.0F - ta) * this.cs * 0.2F;
         dl.addText(font, Math.round(px), cx - tw * 0.5F + 2.0F, ty + 2.0F, c((int)(170 * ta) << 24), word);
         dl.addText(font, Math.round(px), cx - tw * 0.5F, ty, c((int)(255 * ta) << 24 | 0x5FF2E3), word);
      }
   }

   private int badgePly = -1;
   private long badgeTime;
   private List<Integer> badgeLine;

   private long badgeAt(int ply) {
      boolean ready = this.match.lineReview(ply - 1) != null;
      List<Integer> line = this.match.line();
      if (ply != this.badgePly || line != this.badgeLine || !ready) {
         this.badgePly = ready ? ply : -1;
         this.badgeLine = line;
         this.badgeTime = System.currentTimeMillis() + this.animMs();
      }

      return this.badgeTime;
   }

   private void pieceTinted(ImDrawList dl, int tex, int piece, int color, float x, float y, float w, float h, int argb) {
      if (tex == 0) {
         this.piece(dl, tex, piece, color, x, y, w);
         return;
      }

      dl.addImage(tex, x, y, x + w, y + h, ChessPieces.u0(piece), ChessPieces.v0(color), ChessPieces.u1(piece), ChessPieces.v1(color), c(argb));
   }

   private void piece(ImDrawList dl, int tex, int piece, int color, float x, float y, float size) {
      if (tex == 0) {
         ImFont font = ImGuiManager.getInstance().titleFont();
         String l = String.valueOf("PNBRQK".charAt(piece));
         dl.addText(font, Math.round(size * 0.6F), x + size * 0.3F, y + size * 0.18F, c(color == WHITE ? 0xFFFFFFFF : 0xFF000000), l);
         return;
      }

      dl.addImage(tex, x, y, x + size, y + size, ChessPieces.u0(piece), ChessPieces.v0(color), ChessPieces.u1(piece), ChessPieces.v1(color));
   }

   private void fillSquare(ImDrawList dl, int sq, int argb) {
      float x = this.sqX(sq);
      float y = this.sqY(sq);
      dl.addRectFilled(x, y, x + this.cs, y + this.cs, c(argb));
   }

   private void checkGlow(ImDrawList dl, int sq) {
      float x = this.sqX(sq);
      float y = this.sqY(sq);
      float cx = x + this.cs * 0.5F;
      float cy = y + this.cs * 0.5F;
      dl.pushClipRect(x, y, x + this.cs, y + this.cs, true);
      for (int i = 0; i < 9; i++) {
         float r = this.cs * (0.78F - i * 0.07F);
         int alpha = 22 + i * 6;
         dl.addCircleFilled(cx, cy, r, c(alpha << 24 | 0xF0262A), 40);
      }

      dl.popClipRect();
   }

   private void coordinates(ImDrawList dl, int[] theme, float s, ImGuiManager ui) {
      ImFont font = ui.smallFont();
      float px = Math.max(9.0F, this.cs * 0.17F);
      for (int i = 0; i < 8; i++) {
         int f = this.flipped ? 7 - i : i;
         int bottomSq = (this.flipped ? 7 : 0) * 8 + f;
         boolean light = ((bottomSq & 7) + (bottomSq >> 3)) % 2 == 1;
         float x = this.sqX(bottomSq);
         float y = this.sqY(bottomSq);
         String file = String.valueOf((char)('a' + f));
         float tw = font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, file);
         dl.addText(font, Math.round(px), x + this.cs - tw - 3.0F * s, y + this.cs - px - 2.0F * s, c(light ? theme[1] : theme[0]), file);
         int r = this.flipped ? i : 7 - i;
         int leftSq = r * 8 + (this.flipped ? 7 : 0);
         boolean lightL = ((leftSq & 7) + (leftSq >> 3)) % 2 == 1;
         dl.addText(font, Math.round(px), this.sqX(leftSq) + 3.0F * s, this.sqY(leftSq) + 2.0F * s, c(lightL ? theme[1] : theme[0]), String.valueOf((char)('1' + r)));
      }
   }

   private void arrow(ImDrawList dl, int from, int to, int argb) {
      this.arrow(dl, from, to, argb, 0.2F);
   }

   private void arrow(ImDrawList dl, int from, int to, int argb, float thick) {
      float x0 = this.sqX(from) + this.cs * 0.5F;
      float y0 = this.sqY(from) + this.cs * 0.5F;
      float x1 = this.sqX(to) + this.cs * 0.5F;
      float y1 = this.sqY(to) + this.cs * 0.5F;
      float th = this.cs * thick;
      int col = c(argb);
      int df = Math.abs((to & 7) - (from & 7));
      int dr = Math.abs((to >> 3) - (from >> 3));
      if (df == 1 && dr == 2 || df == 2 && dr == 1) {
         float kx;
         float ky;
         if (dr == 2) {
            kx = x0;
            ky = y1;
         } else {
            kx = x1;
            ky = y0;
         }

         float dx = kx - x0;
         float dy = ky - y0;
         float len = (float)Math.sqrt(dx * dx + dy * dy);
         float sx = x0 + dx / len * this.cs * 0.25F;
         float sy = y0 + dy / len * this.cs * 0.25F;
         dl.addLine(sx, sy, kx + dx / len * th * 0.5F, ky + dy / len * th * 0.5F, col, th);
         this.arrowHead(dl, kx, ky, x1, y1, th, col);
         return;
      }

      float dx = x1 - x0;
      float dy = y1 - y0;
      float len = (float)Math.sqrt(dx * dx + dy * dy);
      float sx = x0 + dx / len * this.cs * 0.25F;
      float sy = y0 + dy / len * this.cs * 0.25F;
      this.arrowHead(dl, sx, sy, x1, y1, th, col);
   }

   private void arrowHead(ImDrawList dl, float sx, float sy, float x1, float y1, float th, int col) {
      float dx = x1 - sx;
      float dy = y1 - sy;
      float len = (float)Math.sqrt(dx * dx + dy * dy);
      if (len < 1.0F) {
         return;
      }

      float ux = dx / len;
      float uy = dy / len;
      float head = th * 2.2F;
      float hw = th * 1.25F;
      float tipX = x1 - ux * this.cs * 0.12F;
      float tipY = y1 - uy * this.cs * 0.12F;
      float baseX = tipX - ux * head;
      float baseY = tipY - uy * head;
      dl.addLine(sx, sy, baseX + ux * 1.0F, baseY + uy * 1.0F, col, th);
      dl.addTriangleFilled(tipX, tipY, baseX - uy * hw, baseY + ux * hw, baseX + uy * hw, baseY - ux * hw, col);
   }

   private void promotionPicker(ImDrawList dl, int tex, float s) {
      int color = this.promoColor;
      int[] order = {QUEEN, KNIGHT, ROOK, BISHOP};
      float x = this.sqX(this.promoTo);
      float y0 = this.sqY(this.promoTo);
      boolean down = y0 < this.by + this.cs * 4.0F;
      float top = down ? y0 : y0 - this.cs * 3.0F;
      dl.addRectFilled(this.bx, this.by, this.bx + this.cs * 8.0F, this.by + this.cs * 8.0F, c(0x60000000));
      dl.addRectFilled(x - 2.0F * s, top - 2.0F * s, x + this.cs + 2.0F * s, top + this.cs * 4.0F + 2.0F * s, c(0x50000000), 6.0F * s);
      dl.addRectFilled(x, top, x + this.cs, top + this.cs * 4.0F, c(0xFFF7F5F0), 4.0F * s);
      float mx = ImGui.getMousePosX();
      float my = ImGui.getMousePosY();
      for (int i = 0; i < 4; i++) {
         int slot = down ? i : 3 - i;
         float py = top + slot * this.cs;
         boolean hover = mx >= x && mx < x + this.cs && my >= py && my < py + this.cs;
         if (hover) {
            dl.addRectFilled(x, py, x + this.cs, py + this.cs, c(0x30E07B39), 4.0F * s);
         }

         this.piece(dl, tex, order[i], color, x + this.cs * 0.04F, py + this.cs * 0.04F, this.cs * 0.92F);
      }
   }

   private int promotionAt(float mx, float my) {
      int[] order = {QUEEN, KNIGHT, ROOK, BISHOP};
      float x = this.sqX(this.promoTo);
      float y0 = this.sqY(this.promoTo);
      boolean down = y0 < this.by + this.cs * 4.0F;
      float top = down ? y0 : y0 - this.cs * 3.0F;
      if (mx < x || mx >= x + this.cs || my < top || my >= top + this.cs * 4.0F) {
         return 0;
      }

      int slot = (int)((my - top) / this.cs);
      return order[down ? slot : 3 - slot];
   }

   private void gameOver(ImDrawList dl, Game.Status status, float s, ImGuiManager ui) {
      Game game = this.match.game();
      boolean hasMoves = game.moves().size() >= 2;
      if (hasMoves && (this.match.analysis() == null || !this.match.reviewMoves().equals(game.moves()))) {
         this.match.startAnalysis(this.module.analysisMs(), false);
      }

      Analysis an = hasMoves ? this.match.analysis() : null;
      float cw = Math.min(this.cs * 6.0F, 330.0F * s);
      float ch = (an != null ? 250.0F : 158.0F) * s;
      float cx = this.bx + (this.cs * 8.0F - cw) * 0.5F;
      float cy = this.by + (this.cs * 8.0F - ch) * 0.5F;
      dl.addRectFilled(cx + 3.0F * s, cy + 5.0F * s, cx + cw + 3.0F * s, cy + ch + 5.0F * s, c(0x60000000), 12.0F * s);
      dl.addRectFilled(cx, cy, cx + cw, cy + ch, c(0xF01E1A21), 12.0F * s);
      boolean won = status == Game.Status.WHITE_MATES && this.match.playerColor() == WHITE
         || status == Game.Status.BLACK_MATES && this.match.playerColor() == BLACK
         || status == Game.Status.WHITE_RESIGNED && this.match.playerColor() == BLACK
         || status == Game.Status.BLACK_RESIGNED && this.match.playerColor() == WHITE;
      boolean lost = !won && (status == Game.Status.WHITE_MATES || status == Game.Status.BLACK_MATES || status == Game.Status.WHITE_RESIGNED || status == Game.Status.BLACK_RESIGNED);
      String title = won ? "You won!" : lost ? (ChessNet.online() ? ChessNet.opponent() : "Venti") + " won" : "Draw";
      ImFont big = ui.titleFont();
      float tpx = 22.0F * s;
      float tw = big.calcTextSizeAX(tpx, Float.MAX_VALUE, 0.0F, title);
      dl.addText(big, Math.round(tpx), cx + (cw - tw) * 0.5F, cy + 16.0F * s, c(won ? 0xFF5BD68A : lost ? 0xFFFF6B6B : TEXT), title);
      ImFont small = ui.smallFont();
      float spx = 12.5F * s;
      float sw = small.calcTextSizeAX(spx, Float.MAX_VALUE, 0.0F, status.text);
      dl.addText(small, Math.round(spx), cx + (cw - sw) * 0.5F, cy + 46.0F * s, c(TEXT_DIM), status.text);
      if (an != null) {
         this.quickReview(dl, an, cx + 12.0F * s, cy + 70.0F * s, cw - 24.0F * s, s, ui);
      }

      if (this.button(dl, cx + 12.0F * s, cy + ch - 80.0F * s, cw - 24.0F * s, 30.0F * s, "Game Review", s, ui, true)) {
         this.openAnalysis();
      }

      float bw = (cw - 36.0F * s) / 2.0F;
      boolean net = ChessNet.online();
      if (this.button(dl, cx + 12.0F * s, cy + ch - 42.0F * s, bw, 30.0F * s, "Rematch", s, ui, false)) {
         if (net) {
            ChessNet.challenge(ChessNet.opponent(), this.match.playerColor() == WHITE ? "white" : "black");
         } else {
            this.newGame(this.match.playerColor());
         }
      }

      if (this.button(dl, cx + 24.0F * s + bw, cy + ch - 42.0F * s, bw, 30.0F * s, "Switch sides", s, ui, false)) {
         if (net) {
            ChessNet.challenge(ChessNet.opponent(), this.match.playerColor() == WHITE ? "black" : "white");
         } else {
            this.newGame(this.match.playerColor() ^ 1);
         }
      }
   }

   private void quickReview(ImDrawList dl, Analysis an, float x, float y, float w, float s, ImGuiManager ui) {
      float h = 88.0F * s;
      dl.addRectFilled(x, y, x + w, y + h, c(CARD), 8.0F * s);
      ImFont small = ui.smallFont();
      ImFont big = ui.titleFont();
      int me = this.match.playerColor();
      if (!an.finished()) {
         String t = "Speed analysis... " + an.done() * 100 / Math.max(1, an.size()) + "%";
         float tw = small.calcTextSizeAX(12.0F * s, Float.MAX_VALUE, 0.0F, t);
         dl.addText(small, Math.round(12.0F * s), x + (w - tw) * 0.5F, y + 24.0F * s, c(TEXT_DIM), t);
         float frac = an.done() / (float)Math.max(1, an.size());
         dl.addRectFilled(x + 16.0F * s, y + 50.0F * s, x + w - 16.0F * s, y + 56.0F * s, c(0x20FFFFFF), 3.0F * s);
         dl.addRectFilled(x + 16.0F * s, y + 50.0F * s, x + 16.0F * s + (w - 32.0F * s) * frac, y + 56.0F * s, c(this.theme.accent()), 3.0F * s);
         return;
      }

      String acc = String.format(java.util.Locale.ROOT, "%.1f", an.accuracy(me));
      dl.addText(small, Math.round(11.0F * s), x + 12.0F * s, y + 8.0F * s, c(TEXT_DIM), "Your accuracy");
      dl.addText(big, Math.round(24.0F * s), x + 12.0F * s, y + 22.0F * s, c(0xFFF4F1EA), acc);
      int elo = an.elo(me);
      dl.addText(small, Math.round(11.5F * s), x + 12.0F * s, y + 52.0F * s, c(0xFFE8C46A), elo == 0 ? "Rating --" : "Played like " + elo);
      float tgx = x + 12.0F * s;
      float tgy = y + 68.0F * s;
      String[] modes = {"Best", "Worst"};
      float mx = ImGui.getMousePosX();
      float my = ImGui.getMousePosY();
      for (int i = 0; i < 2; i++) {
         float bw = 44.0F * s;
         float bx0 = tgx + i * (bw + 3.0F * s);
         boolean active = (i == 1) == quickWorst;
         boolean hover = !this.blockUi && mx >= bx0 && mx <= bx0 + bw && my >= tgy && my <= tgy + 15.0F * s;
         dl.addRectFilled(bx0, tgy, bx0 + bw, tgy + 15.0F * s, c(active ? (i == 1 ? 0xFFB33430 : 0xFF5E8F3A) : hover ? 0x30FFFFFF : 0x18FFFFFF), 4.0F * s);
         float lw0 = small.calcTextSizeAX(10.0F * s, Float.MAX_VALUE, 0.0F, modes[i]);
         dl.addText(small, Math.round(10.0F * s), bx0 + (bw - lw0) * 0.5F, tgy + 2.0F * s, c(active ? 0xFFFFFFFF : TEXT_DIM), modes[i]);
         if (hover && ImGui.isMouseClicked(0) && !this.clickUsed) {
            this.clickUsed = true;
            if (quickWorst != (i == 1)) {
               quickWorst = i == 1;
               this.quickAt = System.currentTimeMillis();
            }
         }
      }

      Analysis.Label[] all = Analysis.Label.values();
      List<Analysis.Label> top = new ArrayList<>();
      for (int k = 0; k < all.length && top.size() < 3; k++) {
         Analysis.Label l = all[quickWorst ? all.length - 1 - k : k];
         if (l != Analysis.Label.FORCED && an.count(me, l) > 0) {
            top.add(l);
         }
      }

      float slotW = Math.min(62.0F * s, (w * 0.6F) / 3.0F);
      float sx = x + w - 8.0F * s - slotW * top.size();
      long age = System.currentTimeMillis() - this.quickShown(an);
      for (int i = 0; i < top.size(); i++) {
         Analysis.Label l = top.get(i);
         float scx = sx + slotW * (i + 0.5F);
         long a = age - i * 140L;
         float t = Math.max(0.0F, Math.min(1.0F, a / 300.0F));
         float u = t - 1.0F;
         float pop = 1.0F + 2.9F * u * u * u + 1.9F * u * u;
         if (pop <= 0.02F) {
            continue;
         }

         this.badge(dl, l, scx, y + 30.0F * s, 15.0F * s * pop, ui, true);
         String n = String.valueOf(an.count(me, l));
         float nw = big.calcTextSizeAX(16.0F * s, Float.MAX_VALUE, 0.0F, n);
         dl.addText(big, Math.round(16.0F * s), scx - nw * 0.5F, y + 50.0F * s, c(l.color), n);
         float lw = small.calcTextSizeAX(10.0F * s, Float.MAX_VALUE, 0.0F, l.title);
         dl.addText(small, Math.round(10.0F * s), scx - lw * 0.5F, y + 70.0F * s, c(TEXT_DIM), l.title);
      }
   }

   private static boolean quickWorst;
   private Analysis quickFor;
   private long quickAt;

   private long quickShown(Analysis an) {
      if (this.quickFor != an) {
         this.quickFor = an;
         this.quickAt = System.currentTimeMillis();
      }

      return this.quickAt;
   }

   private void confirmCard(ImDrawList dl, float s, ImGuiManager ui) {
      float size = this.cs * 8.0F;
      dl.addRectFilled(this.bx, this.by, this.bx + size, this.by + size, c(0x70000000));
      float cw = Math.min(this.cs * 5.5F, 320.0F * s);
      float ch = 118.0F * s;
      float cx = this.bx + (size - cw) * 0.5F;
      float cy = this.by + (size - ch) * 0.5F;
      dl.addRectFilled(cx + 3.0F * s, cy + 5.0F * s, cx + cw + 3.0F * s, cy + ch + 5.0F * s, c(0x60000000), 12.0F * s);
      dl.addRectFilled(cx, cy, cx + cw, cy + ch, c(0xF61E1A21), 12.0F * s);
      dl.addRect(cx, cy, cx + cw, cy + ch, c(this.theme.accent() & 0x00FFFFFF | 0x60000000), 12.0F * s, 0, 1.0F);
      boolean resign = "resign".equals(this.confirm);
      String title = resign ? "Resign this game?" : "Start a new game?";
      String sub = resign ? "Venti will get the win." : "The current game will be lost (as " + ("white".equals(this.confirm) ? "White" : "Black") + " next).";
      ImFont big = ui.titleFont();
      float tpx = 19.0F * s;
      float tw = big.calcTextSizeAX(tpx, Float.MAX_VALUE, 0.0F, title);
      dl.addText(big, Math.round(tpx), cx + (cw - tw) * 0.5F, cy + 16.0F * s, c(TEXT), title);
      ImFont small = ui.smallFont();
      float spx = 12.0F * s;
      float sw = small.calcTextSizeAX(spx, Float.MAX_VALUE, 0.0F, sub);
      dl.addText(small, Math.round(spx), cx + (cw - sw) * 0.5F, cy + 44.0F * s, c(TEXT_DIM), sub);
      float bw = (cw - 36.0F * s) / 2.0F;
      if (this.button(dl, cx + 12.0F * s, cy + ch - 42.0F * s, bw, 30.0F * s, resign ? "Resign" : "New game", s, ui, true)) {
         String action = this.confirm;
         this.confirm = null;
         if (resign) {
            this.match.resign();
         } else {
            this.newGame("white".equals(action) ? WHITE : BLACK);
         }
      }

      if (this.button(dl, cx + 24.0F * s + bw, cy + ch - 42.0F * s, bw, 30.0F * s, "Cancel", s, ui, false)) {
         this.confirm = null;
      }

      if (ImGui.isMouseClicked(1)) {
         this.confirm = null;
      }
   }

   private void requestNew(int color) {
      if (ChessModule.inProgress()) {
         this.confirm = color == WHITE ? "white" : "black";
      } else {
         this.newGame(color);
      }
   }

   private void newGame(int color) {
      this.match.newGame(color);
      this.selected = -1;
      this.dragFrom = -1;
      this.dragging = false;
      this.promoTo = -1;
      this.promoFrom = -1;
      this.annots.clear();
      this.botOpen = false;
      this.seenMoves = -1;
   }

   private int mover(Game g, boolean review) {
      return review ? g.board().side : this.match.playerColor();
   }

   private boolean validTarget(Game game, boolean review, int[] pieces, int[] colors, int from, int to) {
      if (game.status().over || colors[from] != this.mover(game, review)) {
         return false;
      }

      if (review) {
         return game.find(from, to, QUEEN) != 0;
      }

      if (this.match.playerTurn() && this.match.premoves().isEmpty()) {
         return game.find(from, to, QUEEN) != 0 && game.board().color[from] == this.match.playerColor();
      }

      return ChessMatch.canPremove(pieces[from], colors[from], from, to, pieces, colors);
   }

   private void input(Game game, Game shown, boolean review, boolean history, int[] pieces, int[] colors) {
      float mx = ImGui.getMousePosX();
      float my = ImGui.getMousePosY();
      int sq = this.squareAt(mx, my);
      if (this.confirm != null || this.customizing || this.botOpen) {
         this.dragging = false;
         this.dragFrom = -1;
         return;
      }

      Game g = review ? shown : game;
      if (this.promoTo >= 0) {
         if (ImGui.isMouseClicked(0) || ImGui.isMouseClicked(1)) {
            this.clickUsed = true;
            int choice = ImGui.isMouseClicked(0) ? this.promotionAt(mx, my) : 0;
            if (choice != 0) {
               int m = g.find(this.promoFrom, this.promoTo, choice);
               if (m != 0) {
                  this.commit(g, review, m, true);
               }
            }

            this.promoTo = -1;
            this.promoFrom = -1;
            this.selected = -1;
         }

         return;
      }

      if (ImGui.isMouseClicked(1)) {
         if (!review && !history && !this.match.premoves().isEmpty()) {
            this.match.clearPremoves();
            this.selected = -1;
            this.arrowFrom = -1;
         } else if (this.dragging) {
            this.dragging = false;
            this.dragFrom = -1;
            this.selected = -1;
         } else {
            this.arrowFrom = sq;
            this.selected = -1;
         }
      }

      if (ImGui.isMouseReleased(1) && this.arrowFrom >= 0) {
         int col = PEN_COLORS[this.module.arrowColor()];
         int penSize = this.module.arrowSize();
         int markCol = PEN_COLORS[this.module.markColor()];
         Annot a = this.annot();
         if (sq == this.arrowFrom) {
            a.marks[sq] = a.marks[sq] == markCol ? 0 : markCol;
         } else if (sq >= 0) {
            int from = this.arrowFrom;
            int[] same = null;
            for (int[] ar : a.arrows) {
               if (ar[0] == from && ar[1] == sq) {
                  same = ar;
               }
            }

            if (same != null && same[2] == col && same[3] == penSize) {
               a.arrows.remove(same);
            } else if (same != null) {
               same[2] = col;
               same[3] = penSize;
            } else {
               a.arrows.add(new int[]{from, sq, col, penSize});
            }
         }

         this.arrowFrom = -1;
      }

      if (history) {
         if (ImGui.isMouseClicked(0) && sq >= 0) {
            this.clickUsed = true;
            this.historyStep(game.moves().size());
         }

         return;
      }

      if (ImGui.isMouseClicked(0) && sq >= 0 && !g.status().over) {
         this.clickUsed = true;
         this.clearAnnot();
         if (this.selected >= 0 && this.selected != sq && this.validTarget(g, review, pieces, colors, this.selected, sq)) {
            this.attempt(g, review, this.selected, sq, true);
            this.selected = -1;
            return;
         }

         if (pieces[sq] != EMPTY && colors[sq] == this.mover(g, review)) {
            this.dragWasSelected = this.selected == sq;
            this.selected = sq;
            this.dragFrom = sq;
            this.dragging = true;
         } else {
            this.selected = -1;
         }
      } else if (ImGui.isMouseClicked(0) && sq >= 0) {
         this.clearAnnot();
      }

      if (this.dragging && !ImGui.isMouseDown(0)) {
         int from = this.dragFrom;
         this.dragging = false;
         this.dragFrom = -1;
         if (sq >= 0 && sq != from) {
            if (this.validTarget(g, review, pieces, colors, from, sq)) {
               this.attempt(g, review, from, sq, false);
            }

            this.selected = -1;
         } else if (sq == from && this.dragWasSelected) {
            this.selected = -1;
         } else if (sq < 0) {
            this.selected = -1;
         }
      }
   }

   private void attempt(Game g, boolean review, int from, int to, boolean animate) {
      if (review || this.match.playerTurn() && this.match.premoves().isEmpty()) {
         int piece = g.board().piece[from];
         int rank = to >> 3;
         if (piece == PAWN && (rank == 0 || rank == 7)) {
            this.promoFrom = from;
            this.promoTo = to;
            this.promoColor = g.board().color[from];
            return;
         }

         int m = g.find(from, to, 0);
         if (m != 0) {
            this.commit(g, review, m, animate);
         }

         return;
      }

      this.match.addPremove(from, to);
   }

   private void commit(Game g, boolean review, int m, boolean animate) {
      if (!review) {
         this.match.playerMove(m, animate);
         return;
      }

      int ply = this.match.viewPly();
      Board vb = g.board();
      this.match.anims().clear();
      this.match.bursts().clear();
      if (animate) {
         this.stepAnim(vb, m);
      } else if (this.module.animate()) {
         long now = System.currentTimeMillis();
         int to = Board.to(m);
         int captured = (Board.flags(m) & FLAG_CAPTURE) != 0 ? ((Board.flags(m) & FLAG_EP) != 0 ? PAWN : vb.piece[to]) : EMPTY;
         this.match.bursts().add(new ChessMatch.Burst(to, vb.piece[Board.from(m)], vb.color[Board.from(m)], captured, false, now - this.animMs()));
      }

      if (this.match.reviewPlay(m)) {
         ChessSounds.play((Board.flags(m) & FLAG_CAPTURE) != 0 ? ChessSounds.Kind.CAPTURE : ChessSounds.Kind.MOVE);
         this.reviewSeen = -1;
      } else {
         this.match.setViewPly(ply + 1);
      }
   }

   private void side(ImDrawList dl, float x, float y, float w, float h, float s, ImGuiManager ui) {
      ImFont small = ui.smallFont();
      ImFont mid = ui.moduleFont();
      float px = 13.0F * s;
      float rowY = y + 4.0F * s;
      dl.addText(small, Math.round(12.0F * s), x, rowY + 6.0F * s, c(TEXT_DIM), "Difficulty");
      float bs = 24.0F * s;
      float lx = x + w - bs * 2.0F - 46.0F * s;
      if (this.button(dl, lx, rowY, bs, bs, "-", s, ui, false)) {
         this.module.setLevel(this.module.level() - 1);
      }

      String lv = this.module.level() + "/10";
      float lw = mid.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, lv);
      dl.addText(mid, Math.round(px), lx + bs + (46.0F * s - lw) * 0.5F, rowY + 5.0F * s, c(TEXT), lv);
      if (this.button(dl, lx + bs + 46.0F * s, rowY, bs, bs, "+", s, ui, false)) {
         this.module.setLevel(this.module.level() + 1);
      }

      float botY = rowY + bs + 8.0F * s;
      dl.addText(small, Math.round(12.0F * s), x, botY + 6.0F * s, c(TEXT_DIM), "Bot");
      float botW = w - 46.0F * s;
      float botX = x + w - botW;
      String[] bots = this.module.botModes();
      float itemH = 40.0F * s;
      float dropY = botY + bs + 4.0F * s;
      float dropH = bots.length * itemH + 8.0F * s;
      float mxh = ImGui.getMousePosX();
      float myh = ImGui.getMousePosY();
      boolean overDrop = this.botOpen && mxh >= botX && mxh <= x + w && myh >= dropY && myh <= dropY + dropH;
      boolean wasBlocked = this.blockUi;
      if (this.button(dl, botX, botY, botW, bs, this.module.bot(), s, ui, this.botOpen)) {
         this.botOpen = !this.botOpen;
      }

      float tcx = botX + botW - 13.0F * s;
      float tcy = botY + bs * 0.5F;
      float tk = 4.0F * s;
      if (this.botOpen) {
         dl.addTriangleFilled(tcx - tk, tcy + tk * 0.5F, tcx + tk, tcy + tk * 0.5F, tcx, tcy - tk * 0.6F, c(TEXT_DIM));
      } else {
         dl.addTriangleFilled(tcx - tk, tcy - tk * 0.5F, tcx, tcy + tk * 0.6F, tcx + tk, tcy - tk * 0.5F, c(TEXT_DIM));
      }

      if (overDrop) {
         this.blockUi = true;
      }

      float rowY2 = botY + bs + 10.0F * s;
      float halfW = (w - 8.0F * s) / 2.0F;
      if (this.button(dl, x, rowY2, halfW, 28.0F * s, "Customize", s, ui, false)) {
         this.customizing = true;
      }

      if (this.button(dl, x + halfW + 8.0F * s, rowY2, halfW, 28.0F * s, "New Analysis", s, ui, true)) {
         this.openAnalysis();
      }

      float listY = rowY2 + 28.0F * s + 12.0F * s;
      float inputH = 34.0F * s;
      float buttonsH = 3.0F * 34.0F * s;
      float listH = y + h - buttonsH - inputH - listY - 14.0F * s;
      this.moveList(dl, x, listY, w, Math.max(40.0F * s, listH), s, ui);
      this.moveInput(dl, x, listY + Math.max(40.0F * s, listH) + 8.0F * s, w, s, ui);
      this.bottomButtons(dl, x, y, w, h, buttonsH, s, ui);
      this.blockUi = wasBlocked;
      if (this.botOpen) {
         this.botDropdown(dl, botX, dropY, botW, itemH, bots, s, ui);
      }
   }

   private void botDropdown(ImDrawList dl, float x, float y, float w, float itemH, String[] bots, float s, ImGuiManager ui) {
      float h = bots.length * itemH + 8.0F * s;
      dl.addRectFilled(x + 2.0F * s, y + 4.0F * s, x + w + 2.0F * s, y + h + 4.0F * s, c(0x70000000), 9.0F * s);
      dl.addRectFilled(x, y, x + w, y + h, c(0xFA17141A), 9.0F * s);
      dl.addRect(x, y, x + w, y + h, c(this.theme.accent() & 0x00FFFFFF | 0x70000000), 9.0F * s, 0, 1.0F);
      float mx = ImGui.getMousePosX();
      float my = ImGui.getMousePosY();
      ImFont mid = ui.moduleFont();
      ImFont small = ui.smallFont();
      boolean picked = false;
      for (int i = 0; i < bots.length; i++) {
         float iy = y + 4.0F * s + i * itemH;
         boolean active = bots[i].equals(this.module.bot());
         boolean hover = !this.blockUi && mx >= x && mx <= x + w && my >= iy && my < iy + itemH;
         if (active || hover) {
            dl.addRectFilled(x + 4.0F * s, iy, x + w - 4.0F * s, iy + itemH, c(active ? this.theme.accent() & 0x00FFFFFF | 0x48000000 : 0x18FFFFFF), 6.0F * s);
         }

         dl.addText(mid, Math.round(13.0F * s), x + 12.0F * s, iy + 5.0F * s, c(TEXT), bots[i]);
         dl.pushClipRect(x, iy, x + w - 6.0F * s, iy + itemH, true);
         dl.addText(small, Math.round(11.0F * s), x + 12.0F * s, iy + 22.0F * s, c(TEXT_DIM), ChessModule.botBlurb(bots[i]));
         dl.popClipRect();
         if (active) {
            float cx = x + w - 16.0F * s;
            float cy = iy + 12.0F * s;
            dl.addLine(cx - 5.0F * s, cy, cx - 1.5F * s, cy + 3.5F * s, c(0xFFFFFFFF), 2.0F * s);
            dl.addLine(cx - 1.5F * s, cy + 3.5F * s, cx + 5.0F * s, cy - 3.5F * s, c(0xFFFFFFFF), 2.0F * s);
         }

         if (hover && ImGui.isMouseClicked(0) && !this.clickUsed) {
            this.clickUsed = true;
            this.module.setBot(bots[i]);
            picked = true;
         }
      }

      boolean outside = mx < x || mx > x + w || my < y - 32.0F * s || my > y + h;
      if (picked || ImGui.isMouseClicked(1) || outside && ImGui.isMouseClicked(0)) {
         this.botOpen = false;
         if (outside && ImGui.isMouseClicked(0)) {
            this.clickUsed = true;
         }
      }
   }

   private void bottomButtons(ImDrawList dl, float x, float y, float w, float h, float buttonsH, float s, ImGuiManager ui) {
      float by0 = y + h - buttonsH + 4.0F * s;
      float half = (w - 8.0F * s) / 2.0F;
      float bh = 28.0F * s;
      if (this.button(dl, x, by0, half, bh, "New as White", s, ui, false)) {
         this.requestNew(WHITE);
      }

      if (this.button(dl, x + half + 8.0F * s, by0, half, bh, "New as Black", s, ui, false)) {
         this.requestNew(BLACK);
      }

      by0 += 34.0F * s;
      float third = (w - 16.0F * s) / 3.0F;
      if (this.button(dl, x, by0, third, bh, "Undo", s, ui, false)) {
         this.match.undo();
         this.selected = -1;
         this.promoTo = -1;
         this.seenMoves = -1;
      }

      if (this.button(dl, x + third + 8.0F * s, by0, third, bh, this.match.hintBusy() ? "..." : "Hint", s, ui, false)) {
         this.match.requestHint();
      }

      if (this.button(dl, x + (third + 8.0F * s) * 2.0F, by0, third, bh, "Flip", s, ui, false)) {
         userFlip = !userFlip;
      }

      by0 += 34.0F * s;
      if (this.button(dl, x, by0, w, bh, "Resign", s, ui, false) && ChessModule.inProgress()) {
         this.confirm = "resign";
      }
   }

   private final ImString chatText = new ImString(256);
   private boolean focusChat;
   private String chatError;
   private long chatErrorAt;

   private void chatInput(ImDrawList dl, float x, float y, float w, float s, ImGuiManager ui) {
      float buttonW = 34.0F * s;
      ImGui.setCursorScreenPos(x, y);
      ImGui.pushStyleVar(ImGuiStyleVar.FramePadding, 12.0F * s, 8.0F * s);
      ImGui.pushStyleVar(ImGuiStyleVar.FrameRounding, 16.0F * s);
      ImGui.pushStyleColor(ImGuiCol.FrameBg, c(0xFF3A3B3C));
      ImGui.pushStyleColor(ImGuiCol.FrameBgHovered, c(0xFF434546));
      ImGui.pushStyleColor(ImGuiCol.FrameBgActive, c(0xFF4A4C4E));
      ImGui.pushStyleColor(ImGuiCol.Text, c(0xFFFFFFFF));
      ImGui.pushStyleColor(ImGuiCol.TextDisabled, c(0xFFB0B3B8));
      ImGui.setNextItemWidth(w - buttonW - 6.0F * s);
      if (this.focusChat) {
         ImGui.setKeyboardFocusHere();
         this.focusChat = false;
      }

      boolean enter = ImGui.inputTextWithHint("##chess_chat", "Message chat...", this.chatText, ImGuiInputTextFlags.EnterReturnsTrue);
      float fieldH = ImGui.getItemRectMaxY() - ImGui.getItemRectMinY();
      ImGui.popStyleColor(5);
      ImGui.popStyleVar(2);
      float bx0 = x + w - buttonW;
      float r = Math.min(buttonW, fieldH) * 0.5F;
      float cx = bx0 + buttonW * 0.5F;
      float cy = y + fieldH * 0.5F;
      ImGui.setCursorScreenPos(bx0, y);
      ImGui.invisibleButton("##chess_chat_send", buttonW, fieldH);
      boolean hover = ImGui.isItemHovered();
      boolean has = !this.chatText.get().isBlank();
      dl.addCircleFilled(cx, cy, r, c(has ? (hover ? 0xFF1A94FF : 0xFF0084FF) : 0xFF3A3B3C), 28);
      float k = r * 0.5F;
      dl.addTriangleFilled(cx - k * 0.8F, cy - k, cx + k, cy, cx - k * 0.8F, cy + k, c(has ? 0xFFFFFFFF : 0xFF8A8D91));
      dl.addTriangleFilled(cx - k * 0.8F, cy - k, cx - k * 0.2F, cy, cx - k * 0.8F, cy + k, c(has ? 0xFF0084FF : 0xFF3A3B3C));
      if (enter || ImGui.isItemClicked()) {
         String text = this.chatText.get().strip();
         if (!text.isEmpty()) {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.getConnection() == null) {
               this.chatError = "Join a world to chat.";
               this.chatErrorAt = System.currentTimeMillis();
            } else {
               if (text.startsWith("/")) {
                  mc.getConnection().sendCommand(text.substring(1));
               } else {
                  mc.getConnection().sendChat(text);
               }

               this.chatText.set("");
            }
         }

         this.focusChat = true;
      }

      if (this.chatError != null && System.currentTimeMillis() - this.chatErrorAt < 3000L) {
         float epx = 11.5F * s;
         dl.addText(ui.smallFont(), Math.round(epx), x + 12.0F * s, y + fieldH + 4.0F * s, c(0xFFFFB3B3), this.chatError);
      }
   }

   private void moveInput(ImDrawList dl, float x, float y, float w, float s, ImGuiManager ui) {
      float buttonW = 58.0F * s;
      ImGui.setCursorScreenPos(x, y);
      ImGui.pushStyleVar(ImGuiStyleVar.FramePadding, 10.0F * s, 7.0F * s);
      ImGui.pushStyleVar(ImGuiStyleVar.FrameRounding, 7.0F * s);
      ImGui.pushStyleColor(ImGuiCol.FrameBg, c(0x14FFFFFF));
      ImGui.pushStyleColor(ImGuiCol.FrameBgHovered, c(0x1EFFFFFF));
      ImGui.pushStyleColor(ImGuiCol.FrameBgActive, c(0x24FFFFFF));
      ImGui.pushStyleColor(ImGuiCol.Text, c(TEXT));
      ImGui.pushStyleColor(ImGuiCol.TextDisabled, c(TEXT_FAINT));
      ImGui.setNextItemWidth(w - buttonW - 8.0F * s);
      if (this.focusMove) {
         ImGui.setKeyboardFocusHere();
         this.focusMove = false;
      }

      boolean enter = ImGui.inputTextWithHint("##chess_move", "Type a move (e4, Nf3, O-O)", this.moveText, ImGuiInputTextFlags.EnterReturnsTrue);
      float fieldH = ImGui.getItemRectMaxY() - ImGui.getItemRectMinY();
      ImGui.popStyleColor(5);
      ImGui.popStyleVar(2);
      float bx0 = x + w - buttonW;
      ImGui.setCursorScreenPos(bx0, y);
      ImGui.invisibleButton("##chess_play", buttonW, fieldH);
      boolean hover = ImGui.isItemHovered();
      int accent = this.theme.accent();
      dl.addRectFilled(bx0, y, bx0 + buttonW, y + fieldH, c(hover ? shade(accent, 1.12F) : accent), 7.0F * s);
      ImFont font = ui.moduleFont();
      float px = 13.0F * s;
      float tw = font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, "Play");
      dl.addText(font, Math.round(px), bx0 + (buttonW - tw) * 0.5F, y + (fieldH - px) * 0.5F, c(0xFFFFFFFF), "Play");
      if (enter || ImGui.isItemClicked()) {
         String text = this.moveText.get().strip();
         if (!text.isEmpty()) {
            Game game = this.match.game();
            if (game.status().over) {
               this.moveError = "Game over, start a new one.";
            } else {
               String error = ChessModule.tryMove(text);
               this.moveError = error == null ? null : error.startsWith("~") ? error.substring(1) : error;
               if (error == null) {
                  this.moveText.set("");
                  this.selected = -1;
               }
            }

            this.moveErrorAt = System.currentTimeMillis();
         }

         this.focusMove = true;
      }

      if (this.moveError != null && System.currentTimeMillis() - this.moveErrorAt < 4000L) {
         float ex = x;
         float ey = y - 18.0F * s;
         float epx = 11.5F * s;
         float ew = ui.smallFont().calcTextSizeAX(epx, Float.MAX_VALUE, 0.0F, this.moveError);
         dl.addRectFilled(ex, ey - 2.0F * s, ex + Math.min(w, ew + 12.0F * s), ey + epx + 4.0F * s, c(0xE0401A1E), 5.0F * s);
         dl.pushClipRect(ex, ey - 2.0F * s, ex + w, ey + epx + 4.0F * s, true);
         dl.addText(ui.smallFont(), Math.round(epx), ex + 6.0F * s, ey, c(0xFFFFB3B3), this.moveError);
         dl.popClipRect();
      }
   }

   private void openAnalysis() {
      Game game = this.match.game();
      if (game.moves().isEmpty()) {
         this.moveError = "Play some moves first, then analyze.";
         this.moveErrorAt = System.currentTimeMillis();
         return;
      }

      this.selected = -1;
      this.promoTo = -1;
      this.dragging = false;
      this.botOpen = false;
      if (this.match.analysis() != null && this.match.reviewMoves().equals(game.moves())) {
         this.match.openReview();
      } else {
         this.match.startAnalysis(this.module.analysisMs());
      }

      this.match.anims().clear();
      this.match.bursts().clear();
      this.listScroll = 0.0F;
   }

   private void reviewSide(ImDrawList dl, float x, float y, float w, float h, float s, ImGuiManager ui) {
      Analysis an = this.match.analysis();
      ImFont small = ui.smallFont();
      ImFont mid = ui.moduleFont();
      ImFont big = ui.titleFont();
      float top = y + 4.0F * s;
      float cardH = 76.0F * s;
      float half = (w - 8.0F * s) / 2.0F;
      for (int side = 0; side < 2; side++) {
         int color = side == 0 ? WHITE : BLACK;
         float cx = x + side * (half + 8.0F * s);
         dl.addRectFilled(cx, top, cx + half, top + cardH, c(CARD), 8.0F * s);
         String who = (color == this.match.playerColor() ? "You" : ChessNet.online() ? ChessNet.opponent() : "Venti") + (color == WHITE ? " (White)" : " (Black)");
         float wx = cx + 10.0F * s;
         if (color == this.match.playerColor() && !this.module.title().isEmpty()) {
            wx += this.titleTag(dl, wx, top + 13.5F * s, this.module.title(), s * 0.85F, ui) + 5.0F * s;
         }

         dl.addText(small, Math.round(11.5F * s), wx, top + 7.0F * s, c(TEXT_DIM), who);
         int moves = (an.done() + (color == WHITE ? 1 : 0)) / 2;
         String acc = moves == 0 ? "--" : String.format(java.util.Locale.ROOT, "%.1f", an.accuracy(color));
         dl.addText(big, Math.round(22.0F * s), cx + 10.0F * s, top + 24.0F * s, c(color == WHITE ? 0xFFF4F1EA : 0xFFBFB8B0), acc);
         float aw = big.calcTextSizeAX(22.0F * s, Float.MAX_VALUE, 0.0F, acc);
         dl.addText(small, Math.round(11.0F * s), cx + 14.0F * s + aw, top + 34.0F * s, c(TEXT_FAINT), "accuracy");
         int elo = an.elo(color);
         String er = elo == 0 ? "Rating --" : (an.finished() ? "Rating " : "Rating ~") + elo;
         dl.addText(small, Math.round(12.0F * s), cx + 10.0F * s, top + 55.0F * s, c(0xFFE8C46A), er);
      }

      float py = top + cardH + 8.0F * s;
      if (!an.finished()) {
         float frac = an.done() / (float)Math.max(1, an.size());
         dl.addRectFilled(x, py, x + w, py + 6.0F * s, c(0x20FFFFFF), 3.0F * s);
         dl.addRectFilled(x, py, x + w * frac, py + 6.0F * s, c(this.theme.accent()), 3.0F * s);
         py += 12.0F * s;
      }

      Analysis.Label[] shown = {Analysis.Label.BRILLIANT, Analysis.Label.GREAT, Analysis.Label.TRICKY, Analysis.Label.BEST, Analysis.Label.EXCELLENT, Analysis.Label.GOOD,
         Analysis.Label.BOOK, Analysis.Label.INACCURACY, Analysis.Label.MISTAKE, Analysis.Label.MISS, Analysis.Label.BLUNDER};
      float rowH = 18.0F * s;
      float colW = (w - 8.0F * s) / 2.0F;
      int idx = 0;
      for (Analysis.Label l : shown) {
         int wc = an.count(WHITE, l);
         int bc = an.count(BLACK, l);
         float rx = x + (idx % 2) * (colW + 8.0F * s);
         float ry = py + (idx / 2) * rowH;
         float r = 7.0F * s;
         this.badge(dl, l, rx + r, ry + r * 0.95F, r, ui, false);
         dl.addText(small, Math.round(11.0F * s), rx + r * 2.0F + 6.0F * s, ry + 1.0F * s, c(wc + bc > 0 ? TEXT : TEXT_FAINT), l.title);
         String cnt = wc + " / " + bc;
         float cw = small.calcTextSizeAX(11.0F * s, Float.MAX_VALUE, 0.0F, cnt);
         dl.addText(small, Math.round(11.0F * s), rx + colW - cw - 4.0F * s, ry, c(wc + bc > 0 ? TEXT : TEXT_FAINT), cnt);
         idx++;
      }

      py += (shown.length + 1) / 2 * rowH + 8.0F * s;
      int ply = this.match.viewPly();
      Analysis.MoveReview r = ply > 0 ? this.match.lineReview(ply - 1) : null;
      float fbH = 62.0F * s;
      dl.addRectFilled(x, py, x + w, py + fbH, c(CARD), 8.0F * s);
      if (r != null) {
         dl.addRectFilled(x, py, x + 4.0F * s, py + fbH, c(r.label().color), 8.0F * s, imgui.flag.ImDrawFlags.RoundCornersLeft);
         this.badge(dl, r.label(), x + w - 22.0F * s, py + 20.0F * s, 11.0F * s, ui, false);
         String head = ChessModule.numbered(ply - 1, r.playedSan()) + " is " + article(r.label()) + r.label().title.toLowerCase(java.util.Locale.ROOT);
         if (r.label() == Analysis.Label.BOOK) {
            head = ChessModule.numbered(ply - 1, r.playedSan()) + " is a book move";
         } else if (r.label() == Analysis.Label.TRICKY) {
            head = ChessModule.numbered(ply - 1, r.playedSan()) + " is tricky";
         } else if (r.label() == Analysis.Label.BEST) {
            head = ChessModule.numbered(ply - 1, r.playedSan()) + " is the best move";
         } else if (r.label() == Analysis.Label.FORCED) {
            head = ChessModule.numbered(ply - 1, r.playedSan()) + " was the only move";
         }

         dl.addText(mid, Math.round(14.0F * s), x + 14.0F * s, py + 9.0F * s, c(r.label().color), head);
         String sub;
         if (r.label().ordinal() >= Analysis.Label.EXCELLENT.ordinal() && r.label() != Analysis.Label.FORCED && !r.bestSan().isEmpty()) {
            sub = "Best was " + r.bestSan();
         } else if (r.label() == Analysis.Label.BRILLIANT) {
            sub = "A strong sacrifice!";
         } else if (r.label() == Analysis.Label.GREAT) {
            sub = "The only move that keeps the edge.";
         } else if (r.label() == Analysis.Label.TRICKY) {
            sub = "Sets a trap: the natural capture loses.";
         } else if (r.label() == Analysis.Label.BOOK) {
            String name = dev.venti.modules.chess.engine.Book.opening(this.match.line().subList(0, ply));
            sub = name == null ? "Known opening theory." : name;
         } else {
            sub = "";
         }

         String evals = evalText(r.evalBefore()) + "  >  " + evalText(r.evalAfter());
         dl.addText(small, Math.round(12.0F * s), x + 14.0F * s, py + 31.0F * s, c(TEXT_DIM), sub);
         float ew = small.calcTextSizeAX(11.0F * s, Float.MAX_VALUE, 0.0F, evals);
         dl.addText(small, Math.round(11.0F * s), x + w - ew - 10.0F * s, py + 44.0F * s, c(TEXT_FAINT), evals);
      } else if (ply > 0) {
         dl.addText(small, Math.round(12.0F * s), x + 14.0F * s, py + 22.0F * s, c(TEXT_DIM), "Analyzing this move...");
      } else {
         dl.addText(mid, Math.round(13.5F * s), x + 14.0F * s, py + 10.0F * s, c(TEXT), "Starting position");
         dl.addText(small, Math.round(11.5F * s), x + 14.0F * s, py + 32.0F * s, c(TEXT_DIM), "Step with the arrows, or move pieces to try ideas.");
      }

      py += fbH + 8.0F * s;
      if (this.match.inVariation()) {
         if (this.button(dl, x, py, w, 26.0F * s, "Back to the game line", s, ui, false)) {
            this.match.leaveVariation();
            this.match.anims().clear();
            this.match.bursts().clear();
            this.reviewSeen = -1;
         }

         py += 32.0F * s;
      }

      float navH = 30.0F * s;
      float bottomH = navH + 8.0F * s + 28.0F * s + 4.0F * s;
      float listH = Math.max(40.0F * s, y + h - bottomH - py - 6.0F * s);
      this.reviewList(dl, x, py, w, listH, s, ui, an);
      float ny = y + h - bottomH;
      float nw = (w - 24.0F * s) / 4.0F;
      String[] nav = {"<<", "<", ">", ">>"};
      int total = this.match.line().size();
      int[] target = {0, ply - 1, ply + 1, total};
      for (int i = 0; i < 4; i++) {
         if (this.button(dl, x + i * (nw + 8.0F * s), ny, nw, navH, nav[i], s, ui, i == 2)) {
            this.step(target[i]);
         }
      }

      ny += navH + 8.0F * s;
      float third = (w - 16.0F * s) / 3.0F;
      if (this.button(dl, x, ny, third, 28.0F * s, this.module.analysisSpeed(), s, ui, false)) {
         this.module.cycleAnalysisSpeed();
         this.match.startAnalysis(this.module.analysisMs());
         this.match.setViewPly(Math.min(ply, this.match.reviewMoves().size()));
      }

      boolean copied = System.currentTimeMillis() - this.copiedAt < 1500L;
      if (this.button(dl, x + third + 8.0F * s, ny, third, 28.0F * s, copied ? "Copied!" : "Copy PGN", s, ui, false)) {
         Game pg = new Game();
         for (int m : this.match.line()) {
            pg.play(m);
         }

         ImGui.setClipboardText(ChessModule.pgn(pg));
         this.copiedAt = System.currentTimeMillis();
      }

      if (this.button(dl, x + (third + 8.0F * s) * 2.0F, ny, third, 28.0F * s, "Back", s, ui, false)) {
         this.match.closeReview();
         this.reviewSeen = -1;
         this.match.anims().clear();
         this.match.bursts().clear();
         this.seenMoves = -1;
      }
   }

   private static String article(Analysis.Label l) {
      return switch (l) {
         case INACCURACY, EXCELLENT -> "an ";
         default -> "a ";
      };
   }

   private static String evalText(int whiteCp) {
      if (Analysis.isMate(whiteCp)) {
         return (whiteCp > 0 ? "+M" : "-M") + Analysis.mateIn(whiteCp);
      }

      return String.format(java.util.Locale.ROOT, "%+.1f", whiteCp / 100.0);
   }

   private void reviewList(ImDrawList dl, float x, float y, float w, float h, float s, ImGuiManager ui, Analysis an) {
      dl.addRectFilled(x, y, x + w, y + h, c(CARD), 8.0F * s);
      List<Integer> moves = this.match.line();
      int varBase = this.match.variationBase();
      ImFont font = ui.moduleFont();
      float px = 13.0F * s;
      float rowH = 24.0F * s;
      int rows = (moves.size() + 1) / 2;
      float content = rows * rowH + 8.0F * s;
      float maxScroll = Math.max(0.0F, content - h);
      float mx = ImGui.getMousePosX();
      float my = ImGui.getMousePosY();
      boolean inside = !this.blockUi && mx >= x && mx <= x + w && my >= y && my <= y + h;
      if (inside) {
         this.listScroll -= ImGui.getIO().getMouseWheel() * rowH * 2.0F;
      }

      int ply = this.match.viewPly();
      if (this.reviewSeen != ply) {
         this.reviewSeen = ply;
         float rowTop = ((Math.max(1, ply) - 1) / 2) * rowH;
         if (rowTop < this.listScroll) {
            this.listScroll = rowTop;
         } else if (rowTop + rowH + 8.0F * s > this.listScroll + h) {
            this.listScroll = rowTop + rowH + 8.0F * s - h;
         }
      }

      this.listScroll = Math.max(0.0F, Math.min(maxScroll, this.listScroll));
      dl.pushClipRect(x, y, x + w, y + h, true);
      for (int r = 0; r < rows; r++) {
         float ry = y + 4.0F * s + r * rowH - this.listScroll;
         if (ry + rowH < y || ry > y + h) {
            continue;
         }

         if (r % 2 == 1) {
            dl.addRectFilled(x, ry, x + w, ry + rowH, c(0x0CFFFFFF));
         }

         dl.addText(font, Math.round(px), x + 10.0F * s, ry + (rowH - px) * 0.5F - 1.0F * s, c(TEXT_FAINT), (r + 1) + ".");
         for (int k = 0; k < 2; k++) {
            int i = r * 2 + k;
            if (i >= moves.size()) {
               break;
            }

            Analysis.MoveReview rv = this.match.lineReview(i);
            String san = rv != null ? rv.playedSan() : "...";
            boolean variant = i >= varBase;
            float cx = x + 40.0F * s + k * (w - 50.0F * s) / 2.0F;
            float tw = font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, san);
            boolean current = i == ply - 1;
            boolean hover = inside && mx >= cx - 4.0F * s && mx <= cx + (w - 50.0F * s) / 2.0F - 6.0F * s && my >= ry && my < ry + rowH;
            if (current || hover) {
               dl.addRectFilled(cx - 4.0F * s, ry + 2.0F * s, cx + tw + 26.0F * s, ry + rowH - 2.0F * s, c(current ? 0x38FFFFFF : 0x18FFFFFF), 4.0F * s);
            }

            if (rv != null) {
               float r0 = 8.0F * s;
               this.badge(dl, rv.label(), cx + tw + 12.0F * s, ry + rowH * 0.5F, r0, ui, false);
            }

            dl.addText(font, Math.round(px), cx, ry + (rowH - px) * 0.5F - 1.0F * s, c(current ? 0xFFFFFFFF : variant ? 0xFFB9A4FF : TEXT), san);
            if (hover && ImGui.isMouseClicked(0) && !this.clickUsed) {
               this.clickUsed = true;
               this.step(i + 1);
            }
         }
      }

      dl.popClipRect();
   }

   private void customize(ImDrawList dl, float x, float y, float w, float h, float s, ImGuiManager ui) {
      dl.addRectFilled(x, y, x + w, y + h, c(0x90000000), 14.0F * s);
      float cw = Math.min(w - 40.0F * s, 560.0F * s);
      float ch = Math.min(h - 30.0F * s, 600.0F * s);
      float cx = x + (w - cw) * 0.5F;
      float cy = y + (h - ch) * 0.5F;
      dl.addRectFilled(cx + 4.0F * s, cy + 6.0F * s, cx + cw + 4.0F * s, cy + ch + 6.0F * s, c(0x70000000), 14.0F * s);
      dl.addRectFilled(cx, cy, cx + cw, cy + ch, c(this.theme.panel() | 0xFF000000), 14.0F * s);
      dl.addRect(cx, cy, cx + cw, cy + ch, c(this.theme.accent() & 0x00FFFFFF | 0x60000000), 14.0F * s, 0, 1.0F);
      ImFont big = ui.titleFont();
      ImFont small = ui.smallFont();
      float pad = 18.0F * s;
      float ix = cx + pad;
      float iw = cw - pad * 2.0F;
      float py = cy + 14.0F * s;
      dl.addText(big, Math.round(19.0F * s), ix, py, c(TEXT), "Customize");
      float bw = 26.0F * s;
      if (this.button(dl, cx + cw - pad - bw, py - 2.0F * s, bw, bw, "x", s, ui, false)) {
         this.customizing = false;
      }

      py += 34.0F * s;
      dl.addText(small, Math.round(12.0F * s), ix, py, c(TEXT_DIM), "BOARD THEME");
      py += 18.0F * s;
      List<ChessTheme> all = ChessTheme.ALL;
      int perRow = 6;
      float gap = 8.0F * s;
      float tile = (iw - gap * (perRow - 1)) / perRow;
      float tileH = tile * 0.62F;
      float mx = ImGui.getMousePosX();
      float my = ImGui.getMousePosY();
      for (int i = 0; i < all.size(); i++) {
         ChessTheme t = ChessTheme.byName(all.get(i).name());
         float tx = ix + (i % perRow) * (tile + gap);
         float ty = py + (i / perRow) * (tileH + 22.0F * s);
         float q = tileH / 2.0F;
         int cols = (int)Math.ceil(tile / q);
         dl.pushClipRect(tx, ty, tx + tile, ty + tileH, true);
         for (int gx = 0; gx < cols; gx++) {
            for (int gy = 0; gy < 2; gy++) {
               dl.addRectFilled(tx + gx * q, ty + gy * q, tx + (gx + 1) * q, ty + (gy + 1) * q, c((gx + gy) % 2 == 0 ? t.light() : t.dark()));
            }
         }

         dl.popClipRect();
         boolean active = t.name().equals(this.theme.name());
         boolean hover = mx >= tx && mx <= tx + tile && my >= ty && my <= ty + tileH + 18.0F * s;
         if (active) {
            dl.addRect(tx - 2.5F * s, ty - 2.5F * s, tx + tile + 2.5F * s, ty + tileH + 2.5F * s, c(0xFFFFFFFF), 5.0F * s, 0, 2.0F * s);
         } else if (hover) {
            dl.addRect(tx - 1.5F * s, ty - 1.5F * s, tx + tile + 1.5F * s, ty + tileH + 1.5F * s, c(0x90FFFFFF), 5.0F * s, 0, 1.5F * s);
         }

         float nw = small.calcTextSizeAX(11.0F * s, Float.MAX_VALUE, 0.0F, t.name());
         dl.addText(small, Math.round(11.0F * s), tx + (tile - nw) * 0.5F, ty + tileH + 4.0F * s, c(active ? TEXT : TEXT_DIM), t.name());
         if (hover && ImGui.isMouseClicked(0) && !this.clickUsed) {
            this.clickUsed = true;
            this.module.setTheme(t.name());
         }
      }

      int themeRows = (all.size() + perRow - 1) / perRow;
      py += themeRows * (tileH + 22.0F * s) + 8.0F * s;
      dl.addText(small, Math.round(12.0F * s), ix, py, c(TEXT_DIM), "PIECES");
      py += 18.0F * s;
      String[] styles = {"Theme Default", "Classic", "Flat", "Frost", "Royal", "Neon"};
      float pw = (iw - gap * 5.0F) / 6.0F;
      float ph = Math.min(pw * 0.62F, 52.0F * s);
      for (int i = 0; i < styles.length; i++) {
         float tx = ix + i * (pw + gap);
         String real = i == 0 ? this.theme.pieces() : styles[i];
         int ptex = ChessPieces.texture(real);
         boolean active = styles[i].equals(this.module.pieceSetting());
         boolean hover = mx >= tx && mx <= tx + pw && my >= py && my <= py + ph + 18.0F * s;
         boolean neon = "Neon".equals(real);
         dl.addRectFilled(tx, py, tx + pw, py + ph, c(neon ? 0xFF0B0D14 : hover ? CARD_HOVER : CARD), 6.0F * s);
         float icon = ph * 0.92F;
         this.piece(dl, ptex, KNIGHT, WHITE, tx + pw * 0.5F - icon * 0.9F, py + (ph - icon) * 0.5F, icon);
         this.piece(dl, ptex, KNIGHT, BLACK, tx + pw * 0.5F - icon * 0.1F, py + (ph - icon) * 0.5F, icon);
         if (active) {
            dl.addRect(tx - 2.5F * s, py - 2.5F * s, tx + pw + 2.5F * s, py + ph + 2.5F * s, c(0xFFFFFFFF), 7.0F * s, 0, 2.0F * s);
         }

         String name = i == 0 ? "Auto" : styles[i];
         float nw = small.calcTextSizeAX(11.0F * s, Float.MAX_VALUE, 0.0F, name);
         dl.addText(small, Math.round(11.0F * s), tx + (pw - nw) * 0.5F, py + ph + 4.0F * s, c(active ? TEXT : TEXT_DIM), name);
         if (hover && ImGui.isMouseClicked(0) && !this.clickUsed) {
            this.clickUsed = true;
            this.module.setPieces(styles[i]);
         }
      }

      py += ph + 30.0F * s;
      dl.addText(small, Math.round(12.0F * s), ix, py, c(TEXT_DIM), "MOVE ANIMATION");
      py += 18.0F * s;
      String[] anims = {"Smooth", "Playful", "Arcade", "Off"};
      float aw = (iw - gap * 3.0F) / 4.0F;
      for (int i = 0; i < anims.length; i++) {
         boolean active = anims[i].equals(this.module.animation());
         if (this.button(dl, ix + i * (aw + gap), py, aw, 28.0F * s, anims[i], s, ui, active)) {
            this.module.setAnimation(anims[i]);
         }
      }

      py += 40.0F * s;
      dl.addText(small, Math.round(12.0F * s), ix, py, c(TEXT_DIM), "RIGHT-CLICK DRAWING");
      py += 20.0F * s;
      float half = (iw - gap) / 2.0F;
      dl.addText(small, Math.round(11.5F * s), ix, py + 5.0F * s, c(TEXT), "Arrows");
      int ac = this.swatches(dl, ix + 60.0F * s, py + 12.0F * s, this.module.arrowColor(), s);
      if (ac >= 0) {
         this.module.setArrowColor(ac);
      }

      dl.addText(small, Math.round(11.5F * s), ix + half + gap, py + 5.0F * s, c(TEXT), "Squares");
      int mc = this.swatches(dl, ix + half + gap + 64.0F * s, py + 12.0F * s, this.module.markColor(), s);
      if (mc >= 0) {
         this.module.setMarkColor(mc);
      }

      py += 30.0F * s;
      String[] sizes = {"Thin", "Normal", "Thick"};
      float sw3 = (half - 60.0F * s - gap * 2.0F) / 3.0F;
      dl.addText(small, Math.round(11.5F * s), ix, py + 7.0F * s, c(TEXT), "Size");
      for (int i = 0; i < 3; i++) {
         float sx0 = ix + 60.0F * s + i * (sw3 + gap);
         if (this.button(dl, sx0, py, sw3, 26.0F * s, sizes[i], s, ui, i == this.module.arrowSize())) {
            this.module.setArrowSize(i);
         }
      }

      float pvx = ix + half + gap;
      float pvy = py + 13.0F * s;
      float th = (2.0F + this.module.arrowSize() * 3.0F) * s;
      int acol = c(PEN_COLORS[this.module.arrowColor()] | 0xFF000000);
      dl.addRectFilled(pvx, pvy - 11.0F * s, pvx + 22.0F * s, pvy + 11.0F * s, c(PEN_COLORS[this.module.markColor()] & 0x00FFFFFF | 0xC0000000), 3.0F * s);
      dl.addLine(pvx + 32.0F * s, pvy, pvx + 92.0F * s, pvy, acol, th);
      dl.addTriangleFilled(pvx + 104.0F * s, pvy, pvx + 90.0F * s, pvy - th * 1.4F - 3.0F * s, pvx + 90.0F * s, pvy + th * 1.4F + 3.0F * s, acol);
      py += 42.0F * s;
      dl.addText(small, Math.round(12.0F * s), ix, py, c(TEXT_DIM), "YOUR TITLE");
      py += 18.0F * s;
      String[] titles = ChessModule.TITLES;
      int slots = titles.length + 1;
      float tgap = 5.0F * s;
      float tbw = (iw - tgap * (slots - 1)) / slots;
      String current = this.module.title();
      for (int i = 0; i < slots; i++) {
         String t = i == 0 ? "" : titles[i - 1];
         boolean active = t.equals(current);
         if (this.button(dl, ix + i * (tbw + tgap), py, tbw, 26.0F * s, i == 0 ? "None" : t, s, ui, active)) {
            this.module.setTitle(t);
         }
      }

      boolean custom = !current.isEmpty() && !java.util.Arrays.asList(titles).contains(current);
      String note = custom ? "Custom title: " + current + "  (change with -chess title <text>)" : "Or any custom one with -chess title <text>";
      dl.addText(small, Math.round(11.0F * s), ix, py + 30.0F * s, c(TEXT_FAINT), note);
      py += 52.0F * s;
      dl.addText(small, Math.round(12.0F * s), ix, py, c(TEXT_DIM), "DISPLAY");
      py += 18.0F * s;
      float tw3 = (iw - gap * 2.0F) / 3.0F;
      if (this.button(dl, ix, py, tw3, 28.0F * s, "Eval bar: " + (this.module.evalBar() ? "On" : "Off"), s, ui, this.module.evalBar())) {
         this.module.toggleEvalBar();
      }

      if (this.button(dl, ix + tw3 + gap, py, tw3, 28.0F * s, "Coordinates: " + (this.module.coords() ? "On" : "Off"), s, ui, this.module.coords())) {
         this.module.toggleCoords();
      }

      if (this.button(dl, ix + (tw3 + gap) * 2.0F, py, tw3, 28.0F * s, "Move dots: " + (this.module.legalDots() ? "On" : "Off"), s, ui, this.module.legalDots())) {
         this.module.toggleLegalDots();
      }

      boolean outside = mx < cx || mx > cx + cw || my < cy || my > cy + ch;
      if (ImGui.isMouseClicked(1) || outside && ImGui.isMouseClicked(0) && !this.clickUsed) {
         this.clickUsed = true;
         this.customizing = false;
      }
   }

   private void moveList(ImDrawList dl, float x, float y, float w, float h, float s, ImGuiManager ui) {
      dl.addRectFilled(x, y, x + w, y + h, c(CARD), 8.0F * s);
      List<String> sans = this.match.game().sans();
      ImFont font = ui.moduleFont();
      float px = 13.0F * s;
      float rowH = 22.0F * s;
      int rows = (sans.size() + 1) / 2;
      float content = rows * rowH + 8.0F * s;
      float maxScroll = Math.max(0.0F, content - h);
      float mx = ImGui.getMousePosX();
      float my = ImGui.getMousePosY();
      if (mx >= x && mx <= x + w && my >= y && my <= y + h) {
         this.listScroll -= ImGui.getIO().getMouseWheel() * rowH * 2.0F;
      }

      this.listScroll = Math.max(0.0F, Math.min(maxScroll, this.listScroll));
      if (sans.isEmpty()) {
         String t = "Moves appear here";
         float tw = ui.smallFont().calcTextSizeAX(12.0F * s, Float.MAX_VALUE, 0.0F, t);
         dl.addText(ui.smallFont(), Math.round(12.0F * s), x + (w - tw) * 0.5F, y + h * 0.5F - 6.0F * s, c(TEXT_FAINT), t);
         return;
      }

      dl.pushClipRect(x, y, x + w, y + h, true);
      for (int r = 0; r < rows; r++) {
         float ry = y + 4.0F * s + r * rowH - this.listScroll;
         if (ry + rowH < y || ry > y + h) {
            continue;
         }

         if (r % 2 == 1) {
            dl.addRectFilled(x, ry, x + w, ry + rowH, c(0x0CFFFFFF));
         }

         dl.addText(font, Math.round(px), x + 10.0F * s, ry + 4.0F * s, c(TEXT_FAINT), (r + 1) + ".");
         for (int k = 0; k < 2; k++) {
            int i = r * 2 + k;
            if (i >= sans.size()) {
               break;
            }

            float cx = x + 46.0F * s + k * (w - 56.0F * s) / 2.0F;
            int shownPly = this.match.historyPly() < 0 ? sans.size() : this.match.historyPly();
            boolean last = i == shownPly - 1;
            float tw = font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, sans.get(i));
            boolean hover = !this.blockUi && mx >= cx - 4.0F * s && mx <= cx + (w - 56.0F * s) / 2.0F - 6.0F * s && my >= Math.max(y, ry) && my < Math.min(y + h, ry + rowH);
            if (last || hover) {
               dl.addRectFilled(cx - 4.0F * s, ry + 2.0F * s, cx + tw + 4.0F * s, ry + rowH - 2.0F * s, c(last ? 0x30FFFFFF : 0x16FFFFFF), 4.0F * s);
            }

            dl.addText(font, Math.round(px), cx, ry + 4.0F * s, c(last ? 0xFFFFFFFF : TEXT), sans.get(i));
            if (hover && ImGui.isMouseClicked(0) && !this.clickUsed) {
               this.clickUsed = true;
               this.historyStep(i + 1);
            }
         }
      }

      dl.popClipRect();
   }

   private boolean button(ImDrawList dl, float x, float y, float w, float h, String label, float s, ImGuiManager ui, boolean primary) {
      float mx = ImGui.getMousePosX();
      float my = ImGui.getMousePosY();
      boolean hover = !this.blockUi && mx >= x && mx <= x + w && my >= y && my <= y + h;
      int accent = this.theme == null ? Theme.get().guiAccentArgb() : this.theme.accent();
      int bg = primary ? accent : hover ? CARD_HOVER : CARD;
      if (primary && hover) {
         bg = 0xFF000000 | Math.min(255, (accent >> 16 & 255) + 20) << 16 | Math.min(255, (accent >> 8 & 255) + 20) << 8 | Math.min(255, (accent & 255) + 20);
      }

      dl.addRectFilled(x, y, x + w, y + h, c(bg), 7.0F * s);
      ImFont font = ui.moduleFont();
      float px = 13.0F * s;
      float tw = font.calcTextSizeAX(px, Float.MAX_VALUE, 0.0F, label);
      dl.addText(font, Math.round(px), x + (w - tw) * 0.5F, y + (h - px) * 0.5F - 1.0F * s, c(TEXT), label);
      if (hover && ImGui.isMouseClicked(0) && !this.clickUsed) {
         this.clickUsed = true;
         return true;
      }

      return false;
   }

   private static int shade(int argb, float f) {
      int r = Math.min(255, (int)((argb >> 16 & 255) * f));
      int g = Math.min(255, (int)((argb >> 8 & 255) * f));
      int b = Math.min(255, (int)((argb & 255) * f));
      return argb & 0xFF000000 | r << 16 | g << 8 | b;
   }

   private static int c(int argb) {
      return argb & 0xFF000000 | (argb & 0xFF) << 16 | argb & 0xFF00 | argb >> 16 & 0xFF;
   }
}
