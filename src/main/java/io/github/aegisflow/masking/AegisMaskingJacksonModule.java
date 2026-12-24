package io.github.aegisflow.masking;

import com.fasterxml.jackson.databind.module.SimpleModule;
import io.github.aegisflow.autoconfigure.AegisFlowProperties;

public final class AegisMaskingJacksonModule extends SimpleModule {
    public AegisMaskingJacksonModule(AegisMasker masker, AegisFlowProperties properties) {
        super("aegisflow-masking-and-sanitizing");
        addDeserializer(String.class, new SanitizingStringDeserializer());
        setSerializerModifier(new MaskingBeanSerializerModifier(masker, properties.getMasking().getDefaultChar()));
    }
}
