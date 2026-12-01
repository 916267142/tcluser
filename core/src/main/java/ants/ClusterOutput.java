package ants;

import ants.IpTopology.Tag;
import ants.algorithms.AggregationPlan;
import ants.algorithms.AggregationPlan.Rectangle;

import org.apache.commons.csv.CSVFormat;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class ClusterOutput {
    private static final long FIRST_PRIORITY = 1000;

    private final Map<List<String>, String> clusters = new LinkedHashMap<>();
    private final List<Relation> relations = new ArrayList<>();

    private record Relation(String source, String destination, boolean include, String tags) {
    }

    void add(Tag tag, AggregationPlan plan) {
        String tags = CSVFormat.RFC4180.format(tag.app(), tag.sourceZone(), tag.destinationZone());
        for (Rectangle rectangle : plan.includes()) {
            relations.add(new Relation(cluster(rectangle.sources()), cluster(rectangle.destinations()), true, tags));
        }
        // Exceptions follow positive rules so they have higher priority for the same tag.
        for (Rectangle rectangle : plan.excludes()) {
            relations.add(new Relation(cluster(rectangle.sources()), cluster(rectangle.destinations()), false, tags));
        }
    }

    private String cluster(List<String> members) {
        return clusters.computeIfAbsent(List.copyOf(members), ignored -> "C" + (clusters.size() + 1));
    }

    RunStatistics.Snapshot write(Path destination, RunStatistics statistics) throws IOException {
        Path directory = destination.toAbsolutePath().getParent();
        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, "clusters-", ".tmp");
        try {
            RunStatistics.Snapshot snapshot;
            try (BufferedWriter writer = Files.newBufferedWriter(temporary)) {
                writeContents(writer);
                writer.flush();
                snapshot = statistics.snapshot();
                writer.newLine();
                writer.write(snapshot.format());
            }
            try {
                Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            }
            return snapshot;
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private void writeContents(BufferedWriter out) throws IOException {
        out.write("Cluster:");
        out.newLine();
        for (var cluster : clusters.entrySet()) {
            out.write(cluster.getValue() + " : {" + String.join(", ", cluster.getKey()) + "}");
            out.newLine();
        }
        out.newLine();
        out.write("Relation:");
        out.newLine();
        long priority = FIRST_PRIORITY;
        for (Relation relation : relations) {
            out.write(relation.source() + " -> " + relation.destination()
                    + (relation.include() ? ", +, " : ", -, ") + priority++ + ", " + relation.tags());
            out.newLine();
        }
    }
}
