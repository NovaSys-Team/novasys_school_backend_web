package com.novasys.school.controller.web.admin;

import java.util.List;

/**
 * Presentation data for the Admin Driver verification page.
 * Document tones map to the {@code tone-text--*} classes in admin-shell.css.
 */
public record AdminDriverVerification(List<Application> applications) {

    public record Application(String id, String initials, String avatarColor, String name, String summary,
                              String phone, String nic, String vehicle, String serviceArea, String applied,
                              List<Document> documents, String note) {

        /** A driver can only be approved when no document has failed its check. */
        public boolean ready() {
            return documents.stream().noneMatch(document -> document.tone().equals("danger"));
        }
    }

    public record Document(String name, String result, String tone) {
    }

    /** Fixed sample data matching the A02 designs; replace when backend work begins. */
    public static AdminDriverVerification sample() {
        return new AdminDriverVerification(List.of(
                new Application("nimal-silva", "NS", "lilac", "Nimal Silva", "Re-upload · 2 days waiting",
                        "+94 71 220 1984", "198512345678", "Nissan Caravan · WP KA-2210 · 12 seats",
                        "Rajagiriya, Kotte", "17 Oct 2026",
                        List.of(
                                new Document("Driving licence", "✓ Valid to 2030", "success"),
                                new Document("NIC", "✓ Matches name", "success"),
                                new Document("Insurance", "✗ Unreadable photo", "danger"),
                                new Document("Revenue licence", "✓ Valid to Mar 2027", "success"),
                                new Document("Fitness certificate", "Expires in 26 days", "warning"),
                                new Document("Police clearance", "✓ Issued Sep 2026", "success")),
                        "Insurance photo is blurry. Please upload a clear photo of the full certificate."),
                new Application("tharindu-rajapaksha", "TR", "peach", "Tharindu Rajapaksha", "New · 1 day waiting",
                        "+94 77 845 1120", "199023456789", "Toyota HiAce · WP PJ-8812 · 14 seats",
                        "Maharagama", "18 Oct 2026",
                        List.of(
                                new Document("Driving licence", "✓ Valid to 2028", "success"),
                                new Document("NIC", "✓ Matches name", "success"),
                                new Document("Insurance", "✓ Valid to Jan 2027", "success"),
                                new Document("Revenue licence", "✓ Valid", "success"),
                                new Document("Fitness certificate", "✓ Valid", "success"),
                                new Document("Police clearance", "✓ Issued Oct 2026", "success")),
                        ""),
                new Application("malini-wijesekara", "MW", "mint", "Malini Wijesekara", "New · today",
                        "+94 76 310 4452", "198834567890", "Toyota Coaster · WP NC-4076 · 26 seats",
                        "Nugegoda", "19 Oct 2026",
                        List.of(
                                new Document("Driving licence", "✓ Valid to 2029", "success"),
                                new Document("NIC", "✓ Matches name", "success"),
                                new Document("Insurance", "✓ Valid to Jun 2027", "success"),
                                new Document("Revenue licence", "✗ Expired", "danger"),
                                new Document("Fitness certificate", "✓ Valid", "success"),
                                new Document("Police clearance", "✓ Issued Aug 2026", "success")),
                        "Revenue licence has expired. Please upload the current one."),
                new Application("kasun-abeywardena", "KA", "cream", "Kasun Abeywardena", "Renewal · licence updated",
                        "+94 70 562 7718", "198245678901", "Nissan Caravan · WP PF-3954 · 14 seats",
                        "Dehiwala", "19 Oct 2026",
                        List.of(
                                new Document("Driving licence", "✓ Valid to 2031", "success"),
                                new Document("NIC", "✓ Matches name", "success"),
                                new Document("Insurance", "✓ Valid to Apr 2027", "success"),
                                new Document("Revenue licence", "✓ Valid", "success"),
                                new Document("Fitness certificate", "✓ Valid", "success"),
                                new Document("Police clearance", "✓ Issued Jul 2026", "success")),
                        "")));
    }
}
