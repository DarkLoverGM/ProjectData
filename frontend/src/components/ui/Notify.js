import React from "react";
import { useNavigate } from "react-router-dom";

// Thông báo có `link` (vd. video bị chặn -> /studio?video=...) thì bấm vào sẽ mở trang đó
const Notify = ({ noti = [], onMarkRead, onNavigate }) => {
  const navigate = useNavigate();
  const list = Array.isArray(noti) ? noti : [];

  const open = (item) => {
    if (onMarkRead && Number(item.is_read) === 0) onMarkRead(item.id);
    if (item.link) {
      onNavigate && onNavigate();
      navigate(item.link);
    }
  };

  return (
    <div className="w-full h-full max-h-[360px] bg-surface-2 border border-fg/10 rounded-xl shadow-2xl overflow-hidden flex flex-col text-fg">
      <div className="flex items-center justify-between px-3 py-2.5 border-b border-fg/10 bg-fg/[0.04] backdrop-blur-md">
        <h4 className="font-semibold text-sm flex items-center gap-2 text-fg">
          <i className="fa-solid fa-bell text-blue-400"></i> Thông báo
        </h4>
        <span className="text-xs text-fg-3 bg-fg/10 px-2 py-0.5 rounded-full">
          {list.length}
        </span>
      </div>

      <div className="flex-1 overflow-y-auto divide-y divide-fg/10 max-h-[300px]">
        {list.length === 0 ? (
          <div className="p-6 text-center text-fg-3 text-xs flex flex-col items-center justify-center gap-2">
            <i className="fa-regular fa-bell-slash text-3xl text-fg-4"></i>
            <span>Không có thông báo nào</span>
          </div>
        ) : (
          list.map((item, index) => {
            const isRead = Number(item.is_read) === 1;
            const formattedDate = item.created_at
              ? new Date(item.created_at).toLocaleDateString("vi-VN")
              : "";

            return (
              <div
                key={item.id || index}
                className={`p-3 flex items-start gap-3 hover:bg-fg/[0.06] transition cursor-pointer ${
                  !isRead ? "bg-blue-500/10" : "bg-transparent"
                }`}
                onClick={() => open(item)}
                title={item.link ? "Mở chi tiết" : !isRead ? "Nhấp để đánh dấu đã đọc" : ""}
              >
                <div className="w-8 h-8 rounded-full bg-blue-600/30 flex items-center justify-center flex-shrink-0 text-blue-400 mt-0.5 overflow-hidden border border-blue-500/20">
                  {item.avatar ? (
                    <img
                      src={item.avatar}
                      alt={item.username || "User"}
                      className="w-full h-full object-cover"
                      onError={(e) => {
                        e.currentTarget.style.display = "none";
                      }}
                    />
                  ) : (
                    <i className="fa-solid fa-bell text-xs"></i>
                  )}
                </div>
                <div className="flex-1 min-w-0">
                  <div className="flex items-center justify-between gap-1">
                    <p className={`text-xs font-semibold truncate ${!isRead ? "text-blue-600 dark-mode:text-blue-300" : "text-fg-2"}`}>
                      {item.title || "Thông báo"}
                    </p>
                    <span className="text-[10px] text-fg-3 flex-shrink-0">{formattedDate}</span>
                  </div>
                  <p className="text-xs text-fg-2 mt-0.5 leading-relaxed break-words">{item.content}</p>
                  {item.link && (
                    <p className="text-[11px] text-red-600 dark-mode:text-red-300 mt-1 font-medium">
                      Mở trong Studio <i className="fa-solid fa-arrow-right text-[9px]"></i>
                    </p>
                  )}
                  {item.username && (
                    <p className="text-[10px] text-fg-3 mt-1 flex items-center gap-1">
                      <i className="fa-regular fa-user text-[9px]"></i> {item.username}
                    </p>
                  )}
                </div>
                {!isRead && (
                  <span className="w-2 h-2 rounded-full bg-blue-400 flex-shrink-0 mt-1.5 animate-pulse" />
                )}
              </div>
            );
          })
        )}
      </div>
    </div>
  );
};

export default Notify;