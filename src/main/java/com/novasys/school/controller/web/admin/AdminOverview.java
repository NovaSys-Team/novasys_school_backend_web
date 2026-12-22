package com.novasys.school.controller.web.admin;

import java.util.List;

/**
 * Presentation data for the Admin Overview page.
 * Tones map to the {@code tone--*} classes in admin-shell.css.
 */
public record AdminOverview(
        String dateLabel,
        String greeting,
        String sosAlert,
        List<Metric> metrics,
        List<DailyCount> dailyCounts,
        List<AttentionItem> attentionItems,
        List<Trip> trips) {

    public record Metric(String label, String value, String note, String noteTone) {
    }

    public record DailyCount(String day, int students, boolean inProgress) {
    }

    public record AttentionItem(int count, String title, String detail, String tone) {
    }

    public record Trip(String driver, String plate, String route, String onBoard,
                       String gps, String gpsTone, String eta, String status, String statusTone) {
    }

    /** Fixed sample data matching the A01 design; replace when backend work begins. */
    public static AdminOverview sample() {
        return new AdminOverview(
                "Monday, 19 October 2026 · 07:14",
                "Good morning, Shehani",
                "SOS · Breakdown · Ruwan Jayasinghe (WP PH-4521) · 11 students on board · Nawala Rd · 1 min ago",
                List.of(
                        new Metric("Trips running now", "18 / 42", "24 completed or scheduled", "muted"),
                        new Metric("Students on board", "214", "12 absent today", "muted"),
                        new Metric("On-time arrivals (7 days)", "94%", "▲ 2 pts vs last week", "success"),
                        new Metric("Pending verifications", "4", "Oldest waiting 2 days", "warning"),
                        new Metric("October collected", "LKR 4.2M", "78% of LKR 5.4M", "muted"),
                        new Metric("Open support tickets", "9", "3 complaints", "coral")),
                List.of(
                        new DailyCount("6 Oct", 452, false),
                        new DailyCount("7 Oct", 448, false),
                        new DailyCount("8 Oct", 455, false),
                        new DailyCount("9 Oct", 431, false),
                        new DailyCount("12 Oct", 450, false),
                        new DailyCount("13 Oct", 446, false),
                        new DailyCount("14 Oct", 458, false),
                        new DailyCount("15 Oct", 440, false),
                        new DailyCount("16 Oct", 397, false),
                        new DailyCount("19 Oct", 214, true)),
                List.of(
                        new AttentionItem(1, "Substitute needed Fri 23 Oct", "Ruwan J. on leave · 14 students", "coral"),
                        new AttentionItem(3, "Documents expiring in 30 days", "Fitness, insurance, revenue licence", "warning"),
                        new AttentionItem(4, "Driver applications to review", "Includes 1 re-upload", "teal"),
                        new AttentionItem(23, "Overdue invoices", "LKR 195,500 outstanding", "danger"),
                        new AttentionItem(2, "Driver change requests", "Parents asking to switch driver", "muted")),
                List.of(
                        new Trip("Ruwan Jayasinghe", "WP PH-4521", "Rajagiriya → Visakha, Royal", "11 / 11",
                                "Live · 6s", "teal", "—", "SOS open", "danger"),
                        new Trip("Kumari Wickramasinghe", "WP NB-7731", "Kotte → St. Bridget’s", "19 / 21",
                                "Live · 4s", "teal", "07:22", "On time", "success"),
                        new Trip("Dilshan Fernando", "WP CAB-1190", "Nugegoda → Visakha", "8 / 9",
                                "Last 2 min ago", "warning", "~07:31", "GPS stale", "warning"),
                        new Trip("Asanka Perera", "WP PE-3306", "Dehiwala → Royal", "12 / 12",
                                "Live · 9s", "teal", "07:35", "Running 6 min late", "coral")));
    }
}
