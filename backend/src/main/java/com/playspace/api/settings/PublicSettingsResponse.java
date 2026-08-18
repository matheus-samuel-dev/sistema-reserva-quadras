package com.playspace.api.settings;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.Map;
import java.util.Set;

/** Configuração operacional necessária ao cliente, sem dados empresariais ou segredos. */
public record PublicSettingsResponse(
        String company,
        String timezone,
        LocalTime openingTime,
        LocalTime closingTime,
        String hours,
        Set<String> operatingDays,
        int cancelationRuleHours,
        int minimumReservationMinutes,
        int maximumAdvanceDays,
        int slotMinutes,
        Set<String> modalities,
        Map<String, BigDecimal> defaultPrices,
        boolean acceptPix,
        boolean acceptCard,
        String primaryColor,
        String logoUrl,
        String defaultTheme
) {
}
