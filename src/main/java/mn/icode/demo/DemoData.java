package mn.icode.demo;

/**
 * Public constants describing the deterministic demo fixture seeded by
 * {@link DemoDataInitializer} when the {@code demo} Spring profile is active.
 *
 * <p>Keeping the known credentials and searchable product names here (rather
 * than only inside the seeder) lets the automated demo-flow test
 * ({@code mn.icode.demo.FinalDemoFlowIntegrationTest}) and the documentation
 * ({@code docs/demo-script.md}, {@code docs/demo-checklist.md}) reference the
 * exact same values without duplication or drift.</p>
 */
public final class DemoData {

    private DemoData() {
    }

    // ---------------------------------------------------------------------
    // Accounts (email == login username)
    // ---------------------------------------------------------------------
    public static final String ADMIN_EMAIL = "admin@demo.shop";
    public static final String ADMIN_PASSWORD = "DemoAdmin123!";

    public static final String CUSTOMER_EMAIL = "customer@demo.shop";
    public static final String CUSTOMER_PASSWORD = "DemoCustomer123!";

    public static final String REVIEWER_EMAIL = "reviewer@demo.shop";
    public static final String REVIEWER_PASSWORD = "DemoReviewer123!";

    // ---------------------------------------------------------------------
    // Category names
    // ---------------------------------------------------------------------
    public static final String CATEGORY_ELECTRONICS = "Electronics";
    public static final String CATEGORY_BOOKS = "Books";
    public static final String CATEGORY_HOME_KITCHEN = "Home & Kitchen";
    public static final String CATEGORY_FASHION = "Fashion";

    // ---------------------------------------------------------------------
    // Product names (also used as search keywords)
    // ---------------------------------------------------------------------
    public static final String PRODUCT_WIRELESS_MOUSE = "Wireless Mouse";
    public static final String PRODUCT_MECHANICAL_KEYBOARD = "Mechanical Keyboard";
    public static final String PRODUCT_USB_C_CHARGER = "USB-C 65W Charger";
    public static final String PRODUCT_NOISE_CANCELLING_HEADPHONES = "Noise-Cancelling Headphones";
    public static final String PRODUCT_SMART_WATCH = "Smart Watch Series 5";
    public static final String PRODUCT_ART_OF_WAR = "The Art of War";
    public static final String PRODUCT_CLEAN_CODE = "Clean Code";
    public static final String PRODUCT_SPRING_BOOT = "Spring Boot in Action";
    public static final String PRODUCT_COFFEE_MUG = "Ceramic Coffee Mug";
    public static final String PRODUCT_FRYING_PAN = "Non-Stick Frying Pan";
    public static final String PRODUCT_COTTON_TSHIRT = "Cotton T-Shirt";
    public static final String PRODUCT_LEATHER_WALLET = "Leather Wallet";
}
