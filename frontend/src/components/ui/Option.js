import React, { useState, useEffect, useRef } from "react";
import { useNavigate } from "react-router-dom";
import "../../App.css";

const API_URL = process.env.REACT_APP_API_URL || "";

function Dropdown({
  title,
  items,
  links = [],
  styleOverride,
  isGrid,
  triggerType = "hover",
  variant,
  NewAction,

}) {
  const [isOpen, setIsOpen] = useState(false);
  const navigate = useNavigate();
  const menuRef = useRef(null);
  const itemCount = items.length;

  const handleChangeName = () => navigate("/change");

  const handleLogout = async () => {
    try {
      const res = await fetch(`${API_URL}/api/user/logout`, {
        method: "POST",
        credentials: "include",
      });

      if (res.ok) {
        window.location.assign("/login");
      } else {
        alert("Đăng xuất thất bại");
      }
    } catch (err) {
      console.error("Logout error:", err);
    }
  };

  const actionMap = {
    "Change Info": handleChangeName,
    "Logout": handleLogout,
    ...NewAction,
  };
  const handleToggle = () => {
    if (triggerType === "click") setIsOpen((prev) => !prev);
  };

  const handleMouseEnter = () => {
    if (triggerType === "hover") setIsOpen(true);
  };
  const handleMouseLeave = () => {
    if (triggerType === "hover") setIsOpen(false);
  };

  useEffect(() => {
    if (triggerType !== "click") return;
    const handleClickOutside = (e) => {
      if (menuRef.current && !menuRef.current.contains(e.target)) {
        setIsOpen(false);
      }
    };
    document.addEventListener("mousedown", handleClickOutside);
    return () => document.removeEventListener("mousedown", handleClickOutside);
  }, [triggerType]);

  return (
    <div
      className="relative max-sm:mt-[2px] max-sm:max-md:mt-[6px] lg:my-0"
      ref={menuRef}
      onMouseEnter={handleMouseEnter}
      onMouseLeave={handleMouseLeave}
      style={{ ...styleOverride, "--item-count": itemCount }}
    >
      <button
        onClick={handleToggle}
        aria-expanded={isOpen}
        name="option"
        className="h-8 w-8 cursor-pointer rounded-full border-0 bg-transparent text-center text-fg-2 transition hover:bg-fg/10 hover:text-fg"
      >
        {title}
      </button>

      <ul
        /* Bám theo mép nút (không dùng top cố định) để menu không đè lên nút, bấm lại nút là đóng được */
        className={`absolute ${
          variant === "More" || variant === "ML" ? "top-full mt-1" : "bottom-full mb-1"
        }
          right-1 z-[999] w-max overflow-hidden rounded-lg border border-fg/10 bg-surface-2 p-2 shadow-2xl shadow-black/40
        transition-all duration-150 ease-in-out
        ${isOpen ? "opacity-100 translate-y-0 visible" : "opacity-0 -translate-y-2 invisible"}
        ${isGrid ? "grid grid-cols-3 gap-2" : "flex flex-col"}`}
      >
        {items.map((item, index) => (
          <li key={index}>
              <button
                onClick={(e) => {
                  e.preventDefault();
                  e.stopPropagation();
                  setIsOpen(false);
                  (actionMap[item] || (() => navigate(links[index])))();
                }}
                className="w-full cursor-pointer rounded-md bg-transparent px-3 py-2 text-center text-sm text-fg transition hover:bg-red-500 hover:text-white"
              >
                {item}
              </button>
          </li>
        ))}
      </ul>
    </div>
  );
}

export default Dropdown;
