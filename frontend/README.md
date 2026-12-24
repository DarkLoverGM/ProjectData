# Social Network Frontend

Giao diện mạng xã hội hiện đại được xây dựng hoàn chỉnh theo toàn bộ REST API và WebSocket Socket.IO của Backend NestJS.

## 🚀 Công nghệ sử dụng

- **Framework**: Next.js 16 (App Router) & React 19
- **State Management**: Zustand (Auth, Chat & Realtime State, Notifications)
- **Data Fetching & Server Cache**: TanStack Query (React Query v5)
- **Styling & UI**: Tailwind CSS v4 & Shadcn UI Design System
- **Icons**: Lucide React
- **Animations**: Framer Motion (Page transitions, Reaction bar spring effects, Modals & Dropdowns)
- **Realtime**: Socket.IO Client (Trực tuyến, Tin nhắn, Bình luận, Thông báo tức thì)
- **HTTP Client**: Axios (với interceptors tự động đính kèm Token và cơ chế Refresh Token Rotation)
- **Toast Notifications**: Sonner
- **Containerization**: Docker & Docker Compose (Multi-stage build tối ưu)

## 📁 Cấu trúc dự án

```
frontend/
├── app/
│   ├── page.tsx                     # Bảng tin chính (Feed & Khám phá tab)
│   ├── explore/page.tsx             # Khám phá các bài viết nổi bật 7 ngày
│   ├── messages/page.tsx            # Nhắn tin 1-1 và Nhóm chat Realtime
│   ├── notifications/page.tsx       # Lịch sử thông báo & đánh dấu đã đọc
│   ├── search/page.tsx              # Tìm kiếm Fuzzy (tiếng Việt không dấu)
│   ├── profile/[idOrUsername]/      # Trang cá nhân, Followers/Following, bài viết
│   ├── settings/page.tsx            # Đổi mật khẩu & thu hồi phiên đăng nhập
│   ├── login/page.tsx               # Đăng nhập
│   └── register/page.tsx            # Đăng ký tài khoản mới
├── components/
│   ├── ui/                          # Button, Input, Textarea, Avatar, Badge, Modal, Tabs, Dropdown...
│   ├── layout/                      # Header, Sidebar, RightSidebar, MobileNav, AppLayout
│   ├── posts/                       # PostCard, CreatePostCard, ReactionPicker, PostMediaGrid, ShareModal
│   ├── comments/                    # CommentSection, CommentItem (hỗ trợ replies lồng nhau)
│   ├── chat/                        # ChatWindow, MessageBubble, CreateDirectModal, CreateGroupModal
│   ├── profile/                     # EditProfileModal, FollowersModal
│   └── providers/                   # Providers (TanStack Query, AuthSync, Toaster)
├── lib/
│   ├── api.ts                       # Axios client có Refresh Token rotation queue
│   ├── socket.ts                    # Socket.IO client singleton kết nối realtime
│   ├── types.ts                     # TypeScript interfaces khớp 100% với Backend
│   └── utils.ts                     # Utility functions (cn, formatTimeAgo, Reaction meta...)
├── store/
│   ├── useAuthStore.ts              # Quản lý phiên đăng nhập & User
│   ├── useChatStore.ts              # Quản lý hội thoại đang mở, danh sách online, typing
│   └── useNotificationStore.ts      # Quản lý số lượng thông báo chưa đọc
├── Dockerfile                       # Multi-stage production build
└── .dockerignore
```

## 🛠️ Hướng dẫn khởi chạy

### Cách 1: Chạy trực tiếp với Node.js / NPM

1. Tạo file cấu hình môi trường `.env.local`:
   ```bash
   cp .env.example .env.local
   ```
   Mặc định:
   ```env
   NEXT_PUBLIC_API_URL=http://localhost:3000/api
   NEXT_PUBLIC_SOCKET_URL=http://localhost:3000
   ```

2. Cài đặt dependencies (nếu chưa cài):
   ```bash
   npm install
   ```

3. Chạy môi trường phát triển:
   ```bash
   npm run dev
   ```
   Mở trình duyệt tại [http://localhost:3001](http://localhost:3001) hoặc [http://localhost:3000](http://localhost:3000) (nếu backend chạy cổng 3000, frontend có thể chạy tại 3001).

4. Build bản Production:
   ```bash
   npm run build
   npm run start
   ```

### Cách 2: Chạy toàn bộ hệ thống bằng Docker Compose

Từ thư mục gốc dự án:
```bash
docker compose up --build -d
```
Docker sẽ khởi chạy tự động:
- **PostgreSQL 17** tại cổng `5432`
- **Backend NestJS** tại cổng `3000` (Swagger: `http://localhost:3000/docs`)
- **Frontend Next.js** tại cổng `3001` (`http://localhost:3001`)
