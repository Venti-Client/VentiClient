package dev.venti.modules.chess.engine;

import static dev.venti.modules.chess.engine.Board.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class Game {
   public enum Status {
      PLAYING("", false),
      WHITE_MATES("Checkmate, White wins", true),
      BLACK_MATES("Checkmate, Black wins", true),
      STALEMATE("Draw by stalemate", true),
      REPETITION("Draw by threefold repetition", true),
      FIFTY("Draw by the 50-move rule", true),
      MATERIAL("Draw by insufficient material", true),
      WHITE_RESIGNED("White resigned, Black wins", true),
      BLACK_RESIGNED("Black resigned, White wins", true);

      public final String text;
      public final boolean over;

      Status(String text, boolean over) {
         this.text = text;
         this.over = over;
      }
   }

   private Board board = new Board();
   private final List<Integer> moves = new ArrayList<>();
   private final List<String> sans = new ArrayList<>();
   private final List<Integer> captured = new ArrayList<>();
   private Status resigned;

   public Board board() {
      return this.board;
   }

   public List<Integer> moves() {
      return this.moves;
   }

   public List<String> sans() {
      return this.sans;
   }

   public int lastMove() {
      return this.moves.isEmpty() ? 0 : this.moves.get(this.moves.size() - 1);
   }

   public void reset() {
      this.board = new Board();
      this.moves.clear();
      this.sans.clear();
      this.captured.clear();
      this.resigned = null;
   }

   public void resign(int color) {
      this.resigned = color == WHITE ? Status.WHITE_RESIGNED : Status.BLACK_RESIGNED;
   }

   public int[] legal() {
      int[] buf = new int[256];
      int n = this.board.legalMoves(buf);
      return java.util.Arrays.copyOf(buf, n);
   }

   public int find(int from, int to, int promo) {
      for (int m : this.legal()) {
         if (Board.from(m) == from && Board.to(m) == to && (Board.promo(m) == 0 || Board.promo(m) == (promo == 0 ? QUEEN : promo))) {
            return m;
         }
      }

      return 0;
   }

   public boolean play(int m) {
      if (this.moves.size() >= 900) {
         return false;
      }

      String san = this.san(m);
      int victim = (flags(m) & FLAG_EP) != 0 ? PAWN : this.board.piece[to(m)];
      if (!this.board.make(m)) {
         return false;
      }

      this.board.ply = 0;
      if (this.board.inCheck()) {
         san += this.legal().length == 0 ? "#" : "+";
      }

      this.moves.add(m);
      this.sans.add(san);
      this.captured.add(victim);
      return true;
   }

   public boolean undo() {
      if (this.moves.isEmpty()) {
         return false;
      }

      this.board.unmake();
      this.board.ply = 0;
      this.moves.remove(this.moves.size() - 1);
      this.sans.remove(this.sans.size() - 1);
      this.captured.remove(this.captured.size() - 1);
      this.resigned = null;
      return true;
   }

   public int capturedBy(int color, int piece) {
      int count = 0;
      for (int i = 0; i < this.captured.size(); i++) {
         int moverColor = i % 2 == 0 ? WHITE : BLACK;
         if (moverColor == color && this.captured.get(i) == piece) {
            count++;
         }
      }

      return count;
   }

   public int materialDiff() {
      int[] v = {1, 3, 3, 5, 9, 0};
      int d = 0;
      for (int p = 0; p < 5; p++) {
         d += v[p] * (Long.bitCount(this.board.bb[WHITE][p]) - Long.bitCount(this.board.bb[BLACK][p]));
      }

      return d;
   }

   public Status status() {
      if (this.resigned != null) {
         return this.resigned;
      }

      if (this.legal().length == 0) {
         if (this.board.inCheck()) {
            return this.board.side == WHITE ? Status.BLACK_MATES : Status.WHITE_MATES;
         }

         return Status.STALEMATE;
      }

      if (this.board.insufficientMaterial()) {
         return Status.MATERIAL;
      }

      if (this.board.halfmove >= 100) {
         return Status.FIFTY;
      }

      if (this.board.repetitionCount() >= 3) {
         return Status.REPETITION;
      }

      return Status.PLAYING;
   }

   public String san(int m) {
      int from = from(m);
      int to = to(m);
      int p = this.board.piece[from];
      if ((flags(m) & FLAG_CASTLE) != 0) {
         return to > from ? "O-O" : "O-O-O";
      }

      boolean capture = (flags(m) & FLAG_CAPTURE) != 0;
      StringBuilder sb = new StringBuilder();
      if (p == PAWN) {
         if (capture) {
            sb.append((char)('a' + (from & 7))).append('x');
         }

         sb.append(name(to));
         if (promo(m) != 0) {
            sb.append('=').append("PNBRQK".charAt(promo(m)));
         }

         return sb.toString();
      }

      sb.append("PNBRQK".charAt(p));
      boolean sameFile = false;
      boolean sameRank = false;
      boolean ambiguous = false;
      for (int o : this.legal()) {
         if (o != m && to(o) == to && this.board.piece[from(o)] == p) {
            ambiguous = true;
            if ((from(o) & 7) == (from & 7)) {
               sameFile = true;
            }

            if ((from(o) >> 3) == (from >> 3)) {
               sameRank = true;
            }
         }
      }

      if (ambiguous) {
         if (!sameFile) {
            sb.append((char)('a' + (from & 7)));
         } else if (!sameRank) {
            sb.append((char)('1' + (from >> 3)));
         } else {
            sb.append(name(from));
         }
      }

      if (capture) {
         sb.append('x');
      }

      sb.append(name(to));
      return sb.toString();
   }

   private static String norm(String s) {
      return s.replace("x", "").replace("X", "").replace("=", "").replace("+", "").replace("#", "").replace("!", "").replace("?", "").replace("0", "O").replace("-", "").trim();
   }

   public int parse(String text) {
      String in = norm(text.trim());
      if (in.isEmpty()) {
         return 0;
      }

      int[] legal = this.legal();
      String lowerIn = in.toLowerCase(Locale.ROOT);
      if (lowerIn.matches("[a-h][1-8][a-h][1-8][qrbn]?")) {
         int promo = lowerIn.length() == 5 ? "pnbrqk".indexOf(lowerIn.charAt(4)) : 0;
         for (int m : legal) {
            if (name(from(m)).equals(lowerIn.substring(0, 2)) && name(to(m)).equals(lowerIn.substring(2, 4)) && promo(m) == promo) {
               return m;
            }
         }
      }

      List<Integer> exact = new ArrayList<>();
      List<Integer> loose = new ArrayList<>();
      for (int m : legal) {
         for (String form : this.forms(m)) {
            String f = norm(form);
            if (f.equals(in)) {
               if (!exact.contains(m)) {
                  exact.add(m);
               }
            } else if (f.toLowerCase(Locale.ROOT).equals(lowerIn) && !loose.contains(m)) {
               loose.add(m);
            }
         }
      }

      if (exact.size() == 1) {
         return exact.get(0);
      }

      if (exact.size() > 1) {
         return -1;
      }

      if (loose.size() == 1) {
         return loose.get(0);
      }

      if (loose.size() > 1) {
         List<Integer> pawns = new ArrayList<>();
         for (int m : loose) {
            if (this.board.piece[from(m)] == PAWN) {
               pawns.add(m);
            }
         }

         return pawns.size() == 1 ? pawns.get(0) : -1;
      }

      return 0;
   }

   private List<String> forms(int m) {
      List<String> out = new ArrayList<>();
      String san = this.san(m);
      out.add(san);
      int from = from(m);
      int p = this.board.piece[from];
      String to = name(to(m));
      if (p != PAWN && (flags(m) & FLAG_CASTLE) == 0) {
         char l = "PNBRQK".charAt(p);
         out.add(l + to);
         out.add("" + l + (char)('a' + (from & 7)) + to);
         out.add("" + l + (char)('1' + (from >> 3)) + to);
         out.add(l + name(from) + to);
      } else if (p == PAWN && promo(m) != 0) {
         String pr = String.valueOf("PNBRQK".charAt(promo(m)));
         out.add(((from & 7) != (to(m) & 7) ? String.valueOf((char)('a' + (from & 7))) : "") + to + pr);
      } else if (p == PAWN && (flags(m) & FLAG_CAPTURE) != 0) {
         out.add((char)('a' + (from & 7)) + to);
      }

      if ((flags(m) & FLAG_CASTLE) != 0) {
         out.add(to(m) > from ? "Kg" + (char)('1' + (from >> 3)) : "Kc" + (char)('1' + (from >> 3)));
      }

      return out;
   }
}
