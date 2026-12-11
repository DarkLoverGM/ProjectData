import React from "react";
import Tooltip from "../ui/TooltipUpdate";

/**
 * Khối liên hệ dùng chung cho modal Contact ở header và menu trái.
 * Trước đây mỗi nơi tự viết một bản, kích thước và bo góc lệch nhau.
 */
const LINKS = [
  {
    href: "https://fb.com",
    label: "DarkLoverGM",
    icon: "fa-brands fa-facebook",
    hover: "hover:bg-[#1877f2] hover:border-[#1877f2] hover:text-white",
  },
  {
    href: "https://gmail.com",
    label: "DarkLoverGM",
    icon: "fa-brands fa-google",
    hover: "hover:bg-[#ea4335] hover:border-[#ea4335] hover:text-white",
  },
  {
    href: "https://x.com",
    label: "@DarkLoverGM",
    icon: "fa-brands fa-twitter",
    hover: "hover:bg-fg hover:text-app hover:border-fg",
  },
];

export default function ContactLinks() {
  return (
    <div className="mt-3 flex items-center justify-center gap-3">
      {LINKS.map((link) => (
        <Tooltip key={link.href} text={link.label} position="top">
          <a
            href={link.href}
            target="_blank"
            rel="noreferrer"
            aria-label={link.label}
            className={`flex h-11 w-11 items-center justify-center rounded-full border border-fg/10 bg-fg/[0.08] text-lg text-fg transition ${link.hover}`}
          >
            <i className={link.icon}></i>
          </a>
        </Tooltip>
      ))}
    </div>
  );
}
