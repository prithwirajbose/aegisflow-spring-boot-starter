package io.github.aegisflow.masking;

import com.fasterxml.jackson.databind.module.SimpleModule;
import io.github.aegisflow.autoconfigure.AegisFlowProperties;

/** Jackson module that masks annotated properties and sanitizes configured string input. */
public final class AegisMaskingJacksonModule extends SimpleModule {
    /**
     * Creates the module with the configured masking character and serializer modifier.
     *
     * @param masker value masker used for annotated properties
     * @param properties masking settings
     */
    public AegisMaskingJacksonModule(AegisMasker masker, AegisFlowProperties properties) {
        super("aegisflow-masking-and-sanitizing");
        addDeserializer(String.class, new SanitizingStringDeserializer());
        setSerializerModifier(new MaskingBeanSerializerModifier(masker, properties.getMasking().getDefaultChar()));
    }
}
