package dev.venti.modules.chess.engine;

import static dev.venti.modules.chess.engine.Board.*;

public final class Eval {
   static final int[] MG_VALUE = {82, 337, 365, 477, 1025, 0};
   static final int[] EG_VALUE = {94, 281, 297, 512, 936, 0};
   public static final int[] SEE_VALUE = {100, 320, 330, 500, 950, 20000};
   static final int[] PHASE = {0, 1, 1, 2, 4, 0};
   static final int[][] MG_TABLE = {
      {
         0, 0, 0, 0, 0, 0, 0, 0,
         98, 134, 61, 95, 68, 126, 34, -11,
         -6, 7, 26, 31, 65, 56, 25, -20,
         -14, 13, 6, 21, 23, 12, 17, -23,
         -27, -2, -5, 12, 17, 6, 10, -25,
         -26, -4, -4, -10, 3, 3, 33, -12,
         -35, -1, -20, -23, -15, 24, 38, -22,
         0, 0, 0, 0, 0, 0, 0, 0
      },
      {
         -167, -89, -34, -49, 61, -97, -15, -107,
         -73, -41, 72, 36, 23, 62, 7, -17,
         -47, 60, 37, 65, 84, 129, 73, 44,
         -9, 17, 19, 53, 37, 69, 18, 22,
         -13, 4, 16, 13, 28, 19, 21, -8,
         -23, -9, 12, 10, 19, 17, 25, -16,
         -29, -53, -12, -3, -1, 18, -14, -19,
         -105, -21, -58, -33, -17, -28, -19, -23
      },
      {
         -29, 4, -82, -37, -25, -42, 7, -8,
         -26, 16, -18, -13, 30, 59, 18, -47,
         -16, 37, 43, 40, 35, 50, 37, -2,
         -4, 5, 19, 50, 37, 37, 7, -2,
         -6, 13, 13, 26, 34, 12, 10, 4,
         0, 15, 15, 15, 14, 27, 18, 10,
         4, 15, 16, 0, 7, 21, 33, 1,
         -33, -3, -14, -21, -13, -12, -39, -21
      },
      {
         32, 42, 32, 51, 63, 9, 31, 43,
         27, 32, 58, 62, 80, 67, 26, 44,
         -5, 19, 26, 36, 17, 45, 61, 16,
         -24, -11, 7, 26, 24, 35, -8, -20,
         -36, -26, -12, -1, 9, -7, 6, -23,
         -45, -25, -16, -17, 3, 0, -5, -33,
         -44, -16, -20, -9, -1, 11, -6, -71,
         -19, -13, 1, 17, 16, 7, -37, -26
      },
      {
         -28, 0, 29, 12, 59, 44, 43, 45,
         -24, -39, -5, 1, -16, 57, 28, 54,
         -13, -17, 7, 8, 29, 56, 47, 57,
         -27, -27, -16, -16, -1, 17, -2, 1,
         -9, -26, -9, -10, -2, -4, 3, -3,
         -14, 2, -11, -2, -5, 2, 14, 5,
         -35, -8, 11, 2, 8, 15, -3, 1,
         -1, -18, -9, 10, -15, -25, -31, -50
      },
      {
         -65, 23, 16, -15, -56, -34, 2, 13,
         29, -1, -20, -7, -8, -4, -38, -29,
         -9, 24, 2, -16, -20, 6, 22, -22,
         -17, -20, -12, -27, -30, -25, -14, -36,
         -49, -1, -27, -39, -46, -44, -33, -51,
         -14, -14, -22, -46, -44, -30, -15, -27,
         1, 7, -8, -64, -43, -16, 9, 8,
         -15, 36, 12, -54, 8, -28, 24, 14
      }
   };
   static final int[][] EG_TABLE = {
      {
         0, 0, 0, 0, 0, 0, 0, 0,
         178, 173, 158, 134, 147, 132, 165, 187,
         94, 100, 85, 67, 56, 53, 82, 84,
         32, 24, 13, 5, -2, 4, 17, 17,
         13, 9, -3, -7, -7, -8, 3, -1,
         4, 7, -6, 1, 0, -5, -1, -8,
         13, 8, 8, 10, 13, 0, 2, -7,
         0, 0, 0, 0, 0, 0, 0, 0
      },
      {
         -58, -38, -13, -28, -31, -27, -63, -99,
         -25, -8, -25, -2, -9, -25, -24, -52,
         -24, -20, 10, 9, -1, -9, -19, -41,
         -17, 3, 22, 22, 22, 11, 8, -18,
         -18, -6, 16, 25, 16, 17, 4, -18,
         -23, -3, -1, 15, 10, -3, -20, -22,
         -42, -20, -10, -5, -2, -20, -23, -44,
         -29, -51, -23, -15, -22, -18, -50, -64
      },
      {
         -14, -21, -11, -8, -7, -9, -17, -24,
         -8, -4, 7, -12, -3, -13, -4, -14,
         2, -8, 0, -1, -2, 6, 0, 4,
         -3, 9, 12, 9, 14, 10, 3, 2,
         -6, 3, 13, 19, 7, 10, -3, -9,
         -12, -3, 8, 10, 13, 3, -7, -15,
         -14, -18, -7, -1, 4, -9, -15, -27,
         -23, -9, -23, -5, -9, -16, -5, -17
      },
      {
         13, 10, 18, 15, 12, 12, 8, 5,
         11, 13, 13, 11, -3, 3, 8, 3,
         7, 7, 7, 5, 4, -3, -5, -3,
         4, 3, 13, 1, 2, 1, -1, 2,
         3, 5, 8, 4, -5, -6, -8, -11,
         -4, 0, -5, -1, -7, -12, -8, -16,
         -6, -6, 0, 2, -9, -9, -11, -3,
         -9, 2, 3, -1, -5, -13, 4, -20
      },
      {
         -9, 22, 22, 27, 27, 19, 10, 20,
         -17, 20, 32, 41, 58, 25, 30, 0,
         -20, 6, 9, 49, 47, 35, 19, 9,
         3, 22, 24, 45, 57, 40, 57, 36,
         -18, 28, 19, 47, 31, 34, 39, 23,
         -16, -27, 15, 6, 9, 17, 10, 5,
         -22, -23, -30, -16, -16, -23, -36, -32,
         -33, -28, -22, -43, -5, -32, -20, -41
      },
      {
         -74, -35, -18, -18, -11, 15, 4, -17,
         -12, 17, 14, 17, 17, 38, 23, 11,
         10, 17, 23, 15, 20, 45, 44, 13,
         -8, 22, 24, 27, 26, 33, 26, 3,
         -18, -4, 21, 24, 27, 23, 9, -11,
         -19, -3, 11, 21, 23, 16, 7, -9,
         -27, -11, 4, 13, 14, 4, -5, -17,
         -53, -34, -21, -11, -28, -14, -24, -43
      }
   };
   static final int[][][] MG = new int[2][6][64];
   static final int[][][] EG = new int[2][6][64];
   static final long[] FILES = new long[8];
   static final long[] ADJ_FILES = new long[8];
   static final long[][] PASSED_MASK = new long[2][64];
   static final long[][] SHIELD = new long[2][64];
   static final int[] PASSED_MG = {0, 5, 10, 15, 30, 50, 80, 0};
   static final int[] PASSED_EG = {0, 15, 20, 35, 60, 100, 150, 0};
   static final int[] KNIGHT_MOB = {-25, -12, -4, 0, 4, 8, 12, 15, 17};
   static final int[] SAFETY = {0, 0, 1, 2, 4, 7, 11, 16, 22, 30, 40, 52, 66, 82, 100, 120, 142, 166, 192, 220, 250, 280, 310, 340, 370, 400, 430, 460, 490, 500};

   static {
      for (int p = 0; p < 6; p++) {
         for (int sq = 0; sq < 64; sq++) {
            MG[WHITE][p][sq] = MG_VALUE[p] + MG_TABLE[p][sq ^ 56];
            EG[WHITE][p][sq] = EG_VALUE[p] + EG_TABLE[p][sq ^ 56];
            MG[BLACK][p][sq] = MG_VALUE[p] + MG_TABLE[p][sq];
            EG[BLACK][p][sq] = EG_VALUE[p] + EG_TABLE[p][sq];
         }
      }

      for (int f = 0; f < 8; f++) {
         FILES[f] = 0x0101010101010101L << f;
      }

      for (int f = 0; f < 8; f++) {
         ADJ_FILES[f] = (f > 0 ? FILES[f - 1] : 0L) | (f < 7 ? FILES[f + 1] : 0L);
      }

      for (int sq = 0; sq < 64; sq++) {
         int f = sq & 7;
         int r = sq >> 3;
         long span = FILES[f] | ADJ_FILES[f];
         long ahead = 0L;
         for (int rr = r + 1; rr < 8; rr++) {
            ahead |= 0xFFL << (rr * 8);
         }

         long behind = 0L;
         for (int rr = r - 1; rr >= 0; rr--) {
            behind |= 0xFFL << (rr * 8);
         }

         PASSED_MASK[WHITE][sq] = span & ahead;
         PASSED_MASK[BLACK][sq] = span & behind;
         long front1 = r < 7 ? 0xFFL << ((r + 1) * 8) : 0L;
         long front2 = r < 6 ? 0xFFL << ((r + 2) * 8) : 0L;
         long back1 = r > 0 ? 0xFFL << ((r - 1) * 8) : 0L;
         long back2 = r > 1 ? 0xFFL << ((r - 2) * 8) : 0L;
         SHIELD[WHITE][sq] = span & (front1 | front2);
         SHIELD[BLACK][sq] = span & (back1 | back2);
      }
   }

   private Eval() {
   }

   public static int evaluate(Board b) {
      int[] mg = new int[2];
      int[] eg = new int[2];
      int phase = 0;
      long all = b.all;
      long[] pawnAtt = new long[2];
      for (int c = 0; c < 2; c++) {
         long p = b.bb[c][PAWN];
         pawnAtt[c] = c == WHITE ? (p << 7 & ~FILES[7]) | (p << 9 & ~FILES[0]) : (p >>> 9 & ~FILES[7]) | (p >>> 7 & ~FILES[0]);
      }

      int[] attackUnits = new int[2];
      int[] attackers = new int[2];
      for (int c = 0; c < 2; c++) {
         int them = c ^ 1;
         long kingZone = KING_ATTACKS[b.kingSquare(them)] | b.bb[them][KING];
         long safe = ~b.occ[c] & ~pawnAtt[them];
         for (int p = 0; p < 6; p++) {
            long pcs = b.bb[c][p];
            while (pcs != 0L) {
               int sq = Long.numberOfTrailingZeros(pcs);
               pcs &= pcs - 1L;
               mg[c] += MG[c][p][sq];
               eg[c] += EG[c][p][sq];
               phase += PHASE[p];
               long att;
               switch (p) {
                  case KNIGHT -> {
                     att = KNIGHT_ATTACKS[sq];
                     int mob = Long.bitCount(att & safe);
                     mg[c] += KNIGHT_MOB[mob];
                     eg[c] += KNIGHT_MOB[mob];
                     if ((att & kingZone) != 0L) {
                        attackers[c]++;
                        attackUnits[c] += 2 * Long.bitCount(att & kingZone);
                     }
                  }
                  case BISHOP -> {
                     att = bishopAttacks(sq, all);
                     int mob = Long.bitCount(att & safe);
                     mg[c] += (mob - 6) * 4;
                     eg[c] += (mob - 6) * 5;
                     if ((att & kingZone) != 0L) {
                        attackers[c]++;
                        attackUnits[c] += 2 * Long.bitCount(att & kingZone);
                     }
                  }
                  case ROOK -> {
                     att = rookAttacks(sq, all);
                     int mob = Long.bitCount(att & safe);
                     mg[c] += (mob - 7) * 2;
                     eg[c] += (mob - 7) * 4;
                     long file = FILES[sq & 7];
                     if ((file & b.bb[c][PAWN]) == 0L) {
                        if ((file & b.bb[them][PAWN]) == 0L) {
                           mg[c] += 25;
                           eg[c] += 10;
                        } else {
                           mg[c] += 12;
                           eg[c] += 5;
                        }
                     }

                     int rel = c == WHITE ? sq >> 3 : 7 - (sq >> 3);
                     if (rel == 6) {
                        mg[c] += 10;
                        eg[c] += 20;
                     }

                     if ((att & kingZone) != 0L) {
                        attackers[c]++;
                        attackUnits[c] += 3 * Long.bitCount(att & kingZone);
                     }
                  }
                  case QUEEN -> {
                     att = bishopAttacks(sq, all) | rookAttacks(sq, all);
                     int mob = Long.bitCount(att & safe);
                     mg[c] += (mob - 13);
                     eg[c] += (mob - 13) * 2;
                     if ((att & kingZone) != 0L) {
                        attackers[c]++;
                        attackUnits[c] += 5 * Long.bitCount(att & kingZone);
                     }
                  }
                  default -> {
                  }
               }
            }
         }

         if (Long.bitCount(b.bb[c][BISHOP]) >= 2) {
            mg[c] += 30;
            eg[c] += 50;
         }

         long pawns = b.bb[c][PAWN];
         long enemyPawns = b.bb[them][PAWN];
         long rest = pawns;
         while (rest != 0L) {
            int sq = Long.numberOfTrailingZeros(rest);
            rest &= rest - 1L;
            int f = sq & 7;
            if ((ADJ_FILES[f] & pawns) == 0L) {
               mg[c] -= 12;
               eg[c] -= 15;
            }

            if (Long.bitCount(FILES[f] & pawns) > 1) {
               mg[c] -= 6;
               eg[c] -= 18;
            }

            if ((PASSED_MASK[c][sq] & enemyPawns) == 0L && (FILES[f] & PASSED_MASK[c][sq] & pawns) == 0L) {
               int rel = c == WHITE ? sq >> 3 : 7 - (sq >> 3);
               mg[c] += PASSED_MG[rel];
               eg[c] += PASSED_EG[rel];
               int stop = c == WHITE ? sq + 8 : sq - 8;
               if (stop >= 0 && stop < 64 && (all & 1L << stop) != 0L) {
                  eg[c] -= PASSED_EG[rel] / 3;
               }

               int ownKing = b.kingSquare(c);
               int enemyKing = b.kingSquare(them);
               eg[c] += (dist(enemyKing, stop) * 5 - dist(ownKing, stop) * 2) * rel / 3;
            }
         }

         int ks = b.kingSquare(c);
         int shield = Long.bitCount(SHIELD[c][ks] & pawns);
         mg[c] += Math.min(shield, 3) * 12;
         long kf = FILES[ks & 7];
         if ((kf & pawns) == 0L) {
            mg[c] -= (kf & enemyPawns) == 0L ? 30 : 15;
         }
      }

      for (int c = 0; c < 2; c++) {
         if (attackers[c] >= 2 && b.bb[c][QUEEN] != 0L) {
            mg[c] += SAFETY[Math.min(attackUnits[c], SAFETY.length - 1)];
         } else if (attackers[c] >= 2) {
            mg[c] += SAFETY[Math.min(attackUnits[c], SAFETY.length - 1)] / 2;
         }
      }

      int mgScore = mg[WHITE] - mg[BLACK];
      int egScore = eg[WHITE] - eg[BLACK];
      int ph = Math.min(phase, 24);
      int score = (mgScore * ph + egScore * (24 - ph)) / 24;
      score = scaleDrawish(b, score);
      for (int c = 0; c < 2; c++) {
         int them = c ^ 1;
         if (b.occ[them] == b.bb[them][KING] && b.bb[c][PAWN] == 0L && material(b, c) >= 500) {
            int lk = b.kingSquare(them);
            int wk = b.kingSquare(c);
            int center = Math.max(3 - (lk & 7), (lk & 7) - 4) + Math.max(3 - (lk >> 3), (lk >> 3) - 4);
            int bonus = 200 + center * 40 + (14 - (Math.abs((lk & 7) - (wk & 7)) + Math.abs((lk >> 3) - (wk >> 3)))) * 16;
            score += c == WHITE ? bonus : -bonus;
         }
      }
      score += b.side == WHITE ? 12 : -12;
      return b.side == WHITE ? score : -score;
   }

   private static int scaleDrawish(Board b, int score) {
      int strong = score > 0 ? WHITE : BLACK;
      if (b.bb[strong][PAWN] == 0L) {
         int mat = material(b, strong) - material(b, strong ^ 1);
         if (mat <= 350) {
            return score / 8;
         }
      }

      if (Long.bitCount(b.bb[WHITE][BISHOP]) == 1 && Long.bitCount(b.bb[BLACK][BISHOP]) == 1
         && (b.bb[0][KNIGHT] | b.bb[1][KNIGHT] | b.bb[0][ROOK] | b.bb[1][ROOK] | b.bb[0][QUEEN] | b.bb[1][QUEEN]) == 0L) {
         long light = 0x55AA55AA55AA55AAL;
         boolean wl = (b.bb[WHITE][BISHOP] & light) != 0L;
         boolean bl = (b.bb[BLACK][BISHOP] & light) != 0L;
         if (wl != bl) {
            return score / 2;
         }
      }

      return score;
   }

   private static int material(Board b, int c) {
      return Long.bitCount(b.bb[c][KNIGHT]) * 320 + Long.bitCount(b.bb[c][BISHOP]) * 330 + Long.bitCount(b.bb[c][ROOK]) * 500 + Long.bitCount(b.bb[c][QUEEN]) * 950;
   }

   static int dist(int a, int b) {
      return Math.max(Math.abs((a & 7) - (b & 7)), Math.abs((a >> 3) - (b >> 3)));
   }
}
