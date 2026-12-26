package dev.venti.modules.chess.engine;

import static dev.venti.modules.chess.engine.Board.*;

public final class Search {
   public static final int INF = 32000;
   public static final int MATE = 31000;
   public static final int MAX_PLY = 120;
   private static final int EXACT = 1;
   private static final int LOWER = 2;
   private static final int UPPER = 3;
   private static final int[][] LMR = new int[64][64];

   static {
      for (int d = 1; d < 64; d++) {
         for (int m = 1; m < 64; m++) {
            LMR[d][m] = (int)(0.75 + Math.log(d) * Math.log(m) / 2.25);
         }
      }
   }

   private final int ttSize;
   private final long[] ttKey;
   private final long[] ttData;
   private int exclude;
   private final int[][] killers = new int[MAX_PLY + 8][2];
   private final int[][][] history = new int[2][64][64];
   private final int[][] moveBuf = new int[MAX_PLY + 8][256];
   private final int[][] scoreBuf = new int[MAX_PLY + 8][256];
   private final int[][] pv = new int[MAX_PLY + 8][MAX_PLY + 8];
   private final int[] pvLen = new int[MAX_PLY + 8];
   private final int[] staticEval = new int[MAX_PLY + 8];
   private Board b;
   private volatile boolean stop;
   private long deadline;
   private long softDeadline;
   private long nodes;
   private int noise;
   private long noiseSeed;
   private int rootBest;
   private int rootScore;

   public record Result(int move, int score, int depth, long nodes, int[] pv) {
   }

   public Search() {
      this(21);
   }

   public Search(int bits) {
      this.ttSize = 1 << bits;
      this.ttKey = new long[this.ttSize];
      this.ttData = new long[this.ttSize];
   }

   public int see(Board board, int m) {
      this.b = board;
      return this.see(m);
   }

   public Result think(Board board, int maxDepth, long timeMs, int noiseCp, long seed, java.util.function.Consumer<Result> progress, int excludeMove) {
      this.exclude = excludeMove;
      try {
         return this.think(board, maxDepth, timeMs, noiseCp, seed, progress);
      } finally {
         this.exclude = 0;
      }
   }

   public void stop() {
      this.stop = true;
   }

   public void clear() {
      java.util.Arrays.fill(this.ttKey, 0L);
      java.util.Arrays.fill(this.ttData, 0L);
      for (int[][] h : this.history) {
         for (int[] r : h) {
            java.util.Arrays.fill(r, 0);
         }
      }
   }

   public Result think(Board board, int maxDepth, long timeMs, int noiseCp, long seed, java.util.function.Consumer<Result> progress) {
      this.b = board;
      this.b.ply = 0;
      this.stop = false;
      this.nodes = 0L;
      this.noise = noiseCp;
      this.noiseSeed = seed;
      long now = System.currentTimeMillis();
      this.deadline = now + timeMs;
      this.softDeadline = now + timeMs / 2;
      for (int[] k : this.killers) {
         k[0] = 0;
         k[1] = 0;
      }

      for (int[][] h : this.history) {
         for (int[] r : h) {
            for (int i = 0; i < 64; i++) {
               r[i] /= 8;
            }
         }
      }

      int[] all = new int[256];
      int total = board.legalMoves(all);
      int[] legal = new int[256];
      int n = 0;
      for (int i = 0; i < total; i++) {
         if (all[i] != this.exclude) {
            legal[n++] = all[i];
         }
      }

      if (n == 0) {
         return new Result(0, board.inCheck() ? -MATE : 0, 0, 0L, new int[0]);
      }

      Result best = new Result(legal[0], 0, 0, 0L, new int[]{legal[0]});
      if (n == 1 && maxDepth > 2) {
         maxDepth = Math.min(maxDepth, 4);
      }

      int score = 0;
      for (int depth = 1; depth <= Math.min(maxDepth, MAX_PLY - 10); depth++) {
         this.rootBest = 0;
         int window = 25;
         int alpha = depth >= 5 ? score - window : -INF;
         int beta = depth >= 5 ? score + window : INF;
         int s;
         while (true) {
            s = this.negamax(depth, alpha, beta, 0, true);
            if (this.stop) {
               break;
            }

            if (s <= alpha) {
               alpha = Math.max(-INF, alpha - window);
               window *= 2;
            } else if (s >= beta) {
               beta = Math.min(INF, beta + window);
               window *= 2;
            } else {
               break;
            }

            if (window > 1000) {
               alpha = -INF;
               beta = INF;
            }
         }

         if (this.stop) {
            if (this.rootBest != 0) {
               best = new Result(this.rootBest, this.rootScore, best.depth(), this.nodes, best.pv());
            }

            break;
         }

         score = s;
         int[] line = java.util.Arrays.copyOf(this.pv[0], this.pvLen[0]);
         int mv = line.length > 0 ? line[0] : this.rootBest;
         if (mv == 0) {
            mv = best.move();
         }

         best = new Result(mv, score, depth, this.nodes, line);
         if (progress != null) {
            progress.accept(best);
         }

         if (Math.abs(score) > MATE - 200 && depth > 6) {
            break;
         }

         if (System.currentTimeMillis() > this.softDeadline) {
            break;
         }
      }

      return best;
   }

   private void checkTime() {
      if ((this.nodes & 2047L) == 0L && System.currentTimeMillis() > this.deadline) {
         this.stop = true;
      }
   }

   private int evaluate() {
      int e = Eval.evaluate(this.b);
      if (this.noise > 0) {
         long h = (this.b.key ^ this.noiseSeed) * 0x9E3779B97F4A7C15L;
         h ^= h >>> 29;
         e += (int)((h & 0xFFFF) * (2L * this.noise + 1L) / 65536L) - this.noise;
      }

      return e;
   }

   private int negamax(int depth, int alpha, int beta, int ply, boolean allowNull) {
      this.pvLen[ply] = ply;
      boolean pvNode = beta - alpha > 1;
      boolean root = ply == 0;
      if (!root) {
         if (this.b.halfmove >= 100 || this.b.repetition() || this.b.insufficientMaterial()) {
            return 0;
         }

         alpha = Math.max(alpha, -MATE + ply);
         beta = Math.min(beta, MATE - ply - 1);
         if (alpha >= beta) {
            return alpha;
         }
      }

      boolean inCheck = this.b.inCheck();
      if (inCheck) {
         depth++;
      }

      if (depth <= 0) {
         return this.quiesce(alpha, beta, ply);
      }

      if (ply >= MAX_PLY) {
         return this.evaluate();
      }

      this.nodes++;
      this.checkTime();
      if (this.stop) {
         return 0;
      }

      int idx = (int)(this.b.key & (this.ttSize - 1));
      int ttMove = 0;
      if (this.ttKey[idx] == this.b.key) {
         long d = this.ttData[idx];
         ttMove = (int)(d & 0xFFFFF);
         int ttScore = fromTT((int)((d >>> 20) & 0xFFFF) - 32768, ply);
         int ttDepth = (int)((d >>> 36) & 0xFF);
         int flag = (int)((d >>> 44) & 3);
         if (!pvNode && ttDepth >= depth) {
            if (flag == EXACT || flag == LOWER && ttScore >= beta || flag == UPPER && ttScore <= alpha) {
               return ttScore;
            }
         }
      }

      int eval = inCheck ? -INF : this.evaluate();
      this.staticEval[ply] = eval;
      boolean improving = !inCheck && ply >= 2 && eval > this.staticEval[ply - 2];
      if (!pvNode && !inCheck) {
         if (depth <= 7 && eval - 75 * (improving ? depth - 1 : depth) >= beta && Math.abs(beta) < MATE - 200) {
            return eval;
         }

         if (allowNull && depth >= 3 && eval >= beta && this.b.hasNonPawn(this.b.side)) {
            int r = 3 + depth / 4 + Math.min(3, (eval - beta) / 200);
            this.b.makeNull();
            int s = -this.negamax(depth - 1 - r, -beta, -beta + 1, ply + 1, false);
            this.b.unmakeNull();
            if (this.stop) {
               return 0;
            }

            if (s >= beta) {
               return Math.abs(s) > MATE - 200 ? beta : s;
            }
         }

         if (depth <= 3 && eval + 200 + 150 * depth <= alpha) {
            int q = this.quiesce(alpha, alpha + 1, ply);
            if (q <= alpha) {
               return q;
            }
         }
      }

      if (ttMove == 0 && depth >= 6 && pvNode) {
         this.negamax(depth - 4, alpha, beta, ply, false);
         if (this.ttKey[idx] == this.b.key) {
            ttMove = (int)(this.ttData[idx] & 0xFFFFF);
         }
      }

      int[] moves = this.moveBuf[ply];
      int[] scores = this.scoreBuf[ply];
      int n = this.b.generate(moves, false);
      this.score(moves, scores, n, ttMove, ply);
      int best = -INF;
      int bestMove = 0;
      int legal = 0;
      int quiets = 0;
      int origAlpha = alpha;
      for (int i = 0; i < n; i++) {
         pick(moves, scores, i, n);
         int m = moves[i];
         if (root && m == this.exclude) {
            continue;
         }

         boolean quiet = (flags(m) & FLAG_CAPTURE) == 0 && promo(m) == 0;
         if (!root && legal > 0 && !inCheck && best > -MATE + 200 && quiet) {
            if (depth <= 5 && quiets > 3 + depth * depth / (improving ? 1 : 2)) {
               continue;
            }

            if (depth <= 4 && eval + 90 + 110 * depth <= alpha) {
               continue;
            }
         }

         if (!root && legal > 0 && !inCheck && !quiet && depth <= 4 && (flags(m) & FLAG_EP) == 0 && promo(m) == 0 && this.see(m) < -90 * depth) {
            continue;
         }

         if (!this.b.make(m)) {
            continue;
         }

         legal++;
         if (quiet) {
            quiets++;
         }

         boolean givesCheck = this.b.inCheck();
         int s;
         if (legal == 1) {
            s = -this.negamax(depth - 1, -beta, -alpha, ply + 1, true);
         } else {
            int r = 0;
            if (depth >= 3 && legal > (pvNode ? 3 : 1) && quiet && !inCheck && !givesCheck) {
               r = LMR[Math.min(depth, 63)][Math.min(legal, 63)];
               if (!pvNode) {
                  r++;
               }

               if (!improving) {
                  r++;
               }

               if (m == this.killers[ply][0] || m == this.killers[ply][1]) {
                  r -= 2;
               }

               r -= Math.max(-2, Math.min(2, this.history[this.b.side ^ 1][from(m)][to(m)] / 4000));
               r = Math.max(0, Math.min(depth - 2, r));
            }

            s = -this.negamax(depth - 1 - r, -alpha - 1, -alpha, ply + 1, true);
            if (s > alpha && r > 0) {
               s = -this.negamax(depth - 1, -alpha - 1, -alpha, ply + 1, true);
            }

            if (s > alpha && s < beta) {
               s = -this.negamax(depth - 1, -beta, -alpha, ply + 1, true);
            }
         }

         this.b.unmake();
         if (this.stop) {
            return 0;
         }

         if (s > best) {
            best = s;
            bestMove = m;
            if (s > alpha) {
               alpha = s;
               this.pv[ply][ply] = m;
               System.arraycopy(this.pv[ply + 1], ply + 1, this.pv[ply], ply + 1, this.pvLen[ply + 1] - ply - 1);
               this.pvLen[ply] = Math.max(ply + 1, this.pvLen[ply + 1]);
               if (root) {
                  this.rootBest = m;
                  this.rootScore = s;
               }

               if (s >= beta) {
                  if (quiet) {
                     if (this.killers[ply][0] != m) {
                        this.killers[ply][1] = this.killers[ply][0];
                        this.killers[ply][0] = m;
                     }

                     int bonus = Math.min(depth * depth, 400);
                     int us = this.b.side;
                     int[] h = this.history[us][from(m)];
                     h[to(m)] += bonus - h[to(m)] * bonus / 16384;
                     for (int j = 0; j < i; j++) {
                        int q = moves[j];
                        if ((flags(q) & FLAG_CAPTURE) == 0 && promo(q) == 0) {
                           int[] hq = this.history[us][from(q)];
                           hq[to(q)] -= bonus + hq[to(q)] * bonus / 16384;
                        }
                     }
                  }

                  break;
               }
            }
         }
      }

      if (legal == 0) {
         return inCheck ? -MATE + ply : 0;
      }

      int flag = best >= beta ? LOWER : best > origAlpha ? EXACT : UPPER;
      this.ttKey[idx] = this.b.key;
      this.ttData[idx] = (bestMove & 0xFFFFFL) | ((long)(toTT(best, ply) + 32768) & 0xFFFFL) << 20 | ((long)Math.min(depth, 255) & 0xFFL) << 36 | (long)flag << 44;
      return best;
   }

   private int quiesce(int alpha, int beta, int ply) {
      this.nodes++;
      this.checkTime();
      if (this.stop) {
         return 0;
      }

      this.pvLen[ply] = ply;
      if (ply >= MAX_PLY) {
         return this.evaluate();
      }

      boolean inCheck = this.b.inCheck();
      int standPat = inCheck ? -MATE + ply : this.evaluate();
      if (!inCheck) {
         if (standPat >= beta) {
            return standPat;
         }

         if (standPat > alpha) {
            alpha = standPat;
         }
      }

      int[] moves = this.moveBuf[ply];
      int[] scores = this.scoreBuf[ply];
      int n = this.b.generate(moves, !inCheck);
      this.score(moves, scores, n, 0, ply);
      int best = standPat;
      int legal = 0;
      for (int i = 0; i < n; i++) {
         pick(moves, scores, i, n);
         int m = moves[i];
         if (!inCheck) {
            int victim = (flags(m) & FLAG_EP) != 0 ? PAWN : this.b.piece[to(m)];
            int gain = (victim >= 0 ? Eval.SEE_VALUE[victim] : 0) + (promo(m) != 0 ? 850 : 0);
            if (standPat + gain + 200 <= alpha && promo(m) == 0) {
               continue;
            }

            if (promo(m) == 0 && this.see(m) < 0) {
               continue;
            }
         }

         if (!this.b.make(m)) {
            continue;
         }

         legal++;
         int s = -this.quiesce(-beta, -alpha, ply + 1);
         this.b.unmake();
         if (this.stop) {
            return 0;
         }

         if (s > best) {
            best = s;
            if (s > alpha) {
               alpha = s;
               if (s >= beta) {
                  break;
               }
            }
         }
      }

      if (inCheck && legal == 0) {
         return -MATE + ply;
      }

      return best;
   }

   private void score(int[] moves, int[] scores, int n, int ttMove, int ply) {
      int us = this.b.side;
      for (int i = 0; i < n; i++) {
         int m = moves[i];
         if (m == ttMove) {
            scores[i] = 10_000_000;
         } else if ((flags(m) & FLAG_CAPTURE) != 0) {
            int victim = (flags(m) & FLAG_EP) != 0 ? PAWN : this.b.piece[to(m)];
            int attacker = this.b.piece[from(m)];
            scores[i] = 1_000_000 + Eval.SEE_VALUE[victim] * 10 - Eval.SEE_VALUE[attacker] / 10 + (promo(m) == QUEEN ? 9000 : 0);
         } else if (promo(m) == QUEEN) {
            scores[i] = 950_000;
         } else if (promo(m) != 0) {
            scores[i] = -100_000;
         } else if (m == this.killers[ply][0]) {
            scores[i] = 900_000;
         } else if (m == this.killers[ply][1]) {
            scores[i] = 800_000;
         } else {
            scores[i] = this.history[us][from(m)][to(m)];
         }
      }
   }

   private static void pick(int[] moves, int[] scores, int i, int n) {
      int bi = i;
      for (int j = i + 1; j < n; j++) {
         if (scores[j] > scores[bi]) {
            bi = j;
         }
      }

      if (bi != i) {
         int t = moves[i];
         moves[i] = moves[bi];
         moves[bi] = t;
         t = scores[i];
         scores[i] = scores[bi];
         scores[bi] = t;
      }
   }

   public int see(int m) {
      int from = from(m);
      int to = to(m);
      int victim = this.b.piece[to];
      int[] gain = new int[32];
      int d = 0;
      long occ = this.b.all;
      int attacker = this.b.piece[from];
      gain[0] = victim >= 0 ? Eval.SEE_VALUE[victim] : 0;
      int side = this.b.side;
      long fromBit = 1L << from;
      long bishops = this.b.bb[0][BISHOP] | this.b.bb[1][BISHOP] | this.b.bb[0][QUEEN] | this.b.bb[1][QUEEN];
      long rooks = this.b.bb[0][ROOK] | this.b.bb[1][ROOK] | this.b.bb[0][QUEEN] | this.b.bb[1][QUEEN];
      long attackers = this.b.attackersTo(to, occ);
      while (true) {
         d++;
         gain[d] = Eval.SEE_VALUE[attacker] - gain[d - 1];
         occ ^= fromBit;
         attackers &= ~fromBit;
         attackers |= bishopAttacks(to, occ) & bishops & occ | rookAttacks(to, occ) & rooks & occ;
         side ^= 1;
         long mine = attackers & this.b.occ[side] & occ;
         if (mine == 0L) {
            break;
         }

         fromBit = 0L;
         for (int p = PAWN; p <= KING; p++) {
            long x = mine & this.b.bb[side][p];
            if (x != 0L) {
               fromBit = x & -x;
               attacker = p;
               break;
            }
         }

         if (attacker == KING && (attackers & this.b.occ[side ^ 1] & occ & ~fromBit) != 0L) {
            break;
         }

         if (d >= 30) {
            break;
         }
      }

      while (--d > 0) {
         gain[d - 1] = -Math.max(-gain[d - 1], gain[d]);
      }

      return gain[0];
   }

   private static int toTT(int s, int ply) {
      if (s > MATE - 200) {
         return s + ply;
      }

      if (s < -MATE + 200) {
         return s - ply;
      }

      return s;
   }

   private static int fromTT(int s, int ply) {
      if (s > MATE - 200) {
         return s - ply;
      }

      if (s < -MATE + 200) {
         return s + ply;
      }

      return s;
   }
}
