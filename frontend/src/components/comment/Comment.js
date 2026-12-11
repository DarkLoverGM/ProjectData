import { useEffect, useRef, useState } from "react";
import { useParams } from "react-router-dom";
import { useDispatch, useSelector } from "react-redux";
import { useForm, Controller } from "react-hook-form";
import {
  showSuccess,
  clearSuccess,
  showMenu,
  clearMenu
} from "../../store/notificationSlice";
import Dropdown from "../ui/Option";
import DD from "../ui/SelectValue";
import Modal from "../ui/Modal";
import UserAvatar from "../user/UserAvatar";
import { joinRoom, onRealtime } from "../../utils/realtime";

const API_URL = process.env.REACT_APP_API_URL || "";
const APP_URL = process.env.REACT_APP_URL || window.location.origin;
const APP = (() => {
  try {
    return new URL(APP_URL);
  } catch {
    return new URL(window.location.origin);
  }
})();
const APP_HOST = APP.hostname;
const APP_PORT = APP.port;
const APP_PROTOCOL = APP.protocol;

/* "vừa xong" / "5 phút trước" / ngày đầy đủ nếu quá 1 tuần */
function timeAgo(value) {
  const date = new Date(value);
  if (isNaN(date)) return "";

  const seconds = Math.floor((Date.now() - date.getTime()) / 1000);
  if (seconds < 60) return "vừa xong";

  const minutes = Math.floor(seconds / 60);
  if (minutes < 60) return `${minutes} phút trước`;

  const hours = Math.floor(minutes / 60);
  if (hours < 24) return `${hours} giờ trước`;

  const days = Math.floor(hours / 24);
  if (days < 7) return `${days} ngày trước`;

  return date.toLocaleDateString("vi-VN");
}

/**
 * Một dòng bình luận — dùng chung cho cả bình luận gốc lẫn phản hồi.
 * Khai báo NGOÀI CommentSection để React không unmount lại mỗi lần render
 * (nếu không, ô nhập phản hồi sẽ mất focus khi đang gõ).
 */
function CommentRow({ c, isReply, currentUser, renderComment, onReply, onReport, onReact }) {
  const isMine = currentUser && c.userId === currentUser.id;
  const liked = c.userReaction === "like";
  const disliked = c.userReaction === "dislike";
  const reactBtn =
    "flex items-center gap-1 rounded px-1.5 py-0.5 text-[11px] font-semibold transition disabled:cursor-not-allowed disabled:opacity-60";

  return (
    <div
      className={`group flex items-start gap-2.5 rounded-lg p-2 transition-colors ${
        c.superThanks
          ? "border border-pink-400/40 bg-gradient-to-r from-pink-500/15 to-amber-500/10 hover:from-pink-500/20"
          : "hover:bg-fg/[0.05]"
      }`}
    >
      <UserAvatar
        src={c.avatar}
        name={c.username}
        size={isReply ? "h-6 w-6" : "h-8 w-8"}
        text={isReply ? "text-[10px]" : "text-xs"}
      />

      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-x-2 gap-y-0.5">
          <span className={`font-semibold text-fg ${isReply ? "text-xs" : "text-[13px]"}`}>
            {c.username || "Người dùng ẩn"}
          </span>
          {c.memberTier && (
            <span
              title={`Hội viên kênh · ${c.memberTier}`}
              className="inline-flex items-center gap-1 rounded-full border border-amber-400/40 bg-amber-500/15 px-1.5 py-0.5 text-[10px] font-semibold text-amber-700 dark-mode:text-amber-300"
            >
              <i className="fa-solid fa-crown text-[9px]"></i>
              {c.memberTier}
            </span>
          )}
          {c.superThanks > 0 && (
            <span className="inline-flex items-center gap-1 rounded-full bg-pink-500 px-2 py-0.5 text-[10px] font-bold text-white shadow-sm shadow-pink-500/30">
              <i className="fa-solid fa-heart text-[9px]"></i>
              {Number(c.superThanks).toLocaleString("vi-VN")}đ
            </span>
          )}
          {isMine && (
            <span className="rounded-full bg-red-500/15 px-1.5 py-0.5 text-[10px] font-semibold text-red-600 dark-mode:text-red-300">
              Bạn
            </span>
          )}
          <span
            className="text-[11px] text-fg-4"
            title={new Date(c.createdAt).toLocaleString("vi-VN")}
          >
            {timeAgo(c.createdAt)}
          </span>
        </div>

        <div
          className={`mt-0.5 whitespace-pre-wrap break-words leading-relaxed text-fg-2 ${
            isReply ? "text-xs" : "text-[13px]"
          }`}
        >
          {renderComment(c.text)}
        </div>

        <div className="mt-1 flex items-center gap-1">
          <button
            type="button"
            disabled={!currentUser}
            onClick={() => onReact(c, liked ? "unlike" : "like")}
            title={currentUser ? (liked ? "Bỏ thích" : "Thích") : "Đăng nhập để thích"}
            className={`${reactBtn} ${
              liked ? "text-blue-400 hover:bg-blue-500/10" : "text-fg-4 hover:bg-fg/10 hover:text-fg-2"
            }`}
          >
            <i className={`${liked ? "fa-solid" : "fa-regular"} fa-thumbs-up`}></i>
            {c.like > 0 && <span>{c.like}</span>}
          </button>
          <button
            type="button"
            disabled={!currentUser}
            onClick={() => onReact(c, disliked ? "undislike" : "dislike")}
            title={currentUser ? (disliked ? "Bỏ không thích" : "Không thích") : "Đăng nhập để không thích"}
            className={`${reactBtn} ${
              disliked ? "text-red-400 hover:bg-red-500/10" : "text-fg-4 hover:bg-fg/10 hover:text-fg-2"
            }`}
          >
            <i className={`${disliked ? "fa-solid" : "fa-regular"} fa-thumbs-down`}></i>
            {c.dislike > 0 && <span>{c.dislike}</span>}
          </button>
          {currentUser && (
            <button
              type="button"
              onClick={() => onReply(c)}
              className="rounded px-1.5 py-0.5 text-[11px] font-semibold text-fg-4 transition hover:bg-fg/10 hover:text-fg-2"
            >
              Trả lời
            </button>
          )}
        </div>
      </div>

      {!isMine && (
        <div className="flex-shrink-0 opacity-40 transition-opacity group-hover:opacity-100">
          <Dropdown
            title={<i className="fa-solid fa-ellipsis-vertical"></i>}
            items={["Report"]}
            triggerType="click"
            variant={"More"}
            NewAction={{ Report: () => onReport(c) }}
            styleOverride={{ width: "20px", margin: "0" }}
          />
        </div>
      )}
    </div>
  );
}

/* Thêm 1 bình luận/phản hồi vào cây (2 tầng). Đã có id đó thì bỏ qua:
   cùng 1 bình luận có thể tới 2 lần (phản hồi REST của mình + tin WebSocket). */
function insertComment(list, comment) {
  if (!comment?.id) return list;
  if (!comment.parentId) {
    if (list.some((c) => c.id === comment.id)) return list;
    return [...list, { replies: [], ...comment }];
  }
  // parentId server trả về đã là id bình luận GỐC
  return list.map((root) =>
    root.id === comment.parentId && !(root.replies || []).some((r) => r.id === comment.id)
      ? { ...root, replies: [...(root.replies || []), comment] }
      : root
  );
}

function removeComment(list, commentId) {
  return list
    .filter((root) => root.id !== commentId)
    .map((root) =>
      (root.replies || []).some((r) => r.id === commentId)
        ? { ...root, replies: root.replies.filter((r) => r.id !== commentId) }
        : root
    );
}

export default function CommentSection( { onClickTime } ) {
  const dispatch = useDispatch();
  const { menu, success } = useSelector((state) => state.notifications);
  const { id } = useParams();
  const [comments, setComments] = useState([]);
  const [loading, setLoading] = useState(true);
  const [currentUser, setCurrentUser] = useState(null);
  const [selectedComment, setSelectedComment] = useState(null);
  // Tầng 2: id các bình luận gốc đang mở phần hồi + ô nhập trả lời đang bật
  const [openThreads, setOpenThreads] = useState([]);
  const [replyingTo, setReplyingTo] = useState(null); // { rootId, targetId, username }

  // 3 form: bình luận mới, trả lời, báo cáo. Lỗi từ server gán vào errors qua setError
  const commentForm = useForm({ defaultValues: { text: "" } });
  const replyForm = useForm({ defaultValues: { text: "" } });
  const reportForm = useForm({ defaultValues: { reason: null, detail: "" } });
  const text = commentForm.watch("text");
  const replyText = replyForm.watch("text");
  const submitting = commentForm.formState.isSubmitting;
  const replySubmitting = replyForm.formState.isSubmitting;
  const reportLoading = reportForm.formState.isSubmitting;
  const err = commentForm.formState.errors.text?.message;
  const replyErr = replyForm.formState.errors.text?.message;
  const { errors: reportErrors } = reportForm.formState;
  const reportErr = reportErrors.reason?.message || reportErrors.detail?.message || reportErrors.root?.server?.message;
  // Video đang mở: bỏ kết quả fetch trả về muộn của video trước
  const videoIdRef = useRef(id);
  videoIdRef.current = id;
  const fetchUserInfo = async () => {
    try {
      const res = await fetch(`${API_URL}/api/user/userinfo`, {
        credentials: "include",
      });
      if (res.ok) {
        const data = await res.json();
        setCurrentUser(data);
      } else {
        setCurrentUser(null);
      }
    } catch (err) {
      console.error("Error fetching user info:", err);
      setCurrentUser(null);
    }
  };
  const fetchComments = async () => {
    if (!id) return;
    const videoId = id;
    try {
      // Gửi cookie để server trả kèm userReaction của mình trên từng bình luận
      const res = await fetch(`${API_URL}/api/videos/comments/${videoId}`, {
        credentials: "include",
      });
      const data = await res.json();
      if (videoIdRef.current !== videoId) return;
      if (Array.isArray(data.comments)) {
        setComments(data.comments);
      } else if (Array.isArray(data)) {
        setComments(data);
      } else {
        setComments([]);
      }
    } catch (err) {
      console.error("Error fetching comments:", err);
      if (videoIdRef.current === videoId) setComments([]);
    } finally {
      if (videoIdRef.current === videoId) setLoading(false);
    }
  };
  function isAllowedLink(link) {
    try {
        const url = new URL(link);

        if (
            url.hostname === APP_HOST &&
            url.port === APP_PORT &&
            url.protocol === APP_PROTOCOL
        ) return true;

        return false;
    } catch {
        return false;
    }
}
function renderComment(text) {
    const regex =
        /(https?:\/\/[^\s]+|\b[0-5]?\d:[0-5]\d\b)/g;

    return String(text ?? "").split(regex).map((part, index) => {

        // Timestamp
        if (/^[0-5]?\d:[0-5]\d$/.test(part)) {

            const [m, s] = part.split(":").map(Number);

            return (
                <button
                    key={index}
                    type="button"
                    onClick={() => onClickTime(m * 60 + s)}
                    className="rounded px-1 font-medium text-blue-400 transition hover:bg-blue-500/10 hover:text-blue-600 dark-mode:hover:text-blue-300"
                >
                    {part}
                </button>
            );
        }

        // Link
        if (isAllowedLink(part)) {
            const label = part.split("/")[4];

            return (
              <a
                key={index}
                href={part}
                target="_blank"
                rel="noopener noreferrer"
                className="my-0.5 inline-flex max-w-full items-center gap-1.5 rounded-md border border-fg/10 bg-fg/[0.08] px-2 py-1 align-middle text-blue-600 dark-mode:text-blue-300 transition hover:border-blue-400/40 hover:bg-fg/[0.12]"
              >
                  <img className="h-4 w-4 flex-shrink-0" src="/logo192.png" alt="" />
                  <span className="truncate text-xs">
                    {label ? decodeURIComponent(label.replaceAll("%20", " ")) : part}
                  </span>
              </a>
            );
        }

        // Text thường
        return <span key={index}>{part}</span>;
    });
}
  useEffect(() => {
    fetchUserInfo();
  }, []);

  // Tải 1 lần, sau đó nhận cập nhật qua WebSocket (phòng video:<id>) thay vì gọi lại API định kỳ
  useEffect(() => {
    if (!id) return;
    setLoading(true);
    setComments([]);
    fetchComments();

    const leave = joinRoom(`video:${id}`);
    const off = onRealtime((msg) => {
      // Mất kết nối một lúc thì có thể đã lỡ sự kiện -> tải lại 1 lần
      if (msg.type === "realtime:reconnected") {
        fetchComments();
        return;
      }
      if (String(msg.videoId) !== String(id)) return;

      if (msg.type === "comment:new") {
        setComments((prev) => insertComment(prev, msg.comment));
      } else if (msg.type === "comment:reaction") {
        // Chỉ cập nhật số đếm, giữ nguyên userReaction của mình
        patchComment(msg.commentId, { like: msg.like, dislike: msg.dislike });
      } else if (msg.type === "comment:deleted") {
        setComments((prev) => removeComment(prev, msg.commentId));
      }
    });

    return () => {
      off();
      leave();
    };
    // fetchComments/patchComment chỉ dùng setState + id nên không cần làm dependency
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id]);

  const handleSubmit = async ({ text }) => {
    const setErr = (message) => commentForm.setError("text", { message });
    try {
      const res = await fetch(`${API_URL}/api/videos/comments/${id}`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        credentials: "include",
        body: JSON.stringify({ text }),
      });

      if (!res.ok) {
        setErr("Bạn cần đăng nhập để bình luận.");
        return;
      }

      const newComment = await res.json();
      if (newComment && newComment.id) {
        setComments((prev) => insertComment(prev, newComment));
      } else {
        fetchComments();
      }
      commentForm.reset();
    } catch (err) {
      console.error("Error submitting comment:", err);
      setErr("Không gửi được bình luận. Vui lòng thử lại.");
    }
  };

  const toggleThread = (rootId) => {
    setOpenThreads((prev) =>
      prev.includes(rootId) ? prev.filter((x) => x !== rootId) : [...prev, rootId]
    );
  };

  /* Bấm "Trả lời" — dù bấm ở gốc hay ở một phản hồi thì ô nhập
     vẫn hiện dưới cùng một luồng, vì server ghim mọi phản hồi về gốc. */
  const startReply = (rootId, target) => {
    setReplyingTo({ rootId, targetId: target.id, username: target.username });
    // Trả lời một phản hồi thì tự chèn @tên cho biết đang nói với ai
    replyForm.reset({ text: target.id === rootId ? "" : `@${target.username} ` });
    setOpenThreads((prev) => (prev.includes(rootId) ? prev : [...prev, rootId]));
  };

  const cancelReply = () => {
    setReplyingTo(null);
    replyForm.reset({ text: "" });
  };

  const handleReplySubmit = async ({ text: replyText }) => {
    if (!replyingTo) return;
    const setReplyErr = (message) => replyForm.setError("text", { message });

    try {
      const res = await fetch(`${API_URL}/api/videos/comments/${id}`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        credentials: "include",
        body: JSON.stringify({ text: replyText, parentId: replyingTo.targetId }),
      });

      if (!res.ok) {
        setReplyErr("Không gửi được phản hồi. Vui lòng thử lại.");
        return;
      }

      const newReply = await res.json();
      if (newReply && newReply.id && newReply.parentId) {
        setComments((prev) => insertComment(prev, newReply));
      } else {
        fetchComments();
      }
      cancelReply();
    } catch (err) {
      console.error("Error submitting reply:", err);
      setReplyErr("Lỗi mạng. Vui lòng thử lại.");
    }
  };

  const openReport = (comment) => {
    setSelectedComment(comment);
    reportForm.reset();
    dispatch(showMenu());
    document.body.style.overflow = "hidden";
  };

  const closeReportModal = () => {
    document.body.style.overflow = '';
    dispatch(clearMenu());
    reportForm.reset();
    setSelectedComment(null);
  };

  const Reported = async ({ reason, detail }) => {
  const setReportErr = (message) => reportForm.setError("root.server", { message });

  if (!selectedComment) {
    setReportErr("Không có bình luận nào được chọn.");
    return;
  }

  try {
    const res = await fetch(`${API_URL}/api/videos/blockComment/${selectedComment.id}/${id}`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      credentials: "include",
      body: JSON.stringify({
        commentId: selectedComment.id,
        commentText: selectedComment.text,
        reason,
        detail,
      }),
    });

    const data = await res.json();

    if (!res.ok) {
      setReportErr(data.message || "Gửi báo cáo thất bại. Vui lòng thử lại.");
      return;
    }
    dispatch(
      showSuccess(
        "We have a report of you. We will checking and reply as soon as possible"
      )
    );
    reportForm.reset();
    setSelectedComment(null);
    dispatch(clearMenu());

  } catch (err) {
    setReportErr(err.message || "Lỗi mạng. Vui lòng thử lại.");
  }
};

  /* Gán lại like/dislike/userReaction cho đúng bình luận (gốc hoặc phản hồi) */
  const patchComment = (commentId, patch) =>
    setComments((prev) =>
      prev.map((root) =>
        root.id === commentId
          ? { ...root, ...patch }
          : {
              ...root,
              replies: (root.replies || []).map((r) => (r.id === commentId ? { ...r, ...patch } : r)),
            }
      )
    );

  const handleReact = async (comment, action) => {
    if (!currentUser) return;
    try {
      const res = await fetch(`${API_URL}/api/videos/comments/${comment.id}/reaction/${action}`, {
        method: "POST",
        credentials: "include",
      });
      if (!res.ok) return;
      const data = await res.json();
      patchComment(comment.id, {
        like: data.like,
        dislike: data.dislike,
        userReaction: data.userReaction,
      });
    } catch (err) {
      console.error("Error reacting to comment:", err);
    }
  };

  const totalComments = comments.reduce(
    (sum, c) => sum + 1 + (c.replies ? c.replies.length : 0),
    0
  );

  return (
    <div className="flex h-[437px] flex-col p-4 max-md:h-[400px]">
      {/* Tiêu đề + số lượng */}
      <div className="flex items-center gap-2 border-b border-fg/10 pb-3">
        <i className="fa-regular fa-comment-dots text-red-400"></i>
        <h2 className="text-base font-bold tracking-wide text-fg">Bình luận</h2>
        {!loading && (
          <span className="rounded-full bg-fg/10 px-2 py-0.5 text-[11px] font-semibold text-fg-2">
            {totalComments}
          </span>
        )}
      </div>

      {/* Ô nhập bình luận */}
      {currentUser ? (
        <form onSubmit={commentForm.handleSubmit(handleSubmit)} className="flex items-start gap-2 py-3">
          <UserAvatar src={currentUser.avatar} name={currentUser.username} />
          <div className="min-w-0 flex-1">
            <div className="flex items-center gap-2 rounded-full border border-fg/10 bg-fg/[0.06] py-1 pl-4 pr-1 transition focus-within:border-red-400/50 focus-within:bg-fg/[0.09]">
              <input
                type="text"
                {...commentForm.register("text", {
                  validate: (v) => !!v.trim() || "Bình luận không được để trống.",
                })}
                placeholder="Viết bình luận..."
                className="min-w-0 flex-1 bg-transparent py-1 text-sm text-fg outline-none placeholder:text-fg-4"
              />
              <button
                type="submit"
                disabled={submitting || !text.trim()}
                title="Gửi bình luận"
                className="flex h-8 w-8 flex-shrink-0 items-center justify-center rounded-full bg-red-500 text-white shadow-lg shadow-red-500/20 transition hover:bg-red-600 disabled:cursor-not-allowed disabled:bg-fg/10 disabled:text-fg-4 disabled:shadow-none"
              >
                {submitting ? (
                  <i className="fa-solid fa-circle-notch animate-spin text-xs"></i>
                ) : (
                  <i className="fa-solid fa-paper-plane text-xs"></i>
                )}
              </button>
            </div>

            {err && (
              <p className="mt-1.5 flex items-center gap-1 pl-1 text-xs text-red-400">
                <i className="fa-solid fa-circle-exclamation text-[10px]"></i>
                {err}
              </p>
            )}
          </div>
        </form>
      ) : (
        <p className="my-3 flex items-center gap-2 rounded-lg border border-fg/10 bg-fg/[0.04] px-3 py-2.5 text-xs text-fg-3">
          <i className="fa-solid fa-lock text-[11px] text-fg-4"></i>
          Vui lòng đăng nhập để bình luận.
        </p>
      )}

      {/* Danh sách bình luận — vùng cuộn duy nhất */}
      {loading ? (
        <div className="flex-1 space-y-3 overflow-hidden pt-1">
          {[0, 1, 2].map((i) => (
            <div key={i} className="flex animate-pulse items-start gap-2.5">
              <div className="h-8 w-8 flex-shrink-0 rounded-full bg-fg/10"></div>
              <div className="flex-1 space-y-2 pt-1">
                <div className="h-2.5 w-24 rounded bg-fg/10"></div>
                <div className="h-2.5 w-full rounded bg-fg/[0.07]"></div>
                <div className="h-2.5 w-2/3 rounded bg-fg/[0.07]"></div>
              </div>
            </div>
          ))}
        </div>
      ) : comments.length === 0 ? (
        <div className="flex flex-1 flex-col items-center justify-center gap-2 text-center">
          <i className="fa-regular fa-comments text-3xl text-fg-4"></i>
          <p className="text-sm text-fg-3">Chưa có bình luận nào</p>
          <p className="text-xs text-fg-4">Hãy là người đầu tiên chia sẻ cảm nghĩ</p>
        </div>
      ) : (
        <ul className="-mr-1 flex-1 space-y-0.5 overflow-y-auto pr-1">
          {comments.map((c) => {
            const replies = c.replies || [];
            const isOpen = openThreads.includes(c.id);
            const isReplyingHere = replyingTo && replyingTo.rootId === c.id;

            return (
              <li key={c.id}>
                {/* Tầng 1 — bình luận gốc */}
                <CommentRow
                  c={c}
                  currentUser={currentUser}
                  renderComment={renderComment}
                  onReply={(target) => startReply(c.id, target)}
                  onReport={openReport}
                  onReact={handleReact}
                />

                {/* Nút bật/tắt luồng phản hồi */}
                {replies.length > 0 && (
                  <button
                    type="button"
                    onClick={() => toggleThread(c.id)}
                    className="ml-11 flex items-center gap-1.5 rounded-full px-2 py-1 text-[11px] font-semibold text-blue-400 transition hover:bg-blue-500/10 hover:text-blue-600 dark-mode:hover:text-blue-300"
                  >
                    <i
                      className={`fa-solid fa-caret-down text-[10px] transition-transform ${
                        isOpen ? "rotate-180" : ""
                      }`}
                    ></i>
                    {replies.length} phản hồi
                  </button>
                )}

                {/* Tầng 2 — danh sách phản hồi */}
                {isOpen && replies.length > 0 && (
                  <ul className="ml-[22px] space-y-0.5 border-l border-fg/10 pl-2">
                    {replies.map((r) => (
                      <li key={r.id}>
                        <CommentRow
                          c={r}
                          isReply
                          currentUser={currentUser}
                          renderComment={renderComment}
                          onReply={(target) => startReply(c.id, target)}
                          onReport={openReport}
                          onReact={handleReact}
                        />
                      </li>
                    ))}
                  </ul>
                )}

                {/* Ô nhập phản hồi, luôn nằm cuối luồng */}
                {isReplyingHere && currentUser && (
                  <form
                    onSubmit={replyForm.handleSubmit(handleReplySubmit)}
                    className="ml-[22px] flex items-start gap-2 border-l border-fg/10 py-2 pl-2"
                  >
                    <UserAvatar
                      src={currentUser.avatar}
                      name={currentUser.username}
                      size="h-6 w-6"
                      text="text-[10px]"
                    />
                    <div className="min-w-0 flex-1">
                      <div className="flex items-center gap-1.5 rounded-full border border-fg/10 bg-fg/[0.06] py-0.5 pl-3 pr-0.5 transition focus-within:border-red-400/50 focus-within:bg-fg/[0.09]">
                        <input
                          type="text"
                          autoFocus
                          {...replyForm.register("text", {
                            validate: (v) => !!v.trim() || "Phản hồi không được để trống.",
                          })}
                          onKeyDown={(e) => {
                            if (e.key === "Escape") cancelReply();
                          }}
                          placeholder={`Trả lời ${replyingTo.username || ""}...`}
                          className="min-w-0 flex-1 bg-transparent py-1 text-xs text-fg outline-none placeholder:text-fg-4"
                        />
                        <button
                          type="button"
                          onClick={cancelReply}
                          title="Huỷ"
                          className="flex h-6 w-6 flex-shrink-0 items-center justify-center rounded-full text-fg-4 transition hover:bg-fg/10 hover:text-fg-2"
                        >
                          <i className="fa-solid fa-xmark text-[11px]"></i>
                        </button>
                        <button
                          type="submit"
                          disabled={replySubmitting || !replyText.trim()}
                          title="Gửi phản hồi"
                          className="flex h-6 w-6 flex-shrink-0 items-center justify-center rounded-full bg-red-500 text-white transition hover:bg-red-600 disabled:cursor-not-allowed disabled:bg-fg/10 disabled:text-fg-4"
                        >
                          {replySubmitting ? (
                            <i className="fa-solid fa-circle-notch animate-spin text-[10px]"></i>
                          ) : (
                            <i className="fa-solid fa-paper-plane text-[10px]"></i>
                          )}
                        </button>
                      </div>

                      {replyErr && (
                        <p className="mt-1 flex items-center gap-1 pl-1 text-[11px] text-red-400">
                          <i className="fa-solid fa-circle-exclamation text-[9px]"></i>
                          {replyErr}
                        </p>
                      )}
                    </div>
                  </form>
                )}
              </li>
            );
          })}
        </ul>
      )}
      {menu && (
        <Modal
          modal={true}
          onClose={closeReportModal}
          header="Report Comment"
          body={
            <form onSubmit={reportForm.handleSubmit(Reported)} className="flex flex-col gap-2 text-left">
              {selectedComment && (
                <div className="flex items-start gap-2.5 rounded-lg border-l-2 border-red-400/60 bg-fg/[0.06] p-3 text-sm">
                  <UserAvatar
                    src={selectedComment.avatar}
                    name={selectedComment.username}
                    size="h-7 w-7"
                    text="text-[11px]"
                  />
                  <div className="min-w-0">
                    <p className="font-semibold text-fg">
                      {selectedComment.username}
                    </p>
                    <p className="mt-1 break-words italic text-fg-3">
                      “{selectedComment.text}”
                    </p>
                  </div>
                </div>
              )}

              <label className="mt-2 text-sm font-semibold text-fg-2">Lý do báo cáo</label>
              <Controller
                name="reason"
                control={reportForm.control}
                rules={{ required: "Vui lòng chọn lý do báo cáo." }}
                render={({ field }) => (
                  <DD
                    options={[
                      { label: "Spam", value: "spam" },
                      { label: "Nội dung phản cảm", value: "inappropriate" },
                      {
                        label: "Xúc phạm hoặc công kích cá nhân",
                        value: "insult or personal attack",
                      },
                      { label: "Lừa đảo", value: "scam" },
                    ]}
                    placeholder="Chọn lý do"
                    onSelect={field.onChange}
                  />
                )}
              />

              <textarea
                className="h-28 w-full resize-none rounded-lg border border-fg/10 bg-fg/[0.06] p-3 text-sm text-fg outline-none transition placeholder:text-fg-4 focus:border-red-400/60 focus:bg-fg/[0.09]"
                placeholder="Mô tả chi tiết..."
                {...reportForm.register("detail", {
                  validate: (v) => v.trim().length >= 5 || "Vui lòng mô tả chi tiết (ít nhất 5 ký tự).",
                })}
              ></textarea>

              {reportErr && (
                <p className="flex items-center gap-1 text-sm text-red-400">
                  <i className="fa-solid fa-circle-exclamation text-[11px]"></i>
                  {reportErr}
                </p>
              )}

              <button
                type="submit"
                disabled={reportLoading}
                className="mt-1 flex items-center justify-center gap-2 rounded-full bg-red-500 px-5 py-2.5 text-sm font-semibold text-white shadow-lg shadow-red-500/20 transition hover:bg-red-600 disabled:cursor-not-allowed disabled:opacity-60"
              >
                {reportLoading && (
                  <i className="fa-solid fa-circle-notch animate-spin text-xs"></i>
                )}
                { reportLoading ? "Sending...":"Gửi báo cáo"}
              </button>
            </form>
          }
        />
      )}
      {success && (
        <Modal
          modal={true}
          onClose={() => {dispatch(clearSuccess());document.body.style.overflow = ''}}
          header={success}
          overlayAction={() => {dispatch(clearSuccess());document.body.style.overflow = ''}}
        />
      )}
    </div>
  );
}
