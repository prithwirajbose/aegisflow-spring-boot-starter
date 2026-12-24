package io.github.aegisflow.masking;

import io.github.aegisflow.annotation.privacy.Mask;

/**
 * Resolved masking settings used by {@link AegisMasker}.
 *
 * @param strategy masking algorithm to apply
 * @param visibleFirst number of leading characters to retain for partial masking
 * @param visibleLast number of trailing characters to retain for partial masking
 * @param keepLast number of trailing characters to retain for suffix-based masking, or trailing
 *                 alphanumeric characters for country identifiers
 * @param maskChar replacement character
 * @param regex regular expression used by custom-regex masking
 * @param replacement replacement text used by custom-regex masking
 */
public record MaskConfig(
        Mask.Strategy strategy,
        int visibleFirst,
        int visibleLast,
        int keepLast,
        char maskChar,
        String regex,
        String replacement) {
    /**
     * Creates runtime configuration from an annotation and its default character.
     *
     * @param mask annotation containing strategy-specific settings
     * @param defaultChar configured default mask character
     * @return resolved immutable masking configuration
     */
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
