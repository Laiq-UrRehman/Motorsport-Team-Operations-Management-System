package models;

public record Component(
        Long componentId,
        Long teamId,
        String serialNo,
        String partType
) {}
