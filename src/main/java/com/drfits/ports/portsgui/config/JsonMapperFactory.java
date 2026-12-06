package com.drfits.ports.portsgui.config;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;

/**
 * One shared, bounded Jackson tree mapper. No reflection binding: callers build
 * and read {@link JsonNode}s, so no module {@code opens} are required.
 */
public final class JsonMapperFactory {

    private static final int MAX_NESTING = 32;
    private static final int MAX_STRING = 1024 * 1024;
    private static final int MAX_NUMBER_LENGTH = 100;

    private static final ObjectMapper MAPPER = createMapper();

    private JsonMapperFactory() {
    }

    public static ObjectMapper mapper() {
        return MAPPER;
    }

    /**
     * Reads one JSON document and rejects trailing content.
     */
    public static JsonNode readTree(String text) throws IOException {
        try (JsonParser parser = MAPPER.createParser(text)) {
            JsonNode node = MAPPER.readTree(parser);
            if (parser.nextToken() != null) {
                throw new IOException("Trailing content after the JSON document.");
            }
            return node;
        }
    }

    public static String write(JsonNode node) throws IOException {
        return MAPPER.writeValueAsString(node);
    }

    public static ObjectNode objectNode() {
        return MAPPER.createObjectNode();
    }

    public static ArrayNode arrayNode() {
        return MAPPER.createArrayNode();
    }

    private static ObjectMapper createMapper() {
        JsonFactory factory = JsonFactory.builder()
                .streamReadConstraints(StreamReadConstraints.builder()
                        .maxNestingDepth(MAX_NESTING)
                        .maxStringLength(MAX_STRING)
                        .maxNumberLength(MAX_NUMBER_LENGTH)
                        .build())
                .build();
        ObjectMapper mapper = new ObjectMapper(factory);
        mapper.enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
        mapper.disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT);
        return mapper;
    }
}
