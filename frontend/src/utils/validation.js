// Rule react-hook-form dùng chung cho các form có email / mật khẩu

export const emailRules = {
  required: "Vui lòng nhập email",
  pattern: { value: /^[^\s@]+@[^\s@]+\.[^\s@]+$/, message: "Email không hợp lệ" },
};

export const required = (message) => ({
  validate: (v) => !!String(v ?? "").trim() || message,
});

// Ô "nhập lại mật khẩu": so với giá trị của ô `field` trong cùng form
export const matches = (field, message) => ({
  validate: (v, values) => v === values[field] || message,
});
