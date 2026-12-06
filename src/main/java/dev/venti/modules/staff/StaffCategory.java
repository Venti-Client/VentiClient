package dev.venti.modules.staff;

public enum StaffCategory {
   SLUR("Slur", "slur", "Hate speech (slur)", 0xFFFF5C6C, "3d, 7d, 30d", "", "", ""),
   THREAT("Threat", "threat", "Threats", 0xFFFF9A4A, "7d, 30d, 90d", "/tempban {player.name} {duration} {player.violation}", "", "");

   public final String label;
   public final String key;
   public final String defaultReason;
   public final int color;
   public final String defaultDurations;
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

      return SLUR;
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
