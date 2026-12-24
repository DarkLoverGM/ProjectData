package vn.shopnova.product.common;

import jakarta.validation.groups.Default;

/** Nhóm validation cho POST (trường bắt buộc); PATCH chỉ chạy nhóm Default. */
public interface OnCreate extends Default {}
