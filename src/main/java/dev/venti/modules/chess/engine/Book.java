package dev.venti.modules.chess.engine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public final class Book {
   private static final String[][] LINES = {
      {"King's Pawn Opening", "e4"},
      {"Queen's Pawn Opening", "d4"},
      {"English Opening", "c4"},
      {"Reti Opening", "Nf3"},
      {"Open Game", "e4 e5"},
      {"King's Knight Opening", "e4 e5 Nf3"},
      {"Italian Game", "e4 e5 Nf3 Nc6 Bc4"},
      {"Giuoco Piano", "e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6 d3"},
      {"Italian Game: Two Knights Defense", "e4 e5 Nf3 Nc6 Bc4 Nf6 d3 Be7"},
      {"Fried Liver Attack", "e4 e5 Nf3 Nc6 Bc4 Nf6 Ng5 d5 exd5 Nxd5 Nxf7"},
      {"Ruy Lopez", "e4 e5 Nf3 Nc6 Bb5"},
      {"Ruy Lopez: Morphy Defense", "e4 e5 Nf3 Nc6 Bb5 a6 Ba4 Nf6 O-O Be7 Re1 b5 Bb3 d6 c3 O-O"},
      {"Ruy Lopez: Berlin Defense", "e4 e5 Nf3 Nc6 Bb5 Nf6 O-O Nxe4 d4 Nd6 Bxc6 dxc6 dxe5 Nf5"},
      {"Scotch Game", "e4 e5 Nf3 Nc6 d4 exd4 Nxd4 Nf6 Nxc6 bxc6"},
      {"Petrov's Defense", "e4 e5 Nf3 Nf6 Nxe5 d6 Nf3 Nxe4 d4 d5"},
      {"Philidor Defense", "e4 e5 Nf3 d6 d4 Nf6 Nc3 Nbd7"},
      {"King's Gambit", "e4 e5 f4 exf4 Nf3 g5"},
      {"Vienna Game", "e4 e5 Nc3 Nf6 f4 d5"},
      {"Sicilian Defense", "e4 c5"},
      {"Sicilian Defense: Najdorf", "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6 Be3 e5 Nb3 Be6"},
      {"Sicilian Defense: Dragon", "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 g6 Be3 Bg7 f3 O-O"},
      {"Sicilian Defense: Open", "e4 c5 Nf3 Nc6 d4 cxd4 Nxd4 Nf6 Nc3 e5 Ndb5 d6"},
      {"Sicilian Defense: Alapin", "e4 c5 c3 Nf6 e5 Nd5 d4 cxd4 Nf3"},
      {"Sicilian Defense: Closed", "e4 c5 Nc3 Nc6 g3 g6 Bg2 Bg7 d3 d6"},
      {"French Defense", "e4 e6 d4 d5 Nc3 Nf6 Bg5 Be7 e5 Nfd7"},
      {"French Defense: Advance", "e4 e6 d4 d5 e5 c5 c3 Nc6 Nf3 Qb6"},
      {"Caro-Kann Defense", "e4 c6 d4 d5 Nc3 dxe4 Nxe4 Bf5 Ng3 Bg6"},
      {"Caro-Kann Defense: Advance", "e4 c6 d4 d5 e5 Bf5 Nf3 e6 Be2 c5"},
      {"Scandinavian Defense", "e4 d5 exd5 Qxd5 Nc3 Qa5 d4 Nf6 Nf3 c6"},
      {"Pirc Defense", "e4 d6 d4 Nf6 Nc3 g6 f4 Bg7 Nf3 O-O"},
      {"Alekhine's Defense", "e4 Nf6 e5 Nd5 d4 d6 Nf3 Bg4"},
      {"Queen's Gambit", "d4 d5 c4"},
      {"Queen's Gambit Declined", "d4 d5 c4 e6 Nc3 Nf6 Bg5 Be7 e3 O-O Nf3 h6"},
      {"Queen's Gambit Accepted", "d4 d5 c4 dxc4 Nf3 Nf6 e3 e6 Bxc4 c5"},
      {"Slav Defense", "d4 d5 c4 c6 Nf3 Nf6 Nc3 dxc4 a4 Bf5"},
      {"London System", "d4 d5 Bf4 Nf6 e3 e6 Nf3 c5 c3 Nc6 Nbd2"},
      {"London System", "d4 Nf6 Bf4 g6 e3 Bg7 Nf3 O-O Be2 d6"},
      {"King's Indian Defense", "d4 Nf6 c4 g6 Nc3 Bg7 e4 d6 Nf3 O-O Be2 e5"},
      {"Nimzo-Indian Defense", "d4 Nf6 c4 e6 Nc3 Bb4 e3 O-O Bd3 d5"},
      {"Queen's Indian Defense", "d4 Nf6 c4 e6 Nf3 b6 g3 Ba6"},
      {"Grunfeld Defense", "d4 Nf6 c4 g6 Nc3 d5 cxd5 Nxd5 e4 Nxc3 bxc3 Bg7"},
      {"Dutch Defense", "d4 f5 g3 Nf6 Bg2 e6 Nf3 Be7 O-O O-O"},
      {"Benoni Defense", "d4 Nf6 c4 c5 d5 e6 Nc3 exd5 cxd5 d6"},
      {"Catalan Opening", "d4 Nf6 c4 e6 g3 d5 Bg2 Be7 Nf3 O-O"},
      {"English Opening: Reversed Sicilian", "c4 e5 Nc3 Nf6 g3 d5 cxd5 Nxd5 Bg2"},
      {"English Opening: Symmetrical", "c4 c5 Nc3 Nc6 g3 g6 Bg2 Bg7"},
      {"Reti Opening", "Nf3 d5 g3 Nf6 Bg2 c6 O-O Bg4"},
      {"King's Indian Attack", "Nf3 d5 g3 Nf6 Bg2 e6 O-O Be7 d3 O-O"},
      {"Bird's Opening", "f4 d5 Nf3 Nf6 e3 g6"},
      {"Scholar's Mate Attempt", "e4 e5 Bc4 Nc6 Qh5 g6 Qf3 Nf6"}
   };
   private static Map<String, String> names;
   private static Map<String, List<Integer>> next;

   private Book() {
   }

   private static synchronized void init() {
      if (names != null) {
         return;
      }

      Map<String, String> n = new HashMap<>();
      Map<String, List<Integer>> x = new HashMap<>();
      for (String[] line : LINES) {
         Game g = new Game();
         StringBuilder key = new StringBuilder();
         String[] sans = line[1].split(" ");
         for (int i = 0; i < sans.length; i++) {
            int m = g.parse(sans[i]);
            if (m <= 0) {
               break;
            }

            List<Integer> list = x.computeIfAbsent(key.toString(), k -> new ArrayList<>());
            if (!list.contains(m)) {
               list.add(m);
            }

            key.append(m).append(',');
            g.play(m);
            if (i == sans.length - 1 || !n.containsKey(key.toString())) {
               n.put(key.toString(), line[0]);
            }
         }

         n.put(key.toString(), line[0]);
      }

      names = n;
      next = x;
   }

   private static String key(List<Integer> moves, int count) {
      StringBuilder key = new StringBuilder();
      for (int i = 0; i < count; i++) {
         key.append(moves.get(i)).append(',');
      }

      return key.toString();
   }

   public static boolean inBook(List<Integer> moves, int count) {
      init();
      return count > 0 && names.containsKey(key(moves, count));
   }

   public static String opening(List<Integer> moves) {
      init();
      String found = null;
      for (int i = 1; i <= Math.min(moves.size(), 24); i++) {
         String name = names.get(key(moves, i));
         if (name == null) {
            break;
         }

         found = name;
      }

      return found;
   }

   public static int move(List<Integer> moves, Random random) {
      init();
      List<Integer> list = next.get(key(moves, moves.size()));
      return list == null || list.isEmpty() ? 0 : list.get(random.nextInt(list.size()));
   }
}
