package dev.venti.modules.chess;

import static dev.venti.modules.chess.engine.Board.*;

import dev.venti.modules.chess.engine.Analysis;
import dev.venti.modules.chess.engine.Board;
import dev.venti.modules.chess.engine.Book;
import dev.venti.modules.chess.engine.Game;
import dev.venti.modules.chess.engine.Search;
import dev.venti.modules.chess.engine.Tricks;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

final class ChessMatch {
   record Premove(int from, int to) {
   }

   record Anim(int piece, int color, int from, int to, long start) {
   }

   record Burst(int square, int piece, int color, int captured, boolean check, long start) {
   }

   interface Listener {
      void moved(int move, String san, boolean byEngine, Game.Status status);
   }

   private static final ChessMatch INSTANCE = new ChessMatch();
   private final Game game = new Game();
   private final Search search = new Search();
   private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "Venti Chess Engine");
      t.setDaemon(true);
      t.setPriority(Thread.NORM_PRIORITY - 1);
      return t;
   });
   private final AtomicReference<Search.Result> ready = new AtomicReference<>();
   private final List<Premove> premoves = new ArrayList<>();
   private final List<Anim> anims = new ArrayList<>();
   private final List<Burst> bursts = new ArrayList<>();
   private Analysis analysis;
   private boolean reviewing;
   private int viewPly;
   private volatile int token;
   private int thinkingToken = -1;
   private long thinkStarted;
   private int playerColor = WHITE;
   private boolean started;
   private volatile int liveScore;
   private volatile int liveDepth;
   private long seed = System.nanoTime();
   private Listener listener;
   private boolean endAnnounced;

   static ChessMatch get() {
      return INSTANCE;
   }

   Game game() {
      return this.game;
   }

   int playerColor() {
      return this.playerColor;
   }

   boolean started() {
      return this.started;
   }

   List<Premove> premoves() {
      return this.premoves;
   }

   List<Burst> bursts() {
      return this.bursts;
   }

   Analysis analysis() {
      return this.analysis;
   }

   boolean reviewing() {
      return this.reviewing && this.analysis != null;
   }

   int viewPly() {
      return this.viewPly;
   }

   void setViewPly(int ply) {
      if (this.analysis != null) {
         int clamped = Math.max(0, Math.min(this.line().size(), ply));
         if (clamped != this.viewPly && clamped > 0) {
            int m = this.line().get(clamped - 1);
            Analysis.MoveReview r = this.lineReview(clamped - 1);
            Analysis.Label l = r == null ? null : r.label();
            ChessSounds.play(l == Analysis.Label.BRILLIANT || l == Analysis.Label.GREAT ? ChessSounds.Kind.PROMOTE
               : l == Analysis.Label.BLUNDER ? ChessSounds.Kind.ILLEGAL
               : (Board.flags(m) & FLAG_CAPTURE) != 0 ? ChessSounds.Kind.CAPTURE : ChessSounds.Kind.MOVE);
         }

         this.viewPly = clamped;
      }
   }

   int reviewMove(int index) {
      List<Integer> line = this.line();
      return index >= 0 && index < line.size() ? line.get(index) : 0;
   }

   List<Integer> line() {
      return this.variation != null ? this.variation.moves() : this.reviewMoves;
   }

   boolean inVariation() {
      return this.variation != null;
   }

   int variationBase() {
      return this.variation == null ? Integer.MAX_VALUE : this.variation.base();
   }

   Analysis.MoveReview lineReview(int index) {
      if (this.variation != null && index >= this.variation.base()) {
         return this.variation.analysis().review(index);
      }

      return this.analysis == null ? null : this.analysis.review(index);
   }

   boolean lineEvalReady(int ply) {
      if (this.variation != null && ply > this.variation.base()) {
         Analysis va = this.variation.analysis();
         return ply >= va.base() && va.evalReady(ply);
      }

      return this.analysis != null && this.analysis.evalReady(ply);
   }

   int lineEval(int ply) {
      if (this.variation != null && ply > this.variation.base()) {
         return this.variation.analysis().whiteEval(ply);
      }

      return this.analysis == null ? 0 : this.analysis.whiteEval(ply);
   }

   void leaveVariation() {
      if (this.variation != null) {
         this.variation.analysis().cancel();
         int base = this.variation.base();
         this.variation = null;
         this.viewPly = Math.min(this.viewPly, base);
      }
   }

   boolean reviewPlay(int move) {
      if (this.analysis == null) {
         return false;
      }

      List<Integer> line = this.line();
      int ply = Math.min(this.viewPly, line.size());
      if (ply < line.size() && line.get(ply) == move) {
         return false;
      }

      List<Integer> next = new ArrayList<>(line.subList(0, ply));
      next.add(move);
      int base = 0;
      while (base < next.size() && base < this.reviewMoves.size() && next.get(base).equals(this.reviewMoves.get(base))) {
         base++;
      }

      Analysis seed = null;
      if (this.variation != null) {
         this.variation.analysis().cancel();
         seed = this.variation.analysis();
      }

      if (base >= next.size()) {
         this.variation = null;
         this.viewPly = next.size();
         return true;
      }

      ChessModule module = ChessModule.get();
      Analysis va = new Analysis(next, module == null ? 350L : module.analysisMs(), base, seed);
      this.variation = new Variation(List.copyOf(next), base, va);
      this.viewPly = next.size();
      Thread t = new Thread(va::run, "Venti Chess Variation");
      t.setDaemon(true);
      t.setPriority(Thread.NORM_PRIORITY - 1);
      t.start();
      return true;
   }

   record Variation(List<Integer> moves, int base, Analysis analysis) {
   }

   private Variation variation;
   private int historyPly = -1;

   int historyPly() {
      int n = this.game.moves().size();
      return this.historyPly < 0 || this.historyPly >= n ? -1 : this.historyPly;
   }

   void setHistoryPly(int ply) {
      int n = this.game.moves().size();
      this.historyPly = ply < 0 || ply >= n ? -1 : ply;
   }

   private final Search evalSearch = new Search(18);
   private final Object evalLock = new Object();
   private volatile String evalKey = "";
   private volatile String evalDoneKey = "";
   private volatile int evalScore;
   private volatile boolean evalRunning;
   private volatile String evalPending;
   private volatile Board evalPendingBoard;

   int quickEval(Board board) {
      String key = board.fen();
      if (!key.equals(this.evalKey)) {
         this.evalKey = key;
         this.requestEval(board.copy(), key);
      }

      return this.evalScore;
   }

   boolean quickEvalFresh() {
      return this.evalKey.equals(this.evalDoneKey);
   }

   private void requestEval(Board board, String key) {
      synchronized (this.evalLock) {
         this.evalPending = key;
         this.evalPendingBoard = board;
         if (this.evalRunning) {
            this.evalSearch.stop();
            return;
         }

         this.evalRunning = true;
      }

      Thread t = new Thread(this::evalLoop, "Venti Chess Eval");
      t.setDaemon(true);
      t.setPriority(Thread.NORM_PRIORITY - 1);
      t.start();
   }

   private void evalLoop() {
      while (true) {
         String key;
         Board board;
         synchronized (this.evalLock) {
            key = this.evalPending;
            board = this.evalPendingBoard;
            this.evalPending = null;
            this.evalPendingBoard = null;
            if (key == null) {
               this.evalRunning = false;
               return;
            }
         }

         try {
            int sign = board.side == WHITE ? 1 : -1;
            int[] buf = new int[256];
            if (board.legalMoves(buf) == 0) {
               this.evalScore = board.inCheck() ? -sign * Search.MATE : 0;
               this.evalDoneKey = key;
               continue;
            }

            board.ply = 0;
            String k = key;
            this.evalSearch.think(board, 64, 650L, 0, 0L, p -> {
               if (this.evalPending != null) {
                  this.evalSearch.stop();
               } else if (k.equals(this.evalKey) && this.evalPending == null && p.depth() >= 3) {
                  this.evalScore = sign * p.score();
                  this.evalDoneKey = k;
               }
            });
         } catch (Throwable ignored) {
         }
      }
   }

   private List<Integer> reviewMoves = List.of();
   private volatile int hintMove;
   private volatile int hintPly = -1;
   private volatile boolean hintBusy;
   private String openingName;
   private int openingPly = -1;

   String opening() {
      if (this.openingPly != this.game.moves().size()) {
         this.openingPly = this.game.moves().size();
         this.openingName = Book.opening(this.game.moves());
      }

      return this.openingName;
   }

   int hint() {
      return this.hintPly == this.game.moves().size() && this.playerTurn() ? this.hintMove : 0;
   }

   boolean hintBusy() {
      return this.hintBusy;
   }

   void requestHint() {
      if (ChessNet.online()) {
         return;
      }

      if (this.hintBusy || !this.playerTurn()) {
         return;
      }

      int ply = this.game.moves().size();
      if (this.hintPly == ply && this.hintMove != 0) {
         return;
      }

      Board copy = this.game.board().copy();
      this.hintBusy = true;
      Thread t = new Thread(() -> {
         try {
            Search.Result r = new Search(16).think(copy, 64, 700L, 0, 0L, null);
            this.hintMove = r.move();
            this.hintPly = ply;
         } catch (Throwable ignored) {
            this.hintMove = 0;
         } finally {
            this.hintBusy = false;
         }
      }, "Venti Chess Hint");
      t.setDaemon(true);
      t.start();
   }

   List<Integer> reviewMoves() {
      return this.reviewMoves;
   }

   void startAnalysis(long timeMs) {
      this.startAnalysis(timeMs, true);
   }

   void startAnalysis(long timeMs, boolean open) {
      this.stopAnalysis();
      this.reviewMoves = List.copyOf(this.game.moves());
      Analysis a = new Analysis(this.reviewMoves, timeMs);
      this.analysis = a;
      if (this.variation != null) {
         this.variation.analysis().cancel();
         this.variation = null;
      }

      this.reviewing = open;
      this.viewPly = 0;
      Thread t = new Thread(a::run, "Venti Chess Analysis");
      t.setDaemon(true);
      t.setPriority(Thread.NORM_PRIORITY - 1);
      t.start();
   }

   void stopAnalysis() {
      if (this.analysis != null && !this.analysis.finished()) {
         this.analysis.cancel();
      }

      if (this.variation != null) {
         this.variation.analysis().cancel();
      }
   }

   void closeReview() {
      this.reviewing = false;
   }

   void openReview() {
      if (this.analysis != null) {
         this.reviewing = true;
      }
   }

   List<Anim> anims() {
      return this.anims;
   }

   void setListener(Listener listener) {
      this.listener = listener;
   }

   boolean thinking() {
      return this.thinkingToken == this.token;
   }

   int liveDepth() {
      return this.liveDepth;
   }

   boolean playerTurn() {
      return this.game.board().side == this.playerColor && !this.game.status().over;
   }

   boolean engineTurn() {
      return this.started && !ChessNet.online() && this.game.board().side != this.playerColor && !this.game.status().over;
   }

   void newGame(int color) {
      ChessNet.leave();
      this.reset(color);
   }

   void newOnlineGame(int color) {
      this.reset(color);
   }

   boolean remoteMove(int move) {
      if (!ChessNet.online() || this.game.status().over || this.game.board().side == this.playerColor) {
         return false;
      }

      this.remote = true;
      try {
         if (!this.apply(move, true, true)) {
            return false;
         }
      } finally {
         this.remote = false;
      }

      this.runPremove();
      return true;
   }

   void remoteResign() {
      if (!this.game.status().over && this.started) {
         this.premoves.clear();
         this.game.resign(this.playerColor ^ 1);
         this.finish(0, "", true);
      }
   }

   private boolean remote;

   private void reset(int color) {
      this.cancelThinking();
      this.game.reset();
      this.premoves.clear();
      this.anims.clear();
      this.bursts.clear();
      this.stopAnalysis();
      this.analysis = null;
      this.variation = null;
      this.historyPly = -1;
      this.reviewing = false;
      this.playerColor = color;
      this.started = true;
      this.endAnnounced = false;
      this.seed = System.nanoTime();
      this.search.clear();
      ChessSounds.play(ChessSounds.Kind.START);
      this.update();
   }

   void ensureStarted() {
      if (!this.started) {
         this.started = true;
         this.playerColor = WHITE;
      }
   }

   void undo() {
      if (ChessNet.online() && !this.game.status().over) {
         return;
      }

      this.cancelThinking();
      this.premoves.clear();
      this.anims.clear();
      this.endAnnounced = false;
      if (this.game.moves().isEmpty()) {
         return;
      }

      this.game.undo();
      while (!this.game.moves().isEmpty() && this.game.board().side != this.playerColor) {
         this.game.undo();
      }

      ChessSounds.play(ChessSounds.Kind.MOVE);
      this.update();
   }

   void resign() {
      if (!this.game.status().over && this.started) {
         this.cancelThinking();
         this.premoves.clear();
         this.game.resign(this.playerColor);
         ChessNet.sendResign();
         this.finish(0, "", false);
      }
   }

   private void cancelThinking() {
      this.token++;
      this.search.stop();
      this.ready.set(null);
      this.thinkingToken = -1;
   }

   boolean playerMove(int move, boolean animate) {
      if (!this.playerTurn() || move <= 0) {
         return false;
      }

      this.ensureStarted();
      return this.apply(move, animate, false);
   }

   private boolean apply(int move, boolean animate, boolean byEngine) {
      Board b = this.game.board();
      int from = Board.from(move);
      int to = Board.to(move);
      int piece = b.piece[from];
      int color = b.color[from];
      boolean capture = (Board.flags(move) & FLAG_CAPTURE) != 0;
      int captured = capture ? ((Board.flags(move) & FLAG_EP) != 0 ? PAWN : b.piece[to]) : EMPTY;
      int index = this.game.moves().size();
      if (!this.game.play(move)) {
         return false;
      }

      String san = this.game.sans().get(index);
      if (!byEngine && !this.remote && ChessNet.online()) {
         ChessNet.sendMove(index, move);
      }

      this.historyPly = -1;
      long now = System.currentTimeMillis();
      if (animate) {
         this.anims.add(new Anim(piece, color, from, to, now));
      }

      if ((Board.flags(move) & FLAG_CASTLE) != 0) {
         int rf = to > from ? from + 3 : from - 4;
         int rt = to > from ? from + 1 : from - 1;
         this.anims.add(new Anim(ROOK, color, rf, rt, now));
      }

      this.bursts.add(new Burst(to, Board.promo(move) != 0 ? Board.promo(move) : piece, color, captured, this.game.board().inCheck(), now));
      Game.Status status = this.game.status();
      if (status.over) {
         this.finish(move, san, byEngine);
      } else {
         ChessSounds.Kind kind = this.game.board().inCheck() ? ChessSounds.Kind.CHECK
            : Board.promo(move) != 0 ? ChessSounds.Kind.PROMOTE
            : (Board.flags(move) & FLAG_CASTLE) != 0 ? ChessSounds.Kind.CASTLE
            : capture ? ChessSounds.Kind.CAPTURE : ChessSounds.Kind.MOVE;
         ChessSounds.play(kind);
         if (this.listener != null) {
            this.listener.moved(move, san, byEngine, status);
         }
      }

      return true;
   }

   private void finish(int move, String san, boolean byEngine) {
      if (this.endAnnounced) {
         return;
      }

      this.endAnnounced = true;
      ChessSounds.play(ChessSounds.Kind.END);
      if (this.listener != null) {
         this.listener.moved(move, san, byEngine, this.game.status());
      }
   }

   void update() {
      if (!this.started) {
         return;
      }

      long now = System.currentTimeMillis();
      this.anims.removeIf(a -> now - a.start() > 1000L);
      this.bursts.removeIf(a -> now - a.start() > 1400L);
      if (this.reviewing()) {
         return;
      }

      Search.Result result = this.ready.get();
      if (result != null && this.thinkingToken == this.token) {
         ChessModule module = ChessModule.get();
         long minDelay = module == null ? 300L : module.minDelayMs();
         if (now - this.thinkStarted >= minDelay) {
            this.ready.set(null);
            this.thinkingToken = -1;
            if (result.move() != 0 && this.engineTurn()) {
               this.apply(result.move(), true, true);
               this.runPremove();
            }
         }
      }

      if (this.engineTurn() && this.thinkingToken != this.token) {
         this.startThinking();
      }
   }

   private void runPremove() {
      if (this.premoves.isEmpty() || !this.playerTurn()) {
         return;
      }

      Premove p = this.premoves.remove(0);
      int m = this.game.find(p.from(), p.to(), QUEEN);
      if (m == 0) {
         this.premoves.clear();
         return;
      }

      this.apply(m, false, false);
   }

   private void startThinking() {
      ChessModule module = ChessModule.get();
      int level = module == null ? 10 : module.level();
      long think = module == null ? 3000L : module.thinkMs();
      int depth;
      long time;
      int noise;
      switch (level) {
         case 1 -> {
            depth = 1;
            time = 200L;
            noise = 350;
         }
         case 2 -> {
            depth = 1;
            time = 200L;
            noise = 200;
         }
         case 3 -> {
            depth = 2;
            time = 300L;
            noise = 140;
         }
         case 4 -> {
            depth = 3;
            time = 400L;
            noise = 90;
         }
         case 5 -> {
            depth = 4;
            time = 500L;
            noise = 55;
         }
         case 6 -> {
            depth = 5;
            time = 700L;
            noise = 30;
         }
         case 7 -> {
            depth = 7;
            time = 900L;
            noise = 12;
         }
         case 8 -> {
            depth = 9;
            time = Math.min(think, 1200L);
            noise = 0;
         }
         case 9 -> {
            depth = 64;
            time = Math.min(think, 2500L);
            noise = 0;
         }
         default -> {
            depth = 64;
            time = think;
            noise = 0;
         }
      }

      if (noise == 0 && this.game.moves().size() < 10) {
         noise = 8;
      }

      String style = module == null ? "Venti" : module.bot();
      int bookMove = level >= 4 && this.game.moves().size() < 16 ? Book.move(this.game.moves(), new java.util.Random(this.seed ^ this.game.moves().size() * 977L)) : 0;
      int margin = 45 + (10 - level) * 25;

      Board copy = this.game.board().copy();
      int myToken = this.token;
      this.thinkingToken = myToken;
      this.thinkStarted = System.currentTimeMillis();
      this.liveDepth = 0;
      long gameSeed = this.seed;
      int d = depth;
      long t = time;
      int n = noise;
      int book = bookMove;
      this.worker.submit(() -> {
         if (myToken != this.token) {
            return;
         }

         try {
            if (book != 0) {
               this.ready.set(new Search.Result(book, 0, 0, 0L, new int[]{book}));
               return;
            }

            boolean special = !"Venti".equals(style);
            Search.Result r = this.search.think(copy.copy(), d, special ? Math.max(100L, t * 11L / 20L) : t, n, gameSeed, p -> {
               if (myToken == this.token) {
                  this.liveDepth = p.depth();
                  this.liveScore = p.score();
               }
            });
            if (special && myToken == this.token) {
               r = Tricks.choose(copy, r, style, this.search, margin, Math.max(150L, t * 9L / 20L), () -> myToken != this.token);
            }

            if (myToken == this.token) {
               this.ready.set(r);
            }
         } catch (Throwable e) {
            if (myToken == this.token) {
               int[] legal = new int[256];
               Board fresh = new Board(copy.fen());
               int count = fresh.legalMoves(legal);
               this.ready.set(new Search.Result(count > 0 ? legal[0] : 0, 0, 0, 0L, new int[0]));
            }
         }
      });
   }

   void addPremove(int from, int to) {
      if (this.premoves.size() < 12) {
         this.premoves.add(new Premove(from, to));
         ChessSounds.play(ChessSounds.Kind.PREMOVE);
      }
   }

   void clearPremoves() {
      this.premoves.clear();
   }

   int[] displayPieces(int[] colors) {
      Board b = this.game.board();
      int[] pieces = b.piece.clone();
      System.arraycopy(b.color, 0, colors, 0, 64);
      for (Premove p : this.premoves) {
         int piece = pieces[p.from()];
         int color = colors[p.from()];
         if (piece == EMPTY) {
            continue;
         }

         if (piece == KING && Math.abs((p.to() & 7) - (p.from() & 7)) == 2 && (p.to() >> 3) == (p.from() >> 3)) {
            int rf = p.to() > p.from() ? (p.from() & 56) + 7 : p.from() & 56;
            int rt = p.to() > p.from() ? p.from() + 1 : p.from() - 1;
            if (pieces[rf] == ROOK && colors[rf] == color) {
               pieces[rt] = ROOK;
               colors[rt] = color;
               pieces[rf] = EMPTY;
               colors[rf] = EMPTY;
            }
         }

         pieces[p.to()] = piece == PAWN && ((p.to() >> 3) == 0 || (p.to() >> 3) == 7) ? QUEEN : piece;
         colors[p.to()] = color;
         pieces[p.from()] = EMPTY;
         colors[p.from()] = EMPTY;
      }

      return pieces;
   }

   static boolean canPremove(int piece, int color, int from, int to, int[] pieces, int[] colors) {
      if (from == to || piece == EMPTY) {
         return false;
      }

      int df = (to & 7) - (from & 7);
      int dr = (to >> 3) - (from >> 3);
      return switch (piece) {
         case PAWN -> {
            int dir = color == WHITE ? 1 : -1;
            int startRank = color == WHITE ? 1 : 6;
            yield dr == dir && Math.abs(df) <= 1 || df == 0 && dr == 2 * dir && (from >> 3) == startRank;
         }
         case KNIGHT -> (Board.knightAttacks(from) & 1L << to) != 0L;
         case BISHOP -> Math.abs(df) == Math.abs(dr);
         case ROOK -> df == 0 || dr == 0;
         case QUEEN -> Math.abs(df) == Math.abs(dr) || df == 0 || dr == 0;
         default -> {
            if ((Board.kingAttacks(from) & 1L << to) != 0L) {
               yield true;
            }

            int home = color == WHITE ? 4 : 60;
            yield from == home && dr == 0 && Math.abs(df) == 2;
         }
      };
   }
}
