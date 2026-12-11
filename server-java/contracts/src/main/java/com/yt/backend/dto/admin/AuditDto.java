package com.yt.backend.dto.admin;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Date;
import java.util.Map;

/** 1 dong nhat ky admin. detail: du lieu tuy thao tac (vd. { status: 0 }, { rules, note }) */
public record AuditDto(String id, @JsonProperty("admin_id") String adminId, @JsonProperty("admin_name") String adminName,
                       String action, @JsonProperty("target_type") String targetType,
                       @JsonProperty("target_id") String targetId, @JsonProperty("target_label") String targetLabel,
                       Map<String, Object> detail, String ip, @JsonProperty("created_at") Date createdAt) {

}
