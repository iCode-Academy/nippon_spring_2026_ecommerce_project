package mn.icode.dto;

import java.time.LocalDateTime;
import mn.icode.entity.User;
import mn.icode.model.Role;

public record AdminUserResponse(Long id, String firstName, String lastName, String email,
                                Role role, boolean enabled, LocalDateTime createdAt) {
    public static AdminUserResponse from(User user) {
        return new AdminUserResponse(user.getId(), user.getFirstName(), user.getLastName(),
                user.getEmail(), user.getRole(), user.isEnabled(), user.getCreatedAt());
    }
}
