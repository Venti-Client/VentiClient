package dev.venti.modules.staff;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public final class StaffMatcher {
   public static final String SLUR = "slur";
   public static final String THREAT = "threat";

   private static final String[] BUILT_IN_SLURS = {
      "avtt*", "*avttre*", "*avttn*", "avt", "avtyrg*", "puvax", "tbbx", "fcvp", "jrgonpx*", "xvxr", "ornare", "pbba", "cnxv",
      "gbjryurnq*", "enturnq*", "wvtnobb*", "mvccreurnq*", "jbt", "erqfxva*", "cbepu zbaxrl", "fnaq avttre", "*snttbg*", "snt", "qlxr",
      "ubzb", "cbbsgre*", "shqtrcnpxre*", "genaal", "genaavr", "furznyr*", "gebba", "urfur", "ynqlobl*", "ergneq*", "gneq", "fcnm",
      "zbatbybvq*"
   };
   private static final String[] BUILT_IN_THREATS = {
      "xlf", "xvyy lbhefrys|hefrys|lbfrys|lnfrys|hfrys|lbhefryirf", "xvyy lbhe|he|lb frys", "arpx lbhefrys|hefrys|lbfrys",
      "unat lbhefrys|hefrys|lbfrys", "hanyvir lbhefrys|hefrys|lbfrys", "qevax oyrnpu", "fyvg lbhe|he jevfg", "tb pbzzvg fhvpvqr|fhpvqr",
      "qvr vey", "qvr va erny yvsr", "xvyy|zheqre|fgno|fubbg|uheg|orng|fgenatyr|encr lbh|h|ln vey",
      "xvyy|zheqre|fgno|fubbg|uheg|orng lbh|h|ln va erny yvsr",
      "xvyy|zheqre|fgno|fubbg|uheg lbhe|he snzvyl|zbz|zbgure|qnq|sngure|fvfgre|oebgure|xvqf", "encr lbh|h|ln|lbhe|he", "svaq lbh|h|ln vey",
      "svaq lbh|h|ln naq xvyy|uheg|zheqre|fgno|encr lbh|h|ln", "fubj hc ng lbhe|he ubhfr|ubzr|qbbe|fpubby",
      "chyy hc gb|ng lbhe|he ubhfr|ubzr|fpubby", "xabj jurer lbh|h|ln yvir|fgnl", "svaq|sbhaq jurer lbh|h|ln yvir|fgnl",
      "xabj|tbg|unir lbhe|he nqqerff|nqerff|nqql|vc|ybpngvba", "yrnx* lbhe|he nqqerff|nqerff|nqql|vc|vasb|ybpngvba|snpr|cvpf",
      "cbfg* lbhe|he nqqerff|nqerff|nqql|vc", "qbk* lbh|h|ln|lbhe|he", "genpx|genpr lbhe|he vc|nqqerff|nqerff|ybpngvba|ubhfr",
      "fjng* lbh|h|ln|lbhe|he", "trg lbh|h|ln fjnggrq", "qqbf* lbh|h|ln|lbhe|he", "qqbf* gur|guvf freire|argjbex|frei",
      "obbg* lbh|h|ln bss|bssyvar", "uvg lbh|h|ln bssyvar", "penfu lbhe|he vagrearg|jvsv|ebhgre"
   };
   private static final String[] BUILT_IN_ALLOW = {
      "favttre", "avttneq", "avtty", "ergneqnag", "fcvpx", "pbbaubhaq", "fphagubecr"
   };

   private static final Map<Character, Character> LEET = Map.ofEntries(
      Map.entry('1', 'i'), Map.entry('3', 'e'), Map.entry('0', 'o'), Map.entry('4', 'a'), Map.entry('5', 's'), Map.entry('7', 't'),
      Map.entry('@', 'a'), Map.entry('$', 's'), Map.entry('!', 'i'), Map.entry('|', 'i')
   );
   private static final Map<Character, Character> LOOK_ALIKE = Map.ofEntries(
      Map.entry('а', 'a'), Map.entry('в', 'b'), Map.entry('е', 'e'), Map.entry('ё', 'e'), Map.entry('к', 'k'), Map.entry('м', 'm'),
      Map.entry('н', 'h'), Map.entry('о', 'o'), Map.entry('р', 'p'), Map.entry('с', 'c'), Map.entry('т', 't'), Map.entry('у', 'y'),
      Map.entry('х', 'x'), Map.entry('і', 'i'), Map.entry('ї', 'i'), Map.entry('ѕ', 's'), Map.entry('ј', 'j'), Map.entry('ԁ', 'd'),
      Map.entry('ɡ', 'g'), Map.entry('α', 'a'), Map.entry('β', 'b'), Map.entry('ε', 'e'), Map.entry('ι', 'i'), Map.entry('κ', 'k'),
      Map.entry('ν', 'v'), Map.entry('ο', 'o'), Map.entry('ρ', 'p'), Map.entry('τ', 't'), Map.entry('υ', 'u'), Map.entry('χ', 'x')
   );
   private static final Pattern MARKS = Pattern.compile("\\p{M}+");
   private static final Pattern SPACE = Pattern.compile("\\s+");

   public enum Mode {
      WHOLE,
      START,
      ANY
   }

   public static final class Term {
      public final String source;
      public final String category;
      public final Mode mode;
      final Pattern[] parts;
      final Pattern last;
      final Pattern loose;
      final int letters;

      private Term(String source, String category, List<String> cores, List<Mode> modes, int letters) {
         this.source = source;
         this.category = category;
         int n = cores.size();
         this.mode = modes.get(n - 1);
         this.parts = new Pattern[n];
         for (int i = 0; i < n; i++) {
            this.parts[i] = Pattern.compile(switch (modes.get(i)) {
               case WHOLE -> "^" + cores.get(i) + "$";
               case START -> "^" + cores.get(i);
               case ANY -> cores.get(i);
            });
         }

         String lastCore = cores.get(n - 1);
         this.last = Pattern.compile(switch (this.mode) {
            case WHOLE -> "^" + lastCore + "(?:e?s+|z+)?$";
            case START -> "^" + lastCore;
            case ANY -> lastCore;
         });
         this.loose = Pattern.compile(lastCore);
         this.letters = letters;
      }

      boolean single() {
         return this.parts.length == 1;
      }

      boolean matchesWord(String word) {
         return !word.isEmpty() && this.last.matcher(word).find();
      }
   }

   public record Hit(String category, String term, String word, String normalized) {
   }

   private record Token(String raw, String leet, String plain, boolean allowed) {
      String variant(int i) {
         return i == 0 ? this.leet : this.plain;
      }
   }

   private final List<Term> terms;
   private final List<String> allowPrefixes = new ArrayList<>();
   private final Set<String> allowExact = new HashSet<>();

   public StaffMatcher(List<Term> terms, Collection<String> ignore) {
      this.terms = List.copyOf(terms);
      for (String encoded : BUILT_IN_ALLOW) {
         this.allowPrefixes.add(leet(rot13(encoded)));
      }

      for (String entry : ignore) {
         String e = entry == null ? "" : entry.strip();
         if (e.endsWith("*")) {
            String p = leet(e.replace("*", ""));
            if (!p.isEmpty()) {
               this.allowPrefixes.add(p);
            }
         } else {
            String w = leet(e);
            if (!w.isEmpty()) {
               this.allowExact.add(w);
            }
         }
      }
   }

   public static List<Term> builtIn(String category) {
      String[] source = THREAT.equals(category) ? BUILT_IN_THREATS : BUILT_IN_SLURS;
      List<Term> out = new ArrayList<>();
      for (String encoded : source) {
         Term t = term(rot13(encoded), category);
         if (t != null) {
            out.add(t);
         }
      }

      return out;
   }

   public static Term term(String entry, String category) {
      if (entry == null) {
         return null;
      }

      String e = entry.strip();
      List<String> cores = new ArrayList<>();
      List<Mode> modes = new ArrayList<>();
      int letters = 0;
      for (String word : SPACE.split(e)) {
         boolean lead = word.startsWith("*");
         boolean trail = word.endsWith("*");
         StringBuilder alt = new StringBuilder();
         int shortest = Integer.MAX_VALUE;
         for (String option : word.replace("*", "").split("\\|")) {
            String n = leet(option);
            if (!n.isEmpty()) {
               alt.append(alt.length() == 0 ? "" : "|").append(core(n));
               shortest = Math.min(shortest, n.length());
            }
         }

         if (alt.length() > 0) {
            cores.add("(?:" + alt + ")");
            modes.add(lead ? Mode.ANY : trail ? Mode.START : Mode.WHOLE);
            letters += shortest;
         }
      }

      return cores.isEmpty() ? null : new Term(e, category, cores, modes, letters);
   }

   public List<Hit> find(String text) {
      List<Token> tokens = this.tokens(text);
      Map<Term, Hit> hits = new LinkedHashMap<>();
      for (Term term : this.terms) {
         Hit hit = term.single() ? this.findSingle(term, tokens) : findPhrase(term, tokens);
         if (hit != null) {
            hits.put(term, hit);
         }
      }

      return new ArrayList<>(hits.values());
   }

   public Hit first(String text) {
      List<Hit> all = this.find(text);
      return all.isEmpty() ? null : all.get(0);
   }

   private Hit findSingle(Term term, List<Token> tokens) {
      for (Token token : tokens) {
         if (token.allowed) {
            continue;
         }

         for (int v = 0; v < 2; v++) {
            if (term.matchesWord(token.variant(v))) {
               return new Hit(term.category, term.source, token.raw, token.variant(v));
            }
         }
      }

      if (term.mode == Mode.WHOLE || term.letters >= 5) {
         for (int i = 0; i + 1 < tokens.size(); i++) {
            Token a = tokens.get(i);
            Token b = tokens.get(i + 1);
            if (a.allowed || b.allowed) {
               continue;
            }

            for (int v = 0; v < 2; v++) {
               String x = a.variant(v);
               String y = b.variant(v);
               if (!x.isEmpty() && !y.isEmpty() && term.matchesWord(x + y) && !term.matchesWord(x) && !term.matchesWord(y)) {
                  return new Hit(term.category, term.source, a.raw + " " + b.raw, x + y);
               }
            }
         }
      }

      int i = 0;
      while (i < tokens.size()) {
         if (tokens.get(i).leet.length() != 1) {
            i++;
            continue;
         }

         int j = i;
         StringBuilder joined = new StringBuilder();
         StringBuilder raw = new StringBuilder();
         while (j < tokens.size() && tokens.get(j).leet.length() == 1) {
            joined.append(tokens.get(j).leet);
            raw.append(raw.length() == 0 ? "" : " ").append(tokens.get(j).raw);
            j++;
         }

         if (j - i >= 3 && term.loose.matcher(joined).find()) {
            return new Hit(term.category, term.source, raw.toString(), joined.toString());
         }

         i = j;
      }

      return null;
   }

   private static Hit findPhrase(Term term, List<Token> tokens) {
      int n = term.parts.length;
      for (int start = 0; start + n <= tokens.size(); start++) {
         boolean all = true;
         for (int k = 0; k < n && all; k++) {
            Token token = tokens.get(start + k);
            Pattern p = k == n - 1 ? term.last : term.parts[k];
            all = p.matcher(token.leet).find() || !token.plain.isEmpty() && p.matcher(token.plain).find();
         }

         if (all) {
            StringBuilder raw = new StringBuilder();
            StringBuilder norm = new StringBuilder();
            for (int k = 0; k < n; k++) {
               raw.append(k == 0 ? "" : " ").append(tokens.get(start + k).raw);
               norm.append(k == 0 ? "" : " ").append(tokens.get(start + k).leet);
            }

            return new Hit(term.category, term.source, raw.toString(), norm.toString());
         }
      }

      return null;
   }

   private List<Token> tokens(String text) {
      List<Token> out = new ArrayList<>();
      if (text == null) {
         return out;
      }

      for (String raw : SPACE.split(text.strip())) {
         String leet = leet(raw);
         if (leet.isEmpty()) {
            continue;
         }

         String plain = plain(raw);
         out.add(new Token(raw, leet, plain, this.allowed(leet) || !plain.isEmpty() && this.allowed(plain)));
      }

      return out;
   }

   private boolean allowed(String word) {
      for (String prefix : this.allowPrefixes) {
         if (word.startsWith(prefix)) {
            return true;
         }
      }

      return this.allowExact.contains(word)
         || word.endsWith("s") && this.allowExact.contains(word.substring(0, word.length() - 1))
         || word.endsWith("es") && this.allowExact.contains(word.substring(0, word.length() - 2));
   }

   static String fold(String raw) {
      String s = MARKS.matcher(Normalizer.normalize(raw, Normalizer.Form.NFKD)).replaceAll("").toLowerCase(Locale.ROOT);
      StringBuilder b = new StringBuilder(s.length());
      for (int i = 0; i < s.length(); i++) {
         char c = s.charAt(i);
         b.append(LOOK_ALIKE.getOrDefault(c, c));
      }

      return b.toString();
   }

   public static String leet(String raw) {
      String s = fold(raw);
      StringBuilder b = new StringBuilder(s.length());
      for (int i = 0; i < s.length(); i++) {
         char c = s.charAt(i);
         if (c >= 'a' && c <= 'z') {
            b.append(c);
         } else if (LEET.containsKey(c)) {
            b.append(LEET.get(c));
         } else if (c >= '0' && c <= '9') {
            b.append(c);
         }
      }

      return b.toString();
   }

   static String plain(String raw) {
      String s = fold(raw);
      StringBuilder b = new StringBuilder(s.length());
      for (int i = 0; i < s.length(); i++) {
         char c = s.charAt(i);
         if (c >= 'a' && c <= 'z') {
            b.append(c);
         }
      }

      return b.toString();
   }

   static String core(String word) {
      StringBuilder b = new StringBuilder();
      int i = 0;
      while (i < word.length()) {
         char c = word.charAt(i);
         int j = i;
         while (j < word.length() && word.charAt(j) == c) {
            j++;
         }

         int run = j - i;
         b.append(c).append(run == 1 ? "+" : "{" + run + ",}");
         i = j;
      }

      return b.toString();
   }

   public static String mask(String word) {
      if (word == null || word.isEmpty()) {
         return "";
      }

      StringBuilder out = new StringBuilder(word.length());
      int first = -1;
      int last = -1;
      for (int i = 0; i < word.length(); i++) {
         if (Character.isLetterOrDigit(word.charAt(i)) || LEET.containsKey(word.charAt(i))) {
            if (first < 0) {
               first = i;
            }

            last = i;
         }
      }

      int letters = 0;
      for (int i = first; i >= 0 && i <= last; i++) {
         if (!Character.isWhitespace(word.charAt(i))) {
            letters++;
         }
      }

      for (int i = 0; i < word.length(); i++) {
         char c = word.charAt(i);
         boolean keep = i == first || i == last && letters > 3 || Character.isWhitespace(c) || i < first || i > last;
         out.append(keep ? c : '*');
      }

      return out.toString();
   }

   public static String maskIn(String text, String word) {
      if (text == null || word == null || word.isBlank()) {
         return text;
      }

      return text.replace(word, mask(word));
   }

   public static String rot13(String s) {
      StringBuilder b = new StringBuilder(s.length());
      for (int i = 0; i < s.length(); i++) {
         char c = s.charAt(i);
         if (c >= 'a' && c <= 'z') {
            c = (char)('a' + (c - 'a' + 13) % 26);
         } else if (c >= 'A' && c <= 'Z') {
            c = (char)('A' + (c - 'A' + 13) % 26);
         }

         b.append(c);
      }

      return b.toString();
   }
}
