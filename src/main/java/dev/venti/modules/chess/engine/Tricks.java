package dev.venti.modules.chess.engine;

import static dev.venti.modules.chess.engine.Board.*;

import java.util.function.BooleanSupplier;

public final class Tricks {
   private Tricks() {
   }

   public static boolean sacrifice(Board before, int move, Search search) {
      Board after = before.copy();
      if (!after.make(move)) {
         return false;
      }

      after.ply = 0;
      int to = to(move);
      int piece = after.piece[to];
      if (piece == PAWN || piece == KING || piece == EMPTY) {
         return false;
      }

      int gained = (flags(move) & FLAG_CAPTURE) != 0 && (flags(move) & FLAG_EP) == 0 ? Eval.SEE_VALUE[before.piece[to]] : 0;
      int[] buf = new int[256];
      int n = after.legalMoves(buf);
      int worst = 0;
      for (int i = 0; i < n; i++) {
         int m = buf[i];
         if (to(m) == to && (flags(m) & FLAG_CAPTURE) != 0) {
            worst = Math.max(worst, search.see(after, m));
         }
      }

      return worst - gained >= 200;
   }

   public static int baitGain(Board after, Search search, long ms, int maxChecks) {
      Board ref = after.copy();
      ref.ply = 0;
      int base = -search.think(ref, 64, ms, 0, 0L, null).score();
      int[] buf = new int[256];
      int n = after.legalMoves(buf);
      int[] caps = new int[n];
      int[] vals = new int[n];
      int c = 0;
      for (int i = 0; i < n; i++) {
         int m = buf[i];
         if ((flags(m) & FLAG_CAPTURE) == 0 || (flags(m) & FLAG_EP) != 0) {
            continue;
         }

         int victim = Eval.SEE_VALUE[after.piece[to(m)]];
         int attacker = Eval.SEE_VALUE[after.piece[from(m)]];
         if (victim >= 300 && victim >= attacker - 50) {
            caps[c] = m;
            vals[c] = victim;
            c++;
         }
      }

      int best = 0;
      for (int k = 0; k < Math.min(c, maxChecks); k++) {
         int top = k;
         for (int j = k + 1; j < c; j++) {
            if (vals[j] > vals[top]) {
               top = j;
            }
         }

         int tm = caps[k];
         caps[k] = caps[top];
         caps[top] = tm;
         int tv = vals[k];
         vals[k] = vals[top];
         vals[top] = tv;
         Board x = after.copy();
         if (!x.make(caps[k])) {
            continue;
         }

         x.ply = 0;
         int score = search.think(x, 64, ms, 0, 0L, null).score();
         int gain = score - base;
         if (gain >= 250 && score >= 150) {
            best = Math.max(best, gain);
         }
      }

      return best;
   }

   public static Search.Result choose(Board board, Search.Result normal, String style, Search search, int margin, long budgetMs, BooleanSupplier cancelled) {
      if (normal.move() == 0 || style == null || style.equals("Venti")) {
         return normal;
      }

      long end = System.currentTimeMillis() + budgetMs;
      int best = normal.score();
      if (Math.abs(best) > Search.MATE - 200) {
         return normal;
      }

      int[] buf = new int[256];
      int n = board.legalMoves(buf);
      int pick = 0;
      int pickScore = Integer.MIN_VALUE;
      int pickValue = 0;
      boolean brilliant = style.equals("Brilliant Hunter");
      long perMove = Math.max(25L, budgetMs / Math.max(4, brilliant ? 6 : n));
      for (int i = 0; i < n && System.currentTimeMillis() < end; i++) {
         if (cancelled.getAsBoolean()) {
            return normal;
         }

         int m = buf[i];
         if (brilliant && !sacrifice(board, m, search)) {
            continue;
         }

         Board after = board.copy();
         if (!after.make(m)) {
            continue;
         }

         after.ply = 0;
         int score = -search.think(after.copy(), brilliant ? 64 : 5, perMove, 0, 0L, null).score();
         if (score < best - (brilliant ? margin * 2 : margin) || score < (brilliant ? -25 : -40)) {
            continue;
         }

         int value;
         if (brilliant) {
            value = 1000 + score;
         } else {
            if (System.currentTimeMillis() > end) {
               break;
            }

            int bait = baitGain(after, search, Math.max(20L, perMove / 2L), 2);
            if (bait <= 0) {
               continue;
            }

            value = bait + score;
         }

         if (value > pickValue || value == pickValue && score > pickScore) {
            pick = m;
            pickScore = score;
            pickValue = value;
         }
      }

      if (pick == 0 || cancelled.getAsBoolean()) {
         return normal;
      }

      return new Search.Result(pick, pickScore, normal.depth(), normal.nodes(), new int[]{pick});
   }
}
