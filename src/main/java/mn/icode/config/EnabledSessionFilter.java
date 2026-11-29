package mn.icode.config;

import java.io.IOException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import mn.icode.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

public class EnabledSessionFilter extends OncePerRequestFilter {
    private final UserRepository users;

    public EnabledSessionFilter(UserRepository users) {
        this.users = users;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        HttpSession session = request.getSession(false);
        // Only persisted logins are trusted across requests. No extra lookup is needed
        // for anonymous requests or for the login currently being authenticated.
        if (session != null && session.getAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY) != null) {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            // Form-login sessions carry the password authentication factor. Test-injected
            // request principals do not represent a login session.
            if (authentication != null && authentication.isAuthenticated()
                    && authentication.getAuthorities().stream()
                            .anyMatch(authority -> authority.getAuthority().equals("FACTOR_PASSWORD"))) {
                boolean valid = users.findByEmail(authentication.getName())
                        .filter(user -> user.isEnabled() && authentication.getAuthorities().stream()
                                .anyMatch(authority -> authority.getAuthority().equals("ROLE_" + user.getRole())))
                        .isPresent();
                if (!valid) {
                    SecurityContextHolder.clearContext();
                    session.invalidate();
                }
            }
        }
        chain.doFilter(request, response);
    }
}
