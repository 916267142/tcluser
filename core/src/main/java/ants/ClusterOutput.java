package ants;

import ants.IpAggregator.Candidate;
import ants.IpTopology.Tag;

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
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

final class ClusterOutput {
    private static final long FIRST_PRIORITY = 1000;

    private final Map<List<String>, String> clusters = new LinkedHashMap<>();
    private final List<Relation> relations = new ArrayList<>();

    private record Relation(String source, String destination, boolean include, String tags) {
    }

    void add(Tag tag, List<Candidate> candidates) {
        String tags = CSVFormat.RFC4180.format(tag.app(), tag.sourceZone(), tag.destinationZone());
        for (Candidate candidate : candidates) {
            relations.add(new Relation(cluster(candidate.rectangle().sources()),
                    cluster(candidate.rectangle().destinations()), true, tags));
        }
        Map<String, Set<String>> missingBySource = new TreeMap<>();
        for (Candidate candidate : candidates) {
            candidate.exceptions().forEach(edge -> missingBySource
                    .computeIfAbsent(edge.source(), ignored -> new TreeSet<>()).add(edge.destination()));
        }

        // Sources with the same excluded destinations can share one negative relation.
        Map<List<String>, List<String>> sourcesByMissing = new LinkedHashMap<>();
        missingBySource.forEach((source, destinations) -> sourcesByMissing
                .computeIfAbsent(List.copyOf(destinations), ignored -> new ArrayList<>()).add(source));
        // Later relations have higher priority, so these override the overlaps for this tag.
        sourcesByMissing.forEach((destinations, sources) ->
                relations.add(new Relation(cluster(sources), cluster(destinations), false, tags)));
    }

    private String cluster(List<String> members) {
        return clusters.computeIfAbsent(List.copyOf(members), ignored -> "C" + (clusters.size() + 1));
    }

    void write(Path destination) throws IOException {
        Path directory = destination.toAbsolutePath().getParent();
        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, "clusters-", ".tmp");
        try {
            try (BufferedWriter writer = Files.newBufferedWriter(temporary)) {
                writeContents(writer);
            }
            try {
                Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private void writeContents(BufferedWriter out) throws IOException {
        out.write("Cluster:");
        out.newLine();
        for (var cluster : clusters.entrySet()) {
            out.write("%s : {%s}".formatted(cluster.getValue(), String.join(", ", cluster.getKey())));
            out.newLine();
        }
        out.newLine();
        out.write("Relation:");
        out.newLine();
        long priority = FIRST_PRIORITY;
        for (Relation relation : relations) {
            out.write("%s -> %s, %s, %d, %s".formatted(relation.source(), relation.destination(),
                    relation.include() ? "+" : "-", priority++, relation.tags()));
            out.newLine();
        }
    }
}
