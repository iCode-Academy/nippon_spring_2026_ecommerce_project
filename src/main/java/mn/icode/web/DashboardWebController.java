package mn.icode.web;

import java.security.Principal;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import mn.icode.dto.DashboardSummary;
import mn.icode.service.DashboardService;

/**
 * Renders the authenticated customer's marketplace activity dashboard.
 */
@Controller
@RequestMapping("/dashboard")
public class DashboardWebController {

    private final DashboardService dashboardService;

    public DashboardWebController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping
    public String dashboard(Model model, Principal principal) {
        if (principal == null) {
            return "redirect:/login";
        }

        DashboardSummary summary = dashboardService.getSummary(principal.getName());
        model.addAttribute("summary", summary);
        return "dashboard";
    }
}
