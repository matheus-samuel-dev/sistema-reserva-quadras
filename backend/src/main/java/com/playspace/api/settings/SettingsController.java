package com.playspace.api.settings;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settings")
public class SettingsController {
    private final SettingsService service;

    public SettingsController(SettingsService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    SettingsResponse get() { return service.get(); }

    @GetMapping("/public")
    PublicSettingsResponse getPublic() { return service.getPublic(); }

    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    SettingsResponse update(@Valid @RequestBody SettingsRequest request) { return service.update(request); }
}
