package mn.icode.service;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;

@Service
public class ProfileAuthenticationService {

    private final UserDetailsService userDetailsService;
    private final SecurityContextRepository securityContextRepository;

    public ProfileAuthenticationService(UserDetailsService userDetailsService,
                                        SecurityContextRepository securityContextRepository) {
        this.userDetailsService = userDetailsService;
        this.securityContextRepository = securityContextRepository;
    }

    /** Keep the current session logged in when the login email changes. */
    public void refreshAfterEmailChange(String previousEmail, String updatedEmail,
                                        HttpServletRequest request, HttpServletResponse response) {
        if (previousEmail.equals(updatedEmail)) {
            return;
        }

        UserDetails details = userDetailsService.loadUserByUsername(updatedEmail);
        java.util.List<GrantedAuthority> authorities = new java.util.ArrayList<>(details.getAuthorities());
        Authentication previous = SecurityContextHolder.getContext().getAuthentication();
        if (previous != null && previous.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("FACTOR_PASSWORD"))) {
            authorities.add(new SimpleGrantedAuthority("FACTOR_PASSWORD"));
        }
        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(
                details, details.getPassword(), authorities);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }
}
