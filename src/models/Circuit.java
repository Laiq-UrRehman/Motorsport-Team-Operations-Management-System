package models;

public record Circuit(
        Long circuitId,
        String circuitCode,
        String circuitName,
        String city,
        String country,
        int lengthM
) {}
