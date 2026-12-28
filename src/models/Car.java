package models;

public record Car(
        Long carId,
        Long teamId,
        String chassisNo,
        String modelName
) {}
