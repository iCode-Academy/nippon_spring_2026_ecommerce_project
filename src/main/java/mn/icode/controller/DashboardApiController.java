package mn.icode.controller;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import mn.icode.dto.DashboardSummary;
import mn.icode.service.DashboardService;

/**
 * JSON endpoint returning the authenticated customer's marketplace activity
 * summary. Ownership is always derived from the authenticated principal; the
 * caller cannot request another customer's data.
 */
@RestController
@RequestMapping("/api/dashboard")
public class DashboardApiController {

    private final DashboardService dashboardService;

    public DashboardApiController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping
    public DashboardSummary getSummary(Authentication authentication) {
        return dashboardService.getSummary(authentication.getName());
    }
}
