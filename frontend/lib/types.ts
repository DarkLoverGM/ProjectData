export type UserRole = 'admin' | 'staff' | 'shipper' | 'seller' | 'customer';

export type ShopStatus = 'pending' | 'approved' | 'suspended';

export interface Shop {
  id: string;
  ownerId: string;
  owner?: User;
  name: string;
  slug: string;
  logoUrl?: string | null;
  description?: string | null;
  businessLicenseUrl?: string | null;
  status: ShopStatus;
  penaltyPoints: number;
  escrowBalance: number | string;
  availableBalance: number | string;
  ratingAvg: number;
  createdAt: string;
  updatedAt: string;
}

export interface CampaignProduct {
  id: string;
  campaignId: string;
  productId: string;
  product?: Product;
  shopId?: string | null;
  shop?: Shop | null;
  campaignPrice: number | string;
  status: 'pending' | 'approved' | 'rejected';
}

export interface Campaign {
  id: string;
  name: string;
  slug: string;
  bannerUrl?: string | null;
  description?: string | null;
  startDate: string;
  endDate: string;
  minDiscountPercent: number;
  maxSlots: number;
  isActive: boolean;
  campaignProducts?: CampaignProduct[];
  createdAt: string;
}

export interface User {
  id: string;
  email?: string;
  username: string;
  displayName: string;
  avatarUrl?: string | null;
  role: UserRole;
  provider?: string;
  isActive?: boolean;
  customer?: Customer | null;
  createdAt: string;
  updatedAt: string;
}

export type CustomerGender = 'male' | 'female' | 'other';

export interface Customer {
  id: string;
  userId?: string | null;
  user?: User | null;
  fullName: string;
  phone?: string | null;
  email?: string | null;
  address?: string | null;
  city?: string | null;
  district?: string | null;
  ward?: string | null;
  dateOfBirth?: string | null;
  gender?: CustomerGender | null;
  loyaltyPoints: number;
  createdAt: string;
  updatedAt: string;
}

export type SpecFieldType = 'text' | 'number' | 'select' | 'boolean';

/** Một trường trong mẫu thông số kỹ thuật của danh mục */
export interface SpecField {
  key: string;
  label: string;
  type: SpecFieldType;
  unit?: string;
  options?: string[];
  filterable?: boolean;
  required?: boolean;
}

export type SpecValue = string | number | boolean;
export type ProductSpecs = Record<string, SpecValue>;

/** Dữ liệu dựng bộ lọc thông số (GET /products/spec-facets) */
export interface SpecFacet extends SpecField {
  values?: { value: string; count: number }[];
  min?: number;
  max?: number;
  count?: number;
}

export interface Category {
  id: string;
  name: string;
  slug: string;
  description?: string | null;
  imageUrl?: string | null;
  parentId?: string | null;
  parent?: Category | null;
  children?: Category[];
  isActive: boolean;
  sortOrder: number;
  specFields?: SpecField[];
  createdAt: string;
  updatedAt: string;
}

export interface Brand {
  id: string;
  name: string;
  slug: string;
  logoUrl?: string | null;
  description?: string | null;
  website?: string | null;
  isActive: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface Product {
  id: string;
  name: string;
  slug: string;
  sku: string;
  description: string;
  price: number | string;
  salePrice?: number | string | null;
  stock: number;
  soldCount: number;
  thumbnailUrl?: string | null;
  images: string[];
  specs?: ProductSpecs;
  ratingAvg: number;
  reviewCount: number;
  isActive: boolean;
  isFeatured: boolean;
  categoryId?: string | null;
  category?: Category | null;
  brandId?: string | null;
  brand?: Brand | null;
  shopId?: string | null;
  shop?: Shop | null;
  approvalStatus?: 'pending' | 'approved' | 'rejected';
  createdAt: string;
  updatedAt: string;
}

export type DiscountType = 'percent' | 'fixed';

export interface Coupon {
  id: string;
  code: string;
  description?: string | null;
  discountType: DiscountType;
  discountValue: number | string;
  minOrderAmount: number | string;
  maxDiscountAmount?: number | string | null;
  usageLimit?: number | null;
  usedCount: number;
  startDate?: string | null;
  endDate?: string | null;
  isActive: boolean;
  isUsedByMe?: boolean;
  isSavedByMe?: boolean;
  shopId?: string | null;
  shop?: { id: string; name: string; slug: string } | null;
  deletedAt?: string | null;
  createdAt: string;
  updatedAt: string;
}

export type WalletCouponStatus =
  | 'usable'
  | 'upcoming'
  | 'used'
  | 'expired'
  | 'exhausted'
  | 'disabled';

/** Một mã trong kho voucher (GET /coupons/wallet) */
export interface WalletCoupon {
  coupon: Coupon;
  savedAt: string | null;
  status: WalletCouponStatus;
  usedOrder: { id: string; orderCode: string; createdAt: string } | null;
}

export interface Comment {
  id: string;
  productId: string;
  userId: string;
  user?: User;
  parentId?: string | null;
  rating?: number | null;
  isVerifiedPurchase?: boolean;
  content: string;
  images: string[];
  createdAt: string;
  updatedAt: string;
}

export type OrderStatus =
  | 'pending'
  | 'confirmed'
  | 'shipping'
  | 'delivered'
  | 'cancelled';

export type PaymentMethod = 'cod' | 'bank_transfer' | 'momo' | 'vnpay';
export type PaymentStatus = 'unpaid' | 'paid' | 'refunded';

export interface OrderDetail {
  id: string;
  orderId: string;
  productId?: string | null;
  productName: string;
  productImage?: string | null;
  unitPrice: number | string;
  quantity: number;
  totalPrice: number | string;
}

export interface Order {
  id: string;
  orderCode: string;
  customerId: string;
  customer?: Customer;
  userId?: string | null;
  couponId?: string | null;
  coupon?: Coupon | null;
  status: OrderStatus;
  paymentMethod: PaymentMethod;
  paymentStatus: PaymentStatus;
  subtotal: number | string;
  discountAmount: number | string;
  shippingFee: number | string;
  totalAmount: number | string;
  shippingName: string;
  shippingPhone: string;
  shippingAddress: string;
  note?: string | null;
  shipperId?: string | null;
  deliveryProofUrl?: string | null;
  deliveredAt?: string | null;
  orderDetails: OrderDetail[];
  createdAt: string;
  updatedAt: string;
}

export type ComplaintStatus = 'open' | 'in_progress' | 'resolved' | 'rejected';

export interface Complaint {
  id: string;
  userId: string;
  user?: User;
  orderId?: string | null;
  order?: Order | null;
  subject: string;
  content: string;
  evidenceUrls: string[];
  status: ComplaintStatus;
  handledById?: string | null;
  handledBy?: User | null;
  staffReply?: string | null;
  repliedAt?: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface OrderStats {
  totalRevenue: number;
  totalOrders: number;
  pendingOrders: number;
  totalProducts: number;
  totalCustomers: number;
}

export interface PaginatedResponse<T> {
  items: T[];
  page: number;
  limit: number;
  total: number;
  hasMore: boolean;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  user: User;
}

export interface ChatUserSummary {
  id: string;
  username: string;
  displayName: string;
  avatarUrl?: string | null;
  role: UserRole;
}

export interface ChatConversation {
  id: string;
  buyerId: string;
  sellerId: string;
  shopId?: string | null;
  productId?: string | null;
  lastMessageText?: string | null;
  lastMessageAt?: string | null;
  createdAt: string;
  updatedAt: string;
  unreadCount: number;
  buyer?: ChatUserSummary | null;
  seller?: ChatUserSummary | null;
  shop?: {
    id: string;
    name: string;
    slug: string;
    logoUrl?: string | null;
    ratingAvg: number;
  } | null;
  product?: {
    id: string;
    name: string;
    slug: string;
    price: number | string;
    salePrice?: number | string | null;
    thumbnailUrl?: string | null;
  } | null;
}

export interface ChatMessage {
  id: string;
  conversationId: string;
  senderId: string;
  sender?: ChatUserSummary | null;
  content: string;
  productId?: string | null;
  isRead: boolean;
  createdAt: string;
}

export interface AssistantProductCard {
  id: string;
  slug: string;
  name: string;
  price: number;
  salePrice: number | null;
  thumbnailUrl: string | null;
  ratingAvg: number;
  stock: number;
}

/** Thao tác trợ lý đề xuất; chỉ chạy khi khách bấm nút xác nhận */
export type AssistantAction = (
  | {
      type: 'add_to_cart';
      label: string;
      product: AssistantProductCard;
      quantity: number;
    }
  | { type: 'apply_coupon'; label: string; code: string }
  | { type: 'cancel_order'; label: string; orderId: string; orderCode: string }
  | {
      type: 'create_complaint';
      label: string;
      orderId: string | null;
      orderCode: string | null;
      subject: string;
      content: string;
    }
  | {
      type: 'contact_seller';
      label: string;
      productId: string | null;
      shopId: string | null;
      message: string;
    }
) & { state?: 'done' };

export interface AssistantChatMessage {
  role: 'user' | 'model';
  text: string;
  products?: AssistantProductCard[];
  actions?: AssistantAction[];
}
