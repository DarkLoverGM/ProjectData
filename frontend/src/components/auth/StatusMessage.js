// Thông báo dưới form auth. status: { type: "error" | "success", text } | null
export default function StatusMessage({ status, className = "mt-3" }) {
  if (!status?.text) return null;
  return (
    <p
      className={`${className} rounded-lg border p-3 text-sm ${
        status.type === "error"
          ? "border-red-400/30 bg-red-500/10 text-red-700 dark-mode:text-red-200"
          : "border-emerald-400/30 bg-emerald-500/10 text-emerald-700 dark-mode:text-emerald-200"
      }`}
    >
      {status.text}
    </p>
  );
}
