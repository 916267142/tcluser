package ants;

import java.io.IOException;

public class Main {
    public static void main(String[] args) throws IOException {
        CmdParser.Options options = CmdParser.parse(args, System.out);
        if (options == null) {
            return;
        }

        try (RunStatistics statistics = new RunStatistics()) {
            ClusterOutput output = new ClusterOutput();
            long skipped = options.algorithm().run(options.connections(), options.ruleCost(),
                    options.exceptionCost(), options.thresholds(), output::add);
            RunStatistics.Snapshot snapshot = output.write(options.result(), statistics);
            System.out.println(options.result());
            System.out.print(snapshot.format());
            if (skipped > 0) {
                System.err.printf("Skipped %,d connection records with a blank IP.%n",
                        skipped);
            }
        }
        if (options.draw()) {
            System.out.println(RelationMatrix.generate(options.result()));
        }
    }
}
