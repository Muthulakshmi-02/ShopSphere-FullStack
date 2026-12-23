package com.example.MyProject.Services;

import com.example.MyProject.Enum.OrderStatus;
import com.example.MyProject.Enum.PaymentStatus;
import com.example.MyProject.Enum.ReturnReason;
import com.example.MyProject.Enum.ReturnStatus;
import com.example.MyProject.Enum.Role;
import com.example.MyProject.Exception.CartBusinessException;
import com.example.MyProject.Models.Order;
import com.example.MyProject.Models.User;
import com.example.MyProject.Order.dto.OrderResponse;
import com.example.MyProject.Order.dto.ReturnRejectDto;
import com.example.MyProject.Order.dto.ReturnRequestDto;
import com.example.MyProject.Repository.*;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.MessageSource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Optional;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderReturnServiceTest {

    @Mock private OrderRepository orderRepository;
    @Mock private CartRepository cartRepository;
    @Mock private ProductRepository productRepository;
    @Mock private ProductVariantRepository productVariantRepository;
    @Mock private UserRepository userRepository;
    @Mock private MessageSource messageSource;
    @Mock private PromoService promoService;
    @Mock private ApplicationEventPublisher events;
    @Mock private TransactionTemplate tx;
    @Mock private RefundService refundService;
    @Mock private InvoicePdfService invoicePdfService;
    @Mock private PaymentRepository paymentRepository;
    @Mock private RazorpayService razorpayService;

    private OrderService orderService;
    private User owner;
    private User otherUser;

    @BeforeEach
    void setUp() {
        orderService = new OrderService(
                orderRepository, cartRepository, productRepository, productVariantRepository,
                userRepository, messageSource, new PricingService(), promoService,
                events, tx, refundService, invoicePdfService);

        lenient().when(tx.execute(any())).thenAnswer(inv -> {
            TransactionCallback<?> cb = inv.getArgument(0);
            return cb.doInTransaction(mock(TransactionStatus.class));
        });
        lenient().doAnswer(inv -> {
            @SuppressWarnings("unchecked")
            Consumer<TransactionStatus> action = inv.getArgument(0);
            action.accept(mock(TransactionStatus.class));
            return null;
        }).when(tx).executeWithoutResult(any());

        owner = User.builder().userId(1L).email("buyer@example.com").userName("Buyer").role(Role.USER).build();
        otherUser = User.builder().userId(2L).email("other@example.com").userName("Other").role(Role.USER).build();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(owner.getEmail(), "pw"));
        lenient().when(userRepository.findByEmail(owner.getEmail())).thenReturn(Optional.of(owner));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private Order deliveredOrder(LocalDateTime deliveredAt) {
        return Order.builder()
                .orderId(100L)
                .user(owner)
                .orderDate(deliveredAt.minusDays(2))
                .deliveredAt(deliveredAt)
                .orderStatus(OrderStatus.DELIVERED)
                .paymentStatus(PaymentStatus.PAID)
                .paymentMethod("CARD")
                .razorpayPaymentId("pay_123")
                .totalAmount(500.0)
                .phoneNumber("9999999999")
                .shippingAddress("123 St")
                .city("Chennai")
                .state("TN")
                .zipCode("600001")
                .orderItems(new ArrayList<>())
                .statusHistory(new ArrayList<>())
                .returnStatus(ReturnStatus.NONE)
                .build();
    }

    @Test
    void day7AfterDeliveryIsAllowed_day8IsRefused() {
        Order day7Order = deliveredOrder(LocalDateTime.now().minusDays(7));
        when(orderRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(day7Order));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderResponse res = orderService.requestReturn(100L, new ReturnRequestDto(ReturnReason.DAMAGED, "Broken box"));
        assertEquals("REQUESTED", res.getReturnStatus());
        assertFalse(res.isCanReturn());

        Order day8Order = deliveredOrder(LocalDateTime.now().minusDays(8));
        when(orderRepository.findByIdForUpdate(101L)).thenReturn(Optional.of(day8Order));
        assertThrows(CartBusinessException.class, () ->
                orderService.requestReturn(101L, new ReturnRequestDto(ReturnReason.DAMAGED, null)));
    }

    @Test
    void legacyDeliveredOrderWithNullReturnStatusAndNullDeliveredAtIsEligible() {
        Order legacy = deliveredOrder(LocalDateTime.now().minusDays(2));
        legacy.setDeliveredAt(null);
        legacy.setOrderDate(LocalDateTime.now().minusDays(3));
        legacy.setReturnStatus(null);

        when(orderRepository.findByUserIdWithItems(owner.getUserId())).thenReturn(java.util.List.of(legacy));
        OrderResponse listed = orderService.getUserOrderHistory().get(0);
        assertTrue(listed.isCanReturn());
        assertEquals("NONE", listed.getReturnStatus());

        when(orderRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(legacy));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        OrderResponse requested = orderService.requestReturn(100L, new ReturnRequestDto(ReturnReason.OTHER, null));
        assertEquals("REQUESTED", requested.getReturnStatus());
    }

    @Test
    void anotherCustomersOrder_undeliveredOrder_andSecondRequestAreRefused() {
        Order someoneElses = deliveredOrder(LocalDateTime.now().minusDays(1));
        someoneElses.setUser(otherUser);
        when(orderRepository.findByIdForUpdate(200L)).thenReturn(Optional.of(someoneElses));
        assertThrows(AccessDeniedException.class, () ->
                orderService.requestReturn(200L, new ReturnRequestDto(ReturnReason.WRONG_ITEM, null)));

        Order undelivered = deliveredOrder(LocalDateTime.now().minusDays(1));
        undelivered.setOrderStatus(OrderStatus.SHIPPED);
        when(orderRepository.findByIdForUpdate(201L)).thenReturn(Optional.of(undelivered));
        assertThrows(CartBusinessException.class, () ->
                orderService.requestReturn(201L, new ReturnRequestDto(ReturnReason.WRONG_ITEM, null)));

        Order alreadyRequested = deliveredOrder(LocalDateTime.now().minusDays(1));
        alreadyRequested.setReturnStatus(ReturnStatus.REQUESTED);
        when(orderRepository.findByIdForUpdate(202L)).thenReturn(Optional.of(alreadyRequested));
        assertThrows(CartBusinessException.class, () ->
                orderService.requestReturn(202L, new ReturnRequestDto(ReturnReason.WRONG_ITEM, null)));
    }

    @Test
    void approvingTwiceRefundsOnlyOnce() {
        Order order = deliveredOrder(LocalDateTime.now().minusDays(1));
        order.setReturnStatus(ReturnStatus.REQUESTED);
        when(orderRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(order));
        when(orderRepository.findById(100L)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refundService.refund(100L)).thenAnswer(inv -> {
            order.setPaymentStatus(PaymentStatus.REFUNDED);
            return order;
        });

        OrderResponse first = orderService.approveReturn(100L);
        assertEquals("APPROVED", first.getReturnStatus());
        verify(refundService, times(1)).refund(100L);
        verify(events, never()).publishEvent(new OrderEmailEvent(100L, OrderEmailEvent.Type.RETURN_APPROVED));

        assertThrows(CartBusinessException.class, () -> orderService.approveReturn(100L));
        verify(refundService, times(1)).refund(100L);
    }

    @Test
    void failedRazorpayLeavesReturnApprovedAndRetryWorks() {
        Order order = deliveredOrder(LocalDateTime.now().minusDays(1));
        order.setReturnStatus(ReturnStatus.REQUESTED);
        when(orderRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(order));
        when(orderRepository.findById(100L)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refundService.refund(100L))
                .thenThrow(new IllegalStateException("Razorpay down"))
                .thenAnswer(inv -> {
                    order.setPaymentStatus(PaymentStatus.REFUNDED);
                    return order;
                });

        OrderResponse afterFail = orderService.approveReturn(100L);
        assertEquals("APPROVED", afterFail.getReturnStatus());
        assertEquals("REFUND_PENDING", afterFail.getPaymentStatus());
        verify(events, times(1)).publishEvent(new OrderEmailEvent(100L, OrderEmailEvent.Type.RETURN_APPROVED));

        OrderResponse afterRetry = orderService.refundOrder(100L);
        assertEquals("REFUNDED", afterRetry.getPaymentStatus());
    }

    @Test
    void markManualRefundedRefusedWhenOrderHasRazorpayPaymentId() {
        RefundService realRefundService = new RefundService(orderRepository, paymentRepository, razorpayService, events);
        Order onlineOrder = deliveredOrder(LocalDateTime.now().minusDays(1));
        onlineOrder.setPaymentStatus(PaymentStatus.REFUND_PENDING);
        onlineOrder.setRazorpayPaymentId("pay_online_999");

        when(orderRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(onlineOrder));

        assertThrows(CartBusinessException.class, () -> realRefundService.refundManual(100L));

        Order codOrder = deliveredOrder(LocalDateTime.now().minusDays(1));
        codOrder.setOrderId(102L);
        codOrder.setPaymentMethod("COD");
        codOrder.setRazorpayPaymentId(null);
        codOrder.setPaymentStatus(PaymentStatus.REFUND_PENDING);
        when(orderRepository.findByIdForUpdate(102L)).thenReturn(Optional.of(codOrder));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.findByOrder_OrderId(102L)).thenReturn(Optional.empty());

        Order refundedCod = realRefundService.refundManual(102L);
        assertEquals(PaymentStatus.REFUNDED, refundedCod.getPaymentStatus());
        assertEquals("MANUAL", refundedCod.getRefundId());
    }

    @Test
    void approveReturnRequiresPaidPaymentStatus() {
        Order unpaid = deliveredOrder(LocalDateTime.now().minusDays(1));
        unpaid.setReturnStatus(ReturnStatus.REQUESTED);
        unpaid.setPaymentStatus(PaymentStatus.PENDING);
        when(orderRepository.findByIdForUpdate(103L)).thenReturn(Optional.of(unpaid));

        assertThrows(CartBusinessException.class, () -> orderService.approveReturn(103L));
    }

    @Test
    void declineNoteMustBeBetween5And500Characters() {
        Order order = deliveredOrder(LocalDateTime.now().minusDays(1));
        order.setReturnStatus(ReturnStatus.REQUESTED);
        lenient().when(orderRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(order));
        lenient().when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThrows(CartBusinessException.class, () -> orderService.rejectReturn(100L, new ReturnRejectDto("no")));
        assertThrows(CartBusinessException.class, () -> orderService.rejectReturn(100L, new ReturnRejectDto("    ")));
        assertThrows(CartBusinessException.class, () ->
                orderService.rejectReturn(100L, new ReturnRejectDto("x".repeat(501))));

        OrderResponse rejected = orderService.rejectReturn(100L, new ReturnRejectDto("Seal was broken by user"));
        assertEquals("REJECTED", rejected.getReturnStatus());
        assertEquals("Seal was broken by user", rejected.getReturnAdminNote());
    }

    @Test
    void emailServiceEscapesDeclineNoteAndOmitsOriginalPaymentMethodForCod() throws Exception {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        MimeMessage mime = new MimeMessage((jakarta.mail.Session) null);
        when(mailSender.createMimeMessage()).thenReturn(mime);

        EmailService emailService = new EmailService(mailSender, invoicePdfService);
        ReflectionTestUtils.setField(emailService, "mailEnabled", true);
        ReflectionTestUtils.setField(emailService, "fromAddress", "noreply@shopsphere.com");
        ReflectionTestUtils.setField(emailService, "fromName", "ShopSphere");

        Order codOrder = deliveredOrder(LocalDateTime.now().minusDays(1));
        codOrder.setOrderId(102L);
        codOrder.setPaymentMethod("COD");
        codOrder.setRazorpayPaymentId(null);
        codOrder.setPaymentStatus(PaymentStatus.REFUNDED);
        codOrder.setReturnAdminNote("<script>alert(1)</script> item used");

        emailService.sendReturnRejected(codOrder);
        String rejectedHtml = mime.getContent().toString();
        assertFalse(rejectedHtml.contains("<script>"));
        assertTrue(rejectedHtml.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));

        emailService.sendOrderRefunded(codOrder);
        String codRefundHtml = mime.getContent().toString();
        assertFalse(codRefundHtml.toLowerCase().contains("original payment method"));
    }
}

