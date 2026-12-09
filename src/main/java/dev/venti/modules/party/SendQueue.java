package dev.venti.modules.party;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

public final class SendQueue {
   public static final int CAPACITY = 40;
   private static final long ECHO_MS = 15_000L;
   private final ArrayDeque<String> pending = new ArrayDeque<>();
   private final List<Echo> echoes = new ArrayList<>();
   private long lastSent = Long.MIN_VALUE / 2;

   private record Echo(String target, String body, long at) {
   }

   public boolean fits(int count) {
      return this.pending.size() + count <= CAPACITY;
   }

   public void add(String command) {
      this.pending.add(command);
   }

   public int size() {
      return this.pending.size();
   }

   public void clear() {
      this.pending.clear();
      this.echoes.clear();
   }

   public String poll(long now, long delay) {
      if (this.pending.isEmpty() || now - this.lastSent < delay) {
         return null;
      }

      this.lastSent = now;
      return this.pending.poll();
   }

   public void expectEcho(String target, String body, long now) {
      this.echoes.add(new Echo(target.toLowerCase(Locale.ROOT), body.strip(), now));
   }

   public boolean takeEcho(String target, String body, long now) {
      this.expire(now);
      String t = target == null ? "" : target.strip().toLowerCase(Locale.ROOT);
      String b = body == null ? "" : body.strip();
      for (Iterator<Echo> it = this.echoes.iterator(); it.hasNext(); ) {
         Echo e = it.next();
         if (e.target.equals(t) && e.body.equals(b)) {
            it.remove();
            return true;
         }
      }

      return false;
   }

   public boolean takeEchoLine(String line, long now) {
      this.expire(now);
      String text = line == null ? "" : line.strip();
      String lower = text.toLowerCase(Locale.ROOT);
      for (Iterator<Echo> it = this.echoes.iterator(); it.hasNext(); ) {
         Echo e = it.next();
         if (text.endsWith(e.body) && lower.contains(e.target)) {
            it.remove();
            return true;
         }
      }

      return false;
   }

   private void expire(long now) {
      this.echoes.removeIf(e -> now - e.at > ECHO_MS);
   }
}
