package ants;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Creates a standalone HTML matrix from the Cluster / Relation text output. */
public final class RelationMatrix {
    private static final String TEMPLATE = "/ants/relation-matrix.html";
    private static final String DATA_MARKER = "/* MATRIX_DATA */";
    private static final Pattern CLUSTER = Pattern.compile("(C[0-9]+)\\s*:\\s*\\{(.*)}");
    private static final Pattern RELATION = Pattern.compile("(C[0-9]+)\\s*->\\s*(C[0-9]+)");
    private static final CSVFormat CSV = CSVFormat.RFC4180.builder()
            .setIgnoreSurroundingSpaces(true)
            .setIgnoreEmptyLines(true)
            .get();

    private record Tag(String app, String sourceZone, String destinationZone) {
    }

    private record Relation(int source, int destination, boolean include, long priority) {
    }

    private RelationMatrix() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 1) {
            throw new IllegalArgumentException("Usage: RelationMatrix <results/input_method_results.txt>");
        }
        System.out.println(generate(Path.of(args[0])));
    }

    static Path generate(Path input) throws IOException {
        String name = input.getFileName().toString();
        if (!name.endsWith(".txt")) {
            throw new IllegalArgumentException("Expected a Cluster / Relation .txt result file: " + input);
        }
        Path output = input.resolveSibling(name.substring(0, name.length() - 4) + ".html");
        String data = readData(input);
        try (InputStream template = RelationMatrix.class.getResourceAsStream(TEMPLATE)) {
            if (template == null) {
                throw new IOException("Matrix template is missing: " + TEMPLATE);
            }
            String html = new String(template.readAllBytes(), StandardCharsets.UTF_8);
            Files.writeString(output, html.replace(DATA_MARKER, data));
        }
        return output.toAbsolutePath();
    }

    private static String readData(Path input) throws IOException {
        Map<String, Integer> clusterIds = new LinkedHashMap<>();
        List<List<String>> clusters = new ArrayList<>();
        Map<Tag, List<Relation>> tags = new LinkedHashMap<>();
        try (BufferedReader reader = Files.newBufferedReader(input)) {
            if (!"Cluster:".equals(reader.readLine())) {
                throw new IOException(input + ": expected Cluster: on the first line");
            }
            String line;
            while ((line = reader.readLine()) != null && !line.strip().equals("Relation:")) {
                if (line.isBlank()) {
                    continue;
                }
                var cluster = CLUSTER.matcher(line.strip());
                if (!cluster.matches() || cluster.group(2).isBlank()
                        || clusterIds.putIfAbsent(cluster.group(1), clusters.size()) != null) {
                    throw new IOException(input + ": invalid or duplicate cluster: " + line);
                }
                clusters.add(List.of(cluster.group(2).strip().split("\\s*,\\s*")));
            }
            if (line == null) {
                throw new IOException(input + ": missing Relation: section");
            }
            try (CSVParser parser = CSV.parse(reader)) {
                for (CSVRecord record : parser) {
                    if (record.size() == 1 && record.get(0).equals(RunStatistics.HEADER)) {
                        break;
                    }
                    readRelation(input, record, clusterIds, tags);
                }
            }
        }
        String members = clusters.stream().map(RelationMatrix::jsonArray).collect(Collectors.joining(","));
        String series = tags.entrySet().stream().map(entry -> {
            Tag tag = entry.getKey();
            var rules = entry.getValue();
            rules.sort(Comparator.comparingLong(Relation::priority));
            String relations = rules.stream().map(rule -> "[" + rule.source() + "," + rule.destination()
                    + "," + rule.include() + "," + jsonString(Long.toString(rule.priority())) + "]")
                    .collect(Collectors.joining(","));
            return "{\"tag\":" + jsonArray(List.of(tag.app(), tag.sourceZone(), tag.destinationZone()))
                    + ",\"rules\":[" + relations + "]}";
        }).collect(Collectors.joining(","));
        return "{\"clusters\":[" + members + "],\"series\":[" + series + "]}";
    }

    private static void readRelation(Path input, CSVRecord record, Map<String, Integer> clusterIds,
                                     Map<Tag, List<Relation>> tags) throws IOException {
        if (record.size() != 6) {
            throw invalidRelation(input, record);
        }
        var endpoints = RELATION.matcher(record.get(0));
        if (!endpoints.matches()) {
            throw invalidRelation(input, record);
        }
        Integer source = clusterIds.get(endpoints.group(1));
        Integer destination = clusterIds.get(endpoints.group(2));
        String sign = record.get(1);
        if (source == null || destination == null || (!sign.equals("+") && !sign.equals("-"))) {
            throw invalidRelation(input, record);
        }
        long priority;
        try {
            priority = Long.parseLong(record.get(2));
        } catch (NumberFormatException e) {
            throw invalidRelation(input, record);
        }
        Tag tag = new Tag(record.get(3), record.get(4), record.get(5));
        tags.computeIfAbsent(tag, ignored -> new ArrayList<>())
                .add(new Relation(source, destination, sign.equals("+"), priority));
    }

    private static IOException invalidRelation(Path input, CSVRecord record) {
        return new IOException(input + ": invalid relation record " + record.getRecordNumber());
    }

    private static String jsonArray(List<String> values) {
        return values.stream().map(RelationMatrix::jsonString).collect(Collectors.joining(",", "[", "]"));
    }

    private static String jsonString(String value) {
        StringBuilder result = new StringBuilder("\"");
        for (char character : value.toCharArray()) {
            switch (character) {
                case '"' -> result.append("\\\"");
                case '\\' -> result.append("\\\\");
                default -> {
                    if (character < ' ' || character == '<') {
                        result.append("\\u%04x".formatted((int) character));
                    } else {
                        result.append(character);
                    }
                }
            }
        }
        return result.append('"').toString();
    }
}
