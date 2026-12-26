package dev.venti.modules.chess.engine;

import static dev.venti.modules.chess.engine.Board.*;

import java.util.List;

public final class Analysis {
   public enum Label {
      BRILLIANT("Brilliant", "!!", 0xFF22C3B5),
      GREAT("Great", "!", 0xFF5E8FDA),
      TRICKY("Tricky", "~", 0xFFB46CE0),
      BEST("Best", "*", 0xFF7DB84A),
      BOOK("Book", "bk", 0xFFA8865F),
      EXCELLENT("Excellent", "+", 0xFF8CC063),
      GOOD("Good", "ok", 0xFF97AE84),
      FORCED("Forced", ">", 0xFF9A9A9A),
      INACCURACY("Inaccuracy", "?!", 0xFFEDC25A),
      MISTAKE("Mistake", "?", 0xFFE8912F),
      MISS("Miss", "x", 0xFFEA6A55),
      BLUNDER("Blunder", "??", 0xFFD23B36);

      public final String title;
      public final String symbol;
      public final int color;

      Label(String title, String symbol, int color) {
         this.title = title;
         this.symbol = symbol;
         this.color = color;
      }
   }

   public record MoveReview(Label label, int played, String playedSan, int best, String bestSan, int evalBefore, int evalAfter, double loss) {
   }

   private final List<Integer> moves;
   private final long timeMs;
   private final int from;
   private final int base;
   private final Search search = new Search(20);
   private final MoveReview[] reviews;
   private final int[] whiteEvals;
   private volatile int done;
   private volatile boolean cancelled;
   private volatile boolean finished;
   private double whiteAccuracy;
   private double blackAccuracy;

   public Analysis(List<Integer> moves, long timeMs) {
      this(moves, timeMs, 0, null);
   }

   public Analysis(List<Integer> moves, long timeMs, int from, Analysis seed) {
      this.moves = List.copyOf(moves);
      this.timeMs = timeMs;
      this.reviews = new MoveReview[this.moves.size()];
      this.whiteEvals = new int[this.moves.size() + 1];
      int start = Math.max(0, Math.min(from, this.moves.size()));
      this.base = start;
      if (seed != null && seed.base == start) {
         int k = start;
         while (k < this.moves.size() && k < seed.moves.size() && seed.reviews[k] != null && seed.moves.subList(0, k + 1).equals(this.moves.subList(0, k + 1))) {
            this.reviews[k] = seed.reviews[k];
            this.whiteEvals[k] = seed.whiteEvals[k];
            this.whiteEvals[k + 1] = seed.whiteEvals[k + 1];
            k++;
         }

         start = k;
      }

      this.from = start;
      this.done = start;
   }

   public int base() {
      return this.base;
   }

   public int size() {
      return this.moves.size();
   }

   public int done() {
      return this.done;
   }

   public boolean finished() {
      return this.finished;
   }

   public void cancel() {
      this.cancelled = true;
      this.search.stop();
   }

   public MoveReview review(int i) {
      return i >= 0 && i < this.reviews.length ? this.reviews[i] : null;
   }

   public boolean evalReady(int ply) {
      return ply <= this.done;
   }

   public int whiteEval(int ply) {
      return ply >= 0 && ply < this.whiteEvals.length ? this.whiteEvals[ply] : 0;
   }

   public double accuracy(int color) {
      return color == WHITE ? this.whiteAccuracy : this.blackAccuracy;
   }

   public int elo(int color) {
      int moves = 0;
      for (int i = color; i < this.reviews.length; i += 2) {
         if (this.reviews[i] != null && this.reviews[i].label() != Label.BOOK && this.reviews[i].label() != Label.FORCED) {
            moves++;
         }
      }

      if (moves == 0) {
         return 0;
      }

      double acc = this.accuracy(color);
      double[][] curve = {{0, 100}, {40, 250}, {50, 400}, {60, 700}, {70, 1050}, {75, 1300}, {80, 1550}, {85, 1850}, {90, 2200}, {94, 2500}, {97, 2800}, {99, 3050}, {100, 3200}};
      double elo = 100;
      for (int k = 1; k < curve.length; k++) {
         if (acc <= curve[k][0]) {
            double t = (acc - curve[k - 1][0]) / (curve[k][0] - curve[k - 1][0]);
            elo = curve[k - 1][1] + t * (curve[k][1] - curve[k - 1][1]);
            break;
         }
      }

      elo -= 70 * this.count(color, Label.BLUNDER) + 25 * this.count(color, Label.MISTAKE) + 20 * this.count(color, Label.MISS);
      elo += 45 * this.count(color, Label.BRILLIANT) + 20 * this.count(color, Label.GREAT) + 10 * this.count(color, Label.TRICKY);
      double weight = Math.min(1.0, moves / 18.0);
      elo = 1200 + (elo - 1200) * weight;
      return (int)Math.max(100, Math.min(3200, Math.round(elo / 25.0) * 25));
   }

   public int count(int color, Label label) {
      int n = 0;
      for (int i = color; i < this.reviews.length; i += 2) {
         if (this.reviews[i] != null && this.reviews[i].label() == label) {
            n++;
         }
      }

      return n;
   }

   public void run() {
      int n = this.moves.size();
      Game game = new Game();
      int[] buf = new int[256];
      double[] accSum = new double[2];
      int[] accCount = new int[2];
      int prevScore = 0;
      int prevBest = 0;
      int prevLegal = 0;
      Board prevBoard = null;
      String prevPlayedSan = "";
      String prevBestSan = "";
      Label previous = null;
      for (int k = 0; k < this.from; k++) {
         game.play(this.moves.get(k));
      }

      for (int i = this.from; i <= n; i++) {
         if (this.cancelled) {
            return;
         }

         Board board = game.board();
         int legal = board.legalMoves(buf);
         boolean book = i > 0 && Book.inBook(this.moves, i);
         int score;
         int best;
         if (legal == 0) {
            score = board.inCheck() ? -Search.MATE : 0;
            best = 0;
         } else if (board.halfmove >= 100 || board.repetitionCount() >= 3 || board.insufficientMaterial()) {
            score = 0;
            best = buf[0];
         } else {
            Board copy = board.copy();
            copy.ply = 0;
            Search.Result r = this.search.think(copy, 64, this.timeMs, 0, 0L, null);
            score = r.score();
            best = r.move();
         }

         this.whiteEvals[i] = cp(board.side == WHITE ? score : -score);
         if (i > this.from) {
            Label label = book ? Label.BOOK : this.label(prevBoard, this.moves.get(i - 1), prevBest, prevLegal, prevScore, score, previous);
            int mover = prevBoard.side;
            int beforeCp = cp(prevScore);
            int afterCp = cp(-score);
            double loss = Math.max(0.0, wp(beforeCp) - wp(afterCp));
            double acc = 103.1668 * Math.exp(-0.04354 * loss * 100.0) - 3.1669;
            accSum[mover] += Math.max(0.0, Math.min(100.0, acc));
            accCount[mover]++;
            this.whiteAccuracy = accCount[0] == 0 ? 0.0 : accSum[0] / accCount[0];
            this.blackAccuracy = accCount[1] == 0 ? 0.0 : accSum[1] / accCount[1];
            int wb = mover == WHITE ? beforeCp : -beforeCp;
            int wa = mover == WHITE ? afterCp : -afterCp;
            this.reviews[i - 1] = new MoveReview(label, this.moves.get(i - 1), prevPlayedSan, prevBest, prevBestSan, wb, wa, loss);
            previous = label;
            this.done = i;
         }

         if (i < n) {
            int move = this.moves.get(i);
            prevBoard = board.copy();
            prevBoard.ply = 0;
            prevScore = score;
            prevBest = best;
            prevLegal = legal;
            prevPlayedSan = game.san(move);
            prevBestSan = best != 0 ? game.san(best) : "";
            if (!game.play(move)) {
               break;
            }
         }
      }

      this.done = n;
      this.finished = true;
   }

   private Label label(Board before, int played, int best, int legal, int scoreBefore, int scoreAfter, Label previous) {
      int beforeCp = cp(scoreBefore);
      int afterCp = cp(-scoreAfter);
      double wpBefore = wp(beforeCp);
      double wpAfter = wp(afterCp);
      double loss = Math.max(0.0, wpBefore - wpAfter);
      Label label = null;
      if (legal == 1) {
         return Label.FORCED;
      } else if (played == best || loss <= 0.006) {
         label = Label.BEST;
         if (Tricks.sacrifice(before, played, this.search) && wpAfter >= 0.5 && wpBefore < 0.92) {
            label = Label.BRILLIANT;
         } else if (wpBefore < 0.97 && !this.cancelled) {
            Search.Result second = this.search.think(before.copy(), 64, Math.max(80L, this.timeMs / 2L), 0, 0L, null, played);
            double wpSecond = wp(cp(second.score()));
            if (second.move() != 0 && wpBefore - wpSecond >= 0.22 && wpAfter >= 0.35) {
               label = Label.GREAT;
            }
         }
      } else if (loss < 0.02) {
         label = Label.EXCELLENT;
      }

      if ((label == Label.BEST || label == Label.EXCELLENT) && wpBefore < 0.95 && !this.cancelled) {
         Board after = before.copy();
         if (after.make(played)) {
            after.ply = 0;
            if (Tricks.baitGain(after, this.search, Math.max(40L, this.timeMs / 4L), 2) > 0) {
               label = Label.TRICKY;
            }
         }
      }

      if (label != null) {
         return this.finishLabel(label, beforeCp, afterCp, wpBefore, previous);
      } else if (loss < 0.05) {
         label = Label.GOOD;
      } else if (loss < 0.10) {
         label = Label.INACCURACY;
      } else if (loss < 0.20) {
         label = Label.MISTAKE;
      } else {
         label = Label.BLUNDER;
      }

      return this.finishLabel(label, beforeCp, afterCp, wpBefore, previous);
   }

   private Label finishLabel(Label label, int beforeCp, int afterCp, double wpBefore, Label previous) {
      if (afterCp <= -2000 && beforeCp > -2000 && label.ordinal() >= Label.INACCURACY.ordinal()) {
         label = Label.BLUNDER;
      }

      if ((label == Label.INACCURACY || label == Label.MISTAKE) && (previous == Label.MISTAKE || previous == Label.BLUNDER) && wpBefore >= 0.7) {
         label = Label.MISS;
      }

      return label;
   }

   private static int cp(int score) {
      if (Math.abs(score) > Search.MATE - 200) {
         int plies = Search.MATE - Math.abs(score);
         return Integer.signum(score) * (3000 - plies * 10);
      }

      return Math.max(-2500, Math.min(2500, score));
   }

   private static double wp(int cp) {
      return 1.0 / (1.0 + Math.exp(-0.00368208 * cp));
   }

   public static boolean isMate(int whiteCp) {
      return Math.abs(whiteCp) > 2000;
   }

   public static int mateIn(int whiteCp) {
      return (3000 - Math.abs(whiteCp)) / 10 / 2 + 1;
   }
}
