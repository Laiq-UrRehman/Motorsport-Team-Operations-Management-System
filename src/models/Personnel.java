package models;

import java.util.List;

public sealed interface Personnel permits Driver, Engineer, Mechanic {
    Long personnelId();
    String firstName();
    String lastName();
    String email();
    List<String> phones();
}
