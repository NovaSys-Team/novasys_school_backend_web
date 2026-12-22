package com.novasys.school.controller.web.admin;

import java.util.List;

/**
 * Presentation data for the Admin Students page.
 * Badge tones map to the {@code tone--*} and {@code tone-text--*} classes in admin-shell.css.
 */
public record AdminStudents(int total, int withVehicle, List<Student> students) {

    /** {@code plate} is null while the student has no vehicle; {@code vehicleNote} then describes the request. */
    public record Student(String id, String initial, String avatarColor, String name, String grade, String school,
                          String parent, String plate, String vehicleNote, Badge fee, Badge today) {

        public boolean assigned() {
            return plate != null;
        }

        /** Counts both upcoming and overdue fees. */
        public boolean feesDue() {
            return fee.tone().equals("warning") || fee.tone().equals("danger");
        }

        /** The text matched by the search box: student, parent and plate. */
        public String searchText() {
            return String.join(" ", name, parent, assigned() ? plate : "");
        }
    }

    public record Badge(String label, String tone) {
    }

    public String summary() {
        return total + " students · " + withVehicle + " with a vehicle · " + (total - withVehicle) + " waiting";
    }

    public List<String> schools() {
        return students.stream().map(Student::school).distinct().sorted().toList();
    }

    /** Fixed sample data matching the A08 design; replace when backend work begins. */
    public static AdminStudents sample() {
        Badge paid = new Badge("Paid", "success");
        Badge due = new Badge("Due", "warning");
        Badge atSchool = new Badge("At school", "success");
        return new AdminStudents(636, 618, List.of(
                new Student("sanuli-perera", "S", "peach", "Sanuli Perera", "Grade 5", "Visakha",
                        "Nadeesha Perera", "WP PH-4521", "Ruwan J.", paid, atSchool),
                new Student("kavin-perera", "K", "mint", "Kavin Perera", "Grade 2", "Royal",
                        "Nadeesha Perera", "WP PH-4521", "Ruwan J.", paid, new Badge("Absent PM", "coral")),
                new Student("thisal-gunawardena", "T", "lilac", "Thisal Gunawardena", "Grade 7", "Royal",
                        "Chathura Gunawardena", "WP PH-4521", "Ruwan J.", new Badge("Overdue", "danger"), atSchool),
                new Student("amaya-silva", "A", "peach", "Amaya Silva", "Grade 3", "Visakha",
                        "Ruwini Silva", "WP NB-7731", "Kumari W.", due, atSchool),
                new Student("hiruni-bandara", "H", "cream", "Hiruni Bandara", "Grade 4", "Visakha",
                        "Pradeep Bandara", "WP CAB-1190", "Dilshan F.", due, new Badge("On the bus", "teal")),
                new Student("nethmi-fernando", "N", "lilac", "Nethmi Fernando", "Grade 6", "St. Bridget’s",
                        "Sunethra Fernando", null, "Request pending · Kumari W.", new Badge("—", "muted"),
                        new Badge("Not riding", "muted"))));
    }
}
