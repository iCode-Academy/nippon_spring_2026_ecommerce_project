package mn.icode.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.userdetails.User;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import mn.icode.config.SecurityConfig;
import mn.icode.controller.LoginController;
import mn.icode.controller.RegistrationController;
import mn.icode.model.Role;
import mn.icode.service.UserDetailsServiceImpl;
import mn.icode.service.UserService;

@WebMvcTest(controllers = {LoginController.class, RegistrationController.class})
@Import({SecurityConfig.class, ServletWebSecurityAutoConfiguration.class})
class AuthApiContractTest {
    @Autowired MockMvc mvc;
    @MockitoBean AuthenticationManager authenticationManager;
    @MockitoBean UserDetailsServiceImpl userDetailsService;
    @MockitoBean UserService users;

    @Test
    void authStatusAndLogoutArePlainTextAndCsrfExempt() throws Exception {
        mvc.perform(get("/api/auth/status"))
                .andExpect(status().isOk())
                .andExpect(content().string("Authentication endpoint is operational"));
        mvc.perform(post("/api/auth/logout"))
                .andExpect(status().isOk())
                .andExpect(content().string("Logged out successfully"));
    }

    @Test
    void apiLoginRespondsWithTextButDoesNotCreateBrowserAuthentication() throws Exception {
        when(userDetailsService.loadUserByUsername("nora@example.com"))
                .thenReturn(User.withUsername("nora@example.com").password("encoded").roles("CUSTOMER").build());

        var login = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"nora@example.com","password":"secret"}
                                """))
                .andExpect(status().isOk())
                .andExpect(content().string("Authentication successful for: nora@example.com"))
                .andReturn();

        // The API action never saves an authenticated SecurityContext in the HTTP session.
        var session = login.getRequest().getSession(false);
        var subsequent = get("/api/cart");
        if (session != null) subsequent.session((MockHttpSession) session);
        mvc.perform(subsequent).andExpect(status().is3xxRedirection());
    }

    @Test
    void registrationReturnsUserWithoutPassword() throws Exception {
        mn.icode.entity.User registered = new mn.icode.entity.User();
        registered.setId(1L);
        registered.setFirstName("Nora");
        registered.setLastName("Test");
        registered.setEmail("nora@example.com");
        registered.setPhone("99112233");
        registered.setRole(Role.CUSTOMER);
        registered.setPassword("encoded-password");
        when(users.registerUser(any(mn.icode.entity.User.class))).thenReturn(registered);

        mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Nora","lastName":"Test","email":"nora@example.com","password":"secret","phone":"99112233"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.email").value("nora@example.com"))
                .andExpect(jsonPath("$.addresses").isEmpty())
                .andExpect(jsonPath("$.password").doesNotExist());
    }
}
