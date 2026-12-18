package com.nitsutech.poptube.innertube;

import com.nitsutech.poptube.model.MediaItem;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Builds an adaptive, zero-hardcoding personal interest profile directly from
 * YouTube watch history, likes (tags, topicCategories, categoryId), searches, and subscriptions.
 */
final class HomePersonalizationEngine {

    private static final Pattern PATTERN_URL = Pattern.compile("https?://\\S+");
    private static final Pattern PATTERN_NON_WORD = Pattern.compile("[^\\p{L}\\p{N}\\s'-]");
    private static final Pattern PATTERN_NON_KEY = Pattern.compile("[^\\p{L}\\p{N}\\s]");
    private static final Pattern PATTERN_SPACES = Pattern.compile("\\s+");
    private static final Pattern PATTERN_DIGITS = Pattern.compile("^\\d+$");

    static final class VideoSignal {
        final MediaItem item;
        final String categoryId;
        final List<String> tags;
        final List<String> topicUrls;

        VideoSignal(MediaItem item, String categoryId, List<String> tags, List<String> topicUrls) {
            this.item = item;
            this.categoryId = categoryId != null ? categoryId : "";
            this.tags = tags != null ? tags : Collections.emptyList();
            this.topicUrls = topicUrls != null ? topicUrls : Collections.emptyList();
        }
    }

    static final class ChannelSignal {
        final String channelId;
        final String channelName;
        String avatarUrl;
        double weight;
        boolean subscribed;

        ChannelSignal(String channelId, String channelName, String avatarUrl, double weight, boolean subscribed) {
            this.channelId = channelId != null ? channelId : "";
            this.channelName = channelName != null ? channelName : "";
            this.avatarUrl = avatarUrl != null ? avatarUrl : "";
            this.weight = weight;
            this.subscribed = subscribed;
        }
    }

    static final class TopicCluster {
        final String key;
        final String displayLabel;
        final String shelfTitle;
        final String searchQuery;
        final boolean musicTopic;
        final boolean fromStrongSignal;
        double score;
        int distinctVideos;
        final List<String> seedVideoIds = new ArrayList<>();
        final List<String> seedQueries = new ArrayList<>();
        final Set<String> relatedTerms = new LinkedHashSet<>();

        TopicCluster(String key, String displayLabel, String shelfTitle, String searchQuery, boolean musicTopic, boolean fromStrongSignal) {
            this.key = key;
            this.displayLabel = displayLabel;
            this.shelfTitle = shelfTitle;
            this.searchQuery = searchQuery;
            this.musicTopic = musicTopic;
            this.fromStrongSignal = fromStrongSignal;
        }

        void addSeed(String videoId) {
            if (videoId != null && !videoId.isEmpty() && !seedVideoIds.contains(videoId) && seedVideoIds.size() < 8) {
                seedVideoIds.add(videoId);
                distinctVideos++;
            }
        }

        void addRelatedTerm(String term) {
            if (term != null) {
                String clean = term.trim();
                if (!clean.isEmpty() && relatedTerms.size() < 6) {
                    relatedTerms.add(clean);
                }
            }
        }

        void addSeedQuery(String query) {
            if (query != null) {
                String clean = query.trim();
                if (!clean.isEmpty() && !seedQueries.contains(clean) && seedQueries.size() < 4) {
                    seedQueries.add(clean);
                }
            }
        }
    }

    // Generic platform filler & grammatical stopwords (EN + ES) so only meaningful subject terms survive
    private static final Set<String> STOP_TERMS = new HashSet<>(Arrays.asList(
            "the", "and", "for", "with", "that", "this", "from", "you", "your", "are", "was", "were",
            "have", "has", "not", "but", "all", "can", "out", "about", "what", "when", "how", "why",
            "who", "where", "into", "over", "after", "more", "most", "best", "top", "new", "full",
            "live", "official", "video", "videos", "audio", "music", "song", "songs", "shorts", "short",
            "youtube", "channel", "subscribe", "watch", "Part", "part", "episode", "ep", "hd", "4k",
            "1080p", "2020", "2021", "2022", "2023", "2024", "2025", "2026", "vs", "ft", "feat",
            "con", "para", "por", "como", "que", "los", "las", "una", "uno", "unos", "unas", "del",
            "sobre", "todo", "todos", "esta", "este", "esto", "ese", "eso", "sin", "mas", "más",
            "pero", "porque", "cuando", "donde", "quien", "muy", "hay", "ser", "ver", "vivo",
            "en vivo", "official video", "official audio", "lyric video", "music video",
            "entertainment", "lifestyle", "lifestyle (sociology)", "society", "knowledge",
            "hobby", "viral", "hidden", "thing", "things", "people", "everyone", "someone",
            "amazing", "incredible", "ultimate", "random", "make", "made", "making", "using",
            "getting", "trying", "every", "first", "last", "really", "actually", "never", "always"
    ));

    List<TopicCluster> buildTopicClusters(
            List<MediaItem> localHistory,
            List<String> searchHistory,
            List<VideoSignal> likedSignals,
            List<VideoSignal> historySignals,
            List<ChannelSignal> channels,
            int refreshSeed
    ) {
        return buildTopicClusters(localHistory, searchHistory, likedSignals, historySignals,
                channels, Collections.emptyMap(), refreshSeed);
    }

    List<TopicCluster> buildTopicClusters(
            List<MediaItem> localHistory,
            List<String> searchHistory,
            List<VideoSignal> likedSignals,
            List<VideoSignal> historySignals,
            List<ChannelSignal> channels,
            Map<String, String> dynamicCategoryLabels,
            int refreshSeed
    ) {
        Map<String, String> categoryLabels = dynamicCategoryLabels != null
                ? dynamicCategoryLabels : Collections.emptyMap();
        Map<String, TopicBucket> buckets = new LinkedHashMap<>();

        Map<String, VideoSignal> enrichedById = new HashMap<>();
        if (historySignals != null) {
            for (VideoSignal vs : historySignals) {
                if (vs != null && vs.item != null && vs.item.getVideoId() != null) {
                    enrichedById.put(vs.item.getVideoId(), vs);
                }
            }
        }

        // 1. Watch history (recency-weighted; enriched with Data API tags & topicCategories when signed in)
        if (localHistory != null) {
            for (int i = 0; i < localHistory.size(); i++) {
                MediaItem item = localHistory.get(i);
                if (item == null) continue;
                double recencyWeight = Math.max(1.8, 5.2 - (i * 0.16));
                VideoSignal enriched = item.getVideoId() != null ? enrichedById.get(item.getVideoId()) : null;
                if (enriched != null) {
                    ingestVideoSignal(buckets, enriched, categoryLabels, recencyWeight);
                } else {
                    String catId = item.isMusicItem() ? "10" : "";
                    ingestRawItemSignals(buckets, item, catId, Collections.emptyList(), Collections.emptyList(),
                            categoryLabels, recencyWeight);
                }
            }
        }

        // 2. Search history (explicit high-intent personal queries)
        if (searchHistory != null) {
            for (int i = 0; i < searchHistory.size(); i++) {
                String q = searchHistory.get(i);
                if (q == null) continue;
                String cleaned = normalizePhrase(q);
                if (isUsefulTopicPhrase(cleaned)) {
                    double w = Math.max(2.6, 5.0 - (i * 0.3));
                    recordCandidate(buckets, cleaned, w, null, isLikelyMusicText(cleaned), true, true);
                    for (String tok : extractKeywords(cleaned)) {
                        recordCandidate(buckets, tok, w * 0.45, null, isLikelyMusicText(tok), false, true);
                    }
                }
            }
        }

        // 3. Liked videos (deep dynamic signals: tags, topicCategories URLs, titles, channel names, categoryId)
        if (likedSignals != null) {
            for (int i = 0; i < likedSignals.size(); i++) {
                VideoSignal vs = likedSignals.get(i);
                double w = Math.max(1.4, 3.6 - (i * 0.025));
                ingestVideoSignal(buckets, vs, categoryLabels, w);
            }
        }

        // 4. Subscribed & top channels (if a creator's focus matches a recurring keyword/topic, boost it;
        //    also record distinct channel themes lightly)
        if (channels != null) {
            for (int i = 0; i < Math.min(25, channels.size()); i++) {
                ChannelSignal ch = channels.get(i);
                if (ch.channelName.isEmpty()) continue;
                double w = ch.subscribed ? 1.2 : 1.0;
                for (String phrase : extractTitlePhrases(ch.channelName)) {
                    recordCandidate(buckets, phrase, w, null, isLikelyMusicText(ch.channelName), false, false);
                }
            }
        }

        // 5. Merge similar/overlapping buckets and convert top scored dynamic topics into TopicClusters
        List<TopicBucket> merged = mergeSimilarBuckets(new ArrayList<>(buckets.values()));
        merged.sort((a, b) -> {
            // Prioritize official YouTube topicCategories, uploader tags, and explicit searches over title guesses
            double strongBoostA = (a.fromStrongSignal || a.fromSearch) ? 1.65 : 1.0;
            double strongBoostB = (b.fromStrongSignal || b.fromSearch) ? 1.65 : 1.0;
            double scoreA = a.score * strongBoostA * (1.0 + Math.min(1.5, a.videoIds.size() * 0.28));
            double scoreB = b.score * strongBoostB * (1.0 + Math.min(1.5, b.videoIds.size() * 0.28));
            return Double.compare(scoreB, scoreA);
        });

        List<TopicCluster> out = new ArrayList<>();
        Set<String> seenKeys = new LinkedHashSet<>();
        for (TopicBucket b : merged) {
            if (b.videoIds.isEmpty() && !b.fromSearch && b.score < 3.0) {
                continue;
            }
            if (!b.fromStrongSignal && !b.fromSearch && b.videoIds.size() < 2) {
                continue;
            }
            String display = toTitleCaseDisplay(b.bestLabel);
            if (display.length() < 2) continue;
            String key = canonicalKey(display);
            if (!seenKeys.add(key)) continue;

            boolean isMusic = b.musicVotes > b.nonMusicVotes;
            String shelfTitle = formatShelfTitle(display, isMusic);
            String query = buildSearchQuery(display, b.relatedTerms);

            TopicCluster tc = new TopicCluster(key, display, shelfTitle, query, isMusic,
                    b.fromStrongSignal || b.fromSearch);
            tc.score = b.score;
            for (String vid : b.videoIds) {
                tc.addSeed(vid);
            }
            for (String rt : b.relatedTerms) {
                tc.addRelatedTerm(rt);
            }
            for (String sc : b.seedContexts) {
                if (!sc.equalsIgnoreCase(display)) {
                    tc.addSeedQuery(sc + " " + display);
                }
            }
            out.add(tc);
            if (out.size() >= 18) {
                break;
            }
        }

        // Rotate secondary topics on refresh while keeping the user's top 2 strongest interests up front
        if (out.size() > 3 && refreshSeed != 0) {
            List<TopicCluster> head = new ArrayList<>(out.subList(0, 2));
            List<TopicCluster> tail = new ArrayList<>(out.subList(2, out.size()));
            int shift = Math.abs(refreshSeed) % tail.size();
            Collections.rotate(tail, -shift);
            head.addAll(tail);
            out = head;
        }
        return out;
    }

    private void ingestVideoSignal(
            Map<String, TopicBucket> buckets,
            VideoSignal vs,
            Map<String, String> categoryLabels,
            double baseWeight
    ) {
        if (vs == null || vs.item == null) return;
        ingestRawItemSignals(buckets, vs.item, vs.categoryId, vs.tags, vs.topicUrls, categoryLabels, baseWeight);
    }

    private void ingestRawItemSignals(
            Map<String, TopicBucket> buckets,
            MediaItem item,
            String categoryId,
            List<String> tags,
            List<String> topicUrls,
            Map<String, String> categoryLabels,
            double baseWeight
    ) {
        String vid = item.getVideoId();
        boolean isMusicCategory = "10".equals(categoryId) || item.isMusicItem();
        boolean addedSpecific = false;

        // A. YouTube's official Wikipedia topicCategories (highest taxonomy signal!)
        String seedContext = item.getChannelName() != null ? item.getChannelName().trim() : "";
        if (topicUrls != null) {
            for (String url : topicUrls) {
                String label = parseTopicCategoryUrl(url);
                if (isUsefulTopicPhrase(label)) {
                    boolean topicMusic = isMusicCategory || isLikelyMusicText(label);
                    recordCandidate(buckets, label, baseWeight * 1.85, vid, topicMusic, false, true, seedContext);
                    addedSpecific = true;
                }
            }
        }

        // B. Uploader tags (rich, specific subject signals — prioritized above title words!)
        if (tags != null && !tags.isEmpty()) {
            int tagCap = Math.min(10, tags.size());
            String chLower = item.getChannelName() != null ? item.getChannelName().toLowerCase(Locale.ROOT) : "";
            for (int i = 0; i < tagCap; i++) {
                String cleanTag = normalizePhrase(tags.get(i));
                // Earlier tags are higher signal on YouTube; avoid polluting topic rows with pure channel-self tags unless strong
                if (!isUsefulTopicPhrase(cleanTag)) continue;
                if (!chLower.isEmpty() && cleanTag.equalsIgnoreCase(chLower)) continue;
                double decay = Math.max(0.65, 1.0 - (i * 0.05));
                boolean topicMusic = isMusicCategory || isLikelyMusicText(cleanTag);
                recordCandidate(buckets, cleanTag, baseWeight * 1.45 * decay, vid, topicMusic, false, true);
                addedSpecific = true;
            }
        }

        // C. Extracted bigrams & significant keywords from title (lower weight fallback / corroboration)
        List<String> phrases = extractTitlePhrases(item.getTitle());
        double titleFactor = addedSpecific ? 0.42 : 0.72;
        for (String ph : phrases) {
            boolean topicMusic = isMusicCategory || isLikelyMusicText(ph);
            boolean isBigram = ph.indexOf(' ') > 0;
            recordCandidate(buckets, ph, baseWeight * titleFactor * (isBigram ? 1.15 : 0.90), vid, topicMusic, false, false);
        }

        // D. Dynamically fetched YouTube videoCategory title if a video has no tags/topics
        if (!addedSpecific && categoryId != null && categoryLabels.containsKey(categoryId)) {
            String catLabel = categoryLabels.get(categoryId);
            recordCandidate(buckets, catLabel, baseWeight * 0.65, vid, "10".equals(categoryId), false, true);
        }
    }

    private void recordCandidate(
            Map<String, TopicBucket> buckets,
            String rawPhrase,
            double weight,
            String videoId,
            boolean isMusic,
            boolean fromSearch,
            boolean fromStrongSignal
    ) {
        recordCandidate(buckets, rawPhrase, weight, videoId, isMusic, fromSearch, fromStrongSignal, null);
    }

    private void recordCandidate(
            Map<String, TopicBucket> buckets,
            String rawPhrase,
            double weight,
            String videoId,
            boolean isMusic,
            boolean fromSearch,
            boolean fromStrongSignal,
            String seedContext
    ) {
        String key = canonicalKey(rawPhrase);
        if (key.isEmpty() || STOP_TERMS.contains(key)) {
            return;
        }
        TopicBucket b = buckets.computeIfAbsent(key, k -> new TopicBucket(rawPhrase, key));
        if (seedContext != null && !seedContext.trim().isEmpty() && b.seedContexts.size() < 4) {
            b.seedContexts.add(seedContext.trim());
        }
        b.score += weight;
        if (fromSearch) {
            b.fromSearch = true;
        }
        if (fromStrongSignal) {
            b.fromStrongSignal = true;
        }
        if (rawPhrase.length() > b.bestLabel.length() && rawPhrase.length() <= 32) {
            // Prefer multi-word or nicely capitalized variants
            if (b.bestLabel.equals(b.bestLabel.toLowerCase(Locale.ROOT)) || rawPhrase.contains(" ")) {
                b.bestLabel = rawPhrase;
            }
        }
        if (isMusic) {
            b.musicVotes++;
        } else {
            b.nonMusicVotes++;
        }
        if (videoId != null && !videoId.isEmpty()) {
            b.videoIds.add(videoId);
        }
    }

    private List<TopicBucket> mergeSimilarBuckets(List<TopicBucket> raw) {
        raw.sort((a, b) -> Double.compare(b.score, a.score));
        int limit = Math.min(raw.size(), 160);
        List<TopicBucket> kept = new ArrayList<>();
        for (int i = 0; i < limit; i++) {
            TopicBucket candidate = raw.get(i);
            String candKey = candidate.canonicalKey;
            boolean mergedIntoParent = false;
            for (TopicBucket parent : kept) {
                String parentKey = parent.canonicalKey;
                if (areRelatedKeys(parentKey, candKey, parent.videoIds, candidate.videoIds)) {
                    parent.score += candidate.score * 0.55;
                    parent.videoIds.addAll(candidate.videoIds);
                    parent.musicVotes += candidate.musicVotes;
                    parent.nonMusicVotes += candidate.nonMusicVotes;
                    parent.fromSearch |= candidate.fromSearch;
                    parent.fromStrongSignal |= candidate.fromStrongSignal;
                    for (String sc : candidate.seedContexts) {
                        if (parent.seedContexts.size() < 4) parent.seedContexts.add(sc);
                    }
                    if (!parentKey.equals(candKey)) {
                        parent.addRelatedTerm(candidate.bestLabel);
                    }
                    mergedIntoParent = true;
                    break;
                }
            }
            if (!mergedIntoParent) {
                kept.add(candidate);
            }
        }
        return kept;
    }

    private static boolean areRelatedKeys(String a, String b, Set<String> videosA, Set<String> videosB) {
        if (a.equals(b)) return true;
        // Substring overlap (e.g. "pop music" vs "pop", or plural "podcast" vs "podcasts")
        if (a.contains(b) && b.length() >= 4) return true;
        if (b.contains(a) && a.length() >= 4) return true;
        if (!videosA.isEmpty() && !videosB.isEmpty()) {
            int overlap = 0;
            for (String v : videosB) {
                if (videosA.contains(v)) overlap++;
            }
            int minSize = Math.min(videosA.size(), videosB.size());
            if (minSize >= 2 && overlap >= minSize * 0.75) {
                return true;
            }
        }
        return false;
    }

    List<ChannelSignal> rankTopChannels(
            List<MediaItem> localHistory,
            List<VideoSignal> likedSignals,
            List<ChannelSubscriptionInfo> subscriptions,
            int maxChannels
    ) {
        Map<String, ChannelSignal> map = new LinkedHashMap<>();
        if (subscriptions != null) {
            for (ChannelSubscriptionInfo sub : subscriptions) {
                if (sub.channelId.isEmpty() && sub.title.isEmpty()) continue;
                String key = !sub.channelId.isEmpty() ? sub.channelId : sub.title.toLowerCase(Locale.ROOT);
                ChannelSignal cs = map.computeIfAbsent(key,
                        k -> new ChannelSignal(sub.channelId, sub.title, sub.avatarUrl, 0.0, true));
                if ((cs.avatarUrl == null || cs.avatarUrl.isEmpty()) && sub.avatarUrl != null) {
                    cs.avatarUrl = sub.avatarUrl;
                }
                cs.subscribed = true;
                cs.weight += 2.0;
            }
        }
        if (localHistory != null) {
            for (int i = 0; i < localHistory.size(); i++) {
                MediaItem m = localHistory.get(i);
                String name = m.getChannelName() != null ? m.getChannelName().trim() : "";
                String cid = m.getChannelId() != null ? m.getChannelId().trim() : "";
                if (name.isEmpty() && cid.isEmpty()) continue;
                String key = findExistingKey(map, cid, name);
                double w = Math.max(2.0, 6.0 - (i * 0.2));
                ChannelSignal cs = map.get(key);
                if (cs == null) {
                    cs = new ChannelSignal(cid, name, m.getChannelAvatarUrl(), 0.0, false);
                    map.put(key, cs);
                }
                if ((cs.avatarUrl == null || cs.avatarUrl.isEmpty()) && m.getChannelAvatarUrl() != null) {
                    cs.avatarUrl = m.getChannelAvatarUrl();
                }
                cs.weight += w;
            }
        }
        if (likedSignals != null) {
            for (VideoSignal vs : likedSignals) {
                MediaItem m = vs.item;
                String name = m.getChannelName() != null ? m.getChannelName().trim() : "";
                String cid = m.getChannelId() != null ? m.getChannelId().trim() : "";
                if (name.isEmpty() && cid.isEmpty()) continue;
                String key = findExistingKey(map, cid, name);
                ChannelSignal cs = map.get(key);
                if (cs == null) {
                    cs = new ChannelSignal(cid, name, m.getChannelAvatarUrl(), 0.0, false);
                    map.put(key, cs);
                }
                cs.weight += 2.5;
            }
        }

        List<ChannelSignal> ranked = new ArrayList<>();
        for (ChannelSignal cs : map.values()) {
            if (!cs.channelName.isEmpty() && (!cs.channelId.isEmpty() || !cs.avatarUrl.isEmpty())) {
                ranked.add(cs);
            }
        }
        ranked.sort((a, b) -> Double.compare(b.weight, a.weight));
        return ranked.size() > maxChannels ? new ArrayList<>(ranked.subList(0, maxChannels)) : ranked;
    }

    /**
     * Generates "Explore more topics" search cards dynamically from discovered user topics and searches.
     */
    List<MediaItem> buildExploreTopicCards(
            List<TopicCluster> clusters,
            List<String> searchHistory,
            int refreshSeed
    ) {
        List<String> queries = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();

        if (clusters != null) {
            for (TopicCluster tc : clusters) {
                if (queries.size() >= 8) break;
                String candidate = tc.displayLabel;
                if (!tc.relatedTerms.isEmpty()) {
                    String extra = tc.relatedTerms.iterator().next();
                    if (!extra.equalsIgnoreCase(tc.displayLabel)
                            && (candidate.length() + extra.length()) <= 30) {
                        candidate = tc.displayLabel + " & " + toTitleCaseDisplay(extra);
                    }
                }
                if (seen.add(candidate.toLowerCase(Locale.ROOT))) {
                    queries.add(candidate);
                }
            }
        }
        if (searchHistory != null) {
            int offset = searchHistory.isEmpty() ? 0 : Math.abs(refreshSeed) % searchHistory.size();
            for (int i = 0; i < searchHistory.size() && queries.size() < 10; i++) {
                String s = searchHistory.get((i + offset) % searchHistory.size());
                if (s != null && s.trim().length() >= 3 && seen.add(s.trim().toLowerCase(Locale.ROOT))) {
                    queries.add(toTitleCaseDisplay(s.trim()));
                }
            }
        }

        List<MediaItem> cards = new ArrayList<>();
        for (String q : queries) {
            MediaItem card = new MediaItem();
            card.setCardKind(MediaItem.CardKind.TOPIC_SEARCH);
            card.setTitle(q);
            card.setSearchQuery(q);
            card.setVideoId("topic_" + q.hashCode());
            cards.add(card);
        }
        return cards;
    }

    private static String parseTopicCategoryUrl(String url) {
        if (url == null || url.isEmpty()) return "";
        int slash = url.lastIndexOf('/');
        String slug = slash >= 0 ? url.substring(slash + 1) : url;
        try {
            slug = URLDecoder.decode(slug, StandardCharsets.UTF_8.name());
        } catch (Exception ignored) {
        }
        slug = slug.replace('_', ' ');
        int paren = slug.indexOf('(');
        if (paren > 2) {
            slug = slug.substring(0, paren).trim();
        }
        return normalizePhrase(slug);
    }

    private static List<String> extractTitlePhrases(String title) {
        List<String> out = new ArrayList<>();
        List<String> words = extractKeywords(title);
        // Individual meaningful keywords + consecutive bigrams
        for (int i = 0; i < words.size(); i++) {
            out.add(words.get(i));
            if (i + 1 < words.size()) {
                out.add(words.get(i) + " " + words.get(i + 1));
            }
        }
        return out;
    }

    private static List<String> extractKeywords(String text) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        String cleaned = PATTERN_URL.matcher(text).replaceAll(" ");
        cleaned = PATTERN_NON_WORD.matcher(cleaned).replaceAll(" ");
        cleaned = PATTERN_SPACES.matcher(cleaned).replaceAll(" ").trim();
        for (String part : cleaned.split(" ")) {
            String low = part.toLowerCase(Locale.ROOT);
            if (part.length() < 3 || STOP_TERMS.contains(low) || PATTERN_DIGITS.matcher(low).matches()) {
                continue;
            }
            out.add(part);
            if (out.size() >= 10) break;
        }
        return out;
    }

    private static String normalizePhrase(String raw) {
        if (raw == null) return "";
        String s = PATTERN_SPACES.matcher(raw.replace('#', ' ')).replaceAll(" ").trim();
        if (s.length() > 36) {
            int sp = s.lastIndexOf(' ', 34);
            s = sp > 4 ? s.substring(0, sp) : s.substring(0, 34);
        }
        return s.trim();
    }

    private static boolean isUsefulTopicPhrase(String phrase) {
        if (phrase == null) return false;
        String trimmed = phrase.trim();
        if (trimmed.length() < 3 || trimmed.length() > 36) return false;
        String low = trimmed.toLowerCase(Locale.ROOT);
        if (STOP_TERMS.contains(low) || PATTERN_DIGITS.matcher(low).matches()) return false;
        // Skip full-sentence boilerplate with too many words
        return PATTERN_SPACES.split(trimmed).length <= 4;
    }

    private static boolean isLikelyMusicText(String s) {
        if (s == null) return false;
        String low = s.toLowerCase(Locale.ROOT);
        return low.contains("music") || low.contains("música") || low.contains("musica")
                || low.contains("pop") || low.contains("rock") || low.contains("hip hop")
                || low.contains("jazz") || low.contains("song") || low.contains("album")
                || low.contains("concert") || low.contains("live session") || low.contains("singing")
                || low.contains("remix") || low.contains("ost") || low.contains("festival");
    }

    private static String canonicalKey(String label) {
        String low = PATTERN_NON_KEY.matcher(label.toLowerCase(Locale.ROOT)).replaceAll(" ");
        low = PATTERN_SPACES.matcher(low).replaceAll(" ").trim();
        if (low.endsWith("s") && low.length() > 5 && !low.endsWith("ss")) {
            // Simple light singularization so "podcast" and "podcasts" collapse into one dynamic cluster
            low = low.substring(0, low.length() - 1);
        }
        return low;
    }

    private static String toTitleCaseDisplay(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String[] parts = PATTERN_SPACES.split(raw.trim());
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            String p = parts[i];
            if (p.isEmpty()) continue;
            if (i > 0) sb.append(' ');
            // Keep acronyms like "AI", "K-pop", "LLM", "OST" uppercase if already upper
            if (p.length() <= 4 && p.equals(p.toUpperCase(Locale.ROOT))) {
                sb.append(p);
            } else {
                sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
            }
        }
        return sb.toString();
    }

    private static String formatShelfTitle(String display, boolean isMusic) {
        String low = display.toLowerCase(Locale.ROOT);
        if (isMusic) {
            return low.contains("music") || low.contains("música") ? display : display + " music";
        }
        return display + " and more";
    }

    private static String buildSearchQuery(String label, Set<String> relatedTerms) {
        StringBuilder q = new StringBuilder(label);
        if (relatedTerms != null && !relatedTerms.isEmpty()) {
            String extra = relatedTerms.iterator().next();
            if (!label.toLowerCase(Locale.ROOT).contains(extra.toLowerCase(Locale.ROOT))) {
                q.append(' ').append(extra);
            }
        }
        return q.toString().trim();
    }

    private static String findExistingKey(Map<String, ChannelSignal> map, String cid, String name) {
        if (!cid.isEmpty() && map.containsKey(cid)) {
            return cid;
        }
        if (!name.isEmpty()) {
            for (Map.Entry<String, ChannelSignal> e : map.entrySet()) {
                if (name.equalsIgnoreCase(e.getValue().channelName)) {
                    return e.getKey();
                }
            }
        }
        return !cid.isEmpty() ? cid : name.toLowerCase(Locale.ROOT);
    }

    private static final class TopicBucket {
        final String canonicalKey;
        String bestLabel;
        double score;
        int musicVotes;
        int nonMusicVotes;
        boolean fromSearch;
        boolean fromStrongSignal;
        final Set<String> videoIds = new LinkedHashSet<>();
        final Set<String> relatedTerms = new LinkedHashSet<>();
        final Set<String> seedContexts = new LinkedHashSet<>();

        TopicBucket(String label, String canonicalKey) {
            this.bestLabel = label != null ? label : "";
            this.canonicalKey = canonicalKey != null ? canonicalKey : "";
        }

        void addRelatedTerm(String term) {
            if (term != null && !term.isEmpty() && relatedTerms.size() < 5) {
                relatedTerms.add(term);
            }
        }
    }

    static final class ChannelSubscriptionInfo {
        final String channelId;
        final String title;
        final String avatarUrl;

        ChannelSubscriptionInfo(String channelId, String title, String avatarUrl) {
            this.channelId = channelId != null ? channelId : "";
            this.title = title != null ? title : "";
            this.avatarUrl = avatarUrl != null ? avatarUrl : "";
        }
    }
}
