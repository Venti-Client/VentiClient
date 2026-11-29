package dev.venti.modules.staff;

/** What a violation is for: each has its own toggle, reason and command templates. */
public enum StaffCategory {
   SLUR("Slur", "slur", "Hate speech (slur)", 0xFFFF5C6C, "3d, 7d, 30d", "", "", ""),
   HARASSMENT("Harassment", "harassment", "Harassment", 0xFFFF9A4A, "1d, 3d, 7d", "/tempban {player.name} {duration} {player.violation}", "", ""),
   ADVERTISING("Advertising", "advertising", "Advertising", 0xFF5AB4FF, "7d, 14d, 30d", "/tempban {player.name} {duration} {player.violation}", "", ""),
   SPAM("Spam", "spam", "Spamming", 0xFFFFD45A, "10m, 30m, 1h", "/mute {player.name} {duration} {player.violation}", "", "/mute {player.name} {duration} {player.violation}"),
   CAPS("Caps", "caps", "Excessive caps", 0xFFB592FF, "5m, 15m, 1h", "/mute {player.name} {duration} {player.violation}", "", "/mute {player.name} {duration} {player.violation}"),
   KEYWORD("Keyword", "keyword", "Watched keyword", 0xFF4FE3A8, "1h, 1d, 3d", "", "", "");

   public final String label;
   public final String key;
   public final String defaultReason;
   /** ARGB chip colour on the Violations page. */
   public final int color;
   /** Escalating {duration} steps: first offence, second, third and later. */
   public final String defaultDurations;
   /** Default per-category templates; blank means "use the main template". */
   public final String defaultCommand;
   public final String defaultFirst;
   public final String defaultMute;

   StaffCategory(String label, String key, String reason, int color, String durations, String command, String first, String mute) {
      this.defaultDurations = durations;
      this.label = label;
      this.key = key;
      this.defaultReason = reason;
      this.color = color;
      this.defaultCommand = command;
      this.defaultFirst = first;
      this.defaultMute = mute;
   }

   public static StaffCategory byKey(String key) {
      for (StaffCategory c : values()) {
         if (c.key.equals(key)) {
            return c;
         }
      }

      return KEYWORD;
   }

   public static StaffCategory byLabel(String label) {
      for (StaffCategory c : values()) {
         if (c.label.equals(label)) {
            return c;
         }
      }

      return SLUR;
   }
}
