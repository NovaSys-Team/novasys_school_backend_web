package com.novasys.school.auth.dto;

import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/**
 * Reads a JSON text value and removes the spaces around it. Used on a field with
 * {@code @JsonDeserialize(using = StripSpacesDeserializer.class)}; it works however Jackson
 * builds the object (setter or constructor), so validation always sees the stripped value.
 */
public class StripSpacesDeserializer extends ValueDeserializer<String> {

    @Override
    public String deserialize(JsonParser parser, DeserializationContext context) {
        String value = parser.getValueAsString();
        return value == null ? null : value.strip();
    }
}
