package com.playspace.api.report;

import com.playspace.api.security.CurrentUserService;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {
    private final AnalyticsService analytics;
    private final CurrentUserService currentUser;

    public DashboardController(AnalyticsService analytics, CurrentUserService currentUser) {
        this.analytics = analytics;
        this.currentUser = currentUser;
    }

    @GetMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    Map<String, Object> admin() {
        return analytics.adminDashboard();
    }

    @GetMapping("/client")
    Map<String, Object> client() {
        return analytics.clientDashboard(currentUser.user());
    }
}
