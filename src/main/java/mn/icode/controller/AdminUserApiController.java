package mn.icode.controller;

import java.security.Principal;
import jakarta.validation.Valid;
import mn.icode.dto.AdminUserEnabledRequest;
import mn.icode.dto.AdminUserResponse;
import mn.icode.service.AdminUserService;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserApiController {
    private final AdminUserService users;

    public AdminUserApiController(AdminUserService users) {
        this.users = users;
    }

    @GetMapping
    public Page<AdminUserResponse> list(@RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return users.list(query, page, size);
    }

    @GetMapping("/{id}")
    public AdminUserResponse detail(@PathVariable Long id) {
        return users.detail(id);
    }

    @PatchMapping("/{id}/enabled")
    public AdminUserResponse setEnabled(@PathVariable Long id,
            @Valid @RequestBody AdminUserEnabledRequest request, Principal principal) {
        return users.setEnabled(id, request.enabled(), principal.getName());
    }
}
