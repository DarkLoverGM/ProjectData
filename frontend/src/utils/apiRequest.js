// Dùng chung cho các lớp bọc fetch() (deviceId.js, captchaGate.js)
export const API_URL = process.env.REACT_APP_API_URL || "";

export function urlOf(input) {
  if (typeof input === "string") return input;
  if (input instanceof URL) return input.href;
  return input?.url || "";
}

export const isApiUrl = (url) => (API_URL ? url.startsWith(API_URL) : url.startsWith("/api/"));
