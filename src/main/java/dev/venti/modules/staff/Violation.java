package dev.venti.modules.staff;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** One flagged chat message, as shown on the Violations page and saved to config/venti/staff-violations.json. */
public final class Violation {
   private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
   private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");
   private static final DateTimeFormatter DAY_CLOCK = DateTimeFormatter.ofPattern("MMM d HH:mm");

   public enum Status {
      OPEN("Open"),
      HANDLED("Handled"),
      FALSE_POSITIVE("False positive");

      public final String label;

      Status(String label) {
         this.label = label;
      }
   }

   public long id;
   public long time;
   public String server = "";
   public String player = "";
   public String uuid;
   public StaffCategory category = StaffCategory.SLUR;
   /** The words as written in the message (unmasked). */
   public String word = "";
   /** The list term or rule that matched, e.g. "spic" or "repeated message". */
   public String detail = "";
   public String message = "";
   public Status status = Status.OPEN;
   /** Logged since the game started (not loaded from the history file). */
   public transient boolean session;

   public boolean open() {
      return this.status == Status.OPEN;
   }

   private LocalDateTime local() {
      return LocalDateTime.ofInstant(Instant.ofEpochMilli(this.time), ZoneId.systemDefault());
   }

   public String stamp() {
      return STAMP.format(this.local());
   }

   /** HH:mm:ss */
   public String clock() {
      return CLOCK.format(this.local());
   }

   /** yyyy-MM-dd */
   public String date() {
      return DateTimeFormatter.ISO_LOCAL_DATE.format(this.local());
   }

   /** "14:03:12" for today, "Nov 28 14:03" for older entries. */
   public String shortTime() {
      LocalDateTime t = this.local();
      return t.toLocalDate().equals(LocalDateTime.now().toLocalDate()) ? CLOCK.format(t) : DAY_CLOCK.format(t);
   }

   /** "[2026-11-29 14:03:12] play.example.net | Steve: message" — the line "Copy evidence" puts on the clipboard. */
   public String evidence() {
      return "[" + this.stamp() + "] " + (this.server.isBlank() ? "unknown server" : this.server) + " | " + this.player + ": " + this.message;
   }

   public static String ago(long time) {
      long s = Math.max(0L, (System.currentTimeMillis() - time) / 1000L);
      if (s < 60L) {
         return s + "s ago";
      } else if (s < 3600L) {
         return s / 60L + "m ago";
      } else if (s < 86400L) {
         return s / 3600L + "h ago";
      } else {
         return s / 86400L + "d ago";
      }
   }
}
