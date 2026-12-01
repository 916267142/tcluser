package ants;

import java.io.IOException;

public class Main {
    public static void main(String[] args) throws IOException {
        CmdParser.Options options = CmdParser.parse(args, System.out);
        if (options == null) {
            return;
        }

        IpTopology topology = IpTopology.read(options.connections());
        ClusterOutput output = new ClusterOutput();
        for (var entry : topology.edgesByTag().entrySet()) {
            output.add(entry.getKey(), IpAggregator.aggregate(entry.getValue(),
                    options.algorithm(), options.ruleCost(), options.exceptionCost()));
        }
        output.write(options.result());
        System.out.println(options.result());
        if (topology.skippedConnections() > 0) {
            System.err.printf("Skipped %,d connection records with a blank IP.%n",
                    topology.skippedConnections());
        }
    }
}
