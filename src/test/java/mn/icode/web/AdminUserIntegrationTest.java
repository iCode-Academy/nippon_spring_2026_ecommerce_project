package mn.icode.web;

import mn.icode.entity.User;
import mn.icode.model.Role;
import mn.icode.repository.UserRepository;
import mn.icode.service.AdminUserService;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:adminusers;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class AdminUserIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired AdminUserService adminUserService;

    @BeforeEach
    void clear() {
        users.deleteAll();
    }

    @Test
    void searchPagesAndDetailExposeOnlyAllowedFields() throws Exception {
        User first = create("alex-one@example.com", Role.CUSTOMER);
        User second = create("alex-two@example.com", Role.CUSTOMER);
        create("admin@example.com", Role.ADMIN);
        mvc.perform(get("/api/admin/users").with(user("admin@example.com").roles("ADMIN"))
                        .param("query", " ALEX- ").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].id").value(second.getId()))
                .andExpect(jsonPath("$.content[0].password").doesNotExist());
        mvc.perform(get("/api/admin/users").with(user("admin@example.com").roles("ADMIN"))
                        .param("query", "alex-").param("size", "1").param("page", "1"))
                .andExpect(jsonPath("$.content[0].id").value(first.getId()));
        mvc.perform(get("/api/admin/users").with(user("admin@example.com").roles("ADMIN"))
                        .param("query", "%"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());
        mvc.perform(get("/api/admin/users").with(user("admin@example.com").roles("ADMIN"))
                        .param("size", "101"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/users/" + first.getId()).with(user("admin@example.com").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(first.getEmail()))
                .andExpect(jsonPath("$.password").doesNotExist());
        mvc.perform(get("/admin/users").with(user("admin@example.com").roles("ADMIN"))
                        .param("query", "none"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("No users found")));
        mvc.perform(get("/admin/users/9999").with(user("admin@example.com").roles("ADMIN"))
                        .accept("text/html"))
                .andExpect(status().isNotFound());
    }

    @Test
    void onlyAdminsWithCsrfCanChangeEnabledAndCannotChangeRole() throws Exception {
        User admin = create("admin@example.com", Role.ADMIN);
        User customer = create("alex@example.com", Role.CUSTOMER);
        String path = "/api/admin/users/" + customer.getId() + "/enabled";
        mvc.perform(patch(path).with(user("alex@example.com").roles("CUSTOMER")).with(csrf())
                        .contentType("application/json").content("{\"enabled\":false}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch(path).with(user(admin.getEmail()).roles("ADMIN"))
                        .contentType("application/json").content("{\"enabled\":false}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch(path).with(user(admin.getEmail()).roles("ADMIN")).with(csrf())
                        .contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch(path).with(user(admin.getEmail()).roles("ADMIN")).with(csrf())
                        .contentType("application/json").content("{\"enabled\":false,\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));
        assertEquals(Role.CUSTOMER, users.findById(customer.getId()).orElseThrow().getRole());
        mvc.perform(patch(path).with(user(admin.getEmail()).roles("ADMIN")).with(csrf())
                        .contentType("application/json").content("{\"enabled\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(true));
        mvc.perform(get("/api/admin/users").with(user(customer.getEmail()).roles("CUSTOMER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/admin/users")).andExpect(status().is3xxRedirection());
    }

    @Test
    void listLinksToDetailsOnlyAndDetailShowsStatusAction() throws Exception {
        User admin = create("admin@example.com", Role.ADMIN);
        User enabled = create("enabled@example.com", Role.CUSTOMER);
        User disabled = create("disabled@example.com", Role.CUSTOMER);
        disabled.setEnabled(false);
        users.saveAndFlush(disabled);

        mvc.perform(get("/admin/users").with(user(admin.getEmail()).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Actions")))
                .andExpect(content().string(containsString("<td>Alex Test</td>")))
                .andExpect(content().string(containsString("href=\"/admin/users/" + enabled.getId() + "\"")))
                .andExpect(content().string(containsString("href=\"/admin/users/" + disabled.getId() + "\"")))
                .andExpect(content().string(containsString("href=\"/admin/users/" + admin.getId() + "\"")))
                .andExpect(content().string(containsString("View details")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("user-toggle"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("/js/admin-users.js"))));
        mvc.perform(get("/admin/users/" + enabled.getId()).with(user(admin.getEmail()).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Disable user")));
        mvc.perform(get("/admin/users/" + disabled.getId()).with(user(admin.getEmail()).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Enable user")));
    }

    @Test
    void currentAndLastAdminAreProtected() throws Exception {
        User admin = create("admin@example.com", Role.ADMIN);
        String path = "/api/admin/users/" + admin.getId() + "/enabled";
        mvc.perform(patch(path).with(user(admin.getEmail()).roles("ADMIN")).with(csrf())
                        .contentType("application/json").content("{\"enabled\":false}"))
                .andExpect(status().isConflict());
        assertThrows(mn.icode.exception.ConflictException.class,
                () -> adminUserService.setEnabled(admin.getId(), false, "another@example.com"));
        create("another@example.com", Role.ADMIN);
        mvc.perform(patch(path).with(user("another@example.com").roles("ADMIN")).with(csrf())
                        .contentType("application/json").content("{\"enabled\":false}"))
                .andExpect(status().isOk());
        assertFalse(users.findById(admin.getId()).orElseThrow().isEnabled());
    }

    @Test
    void disabledUserCannotLoginAndExistingSessionLosesAccess() throws Exception {
        User customer = create("alex@example.com", Role.CUSTOMER);
        MockHttpSession session = (MockHttpSession) mvc.perform(post("/login").with(csrf())
                        .param("username", customer.getEmail()).param("password", "password"))
                .andExpect(status().is3xxRedirection()).andReturn().getRequest().getSession(false);
        assertNotNull(session);
        mvc.perform(get("/profile").session(session)).andExpect(status().isOk());
        customer.setEnabled(false);
        users.saveAndFlush(customer);
        mvc.perform(get("/profile").session(session)).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        assertThrows(IllegalStateException.class, () -> session.getAttribute("SPRING_SECURITY_CONTEXT"));
        mvc.perform(post("/login").with(csrf()).param("username", customer.getEmail())
                        .param("password", "password"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void concurrentAdminDisablesLeaveOneEnabled() throws Exception {
        User first = create("first-admin@example.com", Role.ADMIN);
        User second = create("second-admin@example.com", Role.ADMIN);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var disableFirst = executor.submit(() -> {
                start.await();
                try {
                    adminUserService.setEnabled(first.getId(), false, second.getEmail());
                    return true;
                } catch (mn.icode.exception.ConflictException exception) {
                    return false;
                }
            });
            var disableSecond = executor.submit(() -> {
                start.await();
                try {
                    adminUserService.setEnabled(second.getId(), false, first.getEmail());
                    return true;
                } catch (mn.icode.exception.ConflictException exception) {
                    return false;
                }
            });
            start.countDown();
            assertNotEquals(disableFirst.get(10, TimeUnit.SECONDS), disableSecond.get(10, TimeUnit.SECONDS));
            assertEquals(1, users.findByRole(Role.ADMIN).stream().filter(User::isEnabled).count());
        }
    }

    @Test
    void disabledAdminSessionCannotAccessManagementApi() throws Exception {
        User admin = create("admin@example.com", Role.ADMIN);
        create("second-admin@example.com", Role.ADMIN);
        MockHttpSession session = (MockHttpSession) mvc.perform(post("/login").with(csrf())
                        .param("username", admin.getEmail()).param("password", "password"))
                .andExpect(redirectedUrl("/home")).andReturn().getRequest().getSession(false);
        mvc.perform(get("/api/admin/users").session(session)).andExpect(status().isOk());
        adminUserService.setEnabled(admin.getId(), false, "second-admin@example.com");
        mvc.perform(get("/api/admin/users").session(session)).andExpect(redirectedUrl("/login"));
    }

    private User create(String email, Role role) {
        User user = new User();
        user.setEmail(email);
        user.setFirstName("Alex");
        user.setLastName("Test");
        user.setPassword(encoder.encode("password"));
        user.setRole(role);
        return users.saveAndFlush(user);
    }
}
