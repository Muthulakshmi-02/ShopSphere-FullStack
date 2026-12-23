export interface OrderRequest {
  shippingAddress: string;
  city: string;
  state: string;
  zipCode: string;
  phoneNumber: string;
  paymentMethod: string;
  gatewayToken?: string;
  promoCode?: string;
  productId?: number;
  quantity?: number;
  variantId?: number;
}

export interface OrderItemResponse {
  productId: number;
  productName: string;
  quantity: number;
  priceAtPurchase: number;
  imageUrl: string;
  variantLabel?: string | null;
}

export interface OrderStatusHistoryResponse {
  status: string;
  changedAt: string;
  note: string;
}

export interface OrderResponse {
  orderId: number;
  orderDate: string;
  totalAmount: number;
  orderStatus: string;
  paymentStatus: string;
  paymentMethod?: string;
  promoCode?: string | null;
  discountAmount?: number | null;
  shippingAddress: string;
  items: OrderItemResponse[];
  customerName?: string;
  customerEmail?: string;
  phoneNumber?: string;
  trackingNumber?: string | null;
  carrier?: string | null;
  estimatedDelivery?: string | null;
  deliveredAt?: string | null;
  statusHistory?: OrderStatusHistoryResponse[];
  paidOnline?: boolean;
  canReturn?: boolean;
  returnDeadline?: string | null;
  returnStatus?: 'NONE' | 'REQUESTED' | 'APPROVED' | 'REJECTED' | string;
  returnReason?: string | null;
  returnComment?: string | null;
  returnAdminNote?: string | null;
  returnRequestedAt?: string | null;
  returnDecidedAt?: string | null;
  [key: string]: any;
}

export interface ReturnRequestDto {
  reason: string;
  comment?: string;
}

export interface ReturnRejectDto {
  note: string;
}
// PaymentRequest and RazorpayOrderResponse stay as they are.
export interface PaymentRequest {
  orderId: number;
  transactionId: string;
  paymentMethod: string;
  paymentGateway: string;
  status: string;
  // Populated from Razorpay's checkout callback - the backend verifies
  // these cryptographically, never trusts them at face value.
  razorpayOrderId?: string;
  razorpayPaymentId?: string;
  razorpaySignature?: string;
}

export interface RazorpayOrderResponse {
  razorpayOrderId: string;
  amountInPaise: number;
  currency: string;
  keyId: string;
  orderReceipt: string;
}