import { io, Socket } from 'socket.io-client';
import { useAuthStore } from '@/store/useAuthStore';

const SOCKET_URL =
  process.env.NEXT_PUBLIC_SOCKET_URL ||
  process.env.NEXT_PUBLIC_API_URL?.replace(/\/api$/, '') ||
  'http://localhost:3000';

let socket: Socket | null = null;
let lastToken: string | null = null;

export function getSocket(): Socket {
  const token = useAuthStore.getState().accessToken;

  // Nếu token thay đổi (đăng nhập / đăng xuất), tạo lại kết nối để cập nhật room
  if (socket && lastToken !== token) {
    socket.disconnect();
    socket = null;
  }

  if (!socket) {
    lastToken = token;
    socket = io(SOCKET_URL, {
      auth: token ? { token } : undefined,
      transports: ['websocket', 'polling'],
      autoConnect: true,
    });
  }

  return socket;
}

export function disconnectSocket() {
  if (socket) {
    socket.disconnect();
    socket = null;
    lastToken = null;
  }
}
