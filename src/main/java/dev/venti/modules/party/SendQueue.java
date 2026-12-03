package dev.venti.modules.party;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * Commands waiting to be sent, spaced at least {@code delay} ms apart so servers don't kick for spam, plus the
 * echoes of our own party messages to hide. Only commands the user typed are queued. Plain Java (no Minecraft
 * classes) so it can be checked offline: tools/party-check.
 */
public final class SendQueue {
   /** How many commands may wait at once; more are refused rather than queued. */
   public static final int CAPACITY = 40;
   private static final long ECHO_MS = 15_000L;
   private final ArrayDeque<String> pending = new ArrayDeque<>();
   private final List<Echo> echoes = new ArrayList<>();
   private long lastSent = Long.MIN_VALUE / 2;

   private record Echo(String target, String body, long at) {
   }

   /** Whether {@code count} more commands fit. */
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

   /** The next command when it is due ({@code delay} ms after the last one), else null. */
   public String poll(long now, long delay) {
      if (this.pending.isEmpty() || now - this.lastSent < delay) {
         return null;
      }

      this.lastSent = now;
      return this.pending.poll();
   }

   /** Remembers that a party message to {@code target} will be echoed back by the server. */
   public void expectEcho(String target, String body, long now) {
      this.echoes.add(new Echo(target.toLowerCase(Locale.ROOT), body.strip(), now));
   }

   /** True (once) when this outgoing whisper is the echo of a party message we sent. */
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

   /** True (once) when a server-formatted line ("[me -> Steve] [PC] hi") is the echo of a party message we sent. */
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
