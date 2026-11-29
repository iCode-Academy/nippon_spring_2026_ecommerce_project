package mn.icode.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import mn.icode.service.AdminAnalyticsService;

@Controller
public class AdminPageController {

    private final AdminAnalyticsService analyticsService;

    public AdminPageController(AdminAnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/admin")
    public String dashboard(Model model) {

        model.addAllAttributes(
                analyticsService.getDashboardAnalytics());

        return "admin/dashboard";
    }
}