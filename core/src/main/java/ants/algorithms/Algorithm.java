package ants.algorithms;

import ants.IpTopology;
import ants.IpTopology.Edge;
import ants.IpTopology.Tag;
import ants.algorithms.HierarchicalAggregator.Thresholds;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

public enum Algorithm {
    WEIGHTED, BICLIQUE, FAST, HIERARCHICAL;

    public String cliName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Algorithm fromCliName(String name) {
        for (Algorithm algorithm : values()) {
            if (algorithm.cliName().equals(name)) {
                return algorithm;
            }
        }
        return null;
    }

    public long run(Path input, int ruleCost, int exceptionCost, Thresholds thresholds,
                    BiConsumer<Tag, AggregationPlan> output) throws IOException {
        return switch (this) {
            case WEIGHTED -> runByTag(input, output, edges -> WeightedSetCover.aggregate(edges, ruleCost, exceptionCost));
            case BICLIQUE -> runByTag(input, output, GreedyBicliqueCover::aggregate);
            case FAST -> FastIpAggregator.aggregate(input, output, ruleCost, exceptionCost);
            case HIERARCHICAL -> runByTag(input, output, edges -> HierarchicalAggregator.aggregate(edges, thresholds));
        };
    }

    private static long runByTag(Path input, BiConsumer<Tag, AggregationPlan> output,
                                 Function<Set<Edge>, AggregationPlan> aggregate) throws IOException {
        IpTopology topology = IpTopology.read(input);
        topology.edgesByTag().forEach((tag, edges) -> output.accept(tag, aggregate.apply(edges)));
        return topology.skippedConnections();
    }
}
