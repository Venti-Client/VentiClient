package dev.venti.modules.staff;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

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
   public String word = "";
   public String detail = "";
   public String message = "";
   public Status status = Status.OPEN;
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

   public String clock() {
      return CLOCK.format(this.local());
   }

   public String date() {
      return DateTimeFormatter.ISO_LOCAL_DATE.format(this.local());
   }

   public String shortTime() {
      LocalDateTime t = this.local();
      return t.toLocalDate().equals(LocalDateTime.now().toLocalDate()) ? CLOCK.format(t) : DAY_CLOCK.format(t);
   }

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
