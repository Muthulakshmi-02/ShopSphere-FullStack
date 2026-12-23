package com.example.MyProject.Services;

import com.example.MyProject.Enum.OrderStatus;
import com.example.MyProject.Enum.PaymentStatus;
import com.example.MyProject.Enum.ReturnReason;
import com.example.MyProject.Enum.ReturnStatus;
import com.example.MyProject.Enum.Role;
import com.example.MyProject.Models.Order;
import com.example.MyProject.Models.User;
import com.example.MyProject.Order.dto.OrderResponse;
import com.example.MyProject.Repository.OrderRepository;
import com.example.MyProject.Repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Exercises the full approveReturn -> RefundService.refund flow against real PostgreSQL
 * (enabled in CI where the postgres:16 service container is running via -DtestPostgres=true).
 */
@SpringBootTest
@ActiveProfiles("postgres-test")
@ContextConfiguration(initializers = OrderReturnPostgresIntegrationTest.TestDatabaseGuard.class)
@EnabledIfSystemProperty(named = "testPostgres", matches = "true")
class OrderReturnPostgresIntegrationTest {

    private static final String GUARD_ERROR =
            "Refusing to run: the test database name must end with _test";

    @BeforeAll
    static void guardTestDatabaseBeforeContextLoads() throws Exception {
        String url = firstNonBlank(
                System.getProperty("spring.datasource.url"),
                System.getenv("SPRING_DATASOURCE_URL"),
                System.getProperty("PG_TEST_URL"),
                System.getenv("PG_TEST_URL"));
        if (url == null) {
            Properties props = new Properties();
            try (InputStream in = OrderReturnPostgresIntegrationTest.class
                    .getResourceAsStream("/application-postgres-test.properties")) {
                if (in != null) {
                    props.load(in);
                }
            }
            String raw = props.getProperty("spring.datasource.url", "");
            if (raw.startsWith("${PG_TEST_URL:") && raw.endsWith("}")) {
                url = raw.substring("${PG_TEST_URL:".length(), raw.length() - 1);
            } else {
                url = raw;
            }
        }
        assertSafeTestUrl(url);
    }

    static class TestDatabaseGuard implements ApplicationContextInitializer<ConfigurableApplicationContext> {
        @Override
        public void initialize(ConfigurableApplicationContext context) {
            assertSafeTestUrl(context.getEnvironment().getProperty("spring.datasource.url"));
        }
    }

    static void assertSafeTestUrl(String url) {
        if (url == null) {
            throw new IllegalStateException(GUARD_ERROR);
        }
        String withoutQuery = url.split("\\?", 2)[0];
        if (!withoutQuery.endsWith("_test")) {
            throw new IllegalStateException(GUARD_ERROR);
        }
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return null;
    }

    @Autowired
    private OrderService orderService;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private RazorpayService razorpayService;

    @MockitoBean
    private EmailService emailService;

    private User testUser;
    private Order onlineOrder;

    @BeforeEach
    void setUp() {
        testUser = userRepository.save(User.builder()
                .userName("PG Return Test User")
                .email("pg-return-" + System.nanoTime() + "@example.com")
                .password("EncodedPassword123!")
                .role(Role.USER)
                .build());

        onlineOrder = orderRepository.save(Order.builder()
                .user(testUser)
                .totalAmount(1250.0)
                .orderDate(LocalDateTime.now().minusDays(2))
                .deliveredAt(LocalDateTime.now().minusDays(1))
                .orderStatus(OrderStatus.DELIVERED)
                .paymentStatus(PaymentStatus.PAID)
                .paymentMethod("CARD")
                .razorpayPaymentId("pay_pg_test_123")
                .phoneNumber("9876543210")
                .shippingAddress("42 Postgres Lane")
                .city("Chennai")
                .state("TN")
                .zipCode("600001")
                .returnStatus(ReturnStatus.REQUESTED)
                .returnReason(ReturnReason.DAMAGED)
                .returnRequestedAt(LocalDateTime.now())
                .build());
    }

    @AfterEach
    void tearDown() {
        if (onlineOrder != null && onlineOrder.getOrderId() != null) {
            orderRepository.deleteById(onlineOrder.getOrderId());
        }
        if (testUser != null && testUser.getUserId() != null) {
            userRepository.deleteById(testUser.getUserId());
        }
    }

    @Test
    void approveToRefundFlowWorksAgainstRealPostgresql() throws Exception {
        Long id = onlineOrder.getOrderId();
        when(razorpayService.refundPayment(eq("pay_pg_test_123"), anyLong(), anyString()))
                .thenReturn("rfnd_pg_123");

        OrderResponse res = orderService.approveReturn(id);
        assertEquals("APPROVED", res.getReturnStatus());
        assertEquals("REFUNDED", res.getPaymentStatus());
        verify(razorpayService, times(1)).refundPayment(eq("pay_pg_test_123"), anyLong(), anyString());

        Order reloaded = orderRepository.findById(id).orElseThrow();
        assertEquals("rfnd_pg_123", reloaded.getRefundId());
        assertEquals(PaymentStatus.REFUNDED, reloaded.getPaymentStatus());
    }
}
