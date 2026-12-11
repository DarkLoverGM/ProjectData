package com.yt.backend.mapper;

import com.yt.backend.dto.admin.AppealDto;
import com.yt.backend.dto.admin.ModerationDto;
import com.yt.backend.dto.studio.VideoMessageDto;
import com.yt.backend.dto.video.TagDto;
import com.yt.backend.dto.video.VideoDto;
import com.yt.backend.entity.Video;
import com.yt.backend.entity.VideoMessage;
import com.yt.backend.internal.InternalEventClient;

import java.util.List;

/**
 * Chuyen entity cua video-service sang DTO trong module contracts.
 * DTO dung chung khong biet gi ve entity; chi service so huu du lieu moi biet cach map.
 */
public final class VideoDtoMapper {

    private VideoDtoMapper() {}

    private static String text(String s) {
        return s == null ? "" : s;
    }

    /**
     * @param uploader nguoi dang (null -> ten / avatar rong)
     * @param like     so like (danh sach khong dem -> 0)
     */
    public static VideoDto toDto(Video v, InternalEventClient.UserSummary uploader, long like, long dislike,
                                 List<TagDto> tags) {
        // Video chi danh cho hoi vien: khong lo link file / HLS, VideoController.watch tu gan lai khi nguoi xem co quyen
        String src = v.isMembersOnly() ? "" : text(v.getSrc());
        String hlsUrl = v.isMembersOnly() ? "" : text(v.getHlsUrl());
        List<String> hlsQualities = v.isMembersOnly() || v.getHlsQualities() == null ? List.of() : v.getHlsQualities();
        return new VideoDto(
                v.getId(),
                new VideoDto.Info(text(v.getTitle()), text(v.getSlug()), text(v.getSubtitle()), v.getSpeciallist(),
                        text(v.getDescription()), v.getUploadAt()),
                new VideoDto.Media(src, text(v.getThumbnail()), hlsUrl, hlsQualities),
                new VideoDto.Uploader(v.getUserId(), uploader == null ? "" : text(uploader.username()),
                        uploader == null ? "" : text(uploader.avatar())),
                new VideoDto.Stats(like, dislike, v.getView() == null ? 0 : v.getView()),
                tags == null ? List.of() : tags,
                v.getVideoGroup() == null || v.getVideoGroup().isEmpty() ? Video.GROUP_MAIN : v.getVideoGroup(),
                v.getStatus(),
                v.isMembersOnly(),
                v.visibilityOrDefault());
    }

    public static ModerationDto toDto(Video.Moderation m) {
        return m == null ? null : new ModerationDto(m.getState(), m.getRules(), m.getNote(), m.getAtTime(), m.getBy(),
                m.getByName(), m.getAt());
    }

    public static AppealDto toDto(Video.Appeal a) {
        return a == null ? null : new AppealDto(a.getPending(), a.getAt());
    }

    public static VideoMessageDto toDto(VideoMessage m) {
        return new VideoMessageDto(m.getId(), m.getVideoId(), m.getRole(), m.getSenderId(), m.getSenderName(),
                m.getContent(), m.getCreatedAt());
    }
}
