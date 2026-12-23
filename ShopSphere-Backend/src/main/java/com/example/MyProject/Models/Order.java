package com.example.MyProject.Models;
import com.example.MyProject.Enum.OrderStatus;
import com.example.MyProject.Enum.PaymentStatus;
import com.example.MyProject.Enum.ReturnReason;
import com.example.MyProject.Enum.ReturnStatus;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.*;
import java.time.LocalDateTime;
import java.util.List;

@Entity
@Table(name = "orders")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long orderId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private Double totalAmount;

    @Column(nullable = false)
    private LocalDateTime orderDate;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus orderStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentStatus paymentStatus;

    // {braces} so the text comes from messages.properties instead of showing the raw key.
    @NotBlank(message = "{order.payment.method}")
    private String paymentMethod;

    @Column(nullable = false)
    @NotBlank(message = "{order.phone.required}")
    private String phoneNumber;

    @Column(columnDefinition = "TEXT", nullable = false)
    @NotBlank(message = "{order.address.required}")
    private String shippingAddress;

    @Column(nullable = false)
    @NotBlank(message = "{order.city.required}")
    private String city;

    @Column(nullable = false)
    @NotBlank(message = "{order.state.required}")
    private String state;

    @Column(nullable = false)
    @NotBlank(message = "{order.zip.required}")
    private String zipCode;

    // Razorpay Gateway Order and Payment Tracking
    @Column(name = "razorpay_order_id")
    private String razorpayOrderId;

    @Column(name = "razorpay_payment_id")
    private String razorpayPaymentId;

    // NEW: set when an admin refunds a cancelled, paid order (see RefundService).
    // refundId is Razorpay's id for the refund; it can be null if the money had already been
    // returned from the Razorpay dashboard before the admin pressed the button.
    @Column(name = "refund_id")
    private String refundId;

    @Column(name = "refunded_at")
    private LocalDateTime refundedAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderItem> orderItems;

    @Column(name = "promo_code")
    private String promoCode;

    @Builder.Default
    @Column(name = "discount_amount")
    private Double discountAmount = 0.0;

    @Column(name = "tracking_number")
    private String trackingNumber;

    @Column(name = "carrier")
    private String carrier;

    @Column(name = "estimated_delivery")
    private LocalDateTime estimatedDelivery;

    @Column(name = "delivered_at")
    private LocalDateTime deliveredAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "return_status")
    @Builder.Default
    private ReturnStatus returnStatus = ReturnStatus.NONE;

    @Enumerated(EnumType.STRING)
    @Column(name = "return_reason")
    private ReturnReason returnReason;

    @Column(name = "return_comment", length = 500)
    private String returnComment;

    @Column(name = "return_admin_note", length = 500)
    private String returnAdminNote;

    @Column(name = "return_requested_at")
    private LocalDateTime returnRequestedAt;

    @Column(name = "return_decided_at")
    private LocalDateTime returnDecidedAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("changedAt ASC")
    @Builder.Default
    private List<OrderStatusHistory> statusHistory = new java.util.ArrayList<>();

    public void addStatusHistory(OrderStatus status, String note) {
        if (this.statusHistory == null) {
            this.statusHistory = new java.util.ArrayList<>();
        }
        OrderStatusHistory entry = OrderStatusHistory.builder()
                .order(this)
                .status(status)
                .changedAt(LocalDateTime.now())
                .note(note)
                .build();
        this.statusHistory.add(entry);
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
        if (this.orderDate == null) {
            this.orderDate = LocalDateTime.now();
        }
    }
}