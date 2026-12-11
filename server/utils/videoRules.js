// Tiêu chuẩn cộng đồng dùng khi duyệt video (trang admin hiện thành checklist,
// Studio của người đăng hiện tên tiêu chuẩn bị vi phạm)
const VIDEO_RULES = [
    { id: 'violence', label: 'Bạo lực, máu me', hint: 'Cảnh đánh nhau, gây thương tích, ngược đãi người/động vật' },
    { id: 'sexual', label: 'Khiêu dâm, khoả thân', hint: 'Nội dung tình dục, khoả thân, gợi dục với trẻ vị thành niên' },
    { id: 'hate', label: 'Thù ghét, phân biệt đối xử', hint: 'Công kích theo sắc tộc, tôn giáo, giới tính, khuyết tật...' },
    { id: 'harassment', label: 'Quấy rối, xâm phạm riêng tư', hint: 'Bắt nạt, lộ thông tin cá nhân, quay lén' },
    { id: 'dangerous', label: 'Hành vi nguy hiểm', hint: 'Hướng dẫn tự hại, chất cấm, thử thách nguy hiểm' },
    { id: 'spam', label: 'Spam, lừa đảo', hint: 'Câu view, link lừa đảo, tiêu đề/thumbnail sai sự thật' },
    { id: 'copyright', label: 'Vi phạm bản quyền', hint: 'Đăng lại phim, nhạc, video của người khác khi không có quyền' },
    { id: 'misinformation', label: 'Thông tin sai lệch', hint: 'Tin giả gây hại về y tế, thiên tai, bầu cử...' },
    { id: 'other', label: 'Khác', hint: 'Ghi rõ trong phần ghi chú' },
];
const RULE_IDS = new Set(VIDEO_RULES.map((r) => r.id));
const ruleLabel = (id) => VIDEO_RULES.find((r) => r.id === id)?.label || id;

module.exports = { VIDEO_RULES, RULE_IDS, ruleLabel };
