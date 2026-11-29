package mn.icode.service;

import java.util.Locale;
import mn.icode.dto.AdminUserResponse;
import mn.icode.entity.User;
import mn.icode.exception.ConflictException;
import mn.icode.exception.ResourceNotFoundException;
import mn.icode.model.Role;
import mn.icode.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminUserService {
    private final UserRepository users;

    public AdminUserService(UserRepository users) {
        this.users = users;
    }

    @Transactional(readOnly = true)
    public Page<AdminUserResponse> list(String query, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("page must be non-negative and size must be between 1 and 100");
        }
        String search = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (search.length() > 150) {
            throw new IllegalArgumentException("query must be at most 150 characters");
        }
        String pattern = "%" + search.replace("\\", "\\\\").replace("%", "\\%")
                .replace("_", "\\_") + "%";
        Specification<User> filter = (root, unused, cb) -> search.isEmpty() ? cb.conjunction() : cb.or(
                cb.like(cb.lower(root.get("email")), pattern, '\\'),
                cb.like(cb.lower(root.get("firstName")), pattern, '\\'),
                cb.like(cb.lower(root.get("lastName")), pattern, '\\'));
        return users.findAll(filter, PageRequest.of(page, size,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))))
                .map(AdminUserResponse::from);
    }

    @Transactional(readOnly = true)
    public AdminUserResponse detail(Long id) {
        return AdminUserResponse.from(users.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found")));
    }

    @Transactional
    public AdminUserResponse setEnabled(Long id, boolean enabled, String actorEmail) {
        User existing = users.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        User target;
        if (existing.getRole() == Role.ADMIN) {
            // Always lock admins in the same order, including disabled admins. A concurrent
            // disable must finish before we count the admins still able to sign in.
            var admins = users.lockAllAdmins();
            target = admins.stream().filter(admin -> admin.getId().equals(id)).findFirst()
                    .orElseThrow(() -> new ResourceNotFoundException("User not found"));
            if (!enabled && target.isEnabled() && admins.stream().filter(User::isEnabled).count() <= 1) {
                throw new ConflictException("The last enabled admin cannot be disabled");
            }
        } else {
            target = users.findByIdForUpdate(id)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        }
        if (!enabled && target.getEmail().equalsIgnoreCase(actorEmail)) {
            throw new ConflictException("You cannot disable your own account");
        }
        target.setEnabled(enabled);
        return AdminUserResponse.from(users.saveAndFlush(target));
    }
}
