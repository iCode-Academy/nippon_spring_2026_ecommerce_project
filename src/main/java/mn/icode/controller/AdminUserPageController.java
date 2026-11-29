package mn.icode.controller;

import java.util.List;
import mn.icode.service.AdminUserService;
import org.springframework.data.domain.PageImpl;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequestMapping("/admin/users")
public class AdminUserPageController {
    private final AdminUserService users;

    public AdminUserPageController(AdminUserService users) {
        this.users = users;
    }

    @GetMapping
    public String list(@RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            Model model) {
        try {
            model.addAttribute("page", users.list(query, page, size));
        } catch (IllegalArgumentException exception) {
            model.addAttribute("page", new PageImpl<>(List.of()));
            model.addAttribute("filterError", exception.getMessage());
        }
        model.addAttribute("query", query);
        return "admin/users";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        model.addAttribute("user", users.detail(id));
        return "admin/user-detail";
    }
}
