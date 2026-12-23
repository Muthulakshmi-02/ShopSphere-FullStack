package com.example.MyProject.Services;

import com.example.MyProject.Enum.OrderStatus;
import com.example.MyProject.Enum.PaymentStatus;
import com.example.MyProject.Enum.ReturnReason;
import com.example.MyProject.Enum.ReturnStatus;
import com.example.MyProject.Enum.Role;
import com.example.MyProject.Models.Order;
import com.example.MyProject.Models.User;
import com.example.MyProject.Order.dto.ReturnRejectDto;
import com.example.MyProject.Order.dto.ReturnRequestDto;
import com.example.MyProject.Repository.OrderRepository;
import com.example.MyProject.Repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class OrderReturnIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private EmailService emailService;

    @MockitoBean
    private RazorpayService razorpayService;

    private User testUser;
    private Order codOrder1;
    private Order codOrder2;
    private Order onlineOrder;

    @BeforeEach
    void setUp() {
        testUser = userRepository.save(User.builder()
                .userName("Return Test User")
                .email("return-test-" + System.nanoTime() + "@example.com")
                .password("EncodedPassword123!")
                .role(Role.USER)
                .build());

        codOrder1 = orderRepository.save(Order.builder()
                .user(testUser)
                .totalAmount(499.0)
                .orderDate(LocalDateTime.now().minusDays(2))
                .deliveredAt(LocalDateTime.now().minusDays(1))
                .orderStatus(OrderStatus.DELIVERED)
                .paymentStatus(PaymentStatus.PAID)
                .paymentMethod("COD")
                .phoneNumber("9876543210")
                .shippingAddress("12 Test Street")
                .city("Chennai")
                .state("TN")
                .zipCode("600001")
                .returnStatus(ReturnStatus.NONE)
                .build());

        codOrder2 = orderRepository.save(Order.builder()
                .user(testUser)
                .totalAmount(799.0)
                .orderDate(LocalDateTime.now().minusDays(2))
                .deliveredAt(LocalDateTime.now().minusDays(1))
                .orderStatus(OrderStatus.DELIVERED)
                .paymentStatus(PaymentStatus.PAID)
                .paymentMethod("COD")
                .phoneNumber("9876543210")
                .shippingAddress("12 Test Street")
                .city("Chennai")
                .state("TN")
                .zipCode("600001")
                .returnStatus(ReturnStatus.NONE)
                .build());

        onlineOrder = orderRepository.save(Order.builder()
                .user(testUser)
                .totalAmount(999.0)
                .orderDate(LocalDateTime.now().minusDays(2))
                .deliveredAt(LocalDateTime.now().minusDays(1))
                .orderStatus(OrderStatus.DELIVERED)
                .paymentStatus(PaymentStatus.PAID)
                .paymentMethod("CARD")
                .razorpayPaymentId("pay_concurrent_123")
                .phoneNumber("9876543210")
                .shippingAddress("12 Test Street")
                .city("Chennai")
                .state("TN")
                .zipCode("600001")
                .returnStatus(ReturnStatus.REQUESTED)
                .returnReason(ReturnReason.DAMAGED)
                .returnRequestedAt(LocalDateTime.now())
                .build());

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(testUser.getEmail(), "pw"));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        if (codOrder1 != null) orderRepository.deleteById(codOrder1.getOrderId());
        if (codOrder2 != null) orderRepository.deleteById(codOrder2.getOrderId());
        if (onlineOrder != null) orderRepository.deleteById(onlineOrder.getOrderId());
        if (testUser != null) userRepository.deleteById(testUser.getUserId());
    }

    @Test
    void afterCommitListenerActuallySendsReturnEmails() {
        Long id1 = codOrder1.getOrderId();
        Long id2 = codOrder2.getOrderId();

        orderService.requestReturn(id1, new ReturnRequestDto(ReturnReason.DAMAGED, "Broken corner"));
        verify(emailService, timeout(3000)).sendReturnRequested(argThat(o -> o.getOrderId().equals(id1)));

        orderService.approveReturn(id1);
        verify(emailService, timeout(3000)).sendReturnApproved(argThat(o -> o.getOrderId().equals(id1)));

        orderService.requestReturn(id2, new ReturnRequestDto(ReturnReason.CHANGED_MIND, null));
        verify(emailService, timeout(3000)).sendReturnRequested(argThat(o -> o.getOrderId().equals(id2)));

        orderService.rejectReturn(id2, new ReturnRejectDto("Return window item was opened"));
        verify(emailService, timeout(3000)).sendReturnRejected(argThat(o -> o.getOrderId().equals(id2)));
    }

    @Test
    void approvingSameReturnConcurrentlyRefundsOnlyOnce() throws Exception {
        Long id = onlineOrder.getOrderId();
        when(razorpayService.refundPayment(eq("pay_concurrent_123"), anyLong(), anyString()))
                .thenReturn("rfnd_once_123");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger failures = new AtomicInteger();

        Callable<Void> task = () -> {
            ready.countDown();
            go.await(5, TimeUnit.SECONDS);
            try {
                orderService.approveReturn(id);
                successes.incrementAndGet();
            } catch (Exception e) {
                failures.incrementAndGet();
            }
            return null;
        };

        Future<Void> f1 = pool.submit(task);
        Future<Void> f2 = pool.submit(task);
        ready.await(5, TimeUnit.SECONDS);
        go.countDown();
        f1.get(10, TimeUnit.SECONDS);
        f2.get(10, TimeUnit.SECONDS);
        pool.shutdown();

        assertEquals(1, successes.get());
        assertEquals(1, failures.get());
        verify(razorpayService, times(1)).refundPayment(eq("pay_concurrent_123"), anyLong(), anyString());

        Order reloaded = orderRepository.findById(id).orElseThrow();
        assertEquals(ReturnStatus.APPROVED, reloaded.getReturnStatus());
        assertEquals(PaymentStatus.REFUNDED, reloaded.getPaymentStatus());
    }
}
