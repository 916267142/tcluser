package ants;

import java.io.IOException;

public class Main {
    public static void main(String[] args) throws IOException {
        CmdParser.Options options = CmdParser.parse(args, System.out);
        if (options == null) {
            return;
        }

        try (RunStatistics statistics = new RunStatistics()) {
            IpTopology topology = IpTopology.read(options.connections());
            ClusterOutput output = new ClusterOutput();
            for (var entry : topology.edgesByTag().entrySet()) {
                if (options.algorithm() == IpAggregator.Algorithm.HIERARCHICAL) {
                    var plan = HierarchicalAggregator.aggregate(entry.getValue(), options.thresholds());
                    output.add(entry.getKey(), plan.includes(), plan.excludes());
                } else {
                    output.add(entry.getKey(), IpAggregator.aggregate(entry.getValue(),
                            options.algorithm(), options.ruleCost(), options.exceptionCost()));
                }
            }
            RunStatistics.Snapshot snapshot = output.write(options.result(), statistics);
            System.out.println(options.result());
            System.out.print(snapshot.format());
            if (topology.skippedConnections() > 0) {
                System.err.printf("Skipped %,d connection records with a blank IP.%n",
                        topology.skippedConnections());
            }
        }
        if (options.draw()) {
            System.out.println(RelationMatrix.generate(options.result()));
        }
    }
}
