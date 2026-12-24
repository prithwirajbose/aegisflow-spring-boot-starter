package io.github.aegisflow.masking;

import io.github.aegisflow.annotation.privacy.Mask;

public record MaskConfig(
        Mask.Strategy strategy,
        int visibleFirst,
        int visibleLast,
        int keepLast,
        char maskChar,
        String regex,
        String replacement) {
    public static MaskConfig from(Mask mask, char defaultChar) {
        return new MaskConfig(
                mask.strategy(),
                mask.visibleFirst(),
                mask.visibleLast(),
                mask.keepLast(),
                mask.maskChar() == '*' ? defaultChar : mask.maskChar(),
                mask.regex(),
                mask.replacement());
    }
}
