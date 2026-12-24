package io.github.aegisflow.masking;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.BeanProperty;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.deser.ContextualDeserializer;
import io.github.aegisflow.annotation.web.Sanitize;
import java.io.IOException;
import java.text.Normalizer;

/** Jackson string deserializer that applies property-level {@code @Sanitize} settings. */
public final class SanitizingStringDeserializer extends JsonDeserializer<String> implements ContextualDeserializer {
    private final boolean enabled;
    private final Sanitize configuration;

    /** Creates a deserializer with the default string cleanup policy. */
    public SanitizingStringDeserializer() {
        this(false, null);
    }

    private SanitizingStringDeserializer(boolean enabled, Sanitize configuration) {
        this.enabled = enabled;
        this.configuration = configuration;
    }

    /**
     * Deserializes and sanitizes a JSON string when its property carries {@code @Sanitize}.
     *
     * @param parser JSON parser positioned at the value
     * @param context Jackson deserialization context
     * @return sanitized string value, or {@code null} for a JSON null
     * @throws IOException if the input cannot be read or normalized
     */
    @Override
    public String deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        String value = parser.getValueAsString();
        if (value == null || !enabled) {
            return value;
        }
        if (configuration.trim()) {
            value = value.trim();
        }
        if (configuration.normalizeUnicode()) {
            value = Normalizer.normalize(value, Normalizer.Form.NFC);
        }
        if (configuration.stripHtml()) {
            value = value.replaceAll("(?is)<\\s*script\\b[^>]*>.*?<\\s*/\\s*script\\s*>", "")
                    .replaceAll("(?s)<[^>]*>", "");
        }
        return value;
    }

    /**
     * Creates a property-specific deserializer when {@code @Sanitize} is present.
     *
     * @param context Jackson deserialization context
     * @param property bean property being deserialized, or {@code null} for a root value
     * @return this deserializer or a configured copy
     * @throws JsonMappingException if Jackson cannot resolve contextual metadata
     */
    @Override
    public JsonDeserializer<?> createContextual(DeserializationContext context, BeanProperty property)
            throws JsonMappingException {
        if (property == null || property.getMember() == null) {
            return this;
        }
        Sanitize annotation = property.getMember().getAnnotation(Sanitize.class);
        return annotation == null ? this : new SanitizingStringDeserializer(true, annotation);
    }
}
