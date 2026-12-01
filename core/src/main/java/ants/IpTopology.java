package ants;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public record IpTopology(Map<IpTopology.Tag, Set<IpTopology.Edge>> edgesByTag, long skippedConnections) {
    public record Tag(String app, String sourceZone, String destinationZone) {
        public static final Comparator<Tag> ORDER = Comparator.comparing(Tag::app)
                .thenComparing(Tag::sourceZone)
                .thenComparing(Tag::destinationZone);
    }

    public record Edge(String source, String destination) {
    }

    public static IpTopology read(Path connections) throws IOException {
        Map<Tag, Set<Edge>> edges = new TreeMap<>(Tag.ORDER);
        long[] skipped = {0};
        ConnectionParser.forEachRule(connections, rule -> {
            String source = rule.sourceIp();
            String destination = rule.destinationIp();
            if (source == null || destination == null) {
                skipped[0]++;
                return;
            }
            Tag tag = new Tag(rule.destinationAppOrUrl(), rule.sourceZoneId(), rule.destinationZoneId());
            edges.computeIfAbsent(tag, ignored -> new HashSet<>()).add(new Edge(source, destination));
        });
        return new IpTopology(edges, skipped[0]);
    }
}
