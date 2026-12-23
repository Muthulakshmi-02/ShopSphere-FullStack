package com.example.MyProject.Configuration;

import com.example.MyProject.Enum.ProductStatus;
import com.example.MyProject.Enum.Role;
import com.example.MyProject.Models.Category;
import com.example.MyProject.Models.Coupon;
import com.example.MyProject.Models.Product;
import com.example.MyProject.Models.User;
import com.example.MyProject.Repository.CategoryRepository;
import com.example.MyProject.Repository.CouponRepository;
import com.example.MyProject.Repository.ProductRepository;
import com.example.MyProject.Repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Automatically initializes seed data on startup ONLY when app.seed.enabled=true (dev profile).
 * Safe to run multiple times (idempotent) and never creates an admin account with a hardcoded/known password.
 */
@Component
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true", matchIfMissing = false)
@RequiredArgsConstructor
@Slf4j
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final CouponRepository couponRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.email:admin@shopsphere.com}")
    private String adminEmail;

    @Value("${app.admin.password:}")
    private String adminPassword;

    @Value("${app.admin.username:admin}")
    private String adminUsername;

    @Override
    public void run(String... args) {
        initAdminUser();
        initCategoriesAndProducts();
        initCoupons();
    }

    private void initAdminUser() {
        if (adminPassword == null || adminPassword.isBlank()) {
            log.info("Skipping default admin creation: ADMIN_PASSWORD is not configured.");
            return;
        }
        if (!userRepository.existsByEmail(adminEmail)) {
            User admin = User.builder()
                    .userName(adminUsername)
                    .email(adminEmail)
                    .password(passwordEncoder.encode(adminPassword))
                    .role(Role.ADMIN)
                    .build();
            userRepository.save(admin);
            log.info("Initialized Administrator account for {}.", adminEmail);
        }
    }

    private Category getOrCreateCategory(String name, String description) {
        return categoryRepository.findByNameIgnoreCase(name)
                .orElseGet(() -> categoryRepository.save(Category.builder()
                        .name(name)
                        .description(description)
                        .build()));
    }

    private void initCategoriesAndProducts() {
        Category electronics = getOrCreateCategory("Electronics", "Smartphones, headphones, laptops, and smart gadgets");
        Category fashion = getOrCreateCategory("Fashion", "Men's and women's contemporary clothing and apparel");
        getOrCreateCategory("Home & Living", "Modern home decor, lighting, and kitchenware");
        Category accessories = getOrCreateCategory("Accessories", "Bags, watches, sunglasses, and leather goods");

        if (productRepository.count() > 0) {
            return;
        }

        List<Product> products = List.of(
                Product.builder()
                        .name("Pro Wireless Noise Cancelling Headphones")
                        .description("Premium acoustic architecture, 40-hour battery life, spatial audio, and adaptive active noise cancellation.")
                        .price(3499.0)
                        .effectivePrice(2974.15)
                        .discountPercentage(15)
                        .stock(45)
                        .rating(4.8)
                        .reviewCount(32)
                        .status(ProductStatus.IN_STOCK)
                        .imageUrl("https://images.unsplash.com/photo-1505740420928-5e560c06d30e?w=800&auto=format&fit=crop&q=80")
                        .imageUrls(new ArrayList<>(List.of(
                                "https://images.unsplash.com/photo-1505740420928-5e560c06d30e?w=800&auto=format&fit=crop&q=80",
                                "https://images.unsplash.com/photo-1484704849700-f032a568e944?w=800&auto=format&fit=crop&q=80"
                        )))
                        .category(electronics)
                        .build(),

                Product.builder()
                        .name("Minimalist Smart Watch Series 7")
                        .description("AMOLED touch display, continuous heart rate and SpO2 tracking, sleep analysis, and water resistance to 50m.")
                        .price(4999.0)
                        .effectivePrice(4499.10)
                        .discountPercentage(10)
                        .stock(30)
                        .rating(4.6)
                        .reviewCount(18)
                        .status(ProductStatus.IN_STOCK)
                        .imageUrl("https://images.unsplash.com/photo-1523275335684-37898b6baf30?w=800&auto=format&fit=crop&q=80")
                        .imageUrls(new ArrayList<>(List.of(
                                "https://images.unsplash.com/photo-1523275335684-37898b6baf30?w=800&auto=format&fit=crop&q=80"
                        )))
                        .category(electronics)
                        .build(),

                Product.builder()
                        .name("Classic Organic Cotton Crewneck Tee")
                        .description("Crafted from 100% certified organic combed cotton. Pre-shrunk, breathable, and designed for lasting everyday comfort.")
                        .price(799.0)
                        .effectivePrice(799.0)
                        .discountPercentage(0)
                        .stock(80)
                        .rating(4.7)
                        .reviewCount(42)
                        .status(ProductStatus.IN_STOCK)
                        .imageUrl("https://images.unsplash.com/photo-1521572267360-ee0c2909d518?w=800&auto=format&fit=crop&q=80")
                        .imageUrls(new ArrayList<>(List.of(
                                "https://images.unsplash.com/photo-1521572267360-ee0c2909d518?w=800&auto=format&fit=crop&q=80"
                        )))
                        .category(fashion)
                        .build(),

                Product.builder()
                        .name("Vintage Artisan Leather Backpack")
                        .description("Handcrafted from full-grain vegetable-tanned leather. Features a 15-inch padded laptop sleeve and antique brass hardware.")
                        .price(2899.0)
                        .effectivePrice(2319.20)
                        .discountPercentage(20)
                        .stock(25)
                        .rating(4.9)
                        .reviewCount(24)
                        .status(ProductStatus.IN_STOCK)
                        .imageUrl("https://images.unsplash.com/photo-1553062407-98eeb64c6a62?w=800&auto=format&fit=crop&q=80")
                        .imageUrls(new ArrayList<>(List.of(
                                "https://images.unsplash.com/photo-1553062407-98eeb64c6a62?w=800&auto=format&fit=crop&q=80"
                        )))
                        .category(accessories)
                        .build()
        );

        productRepository.saveAll(products);
        log.info("Initialized {} default starter products.", products.size());
    }

    private void initCoupons() {
        List<Coupon> defaults = List.of(
                Coupon.builder()
                        .code("WELCOME10")
                        .type("percent")
                        .value(0.10)
                        .minOrderAmount(300.0)
                        .active(true)
                        .expiresAt(LocalDateTime.now().plusMonths(6))
                        .build(),

                Coupon.builder()
                        .code("SAVE20")
                        .type("percent")
                        .value(0.20)
                        .minOrderAmount(1000.0)
                        .active(true)
                        .expiresAt(LocalDateTime.now().plusMonths(6))
                        .build(),

                Coupon.builder()
                        .code("FLAT100")
                        .type("flat")
                        .value(100.0)
                        .minOrderAmount(500.0)
                        .active(true)
                        .expiresAt(LocalDateTime.now().plusMonths(6))
                        .build()
        );

        List<Coupon> missing = defaults.stream()
                .filter(c -> !couponRepository.existsByCodeIgnoreCase(c.getCode()))
                .toList();
        if (!missing.isEmpty()) {
            couponRepository.saveAll(missing);
            log.info("Initialized {} missing default promotional coupons.", missing.size());
        }
    }
}
