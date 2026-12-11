package com.yt.backend.dto.video;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * Video dang long nhau ma frontend dang dung (VideoCard, Watch, Shorts...):
 * { id, info: {...}, media: { src, thumb, hlsUrl, hlsQualities }, uploader: { user_id, name, avatar }, stats: {...}, tags, video_group, status, membersOnly, visibility }
 */
public record VideoDto(String id, Info info, Media media, Uploader uploader, Stats stats, List<TagDto> tags,
                       @JsonProperty("video_group") String videoGroup, Integer status, boolean membersOnly,
                       String visibility) {

    /** speciallist: moc OP/ED { op?: {start, end}, ep?: {start, end} }, video khong co thi null */
    public record Info(String title, String slug, String subtitle, Map<String, Object> speciallist,
                       String description, Date uploadedAt) {}

    public record Media(String src, String thumb, String hlsUrl, List<String> hlsQualities) {}

    public record Uploader(@JsonProperty("user_id") String userId, String name, String avatar) {}

    public record Stats(long like, long dislike, long view) {}

    /** Trang thai video dang hien (dong bo voi Video.VISIBLE ben video-service) */
    public static final int STATUS_VISIBLE = 1;

    /** Gia tri visibility "private" (dong bo voi Video.PRIVATE ben video-service) */
    public static final String PRIVATE = "private";

    private static String text(String s) {
        return s == null ? "" : s;
    }

    /** Ban sao co link file (hoi vien / chu kenh xem video chi danh cho hoi vien) */
    public VideoDto withSrc(String src) {
        return withMedia(src, media.hlsUrl(), media.hlsQualities());
    }

    public VideoDto withMedia(String src, String hlsUrl, List<String> hlsQualities) {
        return new VideoDto(id, info,
                new Media(text(src), media.thumb(), text(hlsUrl), hlsQualities == null ? List.of() : hlsQualities),
                uploader, stats, tags, videoGroup, status, membersOnly, visibility);
    }

    public boolean isPrivate() {
        return PRIVATE.equals(visibility);
    }

    public String uploaderId() {
        return uploader == null ? null : uploader.userId();
    }
}
