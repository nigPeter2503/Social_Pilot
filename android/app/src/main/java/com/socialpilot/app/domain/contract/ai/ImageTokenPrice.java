package com.socialpilot.app.domain.contract.ai;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * The part of a {@link PriceSheet} for image models billed by token. The output cap is sourced per
 * size at one fixed quality. "auto" lets the provider pick the output size, so it cannot be reserved.
 */
public final class ImageTokenPrice {
    public final BigDecimal imageInputPerMillion;
    /** Sent with every request; the caps below hold only for this quality. */
    public final String quality;
    private final Map<String, Integer> maxOutputTokensBySize;

    public ImageTokenPrice(BigDecimal imageInputPerMillion, String quality, Map<String, Integer> maxOutputTokensBySize) {
        if (imageInputPerMillion == null || imageInputPerMillion.signum() < 0) {
            throw new IllegalArgumentException("Invalid rate");
        }
        if (quality == null || quality.trim().isEmpty() || "auto".equalsIgnoreCase(quality.trim())) {
            throw new IllegalArgumentException("A fixed quality is required");
        }
        if (maxOutputTokensBySize == null || maxOutputTokensBySize.isEmpty()) {
            throw new IllegalArgumentException("Output caps are required");
        }
        for (Map.Entry<String, Integer> cap : maxOutputTokensBySize.entrySet()) {
            if (cap.getKey() == null || cap.getValue() == null || cap.getValue() <= 0) {
                throw new IllegalArgumentException("Invalid output cap");
            }
        }
        this.imageInputPerMillion = imageInputPerMillion;
        this.quality = quality;
        this.maxOutputTokensBySize = Collections.unmodifiableMap(new HashMap<>(maxOutputTokensBySize));
    }

    /** Null when no cap was sourced for this size. */
    public Integer maxOutputTokens(String size) {
        return maxOutputTokensBySize.get(size);
    }
}
