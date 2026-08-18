package com.playspace.api.settings;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import org.springframework.stereotype.Service;

@Service
public class BusinessTimeService {
    private final PlatformSettingsRepository settings;

    public BusinessTimeService(PlatformSettingsRepository settings) {
        this.settings = settings;
    }

    public ZoneId zoneId() {
        return settings.findFirstByOrderByIdAsc()
                .map(PlatformSettings::getTimezone)
                .filter(value -> value != null && !value.isBlank())
                .map(ZoneId::of)
                .orElseGet(ZoneId::systemDefault);
    }

    public LocalDate today() {
        return LocalDate.now(zoneId());
    }

    public LocalDateTime now() {
        return LocalDateTime.now(zoneId());
    }

    public OffsetDateTime nowWithOffset() {
        return OffsetDateTime.now(zoneId());
    }
}
