/**
 * TypeScript representations of the implemented backend API DTOs.
 *
 * Keep monetary values as decimal strings and timestamps as ISO-8601 strings.
 * Customer tax identifiers are sensitive: never persist or log these DTOs.
 */

export type CustomerType = 'INDIVIDUAL' | 'LEGAL_ENTITY';
export type CustomerStatus = 'PENDING_APPROVAL' | 'ACTIVE' | 'REJECTED' | 'SUSPENDED';

export type CustomerOnboardingState = 'NOT_STARTED' | CustomerStatus;

export interface CustomerOnboardingResponse {
  state: CustomerOnboardingState;
  customer: CustomerResponse | null;
}

export interface CustomerProfileRequest {
  type: CustomerType;
  fullName?: string | null;
  legalName?: string | null;
  tradeName?: string | null;
  taxIdentifier: string;
  email: string;
  phone: string;
}

export type CustomerQueueStatus = CustomerStatus | 'ALL';
export type CustomerDecisionCommand = 'approval' | 'rejection' | 'suspension' | 'reactivation';

export interface CustomerQueueItemResponse {
  id: string;
  type: CustomerType;
  commercialName: string;
  email: string;
  status: CustomerStatus;
  createdAt: string;
}

export interface CustomerQueuePageResponse {
  content: CustomerQueueItemResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface CustomerDecisionRequest {
  reason: string;
}

export interface CustomerDecisionHistoryItem {
  action: 'CUSTOMER_APPROVED' | 'CUSTOMER_REJECTED' | 'CUSTOMER_SUSPENDED' | 'CUSTOMER_REACTIVATED';
  actorSubject: string;
  occurredAt: string;
  reason: string;
}

export interface CustomerDecisionHistoryPageResponse {
  content: CustomerDecisionHistoryItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface CustomerResponse extends CustomerProfileRequest {
  id: string;
  commercialName: string;
  status: CustomerStatus;
  createdAt: string;
  updatedAt: string;
}

export type ProductStatus = 'ACTIVE' | 'INACTIVE';
export type ProductStatusFilter = ProductStatus | 'ALL';

export interface ProductRequest {
  sku: string;
  description: string;
  /** Decimal string; do not convert to a JavaScript number. */
  price: string;
}

export interface ChangeProductStatusRequest {
  status: ProductStatus;
}

export interface ProductResponse {
  id: string;
  sku: string;
  description: string;
  /** Decimal string normalized by the backend to two fractional digits. */
  price: string;
  currency: string;
  status: ProductStatus;
  createdAt: string;
  updatedAt: string;
}

export interface InventoryProductSnapshot extends StockBalanceSnapshot {
  sku: string;
  description: string;
  status: ProductStatus;
}

export interface StockBalanceSnapshot {
  productId: string;
  onHand: number;
  reserved: number;
  available: number;
}

export interface OpeningBalanceRequest {
  quantity: number;
  note?: string | null;
}

export type StockAdjustmentReason =
  | 'RECEIPT'
  | 'FOUND_STOCK'
  | 'DAMAGE'
  | 'LOSS'
  | 'COUNT_CORRECTION';

export interface StockAdjustmentRequest {
  /** Non-zero integer; sign must match reasonCode. */
  delta: number;
  reasonCode: StockAdjustmentReason;
  note?: string | null;
}

export type FulfillmentMethod = 'CUSTOMER_COLLECTION' | 'DIRECT_DELIVERY';
export type OrderStatus = 'CONFIRMED' | 'PROCESSING' | 'COMPLETED' | 'CANCELLED';

export interface OrderLineRequest {
  productId: string;
  quantity: number;
}

export interface DeliveryAddressRequest {
  postalCode: string;
  street: string;
  number: string;
  district: string;
  city: string;
  state: string;
  country: string;
  complement?: string | null;
  recipient?: string | null;
}

export interface PlaceOrderRequest {
  fulfillmentMethod: FulfillmentMethod;
  lines: OrderLineRequest[];
  /** Required by the domain for DIRECT_DELIVERY; omitted for collection. */
  deliveryAddress?: DeliveryAddressRequest | null;
}

export interface DeliveryAddressResponse {
  postalCode: string;
  street: string;
  number: string;
  district: string;
  city: string;
  state: string;
  country: string;
  complement: string | null;
  recipient: string | null;
}

export interface OrderLineResponse {
  productId: string;
  sku: string;
  description: string;
  quantity: number;
  unitPrice: string;
  lineTotal: string;
  currency: string;
}

export interface OrderSummaryResponse {
  id: string;
  status: OrderStatus;
  fulfillmentMethod: FulfillmentMethod;
  total: string;
  currency: string;
  createdAt: string;
}

export interface OrderResponse extends OrderSummaryResponse {
  customerId: string;
  customerCommercialName: string;
  deliveryAddress: DeliveryAddressResponse | null;
  lines: OrderLineResponse[];
}

export interface OrderCreatedResponse extends OrderResponse {}

export type OrderCancellationReason =
  | 'CUSTOMER_REQUEST'
  | 'DUPLICATE_ORDER'
  | 'OPERATIONAL_ISSUE'
  | 'ADMINISTRATIVE_CORRECTION';

export interface CancelOrderRequest {
  reason: OrderCancellationReason;
  note?: string | null;
}

export interface ProcessingCompletionRequest {
  proofReference?: string | null;
}

export interface FulfillmentCompletionResponse {
  fulfillmentMethod: FulfillmentMethod;
  completedAt: string;
  proofReference: string | null;
}
