package ants;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.commons.csv.DuplicateHeaderMode;

public final class ConnectionParser {
    private static final CSVFormat FORMAT = CSVFormat.RFC4180.builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setIgnoreEmptyLines(true)
            .setDuplicateHeaderMode(DuplicateHeaderMode.DISALLOW)
            .get();

    private static final List<String> RULE_COLUMNS = List.of(
            "source_ip", "destination_ip", "destination_app_or_url",
            "source_zone_id", "destination_zone_id"
    );

    private ConnectionParser() {
    }

    /** Reads one rule at a time. Empty or whitespace-only IP fields become null. */
    public static void forEachRule(Path path, Consumer<? super Rule> consumer) throws IOException {
        forEachRecord(path, RULE_COLUMNS, record -> consumer.accept(new Rule(
                parseIp(record.get("source_ip")),
                parseIp(record.get("destination_ip")),
                record.get("destination_app_or_url"),
                record.get("source_zone_id"),
                record.get("destination_zone_id")
        )));
    }

    static void forEachRecord(Path path, List<String> requiredColumns,
                              Consumer<? super CSVRecord> consumer) throws IOException {
        try (BufferedReader reader = Files.newBufferedReader(path)) {
            reader.mark(1);
            if (reader.read() != '\uFEFF') {
                reader.reset();
            }

            try (CSVParser parser = FORMAT.parse(reader)) {
                List<String> missing = requiredColumns.stream()
                        .filter(column -> !parser.getHeaderNames().contains(column))
                        .toList();
                if (!missing.isEmpty()) {
                    throw new IOException(path + ": missing columns: " + String.join(", ", missing));
                }

                for (CSVRecord record : parser) {
                    if (!record.isConsistent()) {
                        throw new IOException(path + ": CSV record " + record.getRecordNumber()
                                + " has an incorrect number of fields");
                    }
                    consumer.accept(record);
                }
            }
        }
    }

    private static String parseIp(String value) {
        String ip = value.strip();
        return ip.isEmpty() ? null : ip;
    }
}
