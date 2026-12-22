package com.novasys.school.controller.web.admin;

import java.util.List;

/**
 * Presentation data for the Admin Reports page.
 * Tones map to the {@code tone--*} classes in admin-shell.css; icons name shapes in fragments/admin-icons.html.
 * Dates are ISO strings because they fill date inputs.
 */
public record AdminReports(List<ReportType> types, String from, String to, List<String> schools,
                           List<String> formats, List<RecentReport> recent) {

    public record ReportType(String id, String title, String description, String icon, String tone) {
    }

    public record RecentReport(String report, String period, String created, String format) {
    }

    /** Fixed sample data matching the A09 design; replace when backend work begins. */
    public static AdminReports sample() {
        return new AdminReports(
                List.of(
                        new ReportType("attendance", "Attendance", "Boarded, dropped and absent days per student",
                                "calendar-check", "teal"),
                        new ReportType("trips", "Trips & on-time", "Every trip, delays and GPS gaps by route",
                                "routes", "teal"),
                        new ReportType("payments", "Payments", "Invoices, collections, overdue and payouts",
                                "card", "coral"),
                        new ReportType("driver-performance", "Driver performance",
                                "Ratings, complaints, on-time and expiries", "star", "warning"),
                        new ReportType("incidents", "Incidents & SOS", "All SOS alerts with response times",
                                "alert", "danger"),
                        new ReportType("students-by-vehicle", "Students by vehicle",
                                "Which child rides in which vehicle", "fleet", "muted")),
                "2026-10-01",
                "2026-10-19",
                List.of("Royal", "St. Bridget’s", "Visakha"),
                List.of("PDF", "Excel", "CSV"),
                List.of(
                        new RecentReport("Payments", "Sep 2026", "1 Oct · Shehani K.", "Excel"),
                        new RecentReport("Attendance", "Sep 2026", "1 Oct · Shehani K.", "PDF"),
                        new RecentReport("Incidents & SOS", "Term 3", "28 Sep · Kavindu H.", "PDF")));
    }
}
