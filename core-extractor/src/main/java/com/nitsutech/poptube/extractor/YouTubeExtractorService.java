package com.nitsutech.poptube.extractor;

import com.nitsutech.poptube.model.MediaItem;
import com.nitsutech.poptube.model.PlaybackInfo;
import com.nitsutech.poptube.model.StreamVariant;
import com.nitsutech.poptube.model.SubtitleTrack;
import com.nitsutech.poptube.model.VideoChapter;

import org.schabi.newpipe.extractor.Image;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.MediaFormat;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.kiosk.KioskInfo;
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler;
import org.schabi.newpipe.extractor.search.SearchInfo;
import org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.DeliveryMethod;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.StreamSegment;
import org.schabi.newpipe.extractor.stream.StreamType;
import org.schabi.newpipe.extractor.stream.SubtitlesStream;
import org.schabi.newpipe.extractor.stream.VideoStream;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Facade over NewPipeExtractor for YouTube stream extraction, search, and trending fallback feeds.
 */
public class YouTubeExtractorService {

    private static final Pattern VIDEO_ID_PATTERN =
            Pattern.compile("(?:v=|youtu\\.be/|/shorts/|/embed/)([A-Za-z0-9_-]{11})");

    private final AndroidVrStreamFallback vrFallback = new AndroidVrStreamFallback();

    public PlaybackInfo extractPlaybackInfo(String videoIdOrUrl) throws Exception {
        ExtractorInitializer.ensureInitialized();
        String url = normalizeWatchUrl(videoIdOrUrl);
        String videoId = extractVideoId(url);
        try {
            StreamInfo info = StreamInfo.getInfo(ServiceList.YouTube, url);

            PlaybackInfo result = new PlaybackInfo();
            result.setVideoId(extractVideoId(info.getUrl()));
            result.setTitle(info.getName());
            result.setChannelName(info.getUploaderName());
            result.setChannelId(info.getUploaderUrl());
            result.setChannelAvatarUrl(pickBestImageUrl(info.getUploaderAvatars()));
            result.setThumbnailUrl(pickBestImageUrl(info.getThumbnails()));
            result.setDurationSeconds(info.getDuration());
            result.setViewCount(info.getViewCount());
            result.setLikeCount(info.getLikeCount());
            result.setDescription(info.getDescription() != null ? info.getDescription().content() : "");
            result.setLive(info.getStreamType() == StreamType.LIVE_STREAM
                    || info.getStreamType() == StreamType.AUDIO_LIVE_STREAM);
            String category = info.getCategory();
            String uploader = info.getUploaderName();
            boolean isMusicCat = "Music".equalsIgnoreCase(category)
                    || (uploader != null && uploader.endsWith(" - Topic"));
            result.setMusicContent(isMusicCat);
            result.setHlsUrl(info.getHlsUrl());
            result.setDashMpdUrl(info.getDashMpdUrl());

            result.setMuxedStreams(mapVideoStreams(info.getVideoStreams(), false));
            result.setVideoOnlyStreams(mapVideoStreams(info.getVideoOnlyStreams(), true));
            result.setAudioStreams(mapAudioStreams(info.getAudioStreams()));
            result.setSubtitles(mapSubtitles(info.getSubtitles()));
            result.setChapters(mapChapters(info.getStreamSegments()));
            result.setRelatedItems(mapInfoItems(info.getRelatedItems()));

            boolean hasPlayable = !result.getVideoOnlyStreams().isEmpty()
                    || !result.getMuxedStreams().isEmpty()
                    || (result.getHlsUrl() != null && !result.getHlsUrl().isEmpty());
            if (hasPlayable) {
                return result;
            }
        } catch (Exception primaryError) {
            if (videoId.length() != 11) {
                throw primaryError;
            }
        }
        return vrFallback.fetchPlaybackInfo(videoId);
    }

    public PlaybackInfo extractPlaybackInfoVrFallback(String videoId) throws Exception {
        return vrFallback.fetchPlaybackInfo(videoId);
    }

    public List<MediaItem> searchVideos(String query) throws Exception {
        ExtractorInitializer.ensureInitialized();
        SearchQueryHandler handler = ServiceList.YouTube.getSearchQHFactory().fromQuery(query);
        SearchInfo info = SearchInfo.getInfo(ServiceList.YouTube, handler);
        return mapInfoItems(info.getRelatedItems());
    }

    public List<MediaItem> fetchTrendingVideos() throws Exception {
        ExtractorInitializer.ensureInitialized();
        KioskInfo kiosk = KioskInfo.getInfo(ServiceList.YouTube.getKioskList().getDefaultKioskExtractor());
        return mapStreamItems(kiosk.getRelatedItems());
    }

    private static List<StreamVariant> mapVideoStreams(List<VideoStream> source, boolean videoOnly) {
        List<StreamVariant> out = new ArrayList<>();
        if (source == null) {
            return out;
        }
        for (VideoStream vs : source) {
            if (vs == null || vs.getDeliveryMethod() != DeliveryMethod.PROGRESSIVE_HTTP) {
                continue;
            }
            String content = vs.getContent();
            if (content == null || !content.startsWith("http")) {
                continue;
            }
            StreamVariant v = new StreamVariant();
            v.setUrl(content);
            MediaFormat format = vs.getFormat();
            v.setMimeType(format != null ? format.getMimeType() : "video/mp4");
            v.setCodec(simplifyCodec(vs.getCodec()));
            v.setResolution(vs.getResolution());
            v.setHeight(vs.getHeight() > 0 ? vs.getHeight() : parseHeight(vs.getResolution()));
            v.setFps(vs.getFps());
            v.setBitrate(vs.getBitrate());
            v.setVideoOnly(videoOnly || vs.isVideoOnly());
            v.setMuxed(!v.isVideoOnly());
            v.setItag(vs.getItag());
            out.add(v);
        }
        return out;
    }

    private static List<StreamVariant> mapAudioStreams(List<AudioStream> source) {
        List<StreamVariant> out = new ArrayList<>();
        if (source == null) {
            return out;
        }
        for (AudioStream as : source) {
            if (as == null || as.getDeliveryMethod() != DeliveryMethod.PROGRESSIVE_HTTP) {
                continue;
            }
            String content = as.getContent();
            if (content == null || !content.startsWith("http")) {
                continue;
            }
            StreamVariant v = new StreamVariant();
            v.setUrl(content);
            MediaFormat format = as.getFormat();
            v.setMimeType(format != null ? format.getMimeType() : "audio/mp4");
            v.setCodec(simplifyCodec(as.getCodec()));
            v.setBitrate(as.getAverageBitrate() > 0 ? as.getAverageBitrate() : as.getBitrate());
            v.setAudioOnly(true);
            v.setItag(as.getItag());
            if (as.getAudioLocale() != null) {
                v.setLanguageCode(as.getAudioLocale().getLanguage());
            }
            String trackName = as.getAudioTrackName();
            if (trackName != null && !trackName.isEmpty()) {
                v.setLanguage(trackName);
            } else if (as.getAudioLocale() != null) {
                v.setLanguage(as.getAudioLocale().getDisplayName());
            }
            if (as.getAudioTrackId() != null) {
                v.setAudioTrackId(as.getAudioTrackId());
            }
            boolean isOrig = (as.getAudioTrackType() != null
                    && as.getAudioTrackType().name().equalsIgnoreCase("ORIGINAL"))
                    || (trackName != null && trackName.toLowerCase().contains("original"))
                    || as.getAudioTrackId() == null;
            v.setAudioOriginal(isOrig);
            out.add(v);
        }
        return out;
    }

    private static List<SubtitleTrack> mapSubtitles(List<SubtitlesStream> source) {
        List<SubtitleTrack> out = new ArrayList<>();
        if (source == null) {
            return out;
        }
        for (SubtitlesStream ss : source) {
            String content = ss.getContent();
            if (content == null || !content.startsWith("http")) {
                continue;
            }
            MediaFormat format = ss.getFormat();
            String mime = format != null ? format.getMimeType() : "text/vtt";
            out.add(new SubtitleTrack(
                    content,
                    ss.getLanguageTag(),
                    ss.getDisplayLanguageName(),
                    mime,
                    ss.isAutoGenerated()
            ));
        }
        return out;
    }

    private static List<VideoChapter> mapChapters(List<StreamSegment> source) {
        List<VideoChapter> out = new ArrayList<>();
        if (source == null) {
            return out;
        }
        for (StreamSegment seg : source) {
            out.add(new VideoChapter(
                    seg.getTitle(),
                    seg.getStartTimeSeconds() * 1000L,
                    seg.getPreviewUrl()
            ));
        }
        return out;
    }

    private static List<MediaItem> mapInfoItems(List<InfoItem> items) {
        List<MediaItem> out = new ArrayList<>();
        if (items == null) {
            return out;
        }
        for (InfoItem item : items) {
            if (item instanceof StreamInfoItem) {
                out.add(mapStreamInfoItem((StreamInfoItem) item));
            }
        }
        return out;
    }

    private static List<MediaItem> mapStreamItems(List<StreamInfoItem> items) {
        List<MediaItem> out = new ArrayList<>();
        if (items == null) {
            return out;
        }
        for (StreamInfoItem item : items) {
            out.add(mapStreamInfoItem(item));
        }
        return out;
    }

    private static MediaItem mapStreamInfoItem(StreamInfoItem item) {
        MediaItem media = new MediaItem();
        media.setVideoId(extractVideoId(item.getUrl()));
        media.setTitle(item.getName());
        media.setChannelName(item.getUploaderName());
        media.setChannelId(item.getUploaderUrl());
        media.setChannelAvatarUrl(pickBestImageUrl(item.getUploaderAvatars()));
        media.setThumbnailUrl(pickBestImageUrl(item.getThumbnails()));
        media.setDurationSeconds(item.getDuration());
        media.setDurationText(formatDuration(item.getDuration()));
        media.setViewCountText(formatViewCount(item.getViewCount()));
        media.setPublishedTimeText(item.getTextualUploadDate());
        media.setLive(item.getStreamType() == StreamType.LIVE_STREAM);
        media.setShortForm(item.isShortFormContent());
        return media;
    }

    public static String normalizeWatchUrl(String videoIdOrUrl) {
        if (videoIdOrUrl == null) {
            return "";
        }
        if (videoIdOrUrl.startsWith("http://") || videoIdOrUrl.startsWith("https://")) {
            return videoIdOrUrl;
        }
        return "https://www.youtube.com/watch?v=" + videoIdOrUrl;
    }

    public static String extractVideoId(String url) {
        if (url == null) {
            return "";
        }
        Matcher matcher = VIDEO_ID_PATTERN.matcher(url);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return url;
    }

    private static String pickBestImageUrl(List<Image> images) {
        if (images == null || images.isEmpty()) {
            return "";
        }
        Image best = images.get(0);
        for (Image img : images) {
            if (img.getWidth() > best.getWidth()) {
                best = img;
            }
        }
        return best.getUrl() != null ? best.getUrl() : "";
    }

    private static String simplifyCodec(String raw) {
        if (raw == null) {
            return "";
        }
        String lower = raw.toLowerCase();
        if (lower.startsWith("av01")) {
            return "av1";
        }
        if (lower.startsWith("vp9") || lower.startsWith("vp09")) {
            return "vp9";
        }
        if (lower.startsWith("avc1")) {
            return "h264";
        }
        if (lower.startsWith("mp4a")) {
            return "aac";
        }
        if (lower.contains("opus")) {
            return "opus";
        }
        return raw;
    }

    private static int parseHeight(String resolution) {
        if (resolution == null || resolution.isEmpty()) {
            return 0;
        }
        String digits = resolution.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) {
            return 0;
        }
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    public static String formatDuration(long seconds) {
        if (seconds <= 0) {
            return "";
        }
        long hrs = seconds / 3600;
        long mins = (seconds % 3600) / 60;
        long secs = seconds % 60;
        if (hrs > 0) {
            return String.format("%d:%02d:%02d", hrs, mins, secs);
        }
        return String.format("%d:%02d", mins, secs);
    }

    public static String formatViewCount(long views) {
        if (views < 0) {
            return "";
        }
        if (views >= 1_000_000_000L) {
            return String.format("%.1fB views", views / 1_000_000_000.0);
        }
        if (views >= 1_000_000L) {
            return String.format("%.1fM views", views / 1_000_000.0);
        }
        if (views >= 1_000L) {
            return String.format("%.1fK views", views / 1_000.0);
        }
        return views + " views";
    }
}
