// MongoDB luu thang Date cua JS (kieu BSON Date, luon la UTC ben trong),
// nen khong con can doi sang chuoi 'YYYY-MM-DD HH:MM:SS' theo gio local nhu thoi MySQL.
// Frontend nhan ve chuoi ISO (vd. 2026-10-12T08:30:00.000Z) va new Date(...) van doc dung.

/** Thoi diem hien tai + so phut (dung cho han OTP, ma xac minh...) */
function dateAfterMinutes(minutes, from = Date.now()) {
    return new Date(from + minutes * 60 * 1000);
}

module.exports = { dateAfterMinutes };
