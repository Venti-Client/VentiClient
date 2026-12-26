package dev.venti.modules.chess.engine;

public final class Board {
   public static final int WHITE = 0;
   public static final int BLACK = 1;
   public static final int PAWN = 0;
   public static final int KNIGHT = 1;
   public static final int BISHOP = 2;
   public static final int ROOK = 3;
   public static final int QUEEN = 4;
   public static final int KING = 5;
   public static final int EMPTY = -1;
   public static final String START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

   public static final int FLAG_CAPTURE = 1;
   public static final int FLAG_EP = 2;
   public static final int FLAG_CASTLE = 4;
   public static final int FLAG_DOUBLE = 8;

   static final long[] KNIGHT_ATTACKS = new long[64];
   static final long[] KING_ATTACKS = new long[64];
   static final long[][] PAWN_ATTACKS = new long[2][64];
   static final long[][] RAYS = new long[8][64];
   static final int[] DIR_FILE = {0, 1, 1, 1, 0, -1, -1, -1};
   static final int[] DIR_RANK = {1, 1, 0, -1, -1, -1, 0, 1};
   static final int[] CASTLE_MASK = new int[64];
   static final long[][][] ZOBRIST = new long[2][6][64];
   static final long[] ZOBRIST_CASTLE = new long[16];
   static final long[] ZOBRIST_EP = new long[8];
   static long ZOBRIST_SIDE;

   static {
      for (int sq = 0; sq < 64; sq++) {
         int f = sq & 7;
         int r = sq >> 3;
         int[][] kn = {{1, 2}, {2, 1}, {2, -1}, {1, -2}, {-1, -2}, {-2, -1}, {-2, 1}, {-1, 2}};
         for (int[] d : kn) {
            int nf = f + d[0];
            int nr = r + d[1];
            if (nf >= 0 && nf < 8 && nr >= 0 && nr < 8) {
               KNIGHT_ATTACKS[sq] |= 1L << (nr * 8 + nf);
            }
         }

         for (int d = 0; d < 8; d++) {
            int nf = f + DIR_FILE[d];
            int nr = r + DIR_RANK[d];
            if (nf >= 0 && nf < 8 && nr >= 0 && nr < 8) {
               KING_ATTACKS[sq] |= 1L << (nr * 8 + nf);
            }

            nf = f;
            nr = r;
            while (true) {
               nf += DIR_FILE[d];
               nr += DIR_RANK[d];
               if (nf < 0 || nf > 7 || nr < 0 || nr > 7) {
                  break;
               }

               RAYS[d][sq] |= 1L << (nr * 8 + nf);
            }
         }

         if (r < 7) {
            if (f > 0) {
               PAWN_ATTACKS[WHITE][sq] |= 1L << (sq + 7);
            }

            if (f < 7) {
               PAWN_ATTACKS[WHITE][sq] |= 1L << (sq + 9);
            }
         }

         if (r > 0) {
            if (f > 0) {
               PAWN_ATTACKS[BLACK][sq] |= 1L << (sq - 9);
            }

            if (f < 7) {
               PAWN_ATTACKS[BLACK][sq] |= 1L << (sq - 7);
            }
         }

         CASTLE_MASK[sq] = 15;
      }

      CASTLE_MASK[0] = 15 & ~2;
      CASTLE_MASK[7] = 15 & ~1;
      CASTLE_MASK[4] = 15 & ~3;
      CASTLE_MASK[56] = 15 & ~8;
      CASTLE_MASK[63] = 15 & ~4;
      CASTLE_MASK[60] = 15 & ~12;
      long seed = 0x9E3779B97F4A7C15L;
      for (int c = 0; c < 2; c++) {
         for (int p = 0; p < 6; p++) {
            for (int s = 0; s < 64; s++) {
               seed = mix(seed);
               ZOBRIST[c][p][s] = seed;
            }
         }
      }

      for (int i = 0; i < 16; i++) {
         seed = mix(seed);
         ZOBRIST_CASTLE[i] = seed;
      }

      for (int i = 0; i < 8; i++) {
         seed = mix(seed);
         ZOBRIST_EP[i] = seed;
      }

      ZOBRIST_SIDE = mix(seed);
   }

   private static long mix(long x) {
      x += 0x9E3779B97F4A7C15L;
      long z = x;
      z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
      z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
      return z ^ (z >>> 31);
   }

   public final long[][] bb = new long[2][6];
   public final long[] occ = new long[2];
   public long all;
   public final int[] piece = new int[64];
   public final int[] color = new int[64];
   public int side;
   public int castle;
   public int ep = -1;
   public int halfmove;
   public int fullmove = 1;
   public long key;
   public int ply;
   public final long[] history = new long[1024];
   private final int[] undoMove = new int[1024];
   private final int[] undoCaptured = new int[1024];
   private final int[] undoCastle = new int[1024];
   private final int[] undoEp = new int[1024];
   private final int[] undoHalf = new int[1024];
   private final long[] undoKey = new long[1024];
   private int sp;
   public int gamePly;

   public Board() {
      this.load(START);
   }

   public Board(String fen) {
      this.load(fen);
   }

   public Board copy() {
      Board b = new Board(this.fen());
      System.arraycopy(this.history, 0, b.history, 0, this.history.length);
      b.gamePly = this.gamePly;
      return b;
   }

   public static int move(int from, int to, int promo, int flags) {
      return from | to << 6 | promo << 12 | flags << 16;
   }

   public static int from(int m) {
      return m & 63;
   }

   public static int to(int m) {
      return m >> 6 & 63;
   }

   public static int promo(int m) {
      return m >> 12 & 15;
   }

   public static int flags(int m) {
      return m >> 16 & 15;
   }

   public void load(String fen) {
      for (int c = 0; c < 2; c++) {
         for (int p = 0; p < 6; p++) {
            this.bb[c][p] = 0L;
         }

         this.occ[c] = 0L;
      }

      for (int i = 0; i < 64; i++) {
         this.piece[i] = EMPTY;
         this.color[i] = EMPTY;
      }

      String[] parts = fen.trim().split("\\s+");
      int r = 7;
      int f = 0;
      for (char ch : parts[0].toCharArray()) {
         if (ch == '/') {
            r--;
            f = 0;
         } else if (Character.isDigit(ch)) {
            f += ch - '0';
         } else {
            int c = Character.isUpperCase(ch) ? WHITE : BLACK;
            int p = "pnbrqk".indexOf(Character.toLowerCase(ch));
            this.put(c, p, r * 8 + f);
            f++;
         }
      }

      this.side = parts.length > 1 && parts[1].equals("b") ? BLACK : WHITE;
      this.castle = 0;
      if (parts.length > 2) {
         for (char ch : parts[2].toCharArray()) {
            switch (ch) {
               case 'K' -> this.castle |= 1;
               case 'Q' -> this.castle |= 2;
               case 'k' -> this.castle |= 4;
               case 'q' -> this.castle |= 8;
               default -> {
               }
            }
         }
      }

      this.ep = parts.length > 3 && !parts[3].equals("-") ? square(parts[3]) : -1;
      this.halfmove = parts.length > 4 ? Integer.parseInt(parts[4]) : 0;
      this.fullmove = parts.length > 5 ? Integer.parseInt(parts[5]) : 1;
      this.all = this.occ[0] | this.occ[1];
      this.key = this.computeKey();
      this.sp = 0;
      this.gamePly = 0;
      this.ply = 0;
   }

   public String fen() {
      StringBuilder sb = new StringBuilder();
      for (int r = 7; r >= 0; r--) {
         int empty = 0;
         for (int f = 0; f < 8; f++) {
            int sq = r * 8 + f;
            if (this.piece[sq] == EMPTY) {
               empty++;
            } else {
               if (empty > 0) {
                  sb.append(empty);
                  empty = 0;
               }

               char ch = "pnbrqk".charAt(this.piece[sq]);
               sb.append(this.color[sq] == WHITE ? Character.toUpperCase(ch) : ch);
            }
         }

         if (empty > 0) {
            sb.append(empty);
         }

         if (r > 0) {
            sb.append('/');
         }
      }

      sb.append(this.side == WHITE ? " w " : " b ");
      String c = ((this.castle & 1) != 0 ? "K" : "") + ((this.castle & 2) != 0 ? "Q" : "") + ((this.castle & 4) != 0 ? "k" : "") + ((this.castle & 8) != 0 ? "q" : "");
      sb.append(c.isEmpty() ? "-" : c);
      sb.append(' ').append(this.ep < 0 ? "-" : name(this.ep));
      sb.append(' ').append(this.halfmove).append(' ').append(this.fullmove);
      return sb.toString();
   }

   public static int square(String s) {
      return (s.charAt(1) - '1') * 8 + (s.charAt(0) - 'a');
   }

   public static String name(int sq) {
      return "" + (char)('a' + (sq & 7)) + (char)('1' + (sq >> 3));
   }

   private long computeKey() {
      long k = 0L;
      for (int sq = 0; sq < 64; sq++) {
         if (this.piece[sq] != EMPTY) {
            k ^= ZOBRIST[this.color[sq]][this.piece[sq]][sq];
         }
      }

      k ^= ZOBRIST_CASTLE[this.castle];
      if (this.ep >= 0) {
         k ^= ZOBRIST_EP[this.ep & 7];
      }

      if (this.side == BLACK) {
         k ^= ZOBRIST_SIDE;
      }

      return k;
   }

   private void put(int c, int p, int sq) {
      long b = 1L << sq;
      this.bb[c][p] |= b;
      this.occ[c] |= b;
      this.piece[sq] = p;
      this.color[sq] = c;
   }

   private void remove(int c, int p, int sq) {
      long b = ~(1L << sq);
      this.bb[c][p] &= b;
      this.occ[c] &= b;
      this.piece[sq] = EMPTY;
      this.color[sq] = EMPTY;
   }

   static long rayAttack(int dir, int sq, long occ) {
      long ray = RAYS[dir][sq];
      long block = ray & occ;
      if (block == 0L) {
         return ray;
      }

      int b = dir == 0 || dir == 1 || dir == 2 || dir == 7 ? Long.numberOfTrailingZeros(block) : 63 - Long.numberOfLeadingZeros(block);
      return ray ^ RAYS[dir][b];
   }

   public static long bishopAttacks(int sq, long occ) {
      return rayAttack(1, sq, occ) | rayAttack(3, sq, occ) | rayAttack(5, sq, occ) | rayAttack(7, sq, occ);
   }

   public static long rookAttacks(int sq, long occ) {
      return rayAttack(0, sq, occ) | rayAttack(2, sq, occ) | rayAttack(4, sq, occ) | rayAttack(6, sq, occ);
   }

   public static long knightAttacks(int sq) {
      return KNIGHT_ATTACKS[sq];
   }

   public static long kingAttacks(int sq) {
      return KING_ATTACKS[sq];
   }

   public static long pawnAttacks(int c, int sq) {
      return PAWN_ATTACKS[c][sq];
   }

   public boolean attacked(int sq, int by) {
      long[] b = this.bb[by];
      if ((PAWN_ATTACKS[by ^ 1][sq] & b[PAWN]) != 0L) {
         return true;
      }

      if ((KNIGHT_ATTACKS[sq] & b[KNIGHT]) != 0L) {
         return true;
      }

      if ((KING_ATTACKS[sq] & b[KING]) != 0L) {
         return true;
      }

      long bq = b[BISHOP] | b[QUEEN];
      if (bq != 0L && (bishopAttacks(sq, this.all) & bq) != 0L) {
         return true;
      }

      long rq = b[ROOK] | b[QUEEN];
      return rq != 0L && (rookAttacks(sq, this.all) & rq) != 0L;
   }

   public long attackersTo(int sq, long occ) {
      return PAWN_ATTACKS[BLACK][sq] & this.bb[WHITE][PAWN]
         | PAWN_ATTACKS[WHITE][sq] & this.bb[BLACK][PAWN]
         | KNIGHT_ATTACKS[sq] & (this.bb[0][KNIGHT] | this.bb[1][KNIGHT])
         | KING_ATTACKS[sq] & (this.bb[0][KING] | this.bb[1][KING])
         | bishopAttacks(sq, occ) & (this.bb[0][BISHOP] | this.bb[1][BISHOP] | this.bb[0][QUEEN] | this.bb[1][QUEEN])
         | rookAttacks(sq, occ) & (this.bb[0][ROOK] | this.bb[1][ROOK] | this.bb[0][QUEEN] | this.bb[1][QUEEN]);
   }

   public int kingSquare(int c) {
      return Long.numberOfTrailingZeros(this.bb[c][KING]);
   }

   public boolean inCheck() {
      return this.attacked(this.kingSquare(this.side), this.side ^ 1);
   }

   public int generate(int[] out, boolean capturesOnly) {
      int n = 0;
      int us = this.side;
      int them = us ^ 1;
      long own = this.occ[us];
      long enemy = this.occ[them];
      long empty = ~this.all;
      long targets = capturesOnly ? enemy : ~own;
      long pawns = this.bb[us][PAWN];
      int fwd = us == WHITE ? 8 : -8;
      long promoRank = us == WHITE ? 0xFF00000000000000L : 0xFFL;
      long startRank = us == WHITE ? 0xFF00L : 0xFF000000000000L;
      while (pawns != 0L) {
         int from = Long.numberOfTrailingZeros(pawns);
         pawns &= pawns - 1L;
         int one = from + fwd;
         if ((empty & 1L << one) != 0L) {
            if ((promoRank & 1L << one) != 0L) {
               out[n++] = move(from, one, QUEEN, 0);
               if (!capturesOnly) {
                  out[n++] = move(from, one, KNIGHT, 0);
                  out[n++] = move(from, one, ROOK, 0);
                  out[n++] = move(from, one, BISHOP, 0);
               }
            } else if (!capturesOnly) {
               out[n++] = move(from, one, 0, 0);
               if ((startRank & 1L << from) != 0L && (empty & 1L << (one + fwd)) != 0L) {
                  out[n++] = move(from, one + fwd, 0, FLAG_DOUBLE);
               }
            }
         }

         long caps = PAWN_ATTACKS[us][from] & enemy;
         while (caps != 0L) {
            int to = Long.numberOfTrailingZeros(caps);
            caps &= caps - 1L;
            if ((promoRank & 1L << to) != 0L) {
               out[n++] = move(from, to, QUEEN, FLAG_CAPTURE);
               out[n++] = move(from, to, KNIGHT, FLAG_CAPTURE);
               out[n++] = move(from, to, ROOK, FLAG_CAPTURE);
               out[n++] = move(from, to, BISHOP, FLAG_CAPTURE);
            } else {
               out[n++] = move(from, to, 0, FLAG_CAPTURE);
            }
         }

         if (this.ep >= 0 && (PAWN_ATTACKS[us][from] & 1L << this.ep) != 0L) {
            out[n++] = move(from, this.ep, 0, FLAG_CAPTURE | FLAG_EP);
         }
      }

      for (int p = KNIGHT; p <= KING; p++) {
         long pcs = this.bb[us][p];
         while (pcs != 0L) {
            int from = Long.numberOfTrailingZeros(pcs);
            pcs &= pcs - 1L;
            long att = switch (p) {
               case KNIGHT -> KNIGHT_ATTACKS[from];
               case BISHOP -> bishopAttacks(from, this.all);
               case ROOK -> rookAttacks(from, this.all);
               case QUEEN -> bishopAttacks(from, this.all) | rookAttacks(from, this.all);
               default -> KING_ATTACKS[from];
            } & targets;
            while (att != 0L) {
               int to = Long.numberOfTrailingZeros(att);
               att &= att - 1L;
               out[n++] = move(from, to, 0, (enemy & 1L << to) != 0L ? FLAG_CAPTURE : 0);
            }
         }
      }

      if (!capturesOnly) {
         if (us == WHITE) {
            if ((this.castle & 1) != 0 && (this.all & 0x60L) == 0L && !this.attacked(4, them) && !this.attacked(5, them) && !this.attacked(6, them)) {
               out[n++] = move(4, 6, 0, FLAG_CASTLE);
            }

            if ((this.castle & 2) != 0 && (this.all & 0xEL) == 0L && !this.attacked(4, them) && !this.attacked(3, them) && !this.attacked(2, them)) {
               out[n++] = move(4, 2, 0, FLAG_CASTLE);
            }
         } else {
            if ((this.castle & 4) != 0 && (this.all & 0x6000000000000000L) == 0L && !this.attacked(60, them) && !this.attacked(61, them) && !this.attacked(62, them)) {
               out[n++] = move(60, 62, 0, FLAG_CASTLE);
            }

            if ((this.castle & 8) != 0 && (this.all & 0x0E00000000000000L) == 0L && !this.attacked(60, them) && !this.attacked(59, them) && !this.attacked(58, them)) {
               out[n++] = move(60, 58, 0, FLAG_CASTLE);
            }
         }
      }

      return n;
   }

   public int legalMoves(int[] out) {
      int[] tmp = new int[256];
      int n = this.generate(tmp, false);
      int k = 0;
      for (int i = 0; i < n; i++) {
         if (this.make(tmp[i])) {
            this.unmake();
            out[k++] = tmp[i];
         }
      }

      return k;
   }

   public boolean make(int m) {
      int from = from(m);
      int to = to(m);
      int fl = flags(m);
      int us = this.side;
      int them = us ^ 1;
      int p = this.piece[from];
      this.undoMove[this.sp] = m;
      this.undoCastle[this.sp] = this.castle;
      this.undoEp[this.sp] = this.ep;
      this.undoHalf[this.sp] = this.halfmove;
      this.undoKey[this.sp] = this.key;
      this.history[this.gamePly] = this.key;
      int captured = EMPTY;
      long k = this.key;
      if (this.ep >= 0) {
         k ^= ZOBRIST_EP[this.ep & 7];
      }

      k ^= ZOBRIST_CASTLE[this.castle];
      if ((fl & FLAG_EP) != 0) {
         int cs = to + (us == WHITE ? -8 : 8);
         captured = PAWN;
         this.remove(them, PAWN, cs);
         k ^= ZOBRIST[them][PAWN][cs];
      } else if (this.piece[to] != EMPTY) {
         captured = this.piece[to];
         this.remove(them, captured, to);
         k ^= ZOBRIST[them][captured][to];
      }

      this.undoCaptured[this.sp] = captured;
      this.remove(us, p, from);
      k ^= ZOBRIST[us][p][from];
      int np = promo(m) != 0 ? promo(m) : p;
      this.put(us, np, to);
      k ^= ZOBRIST[us][np][to];
      if ((fl & FLAG_CASTLE) != 0) {
         int rf;
         int rt;
         if (to == from + 2) {
            rf = from + 3;
            rt = from + 1;
         } else {
            rf = from - 4;
            rt = from - 1;
         }

         this.remove(us, ROOK, rf);
         this.put(us, ROOK, rt);
         k ^= ZOBRIST[us][ROOK][rf] ^ ZOBRIST[us][ROOK][rt];
      }

      this.castle &= CASTLE_MASK[from] & CASTLE_MASK[to];
      k ^= ZOBRIST_CASTLE[this.castle];
      this.ep = -1;
      if ((fl & FLAG_DOUBLE) != 0) {
         int e = (from + to) >> 1;
         if ((PAWN_ATTACKS[us][e] & this.bb[them][PAWN]) != 0L) {
            this.ep = e;
            k ^= ZOBRIST_EP[e & 7];
         }
      }

      this.halfmove = p == PAWN || captured != EMPTY ? 0 : this.halfmove + 1;
      if (us == BLACK) {
         this.fullmove++;
      }

      this.side = them;
      k ^= ZOBRIST_SIDE;
      this.key = k;
      this.all = this.occ[0] | this.occ[1];
      this.sp++;
      this.ply++;
      this.gamePly++;
      if (this.attacked(this.kingSquare(us), them)) {
         this.unmake();
         return false;
      }

      return true;
   }

   public void unmake() {
      this.sp--;
      this.ply--;
      this.gamePly--;
      int m = this.undoMove[this.sp];
      int from = from(m);
      int to = to(m);
      int fl = flags(m);
      int them = this.side;
      int us = them ^ 1;
      int p = promo(m) != 0 ? PAWN : this.piece[to];
      this.remove(us, this.piece[to], to);
      this.put(us, p, from);
      int captured = this.undoCaptured[this.sp];
      if ((fl & FLAG_EP) != 0) {
         this.put(them, PAWN, to + (us == WHITE ? -8 : 8));
      } else if (captured != EMPTY) {
         this.put(them, captured, to);
      }

      if ((fl & FLAG_CASTLE) != 0) {
         int rf;
         int rt;
         if (to == from + 2) {
            rf = from + 3;
            rt = from + 1;
         } else {
            rf = from - 4;
            rt = from - 1;
         }

         this.remove(us, ROOK, rt);
         this.put(us, ROOK, rf);
      }

      this.castle = this.undoCastle[this.sp];
      this.ep = this.undoEp[this.sp];
      this.halfmove = this.undoHalf[this.sp];
      this.key = this.undoKey[this.sp];
      if (us == BLACK) {
         this.fullmove--;
      }

      this.side = us;
      this.all = this.occ[0] | this.occ[1];
   }

   public void makeNull() {
      this.undoMove[this.sp] = 0;
      this.undoEp[this.sp] = this.ep;
      this.undoKey[this.sp] = this.key;
      this.undoHalf[this.sp] = this.halfmove;
      this.history[this.gamePly] = this.key;
      if (this.ep >= 0) {
         this.key ^= ZOBRIST_EP[this.ep & 7];
      }

      this.ep = -1;
      this.side ^= 1;
      this.key ^= ZOBRIST_SIDE;
      this.halfmove = 0;
      this.sp++;
      this.ply++;
      this.gamePly++;
   }

   public void unmakeNull() {
      this.sp--;
      this.ply--;
      this.gamePly--;
      this.ep = this.undoEp[this.sp];
      this.key = this.undoKey[this.sp];
      this.halfmove = this.undoHalf[this.sp];
      this.side ^= 1;
   }

   public boolean repetition() {
      int limit = Math.max(0, this.gamePly - this.halfmove);
      for (int i = this.gamePly - 2; i >= limit; i -= 2) {
         if (this.history[i] == this.key) {
            return true;
         }
      }

      return false;
   }

   public int repetitionCount() {
      int count = 1;
      int limit = Math.max(0, this.gamePly - this.halfmove);
      for (int i = this.gamePly - 2; i >= limit; i -= 2) {
         if (this.history[i] == this.key) {
            count++;
         }
      }

      return count;
   }

   public boolean insufficientMaterial() {
      for (int c = 0; c < 2; c++) {
         if ((this.bb[c][PAWN] | this.bb[c][ROOK] | this.bb[c][QUEEN]) != 0L) {
            return false;
         }
      }

      int wn = Long.bitCount(this.bb[WHITE][KNIGHT]);
      int bn = Long.bitCount(this.bb[BLACK][KNIGHT]);
      long wb = this.bb[WHITE][BISHOP];
      long bbs = this.bb[BLACK][BISHOP];
      int minors = wn + bn + Long.bitCount(wb) + Long.bitCount(bbs);
      if (minors <= 1) {
         return true;
      }

      if (wn + bn == 0) {
         long bishops = wb | bbs;
         long light = 0x55AA55AA55AA55AAL;
         return (bishops & light) == 0L || (bishops & ~light) == 0L;
      }

      return false;
   }

   public boolean hasNonPawn(int c) {
      return (this.bb[c][KNIGHT] | this.bb[c][BISHOP] | this.bb[c][ROOK] | this.bb[c][QUEEN]) != 0L;
   }

   public long perft(int depth) {
      if (depth == 0) {
         return 1L;
      }

      int[] moves = new int[256];
      int n = this.generate(moves, false);
      long total = 0L;
      for (int i = 0; i < n; i++) {
         if (this.make(moves[i])) {
            total += depth == 1 ? 1L : this.perft(depth - 1);
            this.unmake();
         }
      }

      return total;
   }
}
