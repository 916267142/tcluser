package ants;

public record Rule(
        String sourceIp,
        String destinationIp,
        String destinationAppOrUrl,
        String sourceZoneId,
        String destinationZoneId
) {
}
