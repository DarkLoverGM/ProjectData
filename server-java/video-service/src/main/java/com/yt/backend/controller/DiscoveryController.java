package com.yt.backend.controller;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.yt.backend.auth.AuthUser;
import com.yt.backend.common.ApiException;
import com.yt.backend.dto.video.GroupedVideos;
import com.yt.backend.dto.video.TagCount;
import com.yt.backend.dto.video.TagDto;
import com.yt.backend.dto.video.VideoDto;
import com.yt.backend.entity.Tag;
import com.yt.backend.internal.InternalEventClient;
import com.yt.backend.service.TagService;
import com.yt.backend.service.VideoService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Tim kiem va tag: /api/search (controllers/SearchController.js), /api/tag/* (controllers/TagController.js) */
@RestController
@RequestMapping("/api")
public class DiscoveryController {

    /** Ket qua tim kiem: { success, main, short } */
    public record SearchResponse(boolean success, List<VideoDto> main, @JsonProperty("short") List<VideoDto> shorts) {}

    public record SuggestResponse(boolean success, List<VideoService.SearchSuggestion> suggestions) {}

    public record TagsResponse(List<TagCount> tags) {}

    /** Video gan 1 tag: { tag: { name, slug }, main, short } */
    public record TagVideosResponse(TagDto tag, List<VideoDto> main, @JsonProperty("short") List<VideoDto> shorts) {}

    private final TagService tagService;
    private final VideoService videoService;
    private final InternalEventClient events;

    public DiscoveryController(TagService tagService, VideoService videoService, InternalEventClient events) {
        this.tagService = tagService;
        this.videoService = videoService;
        this.events = events;
    }

    /** GET /api/search?q=<tu khoa|random> (trang ket qua: pages/SearchResult.js) */
    @GetMapping("/search")
    public SearchResponse search(@AuthenticationPrincipal AuthUser user, @RequestParam(required = false) String q) {
        GroupedVideos data = videoService.searchVideos(q);
        // An video cua nguoi da bi chan (doc qua auth-user-service Internal API)
        if (user != null) {
            List<String> blocked = events.fetchBlockedUserIds(user.id());
            data = data.withoutUploaders(blocked);
        }
        return new SearchResponse(true, data.main(), data.shorts());
    }

    /** GET /api/search/suggest?q=...&limit=6 — goi y fuzzy search realtime */
    @GetMapping("/search/suggest")
    public SuggestResponse searchSuggest(@RequestParam(required = false) String q,
                                         @RequestParam(required = false, defaultValue = "6") int limit) {
        return new SuggestResponse(true, videoService.suggestSearch(q, limit));
    }

    /** Tag duoc dung nhieu nhat */
    @GetMapping("/tag")
    public TagsResponse popular(@RequestParam(required = false) String limit) {
        return new TagsResponse(tagService.getPopularTags(TagService.toLimit(limit, 20, 50)));
    }

    /** Goi y khi dang go tag luc upload */
    @GetMapping("/tag/suggest")
    public TagsResponse suggest(@RequestParam(required = false) String q, @RequestParam(required = false) String limit) {
        return new TagsResponse(tagService.suggestTags(q == null ? "" : q, TagService.toLimit(limit, 8, 20)));
    }

    /** Video gan tag nay, tach main / short */
    @GetMapping("/tag/{slug}")
    public TagVideosResponse byTag(@PathVariable String slug) {
        Tag tag = tagService.getTagBySlug(slug);
        if (tag == null) throw ApiException.notFound("Tag không tồn tại");
        GroupedVideos videos = videoService.getVideosByTag(tag.getId());
        return new TagVideosResponse(new TagDto(tag.getName(), tag.getSlug()), videos.main(), videos.shorts());
    }
}
