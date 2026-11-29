package mn.icode.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * CAP-37 verification: asserts the live Flyway-managed PostgreSQL schema matches the
 * documented final ERD ({@code docs/erd.md}) and the {@code V3__..V8__} migrations.
 *
 * <p>Runs under the {@code postgres-test} profile so it connects to the same
 * database that Flyway migrates on context startup (default
 * {@code jdbc:postgresql://localhost:5432/ecommerce_test}, overridable via
 * {@code DB_URL} / {@code TEST_DB_USERNAME} / {@code TEST_DB_PASSWORD}).
 * All queries are read-only (information schema and Flyway history).</p>
 */
@SpringBootTest
@ActiveProfiles("postgres-test")
class FlywayMigrationConsistencyTest {

    @Autowired
    private DataSource dataSource;

    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        jdbc = new JdbcTemplate(dataSource);
    }

    @Test
    @DisplayName("all documented tables exist")
    void allTablesExist() {
        Set<String> expected = new TreeSet<>(Set.of(
                "address", "cart", "cart_items", "category", "flyway_schema_history",
                "order_items", "orders", "product", "product_image", "reviews", "users"));

        Set<String> actual = new TreeSet<>(jdbc.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'",
                String.class));

        assertEquals(expected, actual, "Unexpected set of public tables");
    }

    @Test
    @DisplayName("Flyway history contains exactly versions 3..8")
    void flywayVersionsApplied() {
        List<String> versions = jdbc.queryForList(
                "SELECT version FROM flyway_schema_history ORDER BY installed_rank",
                String.class);

        assertEquals(List.of("3", "4", "5", "6", "7", "8"), versions,
                "Flyway should apply V3..V8 in order (no V1/V2 exist)");
    }

    @Test
    @DisplayName("every entity table has an id primary key")
    void everyTableHasPrimaryKeyOnId() {
        for (String table : List.of("users", "address", "category", "product",
                "product_image", "cart", "cart_items", "orders", "order_items",
                "reviews")) {
            assertTrue(hasSingleColumnConstraint(table, "id", "PRIMARY KEY"),
                    table + " should have a PRIMARY KEY on id");
        }
    }

    @Test
    @DisplayName("foreign keys match the documented ERD cardinalities")
    void foreignKeysMatchErd() {
        assertFk("address", "user_id", "users", "id");
        assertFk("cart", "user_id", "users", "id");
        assertFk("cart_items", "cart_id", "cart", "id");
        assertFk("cart_items", "product_id", "product", "id");
        assertFk("product", "category_id", "category", "id");
        assertFk("product_image", "product_id", "product", "id");
        assertFk("orders", "user_id", "users", "id");
        assertFk("order_items", "order_id", "orders", "id");
        assertFk("reviews", "customer_id", "users", "id");
        assertFk("reviews", "product_id", "product", "id");
    }

    @Test
    @DisplayName("order_items.product_id is a snapshot column, not a foreign key")
    void orderItemsProductIdIsNotAForeignKey() {
        assertFalse(hasForeignKey("order_items", "product_id"),
                "order_items.product_id must be a denormalised snapshot (no FK to product)");
    }

    @Test
    @DisplayName("unique constraints match the documented ERD")
    void uniqueConstraintsMatchErd() {
        assertTrue(hasSingleColumnConstraint("users", "email", "UNIQUE"),
                "users.email must be unique");
        assertTrue(hasSingleColumnConstraint("category", "name", "UNIQUE"),
                "category.name must be unique");
        assertTrue(hasSingleColumnConstraint("cart", "user_id", "UNIQUE"),
                "cart.user_id must be unique (one cart per user)");
        assertTrue(hasUniqueConstraint("cart_items", "cart_id", "product_id"),
                "cart_items (cart_id, product_id) must be unique");
        assertTrue(hasUniqueConstraint("product_image", "product_id", "position"),
                "product_image (product_id, position) must be unique");
        assertTrue(hasUniqueConstraint("reviews", "customer_id", "product_id"),
                "reviews (customer_id, product_id) must be unique (one review per customer/product)");
    }

    private void assertFk(String table, String column, String refTable, String refColumn) {
        List<String> refs = jdbc.query(
                "SELECT ccu.table_name || '.' || ccu.column_name "
                        + "FROM information_schema.table_constraints tc "
                        + "JOIN information_schema.key_column_usage kcu "
                        + "  ON tc.constraint_name = kcu.constraint_name "
                        + " AND tc.constraint_schema = kcu.constraint_schema "
                        + "JOIN information_schema.referential_constraints rc "
                        + "  ON tc.constraint_name = rc.constraint_name "
                        + " AND tc.constraint_schema = rc.constraint_schema "
                        + "JOIN information_schema.constraint_column_usage ccu "
                        + "  ON rc.unique_constraint_name = ccu.constraint_name "
                        + " AND rc.constraint_schema = ccu.constraint_schema "
                        + "WHERE tc.constraint_type = 'FOREIGN KEY' "
                        + "  AND tc.table_schema = 'public' "
                        + "  AND tc.table_name = ? "
                        + "  AND kcu.column_name = ?",
                (rs, rowNum) -> rs.getString(1),
                table, column);

        assertFalse(refs.isEmpty(),
                table + "." + column + " should be a foreign key");
        assertTrue(refs.contains(refTable + "." + refColumn),
                table + "." + column + " should reference " + refTable + "." + refColumn
                        + " but references " + refs);
    }

    private boolean hasForeignKey(String table, String column) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) "
                        + "FROM information_schema.table_constraints tc "
                        + "JOIN information_schema.key_column_usage kcu "
                        + "  ON tc.constraint_name = kcu.constraint_name "
                        + " AND tc.constraint_schema = kcu.constraint_schema "
                        + "WHERE tc.constraint_type = 'FOREIGN KEY' "
                        + "  AND tc.table_schema = 'public' "
                        + "  AND tc.table_name = ? "
                        + "  AND kcu.column_name = ?",
                Integer.class, table, column);
        return count != null && count > 0;
    }

    /** Checks for a UNIQUE (or PRIMARY KEY) constraint covering exactly the given columns. */
    private boolean hasUniqueConstraint(String table, String... columns) {
        String wanted = String.join(",", columns);
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ("
                        + "  SELECT tc.constraint_name "
                        + "  FROM information_schema.table_constraints tc "
                        + "  JOIN information_schema.key_column_usage kcu "
                        + "    ON tc.constraint_name = kcu.constraint_name "
                        + "   AND tc.constraint_schema = kcu.constraint_schema "
                        + "  WHERE tc.constraint_type IN ('UNIQUE','PRIMARY KEY') "
                        + "    AND tc.table_schema = 'public' "
                        + "    AND tc.table_name = ? "
                        + "  GROUP BY tc.constraint_name "
                        + "  HAVING string_agg(kcu.column_name, ',' ORDER BY kcu.ordinal_position) = ?"
                        + ") matches",
                Integer.class, table, wanted);
        return count != null && count > 0;
    }

    /** Checks for a constraint of the given type covering the given single column. */
    private boolean hasSingleColumnConstraint(String table, String column, String constraintType) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) "
                        + "FROM information_schema.table_constraints tc "
                        + "JOIN information_schema.key_column_usage kcu "
                        + "  ON tc.constraint_name = kcu.constraint_name "
                        + " AND tc.constraint_schema = kcu.constraint_schema "
                        + "WHERE tc.constraint_type = ? "
                        + "  AND tc.table_schema = 'public' "
                        + "  AND tc.table_name = ? "
                        + "  AND kcu.column_name = ?",
                Integer.class, constraintType, table, column);
        return count != null && count > 0;
    }
}
