package mn.icode.demo;

import java.math.BigDecimal;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import mn.icode.entity.Address;
import mn.icode.entity.Category;
import mn.icode.entity.Order;
import mn.icode.entity.OrderItem;
import mn.icode.entity.Product;
import mn.icode.entity.ProductImage;
import mn.icode.entity.Review;
import mn.icode.entity.User;
import mn.icode.model.OrderStatus;
import mn.icode.model.ReviewStatus;
import mn.icode.model.Role;
import mn.icode.repository.AddressRepository;
import mn.icode.repository.CartItemRepository;
import mn.icode.repository.CartRepository;
import mn.icode.repository.CategoryRepository;
import mn.icode.repository.OrderRepository;
import mn.icode.repository.ProductImageRepository;
import mn.icode.repository.ProductRepository;
import mn.icode.repository.ReviewRepository;
import mn.icode.repository.UserRepository;

/**
 * Deterministic, idempotent demo fixture seeder (CAP-40).
 *
 * <p>This bean is only created when the {@code demo} Spring profile is active,
 * so a normal {@code ./mvnw spring-boot:run}, {@code ./mvnw test} or any other
 * existing profile is completely unaffected. When active it:</p>
 *
 * <ol>
 *   <li>wipes every business table (in foreign-key-safe order), and</li>
 *   <li>re-inserts the exact same realistic fixture on every run.</li>
 * </ol>
 *
 * <p>The result is the same logical data on every startup, which makes the
 * final demonstration fully repeatable from a fresh clone (see
 * {@code docs/demo-script.md} and {@code scripts/reset-demo.*}). Because the
 * canonical reset drops and recreates the database, a fresh reset also yields
 * deterministic numeric identifiers; re-running the seeder against an existing
 * database still produces identical content, though auto-increment ids may
 * differ.</p>
 */
@Component
@Profile("demo")
public class DemoDataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);

    // Snapshot of the demo customer's default delivery address, reused by every
    // seeded order so the shipping snapshot matches the stored address.
    private static final String SHIP_TITLE = "Home";
    private static final String SHIP_CITY = "Ulaanbaatar";
    private static final String SHIP_DISTRICT = "Sukhbaatar";
    private static final String SHIP_LINE = "Peace Avenue 12, Apt 4";
    private static final String SHIP_PHONE = "99112233";

    private final UserRepository userRepository;
    private final AddressRepository addressRepository;
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final ProductImageRepository productImageRepository;
    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final OrderRepository orderRepository;
    private final ReviewRepository reviewRepository;
    private final PasswordEncoder passwordEncoder;
    private final EntityManager entityManager;

    public DemoDataInitializer(UserRepository userRepository,
                               AddressRepository addressRepository,
                               CategoryRepository categoryRepository,
                               ProductRepository productRepository,
                               ProductImageRepository productImageRepository,
                               CartRepository cartRepository,
                               CartItemRepository cartItemRepository,
                               OrderRepository orderRepository,
                               ReviewRepository reviewRepository,
                               PasswordEncoder passwordEncoder,
                               EntityManager entityManager) {
        this.userRepository = userRepository;
        this.addressRepository = addressRepository;
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.productImageRepository = productImageRepository;
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.orderRepository = orderRepository;
        this.reviewRepository = reviewRepository;
        this.passwordEncoder = passwordEncoder;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public void run(String... args) {
        wipe();
        seed();
        logSummary();
    }

    private void wipe() {
        orderRepository.deleteAll();
        entityManager.flush();
        cartItemRepository.deleteAll();
        cartRepository.deleteAll();
        entityManager.flush();
        reviewRepository.deleteAll();
        entityManager.flush();
        productImageRepository.deleteAll();
        entityManager.flush();
        productRepository.deleteAll();
        entityManager.flush();
        categoryRepository.deleteAll();
        entityManager.flush();
        addressRepository.deleteAll();
        entityManager.flush();
        userRepository.deleteAll();
        entityManager.flush();
        entityManager.clear();
    }

    private void seed() {
        User admin = user("Admin", "Demo", DemoData.ADMIN_EMAIL, DemoData.ADMIN_PASSWORD,
                "99000001", Role.ADMIN);
        User customer = user("Amina", "Bayar", DemoData.CUSTOMER_EMAIL, DemoData.CUSTOMER_PASSWORD,
                "99112233", Role.CUSTOMER);
        User reviewer = user("Bat", "Dorj", DemoData.REVIEWER_EMAIL, DemoData.REVIEWER_PASSWORD,
                "99887766", Role.CUSTOMER);

        address(customer, SHIP_TITLE, SHIP_CITY, SHIP_DISTRICT, SHIP_LINE, SHIP_PHONE, true);
        address(customer, "Office", "Ulaanbaatar", "Bayanzurkh", "Tokyo Street 8, Floor 3",
                "88001122", false);

        Category electronics = category(DemoData.CATEGORY_ELECTRONICS);
        Category books = category(DemoData.CATEGORY_BOOKS);
        Category homeKitchen = category(DemoData.CATEGORY_HOME_KITCHEN);
        Category fashion = category(DemoData.CATEGORY_FASHION);

        Product wirelessMouse = product(electronics, DemoData.PRODUCT_WIRELESS_MOUSE,
                "Ergonomic wireless mouse with USB receiver", "29.99", 25, true);
        Product mechanicalKeyboard = product(electronics, DemoData.PRODUCT_MECHANICAL_KEYBOARD,
                "RGB mechanical keyboard with tactile switches", "89.99", 12, true);
        Product usbCharger = product(electronics, DemoData.PRODUCT_USB_C_CHARGER,
                "65W GaN fast charger for laptops and phones", "34.50", 4, true);
        Product headphones = product(electronics, DemoData.PRODUCT_NOISE_CANCELLING_HEADPHONES,
                "Over-ear Bluetooth headphones with active noise cancelling", "199.99", 5, true);
        Product smartWatch = product(electronics, DemoData.PRODUCT_SMART_WATCH,
                "Fitness tracker with GPS and heart-rate monitor", "149.00", 0, true);
        Product artOfWar = product(books, DemoData.PRODUCT_ART_OF_WAR,
                "Classic strategy treatise by Sun Tzu", "12.99", 40, true);
        Product cleanCode = product(books, DemoData.PRODUCT_CLEAN_CODE,
                "Software craftsmanship handbook", "39.99", 15, true);
        Product springBoot = product(books, DemoData.PRODUCT_SPRING_BOOT,
                "Java web development guide with Spring Boot", "29.99", 20, true);
        Product coffeeMug = product(homeKitchen, DemoData.PRODUCT_COFFEE_MUG,
                "12oz ceramic coffee mug", "9.99", 100, true);
        Product fryingPan = product(homeKitchen, DemoData.PRODUCT_FRYING_PAN,
                "28cm non-stick aluminium frying pan", "24.99", 30, true);
        Product tshirt = product(fashion, DemoData.PRODUCT_COTTON_TSHIRT,
                "100% cotton unisex t-shirt", "14.99", 60, true);
        Product wallet = product(fashion, DemoData.PRODUCT_LEATHER_WALLET,
                "Genuine leather bifold wallet", "49.99", 10, false);

        image(wirelessMouse, "https://example.com/images/wireless-mouse.jpg", 0);
        image(headphones, "https://example.com/images/headphones.jpg", 0);

        // One order per lifecycle state for the demo customer, so order history,
        // status transitions/cancellation and the dashboard all have data.
        seedOrder(customer, OrderStatus.PENDING,
                List.of(OrderItem.from(mechanicalKeyboard, 1)));
        seedOrder(customer, OrderStatus.CONFIRMED,
                List.of(OrderItem.from(wirelessMouse, 1)));
        seedOrder(customer, OrderStatus.SHIPPED,
                List.of(OrderItem.from(tshirt, 2)));
        seedOrder(customer, OrderStatus.DELIVERED,
                List.of(OrderItem.from(cleanCode, 1),
                        OrderItem.from(springBoot, 1),
                        OrderItem.from(coffeeMug, 2)));
        seedOrder(customer, OrderStatus.CANCELLED,
                List.of(OrderItem.from(artOfWar, 1)));

        // The reviewer's delivered order backs their approved/pending reviews.
        seedOrder(reviewer, OrderStatus.DELIVERED,
                List.of(OrderItem.from(wirelessMouse, 1),
                        OrderItem.from(artOfWar, 1),
                        OrderItem.from(headphones, 1)));

        // Reviews across moderation states, plus a delivered item with no review
        // left for the live demo ("Spring Boot in Action" in the DELIVERED order).
        Review approved1 = new Review(reviewer, wirelessMouse, 5,
                "Superb tracking and a comfortable grip. Highly recommended.");
        approved1.moderate(ReviewStatus.APPROVED);
        reviewRepository.save(approved1);

        Review approved2 = new Review(reviewer, artOfWar, 4,
                "Timeless strategy classic; arrived in great condition.");
        approved2.moderate(ReviewStatus.APPROVED);
        reviewRepository.save(approved2);

        Review pending1 = new Review(reviewer, headphones, 5,
                "Amazing noise cancelling - sharing my full verdict soon.");
        reviewRepository.save(pending1);

        Review pending2 = new Review(customer, cleanCode, 4,
                "Clear and practical. A must-read for any developer.");
        reviewRepository.save(pending2);
    }

    private User user(String firstName, String lastName, String email, String password,
            String phone, Role role) {
        User user = new User();
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(password));
        user.setPhone(phone);
        user.setRole(role);
        user.setEnabled(true);
        return userRepository.save(user);
    }

    private Address address(User user, String title, String city, String district,
            String addressLine, String phone, boolean defaultAddress) {
        Address address = new Address();
        address.setUser(user);
        address.setTitle(title);
        address.setCity(city);
        address.setDistrict(district);
        address.setAddressLine(addressLine);
        address.setPhone(phone);
        address.setDefaultAddress(defaultAddress);
        return addressRepository.save(address);
    }

    private Category category(String name) {
        return categoryRepository.save(new Category(name));
    }

    private Product product(Category category, String name, String description,
            String price, int stock, boolean active) {
        return productRepository.save(new Product(category, name, description,
                new BigDecimal(price), stock, active));
    }

    private ProductImage image(Product product, String url, int position) {
        return productImageRepository.save(new ProductImage(product, url, position));
    }

    private Order seedOrder(User customer, OrderStatus status, List<OrderItem> items) {
        Order order = new Order();
        order.setUser(customer);
        order.setShipTitle(SHIP_TITLE);
        order.setShipCity(SHIP_CITY);
        order.setShipDistrict(SHIP_DISTRICT);
        order.setShipAddressLine(SHIP_LINE);
        order.setShipPhone(SHIP_PHONE);
        for (OrderItem item : items) {
            order.addItem(item);
        }
        order.recalcTotals();
        order.setStatus(status);
        return orderRepository.save(order);
    }

    private void logSummary() {
        log.info("===========================================================");
        log.info("Demo data seeded (profile 'demo').");
        log.info("  ADMIN     -> {} / {}", DemoData.ADMIN_EMAIL, DemoData.ADMIN_PASSWORD);
        log.info("  CUSTOMER  -> {} / {}", DemoData.CUSTOMER_EMAIL, DemoData.CUSTOMER_PASSWORD);
        log.info("  REVIEWER  -> {} / {}", DemoData.REVIEWER_EMAIL, DemoData.REVIEWER_PASSWORD);
        log.info("  users={}, categories={}, products={}, orders={}, reviews={}",
                userRepository.count(), categoryRepository.count(), productRepository.count(),
                orderRepository.count(), reviewRepository.count());
        log.info("===========================================================");
    }
}
