const ws = require('ws');

/*
 * "Phòng" trên WebSocket: client gửi { type: 'join', room } / { type: 'leave', room },
 * controller gọi broadcast(room, payload) để đẩy sự kiện tới mọi người trong phòng.
 * Hiện dùng cho bình luận: phòng `video:<videoId>`.
 */
const rooms = new Map(); // room -> Set<socket>
const ROOM_PATTERN = /^video:[\w-]{1,64}$/;
const MAX_ROOMS_PER_SOCKET = 20;

const videoRoom = (videoId) => `video:${videoId}`;

function join(socket, room) {
    if (!ROOM_PATTERN.test(room)) return;
    if (socket.rooms.has(room) || socket.rooms.size >= MAX_ROOMS_PER_SOCKET) return;
    if (!rooms.has(room)) rooms.set(room, new Set());
    rooms.get(room).add(socket);
    socket.rooms.add(room);
}

function leave(socket, room) {
    const members = rooms.get(room);
    if (members) {
        members.delete(socket);
        if (members.size === 0) rooms.delete(room);
    }
    socket.rooms.delete(room);
}

/** Gọi trong wss.on('connection') để socket có danh sách phòng và tự rời phòng khi đóng */
function register(socket) {
    socket.rooms = new Set();
    socket.on('close', () => [...socket.rooms].forEach((room) => leave(socket, room)));
}

/** Xử lý tin nhắn join/leave. Trả true nếu đã xử lý (để handler chung bỏ qua) */
function handleMessage(socket, msg) {
    if (msg?.type === 'join') {
        join(socket, String(msg.room || ''));
        return true;
    }
    if (msg?.type === 'leave') {
        leave(socket, String(msg.room || ''));
        return true;
    }
    return false;
}

function broadcast(room, payload) {
    const members = rooms.get(room);
    if (!members) return;
    const data = JSON.stringify(payload);
    members.forEach((socket) => {
        if (socket.readyState === ws.OPEN) socket.send(data);
    });
}

/** Lượt xem / like / dislike mới của 1 video cho người đang xem video đó */
function broadcastVideoStats(video) {
    if (!video?.id) return;
    broadcast(videoRoom(video.id), {
        type: 'video:stats',
        videoId: video.id,
        view: Number(video.stats?.view) || 0,
        like: Number(video.stats?.like) || 0,
        dislike: Number(video.stats?.dislike) || 0,
    });
}

module.exports = { register, handleMessage, broadcast, broadcastVideoStats, videoRoom };
