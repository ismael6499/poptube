package com.nitsutech.poptube.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.util.TypedValue;
import android.view.FocusFinder;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.media3.common.Player;
import androidx.media3.ui.PlayerView;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.SimpleItemAnimator;

import com.bumptech.glide.Glide;
import com.nitsutech.poptube.BuildConfig;
import com.nitsutech.poptube.R;
import com.nitsutech.poptube.extractor.StreamSelector;
import com.nitsutech.poptube.extractor.YouTubeExtractorService;
import com.nitsutech.poptube.innertube.GoogleDeviceAuthClient;
import com.nitsutech.poptube.innertube.InnerTubeClient;
import com.nitsutech.poptube.innertube.YouTubeMusicClient;
import com.nitsutech.poptube.model.AccountProfile;
import com.nitsutech.poptube.model.CategoryChip;
import com.nitsutech.poptube.model.DeviceCodeResponse;
import com.nitsutech.poptube.model.HomeFeedResult;
import com.nitsutech.poptube.model.LyricLine;
import com.nitsutech.poptube.model.MediaItem;
import com.nitsutech.poptube.model.MixQueueResult;
import com.nitsutech.poptube.model.OAuthClientConfig;
import com.nitsutech.poptube.model.PlaybackInfo;
import com.nitsutech.poptube.model.PlayerSettings;
import com.nitsutech.poptube.model.PlaylistSummary;
import com.nitsutech.poptube.model.ShelfSection;
import com.nitsutech.poptube.model.SongVideoPair;
import com.nitsutech.poptube.model.StreamVariant;
import com.nitsutech.poptube.model.SubtitleTrack;
import com.nitsutech.poptube.model.VideoChapter;
import com.nitsutech.poptube.model.VideoComment;
import com.nitsutech.poptube.model.VoteStats;
import com.nitsutech.poptube.player.MixQueueManager;
import com.nitsutech.poptube.player.PopTubePlayerController;
import com.nitsutech.poptube.player.ReturnYouTubeDislikeClient;
import com.nitsutech.poptube.player.SponsorBarOverlayView;
import com.nitsutech.poptube.player.SubtitleCacheHelper;
import com.nitsutech.poptube.player.SubtitleTranslatorHelper;
import com.nitsutech.poptube.storage.AccountRepository;
import com.nitsutech.poptube.storage.HistoryRepository;
import com.nitsutech.poptube.storage.SettingsRepository;
import com.nitsutech.poptube.ui.adapter.AccountAvatarAdapter;
import com.nitsutech.poptube.ui.adapter.ChipAdapter;
import com.nitsutech.poptube.ui.adapter.DrawerOptionAdapter;
import com.nitsutech.poptube.ui.adapter.KeyboardAdapter;
import com.nitsutech.poptube.ui.adapter.LyricsAdapter;
import com.nitsutech.poptube.ui.adapter.SettingCategoryAdapter;
import com.nitsutech.poptube.ui.adapter.SettingsAdapter;
import com.nitsutech.poptube.ui.adapter.ShelfAdapter;
import com.nitsutech.poptube.ui.adapter.SmoothShelfLayoutManager;
import com.nitsutech.poptube.ui.adapter.VideoCardAdapter;
import com.nitsutech.poptube.ui.coordinator.AutoFrameRateCoordinator;
import com.nitsutech.poptube.ui.coordinator.LoungeCastCoordinator;
import com.nitsutech.poptube.ui.coordinator.OsdLayoutCoordinator;
import com.nitsutech.poptube.ui.coordinator.SettingsCoordinator;
import com.nitsutech.poptube.ui.coordinator.SponsorBlockCoordinator;
import com.nitsutech.tvdebugbridge.StateProvider;
import com.nitsutech.tvdebugbridge.TvDebugBridge;

import java.util.LinkedHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Primary TV Activity implementing the YouTube TV collapsible rail, shelves, search,
 * categorized TV settings, full-screen Media3 player with silent OK pause, and corner PiP.
 */
public class MainActivity extends AppCompatActivity {

    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final NavigationStack navigationStack = new NavigationStack();

    private InnerTubeClient innerTubeClient;
    private YouTubeMusicClient musicClient;
    private GoogleDeviceAuthClient deviceAuthClient;
    private YouTubeExtractorService extractorService;
    private SettingsRepository settingsRepository;
    private HistoryRepository historyRepository;
    private AccountRepository accountRepository;
    private PopTubePlayerController playerController;
    private final MixQueueManager mixQueueManager = new MixQueueManager();
    private final ReturnYouTubeDislikeClient rydClient = new ReturnYouTubeDislikeClient();
    private SettingsCoordinator settingsCoordinator;
    private OsdLayoutCoordinator osdLayoutCoordinator;
    private SponsorBlockCoordinator sponsorBlockCoordinator;
    private AutoFrameRateCoordinator afrCoordinator;
    private LoungeCastCoordinator loungeCastCoordinator;
    private PlayerSettings settings;

    // Navigation Rail
    private LinearLayout mainShell;
    private LinearLayout navRail;
    private LinearLayout railDynamicGroup;
    private LinearLayout railAccount;
    private ImageView railAccountAvatar;
    private TextView labelAccount;
    private LinearLayout railSearch;
    private LinearLayout railHome;
    private LinearLayout railShorts;
    private LinearLayout railMusic;
    private LinearLayout railSubscriptions;
    private LinearLayout railPlaylists;
    private LinearLayout railLibrary;
    private LinearLayout railQueue;
    private LinearLayout railNowPlaying;
    private LinearLayout railSettings;
    private FrameLayout railActionDialogOverlay;
    private FrameLayout videoContextMenuOverlay;
    private ImageView videoContextThumb;
    private TextView videoContextTitle;
    private TextView videoContextSubtitle;
    private RecyclerView videoContextOptionsRecycler;
    private DrawerOptionAdapter videoContextAdapter;
    private MediaItem activeContextItem;
    private View lastContextAnchorView;
    private TextView railActionDialogTitle;
    private Button btnRailActionRefresh;
    private Button btnRailActionMoveUp;
    private Button btnRailActionMoveDown;
    private Button btnRailActionCancel;
    private String activeRailDialogKey = "";
    private List<TextView> railLabels;
    private List<LinearLayout> railButtons;
    private boolean railExpanded = false;
    private boolean isAsmrBlackMode = false;
    private int homeRefreshSeed = 0;
    private int shortsRefreshSeed = 0;
    private int musicRefreshSeed = 0;
    private int playlistsRefreshSeed = 0;
    private final java.util.Deque<List<ShelfSection>> subBrowseStack = new java.util.ArrayDeque<>();
    private static final DecelerateInterpolator SHELF_SCROLL_INTERPOLATOR = new DecelerateInterpolator(1.35f);
    private boolean restoreBrowseFocusAfterLoad = false;

    // Content Hosts
    private LinearLayout browseContainer;
    private LinearLayout btnTopBrowseSearch;
    private TextView browseBannerNote;
    private RecyclerView chipsRecyclerView;
    private RecyclerView shelvesRecyclerView;
    private View browseSkeletonView;
    private LinearLayout browseStatusContainer;
    private ProgressBar browseProgress;
    private TextView browseStatusText;
    private Button btnRetryBrowse;

    private LinearLayout searchContainer;
    private EditText searchInput;
    private ImageButton btnVoiceSearch;
    private Button btnVoiceLang;
    private Button btnKeySymbols;
    private RecyclerView keyboardGrid;
    private RecyclerView searchSuggestionsRecycler;
    private TextView searchSuggestionsLabel;
    private ScrollView searchResultsScrollView;
    private TextView searchResultsLabel;
    private RecyclerView searchResultsRecycler;
    private TextView searchWatchedLabel;
    private RecyclerView searchWatchedRecycler;
    private TextView searchShortsLabel;
    private RecyclerView searchShortsRecycler;
    private ProgressBar searchProgress;
    private String searchContinuationToken = null;
    private String activeSearchQuery = "";
    private boolean searchLoadingMore = false;
    private long lastSearchHorizontalNavMs = 0L;

    private LinearLayout settingsContainer;
    private RecyclerView settingsCategoriesRecycler;
    private RecyclerView settingsRecyclerView;

    // Adapters
    private ChipAdapter chipAdapter;
    private ShelfAdapter shelfAdapter;
    private ShelfAdapter osdShelfAdapter;
    private VideoCardAdapter osdQueueAdapter;
    private VideoCardAdapter osdRelatedGridAdapter;
    private OsdQueueHeaderAdapter osdQueueHeaderAdapter;
    private OsdSectionHeaderAdapter osdRelatedHeaderAdapter;
    private ConcatAdapter osdGridConcatAdapter;
    private ConcatAdapter osdShelfConcatAdapter;
    private RecyclerView.ItemDecoration osdGridItemDecoration;
    private ChipAdapter suggestionAdapter;
    private VideoCardAdapter searchResultAdapter;
    private VideoCardAdapter searchWatchedAdapter;
    private VideoCardAdapter searchShortsAdapter;
    private DrawerOptionAdapter drawerOptionAdapter;
    private SettingCategoryAdapter settingCategoryAdapter;
    private SettingsAdapter settingsAdapter;
    private Button btnSkipSegment;
    private SponsorBarOverlayView sponsorBarOverlay;

    // Player & Corner Mini-Player
    private FrameLayout playerOverlay;
    private PlayerView fullPlayerView;
    private View playerBlackCurtain;
    private ProgressBar playerLoadingSpinner;
    private TextView silentStatusPill;
    private FrameLayout osdContainer;
    private LinearLayout osdHeaderGroup;
    private LinearLayout osdControlsGroup;
    private LinearLayout osdShelvesContainer;
    private LinearLayout osdLeftPillGroup;
    private LinearLayout osdRightPillGroup;
    private TextView osdVideoTitle;
    private TextView osdChannelMeta;
    private TextView osdTimeCurrent;
    private TextView osdTimeTotal;
    private TextView osdTimeRemaining;
    private TextView osdMetaSeparator;
    private TextView osdQualityBitrate;
    private SeekBar osdSeekBar;
    private TextView osdActionHint;
    private ImageButton pillMediaMode;
    private ImageButton pillQueue;
    private ImageButton pillSubscribe;
    private ImageButton pillDescription;
    private ImageButton pillAudioLang;
    private ImageButton pillSave;
    private ImageButton pillPrev;
    private ImageButton pillPlayPause;
    private ImageButton pillNext;
    private ImageButton pillLike;
    private ImageButton pillDislike;
    private ImageButton pillComments;
    private ImageButton pillQuality;
    private ImageButton pillCaptions;
    private ImageButton pillSpeed;
    private ImageButton pillSleep;
    private ImageButton pillScreenOff;
    private ImageButton pillStats;
    private ImageButton pillAutoplay;
    private ImageButton pillMore;
    private String currentPlaybackSource = PlayerSettings.AUTOPLAY_SRC_SINGLE;
    private ImageButton pillChapters;
    private ImageButton pillPip;
    private boolean currentChannelSubscribed = false;
    private String currentSubscribedChannelId = "";
    private boolean hasChaptersAvailable = false;
    private boolean hasSubtitlesAvailable = false;
    private boolean usedVrFallbackForCurrentVideo = false;
    private boolean usedHlsFallbackForCurrentVideo = false;
    private RecyclerView osdShelvesRecycler;
    private LinearLayout mediaModePromptGroup;
    private Button btnPromptVideo;
    private Button btnPromptSong;
    private Button btnPromptLyrics;
    private LinearLayout dualSubtitleContainer;
    private TextView dualSubPrimaryText;
    private TextView dualSubSecondaryText;
    private List<SubtitleTranslatorHelper.TimedCue> activePrimaryCues = new ArrayList<>();
    private List<SubtitleTranslatorHelper.TimedCue> activeSecondaryCues = new ArrayList<>();
    @Nullable
    private SubtitleTrack activePrimarySubtitleTrack;
    private long activeSubtitleLoadToken = 0L;
    private long activePlayRequestToken = 0L;

    // Dedicated YouTube TV Shorts Player
    private FrameLayout shortsPlayerContainer;
    private FrameLayout shortsVideoFrame;
    private PlayerView shortsPlayerView;
    private ImageView shortsPauseIndicator;
    private LinearLayout shortsRightColumn;
    private TextView btnShortsTitle;
    private LinearLayout btnShortsChannel;
    private ImageView shortsChannelAvatar;
    private TextView shortsChannelName;
    private Button btnShortsSubscribe;
    private ImageButton btnShortsLike;
    private TextView shortsLikeCount;
    private ImageButton btnShortsComments;
    private ImageButton btnShortsSave;
    private ImageButton btnShortsMore;
    private boolean isShortsPlayerActive = false;
    private boolean isShortsSubscribed = false;
    private final List<MediaItem> shortsQueue = new ArrayList<>();
    private int shortsQueueIndex = 0;

    // Music Stage, Lyrics & Screen Off
    private FrameLayout musicStageOverlay;
    private ImageView musicBackdropArt;
    private ImageView musicStageCover;
    private TextView musicStageModeBadge;
    private LinearLayout musicLyricsPanel;
    private TextView musicLyricsEmpty;
    private RecyclerView musicLyricsRecycler;
    private FrameLayout screenOffOverlay;
    private LyricsAdapter lyricsAdapter;
    private String currentMusicMoodParams = YouTubeMusicClient.MOOD_ALL;
    private final Runnable shortsBufferDowngradeRunnable = () -> {
        if (isShortsPlayerActive && playerController != null && playerController.getCurrentPlaybackInfo() != null) {
            long pos = Math.max(0L, playerController.getExoPlayer().getCurrentPosition());
            boolean wasPlaying = playerController.getExoPlayer().getPlayWhenReady() || playerController.getExoPlayer().isPlaying();
            playerController.play(
                playerController.getCurrentPlaybackInfo(), 
                settings, 
                null, 
                playerController.getCurrentSubtitle(), 
                pos
            );
            playerController.getExoPlayer().setPlayWhenReady(wasPlaying);
            Toast.makeText(MainActivity.this, "Auto-Quality (Buffering)", Toast.LENGTH_SHORT).show();
        }
    };

    private boolean isMusicSongMode = false;
    private boolean isMusicContext = false;
    private boolean hasLyricsAvailable = false;
    private boolean isLyricsVisible = false;
    private List<MediaItem> currentChannelExtraShelves = new ArrayList<>();
    private final Runnable hideMediaModePromptRunnable = () -> {
        if (mediaModePromptGroup != null && mediaModePromptGroup.getVisibility() == View.VISIBLE) {
            mediaModePromptGroup.setVisibility(View.GONE);
            if (fullPlayerView != null) {
                fullPlayerView.requestFocus();
            }
        }
    };
    private int sleepTimerMinutes = 0;
    private final Runnable sleepTimerRunnable = () -> {
        sleepTimerMinutes = 0;
        if (playerController != null) {
            playerController.pause();
        }
        Toast.makeText(MainActivity.this, R.string.sleep_triggered_toast, Toast.LENGTH_LONG).show();
    };

    // Account Overlay
    private FrameLayout accountOverlay;
    private LinearLayout accountPickerPanel;
    private RecyclerView accountsRecyclerView;
    private Button btnWatchAsGuest;
    private Button btnConfigOAuth;
    private LinearLayout accountDeviceFlowPanel;
    private ImageView oauthQrImage;
    private TextView oauthStepsText;
    private TextView oauthUserCodeText;
    private TextView oauthStatusText;
    private Button btnCancelDeviceAuth;
    private LinearLayout accountOAuthConfigPanel;
    private EditText inputOAuthClientId;
    private EditText inputOAuthClientSecret;
    private Button btnSaveOAuthAndStart;
    private Button btnCancelOAuthConfig;
    private AccountAvatarAdapter accountAvatarAdapter;
    private long activeDeviceAuthToken = 0L;
    private MediaItem currentPlayingMedia;
    private InnerTubeClient.PlaybackTrackingSession activeTrackingSession;

    private LinearLayout playerRightDrawer;
    private TextView drawerTitle;
    private Button btnCloseDrawer;
    private LinearLayout commentThreadHeaderContainer;
    private TextView commentThreadParentText;
    private ImageView commentThreadParentGif;
    private Button btnCommentThreadLike;
    private Button btnCommentThreadDislike;
    private Button btnCommentThreadTranslate;
    private ScrollView drawerStatsScroll;
    private TextView drawerStatsBody;
    private RecyclerView drawerOptionsRecycler;

    private LinearLayout miniPlayerContainer;
    private FrameLayout miniPlayerSurfaceHost;
    private PlayerView miniPlayerView;
    private Button btnPipExpand;
    private Button btnPipMove;
    private Button btnPipClose;

    private String currentChipParams = "";
    private boolean isMiniPlayerActive = false;
    private boolean isSeekingFromBar = false;
    private boolean isSeekPreviewPending = false;
    private long pendingSeekTargetMs = 0L;
    private long activeLoadToken = 0L;

    private final Runnable hideOsdRunnable = this::hideOsd;
    private final Runnable hideSilentPillRunnable = () -> {
        if (silentStatusPill != null) {
            silentStatusPill.setVisibility(View.GONE);
        }
    };
    private final Runnable suggestDebounceRunnable = this::loadSearchSuggestions;
    private final Runnable progressTickRunnable = new Runnable() {
        @Override
        public void run() {
            updatePlayerProgressUi();
            mainHandler.postDelayed(this, 500);
        }
    };

    private ActivityResultLauncher<Intent> voiceSearchLauncher;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        innerTubeClient = new InnerTubeClient();
        innerTubeClient.setTvPoTokenSupplier(new com.nitsutech.poptube.player.TvBotGuardPoTokenManager(this));
        musicClient = new YouTubeMusicClient();
        deviceAuthClient = new GoogleDeviceAuthClient();
        extractorService = new YouTubeExtractorService();
        settingsRepository = new SettingsRepository(this);
        historyRepository = new HistoryRepository(this);
        accountRepository = new AccountRepository(this);
        accountRepository.applyBuildDefaultsIfUnset(
                BuildConfig.OAUTH_CLIENT_ID, BuildConfig.OAUTH_CLIENT_SECRET);
        settings = settingsRepository.load();
        if (settings.migrateCaptionsBeforeQualityIfNeeded()
                | settings.migrateOsdLayoutV3IfNeeded()
                | settings.migrateOsdLayoutV4IfNeeded()
                | settings.migrateOsdLayoutV5IfNeeded()
                | settings.migrateOsdLayoutV6IfNeeded()) {
            settingsRepository.save(settings);
        }
        StreamSelector.setHardwareAv1Supported(detectHardwareAv1Support());
        settingsCoordinator = new SettingsCoordinator(this);
        afrCoordinator = new AutoFrameRateCoordinator(this);

        playerController = new PopTubePlayerController(this);
        registerDebugBridgeStateProvider();
        initVoiceLauncher();
        bindViews();
        sponsorBlockCoordinator = new SponsorBlockCoordinator(
                this, executor, mainHandler, sponsorBarOverlay, btnSkipSegment, playerController);
        loungeCastCoordinator = new LoungeCastCoordinator(executor, mainHandler, new LoungeCastCoordinator.CastListener() {
            @Override
            public void onPairingCodeReady(String formattedCode) {
                if (settingsContainer.getVisibility() == View.VISIBLE) {
                    refreshSettingsRows();
                }
                Toast.makeText(MainActivity.this,
                        getString(R.string.setting_lounge_code_toast, formattedCode),
                        Toast.LENGTH_LONG).show();
            }

            @Override
            public void onCastPlayVideo(String videoId) {
                MediaItem castItem = new MediaItem(videoId, "", "", "");
                playMediaItem(castItem);
            }

            @Override
            public void onCastPlayPause(boolean play) {
                if (play) {
                    playerController.resume();
                } else {
                    playerController.pause();
                }
            }

            @Override
            public void onCastSeekSeconds(long seconds) {
                playerController.seekToMs(seconds * 1000L);
            }
        });
        if (settings.isLoungeCastEnabled()) {
            loungeCastCoordinator.startPairingAndListen();
        }
        setupAdapters();
        initOsdLayoutCoordinator();
        applyUiScaleToAdapters();
        refreshOsdLayout();
        setupRail();
        setupSearch();
        setupPlayer();
        setupAccountOverlay();
        setupBackNavigation();
        playerController.applySubtitleStyle(fullPlayerView, settings);

        updateAccountRailUi();
        selectSection(NavigationStack.Section.HOME, false);
        mainHandler.post(progressTickRunnable);
        handleIncomingIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingIntent(intent);
    }

    private void handleIncomingIntent(@Nullable Intent intent) {
        if (intent == null) {
            return;
        }
        String debugSection = BuildConfig.DEBUG ? intent.getStringExtra("debug_section") : null;
        if (debugSection != null && !debugSection.isEmpty()) {
            try {
                NavigationStack.Section sec = NavigationStack.Section.valueOf(debugSection.toUpperCase(Locale.ROOT));
                selectSection(sec, true);
            } catch (IllegalArgumentException ignored) {
            }
        }
        String debugQuery = BuildConfig.DEBUG ? intent.getStringExtra("debug_query") : null;
        if (debugQuery != null && !debugQuery.trim().isEmpty()) {
            selectSection(NavigationStack.Section.SEARCH, false);
            searchInput.setText(debugQuery.trim());
            executeSearch(debugQuery.trim());
            return;
        }
        android.net.Uri data = intent.getData();
        if (data == null) {
            return;
        }
        String url = data.toString();
        String videoId = YouTubeExtractorService.extractVideoId(url);
        if (videoId.isEmpty()) {
            return;
        }
        boolean isShortLink = url.contains("/shorts/");
        MediaItem target = new MediaItem(videoId, "", "", "");
        target.setShortForm(isShortLink);
        if (url.contains("music.youtube.com")) {
            target.setMusicItem(true);
        }
        long startMs = BuildConfig.DEBUG ? Math.max(0L, intent.getLongExtra("debug_start_ms", 0L)) : 0L;
        String subLang = BuildConfig.DEBUG ? intent.getStringExtra("debug_sub_lang") : null;
        if (isShortLink) {
            enterShortsPlayer(target);
        } else {
            exitShortsPlayerState();
            isMusicContext = target.isMusicItem();
            playMediaItemInternal(target, true, startMs, false);
            if (subLang != null && !subLang.isEmpty()) {
                mainHandler.postDelayed(() -> applyDebugSubtitleLanguage(videoId, subLang), 2500L);
            }
        }
    }

    private void applyDebugSubtitleLanguage(String videoId, String lang) {
        if (!BuildConfig.DEBUG || currentPlayingMedia == null
                || !videoId.equals(currentPlayingMedia.getVideoId())) {
            return;
        }
        PlaybackInfo info = playerController.getCurrentPlaybackInfo();
        if (info == null || info.getSubtitles().isEmpty()) {
            mainHandler.postDelayed(() -> applyDebugSubtitleLanguage(videoId, lang), 800L);
            return;
        }
        for (SubtitleTrack st : info.getSubtitles()) {
            if (st.getLanguageCode() != null && st.getLanguageCode().equalsIgnoreCase(lang)) {
                playerController.switchSubtitle(st, settings);
                return;
            }
        }
    }

    private void initVoiceLauncher() {
        voiceSearchLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        ArrayList<String> matches =
                                result.getData().getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                        if (matches != null && !matches.isEmpty()) {
                            String query = matches.get(0);
                            searchInput.setText(query);
                            searchInput.setSelection(query.length());
                            executeSearch(query);
                        }
                    }
                }
        );
    }

    private void bindViews() {
        mainShell = findViewById(R.id.mainShell);
        navRail = findViewById(R.id.navRail);
        railDynamicGroup = findViewById(R.id.railDynamicGroup);
        railAccount = findViewById(R.id.railAccount);
        railAccountAvatar = findViewById(R.id.railAccountAvatar);
        labelAccount = findViewById(R.id.labelAccount);
        railSearch = findViewById(R.id.railSearch);
        railHome = findViewById(R.id.railHome);
        railShorts = findViewById(R.id.railShorts);
        railMusic = findViewById(R.id.railMusic);
        railSubscriptions = findViewById(R.id.railSubscriptions);
        railPlaylists = findViewById(R.id.railPlaylists);
        railLibrary = findViewById(R.id.railLibrary);
        railQueue = findViewById(R.id.railQueue);
        railNowPlaying = findViewById(R.id.railNowPlaying);
        railSettings = findViewById(R.id.railSettings);

        railActionDialogOverlay = findViewById(R.id.railActionDialogOverlay);
        videoContextMenuOverlay = findViewById(R.id.videoContextMenuOverlay);
        videoContextThumb = findViewById(R.id.videoContextThumb);
        videoContextTitle = findViewById(R.id.videoContextTitle);
        videoContextSubtitle = findViewById(R.id.videoContextSubtitle);
        videoContextOptionsRecycler = findViewById(R.id.videoContextOptionsRecycler);
        if (videoContextOptionsRecycler != null) {
            videoContextOptionsRecycler.setLayoutManager(new LinearLayoutManager(this, RecyclerView.VERTICAL, false));
            videoContextAdapter = new DrawerOptionAdapter(option -> {
                MediaItem targetItem = activeContextItem;
                closeVideoContextMenu();
                if (targetItem != null && option != null && option.payload instanceof String) {
                    executeContextMenuAction((String) option.payload, targetItem);
                }
            });
            videoContextOptionsRecycler.setAdapter(videoContextAdapter);
            disableChangeAnimations(videoContextOptionsRecycler);
        }
        if (videoContextMenuOverlay != null) {
            videoContextMenuOverlay.setOnClickListener(v -> closeVideoContextMenu());
        }
        railActionDialogTitle = findViewById(R.id.railActionDialogTitle);
        btnRailActionRefresh = findViewById(R.id.btnRailActionRefresh);
        btnRailActionMoveUp = findViewById(R.id.btnRailActionMoveUp);
        btnRailActionMoveDown = findViewById(R.id.btnRailActionMoveDown);
        btnRailActionCancel = findViewById(R.id.btnRailActionCancel);

        railButtons = Arrays.asList(
                railAccount, railSearch, railHome, railShorts, railMusic,
                railSubscriptions, railPlaylists, railLibrary, railQueue, railNowPlaying, railSettings);
        railLabels = Arrays.asList(
                labelAccount,
                findViewById(R.id.labelSearch),
                findViewById(R.id.labelHome),
                findViewById(R.id.labelShorts),
                findViewById(R.id.labelMusic),
                findViewById(R.id.labelSubscriptions),
                findViewById(R.id.labelPlaylists),
                findViewById(R.id.labelLibrary),
                findViewById(R.id.labelQueue),
                findViewById(R.id.labelNowPlaying),
                findViewById(R.id.labelSettings)
        );

        browseContainer = findViewById(R.id.browseContainer);
        btnTopBrowseSearch = findViewById(R.id.btnTopBrowseSearch);
        browseBannerNote = findViewById(R.id.browseBannerNote);
        chipsRecyclerView = findViewById(R.id.chipsRecyclerView);
        shelvesRecyclerView = findViewById(R.id.shelvesRecyclerView);
        browseSkeletonView = findViewById(R.id.browseSkeletonView);
        browseStatusContainer = findViewById(R.id.browseStatusContainer);
        browseProgress = findViewById(R.id.browseProgress);
        browseStatusText = findViewById(R.id.browseStatusText);
        btnRetryBrowse = findViewById(R.id.btnRetryBrowse);

        searchContainer = findViewById(R.id.searchContainer);
        searchInput = findViewById(R.id.searchInput);
        btnVoiceSearch = findViewById(R.id.btnVoiceSearch);
        btnVoiceLang = findViewById(R.id.btnVoiceLang);
        btnKeySymbols = findViewById(R.id.btnKeySymbols);
        keyboardGrid = findViewById(R.id.keyboardGrid);
        searchSuggestionsRecycler = findViewById(R.id.searchSuggestionsRecycler);
        searchSuggestionsLabel = findViewById(R.id.searchSuggestionsLabel);
        searchResultsScrollView = findViewById(R.id.searchResultsScrollView);
        searchResultsLabel = findViewById(R.id.searchResultsLabel);
        searchResultsRecycler = findViewById(R.id.searchResultsRecycler);
        searchWatchedLabel = findViewById(R.id.searchWatchedLabel);
        searchWatchedRecycler = findViewById(R.id.searchWatchedRecycler);
        searchShortsLabel = findViewById(R.id.searchShortsLabel);
        searchShortsRecycler = findViewById(R.id.searchShortsRecycler);
        searchProgress = findViewById(R.id.searchProgress);

        settingsContainer = findViewById(R.id.settingsContainer);
        settingsCategoriesRecycler = findViewById(R.id.settingsCategoriesRecycler);
        settingsRecyclerView = findViewById(R.id.settingsRecyclerView);

        playerOverlay = findViewById(R.id.playerOverlay);
        fullPlayerView = findViewById(R.id.playerView);
        playerBlackCurtain = findViewById(R.id.playerBlackCurtain);
        playerLoadingSpinner = findViewById(R.id.playerLoadingSpinner);
        mediaModePromptGroup = findViewById(R.id.mediaModePromptGroup);
        btnPromptVideo = findViewById(R.id.btnPromptVideo);
        btnPromptSong = findViewById(R.id.btnPromptSong);
        btnPromptLyrics = findViewById(R.id.btnPromptLyrics);
        shortsPlayerContainer = findViewById(R.id.shortsPlayerContainer);
        shortsVideoFrame = findViewById(R.id.shortsVideoFrame);
        shortsPlayerView = findViewById(R.id.shortsPlayerView);
        shortsPauseIndicator = findViewById(R.id.shortsPauseIndicator);
        shortsRightColumn = findViewById(R.id.shortsRightColumn);
        btnShortsTitle = findViewById(R.id.btnShortsTitle);
        btnShortsChannel = findViewById(R.id.btnShortsChannel);
        shortsChannelAvatar = findViewById(R.id.shortsChannelAvatar);
        shortsChannelName = findViewById(R.id.shortsChannelName);
        btnShortsSubscribe = findViewById(R.id.btnShortsSubscribe);
        btnShortsLike = findViewById(R.id.btnShortsLike);
        shortsLikeCount = findViewById(R.id.shortsLikeCount);
        btnShortsComments = findViewById(R.id.btnShortsComments);
        btnShortsSave = findViewById(R.id.btnShortsSave);
        btnShortsMore = findViewById(R.id.btnShortsMore);
        btnSkipSegment = findViewById(R.id.btnSkipSegment);
        silentStatusPill = findViewById(R.id.silentStatusPill);
        osdContainer = findViewById(R.id.osdContainer);
        osdHeaderGroup = findViewById(R.id.osdHeaderGroup);
        osdControlsGroup = findViewById(R.id.osdControlsGroup);
        osdShelvesContainer = findViewById(R.id.osdShelvesContainer);
        osdLeftPillGroup = findViewById(R.id.osdLeftPillGroup);
        osdRightPillGroup = findViewById(R.id.osdRightPillGroup);
        osdVideoTitle = findViewById(R.id.osdVideoTitle);
        osdChannelMeta = findViewById(R.id.osdChannelMeta);
        osdTimeCurrent = findViewById(R.id.osdTimeCurrent);
        osdTimeTotal = findViewById(R.id.osdTimeTotal);
        osdTimeRemaining = findViewById(R.id.osdTimeRemaining);
        osdMetaSeparator = findViewById(R.id.osdMetaSeparator);
        osdQualityBitrate = findViewById(R.id.osdQualityBitrate);
        sponsorBarOverlay = findViewById(R.id.sponsorBarOverlay);
        osdSeekBar = findViewById(R.id.osdSeekBar);
        osdActionHint = findViewById(R.id.osdActionHint);
        pillMediaMode = findViewById(R.id.pillMediaMode);
        pillQueue = findViewById(R.id.pillQueue);
        pillSubscribe = findViewById(R.id.pillSubscribe);
        pillDescription = findViewById(R.id.pillDescription);
        pillAudioLang = findViewById(R.id.pillAudioLang);
        pillSave = findViewById(R.id.pillSave);
        pillPrev = findViewById(R.id.pillPrev);
        pillPlayPause = findViewById(R.id.pillPlayPause);
        pillNext = findViewById(R.id.pillNext);
        pillLike = findViewById(R.id.pillLike);
        pillDislike = findViewById(R.id.pillDislike);
        pillComments = findViewById(R.id.pillComments);
        pillQuality = findViewById(R.id.pillQuality);
        pillCaptions = findViewById(R.id.pillCaptions);
        pillSpeed = findViewById(R.id.pillSpeed);
        pillSleep = findViewById(R.id.pillSleep);
        pillScreenOff = findViewById(R.id.pillScreenOff);
        pillStats = findViewById(R.id.pillStats);
        pillAutoplay = findViewById(R.id.pillAutoplay);
        pillMore = findViewById(R.id.pillMore);
        pillChapters = findViewById(R.id.pillChapters);
        pillPip = findViewById(R.id.pillPip);
        osdShelvesRecycler = findViewById(R.id.osdShelvesRecycler);
        dualSubtitleContainer = findViewById(R.id.dualSubtitleContainer);
        dualSubPrimaryText = findViewById(R.id.dualSubPrimaryText);
        dualSubSecondaryText = findViewById(R.id.dualSubSecondaryText);

        musicStageOverlay = findViewById(R.id.musicStageOverlay);
        musicBackdropArt = findViewById(R.id.musicBackdropArt);
        musicStageCover = findViewById(R.id.musicStageCover);
        musicStageModeBadge = findViewById(R.id.musicStageModeBadge);
        musicLyricsPanel = findViewById(R.id.musicLyricsPanel);
        musicLyricsEmpty = findViewById(R.id.musicLyricsEmpty);
        musicLyricsRecycler = findViewById(R.id.musicLyricsRecycler);
        screenOffOverlay = findViewById(R.id.screenOffOverlay);

        accountOverlay = findViewById(R.id.accountOverlay);
        accountPickerPanel = findViewById(R.id.accountPickerPanel);
        accountsRecyclerView = findViewById(R.id.accountsRecyclerView);
        btnWatchAsGuest = findViewById(R.id.btnWatchAsGuest);
        btnConfigOAuth = findViewById(R.id.btnConfigOAuth);
        accountDeviceFlowPanel = findViewById(R.id.accountDeviceFlowPanel);
        oauthQrImage = findViewById(R.id.oauthQrImage);
        oauthStepsText = findViewById(R.id.oauthStepsText);
        oauthUserCodeText = findViewById(R.id.oauthUserCodeText);
        oauthStatusText = findViewById(R.id.oauthStatusText);
        btnCancelDeviceAuth = findViewById(R.id.btnCancelDeviceAuth);
        accountOAuthConfigPanel = findViewById(R.id.accountOAuthConfigPanel);
        inputOAuthClientId = findViewById(R.id.inputOAuthClientId);
        inputOAuthClientSecret = findViewById(R.id.inputOAuthClientSecret);
        btnSaveOAuthAndStart = findViewById(R.id.btnSaveOAuthAndStart);
        btnCancelOAuthConfig = findViewById(R.id.btnCancelOAuthConfig);

        playerRightDrawer = findViewById(R.id.playerRightDrawer);
        drawerTitle = findViewById(R.id.drawerTitle);
        btnCloseDrawer = findViewById(R.id.btnCloseDrawer);
        commentThreadHeaderContainer = findViewById(R.id.commentThreadHeaderContainer);
        commentThreadParentText = findViewById(R.id.commentThreadParentText);
        commentThreadParentGif = findViewById(R.id.commentThreadParentGif);
        btnCommentThreadLike = findViewById(R.id.btnCommentThreadLike);
        btnCommentThreadDislike = findViewById(R.id.btnCommentThreadDislike);
        btnCommentThreadTranslate = findViewById(R.id.btnCommentThreadTranslate);
        drawerStatsScroll = findViewById(R.id.drawerStatsScroll);
        drawerStatsBody = findViewById(R.id.drawerStatsBody);
        drawerOptionsRecycler = findViewById(R.id.drawerOptionsRecycler);

        miniPlayerContainer = findViewById(R.id.miniPlayerContainer);
        miniPlayerSurfaceHost = findViewById(R.id.miniPlayerSurfaceHost);
        btnPipExpand = findViewById(R.id.btnPipExpand);
        btnPipMove = findViewById(R.id.btnPipMove);
        btnPipClose = findViewById(R.id.btnPipClose);
    }

    private void setupAdapters() {
        chipAdapter = new ChipAdapter((chip, position) -> {
            if (navigationStack.getCurrent() == NavigationStack.Section.QUEUE) {
                handleQueueActionChip(chip.getParams());
                return;
            }
            chipAdapter.selectIndex(position);
            if (navigationStack.getCurrent() == NavigationStack.Section.MUSIC) {
                currentMusicMoodParams = chip.getParams();
                loadMusicHome(currentMusicMoodParams);
            } else {
                currentChipParams = chip.getParams();
                loadHomeFeed(currentChipParams);
            }
        });
        chipsRecyclerView.setLayoutManager(new LinearLayoutManager(this, RecyclerView.HORIZONTAL, false));
        chipsRecyclerView.setAdapter(chipAdapter);
        disableChangeAnimations(chipsRecyclerView);

        shelfAdapter = new ShelfAdapter(this::playMediaItem);
        shelfAdapter.setOnMediaLongClickListener(item -> {
            showVideoContextMenu(item);
            return true;
        });
        shelvesRecyclerView.setLayoutManager(new LinearLayoutManager(this, RecyclerView.VERTICAL, false));
        shelvesRecyclerView.setAdapter(shelfAdapter);
        disableChangeAnimations(shelvesRecyclerView);

        suggestionAdapter = new ChipAdapter((chip, position) -> {
            searchInput.setText(chip.getTitle());
            searchInput.setSelection(chip.getTitle().length());
            executeSearch(chip.getTitle());
        });
        searchSuggestionsRecycler.setLayoutManager(new LinearLayoutManager(this, RecyclerView.VERTICAL, false));
        searchSuggestionsRecycler.setAdapter(suggestionAdapter);
        disableChangeAnimations(searchSuggestionsRecycler);

        searchResultAdapter = new VideoCardAdapter(false, this::playMediaItem);
        searchResultAdapter.setOnMediaLongClickListener(item -> {
            showVideoContextMenu(item);
            return true;
        });
        searchResultsRecycler.setLayoutManager(new LinearLayoutManager(this, RecyclerView.HORIZONTAL, false));
        searchResultsRecycler.setAdapter(searchResultAdapter);
        disableChangeAnimations(searchResultsRecycler);
        searchResultsRecycler.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                LinearLayoutManager lm = (LinearLayoutManager) recyclerView.getLayoutManager();
                if (lm != null && lm.findLastVisibleItemPosition() >= searchResultAdapter.getItemCount() - 6) {
                    maybeLoadMoreSearchResults();
                }
            }
        });

        searchWatchedAdapter = new VideoCardAdapter(false, this::playMediaItem);
        searchWatchedAdapter.setOnMediaLongClickListener(item -> {
            showVideoContextMenu(item);
            return true;
        });
        searchWatchedRecycler.setLayoutManager(new LinearLayoutManager(this, RecyclerView.HORIZONTAL, false));
        searchWatchedRecycler.setAdapter(searchWatchedAdapter);
        disableChangeAnimations(searchWatchedRecycler);

        searchShortsAdapter = new VideoCardAdapter(false, this::playMediaItem);
        searchShortsAdapter.setOnMediaLongClickListener(item -> {
            showVideoContextMenu(item);
            return true;
        });
        searchShortsRecycler.setLayoutManager(new LinearLayoutManager(this, RecyclerView.HORIZONTAL, false));
        searchShortsRecycler.setAdapter(searchShortsAdapter);
        disableChangeAnimations(searchShortsRecycler);

        VideoCardAdapter.OnMediaClickListener osdMediaClick = item -> {
            int idx = findQueueIndex(item);
            if (idx >= 0) {
                MediaItem target = mixQueueManager.jumpTo(idx);
                if (target != null) {
                    playMediaItemInternal(target, false, 0L, isMusicSongMode);
                    return;
                }
            }
            playMediaItem(item);
        };
        osdShelfAdapter = new ShelfAdapter(osdMediaClick);
        osdShelfAdapter.setOnMediaLongClickListener(item -> {
            showVideoContextMenu(item);
            return true;
        });
        osdRelatedGridAdapter = new VideoCardAdapter(false, osdMediaClick);
        osdRelatedGridAdapter.setOnMediaLongClickListener(item -> {
            showVideoContextMenu(item);
            return true;
        });
        osdRelatedGridAdapter.setFillGridWidth(true);
        osdQueueAdapter = new VideoCardAdapter(ShelfSection.CardStyle.LANDSCAPE, osdMediaClick);
        osdQueueAdapter.setOnMediaLongClickListener(item -> {
            showVideoContextMenu(item);
            return true;
        });
        osdQueueHeaderAdapter = new OsdQueueHeaderAdapter(osdQueueAdapter);
        osdRelatedHeaderAdapter = new OsdSectionHeaderAdapter(getString(R.string.osd_shelf_related));
        osdGridConcatAdapter = new ConcatAdapter(
                osdQueueHeaderAdapter, osdRelatedHeaderAdapter, osdRelatedGridAdapter);
        osdShelfConcatAdapter = new ConcatAdapter(osdQueueHeaderAdapter, osdShelfAdapter);
        float osdDensity = getResources().getDisplayMetrics().density;
        int osdSidePad = Math.round(36f * osdDensity);
        int osdHalfSidePad = Math.round(18f * osdDensity);
        osdGridItemDecoration = new RecyclerView.ItemDecoration() {
            @Override
            public void getItemOffsets(@NonNull Rect outRect, @NonNull View view,
                    @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
                int pos = parent.getChildAdapterPosition(view);
                int headerOffset = getOsdGridHeaderOffset();
                if (pos < headerOffset || !(parent.getLayoutManager() instanceof GridLayoutManager)) {
                    outRect.set(0, 0, 0, 0);
                    return;
                }
                int col = (pos - headerOffset) % 3;
                if (col == 0) {
                    outRect.set(osdSidePad, 0, 0, 0);
                } else if (col == 1) {
                    outRect.set(osdHalfSidePad, 0, osdHalfSidePad, 0);
                } else {
                    outRect.set(0, 0, osdSidePad, 0);
                }
            }
        };
        disableChangeAnimations(osdShelvesRecycler);
        applyOsdRelatedLayoutMode();

        lyricsAdapter = new LyricsAdapter();
        musicLyricsRecycler.setLayoutManager(new LinearLayoutManager(this, RecyclerView.VERTICAL, false));
        musicLyricsRecycler.setAdapter(lyricsAdapter);

        drawerOptionAdapter = new DrawerOptionAdapter(this::handleDrawerOptionClick);
        drawerOptionAdapter.setOnOptionLongClickListener(this::handleDrawerOptionLongClick);
        drawerOptionsRecycler.setLayoutManager(new LinearLayoutManager(this, RecyclerView.VERTICAL, false));
        drawerOptionsRecycler.setAdapter(drawerOptionAdapter);

        settingCategoryAdapter = new SettingCategoryAdapter((item, position) -> {
            settingsCoordinator.setActiveCategory(item.id);
            settingCategoryAdapter.selectIndex(position);
            refreshSettingsRows();
            focusFirstSettingsRow();
        });
        settingsCategoriesRecycler.setLayoutManager(new LinearLayoutManager(this, RecyclerView.VERTICAL, false));
        settingsCategoriesRecycler.setAdapter(settingCategoryAdapter);
        disableChangeAnimations(settingsCategoriesRecycler);
        settingCategoryAdapter.submitList(buildSettingCategories());

        settingsAdapter = new SettingsAdapter(this::handleSettingRowClick);
        settingsRecyclerView.setLayoutManager(new LinearLayoutManager(this, RecyclerView.VERTICAL, false));
        settingsRecyclerView.setAdapter(settingsAdapter);
        disableChangeAnimations(settingsRecyclerView);

        btnRetryBrowse.setOnClickListener(v -> reloadCurrentSection());
        btnCloseDrawer.setOnClickListener(v -> closeRightDrawer());
        if (btnCommentThreadLike != null) {
            btnCommentThreadLike.setOnClickListener(v -> {
                if (activeCommentThreadParent != null) {
                    rateComment(activeCommentThreadParent, 1);
                }
            });
        }
        if (btnCommentThreadDislike != null) {
            btnCommentThreadDislike.setOnClickListener(v -> {
                if (activeCommentThreadParent != null) {
                    rateComment(activeCommentThreadParent, -1);
                }
            });
        }
        if (btnCommentThreadTranslate != null) {
            btnCommentThreadTranslate.setOnClickListener(v -> {
                if (activeCommentThreadParent == null) {
                    return;
                }
                String existing = activeCommentThreadParent.getTranslatedText();
                if (existing != null && !existing.isEmpty()) {
                    activeCommentThreadParent.setShowingTranslated(!activeCommentThreadParent.isShowingTranslated());
                    renderCommentThreadDrawer(false);
                } else {
                    translateCommentAsync(activeCommentThreadParent, settings.getCommentTranslateTargetLang());
                }
            });
        }
        attachPillFocusTextContrast(
                btnRetryBrowse, btnCloseDrawer, btnPipExpand, btnPipMove, btnPipClose,
                btnSkipSegment, btnPromptVideo, btnPromptSong, btnPromptLyrics, btnVoiceLang,
                btnWatchAsGuest, btnConfigOAuth, btnCancelDeviceAuth, btnSaveOAuthAndStart, btnCancelOAuthConfig,
                btnRailActionRefresh, btnRailActionMoveUp, btnRailActionMoveDown, btnRailActionCancel);
        attachCircleIconFocusContrast(btnVoiceSearch);
        if (btnTopBrowseSearch != null) {
            btnTopBrowseSearch.setOnClickListener(v -> selectSection(NavigationStack.Section.SEARCH, true));
        }
        attachOsdButtonHintAndContrast(pillMediaMode, getString(R.string.player_pill_media_mode));
        attachOsdButtonHintAndContrast(pillQueue, getString(R.string.player_pill_queue));
        attachOsdButtonHintAndContrast(pillSubscribe, getString(R.string.player_pill_subscribe));
        attachOsdButtonHintAndContrast(pillDescription, getString(R.string.player_pill_description));
        attachOsdButtonHintAndContrast(pillAudioLang, getString(R.string.player_pill_audio_lang));
        attachOsdButtonHintAndContrast(pillPip, getString(R.string.player_pill_pip));
        attachOsdButtonHintAndContrast(pillChapters, getString(R.string.player_pill_chapters));
        attachOsdButtonHintAndContrast(pillSave, getString(R.string.player_pill_save));
        attachOsdButtonHintAndContrast(pillPrev, getString(R.string.player_up_next));
        attachOsdButtonHintAndContrast(pillPlayPause, getString(R.string.player_pill_play_pause));
        attachOsdButtonHintAndContrast(pillNext, getString(R.string.player_up_next));
        attachOsdButtonHintAndContrast(pillLike, getString(R.string.player_pill_like));
        attachOsdButtonHintAndContrast(pillDislike, getString(R.string.player_pill_dislike));
        attachOsdButtonHintAndContrast(pillComments, getString(R.string.player_pill_comments));
        attachOsdButtonHintAndContrast(pillQuality, getString(R.string.player_pill_quality));
        attachOsdButtonHintAndContrast(pillCaptions, getString(R.string.player_pill_captions));
        attachOsdButtonHintAndContrast(pillSpeed, getString(R.string.player_pill_speed));
        attachOsdButtonHintAndContrast(pillSleep, getString(R.string.player_pill_sleep));
        attachOsdButtonHintAndContrast(pillScreenOff, getString(R.string.player_pill_screen_off));
        attachOsdButtonHintAndContrast(pillStats, getString(R.string.player_pill_stats));
        attachOsdButtonHintAndContrast(pillAutoplay, getString(R.string.player_pill_autoplay));
        attachOsdButtonHintAndContrast(pillMore, getString(R.string.player_pill_more));
    }

    private void setupRail() {
        View.OnFocusChangeListener railFocusListener = (v, hasFocus) -> {
            if (hasFocus) {
                setRailExpanded(true);
            } else {
                mainHandler.post(() -> {
                    View focused = getCurrentFocus();
                    if (focused == null || !isViewInsideRail(focused)) {
                        setRailExpanded(false);
                    }
                });
            }
        };

        for (LinearLayout btn : railButtons) {
            btn.setOnFocusChangeListener(railFocusListener);
        }

        applyRailSectionOrder();

        railAccount.setOnClickListener(v -> openAccountOverlay());
        bindRailSectionButton(railSearch, "search", NavigationStack.Section.SEARCH);
        bindRailSectionButton(railHome, "home", NavigationStack.Section.HOME);
        bindRailSectionButton(railShorts, "shorts", NavigationStack.Section.SHORTS);
        bindRailSectionButton(railMusic, "music", NavigationStack.Section.MUSIC);
        bindRailSectionButton(railSubscriptions, "subscriptions", NavigationStack.Section.SUBSCRIPTIONS);
        bindRailSectionButton(railPlaylists, "playlists", NavigationStack.Section.PLAYLISTS);
        bindRailSectionButton(railLibrary, "library", NavigationStack.Section.LIBRARY);
        bindRailSectionButton(railQueue, "queue", NavigationStack.Section.QUEUE);
        railNowPlaying.setOnClickListener(v -> expandMiniPlayerToFullscreen());
        railSettings.setOnClickListener(v -> selectSection(NavigationStack.Section.SETTINGS, true));

        btnRailActionRefresh.setOnClickListener(v -> {
            String key = activeRailDialogKey;
            closeRailActionDialog();
            refreshSectionFromRailMenu(key);
        });
        btnRailActionMoveUp.setOnClickListener(v -> {
            if (settings.moveRailSection(activeRailDialogKey, -1)) {
                settingsRepository.save(settings);
                applyRailSectionOrder();
            }
            closeRailActionDialog();
        });
        btnRailActionMoveDown.setOnClickListener(v -> {
            if (settings.moveRailSection(activeRailDialogKey, 1)) {
                settingsRepository.save(settings);
                applyRailSectionOrder();
            }
            closeRailActionDialog();
        });
        btnRailActionCancel.setOnClickListener(v -> closeRailActionDialog());

        railHome.requestFocus();
    }

    private void bindRailSectionButton(LinearLayout btn, String key, NavigationStack.Section section) {
        btn.setOnClickListener(v -> selectSection(section, true));
        btn.setOnLongClickListener(v -> {
            openRailActionDialog(key, section);
            return true;
        });
    }

    private void applyRailSectionOrder() {
        if (railDynamicGroup == null) {
            return;
        }
        railDynamicGroup.removeAllViews();
        for (String key : settings.getRailSectionOrder()) {
            LinearLayout view = getRailButtonForKey(key);
            if (view != null) {
                railDynamicGroup.addView(view);
            }
        }
    }

    @Nullable
    private LinearLayout getRailButtonForKey(String key) {
        switch (key) {
            case "search":
                return railSearch;
            case "home":
                return railHome;
            case "shorts":
                return railShorts;
            case "music":
                return railMusic;
            case "subscriptions":
                return railSubscriptions;
            case "playlists":
                return railPlaylists;
            case "library":
                return railLibrary;
            case "queue":
                return railQueue;
            default:
                return null;
        }
    }

    private void openRailActionDialog(String key, NavigationStack.Section section) {
        activeRailDialogKey = key;
        railActionDialogTitle.setText(getString(R.string.rail_menu_title, getRailTitleForKey(key)));
        selectSection(section, true);
        railActionDialogOverlay.setVisibility(View.VISIBLE);
        syncOverlayFocusContainment();
        btnRailActionRefresh.requestFocus();
    }

    private void closeRailActionDialog() {
        LinearLayout target = getRailButtonForKey(activeRailDialogKey);
        railActionDialogOverlay.setVisibility(View.GONE);
        syncOverlayFocusContainment();
        if (target != null) {
            target.requestFocus();
        } else {
            railHome.requestFocus();
        }
    }

    private void refreshSectionFromRailMenu(String key) {
        switch (key) {
            case "home":
                homeRefreshSeed++;
                selectSection(NavigationStack.Section.HOME, false);
                break;
            case "shorts":
                shortsRefreshSeed++;
                selectSection(NavigationStack.Section.SHORTS, false);
                break;
            case "music":
                musicRefreshSeed++;
                selectSection(NavigationStack.Section.MUSIC, false);
                break;
            case "playlists":
                playlistsRefreshSeed++;
                selectSection(NavigationStack.Section.PLAYLISTS, false);
                break;
            case "subscriptions":
                selectSection(NavigationStack.Section.SUBSCRIPTIONS, false);
                break;
            case "library":
                selectSection(NavigationStack.Section.LIBRARY, false);
                break;
            case "queue":
                selectSection(NavigationStack.Section.QUEUE, false);
                break;
            default:
                reloadCurrentSection();
                break;
        }
    }

    private String getRailTitleForKey(String key) {
        switch (key) {
            case "search":
                return getString(R.string.nav_search);
            case "shorts":
                return getString(R.string.nav_shorts);
            case "music":
                return getString(R.string.nav_music);
            case "subscriptions":
                return getString(R.string.nav_subscriptions);
            case "playlists":
                return getString(R.string.nav_playlists);
            case "library":
                return getString(R.string.nav_library);
            case "queue":
                return getString(R.string.nav_queue);
            case "home":
            default:
                return getString(R.string.nav_home);
        }
    }

    private boolean isViewInsideRail(View view) {
        for (LinearLayout btn : railButtons) {
            if (btn == view) {
                return true;
            }
        }
        return view == navRail;
    }

    private void setRailExpanded(boolean expanded) {
        if (railExpanded == expanded) {
            return;
        }
        railExpanded = expanded;
        int widthDp = expanded ? 184 : 60;
        ViewGroup.LayoutParams lp = navRail.getLayoutParams();
        lp.width = dpToPx(widthDp);
        navRail.setLayoutParams(lp);

        int vis = expanded ? View.VISIBLE : View.GONE;
        for (TextView label : railLabels) {
            if (label != null) {
                label.setVisibility(vis);
            }
        }
    }

    private void setupSearch() {
        KeyboardAdapter keyboardAdapter = new KeyboardAdapter(key -> {
            String current = searchInput.getText().toString();
            if (KeyboardAdapter.KEY_BACKSPACE.equals(key)) {
                if (!current.isEmpty()) {
                    searchInput.setText(current.substring(0, current.length() - 1));
                    searchInput.setSelection(searchInput.getText().length());
                }
            } else {
                searchInput.append(key.toLowerCase(Locale.ROOT));
            }
        });
        keyboardAdapter.setOnKeyLongClickListener((key, anchor) -> maybeShowAccentPopup(key));
        keyboardGrid.setLayoutManager(new GridLayoutManager(this, 7));
        keyboardGrid.setAdapter(keyboardAdapter);

        findViewById(R.id.btnKeySpace).setOnClickListener(v -> searchInput.append(" "));
        findViewById(R.id.btnKeyClear).setOnClickListener(v -> {
            searchInput.setText("");
            searchContinuationToken = null;
            activeSearchQuery = "";
            searchResultsLabel.setVisibility(View.GONE);
            searchResultsRecycler.setVisibility(View.GONE);
            searchWatchedLabel.setVisibility(View.GONE);
            searchWatchedRecycler.setVisibility(View.GONE);
            searchShortsLabel.setVisibility(View.GONE);
            searchShortsRecycler.setVisibility(View.GONE);
            refreshRecentSearches();
        });
        findViewById(R.id.btnKeyGo).setOnClickListener(v -> executeSearch(searchInput.getText().toString()));
        btnKeySymbols.setOnClickListener(v -> {
            boolean symbols = keyboardAdapter.toggleSymbolsMode();
            btnKeySymbols.setText(symbols
                    ? R.string.search_keyboard_mode_abc
                    : R.string.search_keyboard_mode_123);
        });
        btnVoiceSearch.setOnClickListener(v -> launchVoiceSearch());
        syncVoiceLangButton();
        btnVoiceLang.setOnClickListener(v -> {
            String nextLang = PlayerSettings.VOICE_LANG_EN.equals(settings.getVoiceSearchLanguage())
                    ? PlayerSettings.VOICE_LANG_ES
                    : PlayerSettings.VOICE_LANG_EN;
            settings.setVoiceSearchLanguage(nextLang);
            settingsRepository.save(settings);
            syncVoiceLangButton();
        });

        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                executeSearch(searchInput.getText().toString());
                return true;
            }
            return false;
        });

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                mainHandler.removeCallbacks(suggestDebounceRunnable);
                if (s == null || s.toString().trim().isEmpty()) {
                    refreshRecentSearches();
                } else {
                    mainHandler.postDelayed(suggestDebounceRunnable, 280);
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        attachPillFocusTextContrast(
                btnKeySymbols,
                findViewById(R.id.btnKeySpace),
                findViewById(R.id.btnKeyClear),
                findViewById(R.id.btnKeyGo)
        );
    }

    private void syncVoiceLangButton() {
        if (btnVoiceLang == null) {
            return;
        }
        boolean en = PlayerSettings.VOICE_LANG_EN.equals(settings.getVoiceSearchLanguage());
        btnVoiceLang.setText(en ? R.string.voice_lang_en : R.string.voice_lang_es);
    }

    private boolean maybeShowAccentPopup(String key) {
        String[] choices;
        switch (key) {
            case "N":
                choices = new String[]{"Ñ", "N"};
                break;
            case "A":
                choices = new String[]{"Á", "A"};
                break;
            case "E":
                choices = new String[]{"É", "E"};
                break;
            case "I":
                choices = new String[]{"Í", "I"};
                break;
            case "O":
                choices = new String[]{"Ó", "O"};
                break;
            case "U":
                choices = new String[]{"Ú", "Ü", "U"};
                break;
            default:
                return false;
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        int pad = dpToPx(14);
        row.setPadding(pad, pad, pad, pad);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.keyboard_accent_title))
                .setView(row)
                .create();
        for (int i = 0; i < choices.length; i++) {
            String letter = choices[i];
            Button btn = new Button(this);
            btn.setText(letter);
            btn.setAllCaps(false);
            btn.setTextSize(16f);
            btn.setBackgroundResource(R.drawable.bg_prompt_pill);
            btn.setTextColor(ContextCompat.getColor(this, R.color.yt_text_primary));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dpToPx(48), dpToPx(44));
            if (i < choices.length - 1) {
                lp.setMarginEnd(dpToPx(10));
            }
            btn.setLayoutParams(lp);
            attachPillFocusTextContrast(btn);
            btn.setOnClickListener(v -> {
                searchInput.append(letter.toLowerCase(Locale.ROOT));
                dialog.dismiss();
            });
            row.addView(btn);
            if (i == 0) {
                row.post(btn::requestFocus);
            }
        }
        dialog.show();
        return true;
    }

    private void launchVoiceSearch() {
        String speechTag = PlayerSettings.VOICE_LANG_EN.equals(settings.getVoiceSearchLanguage())
                ? "en-US" : "es-AR";
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechTag);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, speechTag);
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.search_hint));
        try {
            voiceSearchLauncher.launch(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.voice_search_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    private void setupPlayer() {
        fullPlayerView.setPlayer(playerController.getExoPlayer());

        miniPlayerView = new PlayerView(this);
        miniPlayerView.setUseController(false);
        miniPlayerSurfaceHost.addView(miniPlayerView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        playerController.setCallback(new PopTubePlayerController.Callback() {
            @Override
            public void onPlaybackStateChanged(int playbackState, boolean isPlaying) {
                mainHandler.post(() -> {
                    playerLoadingSpinner.setVisibility(
                            playbackState == Player.STATE_BUFFERING ? View.VISIBLE : View.GONE);
                    pillPlayPause.setImageResource(isPlaying ? R.drawable.ic_pause : R.drawable.ic_play);
                    
                    if (playbackState == Player.STATE_BUFFERING && isShortsPlayerActive) {
                        mainHandler.removeCallbacks(shortsBufferDowngradeRunnable);
                        mainHandler.postDelayed(shortsBufferDowngradeRunnable, 2500L);
                    } else if (playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED) {
                        mainHandler.removeCallbacks(shortsBufferDowngradeRunnable);
                    }

                    if (playbackState == Player.STATE_READY && isMusicSongMode && !isAsmrBlackMode) {
                        playerBlackCurtain.setVisibility(View.GONE);
                    }
                });
            }

            @Override
            public void onVideoSizeChanged(int width, int height) {
            }

            @Override
            public void onRenderedFirstFrame() {
                mainHandler.post(() -> {
                    if (!isAsmrBlackMode) {
                        playerBlackCurtain.setVisibility(View.GONE);
                    }
                });
            }

            @Override
            public void onPlayerError(@NonNull String message) {
                mainHandler.post(() -> {
                    String lowerMsg = message.toLowerCase(Locale.ROOT);
                    boolean looksLikeSourceError = lowerMsg.contains("source error")
                            || message.contains("403")
                            || lowerMsg.contains("http")
                            || lowerMsg.contains("response code");
                    if (looksLikeSourceError && !usedVrFallbackForCurrentVideo && currentPlayingMedia != null) {
                        usedVrFallbackForCurrentVideo = true;
                        final MediaItem snapshot = currentPlayingMedia;
                        final long resumePos = Math.max(0L, playerController.getExoPlayer().getCurrentPosition());
                        final SubtitleTrack prevSub = playerController.getCurrentSubtitle();
                        final PlaybackInfo prevInfo = playerController.getCurrentPlaybackInfo();
                        executor.execute(() -> {
                            try {
                                PlaybackInfo vrInfo = extractorService.extractPlaybackInfoVrFallback(snapshot.getVideoId());
                                if (vrInfo.getSubtitles().isEmpty()
                                        && prevInfo != null && !prevInfo.getSubtitles().isEmpty()) {
                                    vrInfo.setSubtitles(prevInfo.getSubtitles());
                                } else {
                                    vrInfo.setSubtitles(SubtitleCacheHelper.filterAndValidateAll(
                                            MainActivity.this, vrInfo.getSubtitles()));
                                }
                                mainHandler.post(() -> {
                                    if (currentPlayingMedia == null
                                            || !snapshot.getVideoId().equals(currentPlayingMedia.getVideoId())) {
                                        return;
                                    }
                                    playerController.play(
                                            vrInfo, settings, null, null, prevSub, resumePos, isMusicSongMode);
                                    hasSubtitlesAvailable = !vrInfo.getSubtitles().isEmpty();
                                    refreshOsdLayout();
                                });
                            } catch (Exception fallbackErr) {
                                mainHandler.post(() -> {
                                    if (currentPlayingMedia == null
                                            || !snapshot.getVideoId().equals(currentPlayingMedia.getVideoId())) {
                                        return;
                                    }
                                    playerLoadingSpinner.setVisibility(View.GONE);
                                    if (!isAsmrBlackMode) {
                                        playerBlackCurtain.setVisibility(View.GONE);
                                    }
                                    String errMsg = fallbackErr.getMessage() != null
                                            ? fallbackErr.getMessage() : message;
                                    Toast.makeText(MainActivity.this,
                                            getString(R.string.player_error, errMsg), Toast.LENGTH_LONG).show();
                                });
                            }
                        });
                        return;
                    }
                    PlaybackInfo curInfo = playerController.getCurrentPlaybackInfo();
                    if (looksLikeSourceError && !usedHlsFallbackForCurrentVideo && curInfo != null
                            && curInfo.getHlsUrl() != null && !curInfo.getHlsUrl().isEmpty()
                            && currentPlayingMedia != null) {
                        usedHlsFallbackForCurrentVideo = true;
                        long resumePos = Math.max(0L, playerController.getExoPlayer().getCurrentPosition());
                        SubtitleTrack prevSub = playerController.getCurrentSubtitle();
                        PlaybackInfo hlsOnly = new PlaybackInfo();
                        hlsOnly.setVideoId(curInfo.getVideoId());
                        hlsOnly.setTitle(curInfo.getTitle());
                        hlsOnly.setChannelName(curInfo.getChannelName());
                        hlsOnly.setChannelId(curInfo.getChannelId());
                        hlsOnly.setDurationSeconds(curInfo.getDurationSeconds());
                        hlsOnly.setLive(true);
                        hlsOnly.setHlsUrl(curInfo.getHlsUrl());
                        hlsOnly.setSubtitles(curInfo.getSubtitles());
                        hlsOnly.setRelatedItems(curInfo.getRelatedItems());
                        playerController.play(hlsOnly, settings, null, null, prevSub, resumePos, isMusicSongMode);
                        return;
                    }
                    if (playerController.getCurrentSubtitle() != null && !looksLikeSourceError) {
                        playerController.switchSubtitle(null, settings);
                        if (!isAsmrBlackMode) {
                            playerBlackCurtain.setVisibility(View.GONE);
                        }
                        Toast.makeText(MainActivity.this,
                                R.string.subtitle_fallback_toast, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    playerLoadingSpinner.setVisibility(View.GONE);
                    if (!isAsmrBlackMode) {
                        playerBlackCurtain.setVisibility(View.GONE);
                    }
                    Toast.makeText(MainActivity.this,
                            getString(R.string.player_error, message), Toast.LENGTH_LONG).show();
                });
            }

            @Override
            public void onMediaEnded() {
                mainHandler.post(() -> {
                    persistCurrentWatchProgress(true);
                    if (!settings.isAutoplayEnabledForSource(currentPlaybackSource)) {
                        return;
                    }
                    MediaItem nextTrack = mixQueueManager.advanceNext(true);
                    if (nextTrack != null) {
                        if (mixQueueManager.getRepeatMode() == MixQueueManager.RepeatMode.ONE
                                && currentPlayingMedia != null
                                && nextTrack.getVideoId().equals(currentPlayingMedia.getVideoId())) {
                            playerController.seekToMs(0L);
                            playerController.resume();
                        } else {
                            playMediaItemInternal(nextTrack, false, 0L, isMusicSongMode);
                            maybePrefetchMixContinuation();
                        }
                        return;
                    }
                    PlaybackInfo info = playerController.getCurrentPlaybackInfo();
                    if (info != null && info.getRelatedItems() != null && !info.getRelatedItems().isEmpty()) {
                        playMediaItem(info.getRelatedItems().get(0));
                    }
                });
            }
        });

        osdSeekBar.setMax(1000);
        osdSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    long duration = playerController.getExoPlayer().getDuration();
                    if (duration > 0) {
                        long target = (duration * progress) / 1000L;
                        osdTimeCurrent.setText(YouTubeExtractorService.formatDuration(target / 1000L));
                    }
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                isSeekingFromBar = true;
                resetOsdAutoHide();
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                isSeekingFromBar = false;
                long duration = playerController.getExoPlayer().getDuration();
                if (duration > 0) {
                    long target = (duration * seekBar.getProgress()) / 1000L;
                    playerController.seekToMs(target);
                }
                resetOsdAutoHide();
            }
        });

        pillPrev.setOnClickListener(v -> {
            long pos = playerController.getExoPlayer().getCurrentPosition();
            if (pos > 5000L) {
                playerController.seekToMs(0);
            } else {
                MediaItem prev = mixQueueManager.goPrevious();
                if (prev != null && currentPlayingMedia != null
                        && !prev.getVideoId().equals(currentPlayingMedia.getVideoId())) {
                    playMediaItemInternal(prev, false, 0L, isMusicSongMode);
                } else {
                    List<MediaItem> history = historyRepository.getWatchHistory();
                    if (history.size() > 1) {
                        playMediaItem(history.get(1));
                    } else {
                        playerController.seekToMs(0);
                    }
                }
            }
            resetOsdAutoHide();
        });
        pillPlayPause.setOnClickListener(v -> {
            boolean nowPlaying = playerController.togglePlayPause();
            pillPlayPause.setImageResource(nowPlaying ? R.drawable.ic_pause : R.drawable.ic_play);
            resetOsdAutoHide();
        });
        pillNext.setOnClickListener(v -> {
            MediaItem nextTrack = mixQueueManager.advanceNext(false);
            if (nextTrack != null) {
                playMediaItemInternal(nextTrack, false, 0L, isMusicSongMode);
                maybePrefetchMixContinuation();
            } else {
                PlaybackInfo info = playerController.getCurrentPlaybackInfo();
                if (info != null && info.getRelatedItems() != null && !info.getRelatedItems().isEmpty()) {
                    playMediaItem(info.getRelatedItems().get(0));
                }
            }
            resetOsdAutoHide();
        });
        pillMediaMode.setOnClickListener(v -> openMediaModeDrawer());
        btnPromptVideo.setOnClickListener(v -> {
            hideMediaModePrompt();
            applyMediaModeChoice("mode_video");
        });
        btnPromptSong.setOnClickListener(v -> {
            hideMediaModePrompt();
            applyMediaModeChoice("mode_song");
        });
        btnPromptLyrics.setOnClickListener(v -> {
            hideMediaModePrompt();
            applyMediaModeChoice("mode_lyrics");
        });
        pillQueue.setOnClickListener(v -> openQueueDrawer());
        pillSubscribe.setOnClickListener(v -> toggleCurrentChannelSubscription());
        pillDescription.setOnClickListener(v -> openDescriptionDrawer());
        pillAudioLang.setOnClickListener(v -> openAudioTrackDrawer());
        pillQuality.setOnClickListener(v -> openQualityDrawer());
        pillCaptions.setOnClickListener(v -> openCaptionsDrawer());
        pillSpeed.setOnClickListener(v -> openSpeedDrawer());
        pillSleep.setOnClickListener(v -> openSleepTimerDrawer());
        pillScreenOff.setOnClickListener(v -> toggleAsmrBlackVideoMode());
        pillStats.setOnClickListener(v -> openStatsDrawer());
        pillAutoplay.setOnClickListener(v -> toggleCurrentSourceAutoplay());
        pillAutoplay.setOnLongClickListener(v -> {
            openAutoplayDrawer();
            return true;
        });
        pillMore.setOnClickListener(v -> openMoreToolsDrawer());
        pillChapters.setOnClickListener(v -> openChaptersDrawer());
        pillSave.setOnClickListener(v -> openSavePlaylistDrawer());
        pillLike.setOnClickListener(v -> toggleLikeCurrentVideo());
        pillDislike.setOnClickListener(v -> toggleDislikeCurrentVideo());
        pillComments.setOnClickListener(v -> openCommentsDrawer());
        pillPip.setOnClickListener(v -> enterMiniPlayerMode());

        setupShortsPlayerControls();

        btnPipExpand.setOnClickListener(v -> expandMiniPlayerToFullscreen());
        btnPipMove.setOnClickListener(v -> cyclePipCorner());
        btnPipClose.setOnClickListener(v -> closePlayerCompletely());
        applyPipCorner(settings.getPipCorner());
    }

    private void setupBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (videoContextMenuOverlay != null && videoContextMenuOverlay.getVisibility() == View.VISIBLE) {
                    closeVideoContextMenu();
                    return;
                }
                if (accountOverlay.getVisibility() == View.VISIBLE) {
                    closeAccountOverlay();
                    return;
                }
                if (railActionDialogOverlay.getVisibility() == View.VISIBLE) {
                    closeRailActionDialog();
                    return;
                }
                if (playerRightDrawer.getVisibility() == View.VISIBLE) {
                    handleDrawerBack();
                    return;
                }
                if (playerOverlay.getVisibility() == View.VISIBLE) {
                    if (isShortsPlayerActive) {
                        closePlayerCompletely();
                    } else if (playerLoadingSpinner.getVisibility() == View.VISIBLE) {
                        closePlayerCompletely();
                    } else if (osdContainer.getVisibility() == View.VISIBLE) {
                        hideOsd();
                    } else if (settings.isBackEntersPip()) {
                        enterMiniPlayerMode();
                    } else {
                        closePlayerCompletely();
                    }
                    return;
                }
                NavigationStack.Section currentBeforeBack = navigationStack.getCurrent();
                if (browseContainer.getVisibility() == View.VISIBLE && !subBrowseStack.isEmpty()) {
                    ++activeLoadToken;
                    List<ShelfSection> prevShelves = subBrowseStack.pop();
                    hideBrowseStatus();
                    shelvesRecyclerView.scrollToPosition(0);
                    shelfAdapter.submitList(prevShelves);
                    shelvesRecyclerView.post(() -> shelvesRecyclerView.requestFocus());
                    return;
                }
                NavigationStack.Section previous = navigationStack.popBack();
                if (previous != null) {
                    applySectionUi(previous, false);
                    return;
                }
                if (isMiniPlayerActive) {
                    closePlayerCompletely();
                    return;
                }
                if (!isFocusInsideNavRail()) {
                    focusActiveRailItem();
                    return;
                }
                if (settings.isConfirmExitOnBack()) {
                    long now = android.os.SystemClock.elapsedRealtime();
                    if (now - lastBackExitPromptAtMs > 2200L) {
                        lastBackExitPromptAtMs = now;
                        Toast.makeText(MainActivity.this, R.string.back_confirm_exit_toast, Toast.LENGTH_SHORT).show();
                        return;
                    }
                }
                finish();
            }
        });
    }

    private long lastBackExitPromptAtMs = 0L;

    private boolean isFocusInsideNavRail() {
        View cur = getCurrentFocus();
        if (cur == null || navRail == null) {
            return false;
        }
        android.view.ViewParent p = cur.getParent();
        if (cur == navRail) {
            return true;
        }
        while (p != null) {
            if (p == navRail) {
                return true;
            }
            p = p.getParent();
        }
        return false;
    }

    private void focusActiveRailItem() {
        NavigationStack.Section current = navigationStack.getCurrent();
        View target = railHome;
        if (current != null) {
            switch (current) {
                case SEARCH:
                    target = railSearch;
                    break;
                case SHORTS:
                    target = railShorts;
                    break;
                case MUSIC:
                    target = railMusic;
                    break;
                case SUBSCRIPTIONS:
                    target = railSubscriptions;
                    break;
                case PLAYLISTS:
                    target = railPlaylists;
                    break;
                case LIBRARY:
                    target = railLibrary;
                    break;
                case QUEUE:
                    target = railQueue;
                    break;
                case SETTINGS:
                    target = railSettings;
                    break;
                case HOME:
                default:
                    target = railHome;
                    break;
            }
        }
        if (target != null) {
            target.requestFocus();
        } else if (navRail != null) {
            navRail.requestFocus();
        }
    }

    private void selectSection(NavigationStack.Section section, boolean recordHistory) {
        subBrowseStack.clear();
        if (recordHistory) {
            navigationStack.navigateTo(section);
        }
        applySectionUi(section, true);
    }

    private void applySectionUi(NavigationStack.Section section, boolean focusContent) {
        if (section != NavigationStack.Section.QUEUE && shelfAdapter != null) {
            shelfAdapter.setActivePlayingVideoId("");
        }
        railSearch.setSelected(section == NavigationStack.Section.SEARCH);
        railHome.setSelected(section == NavigationStack.Section.HOME);
        railShorts.setSelected(section == NavigationStack.Section.SHORTS);
        railMusic.setSelected(section == NavigationStack.Section.MUSIC);
        railSubscriptions.setSelected(section == NavigationStack.Section.SUBSCRIPTIONS);
        railPlaylists.setSelected(section == NavigationStack.Section.PLAYLISTS);
        railLibrary.setSelected(section == NavigationStack.Section.LIBRARY);
        railQueue.setSelected(section == NavigationStack.Section.QUEUE);
        railSettings.setSelected(section == NavigationStack.Section.SETTINGS);

        browseContainer.setVisibility(View.GONE);
        searchContainer.setVisibility(View.GONE);
        settingsContainer.setVisibility(View.GONE);
        browseBannerNote.setVisibility(View.GONE);
        chipsRecyclerView.setVisibility(View.GONE);

        switch (section) {
            case SEARCH:
                searchContainer.setVisibility(View.VISIBLE);
                refreshRecentSearches();
                if (focusContent) {
                    keyboardGrid.requestFocus();
                }
                break;
            case HOME: {
                browseContainer.setVisibility(View.VISIBLE);
                boolean showChips = settings.isShowCategoryChips();
                if (showChips) {
                    chipsRecyclerView.setVisibility(View.VISIBLE);
                    if (chipAdapter.getItemCount() == 0) {
                        chipAdapter.submitList(InnerTubeClient.defaultHomeChips(currentChipParams));
                    }
                    railHome.setNextFocusRightId(R.id.chipsRecyclerView);
                    if (btnTopBrowseSearch != null) {
                        btnTopBrowseSearch.setNextFocusDownId(R.id.chipsRecyclerView);
                    }
                } else {
                    currentChipParams = "";
                    railHome.setNextFocusRightId(R.id.shelvesRecyclerView);
                    if (btnTopBrowseSearch != null) {
                        btnTopBrowseSearch.setNextFocusDownId(R.id.shelvesRecyclerView);
                    }
                }
                loadHomeFeed(currentChipParams);
                if (focusContent) {
                    if (showChips && chipsRecyclerView.getChildCount() > 0) {
                        chipsRecyclerView.requestFocus();
                    } else if (!showChips) {
                        restoreBrowseFocusAfterLoad = true;
                        shelvesRecyclerView.requestFocus();
                    }
                }
                break;
            }
            case SHORTS:
                browseContainer.setVisibility(View.VISIBLE);
                railShorts.setNextFocusRightId(R.id.shelvesRecyclerView);
                if (btnTopBrowseSearch != null) {
                    btnTopBrowseSearch.setNextFocusDownId(R.id.shelvesRecyclerView);
                }
                loadShortsFeed();
                break;
            case MUSIC: {
                browseContainer.setVisibility(View.VISIBLE);
                boolean showChips = settings.isShowCategoryChips();
                if (showChips) {
                    chipsRecyclerView.setVisibility(View.VISIBLE);
                    chipAdapter.submitList(YouTubeMusicClient.defaultMoodChips(currentMusicMoodParams));
                    railMusic.setNextFocusRightId(R.id.chipsRecyclerView);
                    if (btnTopBrowseSearch != null) {
                        btnTopBrowseSearch.setNextFocusDownId(R.id.chipsRecyclerView);
                    }
                } else {
                    currentMusicMoodParams = YouTubeMusicClient.MOOD_ALL;
                    railMusic.setNextFocusRightId(R.id.shelvesRecyclerView);
                    if (btnTopBrowseSearch != null) {
                        btnTopBrowseSearch.setNextFocusDownId(R.id.shelvesRecyclerView);
                    }
                }
                loadMusicHome(currentMusicMoodParams);
                if (focusContent) {
                    if (showChips && chipsRecyclerView.getChildCount() > 0) {
                        chipsRecyclerView.requestFocus();
                    } else if (!showChips) {
                        shelvesRecyclerView.requestFocus();
                    }
                }
                break;
            }
            case SUBSCRIPTIONS:
                browseContainer.setVisibility(View.VISIBLE);
                railSubscriptions.setNextFocusRightId(R.id.shelvesRecyclerView);
                if (btnTopBrowseSearch != null) {
                    btnTopBrowseSearch.setNextFocusDownId(R.id.shelvesRecyclerView);
                }
                loadSubscriptionsFeed();
                break;
            case PLAYLISTS:
                browseContainer.setVisibility(View.VISIBLE);
                railPlaylists.setNextFocusRightId(R.id.shelvesRecyclerView);
                if (btnTopBrowseSearch != null) {
                    btnTopBrowseSearch.setNextFocusDownId(R.id.shelvesRecyclerView);
                }
                loadPlaylistsFeed();
                break;
            case LIBRARY:
                browseContainer.setVisibility(View.VISIBLE);
                if (btnTopBrowseSearch != null) {
                    btnTopBrowseSearch.setNextFocusDownId(R.id.shelvesRecyclerView);
                }
                railLibrary.setNextFocusRightId(R.id.shelvesRecyclerView);
                loadLibrary();
                break;
            case QUEUE:
                browseContainer.setVisibility(View.VISIBLE);
                loadQueueSection();
                if (focusContent && !mixQueueManager.getQueueSnapshot().isEmpty()) {
                    chipsRecyclerView.requestFocus();
                }
                break;
            case SETTINGS:
                settingsContainer.setVisibility(View.VISIBLE);
                railSettings.setNextFocusRightId(R.id.settingsCategoriesRecycler);
                settingCategoryAdapter.submitList(buildSettingCategories());
                refreshSettingsRows();
                if (focusContent) {
                    settingsCategoriesRecycler.requestFocus();
                }
                break;
        }
    }

    private void reloadCurrentSection() {
        applySectionUi(navigationStack.getCurrent(), false);
    }

    private void loadHomeFeed(String chipParams) {
        final long token = ++activeLoadToken;
        showBrowseLoading();
        Locale locale = Locale.getDefault();
        final java.util.concurrent.atomic.AtomicBoolean deliveredStage1 = new java.util.concurrent.atomic.AtomicBoolean(false);
        executor.execute(() -> {
            try {
                String accessToken = getValidAccessToken();
                List<MediaItem> recentHistory = getRecentHistoryItems(25);
                List<String> recentSearches = (settings.isSaveSearchHistoryLocally() && historyRepository != null)
                        ? historyRepository.getSearchHistory() : new ArrayList<>();
                InnerTubeClient.PartialHomeListener partialListener = partial -> {
                    List<ShelfSection> stage1 = filterShelves(partial.getShelves());
                    if (stage1.isEmpty()) {
                        return;
                    }
                    mainHandler.post(() -> {
                        if (token != activeLoadToken || navigationStack.getCurrent() != NavigationStack.Section.HOME) {
                            return;
                        }
                        if (deliveredStage1.compareAndSet(false, true)) {
                            chipAdapter.submitList(partial.getChips());
                            hideBrowseStatus();
                            shelvesRecyclerView.scrollToPosition(0);
                            shelfAdapter.submitList(stage1);
                            if (restoreBrowseFocusAfterLoad) {
                                restoreBrowseFocusAfterLoad = false;
                                focusFirstShelfCardWhenReady(token, 0);
                            }
                        }
                    });
                };
                HomeFeedResult result = innerTubeClient.fetchHomeFeed(
                        accessToken, getRecentHistoryVideoIds(20), recentHistory, recentSearches,
                        chipParams, locale.getLanguage(), getEffectiveCountryCode(),
                        settings.isHideShorts(), homeRefreshSeed, partialListener);
                List<ShelfSection> filtered = filterShelves(result.getShelves());
                mainHandler.post(() -> {
                    if (token != activeLoadToken || navigationStack.getCurrent() != NavigationStack.Section.HOME) {
                        return;
                    }
                    if (filtered.isEmpty()) {
                        if (!deliveredStage1.get()) {
                            chipAdapter.submitList(result.getChips());
                            showBrowseMessage(getString(R.string.error_loading_feed), true);
                        }
                    } else if (deliveredStage1.get()) {
                        shelfAdapter.mergeIncrementalShelves(filtered, shelvesRecyclerView);
                    } else {
                        chipAdapter.submitList(result.getChips());
                        hideBrowseStatus();
                        shelvesRecyclerView.scrollToPosition(0);
                        shelfAdapter.submitList(filtered);
                        if (restoreBrowseFocusAfterLoad) {
                            restoreBrowseFocusAfterLoad = false;
                            focusFirstShelfCardWhenReady(token, 0);
                        }
                    }
                });
            } catch (Exception e) {
                Log.e("PopTube", "loadHomeFeed failed", e);
                mainHandler.post(() -> {
                    if (token == activeLoadToken && navigationStack.getCurrent() == NavigationStack.Section.HOME
                            && !deliveredStage1.get()) {
                        showBrowseMessage(getString(R.string.error_loading_feed), true);
                    }
                });
            }
        });
    }

    private void focusFirstShelfCardWhenReady(long token, int attempt) {
        shelvesRecyclerView.post(() -> {
            if (token != activeLoadToken || navigationStack.getCurrent() != NavigationStack.Section.HOME) {
                return;
            }
            if (!browseContainer.isShown() || playerOverlay.getVisibility() == View.VISIBLE) {
                return;
            }
            RecyclerView.ViewHolder rowVh = shelvesRecyclerView.findViewHolderForAdapterPosition(0);
            if (rowVh != null) {
                RecyclerView rowRecycler = rowVh.itemView.findViewById(R.id.shelfCardsRecycler);
                RecyclerView.ViewHolder cardVh = rowRecycler != null ? rowRecycler.findViewHolderForAdapterPosition(0) : null;
                if (cardVh != null && cardVh.itemView.isFocusable()) {
                    cardVh.itemView.requestFocus();
                    return;
                }
            }
            if (attempt < 6) {
                mainHandler.postDelayed(() -> focusFirstShelfCardWhenReady(token, attempt + 1), 35L);
            } else {
                shelvesRecyclerView.requestFocus();
            }
        });
    }

    private void loadMusicHome(String moodParams) {
        final long token = ++activeLoadToken;
        showBrowseLoading();
        Locale locale = Locale.getDefault();
        executor.execute(() -> {
            try {
                String accessToken = getValidAccessToken();
                List<MediaItem> musicHistory = new ArrayList<>();
                HomeFeedResult result = musicClient.fetchMusicHome(
                        accessToken, moodParams, locale.getLanguage(), getEffectiveCountryCode(),
                        musicHistory, musicRefreshSeed);
                List<ShelfSection> filtered = filterShelves(result.getShelves());
                mainHandler.post(() -> {
                    if (token != activeLoadToken || navigationStack.getCurrent() != NavigationStack.Section.MUSIC) {
                        return;
                    }
                    if (!result.getChips().isEmpty()) {
                        chipAdapter.submitList(result.getChips());
                    }
                    if (filtered.isEmpty()) {
                        showBrowseMessage(getString(R.string.error_loading_feed), true);
                    } else {
                        hideBrowseStatus();
                        shelfAdapter.submitList(filtered);
                    }
                });
            } catch (Exception e) {
                Log.e("PopTube", "loadMusicHome failed", e);
                mainHandler.post(() -> {
                    if (token == activeLoadToken && navigationStack.getCurrent() == NavigationStack.Section.MUSIC) {
                        showBrowseMessage(getString(R.string.error_loading_feed), true);
                    }
                });
            }
        });
    }

    private void loadShortsFeed() {
        final long token = ++activeLoadToken;
        showBrowseLoading();
        Locale locale = Locale.getDefault();
        executor.execute(() -> {
            String accessToken = getValidAccessToken();
            List<MediaItem> recentHistory = getRecentHistoryItems(25);
            List<String> recentSearches = (settings.isSaveSearchHistoryLocally() && historyRepository != null)
                    ? historyRepository.getSearchHistory() : new ArrayList<>();
            HomeFeedResult result = innerTubeClient.fetchShortsFeed(
                    accessToken, getRecentHistoryVideoIds(12), recentHistory, recentSearches,
                    locale.getLanguage(), getEffectiveCountryCode(), shortsRefreshSeed);
            List<ShelfSection> shelves = result.getShelves();
            mainHandler.post(() -> {
                if (token != activeLoadToken || navigationStack.getCurrent() != NavigationStack.Section.SHORTS) {
                    return;
                }
                if (shelves.isEmpty()) {
                    showBrowseMessage(getString(R.string.section_shorts_empty), true);
                } else {
                    hideBrowseStatus();
                    shelfAdapter.submitList(shelves);
                }
            });
        });
    }

    private void loadPlaylistsFeed() {
        final long token = ++activeLoadToken;
        showBrowseLoading();
        Locale locale = Locale.getDefault();
        executor.execute(() -> {
            String accessToken = getValidAccessToken();
            HomeFeedResult result = innerTubeClient.fetchPlaylistsFeed(
                    accessToken, locale.getLanguage(), getEffectiveCountryCode(), playlistsRefreshSeed);
            List<ShelfSection> shelves = new ArrayList<>(result.getShelves());
            if (accessToken == null) {
                List<MediaItem> wl = accountRepository.getLocalWatchLater();
                if (!wl.isEmpty()) {
                    shelves.add(0, new ShelfSection(getString(R.string.section_library_watch_later), wl));
                }
            }
            mainHandler.post(() -> {
                if (token != activeLoadToken || navigationStack.getCurrent() != NavigationStack.Section.PLAYLISTS) {
                    return;
                }
                if (shelves.isEmpty()) {
                    showBrowseMessage(getString(R.string.section_playlists_empty), false);
                } else {
                    hideBrowseStatus();
                    shelfAdapter.submitList(shelves);
                }
            });
        });
    }

    private void loadSubscriptionsFeed() {
        final long token = ++activeLoadToken;
        AccountProfile active = accountRepository.getActiveSignedInAccount();
        if (active == null) {
            shelfAdapter.submitList(new ArrayList<>());
            showBrowseMessage(getString(R.string.section_subscriptions_empty), false);
            return;
        }
        showBrowseLoading();
        Locale locale = Locale.getDefault();
        executor.execute(() -> {
            try {
                String accessToken = getValidAccessToken();
                HomeFeedResult result = innerTubeClient.fetchSubscriptionsFeed(
                        accessToken, locale.getLanguage(), getEffectiveCountryCode());
                List<ShelfSection> filtered = filterShelves(result.getShelves());
                mainHandler.post(() -> {
                    if (token != activeLoadToken || navigationStack.getCurrent() != NavigationStack.Section.SUBSCRIPTIONS) {
                        return;
                    }
                    if (filtered.isEmpty()) {
                        shelfAdapter.submitList(new ArrayList<>());
                        showBrowseMessage(getString(R.string.section_subscriptions_empty_signed_in), true);
                    } else {
                        hideBrowseStatus();
                        shelfAdapter.submitList(filtered);
                    }
                });
            } catch (Exception e) {
                Log.e("PopTube", "loadSubscriptionsFeed failed", e);
                mainHandler.post(() -> {
                    if (token == activeLoadToken
                            && navigationStack.getCurrent() == NavigationStack.Section.SUBSCRIPTIONS) {
                        showBrowseMessage(getString(R.string.error_loading_feed), true);
                    }
                });
            }
        });
    }

    private void loadLibrary() {
        final long token = ++activeLoadToken;
        AccountProfile active = accountRepository.getActiveSignedInAccount();
        if (active == null) {
            loadLocalLibrary();
            return;
        }
        showBrowseLoading();
        Locale locale = Locale.getDefault();
        executor.execute(() -> {
            List<ShelfSection> combined = new ArrayList<>();
            List<ShelfSection> remoteShelves = new ArrayList<>();
            try {
                String accessToken = getValidAccessToken();
                HomeFeedResult remote = innerTubeClient.fetchAccountLibrary(
                        accessToken, locale.getLanguage(), getEffectiveCountryCode());
                remoteShelves.addAll(filterShelves(remote.getShelves()));
            } catch (Exception e) {
                Log.w("PopTube", "loadAccountLibrary remote failed", e);
            }
            for (ShelfSection rs : remoteShelves) {
                String t = rs.getTitle() != null ? rs.getTitle() : "";
                if ("Watch History".equalsIgnoreCase(t)) {
                    combined.add(new ShelfSection(getString(R.string.section_library_title), rs.getItems()));
                } else if ("Liked Videos".equalsIgnoreCase(t)) {
                    combined.add(new ShelfSection(getString(R.string.section_library_liked), rs.getItems()));
                } else {
                    combined.add(rs);
                }
            }
            appendLocalLibraryShelves(combined);
            mainHandler.post(() -> {
                if (token != activeLoadToken || navigationStack.getCurrent() != NavigationStack.Section.LIBRARY) {
                    return;
                }
                if (combined.isEmpty()) {
                    shelfAdapter.submitList(new ArrayList<>());
                    showBrowseMessage(getString(R.string.section_library_empty), false);
                } else {
                    hideBrowseStatus();
                    shelfAdapter.submitList(combined);
                }
            });
        });
    }

    private void loadLocalLibrary() {
        List<ShelfSection> sections = new ArrayList<>();
        appendLocalLibraryShelves(sections);
        if (sections.isEmpty()) {
            shelfAdapter.submitList(new ArrayList<>());
            showBrowseMessage(getString(R.string.section_library_empty), false);
        } else {
            hideBrowseStatus();
            shelfAdapter.submitList(sections);
        }
    }

    private void loadQueueSection() {
        ++activeLoadToken;
        List<MediaItem> queue = mixQueueManager.getQueueSnapshot();
        if (queue.isEmpty()) {
            chipsRecyclerView.setVisibility(View.GONE);
            railQueue.setNextFocusRightId(R.id.shelvesRecyclerView);
            if (btnTopBrowseSearch != null) {
                btnTopBrowseSearch.setNextFocusDownId(R.id.shelvesRecyclerView);
            }
            shelfAdapter.submitList(new ArrayList<>());
            showBrowseMessage(getString(R.string.queue_empty_msg), false);
            return;
        }
        List<CategoryChip> queueChips = new ArrayList<>();
        queueChips.add(new CategoryChip(getString(R.string.queue_play_all), "queue_play", true));
        queueChips.add(new CategoryChip(getString(R.string.queue_shuffle_chip), "queue_shuffle",
                mixQueueManager.isShuffleEnabled()));
        queueChips.add(new CategoryChip(getString(R.string.queue_clear_chip), "queue_clear", false));
        chipAdapter.submitList(queueChips);
        chipsRecyclerView.setVisibility(View.VISIBLE);
        railQueue.setNextFocusRightId(R.id.chipsRecyclerView);
        if (btnTopBrowseSearch != null) {
            btnTopBrowseSearch.setNextFocusDownId(R.id.chipsRecyclerView);
        }
        hideBrowseStatus();
        String playingId = currentPlayingMedia != null && currentPlayingMedia.getVideoId() != null
                ? currentPlayingMedia.getVideoId() : "";
        shelfAdapter.setActivePlayingVideoId(playingId);
        ShelfSection queueSection = new ShelfSection(getString(R.string.queue_section_title, queue.size()), queue);
        queueSection.setQueueStyle(true);
        shelfAdapter.submitList(java.util.Collections.singletonList(queueSection));
    }

    private void handleQueueActionChip(String params) {
        if ("queue_play".equals(params)) {
            playFromQueueIndex(0);
        } else if ("queue_shuffle".equals(params)) {
            mixQueueManager.toggleShuffle();
            loadQueueSection();
        } else if ("queue_clear".equals(params)) {
            mixQueueManager.clear();
            loadQueueSection();
            Toast.makeText(this, R.string.queue_toast_cleared, Toast.LENGTH_SHORT).show();
        }
    }

    private void playFromQueueIndex(int index) {
        MediaItem target = mixQueueManager.jumpTo(index);
        if (target == null || target.getVideoId() == null || target.getVideoId().isEmpty()) {
            return;
        }
        exitShortsPlayerState();
        isMusicContext = target.isMusicItem()
                || target.getMusicVideoType() == MediaItem.MusicVideoType.ATV
                || (target.getPlaylistId() != null && target.getPlaylistId().startsWith("RD"));
        boolean startSongMode = isMusicContext && settings.isPreferMusicSongMode();
        currentPlaybackSource = isMusicContext
                ? PlayerSettings.AUTOPLAY_SRC_MUSIC : PlayerSettings.AUTOPLAY_SRC_QUEUE;
        playMediaItemInternal(target, false, 0L, startSongMode);
    }

    private int findQueueIndexForItem(MediaItem item) {
        if (item == null) {
            return -1;
        }
        List<MediaItem> queue = mixQueueManager.getQueueSnapshot();
        for (int i = 0; i < queue.size(); i++) {
            if (queue.get(i) == item) {
                return i;
            }
        }
        String targetId = item.getVideoId();
        if (targetId != null && !targetId.isEmpty()) {
            for (int i = 0; i < queue.size(); i++) {
                if (targetId.equals(queue.get(i).getVideoId())) {
                    return i;
                }
            }
        }
        return -1;
    }

    private List<MediaItem> getRecentHistoryItems(int limit) {
        List<MediaItem> out = new ArrayList<>();
        if (historyRepository == null) {
            return out;
        }
        List<MediaItem> hist = historyRepository.getWatchHistory();
        for (int i = 0; i < hist.size() && out.size() < limit; i++) {
            MediaItem m = hist.get(i);
            if (m != null && m.getVideoId() != null && !m.getVideoId().isEmpty()) {
                out.add(m);
            }
        }
        return out;
    }

    private static boolean isLikelyMusicHistoryItem(MediaItem m) {
        String title = m.getTitle() != null ? m.getTitle().toLowerCase(Locale.ROOT) : "";
        String ch = m.getChannelName() != null ? m.getChannelName().toLowerCase(Locale.ROOT) : "";
        return ch.contains("- topic") || ch.contains("vevo") || title.contains("official music video")
                || title.contains("official audio") || title.contains("m/v") || title.contains("mv")
                || title.contains("lyrics") || title.contains("live session") || title.contains("tiny desk")
                || title.contains("feat.") || title.contains("ft.") || title.contains("remix");
    }

    private List<String> getRecentHistoryVideoIds(int limit) {
        List<String> out = new ArrayList<>();
        if (historyRepository == null) {
            return out;
        }
        List<MediaItem> hist = historyRepository.getWatchHistory();
        for (int i = 0; i < hist.size() && out.size() < limit; i++) {
            String vid = hist.get(i).getVideoId();
            if (vid != null && !vid.isEmpty()) {
                out.add(vid);
            }
        }
        return out;
    }

    private void appendLocalLibraryShelves(List<ShelfSection> sections) {
        List<MediaItem> liked = accountRepository.getLocalLikedVideos();
        if (!liked.isEmpty() && !hasShelfWithTitleOrAlias(
                sections, getString(R.string.section_library_liked), "Liked Videos")) {
            sections.add(new ShelfSection(getString(R.string.section_library_liked), liked));
        }
        List<MediaItem> watchLater = accountRepository.getLocalWatchLater();
        if (!watchLater.isEmpty() && !hasShelfWithTitleOrAlias(
                sections, getString(R.string.section_library_watch_later), "Watch Later")) {
            sections.add(new ShelfSection(getString(R.string.section_library_watch_later), watchLater));
        }
    }

    private boolean hasShelfWithTitleOrAlias(List<ShelfSection> sections, String... titles) {
        for (ShelfSection s : sections) {
            for (String t : titles) {
                if (t != null && t.equalsIgnoreCase(s.getTitle())) {
                    return true;
                }
            }
        }
        return false;
    }

    private void refreshRecentSearches() {
        if (!settings.isSaveSearchHistoryLocally()) {
            searchSuggestionsLabel.setVisibility(View.GONE);
            searchSuggestionsRecycler.setVisibility(View.GONE);
            suggestionAdapter.submitList(new ArrayList<>());
            return;
        }
        List<String> recent = historyRepository.getSearchHistory();
        List<CategoryChip> chips = new ArrayList<>();
        for (String q : recent) {
            chips.add(new CategoryChip(q, q, false));
        }
        boolean hasRecent = !chips.isEmpty();
        searchSuggestionsLabel.setText(R.string.search_recent_title);
        searchSuggestionsLabel.setVisibility(hasRecent ? View.VISIBLE : View.GONE);
        searchSuggestionsRecycler.setVisibility(hasRecent ? View.VISIBLE : View.GONE);
        suggestionAdapter.submitList(chips);
    }

    private void loadSearchSuggestions() {
        String query = searchInput.getText().toString().trim();
        if (query.isEmpty()) {
            return;
        }
        executor.execute(() -> {
            try {
                List<String> suggestions = innerTubeClient.fetchSearchSuggestions(query);
                mainHandler.post(() -> {
                    List<CategoryChip> chips = new ArrayList<>();
                    for (String s : suggestions) {
                        chips.add(new CategoryChip(s, s, false));
                    }
                    boolean hasSuggestions = !chips.isEmpty();
                    searchSuggestionsLabel.setText(R.string.search_suggestions_title);
                    searchSuggestionsLabel.setVisibility(hasSuggestions ? View.VISIBLE : View.GONE);
                    searchSuggestionsRecycler.setVisibility(hasSuggestions ? View.VISIBLE : View.GONE);
                    suggestionAdapter.submitList(chips);
                });
            } catch (Exception ignored) {
            }
        });
    }

    private void executeSearch(String rawQuery) {
        String query = rawQuery == null ? "" : rawQuery.trim();
        if (query.isEmpty()) {
            return;
        }
        activeSearchQuery = query;
        searchContinuationToken = null;
        searchLoadingMore = false;
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null && searchInput != null) {
            imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
        }
        if (settings.isSaveSearchHistoryLocally()) {
            historyRepository.recordSearch(query);
        }
        View goBtn = findViewById(R.id.btnKeyGo);
        if (goBtn != null && (getCurrentFocus() == null || !isDescendantOf(getCurrentFocus(), searchContainer))) {
            goBtn.requestFocus();
        }
        searchResultsLabel.setVisibility(View.GONE);
        searchResultsRecycler.setVisibility(View.GONE);
        searchWatchedLabel.setVisibility(View.GONE);
        searchWatchedRecycler.setVisibility(View.GONE);
        searchShortsLabel.setVisibility(View.GONE);
        searchShortsRecycler.setVisibility(View.GONE);
        searchProgress.setVisibility(View.VISIBLE);
        if (searchResultsScrollView != null) {
            searchResultsScrollView.scrollTo(0, 0);
        }
        Locale locale = Locale.getDefault();
        executor.execute(() -> {
            try {
                InnerTubeClient.SearchPageResult firstPage = innerTubeClient.searchFirstPage(
                        query, locale.getLanguage(), getEffectiveCountryCode());
                List<MediaItem> results = new ArrayList<>(firstPage.getItems());
                String contToken = firstPage.getContinuationToken();
                if (results.isEmpty()) {
                    results = extractorService.searchVideos(query);
                }
                List<MediaItem> filtered = filterItems(results);
                List<MediaItem> watchedMatches = collectMatchingWatchedHistory(query);
                List<MediaItem> shortResults = new ArrayList<>();
                if (!settings.isHideShorts()) {
                    for (MediaItem item : results) {
                        if (item.isShortForm()) {
                            shortResults.add(item);
                        }
                    }
                    if (shortResults.size() < 5) {
                        try {
                            List<MediaItem> extraShorts = innerTubeClient.search(
                                    query + " #shorts", locale.getLanguage(), getEffectiveCountryCode());
                            for (MediaItem s : extraShorts) {
                                if (s.getDurationSeconds() <= 90 && !containsVideoId(shortResults, s.getVideoId())) {
                                    shortResults.add(s);
                                }
                            }
                        } catch (Exception ignored) {
                        }
                    }
                }
                List<MediaItem> finalShorts = shortResults;
                mainHandler.post(() -> {
                    if (!query.equals(activeSearchQuery)) {
                        return;
                    }
                    searchProgress.setVisibility(View.GONE);
                    searchContinuationToken = contToken;
                    searchResultAdapter.submitList(filtered);
                    if (filtered.isEmpty()) {
                        searchResultsLabel.setVisibility(View.GONE);
                        searchResultsRecycler.setVisibility(View.GONE);
                        Toast.makeText(MainActivity.this,
                                getString(R.string.search_no_results, query), Toast.LENGTH_SHORT).show();
                    } else {
                        searchResultsLabel.setVisibility(View.VISIBLE);
                        searchResultsRecycler.setVisibility(View.VISIBLE);
                        focusFirstRecyclerItem(searchResultsRecycler);
                    }
                    if (watchedMatches.isEmpty()) {
                        searchWatchedLabel.setVisibility(View.GONE);
                        searchWatchedRecycler.setVisibility(View.GONE);
                    } else {
                        searchWatchedAdapter.submitList(watchedMatches);
                        searchWatchedLabel.setVisibility(View.VISIBLE);
                        searchWatchedRecycler.setVisibility(View.VISIBLE);
                    }
                    if (finalShorts.isEmpty()) {
                        searchShortsLabel.setVisibility(View.GONE);
                        searchShortsRecycler.setVisibility(View.GONE);
                    } else {
                        searchShortsAdapter.submitList(finalShorts);
                        searchShortsLabel.setVisibility(View.VISIBLE);
                        searchShortsRecycler.setVisibility(View.VISIBLE);
                    }
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    searchProgress.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this, R.string.error_loading_feed, Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void maybeLoadMoreSearchResults() {
        if (searchLoadingMore || searchContinuationToken == null || searchContinuationToken.isEmpty()) {
            return;
        }
        final String querySnapshot = activeSearchQuery;
        final String tokenSnapshot = searchContinuationToken;
        searchLoadingMore = true;
        Locale locale = Locale.getDefault();
        executor.execute(() -> {
            try {
                InnerTubeClient.SearchPageResult nextPage = innerTubeClient.searchMore(
                        tokenSnapshot, locale.getLanguage(), getEffectiveCountryCode());
                List<MediaItem> existing = new ArrayList<>(searchResultAdapter.getItemsSnapshot());
                List<MediaItem> additions = new ArrayList<>();
                for (MediaItem item : filterItems(nextPage.getItems())) {
                    if (!containsVideoId(existing, item.getVideoId())
                            && !containsVideoId(additions, item.getVideoId())) {
                        additions.add(item);
                    }
                }
                mainHandler.post(() -> {
                    searchLoadingMore = false;
                    if (!querySnapshot.equals(activeSearchQuery)) {
                        return;
                    }
                    searchContinuationToken = nextPage.getContinuationToken();
                    if (!additions.isEmpty()) {
                        searchResultAdapter.appendItems(additions);
                    }
                });
            } catch (Exception e) {
                mainHandler.post(() -> searchLoadingMore = false);
            }
        });
    }

    private List<MediaItem> collectMatchingWatchedHistory(String query) {
        return new ArrayList<>();
    }

    private static boolean containsVideoId(List<MediaItem> list, String videoId) {
        if (videoId == null || videoId.isEmpty()) {
            return true;
        }
        for (MediaItem item : list) {
            if (videoId.equals(item.getVideoId())) {
                return true;
            }
        }
        return false;
    }

    private void setupShortsPlayerControls() {
        if (shortsPlayerContainer == null) {
            return;
        }
        attachPillFocusTextContrast(btnShortsSubscribe);
        attachCircleIconFocusContrast(btnShortsLike, btnShortsComments, btnShortsSave, btnShortsMore);
        btnShortsTitle.setOnFocusChangeListener((v, hasFocus) -> btnShortsTitle.setTextColor(ContextCompat.getColor(
                this, hasFocus ? R.color.yt_chip_selected_text : R.color.yt_text_primary)));
        btnShortsChannel.setOnFocusChangeListener((v, hasFocus) -> shortsChannelName.setTextColor(ContextCompat.getColor(
                this, hasFocus ? R.color.yt_chip_selected_text : R.color.yt_text_primary)));

        shortsVideoFrame.setOnClickListener(v -> toggleShortsPlayPause());
        btnShortsTitle.setOnClickListener(v -> openDescriptionDrawer());
        btnShortsChannel.setOnClickListener(v -> {
            String ch = currentPlayingMedia != null ? currentPlayingMedia.getChannelName() : null;
            if (ch != null && !ch.trim().isEmpty()) {
                closePlayerCompletely();
                selectSection(NavigationStack.Section.SEARCH, true);
                searchInput.setText(ch.trim());
                executeSearch(ch.trim());
            }
        });
        btnShortsSubscribe.setOnClickListener(v -> {
            if (accountRepository.getActiveSignedInAccount() == null) {
                openAccountOverlay();
                return;
            }
            isShortsSubscribed = !isShortsSubscribed;
            btnShortsSubscribe.setText(isShortsSubscribed ? R.string.shorts_subscribed : R.string.shorts_subscribe);
        });
        btnShortsLike.setOnClickListener(v -> toggleLikeCurrentVideo());
        btnShortsComments.setOnClickListener(v -> openCommentsDrawer());
        btnShortsSave.setOnClickListener(v -> openSavePlaylistDrawer());
        btnShortsMore.setOnClickListener(v -> openMoreToolsDrawer());
    }

    private void toggleShortsPlayPause() {
        boolean nowPlaying = playerController.togglePlayPause();
        if (shortsPauseIndicator != null) {
            shortsPauseIndicator.setVisibility(nowPlaying ? View.GONE : View.VISIBLE);
        }
    }

    private void playMediaItem(MediaItem item) {
        if (item == null || item.getVideoId() == null || item.getVideoId().isEmpty()) {
            return;
        }
        MediaItem.CardKind kind = item.getCardKind();
        if (kind == MediaItem.CardKind.REFRESH_HOME) {
            homeRefreshSeed++;
            subBrowseStack.clear();
            restoreBrowseFocusAfterLoad = true;
            loadHomeFeed(currentChipParams);
            return;
        }
        if (kind == MediaItem.CardKind.TOPIC_SEARCH) {
            String q = (item.getSearchQuery() != null && !item.getSearchQuery().isEmpty())
                    ? item.getSearchQuery() : item.getTitle();
            if (q != null && !q.trim().isEmpty()) {
                selectSection(NavigationStack.Section.SEARCH, true);
                if (searchInput != null) {
                    searchInput.setText(q.trim());
                }
                executeSearch(q.trim());
            }
            return;
        }
        if (kind == MediaItem.CardKind.CHANNEL) {
            openChannelBrowseView(item);
            return;
        }
        if (kind == MediaItem.CardKind.PLAYLIST) {
            openPlaylistBrowseView(item);
            return;
        }
        if (navigationStack.getCurrent() == NavigationStack.Section.QUEUE) {
            int queueIdx = findQueueIndexForItem(item);
            playFromQueueIndex(queueIdx >= 0 ? queueIdx : 0);
            return;
        }
        boolean isShort = item.isShortForm()
                || (navigationStack.getCurrent() == NavigationStack.Section.SHORTS
                && item.getDurationSeconds() <= 120);
        if (isShort) {
            enterShortsPlayer(item);
            return;
        }
        exitShortsPlayerState();
        isMusicContext = item.isMusicItem()
                || navigationStack.getCurrent() == NavigationStack.Section.MUSIC
                || item.getMusicVideoType() == MediaItem.MusicVideoType.ATV
                || (item.getPlaylistId() != null && item.getPlaylistId().startsWith("RD"));
        boolean startSongMode = isMusicContext && settings.isPreferMusicSongMode();
        boolean initNewMix = false;
        NavigationStack.Section curSection = navigationStack.getCurrent();
        ShelfSection sourceShelf = findShelfContaining(item);
        if (isMusicContext) {
            currentPlaybackSource = PlayerSettings.AUTOPLAY_SRC_MUSIC;
            initNewMix = true;
        } else if ("WL".equals(item.getPlaylistId())
                || (sourceShelf != null && sourceShelf.getTitle() != null
                && sourceShelf.getTitle().equalsIgnoreCase(getString(R.string.section_library_watch_later)))) {
            currentPlaybackSource = PlayerSettings.AUTOPLAY_SRC_WATCH_LATER;
            if (sourceShelf != null) {
                loadShelfRowIntoQueue(item, sourceShelf);
            } else {
                mixQueueManager.clear();
            }
        } else if (item.getPlaylistId() != null && item.getPlaylistId().startsWith("RD")) {
            currentPlaybackSource = PlayerSettings.AUTOPLAY_SRC_MIX;
            initNewMix = true;
        } else if (item.getPlaylistId() != null && !item.getPlaylistId().isEmpty()) {
            currentPlaybackSource = PlayerSettings.AUTOPLAY_SRC_PLAYLIST;
            initNewMix = true;
        } else if (curSection == NavigationStack.Section.HOME
                || curSection == NavigationStack.Section.SUBSCRIPTIONS) {
            if (settings.isHomeRowAutoLoadQueue() && sourceShelf != null) {
                currentPlaybackSource = PlayerSettings.AUTOPLAY_SRC_ROW;
                loadShelfRowIntoQueue(item, sourceShelf);
            } else {
                currentPlaybackSource = PlayerSettings.AUTOPLAY_SRC_SINGLE;
                mixQueueManager.clear();
            }
        } else {
            currentPlaybackSource = PlayerSettings.AUTOPLAY_SRC_SINGLE;
            mixQueueManager.clear();
        }
        playMediaItemInternal(item, initNewMix, 0L, startSongMode);
    }

    @Nullable
    private ShelfSection findShelfContaining(@Nullable MediaItem item) {
        if (item == null || item.getVideoId() == null || shelfAdapter == null) {
            return null;
        }
        String vid = item.getVideoId();
        for (ShelfSection shelf : shelfAdapter.getShelvesSnapshot()) {
            if (shelf.getItems() == null) {
                continue;
            }
            for (MediaItem candidate : shelf.getItems()) {
                if (candidate != null && vid.equals(candidate.getVideoId())) {
                    return shelf;
                }
            }
        }
        return null;
    }

    private void loadShelfRowIntoQueue(@NonNull MediaItem seed, @NonNull ShelfSection shelf) {
        List<MediaItem> playable = new ArrayList<>();
        if (shelf.getItems() != null) {
            for (MediaItem candidate : shelf.getItems()) {
                if (candidate != null
                        && candidate.getCardKind() == MediaItem.CardKind.VIDEO
                        && candidate.getVideoId() != null && !candidate.getVideoId().isEmpty()
                        && !candidate.getVideoId().equals(seed.getVideoId())) {
                    playable.add(candidate);
                }
            }
        }
        mixQueueManager.setSingleFallbackQueue(seed, playable);
    }

    private void playRowMix(@NonNull MediaItem item) {
        ShelfSection shelf = findShelfContaining(item);
        exitShortsPlayerState();
        isMusicContext = item.isMusicItem()
                || navigationStack.getCurrent() == NavigationStack.Section.MUSIC
                || item.getMusicVideoType() == MediaItem.MusicVideoType.ATV;
        boolean startSongMode = isMusicContext && settings.isPreferMusicSongMode();
        currentPlaybackSource = PlayerSettings.AUTOPLAY_SRC_ROW_MIX;
        if (shelf != null) {
            loadShelfRowIntoQueue(item, shelf);
            playMediaItemInternal(item, false, 0L, startSongMode);
        } else {
            playMediaItemInternal(item, true, 0L, startSongMode);
        }
    }

    private void openChannelBrowseView(MediaItem channelCard) {
        String name = (channelCard.getChannelName() != null && !channelCard.getChannelName().isEmpty())
                ? channelCard.getChannelName() : channelCard.getTitle();
        List<ShelfSection> snapshot = shelfAdapter.getShelvesSnapshot();
        final long token = ++activeLoadToken;
        Toast.makeText(this, getString(R.string.channel_loading_toast, name != null ? name : ""), Toast.LENGTH_SHORT).show();
        showBrowseLoading();
        Locale locale = Locale.getDefault();
        executor.execute(() -> {
            String accessToken = getValidAccessToken();
            HomeFeedResult chFeed = innerTubeClient.fetchChannelFeed(
                    accessToken, channelCard.getChannelId(), name,
                    locale.getLanguage(), getEffectiveCountryCode());
            List<ShelfSection> filtered = filterShelves(chFeed.getShelves());
            mainHandler.post(() -> {
                if (token != activeLoadToken) {
                    return;
                }
                if (filtered.isEmpty()) {
                    hideBrowseStatus();
                    shelfAdapter.submitList(snapshot);
                    Toast.makeText(this, getString(R.string.channel_empty_toast, name != null ? name : ""), Toast.LENGTH_SHORT).show();
                } else {
                    if (!snapshot.isEmpty()) {
                        subBrowseStack.push(snapshot);
                    }
                    hideBrowseStatus();
                    shelvesRecyclerView.scrollToPosition(0);
                    shelfAdapter.submitList(filtered);
                    shelvesRecyclerView.post(() -> shelvesRecyclerView.requestFocus());
                }
            });
        });
    }

    private void openPlaylistBrowseView(MediaItem playlistCard) {
        String pid = playlistCard.getPlaylistId();
        if (pid == null || pid.isEmpty()) {
            return;
        }
        List<ShelfSection> snapshot = shelfAdapter.getShelvesSnapshot();
        final long token = ++activeLoadToken;
        Toast.makeText(this, R.string.playlist_loading_toast, Toast.LENGTH_SHORT).show();
        showBrowseLoading();
        Locale locale = Locale.getDefault();
        executor.execute(() -> {
            String accessToken = getValidAccessToken();
            List<MediaItem> tracks = innerTubeClient.fetchPlaylistVideosWithFallback(
                    accessToken, pid, 36, locale.getLanguage(), getEffectiveCountryCode());
            mainHandler.post(() -> {
                if (token != activeLoadToken) {
                    return;
                }
                if (tracks.isEmpty()) {
                    hideBrowseStatus();
                    shelfAdapter.submitList(snapshot);
                    Toast.makeText(this, R.string.playlist_empty_toast, Toast.LENGTH_SHORT).show();
                } else {
                    if (!snapshot.isEmpty()) {
                        subBrowseStack.push(snapshot);
                    }
                    String heading = playlistCard.getTitle() != null ? playlistCard.getTitle() : getString(R.string.label_playlist);
                    ShelfSection plShelf = new ShelfSection(heading, tracks);
                    plShelf.setBrowseId(pid);
                    plShelf.setExtendable(false);
                    hideBrowseStatus();
                    shelvesRecyclerView.scrollToPosition(0);
                    shelfAdapter.submitList(java.util.Collections.singletonList(plShelf));
                    shelvesRecyclerView.post(() -> shelvesRecyclerView.requestFocus());
                }
            });
        });
    }

    private void enterShortsPlayer(MediaItem initialShort) {
        collectShortsQueueAround(initialShort);
        isShortsPlayerActive = true;
        isMusicContext = false;
        isShortsSubscribed = false;
        playerController.setLooping(true);
        if (shortsPauseIndicator != null) {
            shortsPauseIndicator.setVisibility(View.GONE);
        }
        if (btnShortsSubscribe != null) {
            btnShortsSubscribe.setText(R.string.shorts_subscribe);
        }
        if (shortsLikeCount != null) {
            shortsLikeCount.setText("");
        }
        bindShortsMetadata(initialShort, null);
        playMediaItemInternal(initialShort, false, 0L, false);
        if (shortsVideoFrame != null) {
            shortsVideoFrame.post(shortsVideoFrame::requestFocus);
        }
    }

    private void exitShortsPlayerState() {
        isShortsPlayerActive = false;
        if (playerController != null) {
            playerController.setLooping(false);
        }
        if (shortsPlayerView != null) {
            shortsPlayerView.setPlayer(null);
        }
        if (shortsPlayerContainer != null) {
            shortsPlayerContainer.setVisibility(View.GONE);
            shortsPlayerContainer.setPadding(0, 0, 0, 0);
        }
    }

    private void collectShortsQueueAround(MediaItem target) {
        shortsQueue.clear();
        shortsQueueIndex = 0;
        if (searchContainer.getVisibility() == View.VISIBLE && searchShortsAdapter != null) {
            for (MediaItem s : searchShortsAdapter.getItemsSnapshot()) {
                if (!containsVideoId(shortsQueue, s.getVideoId())) {
                    shortsQueue.add(s);
                }
            }
        }
        if (shortsQueue.isEmpty() && shelfAdapter != null) {
            for (ShelfSection section : shelfAdapter.getShelvesSnapshot()) {
                for (MediaItem m : section.getItems()) {
                    boolean candidateShort = m.isShortForm()
                            || navigationStack.getCurrent() == NavigationStack.Section.SHORTS
                            || (section.getTitle() != null
                            && section.getTitle().toLowerCase(Locale.ROOT).contains("short"));
                    if (candidateShort && !containsVideoId(shortsQueue, m.getVideoId())) {
                        shortsQueue.add(m);
                    }
                }
            }
        }
        int found = -1;
        for (int i = 0; i < shortsQueue.size(); i++) {
            if (target.getVideoId().equals(shortsQueue.get(i).getVideoId())) {
                found = i;
                break;
            }
        }
        if (found >= 0) {
            shortsQueueIndex = found;
        } else {
            shortsQueue.add(0, target);
            shortsQueueIndex = 0;
        }
        maybePrefetchMoreShorts();
    }

    private void stepShortsQueue(int delta) {
        int nextIdx = shortsQueueIndex + delta;
        if (nextIdx < 0 || nextIdx >= shortsQueue.size()) {
            return;
        }
        shortsQueueIndex = nextIdx;
        MediaItem next = shortsQueue.get(nextIdx);
        isShortsSubscribed = false;
        if (shortsPauseIndicator != null) {
            shortsPauseIndicator.setVisibility(View.GONE);
        }
        if (btnShortsSubscribe != null) {
            btnShortsSubscribe.setText(R.string.shorts_subscribe);
        }
        if (shortsLikeCount != null) {
            shortsLikeCount.setText("");
        }
        bindShortsMetadata(next, null);
        playMediaItemInternal(next, false, 0L, false);
        if (shortsVideoFrame != null) {
            shortsVideoFrame.post(shortsVideoFrame::requestFocus);
        }
        if (nextIdx >= shortsQueue.size() - 3) {
            maybePrefetchMoreShorts();
        }
    }

    private void maybePrefetchMoreShorts() {
        Locale locale = Locale.getDefault();
        executor.execute(() -> {
            try {
                List<MediaItem> more = innerTubeClient.search("#shorts", locale.getLanguage(), getEffectiveCountryCode());
                mainHandler.post(() -> {
                    for (MediaItem m : filterItems(more)) {
                        if (m.getDurationSeconds() <= 120 && !containsVideoId(shortsQueue, m.getVideoId())) {
                            shortsQueue.add(m);
                        }
                    }
                });
            } catch (Exception ignored) {
            }
        });
    }

    private void bindShortsMetadata(MediaItem item, @Nullable PlaybackInfo info) {
        if (shortsPlayerContainer == null) {
            return;
        }
        String title = info != null && info.getTitle() != null && !info.getTitle().isEmpty()
                ? info.getTitle() : (item.getTitle() != null ? item.getTitle() : "");
        String ch = info != null && info.getChannelName() != null && !info.getChannelName().isEmpty()
                ? info.getChannelName() : (item.getChannelName() != null ? item.getChannelName() : "");
        if (btnShortsTitle != null) {
            btnShortsTitle.setText(title);
        }
        if (shortsChannelName != null) {
            shortsChannelName.setText(ch);
        }
        if (shortsChannelAvatar != null) {
            String avatarUrl = info != null && info.getChannelAvatarUrl() != null && !info.getChannelAvatarUrl().isEmpty()
                    ? info.getChannelAvatarUrl() : item.getChannelAvatarUrl();
            if (avatarUrl != null && !avatarUrl.isEmpty()) {
                Glide.with(this).load(avatarUrl).circleCrop().into(shortsChannelAvatar);
            } else {
                shortsChannelAvatar.setImageResource(R.drawable.ic_account);
            }
        }
        if (shortsLikeCount != null && info != null && info.getLikeCount() > 0) {
            shortsLikeCount.setText(ReturnYouTubeDislikeClient.formatCompactCount(info.getLikeCount()));
        }
    }

    private void playMediaItemInternal(MediaItem item, boolean initNewMix, long startPosMs, boolean songMode) {
        if (item == null || item.getVideoId() == null || item.getVideoId().isEmpty()) {
            return;
        }
        persistCurrentWatchProgress(false);
        activeTrackingSession = null;
        currentPlayingMedia = item;
        final long playToken = ++activePlayRequestToken;
        isMusicSongMode = songMode;
        isAsmrBlackMode = false;
        hasLyricsAvailable = false;
        isLyricsVisible = false;
        activePrimarySubtitleTrack = null;
        stopDualSubtitlesOverlay();
        currentChannelExtraShelves = new ArrayList<>();
        mainHandler.removeCallbacks(hideMediaModePromptRunnable);
        if (mediaModePromptGroup != null) {
            mediaModePromptGroup.setVisibility(View.GONE);
        }

        isMiniPlayerActive = false;
        miniPlayerContainer.setVisibility(View.GONE);
        miniPlayerView.setPlayer(null);
        playerController.clearCurrentPlayback();
        fullPlayerView.setPlayer(null);
        if (shortsPlayerView != null) {
            shortsPlayerView.setPlayer(null);
        }
        if (isShortsPlayerActive && shortsPlayerView != null) {
            shortsPlayerView.setPlayer(playerController.getExoPlayer());
            if (shortsPlayerContainer != null) {
                shortsPlayerContainer.setVisibility(View.VISIBLE);
            }
        } else {
            fullPlayerView.setPlayer(playerController.getExoPlayer());
            if (shortsPlayerContainer != null) {
                shortsPlayerContainer.setVisibility(View.GONE);
            }
        }
        updatePlayerSplitLayout(false);

        playerOverlay.setVisibility(View.VISIBLE);
        playerBlackCurtain.setVisibility(View.VISIBLE);
        playerLoadingSpinner.setVisibility(View.VISIBLE);
        osdContainer.setVisibility(View.GONE);
        playerRightDrawer.setVisibility(View.GONE);
        screenOffOverlay.setVisibility(View.GONE);
        hasChaptersAvailable = false;
        hasSubtitlesAvailable = false;
        usedVrFallbackForCurrentVideo = false;
        usedHlsFallbackForCurrentVideo = false;
        cancelSeekPreview(false);
        refreshOsdLayout();
        syncAutoplayPillUi();
        updateVoteButtonsVisibilityAndTint();
        osdVideoTitle.setText(item.getTitle() != null ? item.getTitle() : "");
        refreshCurrentChannelSubscriptionAsync(item.getChannelId());
        osdChannelMeta.setText(item.getChannelName() != null ? item.getChannelName() : "");
        updateMusicStageVisuals(item);
        syncOverlayFocusContainment();
        if (isShortsPlayerActive && shortsVideoFrame != null) {
            shortsVideoFrame.requestFocus();
        } else {
            playerOverlay.requestFocus();
        }

        final String targetVideoId = item.getVideoId();
        Locale locale = Locale.getDefault();

        if (initNewMix) {
            executor.execute(() -> {
                try {
                    MixQueueResult mix = musicClient.fetchMixQueue(
                            targetVideoId,
                            item.getPlaylistId(),
                            null,
                            locale.getLanguage(),
                            getEffectiveCountryCode());
                    mainHandler.post(() -> {
                        if (currentPlayingMedia != null
                                && targetVideoId.equals(currentPlayingMedia.getVideoId())
                                && !mix.getTracks().isEmpty()) {
                            mixQueueManager.startMix(item, mix);
                            rebuildOsdShelves(playerController.getCurrentPlaybackInfo());
                            updateMusicStageVisuals(item);
                        }
                    });
                } catch (Exception ignored) {
                }
            });
        }

        if (isMusicContext) {
            fetchLyricsAsync(targetVideoId, locale);
            if (initNewMix && settings.isMusicModePromptEnabled()) {
                showMediaModePromptBanner();
            }
        }

        executor.execute(() -> {
            try {
                PlaybackInfo info = extractorService.extractPlaybackInfo(targetVideoId);
                List<SubtitleTrack> verifiedSubs = SubtitleCacheHelper.filterAndValidateAll(
                        MainActivity.this, info.getSubtitles());
                info.setSubtitles(verifiedSubs);
                mainHandler.post(() -> {
                    if (playToken != activePlayRequestToken
                            || currentPlayingMedia == null || !targetVideoId.equals(currentPlayingMedia.getVideoId())) {
                        return;
                    }
                    if (!isShortsPlayerActive && !isMusicContext && info.isMusicContent()) {
                        isMusicContext = true;
                        fetchLyricsAsync(targetVideoId, locale);
                        if (initNewMix && settings.isMusicModePromptEnabled()) {
                            showMediaModePromptBanner();
                        }
                    }
                    playerLoadingSpinner.setVisibility(View.GONE);
                    playerController.applySubtitleStyle(fullPlayerView, settings);
                    if (shortsPlayerView != null) {
                        playerController.applySubtitleStyle(shortsPlayerView, settings);
                    }
                    SubtitleTrack channelSub = findChannelSubtitleTrack(info);
                    boolean started = playerController.play(
                            info, settings, null, null, channelSub, startPosMs, isMusicSongMode);
                    configurePlaybackSubtitlesAsync(info, channelSub);
                    if (isShortsPlayerActive && shortsPlayerView != null) {
                        if (playerController.getExoPlayer() != shortsPlayerView.getPlayer()) {
                            shortsPlayerView.setPlayer(playerController.getExoPlayer());
                        }
                        bindShortsMetadata(item, info);
                    } else if (playerController.getExoPlayer() != fullPlayerView.getPlayer()) {
                        fullPlayerView.setPlayer(playerController.getExoPlayer());
                    }
                    if (!started) {
                        Toast.makeText(MainActivity.this,
                                getString(R.string.player_error, "No compatible stream"), Toast.LENGTH_LONG).show();
                        return;
                    }
                    final long trackingDurationSec = info.getDurationSeconds();
                    if (!settings.isGhostMode()) {
                        executor.execute(() -> {
                            String token = getValidAccessToken();
                            if (token != null && !token.isEmpty()) {
                                InnerTubeClient.PlaybackTrackingSession session = innerTubeClient.startPlaybackTracking(
                                        token, targetVideoId, trackingDurationSec,
                                        locale.getLanguage(), getEffectiveCountryCode());
                                if (session != null && currentPlayingMedia != null
                                        && targetVideoId.equals(currentPlayingMedia.getVideoId())) {
                                    activeTrackingSession = session;
                                }
                            }
                        });
                    }
                    StreamSelector.SelectedStreams sel = playerController.getCurrentSelection();
                    if (sel != null && sel.video != null && sel.video.getFps() > 0) {
                        afrCoordinator.applyBestRefreshRate(sel.video.getFps(), settings);
                    }
                    osdVideoTitle.setText(info.getTitle());
                    refreshCurrentChannelSubscriptionAsync(info.getChannelId());
                    osdChannelMeta.setText(buildPlayerMeta(info));
                    hasChaptersAvailable = info.getChapters() != null && !info.getChapters().isEmpty();
                    hasSubtitlesAvailable = !info.getSubtitles().isEmpty();
                    refreshOsdLayout();
                    sponsorBlockCoordinator.loadForVideo(targetVideoId, settings);
                    loadRydVotesAsync(targetVideoId, info);
                    if (mixQueueManager.getQueueSnapshot().isEmpty()) {
                        mixQueueManager.setSingleFallbackQueue(item, info.getRelatedItems());
                    }
                    rebuildOsdShelves(info);
                    loadMoreFromChannelAsync(info.getChannelName(), targetVideoId, info);
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    if (playToken != activePlayRequestToken) {
                        return;
                    }
                    playerLoadingSpinner.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this,
                            getString(R.string.player_error, e.getMessage() != null ? e.getMessage() : ""),
                            Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void enterMiniPlayerMode() {
        stopDualSubtitlesOverlay();
        playerRightDrawer.setVisibility(View.GONE);
        updatePlayerSplitLayout(false);
        hideOsd();
        playerOverlay.setVisibility(View.GONE);

        fullPlayerView.setPlayer(null);
        miniPlayerView.setPlayer(playerController.getExoPlayer());
        applyPipCorner(settings.getPipCorner());
        miniPlayerContainer.setVisibility(View.VISIBLE);
        railNowPlaying.setVisibility(View.VISIBLE);
        isMiniPlayerActive = true;
        syncOverlayFocusContainment();
        railHome.requestFocus();
    }

    private void cyclePipCorner() {
        settings.setPipCorner(settings.getPipCorner() + 1);
        settingsRepository.save(settings);
        applyPipCorner(settings.getPipCorner());
        if (settingsContainer.getVisibility() == View.VISIBLE) {
            refreshSettingsRows();
        }
    }

    private void applyPipCorner(int corner) {
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) miniPlayerContainer.getLayoutParams();
        int marginStd = dpToPx(24);
        int marginRailClear = dpToPx(96);
        switch (corner) {
            case PlayerSettings.PIP_BOTTOM_LEFT:
                lp.gravity = Gravity.BOTTOM | Gravity.START;
                lp.setMargins(marginRailClear, marginStd, marginStd, marginStd);
                break;
            case PlayerSettings.PIP_TOP_LEFT:
                lp.gravity = Gravity.TOP | Gravity.START;
                lp.setMargins(marginRailClear, marginStd, marginStd, marginStd);
                break;
            case PlayerSettings.PIP_TOP_RIGHT:
                lp.gravity = Gravity.TOP | Gravity.END;
                lp.setMargins(marginStd, marginStd, marginStd, marginStd);
                break;
            case PlayerSettings.PIP_BOTTOM_RIGHT:
            default:
                lp.gravity = Gravity.BOTTOM | Gravity.END;
                lp.setMargins(marginStd, marginStd, marginStd, marginStd);
                break;
        }
        miniPlayerContainer.setLayoutParams(lp);
    }

    private void expandMiniPlayerToFullscreen() {
        isMiniPlayerActive = false;
        miniPlayerContainer.setVisibility(View.GONE);
        railNowPlaying.setVisibility(View.GONE);
        miniPlayerView.setPlayer(null);

        fullPlayerView.setPlayer(playerController.getExoPlayer());
        playerOverlay.setVisibility(View.VISIBLE);
        syncOverlayFocusContainment();
        playerOverlay.requestFocus();
    }

    private void closePlayerCompletely() {
        persistCurrentWatchProgress(false);
        activePlayRequestToken++;
        currentPlayingMedia = null;
        playerLoadingSpinner.setVisibility(View.GONE);
        isMiniPlayerActive = false;
        isAsmrBlackMode = false;
        boolean wasShorts = isShortsPlayerActive;
        stopDualSubtitlesOverlay();
        exitShortsPlayerState();
        miniPlayerContainer.setVisibility(View.GONE);
        railNowPlaying.setVisibility(View.GONE);
        miniPlayerView.setPlayer(null);
        updatePlayerSplitLayout(false);
        playerBlackCurtain.setVisibility(View.VISIBLE);
        playerOverlay.setVisibility(View.GONE);
        playerController.clearCurrentPlayback();
        sponsorBlockCoordinator.clear();
        afrCoordinator.restoreOriginalMode();
        syncOverlayFocusContainment();
        refreshVisibleWatchProgress();
        if (wasShorts && browseContainer.getVisibility() == View.VISIBLE && shelvesRecyclerView != null) {
            shelvesRecyclerView.requestFocus();
        } else if (wasShorts && searchContainer.getVisibility() == View.VISIBLE && searchShortsRecycler != null
                && searchShortsRecycler.getVisibility() == View.VISIBLE) {
            focusFirstRecyclerItem(searchShortsRecycler);
        } else {
            restoreSectionRailFocus();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (videoContextMenuOverlay != null && videoContextMenuOverlay.getVisibility() == View.VISIBLE
                && event.getAction() == KeyEvent.ACTION_DOWN) {
            if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
                closeVideoContextMenu();
                return true;
            }
            boolean handled = super.dispatchKeyEvent(event);
            View focus = getCurrentFocus();
            if (focus == null || !isDescendantOf(focus, videoContextMenuOverlay)) {
                focusFirstRecyclerItem(videoContextOptionsRecycler);
            }
            return handled;
        }
        if (accountOverlay.getVisibility() == View.VISIBLE && event.getAction() == KeyEvent.ACTION_DOWN) {
            boolean handled = super.dispatchKeyEvent(event);
            View focus = getCurrentFocus();
            if (focus == null || !isDescendantOf(focus, accountOverlay)) {
                restoreActiveAccountPanelFocus();
            }
            return handled;
        }
        if (railActionDialogOverlay.getVisibility() == View.VISIBLE && event.getAction() == KeyEvent.ACTION_DOWN) {
            boolean handled = super.dispatchKeyEvent(event);
            View focus = getCurrentFocus();
            if (focus == null || !isDescendantOf(focus, railActionDialogOverlay)) {
                btnRailActionRefresh.requestFocus();
            }
            return handled;
        }
        if (playerOverlay.getVisibility() == View.VISIBLE && event.getAction() == KeyEvent.ACTION_DOWN) {
            if (screenOffOverlay.getVisibility() == View.VISIBLE) {
                screenOffOverlay.setVisibility(View.GONE);
                playerOverlay.requestFocus();
                return true;
            }
            int code = event.getKeyCode();

            if (playerRightDrawer.getVisibility() == View.VISIBLE) {
                if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
                    handleDrawerBack();
                    return true;
                }
                return super.dispatchKeyEvent(event);
            }

            if (isShortsPlayerActive) {
                View shortsFocused = getCurrentFocus();
                if (shortsFocused == null || !isDescendantOf(shortsFocused, shortsPlayerContainer)) {
                    shortsVideoFrame.requestFocus();
                    shortsFocused = shortsVideoFrame;
                }
                if (shortsFocused == shortsVideoFrame) {
                    if (code == KeyEvent.KEYCODE_DPAD_CENTER
                            || code == KeyEvent.KEYCODE_ENTER
                            || code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
                        toggleShortsPlayPause();
                        return true;
                    }
                    if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                        stepShortsQueue(1);
                        return true;
                    }
                    if (code == KeyEvent.KEYCODE_DPAD_UP) {
                        stepShortsQueue(-1);
                        return true;
                    }
                    if (code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                        btnShortsLike.requestFocus();
                        return true;
                    }
                    if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
                        closePlayerCompletely();
                        return true;
                    }
                    return super.dispatchKeyEvent(event);
                }
                if (isDescendantOf(shortsFocused, shortsRightColumn) && code == KeyEvent.KEYCODE_DPAD_LEFT) {
                    if (shortsFocused == btnShortsTitle
                            || shortsFocused == btnShortsChannel
                            || shortsFocused == btnShortsSubscribe
                            || shortsFocused == btnShortsLike) {
                        shortsVideoFrame.requestFocus();
                        return true;
                    }
                }
                return super.dispatchKeyEvent(event);
            }

            if (osdContainer.getVisibility() == View.GONE) {
                if (code == KeyEvent.KEYCODE_DPAD_CENTER
                        || code == KeyEvent.KEYCODE_ENTER
                        || code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
                    boolean nowPlaying = playerController.togglePlayPause();
                    if (settings.isSilentOkPause()) {
                        if (settings.isShowOkStatusPill()) {
                            showSilentStatusPill(getString(
                                    nowPlaying ? R.string.player_resumed_silent : R.string.player_paused_silent));
                        }
                    } else {
                        showOsd();
                    }
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_MEDIA_REWIND) {
                    if (settings.getSeekBackKeyAction() == 1) {
                        playerController.seekToMs(0L);
                    } else if (settings.isSeekPreviewConfirmEnabled()) {
                        stepSeekPreview(-settings.getSeekStepSeconds());
                    } else {
                        int step = settings.getSeekStepSeconds();
                        playerController.seekBySeconds(-step);
                    }
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) {
                    if (settings.isSeekPreviewConfirmEnabled()) {
                        stepSeekPreview(settings.getSeekStepSeconds());
                    } else {
                        int step = settings.getSeekStepSeconds();
                        playerController.seekBySeconds(step);
                    }
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN
                        || code == KeyEvent.KEYCODE_MENU) {
                    showOsd();
                    return true;
                }
            } else {
                resetOsdAutoHide();
                View focused = getCurrentFocus();
                if (focused == pillAutoplay
                        && (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER)
                        && (event.isLongPress() || event.getRepeatCount() > 0)) {
                    openAutoplayDrawer();
                    return true;
                }
                if (osdControlsGroup.getVisibility() == View.VISIBLE) {
                    if (osdSeekBar.isFocused()) {
                        if (code == KeyEvent.KEYCODE_DPAD_UP) {
                            hideOsd();
                            return true;
                        }
                        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                            if (isSeekPreviewPending) {
                                commitSeekPreview();
                            } else {
                                boolean nowPlaying = playerController.togglePlayPause();
                                pillPlayPause.setImageResource(nowPlaying ? R.drawable.ic_pause : R.drawable.ic_play);
                            }
                            return true;
                        }
                        if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_MEDIA_REWIND) {
                            int delta = -settings.getSeekStepSeconds();
                            if (settings.isSeekPreviewConfirmEnabled()) {
                                stepSeekPreview(delta);
                            } else {
                                playerController.seekBySeconds(delta);
                                updatePlayerProgressUi();
                            }
                            return true;
                        }
                        if (code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) {
                            int delta = settings.getSeekStepSeconds();
                            if (settings.isSeekPreviewConfirmEnabled()) {
                                stepSeekPreview(delta);
                            } else {
                                playerController.seekBySeconds(delta);
                                updatePlayerProgressUi();
                            }
                            return true;
                        }
                        if (code == KeyEvent.KEYCODE_DPAD_DOWN && isSeekPreviewPending) {
                            cancelSeekPreview(true);
                        }
                    } else if (isOsdActionButton(focused)) {
                        if (code == KeyEvent.KEYCODE_DPAD_UP) {
                            osdSeekBar.requestFocus();
                            return true;
                        }
                        if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                            if (hasOsdRelatedContent()) {
                                showOsdShelvesPhase();
                            }
                            return true;
                        }
                    }
                } else if (osdShelvesContainer.getVisibility() == View.VISIBLE) {
                    if (code == KeyEvent.KEYCODE_DPAD_UP && isFocusInFirstOsdShelfRow(focused)) {
                        showOsd();
                        return true;
                    }
                    if (code == KeyEvent.KEYCODE_DPAD_UP && isFocusInFirstOsdRelatedRowBelowQueue(focused)) {
                        focusActiveQueueItemInOsd();
                        return true;
                    }
                }
            }
        }
        if (searchContainer.getVisibility() == View.VISIBLE && event.getAction() == KeyEvent.ACTION_DOWN) {
            if (handleSearchDpadNavigation(event.getKeyCode(), event.getRepeatCount())) {
                return true;
            }
        }
        if (browseContainer.getVisibility() == View.VISIBLE && event.getAction() == KeyEvent.ACTION_DOWN) {
            if (handleBrowseHorizontalDpad(event.getKeyCode(), event.getRepeatCount())) {
                return true;
            }
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getKeyCode() == KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (handleSettingsCategoryRightToRows()) {
                return true;
            }
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getKeyCode() == KeyEvent.KEYCODE_DPAD_LEFT) {
            if (handleContentLeftToActiveRail()) {
                return true;
            }
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN
                && (event.getKeyCode() == KeyEvent.KEYCODE_DPAD_DOWN
                || event.getKeyCode() == KeyEvent.KEYCODE_DPAD_UP)) {
            if (handleNavRailVerticalDpad(event.getKeyCode())) {
                return true;
            }
            if (shouldBlockVerticalListBoundary(event.getKeyCode())) {
                return true;
            }
            if (handleBrowseVerticalShelfDpad(event.getKeyCode())) {
                return true;
            }
        }
        View prevFocus = getCurrentFocus();
        boolean handled = super.dispatchKeyEvent(event);
        if (event.getAction() == KeyEvent.ACTION_DOWN
                && event.getKeyCode() != KeyEvent.KEYCODE_DPAD_UP
                && navRail.getVisibility() == View.VISIBLE
                && prevFocus != null
                && !isDescendantOf(prevFocus, navRail)) {
            View afterFocus = getCurrentFocus();
            if (afterFocus == railAccount || (searchContainer.getVisibility() == View.VISIBLE
                    && searchProgress.getVisibility() == View.VISIBLE
                    && afterFocus != null && !isDescendantOf(afterFocus, searchContainer))) {
                restoreSectionRailFocus();
            }
        }
        return handled;
    }

    private void restoreSectionRailFocus() {
        View target;
        switch (navigationStack.getCurrent()) {
            case SEARCH:
                target = railSearch;
                break;
            case SHORTS:
                target = railShorts;
                break;
            case MUSIC:
                target = railMusic;
                break;
            case SUBSCRIPTIONS:
                target = railSubscriptions;
                break;
            case PLAYLISTS:
                target = railPlaylists;
                break;
            case LIBRARY:
                target = railLibrary;
                break;
            case SETTINGS:
                target = railSettings;
                break;
            case HOME:
            default:
                target = railHome;
                break;
        }
        if (target != null && target.getVisibility() == View.VISIBLE) {
            target.requestFocus();
        }
    }

    private boolean handleNavRailVerticalDpad(int keyCode) {
        if (navRail == null || navRail.getVisibility() != View.VISIBLE) {
            return false;
        }
        View focused = getCurrentFocus();
        if (focused == null || !isDescendantOf(focused, navRail)) {
            return false;
        }
        List<View> ordered = new ArrayList<>();
        if (railAccount != null && railAccount.getVisibility() == View.VISIBLE) {
            ordered.add(railAccount);
        }
        if (railDynamicGroup != null) {
            for (int i = 0; i < railDynamicGroup.getChildCount(); i++) {
                View child = railDynamicGroup.getChildAt(i);
                if (child != null && child.getVisibility() == View.VISIBLE && child.isFocusable()) {
                    ordered.add(child);
                }
            }
        }
        if (railNowPlaying != null && railNowPlaying.getVisibility() == View.VISIBLE) {
            ordered.add(railNowPlaying);
        }
        if (railSettings != null && railSettings.getVisibility() == View.VISIBLE) {
            ordered.add(railSettings);
        }
        int idx = -1;
        for (int i = 0; i < ordered.size(); i++) {
            View item = ordered.get(i);
            if (focused == item || isDescendantOf(focused, item)) {
                idx = i;
                break;
            }
        }
        if (idx < 0) {
            return false;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
            if (idx > 0) {
                ordered.get(idx - 1).requestFocus();
            }
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
            if (idx < ordered.size() - 1) {
                ordered.get(idx + 1).requestFocus();
            }
            return true;
        }
        return false;
    }

    private boolean handleContentLeftToActiveRail() {
        View focused = getCurrentFocus();
        if (focused == null || isDescendantOf(focused, navRail)) {
            return false;
        }
        if (settingsContainer.getVisibility() == View.VISIBLE
                && isDescendantOf(focused, settingsCategoriesRecycler)) {
            restoreSectionRailFocus();
            return true;
        }
        if (settingsContainer.getVisibility() == View.VISIBLE
                && isDescendantOf(focused, settingsRecyclerView)) {
            RecyclerView.ViewHolder curVh = settingsRecyclerView.findContainingViewHolder(focused);
            View nextLeft = focused.focusSearch(View.FOCUS_LEFT);
            if (curVh != null && nextLeft != null && isDescendantOf(nextLeft, curVh.itemView)) {
                return false;
            }
            focusActiveSettingsCategory();
            return true;
        }
        if (browseContainer.getVisibility() == View.VISIBLE && isDescendantOf(focused, browseContainer)) {
            if (focused == btnTopBrowseSearch) {
                restoreSectionRailFocus();
                return true;
            }
            if (isDescendantOf(focused, chipsRecyclerView)
                    && findChildAdapterPositionContaining(chipsRecyclerView, focused) == 0) {
                restoreSectionRailFocus();
                return true;
            }
            if (isDescendantOf(focused, shelvesRecyclerView)) {
                RecyclerView rowCards = findEnclosingHorizontalCardsRecycler(focused);
                if (rowCards != null && findChildAdapterPositionContaining(rowCards, focused) == 0) {
                    restoreSectionRailFocus();
                    return true;
                }
            }
        }
        return false;
    }

    private boolean handleSettingsCategoryRightToRows() {
        if (settingsContainer.getVisibility() != View.VISIBLE) {
            return false;
        }
        View focused = getCurrentFocus();
        if (focused == null || !isDescendantOf(focused, settingsCategoriesRecycler)) {
            return false;
        }
        int pos = findChildAdapterPositionContaining(settingsCategoriesRecycler, focused);
        SettingCategoryAdapter.CategoryItem item = settingCategoryAdapter.getItem(pos);
        if (item != null) {
            settingsCoordinator.setActiveCategory(item.id);
            settingCategoryAdapter.selectIndex(pos);
            refreshSettingsRows();
        }
        focusFirstSettingsRow();
        return true;
    }

    private void focusActiveSettingsCategory() {
        int activeIdx = settingCategoryAdapter.getSelectedIndex();
        settingsCategoriesRecycler.scrollToPosition(activeIdx);
        settingsCategoriesRecycler.post(() -> {
            RecyclerView.ViewHolder vh = settingsCategoriesRecycler.findViewHolderForAdapterPosition(activeIdx);
            if (vh != null) {
                vh.itemView.requestFocus();
            } else {
                settingsCategoriesRecycler.requestFocus();
            }
        });
    }

    private void focusFirstSettingsRow() {
        if (settingsAdapter.getItemCount() <= 0) {
            return;
        }
        settingsRecyclerView.scrollToPosition(0);
        settingsRecyclerView.post(() -> {
            RecyclerView.ViewHolder vh = settingsRecyclerView.findViewHolderForAdapterPosition(0);
            if (vh != null) {
                vh.itemView.requestFocus();
            } else {
                settingsRecyclerView.requestFocus();
            }
        });
    }

    private boolean handleBrowseVerticalShelfDpad(int keyCode) {
        if (browseContainer == null || browseContainer.getVisibility() != View.VISIBLE
                || shelvesRecyclerView == null || shelfAdapter == null) {
            return false;
        }
        View focused = getCurrentFocus();
        if (focused == null || !isDescendantOf(focused, shelvesRecyclerView)) {
            return false;
        }
        RecyclerView rowCards = findEnclosingHorizontalCardsRecycler(focused);
        if (rowCards == null) {
            return false;
        }
        View rowHost = shelvesRecyclerView.findContainingItemView(rowCards);
        int shelfPos = rowHost != null ? shelvesRecyclerView.getChildAdapterPosition(rowHost) : -1;
        if (shelfPos < 0) {
            return false;
        }
        int targetShelfPos = keyCode == KeyEvent.KEYCODE_DPAD_UP ? shelfPos - 1 : shelfPos + 1;
        if (targetShelfPos < 0 || targetShelfPos >= shelfAdapter.getItemCount()) {
            return false;
        }
        shelvesRecyclerView.scrollToPosition(targetShelfPos);
        shelvesRecyclerView.post(() -> {
            RecyclerView.ViewHolder targetShelfVh = shelvesRecyclerView.findViewHolderForAdapterPosition(targetShelfPos);
            if (targetShelfVh == null) {
                return;
            }
            RecyclerView targetRow = targetShelfVh.itemView.findViewById(R.id.shelfCardsRecycler);
            if (targetRow == null) {
                return;
            }
            int cardPos = 0;
            if (targetRow.getLayoutManager() instanceof LinearLayoutManager) {
                LinearLayoutManager tlm = (LinearLayoutManager) targetRow.getLayoutManager();
                int firstComp = tlm.findFirstCompletelyVisibleItemPosition();
                int firstVis = tlm.findFirstVisibleItemPosition();
                if (firstComp >= 0) {
                    cardPos = firstComp;
                } else if (firstVis >= 0) {
                    cardPos = firstVis;
                }
            }
            final int focusPos = cardPos;
            RecyclerView.ViewHolder cardVh = targetRow.findViewHolderForAdapterPosition(focusPos);
            if (cardVh != null && cardVh.itemView.isFocusable()) {
                cardVh.itemView.requestFocus();
            } else {
                targetRow.scrollToPosition(focusPos);
                targetRow.post(() -> {
                    RecyclerView.ViewHolder retryVh = targetRow.findViewHolderForAdapterPosition(focusPos);
                    if (retryVh != null) {
                        retryVh.itemView.requestFocus();
                    }
                });
            }
        });
        return true;
    }

    private boolean handleBrowseHorizontalDpad(int keyCode, int repeatCount) {
        if (keyCode != KeyEvent.KEYCODE_DPAD_LEFT && keyCode != KeyEvent.KEYCODE_DPAD_RIGHT) {
            return false;
        }
        View focused = getCurrentFocus();
        if (focused == null || !isDescendantOf(focused, shelvesRecyclerView)) {
            return false;
        }
        RecyclerView rowCards = findEnclosingHorizontalCardsRecycler(focused);
        if (rowCards == null) {
            return false;
        }
        return stepShelfRow(rowCards, focused, keyCode, repeatCount);
    }

    private final java.util.Set<ShelfSection> rowsLoadingMore = new java.util.HashSet<>();
    private final java.util.Set<ShelfSection> rowsExhausted = new java.util.HashSet<>();

    /**
     * Smoothly steps focus one card at a time inside a Home/Music/Shorts/Subs shelf:
     * - Index 0 starts in the 1st slot; pressing Right steps into the 2nd slot; subsequent
     *   cards glide smoothly into the 2nd slot while cards feed from the right; only when no
     *   more cards remain off-screen does focus finish advancing to the rightmost card.
     * - Pressing Left keeps the cursor anchored in the 2nd slot while cards slide back in
     *   from the left, stepping into the 1st slot only when returning to index 0.
     */
    private boolean stepShelfRow(RecyclerView row, View focused, int keyCode, int repeatCount) {
        int pos = findChildAdapterPositionContaining(row, focused);
        RecyclerView.Adapter<?> adapter = row.getAdapter();
        int count = adapter != null ? adapter.getItemCount() : 0;
        if (pos < 0 || !(row.getLayoutManager() instanceof LinearLayoutManager)) {
            return false;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && pos <= 0) {
            restoreSectionRailFocus();
            return true;
        }
        long now = System.currentTimeMillis();
        if (repeatCount > 0 && now - lastSearchHorizontalNavMs < 75L) {
            return true;
        }
        lastSearchHorizontalNavMs = now;

        View rowCardHost = shelvesRecyclerView.findContainingItemView(row);
        int shelfIdx = rowCardHost != null ? shelvesRecyclerView.getChildAdapterPosition(rowCardHost) : -1;
        List<ShelfSection> allShelves = shelfAdapter.getShelvesSnapshot();
        ShelfSection activeSection = (shelfIdx >= 0 && shelfIdx < allShelves.size()) ? allShelves.get(shelfIdx) : null;

        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            if ((activeSection == null || activeSection.isExtendable()) && count - pos <= 12) {
                maybeLoadMoreShelfRow(row);
            }
            if (pos >= count - 1) {
                return true;
            }
        }

        int target = keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? pos + 1 : pos - 1;
        int marginStart = 0;
        int marginEnd = 0;
        ViewGroup.LayoutParams lp = focused.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
            marginStart = mlp.getMarginStart();
            marginEnd = mlp.getMarginEnd();
        }
        int stride = focused.getWidth() + marginStart + marginEnd;
        if (stride <= 0) {
            return false;
        }

        LinearLayoutManager lm = (LinearLayoutManager) row.getLayoutManager();
        int viewportWidth = Math.max(0, row.getWidth() - row.getPaddingStart() - row.getPaddingEnd());
        int desiredScrollPx = ShelfRowScrollMath.computeDesiredScrollPx(
                target, count, stride, marginEnd, viewportWidth);

        int currentScrollPx = computeExactRowScrollPx(row, lm, stride);
        int dx = desiredScrollPx - currentScrollPx;

        SmoothShelfLayoutManager smoothLm = (lm instanceof SmoothShelfLayoutManager)
                ? (SmoothShelfLayoutManager) lm : null;

        boolean didSmoothScroll = Math.abs(dx) > 2;
        if (didSmoothScroll) {
            if (smoothLm != null) {
                smoothLm.setSuppressAutoHorizontalScroll(true);
                row.postDelayed(() -> {
                    if (row.getScrollState() == RecyclerView.SCROLL_STATE_IDLE) {
                        smoothLm.setSuppressAutoHorizontalScroll(false);
                    }
                }, 260L);
            }
            row.smoothScrollBy(dx, 0, SHELF_SCROLL_INTERPOLATOR, 195);
        }

        if (adapter instanceof VideoCardAdapter) {
            ((VideoCardAdapter) adapter).preloadRange(this, target + 1, 10);
        }

        RecyclerView.ViewHolder immediateVh = row.findViewHolderForAdapterPosition(target);
        if (immediateVh != null && immediateVh.itemView.isFocusable()) {
            immediateVh.itemView.requestFocus();
            if (smoothLm != null && !didSmoothScroll) {
                smoothLm.setSuppressAutoHorizontalScroll(false);
            }
        } else {
            focusRowPositionWhenReady(row, smoothLm, target, 0, didSmoothScroll);
        }
        return true;
    }

    private int computeExactRowScrollPx(RecyclerView row, LinearLayoutManager lm, int stride) {
        if (lm.getChildCount() == 0) {
            return Math.max(0, row.computeHorizontalScrollOffset());
        }
        View firstChild = lm.getChildAt(0);
        int firstPos = firstChild != null ? lm.getPosition(firstChild) : RecyclerView.NO_POSITION;
        if (firstChild == null || firstPos == RecyclerView.NO_POSITION) {
            return Math.max(0, row.computeHorizontalScrollOffset());
        }
        int offsetWithinFirst = row.getPaddingStart() - lm.getDecoratedLeft(firstChild);
        return Math.max(0, firstPos * stride + offsetWithinFirst);
    }

    private void focusRowPositionWhenReady(
            RecyclerView row,
            @Nullable SmoothShelfLayoutManager smoothLm,
            int position,
            int attempt,
            boolean didSmoothScroll
    ) {
        row.post(() -> {
            RecyclerView.ViewHolder vh = row.findViewHolderForAdapterPosition(position);
            if (vh != null) {
                if (smoothLm != null) {
                    smoothLm.setSuppressAutoHorizontalScroll(true);
                }
                vh.itemView.requestFocus();
                if (smoothLm != null && !didSmoothScroll) {
                    smoothLm.setSuppressAutoHorizontalScroll(false);
                }
            } else if (attempt < 6) {
                mainHandler.postDelayed(() -> focusRowPositionWhenReady(row, smoothLm, position, attempt + 1, didSmoothScroll), 24L);
            } else if (smoothLm != null && !didSmoothScroll) {
                smoothLm.setSuppressAutoHorizontalScroll(false);
            }
        });
    }

    private void maybeLoadMoreShelfRow(RecyclerView row) {
        View itemView = shelvesRecyclerView.findContainingItemView(row);
        int shelfPos = itemView != null ? shelvesRecyclerView.getChildAdapterPosition(itemView) : -1;
        List<ShelfSection> shelves = shelfAdapter.getShelvesSnapshot();
        if (shelfPos < 0 || shelfPos >= shelves.size()) {
            return;
        }
        ShelfSection section = shelves.get(shelfPos);
        if (!section.isExtendable() || rowsLoadingMore.contains(section) || rowsExhausted.contains(section)
                || section.getItems().isEmpty()) {
            return;
        }
        if (!(row.getAdapter() instanceof com.nitsutech.poptube.ui.adapter.VideoCardAdapter)) {
            return;
        }
        rowsLoadingMore.add(section);
        final List<MediaItem> current = new ArrayList<>(section.getItems());
        final boolean shortsOnly = current.get(0).isShortForm();
        final Locale locale = Locale.getDefault();
        executor.execute(() -> {
            java.util.Set<String> existing = new java.util.HashSet<>();
            for (MediaItem m : current) {
                if (m.getVideoId() != null) {
                    existing.add(m.getVideoId());
                }
            }
            List<String> seeds = new ArrayList<>();
            for (int i = current.size() - 1; i >= 0 && seeds.size() < 4; i -= 3) {
                if (current.get(i).getVideoId() != null) {
                    seeds.add(current.get(i).getVideoId());
                }
            }
            List<MediaItem> more = new ArrayList<>();
            try {
                more = innerTubeClient.fetchMoreRelated(
                        seeds, existing, shortsOnly, locale.getLanguage(), getEffectiveCountryCode(), 24);
            } catch (Exception e) {
                Log.e("PopTube", "loadMoreShelfRow failed", e);
            }
            final List<MediaItem> result = more;
            mainHandler.post(() -> {
                rowsLoadingMore.remove(section);
                if (result.isEmpty()) {
                    rowsExhausted.add(section);
                    return;
                }
                section.getItems().addAll(result);
                Runnable applyAppend = new Runnable() {
                    @Override
                    public void run() {
                        if (row.getScrollState() != RecyclerView.SCROLL_STATE_IDLE) {
                            row.postDelayed(this, 80L);
                            return;
                        }
                        RecyclerView.Adapter<?> ad = row.getAdapter();
                        if (ad instanceof com.nitsutech.poptube.ui.adapter.VideoCardAdapter) {
                            ((com.nitsutech.poptube.ui.adapter.VideoCardAdapter) ad).appendItems(result);
                        }
                    }
                };
                applyAppend.run();
            });
        });
    }

    /**
     * Handles DPAD_LEFT/DPAD_RIGHT cleanly inside horizontal card rows so fast repeats or row
     * boundaries never let Android's FocusFinder escape back to the left navigation rail.
     */
    private boolean stepHorizontalRecyclerFocus(
            RecyclerView horizontalRow,
            View focused,
            int keyCode,
            int repeatCount,
            long cooldownMs,
            boolean throttleAllPresses,
            Runnable onLeftEdge
    ) {
        int pos = findChildAdapterPositionContaining(horizontalRow, focused);
        int count = horizontalRow.getAdapter() != null ? horizontalRow.getAdapter().getItemCount() : 0;
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
            if (pos <= 0) {
                if (onLeftEdge != null) {
                    onLeftEdge.run();
                }
                return true;
            }
            long now = System.currentTimeMillis();
            if ((throttleAllPresses || repeatCount > 0) && now - lastSearchHorizontalNavMs < cooldownMs) {
                return true;
            }
            lastSearchHorizontalNavMs = now;
            View prev = FocusFinder.getInstance().findNextFocus(horizontalRow, focused, View.FOCUS_LEFT);
            if (prev == null || !isDescendantOf(prev, horizontalRow)) {
                int prevPos = pos - 1;
                horizontalRow.scrollToPosition(prevPos);
                horizontalRow.post(() -> {
                    RecyclerView.ViewHolder vh = horizontalRow.findViewHolderForAdapterPosition(prevPos);
                    if (vh != null) {
                        vh.itemView.requestFocus();
                    }
                });
                return true;
            }
            return false;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            long now = System.currentTimeMillis();
            if ((throttleAllPresses || repeatCount > 0) && now - lastSearchHorizontalNavMs < cooldownMs) {
                return true;
            }
            lastSearchHorizontalNavMs = now;
            if (pos < 0 || pos >= count - 1) {
                return true;
            }
            View next = FocusFinder.getInstance().findNextFocus(horizontalRow, focused, View.FOCUS_RIGHT);
            if (next == null || !isDescendantOf(next, horizontalRow)) {
                int nextPos = pos + 1;
                horizontalRow.scrollToPosition(nextPos);
                horizontalRow.post(() -> {
                    RecyclerView.ViewHolder vh = horizontalRow.findViewHolderForAdapterPosition(nextPos);
                    if (vh != null) {
                        vh.itemView.requestFocus();
                    }
                });
                return true;
            }
            return false;
        }
        return false;
    }

    @Nullable
    private RecyclerView findEnclosingHorizontalCardsRecycler(View descendant) {
        View cur = descendant;
        while (cur != null && cur.getParent() instanceof View) {
            if (cur.getId() == R.id.shelfCardsRecycler && cur instanceof RecyclerView) {
                return (RecyclerView) cur;
            }
            cur = (View) cur.getParent();
        }
        return null;
    }

    private boolean handleSearchDpadNavigation(int keyCode, int repeatCount) {
        View focused = getCurrentFocus();
        if (focused == null || !isDescendantOf(focused, searchContainer)) {
            return false;
        }
        RecyclerView horizontalRow = null;
        if (isDescendantOf(focused, searchResultsRecycler)) {
            horizontalRow = searchResultsRecycler;
        } else if (isDescendantOf(focused, searchWatchedRecycler)) {
            horizontalRow = searchWatchedRecycler;
        } else if (isDescendantOf(focused, searchShortsRecycler)) {
            horizontalRow = searchShortsRecycler;
        }

        if (horizontalRow != null) {
            int pos = findChildAdapterPositionContaining(horizontalRow, focused);
            int count = horizontalRow.getAdapter() != null ? horizontalRow.getAdapter().getItemCount() : 0;
            if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                    && horizontalRow == searchResultsRecycler && pos >= count - 6) {
                maybeLoadMoreSearchResults();
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                return stepHorizontalRecyclerFocus(horizontalRow, focused, keyCode, repeatCount,
                        115L, false, () -> railSearch.requestFocus());
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                if (horizontalRow == searchShortsRecycler) {
                    if (searchWatchedRecycler.getVisibility() == View.VISIBLE && searchWatchedAdapter.getItemCount() > 0) {
                        focusFirstRecyclerItem(searchWatchedRecycler);
                    } else if (searchResultsRecycler.getVisibility() == View.VISIBLE && searchResultAdapter.getItemCount() > 0) {
                        focusFirstRecyclerItem(searchResultsRecycler);
                    } else {
                        findViewById(R.id.btnKeyGo).requestFocus();
                    }
                    return true;
                }
                if (horizontalRow == searchWatchedRecycler) {
                    if (searchResultsRecycler.getVisibility() == View.VISIBLE && searchResultAdapter.getItemCount() > 0) {
                        focusFirstRecyclerItem(searchResultsRecycler);
                    } else {
                        findViewById(R.id.btnKeyGo).requestFocus();
                    }
                    return true;
                }
                findViewById(R.id.btnKeyGo).requestFocus();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (horizontalRow == searchResultsRecycler) {
                    if (searchWatchedRecycler.getVisibility() == View.VISIBLE && searchWatchedAdapter.getItemCount() > 0) {
                        focusFirstRecyclerItem(searchWatchedRecycler);
                    } else if (searchShortsRecycler.getVisibility() == View.VISIBLE && searchShortsAdapter.getItemCount() > 0) {
                        focusFirstRecyclerItem(searchShortsRecycler);
                    }
                    return true;
                }
                if (horizontalRow == searchWatchedRecycler) {
                    if (searchShortsRecycler.getVisibility() == View.VISIBLE && searchShortsAdapter.getItemCount() > 0) {
                        focusFirstRecyclerItem(searchShortsRecycler);
                    }
                    return true;
                }
                return true;
            }
        }

        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
            boolean atLeftEdge = focused == btnVoiceSearch || focused == btnKeySymbols;
            if (isDescendantOf(focused, keyboardGrid)) {
                int pos = findChildAdapterPositionContaining(keyboardGrid, focused);
                atLeftEdge = (pos >= 0 && (pos % 7 == 0));
            }
            if (atLeftEdge) {
                railSearch.requestFocus();
                return true;
            }
            if (isDescendantOf(focused, searchSuggestionsRecycler)) {
                keyboardGrid.requestFocus();
                return true;
            }
        } else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            boolean atRightEdge = focused == findViewById(R.id.btnKeyGo) || focused == searchInput;
            if (isDescendantOf(focused, keyboardGrid)) {
                int pos = findChildAdapterPositionContaining(keyboardGrid, focused);
                atRightEdge = (pos >= 0 && (pos % 7 == 6));
            }
            if (atRightEdge) {
                if (searchSuggestionsRecycler.getVisibility() == View.VISIBLE
                        && suggestionAdapter.getItemCount() > 0) {
                    focusFirstRecyclerItem(searchSuggestionsRecycler);
                } else if (searchResultsRecycler.getVisibility() == View.VISIBLE
                        && searchResultAdapter.getItemCount() > 0) {
                    focusFirstRecyclerItem(searchResultsRecycler);
                }
                return true;
            }
            if (isDescendantOf(focused, searchSuggestionsRecycler)) {
                return true;
            }
        } else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
            boolean atBottomKeys = focused == btnKeySymbols
                    || focused == findViewById(R.id.btnKeySpace)
                    || focused == findViewById(R.id.btnKeyClear)
                    || focused == findViewById(R.id.btnKeyGo);
            if (atBottomKeys) {
                if (searchResultsRecycler.getVisibility() == View.VISIBLE
                        && searchResultAdapter.getItemCount() > 0) {
                    focusFirstRecyclerItem(searchResultsRecycler);
                } else if (searchWatchedRecycler.getVisibility() == View.VISIBLE
                        && searchWatchedAdapter.getItemCount() > 0) {
                    focusFirstRecyclerItem(searchWatchedRecycler);
                } else if (searchShortsRecycler.getVisibility() == View.VISIBLE
                        && searchShortsAdapter.getItemCount() > 0) {
                    focusFirstRecyclerItem(searchShortsRecycler);
                }
                return true;
            }
            if (isDescendantOf(focused, searchSuggestionsRecycler)) {
                if (searchResultsRecycler.getVisibility() == View.VISIBLE
                        && searchResultAdapter.getItemCount() > 0) {
                    focusFirstRecyclerItem(searchResultsRecycler);
                }
                return true;
            }
        }
        return false;
    }

    private void focusFirstRecyclerItem(RecyclerView rv) {
        rv.post(() -> {
            RecyclerView.ViewHolder vh = rv.findViewHolderForAdapterPosition(0);
            if (vh != null) {
                vh.itemView.requestFocus();
            } else {
                rv.requestFocus();
            }
        });
    }

    private boolean shouldBlockVerticalListBoundary(int keyCode) {
        View focused = getCurrentFocus();
        if (focused == null) {
            return false;
        }
        RecyclerView enclosing = findEnclosingTrackedList(focused);
        if (enclosing == null) {
            return false;
        }
        int direction = keyCode == KeyEvent.KEYCODE_DPAD_DOWN ? View.FOCUS_DOWN : View.FOCUS_UP;
        View next = FocusFinder.getInstance().findNextFocus((ViewGroup) getWindow().getDecorView(), focused, direction);
        if (enclosing == chipsRecyclerView) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                if (btnTopBrowseSearch != null && btnTopBrowseSearch.getVisibility() == View.VISIBLE) {
                    btnTopBrowseSearch.requestFocus();
                }
                return true;
            }
            return keyCode == KeyEvent.KEYCODE_DPAD_DOWN && isDescendantOf(next, navRail);
        }
        if (enclosing == osdShelvesRecycler && isOsdRelatedUsingGrid()) {
            int pos = findChildAdapterPositionContaining(osdShelvesRecycler, focused);
            int headerOffset = getOsdGridHeaderOffset();
            int total = headerOffset + (osdRelatedGridAdapter != null ? osdRelatedGridAdapter.getItemCount() : 0);
            if (pos >= 0 && pos < headerOffset) {
                if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                    return total <= headerOffset;
                }
                return false;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP && pos < headerOffset + 3) {
                return false;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN && (pos < 0 || pos + 3 >= total)) {
                return true;
            }
            return false;
        }
        if (enclosing == shelvesRecyclerView || enclosing == osdShelvesRecycler) {
            int rowPos = findChildAdapterPositionContaining(enclosing, focused);
            int totalRows = enclosing.getAdapter() != null ? enclosing.getAdapter().getItemCount() : 0;
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                if (enclosing == shelvesRecyclerView) {
                    if (chipsRecyclerView.getVisibility() == View.VISIBLE && isDescendantOf(next, chipsRecyclerView)) {
                        return false;
                    }
                    if (chipsRecyclerView.getVisibility() != View.VISIBLE && next != null
                            && isDescendantOf(next, btnTopBrowseSearch)) {
                        return false;
                    }
                }
                if (enclosing == shelvesRecyclerView && rowPos == 1 && next != null && isDescendantOf(next, enclosing)) {
                    RecyclerView.ViewHolder row0Vh = enclosing.findViewHolderForAdapterPosition(0);
                    if (row0Vh != null && row0Vh.itemView.getTop() < enclosing.getPaddingTop()) {
                        enclosing.post(() -> enclosing.smoothScrollToPosition(0));
                    }
                }
                if (rowPos > 0 && (next == null || !isDescendantOf(next, enclosing) || isDescendantOf(next, navRail))) {
                    scrollShelfRowAndFocus(enclosing, rowPos - 1);
                    return true;
                }
                if (enclosing == shelvesRecyclerView && rowPos == 0) {
                    if (chipsRecyclerView.getVisibility() == View.VISIBLE) {
                        chipsRecyclerView.requestFocus();
                    } else if (btnTopBrowseSearch != null) {
                        btnTopBrowseSearch.requestFocus();
                    }
                    return true;
                }
            } else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (rowPos >= 0 && rowPos < totalRows - 1) {
                    if (next == null || !isDescendantOf(next, enclosing) || isDescendantOf(next, navRail)) {
                        scrollShelfRowAndFocus(enclosing, rowPos + 1);
                        return true;
                    }
                    return false;
                }
                return true;
            }
        }
        if (enclosing == settingsCategoriesRecycler
                || enclosing == settingsRecyclerView
                || enclosing == drawerOptionsRecycler) {
            int rowPos = findChildAdapterPositionContaining(enclosing, focused);
            int totalRows = enclosing.getAdapter() != null ? enclosing.getAdapter().getItemCount() : 0;
            int preferredChildId = (enclosing == settingsRecyclerView && focused.getId() != View.NO_ID)
                    ? focused.getId() : View.NO_ID;
            if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (rowPos >= 0 && rowPos < totalRows - 1) {
                    if (next == null || !isDescendantOf(next, enclosing) || isDescendantOf(next, navRail)) {
                        scrollListRowAndFocus(enclosing, rowPos + 1, preferredChildId);
                        return true;
                    }
                    return false;
                }
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                if (rowPos > 0) {
                    if (next == null || !isDescendantOf(next, enclosing) || isDescendantOf(next, navRail)) {
                        scrollListRowAndFocus(enclosing, rowPos - 1, preferredChildId);
                        return true;
                    }
                    return false;
                }
                return true;
            }
        }
        if (next == null || !isDescendantOf(next, enclosing)) {
            if (isDescendantOf(next, navRail) || keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                    || enclosing == settingsCategoriesRecycler
                    || enclosing == settingsRecyclerView
                    || enclosing == drawerOptionsRecycler) {
                return true;
            }
        }
        return false;
    }

    private void scrollListRowAndFocus(RecyclerView list, int targetPos, int preferredChildId) {
        list.scrollToPosition(targetPos);
        list.post(() -> {
            RecyclerView.ViewHolder vh = list.findViewHolderForAdapterPosition(targetPos);
            if (vh == null) {
                return;
            }
            View child = preferredChildId != View.NO_ID ? vh.itemView.findViewById(preferredChildId) : null;
            if (child != null && child.isFocusable() && child.getVisibility() == View.VISIBLE) {
                child.requestFocus();
            } else {
                vh.itemView.requestFocus();
            }
        });
    }

    private int findChildAdapterPositionContaining(RecyclerView parent, View descendant) {
        View child = descendant;
        while (child != null && child.getParent() instanceof View && child.getParent() != parent) {
            child = (View) child.getParent();
        }
        if (child == null || child.getParent() != parent) {
            return -1;
        }
        return parent.getChildAdapterPosition(child);
    }

    private void scrollShelfRowAndFocus(RecyclerView parent, int targetRow) {
        parent.scrollToPosition(targetRow);
        parent.post(() -> {
            RecyclerView.ViewHolder vh = parent.findViewHolderForAdapterPosition(targetRow);
            if (vh != null) {
                RecyclerView cards = vh.itemView.findViewById(R.id.shelfCardsRecycler);
                if (cards != null) {
                    RecyclerView.ViewHolder cardVh = cards.findViewHolderForAdapterPosition(0);
                    if (cardVh != null) {
                        cardVh.itemView.requestFocus();
                        return;
                    }
                    cards.requestFocus();
                    return;
                }
                vh.itemView.requestFocus();
            }
        });
    }

    @Nullable
    private RecyclerView findEnclosingTrackedList(View v) {
        RecyclerView[] tracked = {
                shelvesRecyclerView,
                chipsRecyclerView,
                settingsCategoriesRecycler,
                settingsRecyclerView,
                searchResultsRecycler,
                searchWatchedRecycler,
                searchShortsRecycler,
                drawerOptionsRecycler,
                osdShelvesRecycler
        };
        for (RecyclerView rv : tracked) {
            if (rv != null && rv.getVisibility() == View.VISIBLE && isDescendantOf(v, rv)) {
                return rv;
            }
        }
        return null;
    }

    private void showSilentStatusPill(String text) {
        silentStatusPill.setText(text);
        silentStatusPill.setVisibility(View.VISIBLE);
        mainHandler.removeCallbacks(hideSilentPillRunnable);
        mainHandler.postDelayed(hideSilentPillRunnable, 1200);
    }

    private void showOsd() {
        osdContainer.setVisibility(View.VISIBLE);
        osdHeaderGroup.setVisibility(View.VISIBLE);
        osdControlsGroup.setVisibility(View.VISIBLE);
        if (osdActionHint != null) {
            osdActionHint.setVisibility(View.INVISIBLE);
        }
        syncOsdPhase1Peek();
        refreshOsdLayout();
        syncOverlayFocusContainment();
        pillPlayPause.setImageResource(
                playerController.getExoPlayer().isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play);
        updatePlayerProgressUi();
        pillPlayPause.requestFocus();
        resetOsdAutoHide();
    }

    private void syncOsdPhase1Peek() {
        if (osdControlsGroup == null || osdShelvesContainer == null) {
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        boolean hasPeek = hasOsdRelatedContent();
        ViewGroup.MarginLayoutParams ctrlLp = (ViewGroup.MarginLayoutParams) osdControlsGroup.getLayoutParams();
        int targetBottomMargin = hasPeek ? Math.round(118f * density) : 0;
        if (ctrlLp != null && ctrlLp.bottomMargin != targetBottomMargin) {
            ctrlLp.bottomMargin = targetBottomMargin;
            osdControlsGroup.setLayoutParams(ctrlLp);
        }
        if (!hasPeek) {
            osdShelvesContainer.setVisibility(View.GONE);
            osdShelvesContainer.setTranslationY(0f);
            osdShelvesContainer.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            return;
        }
        osdShelvesContainer.setBackground(null);
        osdShelvesContainer.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        osdShelvesContainer.setVisibility(View.VISIBLE);
        if (osdShelvesRecycler != null) {
            osdShelvesRecycler.scrollToPosition(0);
        }
        float peekPx = 132f * density;
        int h = osdShelvesContainer.getHeight();
        if (h > 0) {
            osdShelvesContainer.setTranslationY(Math.max(0f, h - peekPx));
        } else {
            osdShelvesContainer.setTranslationY(Math.max(0f, (410f - 132f) * density));
            osdShelvesContainer.post(() -> {
                if (osdControlsGroup.getVisibility() == View.VISIBLE && hasOsdRelatedContent()) {
                    int measuredH = osdShelvesContainer.getHeight();
                    if (measuredH > 0) {
                        osdShelvesContainer.setTranslationY(Math.max(0f, measuredH - peekPx));
                    }
                }
            });
        }
    }

    private boolean isOsdRelatedUsingGrid() {
        return osdShelvesRecycler != null
                && osdShelvesRecycler.getAdapter() == osdGridConcatAdapter;
    }

    private int getOsdGridHeaderOffset() {
        int offset = 0;
        if (osdQueueHeaderAdapter != null) {
            offset += osdQueueHeaderAdapter.getItemCount();
        }
        if (osdRelatedHeaderAdapter != null) {
            offset += osdRelatedHeaderAdapter.getItemCount();
        }
        return offset;
    }

    private boolean hasOsdRelatedContent() {
        boolean hasQueue = osdQueueHeaderAdapter != null && osdQueueHeaderAdapter.getItemCount() > 0;
        boolean hasMain = settings.isOsdShelvesGridMode()
                ? (osdRelatedGridAdapter != null && osdRelatedGridAdapter.getItemCount() > 0)
                : (osdShelfAdapter != null && osdShelfAdapter.getItemCount() > 0);
        return hasQueue || hasMain;
    }

    private void applyOsdRelatedLayoutMode() {
        if (osdShelvesRecycler == null) {
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        int topPad = Math.round(4f * density);
        int bottomPad = Math.round(16f * density);
        if (osdRelatedHeaderAdapter != null) {
            boolean showHeader = settings.isOsdShelvesGridMode()
                    && osdRelatedGridAdapter != null
                    && osdRelatedGridAdapter.getItemCount() > 0;
            osdRelatedHeaderAdapter.setVisible(showHeader);
        }
        osdShelvesRecycler.setPadding(0, topPad, 0, bottomPad);
        if (settings.isOsdShelvesGridMode()) {
            if (osdShelvesRecycler.getAdapter() != osdGridConcatAdapter) {
                GridLayoutManager glm = new GridLayoutManager(this, 3);
                glm.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
                    @Override
                    public int getSpanSize(int position) {
                        return position < getOsdGridHeaderOffset() ? 3 : 1;
                    }
                });
                osdShelvesRecycler.setLayoutManager(glm);
                osdShelvesRecycler.setAdapter(osdGridConcatAdapter);
            }
            if (osdGridItemDecoration != null) {
                osdShelvesRecycler.removeItemDecoration(osdGridItemDecoration);
                osdShelvesRecycler.addItemDecoration(osdGridItemDecoration);
            }
        } else {
            if (osdGridItemDecoration != null) {
                osdShelvesRecycler.removeItemDecoration(osdGridItemDecoration);
            }
            if (osdShelvesRecycler.getAdapter() != osdShelfConcatAdapter) {
                osdShelvesRecycler.setLayoutManager(new LinearLayoutManager(this, RecyclerView.VERTICAL, false));
                osdShelvesRecycler.setAdapter(osdShelfConcatAdapter);
            }
        }
    }

    private void showOsdShelvesPhase() {
        if (!hasOsdRelatedContent()) {
            return;
        }
        osdContainer.setVisibility(View.VISIBLE);
        osdHeaderGroup.setVisibility(View.GONE);
        osdControlsGroup.setVisibility(View.GONE);
        osdShelvesContainer.setBackgroundResource(R.drawable.bg_osd_bottom_gradient);
        osdShelvesContainer.setTranslationY(0f);
        osdShelvesContainer.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        osdShelvesContainer.setVisibility(View.VISIBLE);
        syncOverlayFocusContainment();
        osdShelvesRecycler.scrollToPosition(0);
        boolean hasQueue = osdQueueHeaderAdapter != null && osdQueueHeaderAdapter.getItemCount() > 0;
        osdShelvesRecycler.post(() -> {
            if (osdShelvesContainer.getVisibility() != View.VISIBLE
                    || osdControlsGroup.getVisibility() == View.VISIBLE) {
                return;
            }
            if (hasQueue) {
                focusActiveQueueItemInOsd();
                return;
            }
            int firstCardPos = isOsdRelatedUsingGrid() ? getOsdGridHeaderOffset() : 0;
            RecyclerView.ViewHolder vh = osdShelvesRecycler.findViewHolderForAdapterPosition(firstCardPos);
            if (vh != null && vh.itemView instanceof ViewGroup) {
                if (!isOsdRelatedUsingGrid()) {
                    RecyclerView rowCards = vh.itemView.findViewById(R.id.shelfCardsRecycler);
                    if (rowCards != null) {
                        RecyclerView.ViewHolder cardVh = rowCards.findViewHolderForAdapterPosition(0);
                        if (cardVh != null) {
                            cardVh.itemView.requestFocus();
                            return;
                        }
                    }
                }
                vh.itemView.requestFocus();
            } else {
                osdShelvesRecycler.requestFocus();
            }
        });
        resetOsdAutoHide();
    }

    private boolean isFocusInFirstOsdShelfRow(@Nullable View focused) {
        if (focused == null) {
            return false;
        }
        if (osdQueueHeaderAdapter != null && osdQueueHeaderAdapter.getItemCount() > 0) {
            RecyclerView queueRv = osdQueueHeaderAdapter.getBoundRecycler();
            return queueRv != null && isDescendantOf(focused, queueRv);
        }
        if (!isDescendantOf(focused, osdShelvesRecycler)) {
            return false;
        }
        if (isOsdRelatedUsingGrid()) {
            int pos = findChildAdapterPositionContaining(osdShelvesRecycler, focused);
            int headerOffset = getOsdGridHeaderOffset();
            return pos >= headerOffset && pos < headerOffset + 3;
        }
        View rowView = focused;
        while (rowView.getParent() instanceof View && rowView.getParent() != osdShelvesRecycler) {
            rowView = (View) rowView.getParent();
        }
        if (rowView.getParent() != osdShelvesRecycler) {
            return true;
        }
        return osdShelvesRecycler.getChildAdapterPosition(rowView) <= 0;
    }

    private boolean isFocusInFirstOsdRelatedRowBelowQueue(@Nullable View focused) {
        if (focused == null || osdQueueHeaderAdapter == null || osdQueueHeaderAdapter.getItemCount() <= 0) {
            return false;
        }
        RecyclerView queueRv = osdQueueHeaderAdapter.getBoundRecycler();
        if (queueRv != null && isDescendantOf(focused, queueRv)) {
            return false;
        }
        if (!isDescendantOf(focused, osdShelvesRecycler)) {
            return false;
        }
        int pos = findChildAdapterPositionContaining(osdShelvesRecycler, focused);
        if (isOsdRelatedUsingGrid()) {
            int headerOffset = getOsdGridHeaderOffset();
            return pos >= headerOffset && pos < headerOffset + 3;
        }
        return pos == 1;
    }

    private void focusActiveQueueItemInOsd() {
        if (osdShelvesRecycler == null || osdQueueHeaderAdapter == null
                || osdQueueHeaderAdapter.getItemCount() <= 0 || osdQueueAdapter == null
                || osdQueueAdapter.getItemCount() <= 0) {
            return;
        }
        osdShelvesRecycler.scrollToPosition(0);
        osdShelvesRecycler.post(() -> {
            if (osdShelvesContainer.getVisibility() != View.VISIBLE
                    || osdControlsGroup.getVisibility() == View.VISIBLE) {
                return;
            }
            RecyclerView queueRv = osdQueueHeaderAdapter.getBoundRecycler();
            if (queueRv == null) {
                return;
            }
            int focusIdx = Math.max(0, mixQueueManager.getCurrentIndex());
            if (focusIdx >= osdQueueAdapter.getItemCount()) {
                focusIdx = 0;
            }
            int targetIdx = focusIdx;
            RecyclerView.ViewHolder qvh = queueRv.findViewHolderForAdapterPosition(targetIdx);
            if (qvh != null) {
                qvh.itemView.requestFocus();
            } else {
                queueRv.scrollToPosition(targetIdx);
                queueRv.post(() -> {
                    RecyclerView.ViewHolder vh2 = queueRv.findViewHolderForAdapterPosition(targetIdx);
                    if (vh2 != null) {
                        vh2.itemView.requestFocus();
                    } else {
                        RecyclerView.ViewHolder fallback = queueRv.findViewHolderForAdapterPosition(0);
                        if (fallback != null) {
                            fallback.itemView.requestFocus();
                        } else {
                            queueRv.requestFocus();
                        }
                    }
                });
            }
        });
    }

    private void stepSeekPreview(int deltaSeconds) {
        long duration = Math.max(0L, playerController.getExoPlayer().getDuration());
        if (duration <= 0L) {
            playerController.seekBySeconds(deltaSeconds);
            return;
        }
        long currentPos = Math.max(0L, playerController.getExoPlayer().getCurrentPosition());
        if (!isSeekPreviewPending) {
            isSeekPreviewPending = true;
            pendingSeekTargetMs = currentPos;
        }
        long next = pendingSeekTargetMs + (deltaSeconds * 1000L);
        pendingSeekTargetMs = Math.max(0L, Math.min(duration, next));
        if (osdContainer.getVisibility() != View.VISIBLE || osdControlsGroup.getVisibility() != View.VISIBLE) {
            showOsd();
        }
        osdSeekBar.requestFocus();
        updateSeekPreviewUi();
        resetOsdAutoHide();
    }

    private void commitSeekPreview() {
        if (!isSeekPreviewPending) {
            return;
        }
        long target = pendingSeekTargetMs;
        cancelSeekPreview(false);
        playerController.seekToMs(target);
        updatePlayerProgressUi();
        resetOsdAutoHide();
    }

    private void cancelSeekPreview(boolean refreshUi) {
        isSeekPreviewPending = false;
        pendingSeekTargetMs = 0L;
        if (osdActionHint != null) {
            osdActionHint.setVisibility(View.INVISIBLE);
        }
        if (refreshUi) {
            updatePlayerProgressUi();
        }
    }

    private void updateSeekPreviewUi() {
        long dur = Math.max(0L, playerController.getExoPlayer().getDuration());
        long curPos = Math.max(0L, playerController.getExoPlayer().getCurrentPosition());
        if (dur <= 0L) {
            return;
        }
        int progress = (int) ((pendingSeekTargetMs * 1000L) / dur);
        osdSeekBar.setProgress(Math.max(0, Math.min(1000, progress)));
        long bufferedPos = Math.max(curPos, playerController.getExoPlayer().getBufferedPosition());
        int bufferedProgress = (int) ((bufferedPos * 1000L) / dur);
        osdSeekBar.setSecondaryProgress(Math.max(0, Math.min(1000, bufferedProgress)));

        String targetFormatted = YouTubeExtractorService.formatDuration(pendingSeekTargetMs / 1000L);
        if (targetFormatted.isEmpty()) {
            targetFormatted = "0:00";
        }
        long deltaSec = Math.round((pendingSeekTargetMs - curPos) / 1000.0);
        String deltaText = (deltaSec >= 0 ? "+" : "") + deltaSec + "s";
        osdTimeCurrent.setTextColor(ContextCompat.getColor(this, R.color.yt_red));
        osdTimeCurrent.setText(targetFormatted + " (" + deltaText + ")");

        long remain = dur - pendingSeekTargetMs;
        if (remain > 0L) {
            osdTimeRemaining.setVisibility(View.VISIBLE);
            osdTimeRemaining.setText("-" + YouTubeExtractorService.formatDuration(remain / 1000L));
        } else {
            osdTimeRemaining.setVisibility(View.GONE);
        }
        syncOsdMetaSeparator();
        if (osdActionHint != null) {
            osdActionHint.setText(getString(R.string.seek_preview_hint, targetFormatted, deltaText));
            osdActionHint.setVisibility(View.VISIBLE);
        }
    }

    private void hideOsd() {
        cancelSeekPreview(false);
        mainHandler.removeCallbacks(hideOsdRunnable);
        osdShelvesContainer.setTranslationY(0f);
        osdShelvesContainer.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        osdShelvesContainer.setVisibility(View.GONE);
        osdControlsGroup.setVisibility(View.VISIBLE);
        osdHeaderGroup.setVisibility(View.VISIBLE);
        osdContainer.setVisibility(View.GONE);
        syncOverlayFocusContainment();
        playerOverlay.requestFocus();
    }

    private void resetOsdAutoHide() {
        mainHandler.removeCallbacks(hideOsdRunnable);
        if (playerRightDrawer.getVisibility() != View.VISIBLE) {
            mainHandler.postDelayed(hideOsdRunnable, settings.getOsdAutoHideMs());
        }
    }

    private String lastSavedProgressVideoId = "";
    private long lastSavedProgressElapsedMs = 0L;

    private void persistCurrentWatchProgress(boolean forceCompleted) {
        if (historyRepository == null || currentPlayingMedia == null || playerController == null) {
            return;
        }
        String vid = currentPlayingMedia.getVideoId();
        if (vid == null || vid.isEmpty() || currentPlayingMedia.isLive()) {
            return;
        }
        long dur = Math.max(0L, playerController.getExoPlayer().getDuration());
        if (dur <= 0L && currentPlayingMedia.getDurationSeconds() > 0L) {
            dur = currentPlayingMedia.getDurationSeconds() * 1000L;
        }
        long pos = forceCompleted && dur > 0L ? dur : Math.max(0L, playerController.getExoPlayer().getCurrentPosition());
        if (forceCompleted && dur <= 0L) {
            dur = Math.max(pos, 60_000L);
            pos = dur;
        }
        historyRepository.saveWatchProgress(vid, pos, dur);
        final InnerTubeClient.PlaybackTrackingSession trackingSnapshot = activeTrackingSession;
        if (!settings.isGhostMode() && trackingSnapshot != null && vid.equals(trackingSnapshot.videoId)) {
            final long posSec = Math.max(0L, pos / 1000L);
            executor.execute(() -> {
                String token = getValidAccessToken();
                if (token != null && !token.isEmpty()) {
                    innerTubeClient.pingWatchtime(token, trackingSnapshot, posSec, forceCompleted);
                }
            });
        }
    }

    private void refreshVisibleWatchProgress() {
        if (shelfAdapter != null) {
            shelfAdapter.notifyDataSetChanged();
        }
        if (searchResultAdapter != null) {
            searchResultAdapter.notifyDataSetChanged();
        }
        if (searchWatchedAdapter != null) {
            searchWatchedAdapter.notifyDataSetChanged();
        }
        if (searchShortsAdapter != null) {
            searchShortsAdapter.notifyDataSetChanged();
        }
        if (osdShelfAdapter != null) {
            osdShelfAdapter.notifyDataSetChanged();
        }
        if (osdRelatedGridAdapter != null) {
            osdRelatedGridAdapter.notifyDataSetChanged();
        }
    }

    private void updatePlayerProgressUi() {
        if (playerOverlay.getVisibility() != View.VISIBLE || isSeekingFromBar) {
            return;
        }
        if (isSeekPreviewPending) {
            long dur = Math.max(0L, playerController.getExoPlayer().getDuration());
            if (dur > 0) {
                long bufferedPos = Math.max(0L, playerController.getExoPlayer().getBufferedPosition());
                int bufferedProgress = (int) ((bufferedPos * 1000L) / dur);
                osdSeekBar.setSecondaryProgress(Math.max(0, Math.min(1000, bufferedProgress)));
            }
            return;
        }
        long pos = Math.max(0L, playerController.getExoPlayer().getCurrentPosition());
        long dur = Math.max(0L, playerController.getExoPlayer().getDuration());
        PlaybackInfo curInfo = playerController.getCurrentPlaybackInfo();
        boolean isLive = (curInfo != null && curInfo.isLive())
                || playerController.getExoPlayer().isCurrentMediaItemLive();
        if (isLive) {
            osdTimeCurrent.setText("\u25CF " + getString(R.string.badge_live));
            osdTimeCurrent.setTextColor(ContextCompat.getColor(this, R.color.yt_red));
            osdTimeTotal.setText("");
            osdTimeRemaining.setVisibility(View.GONE);
            osdQualityBitrate.setVisibility(View.GONE);
            syncOsdMetaSeparator();
            osdSeekBar.setProgress(1000);
            osdSeekBar.setSecondaryProgress(1000);
        } else {
            osdTimeCurrent.setTextColor(ContextCompat.getColor(this, R.color.yt_text_primary));
            String currentText = YouTubeExtractorService.formatDuration(pos / 1000L);
            osdTimeCurrent.setText(currentText.isEmpty() ? "0:00" : currentText);
            if (dur > 0) {
                String totalText = YouTubeExtractorService.formatDuration(dur / 1000L);
                osdTimeTotal.setText(totalText.isEmpty() ? "0:00" : totalText);
                long remain = dur - pos;
                if (remain > 0) {
                    osdTimeRemaining.setVisibility(View.VISIBLE);
                    osdTimeRemaining.setText("-" + YouTubeExtractorService.formatDuration(remain / 1000L));
                } else {
                    osdTimeRemaining.setVisibility(View.GONE);
                }
                int progress = (int) ((pos * 1000L) / dur);
                osdSeekBar.setProgress(Math.max(0, Math.min(1000, progress)));
                long bufferedPos = Math.max(pos, playerController.getExoPlayer().getBufferedPosition());
                int bufferedProgress = (int) ((bufferedPos * 1000L) / dur);
                osdSeekBar.setSecondaryProgress(Math.max(0, Math.min(1000, bufferedProgress)));
                long nowMs = System.currentTimeMillis();
                String curVid = currentPlayingMedia != null ? currentPlayingMedia.getVideoId() : "";
                if (!curVid.equals(lastSavedProgressVideoId) || (nowMs - lastSavedProgressElapsedMs) >= 5000L) {
                    lastSavedProgressVideoId = curVid;
                    lastSavedProgressElapsedMs = nowMs;
                    persistCurrentWatchProgress(false);
                }
            } else {
                osdSeekBar.setProgress(0);
                osdSeekBar.setSecondaryProgress(0);
                osdTimeRemaining.setVisibility(View.GONE);
            }

            // Update quality and bitrate
            androidx.media3.common.Format videoFormat = playerController.getExoPlayer().getVideoFormat();
            if (videoFormat != null && playerOverlay.getVisibility() == View.VISIBLE) {
                osdQualityBitrate.setVisibility(View.VISIBLE);
                String resolution = videoFormat.height > 0 ? videoFormat.height + "p" : "Auto";
                String bitrateLabel = formatBitrateLabel(resolveActiveVideoBitrateBps(videoFormat));
                osdQualityBitrate.setText(bitrateLabel.isEmpty() ? resolution : (resolution + " \u00B7 " + bitrateLabel));
            } else {
                osdQualityBitrate.setVisibility(View.GONE);
            }
            syncOsdMetaSeparator();
        }
        sponsorBlockCoordinator.onPlaybackTick(pos, dur, settings);
        if (isLyricsVisible && musicLyricsPanel.getVisibility() == View.VISIBLE && lyricsAdapter.getItemCount() > 0) {
            int lineIdx = lyricsAdapter.updateActivePosition(pos);
            if (lineIdx >= 0) {
                musicLyricsRecycler.smoothScrollToPosition(lineIdx);
            }
        }
    }

    private void syncOsdMetaSeparator() {
        if (osdMetaSeparator == null) {
            return;
        }
        boolean bothVisible = osdTimeRemaining != null && osdTimeRemaining.getVisibility() == View.VISIBLE
                && osdQualityBitrate != null && osdQualityBitrate.getVisibility() == View.VISIBLE;
        osdMetaSeparator.setVisibility(bothVisible ? View.VISIBLE : View.GONE);
    }

    private int resolveActiveVideoBitrateBps(androidx.media3.common.Format videoFormat) {
        if (videoFormat != null && videoFormat.bitrate > 0) {
            return videoFormat.bitrate;
        }
        androidx.media3.common.Tracks tracks = playerController.getExoPlayer().getCurrentTracks();
        if (tracks != null) {
            for (androidx.media3.common.Tracks.Group group : tracks.getGroups()) {
                if (group.getType() == androidx.media3.common.C.TRACK_TYPE_VIDEO && group.isSelected()) {
                    for (int i = 0; i < group.length; i++) {
                        if (group.isTrackSelected(i)) {
                            androidx.media3.common.Format tf = group.getTrackFormat(i);
                            if (tf.bitrate > 0) {
                                return tf.bitrate;
                            }
                            if (tf.averageBitrate > 0) {
                                return tf.averageBitrate;
                            }
                            if (tf.peakBitrate > 0) {
                                return tf.peakBitrate;
                            }
                        }
                    }
                }
            }
        }
        com.nitsutech.poptube.extractor.StreamSelector.SelectedStreams sel = playerController.getCurrentSelection();
        if (sel != null && sel.video != null && sel.video.getBitrate() > 0) {
            return sel.video.getBitrate();
        }
        return 0;
    }

    private static String formatBitrateLabel(int bitrateBps) {
        if (bitrateBps <= 0) {
            return "";
        }
        if (bitrateBps >= 1_000_000) {
            return String.format(Locale.US, "%.1f Mbps", bitrateBps / 1_000_000f);
        }
        return Math.max(1, bitrateBps / 1000) + " kbps";
    }

    private String getEffectiveCountryCode() {
        if (settings != null) {
            String configured = settings.getContentCountryCode();
            if (!PlayerSettings.COUNTRY_AUTO.equalsIgnoreCase(configured) && !configured.isEmpty()) {
                return configured;
            }
        }
        String sys = Locale.getDefault().getCountry();
        return (sys != null && !sys.isEmpty()) ? sys.toUpperCase(Locale.ROOT) : PlayerSettings.COUNTRY_DEFAULT;
    }

    private void showVideoContextMenu(MediaItem item) {
        if (item == null) {
            return;
        }
        MediaItem.CardKind kind = item.getCardKind();
        if (kind == MediaItem.CardKind.REFRESH_HOME || kind == MediaItem.CardKind.TOPIC_SEARCH) {
            return;
        }
        List<String> actionIds = new ArrayList<>();
        List<String> actionLabels = new ArrayList<>();
        for (String actionId : settings.getContextMenuOrder()) {
            if (!settings.isContextMenuActionVisible(actionId)) {
                continue;
            }
            if (!isContextActionApplicable(actionId, item)) {
                continue;
            }
            actionIds.add(actionId);
            actionLabels.add(getContextActionLabel(actionId, item));
        }
        if (actionIds.isEmpty()) {
            return;
        }
        int rowMixIdx = actionIds.indexOf(PlayerSettings.CTX_PLAY_ROW_MIX);
        if (rowMixIdx > 1) {
            String rmId = actionIds.remove(rowMixIdx);
            String rmLabel = actionLabels.remove(rowMixIdx);
            int targetIdx = actionIds.contains(PlayerSettings.CTX_PLAY) ? 1 : 0;
            actionIds.add(targetIdx, rmId);
            actionLabels.add(targetIdx, rmLabel);
        }
        if (navigationStack.getCurrent() == NavigationStack.Section.QUEUE
                || (osdShelvesContainer != null && osdShelvesContainer.getVisibility() == View.VISIBLE)) {
            int remIdx = actionIds.indexOf(PlayerSettings.CTX_REMOVE_FROM_QUEUE);
            if (remIdx > 1) {
                String remId = actionIds.remove(remIdx);
                String remLabel = actionLabels.remove(remIdx);
                int targetIdx = actionIds.contains(PlayerSettings.CTX_PLAY) ? 1 : 0;
                actionIds.add(targetIdx, remId);
                actionLabels.add(targetIdx, remLabel);
            }
        }
        System.out.println("[PopTube/ContextMenu] Open for videoId=" + item.getVideoId()
                + ", kind=" + kind + ", actions=" + actionIds);
        String title = item.getTitle() != null && !item.getTitle().trim().isEmpty()
                ? item.getTitle().trim()
                : getString(R.string.ctx_menu_title);
        List<DrawerOptionAdapter.OptionItem> options = new ArrayList<>();
        for (int i = 0; i < actionIds.size(); i++) {
            options.add(new DrawerOptionAdapter.OptionItem(actionLabels.get(i), false, actionIds.get(i)));
        }
        activeContextItem = item;
        lastContextAnchorView = getCurrentFocus();
        if (videoContextTitle != null) {
            videoContextTitle.setText(title);
        }
        if (videoContextSubtitle != null) {
            String ch = item.getChannelName() != null ? item.getChannelName().trim() : "";
            String dur = item.getDurationText() != null ? item.getDurationText().trim() : "";
            String sub = (!ch.isEmpty() && !dur.isEmpty()) ? (ch + " \u00B7 " + dur) : (!ch.isEmpty() ? ch : dur);
            videoContextSubtitle.setText(sub);
            videoContextSubtitle.setVisibility(sub.isEmpty() ? View.GONE : View.VISIBLE);
        }
        if (videoContextThumb != null) {
            String thumb = item.getThumbnailUrl();
            if (thumb != null && !thumb.isEmpty()) {
                Glide.with(this).load(thumb).centerCrop().into(videoContextThumb);
            } else {
                videoContextThumb.setImageDrawable(null);
            }
        }
        if (videoContextAdapter != null) {
            videoContextAdapter.submitList(options);
        }
        if (videoContextMenuOverlay != null) {
            videoContextMenuOverlay.setVisibility(View.VISIBLE);
            syncOverlayFocusContainment();
            videoContextOptionsRecycler.post(() -> focusFirstRecyclerItem(videoContextOptionsRecycler));
        }
    }

    private void closeVideoContextMenu() {
        activeContextItem = null;
        if (videoContextMenuOverlay != null && videoContextMenuOverlay.getVisibility() == View.VISIBLE) {
            videoContextMenuOverlay.setVisibility(View.GONE);
            syncOverlayFocusContainment();
            if (lastContextAnchorView != null && lastContextAnchorView.isAttachedToWindow()) {
                lastContextAnchorView.requestFocus();
            }
            lastContextAnchorView = null;
        }
    }

    private boolean isContextActionApplicable(String actionId, MediaItem item) {
        MediaItem.CardKind kind = item.getCardKind();
        boolean isChannel = kind == MediaItem.CardKind.CHANNEL;
        boolean isPlaylist = kind == MediaItem.CardKind.PLAYLIST;
        boolean isPlayableVideo = !isChannel && !isPlaylist
                && item.getVideoId() != null && !item.getVideoId().isEmpty();
        switch (actionId) {
            case PlayerSettings.CTX_PLAY:
                return true;
            case PlayerSettings.CTX_PLAY_ROW_MIX:
                return isPlayableVideo && findShelfContaining(item) != null;
            case PlayerSettings.CTX_PLAY_NEXT:
            case PlayerSettings.CTX_ADD_QUEUE:
            case PlayerSettings.CTX_WATCH_LATER:
            case PlayerSettings.CTX_MARK_WATCHED:
            case PlayerSettings.CTX_SHARE_LINK:
                return isPlayableVideo;
            case PlayerSettings.CTX_REMOVE_FROM_QUEUE:
                return isPlayableVideo
                        && (navigationStack.getCurrent() == NavigationStack.Section.QUEUE
                        || (osdShelvesContainer != null && osdShelvesContainer.getVisibility() == View.VISIBLE))
                        && findQueueIndexForItem(item) >= 0;
            case PlayerSettings.CTX_OPEN_CHANNEL:
                return !isChannel && ((item.getChannelId() != null && !item.getChannelId().trim().isEmpty())
                        || (item.getChannelName() != null && !item.getChannelName().trim().isEmpty()));
            case PlayerSettings.CTX_NOT_INTERESTED:
                return isPlayableVideo;
            case PlayerSettings.CTX_REMOVE_HISTORY:
                return isPlayableVideo && isInLocalWatchHistory(item.getVideoId());
            case PlayerSettings.CTX_OPEN_PLAYLIST:
                return !isPlaylist && item.getPlaylistId() != null && !item.getPlaylistId().trim().isEmpty();
            case PlayerSettings.CTX_SEARCH_SIMILAR:
                return item.getTitle() != null && !item.getTitle().trim().isEmpty();
            default:
                return false;
        }
    }

    private String getContextActionLabel(String actionId, MediaItem item) {
        MediaItem.CardKind kind = item.getCardKind();
        switch (actionId) {
            case PlayerSettings.CTX_PLAY:
                if (kind == MediaItem.CardKind.PLAYLIST) return getString(R.string.ctx_action_open_playlist_item);
                if (kind == MediaItem.CardKind.CHANNEL) return getString(R.string.ctx_action_open_channel_item);
                return getString(R.string.ctx_action_play);
            case PlayerSettings.CTX_PLAY_NEXT:
                return getString(R.string.ctx_action_play_next);
            case PlayerSettings.CTX_PLAY_ROW_MIX:
                return getString(R.string.ctx_action_play_row_mix);
            case PlayerSettings.CTX_ADD_QUEUE:
                return getString(R.string.ctx_action_add_queue);
            case PlayerSettings.CTX_REMOVE_FROM_QUEUE:
                return getString(R.string.ctx_action_remove_queue);
            case PlayerSettings.CTX_WATCH_LATER:
                return isInLocalWatchLater(item.getVideoId())
                        ? getString(R.string.ctx_action_remove_watch_later)
                        : getString(R.string.ctx_action_save_watch_later);
            case PlayerSettings.CTX_OPEN_CHANNEL:
                return getString(R.string.ctx_action_open_channel);
            case PlayerSettings.CTX_NOT_INTERESTED:
                return getString(R.string.ctx_action_not_interested);
            case PlayerSettings.CTX_MARK_WATCHED:
                return (historyRepository != null && historyRepository.isWatchedOrStarted(item.getVideoId()))
                        ? getString(R.string.ctx_action_mark_unwatched)
                        : getString(R.string.ctx_action_mark_watched);
            case PlayerSettings.CTX_REMOVE_HISTORY:
                return getString(R.string.ctx_action_remove_history);
            case PlayerSettings.CTX_OPEN_PLAYLIST:
                return getString(R.string.ctx_action_open_playlist);
            case PlayerSettings.CTX_SEARCH_SIMILAR:
                return getString(R.string.ctx_action_search_similar);
            case PlayerSettings.CTX_SHARE_LINK:
                return getString(R.string.ctx_action_share_link);
            default:
                return actionId;
        }
    }

    private void executeContextMenuAction(String actionId, MediaItem item) {
        System.out.println("[PopTube/ContextMenu] Execute action=" + actionId + ", videoId=" + item.getVideoId());
        switch (actionId) {
            case PlayerSettings.CTX_PLAY:
                playMediaItem(item);
                break;
            case PlayerSettings.CTX_PLAY_ROW_MIX:
                playRowMix(item);
                break;
            case PlayerSettings.CTX_PLAY_NEXT:
                mixQueueManager.playNext(item);
                if (fullPlayerView != null && fullPlayerView.getVisibility() == View.VISIBLE) {
                    rebuildOsdShelves(playerController != null ? playerController.getCurrentPlaybackInfo() : null);
                }
                String titleNext = item.getTitle() != null ? item.getTitle() : "";
                Toast.makeText(this, getString(R.string.ctx_toast_added_next, titleNext), Toast.LENGTH_SHORT).show();
                break;
            case PlayerSettings.CTX_ADD_QUEUE:
                mixQueueManager.addToQueue(item);
                if (fullPlayerView != null && fullPlayerView.getVisibility() == View.VISIBLE) {
                    rebuildOsdShelves(playerController != null ? playerController.getCurrentPlaybackInfo() : null);
                }
                String titleQueue = item.getTitle() != null ? item.getTitle() : "";
                Toast.makeText(this, getString(R.string.ctx_toast_added_queue, titleQueue), Toast.LENGTH_SHORT).show();
                break;
            case PlayerSettings.CTX_REMOVE_FROM_QUEUE: {
                int idx = findQueueIndexForItem(item);
                if (idx >= 0) {
                    mixQueueManager.removeAt(idx);
                    if (navigationStack.getCurrent() == NavigationStack.Section.QUEUE) {
                        loadQueueSection();
                    }
                    if (fullPlayerView != null && fullPlayerView.getVisibility() == View.VISIBLE) {
                        rebuildOsdShelves(playerController != null ? playerController.getCurrentPlaybackInfo() : null);
                    }
                    Toast.makeText(this, R.string.ctx_toast_removed_queue, Toast.LENGTH_SHORT).show();
                }
                break;
            }
            case PlayerSettings.CTX_WATCH_LATER:
                if (accountRepository != null) {
                    boolean added = accountRepository.toggleLocalWatchLater(item);
                    Toast.makeText(this,
                            added ? R.string.ctx_action_save_watch_later : R.string.ctx_action_remove_watch_later,
                            Toast.LENGTH_SHORT).show();
                }
                break;
            case PlayerSettings.CTX_OPEN_CHANNEL:
                openChannelBrowseView(item);
                break;
            case PlayerSettings.CTX_NOT_INTERESTED:
                hideVideoFromVisibleShelves(item.getVideoId());
                Toast.makeText(this, R.string.ctx_toast_not_interested, Toast.LENGTH_SHORT).show();
                break;
            case PlayerSettings.CTX_MARK_WATCHED:
                if (historyRepository != null) {
                    boolean currentlyWatched = historyRepository.isWatchedOrStarted(item.getVideoId());
                    historyRepository.markAsWatched(item, !currentlyWatched);
                    refreshVisibleWatchProgress();
                    Toast.makeText(this,
                            !currentlyWatched ? R.string.ctx_toast_marked_watched : R.string.ctx_toast_marked_unwatched,
                            Toast.LENGTH_SHORT).show();
                }
                break;
            case PlayerSettings.CTX_REMOVE_HISTORY:
                if (historyRepository != null && item.getVideoId() != null) {
                    historyRepository.removeFromWatchHistory(item.getVideoId());
                    historyRepository.markAsWatched(item, false);
                    refreshVisibleWatchProgress();
                    if (navigationStack.getCurrent() == NavigationStack.Section.LIBRARY) {
                        reloadCurrentSection();
                    }
                    Toast.makeText(this, R.string.ctx_toast_removed_history, Toast.LENGTH_SHORT).show();
                }
                break;
            case PlayerSettings.CTX_OPEN_PLAYLIST:
                openPlaylistBrowseView(item);
                break;
            case PlayerSettings.CTX_SEARCH_SIMILAR:
                if (item.getTitle() != null && !item.getTitle().trim().isEmpty()) {
                    selectSection(NavigationStack.Section.SEARCH, true);
                    if (searchInput != null) {
                        searchInput.setText(item.getTitle().trim());
                    }
                    executeSearch(item.getTitle().trim());
                }
                break;
            case PlayerSettings.CTX_SHARE_LINK:
                showShareVideoDialog(item);
                break;
            default:
                break;
        }
    }

    private boolean isInLocalWatchLater(String videoId) {
        if (accountRepository == null || videoId == null || videoId.isEmpty()) {
            return false;
        }
        for (MediaItem m : accountRepository.getLocalWatchLater()) {
            if (videoId.equals(m.getVideoId())) {
                return true;
            }
        }
        return false;
    }

    private boolean isInLocalWatchHistory(String videoId) {
        if (historyRepository == null || videoId == null || videoId.isEmpty()) {
            return false;
        }
        for (MediaItem m : historyRepository.getWatchHistory()) {
            if (videoId.equals(m.getVideoId())) {
                return true;
            }
        }
        return false;
    }

    private void hideVideoFromVisibleShelves(String videoId) {
        if (videoId == null || videoId.isEmpty() || shelfAdapter == null) {
            return;
        }
        List<ShelfSection> updated = new ArrayList<>();
        for (ShelfSection sec : shelfAdapter.getShelvesSnapshot()) {
            List<MediaItem> filtered = new ArrayList<>();
            for (MediaItem m : sec.getItems()) {
                if (!videoId.equals(m.getVideoId())) {
                    filtered.add(m);
                }
            }
            if (!filtered.isEmpty()) {
                ShelfSection copy = new ShelfSection(sec.getTitle(), filtered);
                copy.setCardStyle(sec.getCardStyle());
                copy.setShowMusicLogo(sec.isShowMusicLogo());
                copy.setExtendable(sec.isExtendable());
                updated.add(copy);
            }
        }
        shelfAdapter.submitList(updated);
    }

    private void showShareVideoDialog(MediaItem item) {
        String watchUrl = item.getWatchUrl();
        if (watchUrl == null || watchUrl.isEmpty()) {
            return;
        }
        android.graphics.Bitmap qr = QrCodeGenerator.generate(watchUrl, 360);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);
        if (qr != null) {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(qr);
            int size = Math.round(180 * getResources().getDisplayMetrics().density);
            box.addView(iv, new LinearLayout.LayoutParams(size, size));
        }
        TextView tv = new TextView(this);
        tv.setText(watchUrl);
        tv.setTextColor(ContextCompat.getColor(this, R.color.yt_text_primary));
        tv.setPadding(0, pad / 2, 0, 0);
        tv.setTextIsSelectable(true);
        box.addView(tv);
        new AlertDialog.Builder(this)
                .setTitle(R.string.ctx_share_title)
                .setView(box)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private void showContentCountryPicker() {
        List<String> codes = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        codes.add(PlayerSettings.COUNTRY_AUTO);
        labels.add(getString(R.string.setting_content_country_auto));

        String[] pinned = {"AR", "US", "ES", "MX", "BR", "CL", "CO", "UY", "PE", "GB", "CA", "KR", "JP", "DE", "FR", "IT", "PT"};
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String p : pinned) {
            if (seen.add(p)) {
                codes.add(p);
                labels.add(SettingsCoordinator.formatCountryLabel(this, p));
            }
        }

        List<String> rest = new ArrayList<>();
        for (String iso : Locale.getISOCountries()) {
            String upper = iso.toUpperCase(Locale.ROOT);
            if (seen.add(upper)) {
                rest.add(upper);
            }
        }
        java.text.Collator collator = java.text.Collator.getInstance(Locale.getDefault());
        collator.setStrength(java.text.Collator.PRIMARY);
        rest.sort((a, b) -> collator.compare(
                SettingsCoordinator.formatCountryLabel(this, a),
                SettingsCoordinator.formatCountryLabel(this, b)));
        for (String code : rest) {
            codes.add(code);
            labels.add(SettingsCoordinator.formatCountryLabel(this, code));
        }

        String current = settings.getContentCountryCode();
        int checkedIndex = Math.max(0, codes.indexOf(current));

        String[] items = labels.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle(R.string.country_picker_title)
                .setSingleChoiceItems(items, checkedIndex, (dialog, which) -> {
                    String chosenCode = codes.get(which);
                    settings.setContentCountryCode(chosenCode);
                    settingsRepository.save(settings);
                    refreshSettingsRows();
                    String chosenLabel = labels.get(which);
                    Toast.makeText(this, getString(R.string.country_changed_toast, chosenLabel), Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showCommentApiKeyDialog(String provider) {
        boolean isGemini = PlayerSettings.COMMENT_TRANSLATE_GEMINI.equalsIgnoreCase(provider);
        String current = isGemini ? settings.getGeminiApiKey() : settings.getOpenRouterApiKey();
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("API Key");
        if (current != null) {
            input.setText(current);
            input.setSelection(current.length());
        }
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad, pad, pad);
        new AlertDialog.Builder(this)
                .setTitle(isGemini ? R.string.setting_gemini_api_key_title : R.string.setting_openrouter_api_key_title)
                .setView(input)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String val = input.getText() != null ? input.getText().toString().trim() : "";
                    if (isGemini) {
                        settings.setGeminiApiKey(val);
                    } else {
                        settings.setOpenRouterApiKey(val);
                    }
                    settingsRepository.save(settings);
                    refreshSettingsRows();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private enum DrawerMode {
        QUALITY,
        SPEED,
        CAPTIONS,
        CHAPTERS,
        STATS,
        SAVE_PLAYLIST,
        COMMENTS,
        COMMENT_THREAD,
        QUEUE,
        SLEEP_TIMER,
        DESCRIPTION,
        MEDIA_MODE,
        MORE_TOOLS,
        AUDIO_TRACK,
        AUTOPLAY
    }

    private DrawerMode activeDrawerMode = DrawerMode.QUALITY;

    private void openQualityDrawer() {
        PlaybackInfo info = playerController.getCurrentPlaybackInfo();
        if (info == null) {
            return;
        }
        activeDrawerMode = DrawerMode.QUALITY;
        drawerTitle.setText(R.string.drawer_quality_title);
        drawerStatsScroll.setVisibility(View.GONE);
        drawerOptionsRecycler.setVisibility(View.VISIBLE);

        StreamSelector.SelectedStreams selected = playerController.getCurrentSelection();
        List<DrawerOptionAdapter.OptionItem> options = new ArrayList<>();
        options.add(new DrawerOptionAdapter.OptionItem(
                getString(R.string.drawer_quality_auto), false, null));
        for (StreamVariant v : StreamSelector.getSelectableVideoQualities(info)) {
            boolean isActive = selected != null && selected.video != null && selected.video.getItag() == v.getItag();
            options.add(new DrawerOptionAdapter.OptionItem(v.getDisplayLabel(), isActive, v));
        }
        drawerOptionAdapter.submitList(options);
        openRightDrawer();
    }

    private void openSpeedDrawer() {
        activeDrawerMode = DrawerMode.SPEED;
        drawerTitle.setText(R.string.drawer_speed_title);
        drawerStatsScroll.setVisibility(View.GONE);
        drawerOptionsRecycler.setVisibility(View.VISIBLE);

        float[] speeds = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f};
        List<DrawerOptionAdapter.OptionItem> options = new ArrayList<>();
        for (float s : speeds) {
            boolean active = Math.abs(playerController.getCurrentSpeed() - s) < 0.01f;
            options.add(new DrawerOptionAdapter.OptionItem(s + "x", active, s));
        }
        drawerOptionAdapter.submitList(options);
        openRightDrawer();
    }

    private void openCaptionsDrawer() {
        PlaybackInfo info = playerController.getCurrentPlaybackInfo();
        if (info == null) {
            return;
        }
        if (info.getSubtitles() == null || info.getSubtitles().isEmpty()) {
            Toast.makeText(this, R.string.shorts_no_captions, Toast.LENGTH_SHORT).show();
            return;
        }
        activeDrawerMode = DrawerMode.CAPTIONS;
        drawerTitle.setText(R.string.drawer_captions_title);
        drawerStatsScroll.setVisibility(View.GONE);
        drawerOptionsRecycler.setVisibility(View.VISIBLE);

        SubtitleTrack active = activePrimarySubtitleTrack != null
                ? activePrimarySubtitleTrack : playerController.getCurrentSubtitle();
        List<DrawerOptionAdapter.OptionItem> options = new ArrayList<>();
        options.add(new DrawerOptionAdapter.OptionItem(
                getString(R.string.drawer_dual_subtitles_toggle,
                        getString(settings.isSecondarySubtitlesEnabled() ? R.string.state_on : R.string.state_off)),
                settings.isSecondarySubtitlesEnabled(),
                "toggle_dual"));
        options.add(new DrawerOptionAdapter.OptionItem(getString(R.string.drawer_captions_off), active == null, null));
        String activeUrl = active != null && active.getUrl() != null ? active.getUrl() : "";
        options.add(new DrawerOptionAdapter.OptionItem(
                getString(R.string.caption_translate_es), activeUrl.endsWith("#tlang=es"), "translate:es"));
        options.add(new DrawerOptionAdapter.OptionItem(
                getString(R.string.caption_translate_en), activeUrl.endsWith("#tlang=en"), "translate:en"));
        options.add(new DrawerOptionAdapter.OptionItem(
                getString(R.string.caption_save_as_general_default), false, "save_general_subtitle"));
        for (SubtitleTrack st : info.getSubtitles()) {
            boolean isCurrent = active != null && active.getUrl().equals(st.getUrl());
            String label = st.getDisplayName() != null && !st.getDisplayName().isEmpty()
                    ? st.getDisplayName() : st.getLanguageCode();
            options.add(new DrawerOptionAdapter.OptionItem(label, isCurrent, st));
        }
        drawerOptionAdapter.submitList(options);
        openRightDrawer();
    }

    private void openChaptersDrawer() {
        PlaybackInfo info = playerController.getCurrentPlaybackInfo();
        if (info == null) {
            return;
        }
        activeDrawerMode = DrawerMode.CHAPTERS;
        drawerTitle.setText(R.string.drawer_chapters_title);
        if (info.getChapters() == null || info.getChapters().isEmpty()) {
            drawerStatsScroll.setVisibility(View.VISIBLE);
            drawerStatsBody.setText(R.string.drawer_chapters_empty);
            drawerOptionsRecycler.setVisibility(View.GONE);
        } else {
            drawerStatsScroll.setVisibility(View.GONE);
            drawerOptionsRecycler.setVisibility(View.VISIBLE);
            List<DrawerOptionAdapter.OptionItem> options = new ArrayList<>();
            for (VideoChapter ch : info.getChapters()) {
                String label = YouTubeExtractorService.formatDuration(ch.getStartMs() / 1000L)
                        + "  \u00B7  " + ch.getTitle();
                options.add(new DrawerOptionAdapter.OptionItem(label, false, ch));
            }
            drawerOptionAdapter.submitList(options);
        }
        openRightDrawer();
    }

    private void openDescriptionDrawer() {
        PlaybackInfo info = playerController.getCurrentPlaybackInfo();
        activeDrawerMode = DrawerMode.DESCRIPTION;
        drawerTitle.setText(R.string.drawer_description_title);

        List<DrawerOptionAdapter.OptionItem> descActions = new ArrayList<>();
        String chName = info != null && info.getChannelName() != null ? info.getChannelName().trim() : "";
        String chId = info != null && info.getChannelId() != null ? info.getChannelId().trim() : "";
        if (!chName.isEmpty() || !chId.isEmpty()) {
            String chLabel = chName.isEmpty()
                    ? getString(R.string.ctx_action_open_channel)
                    : getString(R.string.ctx_action_open_channel) + " · " + chName;
            descActions.add(new DrawerOptionAdapter.OptionItem(chLabel, false, "desc_channel"));
        }
        descActions.add(new DrawerOptionAdapter.OptionItem(
                getString(R.string.player_pill_comments), false, "desc_comments"));
        if (!chId.isEmpty()) {
            descActions.add(new DrawerOptionAdapter.OptionItem(
                    getString(currentChannelSubscribed ? R.string.ctx_action_unsubscribe : R.string.ctx_action_subscribe),
                    currentChannelSubscribed,
                    "desc_subscribe"));
        }
        drawerOptionAdapter.submitList(descActions);
        drawerOptionsRecycler.setVisibility(descActions.isEmpty() ? View.GONE : View.VISIBLE);
        drawerStatsScroll.setVisibility(View.VISIBLE);

        StringBuilder sb = new StringBuilder();
        if (info != null) {
            if (info.getTitle() != null && !info.getTitle().isEmpty()) {
                sb.append(info.getTitle()).append("\n\n");
            }
            String meta = buildPlayerMeta(info);
            if (!meta.isEmpty()) {
                sb.append(meta).append("\n\n");
            }
            if (info.getDescription() != null && !info.getDescription().trim().isEmpty()) {
                sb.append(info.getDescription().trim());
            } else {
                sb.append(getString(R.string.drawer_description_empty));
            }
        } else {
            sb.append(getString(R.string.drawer_description_empty));
        }
        drawerStatsBody.setText(sb.toString());
        openRightDrawer();
    }

    private void openMediaModeDrawer() {
        activeDrawerMode = DrawerMode.MEDIA_MODE;
        drawerTitle.setText(R.string.drawer_media_mode_title);
        drawerStatsScroll.setVisibility(View.GONE);
        drawerOptionsRecycler.setVisibility(View.VISIBLE);

        List<DrawerOptionAdapter.OptionItem> options = new ArrayList<>();
        options.add(new DrawerOptionAdapter.OptionItem(
                getString(R.string.player_mode_video), !isMusicSongMode, "mode_video"));
        options.add(new DrawerOptionAdapter.OptionItem(
                getString(R.string.player_mode_song), isMusicSongMode, "mode_song"));
        if (hasLyricsAvailable) {
            options.add(new DrawerOptionAdapter.OptionItem(
                    getString(R.string.player_pill_lyrics), isLyricsVisible, "mode_lyrics"));
        }
        drawerOptionAdapter.submitList(options);
        openRightDrawer();
    }

    private void toggleCurrentSourceAutoplay() {
        boolean next = !settings.isAutoplayEnabledForSource(currentPlaybackSource);
        settings.setAutoplayEnabledForSource(currentPlaybackSource, next);
        settingsRepository.save(settings);
        syncAutoplayPillUi();
        String srcLabel = getAutoplaySourceLabel(currentPlaybackSource);
        Toast.makeText(
                this,
                getString(next ? R.string.player_toast_autoplay_on : R.string.player_toast_autoplay_off, srcLabel),
                Toast.LENGTH_SHORT
        ).show();
        resetOsdAutoHide();
    }

    private void syncAutoplayPillUi() {
        if (pillAutoplay == null) {
            return;
        }
        boolean enabled = settings.isAutoplayEnabledForSource(currentPlaybackSource);
        pillAutoplay.setImageResource(enabled ? R.drawable.ic_autoplay_on : R.drawable.ic_autoplay_off);
    }

    private String getAutoplaySourceLabel(String source) {
        if (source == null) {
            return getString(R.string.autoplay_src_single);
        }
        switch (source) {
            case PlayerSettings.AUTOPLAY_SRC_MUSIC:
                return getString(R.string.autoplay_src_music);
            case PlayerSettings.AUTOPLAY_SRC_MIX:
                return getString(R.string.autoplay_src_mix);
            case PlayerSettings.AUTOPLAY_SRC_PLAYLIST:
                return getString(R.string.autoplay_src_playlist);
            case PlayerSettings.AUTOPLAY_SRC_WATCH_LATER:
                return getString(R.string.autoplay_src_watch_later);
            case PlayerSettings.AUTOPLAY_SRC_ROW:
                return getString(R.string.autoplay_src_row);
            case PlayerSettings.AUTOPLAY_SRC_ROW_MIX:
                return getString(R.string.autoplay_src_row_mix);
            case PlayerSettings.AUTOPLAY_SRC_QUEUE:
                return getString(R.string.autoplay_src_queue);
            case PlayerSettings.AUTOPLAY_SRC_SINGLE:
            default:
                return getString(R.string.autoplay_src_single);
        }
    }

    private void openAutoplayDrawer() {
        activeDrawerMode = DrawerMode.AUTOPLAY;
        drawerTitle.setText(R.string.drawer_autoplay_title);
        drawerStatsScroll.setVisibility(View.GONE);
        drawerOptionsRecycler.setVisibility(View.VISIBLE);

        List<DrawerOptionAdapter.OptionItem> options = new ArrayList<>();
        String stateOn = getString(R.string.state_on);
        String stateOff = getString(R.string.state_off);
        boolean curEnabled = settings.isAutoplayEnabledForSource(currentPlaybackSource);
        options.add(new DrawerOptionAdapter.OptionItem(
                getString(R.string.drawer_autoplay_current,
                        getAutoplaySourceLabel(currentPlaybackSource),
                        curEnabled ? stateOn : stateOff),
                curEnabled,
                currentPlaybackSource));
        for (String src : PlayerSettings.ALL_AUTOPLAY_SOURCES) {
            if (src.equals(currentPlaybackSource)) {
                continue;
            }
            boolean on = settings.isAutoplayEnabledForSource(src);
            options.add(new DrawerOptionAdapter.OptionItem(
                    getAutoplaySourceLabel(src) + " (" + (on ? stateOn : stateOff) + ")",
                    on,
                    src));
        }
        drawerOptionAdapter.submitList(options);
        openRightDrawer();
    }

    private void openMoreToolsDrawer() {
        activeDrawerMode = DrawerMode.MORE_TOOLS;
        drawerTitle.setText(R.string.drawer_more_title);
        drawerStatsScroll.setVisibility(View.GONE);
        drawerOptionsRecycler.setVisibility(View.VISIBLE);

        List<DrawerOptionAdapter.OptionItem> options = new ArrayList<>();
        options.add(new DrawerOptionAdapter.OptionItem(getString(R.string.drawer_quality_title), false, "tool_quality"));
        if (hasSubtitlesAvailable) {
            options.add(new DrawerOptionAdapter.OptionItem(getString(R.string.drawer_captions_title), false, "tool_captions"));
        }
        options.add(new DrawerOptionAdapter.OptionItem(getString(R.string.drawer_audio_lang_title), false, "tool_audio"));
        options.add(new DrawerOptionAdapter.OptionItem(getString(R.string.drawer_speed_title), false, "tool_speed"));
        options.add(new DrawerOptionAdapter.OptionItem(getString(R.string.drawer_sleep_title), false, "tool_sleep"));
        options.add(new DrawerOptionAdapter.OptionItem(getString(R.string.queue_screen_off_row), false, "tool_screen_off"));
        options.add(new DrawerOptionAdapter.OptionItem(getString(R.string.drawer_stats_title), false, "tool_stats"));
        drawerOptionAdapter.submitList(options);
        openRightDrawer();
    }

    private void openAudioTrackDrawer() {
        PlaybackInfo info = playerController.getCurrentPlaybackInfo();
        if (info == null) {
            return;
        }
        activeDrawerMode = DrawerMode.AUDIO_TRACK;
        drawerTitle.setText(R.string.drawer_audio_lang_title);
        drawerStatsScroll.setVisibility(View.GONE);
        drawerOptionsRecycler.setVisibility(View.VISIBLE);

        StreamSelector.SelectedStreams selected = playerController.getCurrentSelection();
        List<DrawerOptionAdapter.OptionItem> options = new ArrayList<>();
        for (StreamVariant audio : StreamSelector.getSelectableAudioTracks(info)) {
            boolean isCurrent = isSelectedAudioTrack(selected != null ? selected.audio : null, audio);
            options.add(new DrawerOptionAdapter.OptionItem(audio.getDisplayLabel(), isCurrent, audio));
        }
        drawerOptionAdapter.submitList(options);
        openRightDrawer();
    }

    private boolean isSelectedAudioTrack(@Nullable StreamVariant active, @Nullable StreamVariant candidate) {
        if (active == null || candidate == null) {
            return false;
        }
        String activeId = active.getAudioTrackId();
        String candId = candidate.getAudioTrackId();
        if (activeId != null && !activeId.isEmpty() && candId != null && !candId.isEmpty()) {
            return activeId.equals(candId);
        }
        if (active.getLanguageCode() != null && !active.getLanguageCode().isEmpty()
                && candidate.getLanguageCode() != null && !candidate.getLanguageCode().isEmpty()) {
            return active.getLanguageCode().equalsIgnoreCase(candidate.getLanguageCode())
                    && active.isAudioOriginal() == candidate.isAudioOriginal();
        }
        return active.getItag() == candidate.getItag();
    }

    private void openStatsDrawer() {
        PlaybackInfo info = playerController.getCurrentPlaybackInfo();
        if (info == null) {
            return;
        }
        activeDrawerMode = DrawerMode.STATS;
        drawerTitle.setText(R.string.drawer_stats_title);
        drawerOptionsRecycler.setVisibility(View.GONE);
        drawerStatsScroll.setVisibility(View.VISIBLE);

        StreamSelector.SelectedStreams sel = playerController.getCurrentSelection();
        String videoLabel = sel != null && sel.video != null ? sel.video.getDisplayLabel() : "-";
        String audioLabel = sel != null && sel.audio != null ? sel.audio.getDisplayLabel() : "-";
        drawerStatsBody.setText(getString(
                R.string.drawer_stats_format,
                info.getVideoId(),
                videoLabel,
                audioLabel,
                String.valueOf(playerController.getCurrentSpeed())
        ));
        openRightDrawer();
    }

    private boolean reopenOsdOnDrawerClose = false;
    private View osdFocusBeforeDrawer = null;

    private void openRightDrawer() {
        mainHandler.removeCallbacks(hideOsdRunnable);
        if (playerRightDrawer.getVisibility() != View.VISIBLE) {
            boolean wasOsdVisible = !isShortsPlayerActive
                    && osdContainer != null
                    && osdContainer.getVisibility() == View.VISIBLE;
            reopenOsdOnDrawerClose = wasOsdVisible;
            View curFocus = getCurrentFocus();
            osdFocusBeforeDrawer = (wasOsdVisible
                    && curFocus != null
                    && osdLayoutCoordinator != null
                    && osdLayoutCoordinator.isManagedButton(curFocus))
                    ? curFocus : null;
        }
        if (!isShortsPlayerActive && osdContainer != null && osdContainer.getVisibility() == View.VISIBLE) {
            hideOsd();
        }
        if (drawerOptionsRecycler != null) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) drawerOptionsRecycler.getLayoutParams();
            if (lp != null) {
                boolean splitDescription = activeDrawerMode == DrawerMode.DESCRIPTION
                        && drawerOptionsRecycler.getVisibility() == View.VISIBLE
                        && drawerStatsScroll.getVisibility() == View.VISIBLE;
                int desiredHeight = splitDescription ? ViewGroup.LayoutParams.WRAP_CONTENT : 0;
                float desiredWeight = splitDescription ? 0f : 1f;
                if (lp.height != desiredHeight || lp.weight != desiredWeight) {
                    lp.height = desiredHeight;
                    lp.weight = desiredWeight;
                    drawerOptionsRecycler.setLayoutParams(lp);
                }
            }
        }
        if (commentThreadHeaderContainer != null && activeDrawerMode != DrawerMode.COMMENT_THREAD) {
            commentThreadHeaderContainer.setVisibility(View.GONE);
        }
        boolean splitLeft = true; // Always shrink and shift left for any drawer to match YouTube TV
        updatePlayerSplitLayout(splitLeft);
        playerRightDrawer.setVisibility(View.VISIBLE);
        syncOverlayFocusContainment();
        if (drawerOptionsRecycler.getVisibility() == View.VISIBLE && drawerOptionAdapter.getItemCount() > 0) {
            drawerOptionsRecycler.post(() -> {
                if (playerRightDrawer.getVisibility() != View.VISIBLE) {
                    return;
                }
                RecyclerView.ViewHolder vh = drawerOptionsRecycler.findViewHolderForAdapterPosition(0);
                if (vh != null) {
                    vh.itemView.requestFocus();
                } else {
                    drawerOptionsRecycler.requestFocus();
                }
            });
        } else {
            btnCloseDrawer.requestFocus();
        }
    }

    private void closeRightDrawer() {
        DrawerMode closingMode = activeDrawerMode;
        if (commentThreadHeaderContainer != null) {
            commentThreadHeaderContainer.setVisibility(View.GONE);
        }
        playerRightDrawer.setVisibility(View.GONE);
        updatePlayerSplitLayout(false);
        syncOverlayFocusContainment();
        if (isShortsPlayerActive) {
            if (closingMode == DrawerMode.COMMENTS && btnShortsComments != null) {
                btnShortsComments.requestFocus();
            } else if (closingMode == DrawerMode.DESCRIPTION && btnShortsTitle != null) {
                btnShortsTitle.requestFocus();
            } else if (closingMode == DrawerMode.SAVE_PLAYLIST && btnShortsSave != null) {
                btnShortsSave.requestFocus();
            } else if ((closingMode == DrawerMode.MORE_TOOLS
                    || closingMode == DrawerMode.QUALITY
                    || closingMode == DrawerMode.CAPTIONS
                    || closingMode == DrawerMode.SPEED
                    || closingMode == DrawerMode.AUDIO_TRACK
                    || closingMode == DrawerMode.SLEEP_TIMER
                    || closingMode == DrawerMode.STATS) && btnShortsMore != null) {
                btnShortsMore.requestFocus();
            } else if (shortsVideoFrame != null) {
                shortsVideoFrame.requestFocus();
            }
            return;
        }
        boolean shouldReopenOsd = reopenOsdOnDrawerClose;
        View restoreFocusView = osdFocusBeforeDrawer;
        reopenOsdOnDrawerClose = false;
        osdFocusBeforeDrawer = null;
        if (shouldReopenOsd && osdContainer.getVisibility() != View.VISIBLE) {
            showOsd();
        }
        if (osdContainer.getVisibility() == View.VISIBLE) {
            if (restoreFocusView != null && restoreFocusView.getVisibility() == View.VISIBLE
                    && restoreFocusView.isFocusable()) {
                restoreFocusView.requestFocus();
            } else {
                focusOsdPillForDrawerMode(closingMode);
            }
        } else {
            playerOverlay.requestFocus();
        }
        resetOsdAutoHide();
    }

    private void focusOsdPillForDrawerMode(DrawerMode closingMode) {
        View target;
        switch (closingMode) {
            case COMMENTS:
                target = pillComments;
                break;
            case DESCRIPTION:
                target = pillDescription;
                break;
            case CAPTIONS:
                target = pillCaptions;
                break;
            case SPEED:
                target = pillSpeed;
                break;
            case AUDIO_TRACK:
                target = pillAudioLang;
                break;
            case AUTOPLAY:
                target = pillAutoplay;
                break;
            case CHAPTERS:
                target = pillChapters;
                break;
            case STATS:
                target = pillStats;
                break;
            case MORE_TOOLS:
                target = pillMore;
                break;
            case QUEUE:
                target = pillQueue;
                break;
            case SAVE_PLAYLIST:
                target = pillSave;
                break;
            case SLEEP_TIMER:
                target = pillSleep;
                break;
            case MEDIA_MODE:
                target = pillMediaMode;
                break;
            case QUALITY:
            default:
                target = pillQuality;
                break;
        }
        if (target != null && target.getVisibility() == View.VISIBLE) {
            target.requestFocus();
        } else if ((closingMode == DrawerMode.SPEED || closingMode == DrawerMode.SLEEP_TIMER
                || closingMode == DrawerMode.STATS)
                && pillMore != null && pillMore.getVisibility() == View.VISIBLE) {
            pillMore.requestFocus();
        } else if (pillQuality != null && pillQuality.getVisibility() == View.VISIBLE) {
            pillQuality.requestFocus();
        } else if (osdSeekBar != null) {
            osdSeekBar.requestFocus();
        }
    }

    private void updatePlayerSplitLayout(boolean splitLeft) {
        if (isShortsPlayerActive && shortsPlayerContainer != null) {
            shortsPlayerContainer.setPadding(0, 0, splitLeft ? dpToPx(380) : 0, 0);
            return;
        }
        if (fullPlayerView == null) {
            return;
        }
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) fullPlayerView.getLayoutParams();
        if (splitLeft) {
            int overlayW = playerOverlay.getWidth() > 0
                    ? playerOverlay.getWidth()
                    : getResources().getDisplayMetrics().widthPixels;
            int drawerW = dpToPx(380);
            int leftMargin = dpToPx(32);
            int gap = dpToPx(24);
            int targetW = Math.max(dpToPx(360), overlayW - drawerW - leftMargin - gap);
            int targetH = (int) (targetW * 9f / 16f);
            lp.width = targetW;
            lp.height = targetH;
            lp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
            lp.setMargins(leftMargin, 0, 0, 0);
        } else {
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
            lp.gravity = Gravity.CENTER;
            lp.setMargins(0, 0, 0, 0);
        }
        fullPlayerView.setLayoutParams(lp);
    }

    private void handleDrawerOptionClick(DrawerOptionAdapter.OptionItem item) {
        if (activeDrawerMode == DrawerMode.QUALITY) {
            if (item.payload instanceof StreamVariant) {
                StreamVariant chosen = (StreamVariant) item.payload;
                if (settings.isRememberQualityFromPlayer() && chosen.getHeight() > 0) {
                    settings.setPreferredMaxHeight(chosen.getHeight());
                    settingsRepository.save(settings);
                }
                playerController.switchQuality(chosen, settings);
            } else {
                PlaybackInfo info = playerController.getCurrentPlaybackInfo();
                if (info != null) {
                    boolean wasPlaying = playerController.getExoPlayer().getPlayWhenReady()
                            || playerController.getExoPlayer().isPlaying();
                    long pos = playerController.getExoPlayer().getCurrentPosition();
                    boolean ok = playerController.play(
                            info, settings, null, playerController.getCurrentSubtitle(), pos, isMusicSongMode);
                    if (ok) {
                        playerController.getExoPlayer().setPlayWhenReady(wasPlaying);
                    }
                }
            }
        } else if (activeDrawerMode == DrawerMode.SPEED && item.payload instanceof Float) {
            playerController.setSpeed((Float) item.payload);
        } else if (activeDrawerMode == DrawerMode.CAPTIONS) {
            PlaybackInfo curInfo = playerController.getCurrentPlaybackInfo();
            if (item.payload instanceof String && "toggle_dual".equals(item.payload)) {
                settings.setSecondarySubtitlesEnabled(!settings.isSecondarySubtitlesEnabled());
                settingsRepository.save(settings);
                if (curInfo != null) {
                    configurePlaybackSubtitlesAsync(curInfo,
                            activePrimarySubtitleTrack != null
                                    ? activePrimarySubtitleTrack : playerController.getCurrentSubtitle());
                }
                if (settingsContainer.getVisibility() == View.VISIBLE) {
                    refreshSettingsRows();
                }
                openCaptionsDrawer();
                return;
            }
            if (item.payload instanceof String && "save_general_subtitle".equals(item.payload)) {
                SubtitleTrack active = activePrimarySubtitleTrack != null
                        ? activePrimarySubtitleTrack : playerController.getCurrentSubtitle();
                String langToSave = active != null && active.getLanguageCode() != null && !active.getLanguageCode().isEmpty()
                        ? active.getLanguageCode()
                        : PlayerSettings.SUB_LANG_OFF;
                settings.setPrimarySubtitleLanguage(langToSave);
                settingsRepository.save(settings);
                String toastLabel = active != null
                        ? (active.getDisplayName() != null && !active.getDisplayName().isEmpty()
                        ? active.getDisplayName() : langToSave)
                        : getString(R.string.drawer_captions_off);
                Toast.makeText(this, getString(R.string.caption_saved_general_toast, toastLabel), Toast.LENGTH_SHORT).show();
                openCaptionsDrawer();
                return;
            }
            if (item.payload instanceof String && ((String) item.payload).startsWith("translate:")) {
                String targetLang = ((String) item.payload).substring("translate:".length());
                SubtitleTrack source = pickTranslationSourceTrack(curInfo, playerController.getCurrentSubtitle());
                if (source == null) {
                    Toast.makeText(this, R.string.shorts_no_captions, Toast.LENGTH_SHORT).show();
                    return;
                }
                String vid = currentPlayingMedia != null ? currentPlayingMedia.getVideoId() : "";
                String label = "es".equals(targetLang)
                        ? getString(R.string.caption_translate_es)
                        : getString(R.string.caption_translate_en);
                Toast.makeText(this, R.string.caption_translating, Toast.LENGTH_SHORT).show();
                executor.execute(() -> {
                    SubtitleTrack translated = SubtitleTranslatorHelper.translateTrack(
                            MainActivity.this, source, targetLang, label);
                    mainHandler.post(() -> {
                        if (currentPlayingMedia == null || !vid.equals(currentPlayingMedia.getVideoId())) {
                            return;
                        }
                        if (translated != null) {
                            String chKey = resolveChannelKey(curInfo);
                            if (!chKey.isEmpty()) {
                                settings.setChannelSubtitlePref(chKey, true, targetLang);
                                settingsRepository.save(settings);
                            }
                            activePrimarySubtitleTrack = translated;
                            if (settings.isSecondarySubtitlesEnabled() && curInfo != null) {
                                configurePlaybackSubtitlesAsync(curInfo, translated);
                            } else {
                                playerController.switchSubtitle(translated, settings);
                            }
                        } else {
                            Toast.makeText(MainActivity.this, R.string.caption_translate_failed, Toast.LENGTH_SHORT)
                                    .show();
                        }
                    });
                });
                closeRightDrawer();
                return;
            }
            SubtitleTrack track = item.payload instanceof SubtitleTrack ? (SubtitleTrack) item.payload : null;
            String chKey = resolveChannelKey(curInfo);
            if (!chKey.isEmpty()) {
                settings.setChannelSubtitlePref(
                        chKey, track != null, track != null ? track.getLanguageCode() : "");
                settingsRepository.save(settings);
            }
            activePrimarySubtitleTrack = track;
            if (track == null) {
                if (settings.isSecondarySubtitlesEnabled() && curInfo != null) {
                    configurePlaybackSubtitlesAsync(curInfo, null);
                } else {
                    playerController.switchSubtitle(null, settings);
                }
            } else if (track.getCachedLocalUri() != null && !track.getCachedLocalUri().isEmpty()) {
                if (settings.isSecondarySubtitlesEnabled() && curInfo != null) {
                    configurePlaybackSubtitlesAsync(curInfo, track);
                } else {
                    playerController.switchSubtitle(track, settings);
                }
            } else {
                String vid = currentPlayingMedia != null ? currentPlayingMedia.getVideoId() : "";
                executor.execute(() -> {
                    boolean valid = SubtitleCacheHelper.validateAndCache(MainActivity.this, track);
                    mainHandler.post(() -> {
                        if (currentPlayingMedia == null || !vid.equals(currentPlayingMedia.getVideoId())) {
                            return;
                        }
                        if (valid) {
                            if (settings.isSecondarySubtitlesEnabled() && curInfo != null) {
                                configurePlaybackSubtitlesAsync(curInfo, track);
                            } else {
                                playerController.switchSubtitle(track, settings);
                            }
                        } else {
                            Toast.makeText(MainActivity.this, R.string.subtitle_fallback_toast, Toast.LENGTH_SHORT).show();
                        }
                    });
                });
            }
        } else if (activeDrawerMode == DrawerMode.CHAPTERS && item.payload instanceof VideoChapter) {
            playerController.seekToMs(((VideoChapter) item.payload).getStartMs());
        } else if (activeDrawerMode == DrawerMode.SAVE_PLAYLIST) {
            if (item.payload instanceof String && "local_watch_later".equals(item.payload)
                    && currentPlayingMedia != null) {
                boolean added = accountRepository.toggleLocalWatchLater(currentPlayingMedia);
                Toast.makeText(this,
                        added ? R.string.player_saved_watch_later : R.string.player_removed_watch_later,
                        Toast.LENGTH_SHORT).show();
            } else if (item.payload instanceof PlaylistSummary && currentPlayingMedia != null) {
                PlaylistSummary pl = (PlaylistSummary) item.payload;
                String videoId = currentPlayingMedia.getVideoId();
                executor.execute(() -> {
                    String token = getValidAccessToken();
                    boolean ok = token != null && innerTubeClient.addVideoToPlaylist(token, pl.getPlaylistId(), videoId);
                    mainHandler.post(() -> {
                        if (ok) {
                            Toast.makeText(this, getString(R.string.player_saved_playlist, pl.getTitle()),
                                    Toast.LENGTH_SHORT).show();
                        }
                    });
                });
            }
        } else if (activeDrawerMode == DrawerMode.DESCRIPTION) {
            if ("desc_channel".equals(item.payload)) {
                PlaybackInfo info = playerController.getCurrentPlaybackInfo();
                String chId = info != null && info.getChannelId() != null ? info.getChannelId().trim() : "";
                String chName = info != null && info.getChannelName() != null ? info.getChannelName().trim() : "";
                if (!chId.isEmpty() || !chName.isEmpty()) {
                    MediaItem channelCard = new MediaItem();
                    channelCard.setCardKind(MediaItem.CardKind.CHANNEL);
                    channelCard.setChannelId(chId);
                    channelCard.setChannelName(chName);
                    channelCard.setTitle(chName);
                    closeRightDrawer();
                    closePlayerCompletely();
                    openChannelBrowseView(channelCard);
                }
                return;
            } else if ("desc_comments".equals(item.payload)) {
                openCommentsDrawer();
                return;
            } else if ("desc_subscribe".equals(item.payload)) {
                toggleCurrentChannelSubscription();
                openDescriptionDrawer();
                return;
            }
        } else if (activeDrawerMode == DrawerMode.MEDIA_MODE && item.payload instanceof String) {
            applyMediaModeChoice((String) item.payload);
        } else if (activeDrawerMode == DrawerMode.AUTOPLAY && item.payload instanceof String) {
            String src = (String) item.payload;
            boolean next = !settings.isAutoplayEnabledForSource(src);
            settings.setAutoplayEnabledForSource(src, next);
            settingsRepository.save(settings);
            syncAutoplayPillUi();
            openAutoplayDrawer();
            return;
        } else if (activeDrawerMode == DrawerMode.MORE_TOOLS) {
            if ("tool_quality".equals(item.payload)) {
                openQualityDrawer();
                return;
            } else if ("tool_captions".equals(item.payload)) {
                openCaptionsDrawer();
                return;
            } else if ("tool_audio".equals(item.payload)) {
                openAudioTrackDrawer();
                return;
            } else if ("tool_speed".equals(item.payload)) {
                openSpeedDrawer();
                return;
            } else if ("tool_sleep".equals(item.payload)) {
                openSleepTimerDrawer();
                return;
            } else if ("tool_screen_off".equals(item.payload)) {
                closeRightDrawer();
                hideOsd();
                screenOffOverlay.setVisibility(View.VISIBLE);
                screenOffOverlay.requestFocus();
                return;
            } else if ("tool_stats".equals(item.payload)) {
                openStatsDrawer();
                return;
            }
        } else if (activeDrawerMode == DrawerMode.COMMENTS && item.payload instanceof VideoComment) {
            openCommentThreadDrawer((VideoComment) item.payload);
            return;
        } else if (activeDrawerMode == DrawerMode.COMMENT_THREAD) {
            if ("thread_like".equals(item.payload) && activeCommentThreadParent != null) {
                rateComment(activeCommentThreadParent, 1);
            } else if ("thread_dislike".equals(item.payload) && activeCommentThreadParent != null) {
                rateComment(activeCommentThreadParent, -1);
            } else if ("thread_translate".equals(item.payload) && activeCommentThreadParent != null) {
                String existing = activeCommentThreadParent.getTranslatedText();
                if (existing != null && !existing.isEmpty()) {
                    activeCommentThreadParent.setShowingTranslated(!activeCommentThreadParent.isShowingTranslated());
                    renderCommentThreadDrawer(false);
                } else {
                    translateCommentAsync(activeCommentThreadParent, settings.getCommentTranslateTargetLang());
                }
            } else if (item.payload instanceof VideoComment) {
                showCommentContextMenu((VideoComment) item.payload);
            }
            return;
        } else if (activeDrawerMode == DrawerMode.AUDIO_TRACK && item.payload instanceof StreamVariant) {
            playerController.switchAudioTrack((StreamVariant) item.payload, settings);
        } else if (activeDrawerMode == DrawerMode.QUEUE) {
            if ("shuffle".equals(item.payload)) {
                mixQueueManager.toggleShuffle();
                rebuildOsdShelves(playerController.getCurrentPlaybackInfo());
                openQueueDrawer();
                return;
            } else if ("repeat".equals(item.payload)) {
                mixQueueManager.cycleRepeatMode();
                openQueueDrawer();
                return;
            } else if ("screen_off".equals(item.payload)) {
                closeRightDrawer();
                hideOsd();
                screenOffOverlay.setVisibility(View.VISIBLE);
                screenOffOverlay.requestFocus();
                return;
            } else if (item.payload instanceof Integer) {
                MediaItem selected = mixQueueManager.jumpTo((Integer) item.payload);
                if (selected != null) {
                    playMediaItemInternal(selected, false, 0L, isMusicSongMode);
                }
            }
        } else if (activeDrawerMode == DrawerMode.SLEEP_TIMER && item.payload instanceof Integer) {
            int mins = (Integer) item.payload;
            mainHandler.removeCallbacks(sleepTimerRunnable);
            sleepTimerMinutes = mins;
            if (mins <= 0) {
                Toast.makeText(this, R.string.sleep_cancelled_toast, Toast.LENGTH_SHORT).show();
            } else {
                mainHandler.postDelayed(sleepTimerRunnable, mins * 60_000L);
                Toast.makeText(this, getString(R.string.sleep_set_toast, mins), Toast.LENGTH_SHORT).show();
            }
        }
        closeRightDrawer();
    }

    private int findQueueIndex(MediaItem target) {
        if (target == null || target.getVideoId() == null) {
            return -1;
        }
        List<MediaItem> list = mixQueueManager.getQueueSnapshot();
        for (int i = 0; i < list.size(); i++) {
            if (target.getVideoId().equals(list.get(i).getVideoId())) {
                return i;
            }
        }
        return -1;
    }

    private void maybePrefetchMixContinuation() {
        if (!mixQueueManager.shouldPrefetchMore()) {
            return;
        }
        String cont = mixQueueManager.getContinuationToken();
        String plId = mixQueueManager.getActivePlaylistId();
        mixQueueManager.setFetchingContinuation(true);
        Locale locale = Locale.getDefault();
        executor.execute(() -> {
            try {
                MixQueueResult more = musicClient.fetchMixQueue(
                        null, plId, cont, locale.getLanguage(), getEffectiveCountryCode());
                mainHandler.post(() -> {
                    mixQueueManager.appendContinuationTracks(more.getTracks(), more.getContinuationToken());
                    rebuildOsdShelves(playerController.getCurrentPlaybackInfo());
                });
            } catch (Exception e) {
                mixQueueManager.setFetchingContinuation(false);
            }
        });
    }

    private void rebuildOsdShelves(@Nullable PlaybackInfo info) {
        String playingId = currentPlayingMedia != null && currentPlayingMedia.getVideoId() != null
                ? currentPlayingMedia.getVideoId() : "";
        osdShelfAdapter.setActivePlayingVideoId(playingId);
        if (osdQueueAdapter != null) {
            osdQueueAdapter.setActivePlayingVideoId(playingId);
        }
        if (osdRelatedGridAdapter != null) {
            osdRelatedGridAdapter.setActivePlayingVideoId(playingId);
        }
        List<ShelfSection> shelves = new ArrayList<>();
        List<MediaItem> flatGridItems = new ArrayList<>();
        List<MediaItem> queue = filterItems(mixQueueManager.getQueueSnapshot());
        if (osdQueueHeaderAdapter != null && osdQueueAdapter != null) {
            if (!queue.isEmpty()) {
                String mixTitle = mixQueueManager.getActiveMixTitle();
                String queueTitle = (mixTitle != null && !mixTitle.trim().isEmpty())
                        ? mixTitle.trim() : getString(R.string.osd_shelf_queue);
                osdQueueAdapter.submitList(queue);
                osdQueueHeaderAdapter.setQueueState(true, queueTitle);
            } else {
                osdQueueAdapter.submitList(new ArrayList<>());
                osdQueueHeaderAdapter.setQueueState(false, "");
            }
        }
        if (info != null && info.getRelatedItems() != null) {
            List<MediaItem> related = filterItems(info.getRelatedItems());
            if (!related.isEmpty()) {
                shelves.add(new ShelfSection(getString(R.string.osd_shelf_related), related));
                for (MediaItem m : related) {
                    if (!containsVideoId(flatGridItems, m.getVideoId())) {
                        flatGridItems.add(m);
                    }
                }
            }
        }
        if (!currentChannelExtraShelves.isEmpty() && info != null && info.getChannelName() != null) {
            List<MediaItem> chItems = filterItems(currentChannelExtraShelves);
            shelves.add(new ShelfSection(
                    getString(R.string.osd_shelf_channel, info.getChannelName()),
                    chItems));
            for (MediaItem m : chItems) {
                if (!containsVideoId(flatGridItems, m.getVideoId())) {
                    flatGridItems.add(m);
                }
            }
        }
        osdShelfAdapter.submitList(shelves);
        if (osdRelatedGridAdapter != null) {
            osdRelatedGridAdapter.submitList(flatGridItems);
        }
        applyOsdRelatedLayoutMode();
        if (osdContainer.getVisibility() == View.VISIBLE
                && osdControlsGroup.getVisibility() == View.VISIBLE) {
            syncOsdPhase1Peek();
        }
    }

    private void fetchLyricsAsync(String targetVideoId, Locale locale) {
        executor.execute(() -> {
            List<LyricLine> lines = musicClient.fetchLyrics(targetVideoId, locale.getLanguage(), getEffectiveCountryCode());
            mainHandler.post(() -> {
                if (currentPlayingMedia == null || !targetVideoId.equals(currentPlayingMedia.getVideoId())) {
                    return;
                }
                hasLyricsAvailable = !lines.isEmpty();
                if (hasLyricsAvailable) {
                    lyricsAdapter.submitList(lines);
                    refreshOsdLayout();
                }
            });
        });
    }

    private void showMediaModePromptBanner() {
        if (mediaModePromptGroup == null || !settings.isMusicModePromptEnabled()) {
            return;
        }
        if (btnPromptLyrics != null) {
            btnPromptLyrics.setVisibility(View.VISIBLE);
        }
        mediaModePromptGroup.setVisibility(View.VISIBLE);
        if (btnPromptVideo != null) {
            btnPromptVideo.requestFocus();
        }
        mainHandler.removeCallbacks(hideMediaModePromptRunnable);
        mainHandler.postDelayed(hideMediaModePromptRunnable, 5000L);
    }

    private void hideMediaModePrompt() {
        mainHandler.removeCallbacks(hideMediaModePromptRunnable);
        if (mediaModePromptGroup != null) {
            mediaModePromptGroup.setVisibility(View.GONE);
        }
    }

    private void applyMediaModeChoice(String mode) {
        if ("mode_video".equals(mode)) {
            isLyricsVisible = false;
            if (isMusicSongMode) {
                toggleSongVideoMode(false);
            } else if (currentPlayingMedia != null) {
                updateMusicStageVisuals(currentPlayingMedia);
            }
        } else if ("mode_song".equals(mode)) {
            isLyricsVisible = false;
            if (!isMusicSongMode) {
                toggleSongVideoMode(true);
            } else if (currentPlayingMedia != null) {
                updateMusicStageVisuals(currentPlayingMedia);
            }
        } else if ("mode_lyrics".equals(mode)) {
            isLyricsVisible = !isLyricsVisible;
            if (currentPlayingMedia != null) {
                updateMusicStageVisuals(currentPlayingMedia);
            }
        }
    }

    private void loadMoreFromChannelAsync(@Nullable String channelName, String videoId, PlaybackInfo info) {
        if (channelName == null || channelName.trim().isEmpty()) {
            return;
        }
        Locale locale = Locale.getDefault();
        executor.execute(() -> {
            try {
                List<MediaItem> extra = innerTubeClient.search(
                        channelName.trim(), locale.getLanguage(), getEffectiveCountryCode());
                if (extra.isEmpty()) {
                    return;
                }
                mainHandler.post(() -> {
                    if (currentPlayingMedia == null || !videoId.equals(currentPlayingMedia.getVideoId())) {
                        return;
                    }
                    currentChannelExtraShelves = extra;
                    rebuildOsdShelves(info);
                });
            } catch (Exception ignored) {
            }
        });
    }

    private void updateMusicStageVisuals(MediaItem item) {
        boolean showStage = isMusicSongMode || isLyricsVisible;
        musicStageOverlay.setVisibility(showStage ? View.VISIBLE : View.GONE);
        musicLyricsPanel.setVisibility(isLyricsVisible ? View.VISIBLE : View.GONE);
        musicLyricsEmpty.setVisibility(isLyricsVisible && !hasLyricsAvailable ? View.VISIBLE : View.GONE);
        pillMediaMode.setImageResource(isMusicSongMode ? R.drawable.ic_music : R.drawable.ic_song_video);

        String modeLabel = isMusicSongMode ? getString(R.string.player_mode_song) : getString(R.string.player_mode_video);
        String plId = mixQueueManager.getActivePlaylistId();
        if (plId != null && !plId.isEmpty()) {
            musicStageModeBadge.setText(getString(R.string.music_mix_badge) + " \u00B7 " + modeLabel);
        } else {
            musicStageModeBadge.setText(modeLabel);
        }

        if (showStage && item != null && item.getThumbnailUrl() != null && !item.getThumbnailUrl().isEmpty()) {
            Glide.with(this).load(item.getThumbnailUrl()).centerCrop().into(musicBackdropArt);
            Glide.with(this).load(item.getThumbnailUrl()).centerCrop().into(musicStageCover);
        }
    }

    private void toggleSongVideoMode(boolean targetSongMode) {
        if (currentPlayingMedia == null) {
            return;
        }
        final long resumePos = Math.max(0L, playerController.getExoPlayer().getCurrentPosition());
        String label = getString(targetSongMode ? R.string.player_mode_song : R.string.player_mode_video);
        Toast.makeText(this, getString(R.string.music_switching_mode, label), Toast.LENGTH_SHORT).show();

        final MediaItem snapshot = currentPlayingMedia;
        Locale locale = Locale.getDefault();
        executor.execute(() -> {
            SongVideoPair pair = musicClient.resolveSongVideoPair(
                    snapshot, locale.getLanguage(), getEffectiveCountryCode());
            String counterpartId = targetSongMode ? pair.getSongVideoId() : pair.getMusicVideoId();
            mainHandler.post(() -> {
                if (counterpartId != null && !counterpartId.isEmpty()
                        && !counterpartId.equals(snapshot.getVideoId())) {
                    MediaItem switched = new MediaItem(
                            counterpartId,
                            targetSongMode && pair.getSongTitle() != null && !pair.getSongTitle().isEmpty()
                                    ? pair.getSongTitle()
                                    : (!targetSongMode && pair.getMusicVideoTitle() != null
                                            && !pair.getMusicVideoTitle().isEmpty()
                                            ? pair.getMusicVideoTitle() : snapshot.getTitle()),
                            snapshot.getChannelName(),
                            snapshot.getThumbnailUrl());
                    switched.setPlaylistId(snapshot.getPlaylistId());
                    switched.setMusicItem(true);
                    switched.setPairedVideoId(snapshot.getVideoId());
                    switched.setMusicVideoType(targetSongMode
                            ? MediaItem.MusicVideoType.ATV : MediaItem.MusicVideoType.OMV);
                    mixQueueManager.replaceCurrentTrackId(switched);
                    playMediaItemInternal(switched, false, resumePos, targetSongMode);
                } else {
                    isMusicSongMode = targetSongMode;
                    updateMusicStageVisuals(snapshot);
                    PlaybackInfo info = playerController.getCurrentPlaybackInfo();
                    if (info != null) {
                        playerController.play(info, settings, null,
                                playerController.getCurrentSubtitle(), resumePos, isMusicSongMode);
                    }
                }
            });
        });
        resetOsdAutoHide();
    }

    private void openQueueDrawer() {
        activeDrawerMode = DrawerMode.QUEUE;
        drawerTitle.setText(R.string.drawer_queue_title);
        drawerStatsScroll.setVisibility(View.GONE);
        drawerOptionsRecycler.setVisibility(View.VISIBLE);

        List<DrawerOptionAdapter.OptionItem> rows = new ArrayList<>();
        rows.add(new DrawerOptionAdapter.OptionItem(
                getString(R.string.queue_shuffle_row,
                        mixQueueManager.isShuffleEnabled() ? getString(R.string.state_on) : getString(R.string.state_off)),
                mixQueueManager.isShuffleEnabled(),
                "shuffle"));

        String repLabel;
        switch (mixQueueManager.getRepeatMode()) {
            case ALL:
                repLabel = getString(R.string.queue_repeat_all);
                break;
            case ONE:
                repLabel = getString(R.string.queue_repeat_one);
                break;
            case OFF:
            default:
                repLabel = getString(R.string.queue_repeat_off);
                break;
        }
        rows.add(new DrawerOptionAdapter.OptionItem(
                getString(R.string.queue_repeat_row, repLabel),
                mixQueueManager.getRepeatMode() != MixQueueManager.RepeatMode.OFF,
                "repeat"));
        rows.add(new DrawerOptionAdapter.OptionItem(
                getString(R.string.queue_screen_off_row),
                false,
                "screen_off"));

        List<MediaItem> snapshot = mixQueueManager.getQueueSnapshot();
        int activeIdx = mixQueueManager.getCurrentIndex();
        for (int i = 0; i < snapshot.size(); i++) {
            MediaItem track = snapshot.get(i);
            String label = (track.getTitle() != null ? track.getTitle() : track.getVideoId());
            if (track.getChannelName() != null && !track.getChannelName().isEmpty()) {
                label += " · " + track.getChannelName();
            }
            rows.add(new DrawerOptionAdapter.OptionItem(label, i == activeIdx, i));
        }
        drawerOptionAdapter.submitList(rows);
        openRightDrawer();
    }

    private void openSleepTimerDrawer() {
        activeDrawerMode = DrawerMode.SLEEP_TIMER;
        drawerTitle.setText(R.string.drawer_sleep_title);
        drawerStatsScroll.setVisibility(View.GONE);
        drawerOptionsRecycler.setVisibility(View.VISIBLE);

        int[] choices = {0, 15, 30, 45, 60, 90};
        List<DrawerOptionAdapter.OptionItem> rows = new ArrayList<>();
        for (int mins : choices) {
            String label = mins == 0 ? getString(R.string.sleep_off) : getString(R.string.sleep_minutes, mins);
            rows.add(new DrawerOptionAdapter.OptionItem(label, sleepTimerMinutes == mins, mins));
        }
        drawerOptionAdapter.submitList(rows);
        openRightDrawer();
    }

    private void toggleLikeCurrentVideo() {
        PlaybackInfo info = playerController.getCurrentPlaybackInfo();
        MediaItem target = currentPlayingMedia != null ? currentPlayingMedia
                : (info != null ? new MediaItem(info.getVideoId(), info.getTitle(), info.getChannelName(), "") : null);
        if (target == null) {
            return;
        }
        boolean likedNow = accountRepository.toggleLocalLike(target);
        updateVoteButtonsVisibilityAndTint();
        Toast.makeText(this, likedNow ? R.string.player_liked_toast : R.string.player_unliked_toast,
                Toast.LENGTH_SHORT).show();
        executor.execute(() -> {
            String token = getValidAccessToken();
            if (token != null) {
                innerTubeClient.rateVideo(token, target.getVideoId(), likedNow ? "like" : "none");
            }
        });
        resetOsdAutoHide();
    }

    private void toggleDislikeCurrentVideo() {
        PlaybackInfo info = playerController.getCurrentPlaybackInfo();
        MediaItem target = currentPlayingMedia != null ? currentPlayingMedia
                : (info != null ? new MediaItem(info.getVideoId(), info.getTitle(), info.getChannelName(), "") : null);
        if (target == null) {
            return;
        }
        boolean dislikedNow = accountRepository.toggleLocalDislike(target);
        updateVoteButtonsVisibilityAndTint();
        Toast.makeText(this,
                dislikedNow ? R.string.player_disliked_toast : R.string.player_undisliked_toast,
                Toast.LENGTH_SHORT).show();
        executor.execute(() -> {
            String token = getValidAccessToken();
            if (token != null) {
                innerTubeClient.rateVideo(token, target.getVideoId(), dislikedNow ? "dislike" : "none");
            }
        });
        resetOsdAutoHide();
    }

    private void updateVoteButtonsVisibilityAndTint() {
        refreshOsdLayout();
        boolean signedIn = accountRepository.getActiveSignedInAccount() != null;
        if (!signedIn) {
            return;
        }
        String vid = currentPlayingMedia != null ? currentPlayingMedia.getVideoId() : null;
        boolean liked = accountRepository.isLocallyLiked(vid);
        boolean disliked = accountRepository.isLocallyDisliked(vid);
        int activeBlue = 0xFF3EA6FF;
        if (!pillLike.isFocused()) {
            pillLike.setColorFilter(liked
                    ? activeBlue : ContextCompat.getColor(this, R.color.yt_text_primary));
        }
        if (!pillDislike.isFocused()) {
            pillDislike.setColorFilter(disliked
                    ? activeBlue : ContextCompat.getColor(this, R.color.yt_text_primary));
        }
        if (btnShortsLike != null && !btnShortsLike.isFocused()) {
            btnShortsLike.setColorFilter(liked
                    ? activeBlue : ContextCompat.getColor(this, R.color.yt_text_primary));
        }
    }

    private void openSavePlaylistDrawer() {
        if (currentPlayingMedia == null && playerController.getCurrentPlaybackInfo() == null) {
            return;
        }
        activeDrawerMode = DrawerMode.SAVE_PLAYLIST;
        drawerTitle.setText(R.string.drawer_save_title);
        drawerStatsScroll.setVisibility(View.GONE);
        drawerOptionsRecycler.setVisibility(View.VISIBLE);

        List<DrawerOptionAdapter.OptionItem> base = new ArrayList<>();
        base.add(new DrawerOptionAdapter.OptionItem(
                getString(R.string.section_library_watch_later), false, "local_watch_later"));
        drawerOptionAdapter.submitList(base);
        openRightDrawer();

        executor.execute(() -> {
            String token = getValidAccessToken();
            if (token == null) {
                return;
            }
            List<PlaylistSummary> playlists = innerTubeClient.fetchUserPlaylists(token);
            if (playlists.isEmpty()) {
                return;
            }
            mainHandler.post(() -> {
                if (activeDrawerMode != DrawerMode.SAVE_PLAYLIST
                        || playerRightDrawer.getVisibility() != View.VISIBLE) {
                    return;
                }
                List<DrawerOptionAdapter.OptionItem> merged = new ArrayList<>(base);
                for (PlaylistSummary pl : playlists) {
                    String label = pl.getItemCountText() != null && !pl.getItemCountText().isEmpty()
                            ? pl.getTitle() + " (" + pl.getItemCountText() + ")"
                            : pl.getTitle();
                    merged.add(new DrawerOptionAdapter.OptionItem(label, false, pl));
                }
                drawerOptionAdapter.submitList(merged);
            });
        });
    }

    private boolean handleDrawerOptionLongClick(DrawerOptionAdapter.OptionItem item) {
        if ((activeDrawerMode == DrawerMode.COMMENTS || activeDrawerMode == DrawerMode.COMMENT_THREAD)
                && item != null && item.payload instanceof VideoComment) {
            showCommentContextMenu((VideoComment) item.payload);
            return true;
        }
        return false;
    }

    private void handleDrawerBack() {
        if (activeDrawerMode == DrawerMode.COMMENT_THREAD) {
            renderCommentsDrawerFromCache();
            return;
        }
        closeRightDrawer();
    }

    private final List<VideoComment> cachedDrawerComments = new ArrayList<>();
    private VideoComment activeCommentThreadParent = null;
    private final List<VideoComment> activeCommentReplies = new ArrayList<>();

    private void openCommentsDrawer() {
        PlaybackInfo info = playerController.getCurrentPlaybackInfo();
        String videoId = info != null ? info.getVideoId()
                : (currentPlayingMedia != null ? currentPlayingMedia.getVideoId() : null);
        if (videoId == null) {
            return;
        }
        activeDrawerMode = DrawerMode.COMMENTS;
        activeCommentThreadParent = null;
        activeCommentReplies.clear();
        cachedDrawerComments.clear();
        drawerTitle.setText(R.string.drawer_comments_title);
        drawerOptionsRecycler.setVisibility(View.GONE);
        drawerStatsScroll.setVisibility(View.VISIBLE);
        drawerStatsBody.setText(R.string.loading_feed);
        openRightDrawer();

        Locale locale = Locale.getDefault();
        executor.execute(() -> {
            List<VideoComment> comments = innerTubeClient.fetchVideoComments(
                    videoId, locale.getLanguage(), getEffectiveCountryCode());
            mainHandler.post(() -> {
                if (activeDrawerMode != DrawerMode.COMMENTS
                        || playerRightDrawer.getVisibility() != View.VISIBLE) {
                    return;
                }
                cachedDrawerComments.clear();
                if (comments != null) {
                    cachedDrawerComments.addAll(comments);
                }
                renderCommentsDrawerFromCache();
            });
        });
    }

    private void renderCommentsDrawerFromCache() {
        activeDrawerMode = DrawerMode.COMMENTS;
        activeCommentThreadParent = null;
        if (commentThreadHeaderContainer != null) {
            commentThreadHeaderContainer.setVisibility(View.GONE);
        }
        drawerTitle.setText(R.string.drawer_comments_title);
        if (cachedDrawerComments.isEmpty()) {
            drawerOptionsRecycler.setVisibility(View.GONE);
            drawerStatsScroll.setVisibility(View.VISIBLE);
            drawerStatsBody.setText(R.string.drawer_comments_empty);
            return;
        }
        drawerStatsScroll.setVisibility(View.GONE);
        drawerOptionsRecycler.setVisibility(View.VISIBLE);
        List<DrawerOptionAdapter.OptionItem> rows = new ArrayList<>();
        for (VideoComment c : cachedDrawerComments) {
            rows.add(buildCommentOptionItem(c, true));
        }
        drawerOptionAdapter.submitList(rows);
        drawerOptionsRecycler.post(() -> {
            if (activeDrawerMode != DrawerMode.COMMENTS
                    || playerRightDrawer.getVisibility() != View.VISIBLE) {
                return;
            }
            RecyclerView.ViewHolder vh = drawerOptionsRecycler.findViewHolderForAdapterPosition(0);
            if (vh != null) {
                vh.itemView.requestFocus();
            } else {
                drawerOptionsRecycler.requestFocus();
            }
        });
    }

    private DrawerOptionAdapter.OptionItem buildCommentOptionItem(VideoComment c, boolean showReplyHint) {
        StringBuilder header = new StringBuilder();
        header.append(c.getAuthorName() != null ? c.getAuthorName() : "");
        if (c.getPublishedText() != null && !c.getPublishedText().isEmpty()) {
            header.append(" · ").append(c.getPublishedText());
        }
        String lc = c.getLikeCountText() != null ? c.getLikeCountText().trim() : "";
        if (!lc.isEmpty() && !"0".equals(lc)) {
            header.append(" · 👍 ").append(lc);
        }
        if (c.getLikeState() == 1) {
            header.append(lc.isEmpty() || "0".equals(lc) ? " · 👍 ✓" : " ✓");
        } else if (c.getLikeState() == -1) {
            header.append(" 👎");
        }
        String rc = c.getReplyCountText() != null ? c.getReplyCountText().trim() : "";
        if (showReplyHint && !rc.isEmpty() && !"0".equals(rc)) {
            header.append(" · 💬 ").append(getString(R.string.comment_replies_count, rc));
        }
        if (c.isShowingTranslated()) {
            header.append(" · ").append(getString(R.string.comment_translated_badge));
        }
        String firstGif = (c.getGifUrls() != null && !c.getGifUrls().isEmpty()) ? c.getGifUrls().get(0) : null;
        return new DrawerOptionAdapter.OptionItem(
                header + "\n" + c.getDisplayText(),
                c.getLikeState() == 1,
                c,
                firstGif);
    }

    private void openCommentThreadDrawer(VideoComment parent) {
        if (parent == null) {
            return;
        }
        activeDrawerMode = DrawerMode.COMMENT_THREAD;
        activeCommentThreadParent = parent;
        activeCommentReplies.clear();
        drawerTitle.setText(R.string.comment_thread_title);
        drawerStatsScroll.setVisibility(View.GONE);
        drawerOptionsRecycler.setVisibility(View.VISIBLE);

        boolean hasToken = parent.getRepliesToken() != null && !parent.getRepliesToken().trim().isEmpty();
        renderCommentThreadDrawer(hasToken);

        if (hasToken) {
            Locale locale = Locale.getDefault();
            String token = parent.getRepliesToken();
            executor.execute(() -> {
                List<VideoComment> replies = innerTubeClient.fetchCommentReplies(
                        token, locale.getLanguage(), getEffectiveCountryCode());
                mainHandler.post(() -> {
                    if (activeDrawerMode != DrawerMode.COMMENT_THREAD
                            || activeCommentThreadParent != parent
                            || playerRightDrawer.getVisibility() != View.VISIBLE) {
                        return;
                    }
                    activeCommentReplies.clear();
                    if (replies != null) {
                        activeCommentReplies.addAll(replies);
                    }
                    renderCommentThreadDrawer(false);
                });
            });
        }
    }

    private void renderCommentThreadDrawer(boolean loadingReplies) {
        if (activeCommentThreadParent == null) {
            return;
        }
        if (commentThreadHeaderContainer != null) {
            commentThreadHeaderContainer.setVisibility(View.VISIBLE);
            DrawerOptionAdapter.OptionItem parentItem = buildCommentOptionItem(activeCommentThreadParent, false);
            if (commentThreadParentText != null) {
                commentThreadParentText.setText(parentItem.label);
            }
            if (commentThreadParentGif != null) {
                if (parentItem.imageUrl != null && !parentItem.imageUrl.isEmpty()) {
                    commentThreadParentGif.setVisibility(View.VISIBLE);
                    com.bumptech.glide.Glide.with(this)
                            .load(parentItem.imageUrl)
                            .into(commentThreadParentGif);
                } else {
                    commentThreadParentGif.setVisibility(View.GONE);
                }
            }
            if (btnCommentThreadLike != null) {
                boolean liked = activeCommentThreadParent.getLikeState() == 1;
                btnCommentThreadLike.setSelected(liked);
                btnCommentThreadLike.setText(liked ? "👍 ✓" : "👍");
            }
            if (btnCommentThreadDislike != null) {
                boolean disliked = activeCommentThreadParent.getLikeState() == -1;
                btnCommentThreadDislike.setSelected(disliked);
                btnCommentThreadDislike.setText(disliked ? "👎 ✓" : "👎");
            }
            if (btnCommentThreadTranslate != null) {
                btnCommentThreadTranslate.setText(activeCommentThreadParent.isShowingTranslated()
                        ? R.string.comment_action_original_short
                        : R.string.comment_action_translate_short);
            }
        }

        List<DrawerOptionAdapter.OptionItem> rows = new ArrayList<>();
        if (loadingReplies) {
            rows.add(new DrawerOptionAdapter.OptionItem(
                    getString(R.string.loading_feed), false, "replies_loading"));
        } else if (activeCommentReplies.isEmpty()) {
            rows.add(new DrawerOptionAdapter.OptionItem(
                    getString(R.string.comment_no_replies), false, "replies_empty"));
        } else {
            for (VideoComment reply : activeCommentReplies) {
                rows.add(buildCommentOptionItem(reply, false));
            }
        }
        drawerOptionAdapter.submitList(rows);
        drawerOptionsRecycler.post(() -> {
            if (activeDrawerMode != DrawerMode.COMMENT_THREAD
                    || playerRightDrawer.getVisibility() != View.VISIBLE) {
                return;
            }
            View currentFocus = getCurrentFocus();
            if (currentFocus != null && (currentFocus.getParent() == drawerOptionsRecycler
                    || currentFocus == btnCommentThreadLike
                    || currentFocus == btnCommentThreadDislike
                    || currentFocus == btnCommentThreadTranslate)) {
                return;
            }
            if (btnCommentThreadLike != null) {
                btnCommentThreadLike.requestFocus();
            } else {
                drawerOptionsRecycler.requestFocus();
            }
        });
    }

    private void showCommentContextMenu(VideoComment comment) {
        if (comment == null) {
            return;
        }
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();

        labels.add(getString(R.string.comment_action_translate_es));
        actions.add(() -> translateCommentAsync(comment, "es"));

        labels.add(getString(R.string.comment_action_translate_en));
        actions.add(() -> translateCommentAsync(comment, "en"));

        if (comment.getTranslatedText() != null && !comment.getTranslatedText().isEmpty()) {
            labels.add(comment.isShowingTranslated()
                    ? getString(R.string.comment_action_show_original)
                    : getString("en".equalsIgnoreCase(settings.getCommentTranslateTargetLang())
                            ? R.string.comment_action_translate_en : R.string.comment_action_translate_es));
            actions.add(() -> {
                comment.setShowingTranslated(!comment.isShowingTranslated());
                refreshActiveCommentDrawer();
            });
        }

        labels.add(getString(R.string.comment_action_like));
        actions.add(() -> rateComment(comment, 1));

        labels.add(getString(R.string.comment_action_dislike));
        actions.add(() -> rateComment(comment, -1));

        new AlertDialog.Builder(this)
                .setTitle(comment.getAuthorName() != null && !comment.getAuthorName().isEmpty()
                        ? comment.getAuthorName() : getString(R.string.drawer_comments_title))
                .setItems(labels.toArray(new String[0]), (d, which) -> actions.get(which).run())
                .show();
    }

    private void translateCommentAsync(VideoComment comment, String targetLang) {
        if (comment == null || comment.getText() == null || comment.getText().trim().isEmpty()) {
            return;
        }
        Toast.makeText(this, R.string.comment_translating, Toast.LENGTH_SHORT).show();
        executor.execute(() -> {
            String translated = CommentTranslatorHelper.translate(
                    comment.getText(), targetLang, settings);
            mainHandler.post(() -> {
                if (translated != null && !translated.trim().isEmpty()) {
                    comment.setTranslatedText(translated.trim());
                    comment.setShowingTranslated(true);
                    refreshActiveCommentDrawer();
                } else {
                    Toast.makeText(MainActivity.this, R.string.comment_translate_failed, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void rateComment(VideoComment comment, int targetState) {
        if (comment == null) {
            return;
        }
        int newState = (comment.getLikeState() == targetState) ? 0 : targetState;
        comment.setLikeState(newState);
        refreshActiveCommentDrawer();
        if (newState == 1) {
            Toast.makeText(this, R.string.comment_liked_toast, Toast.LENGTH_SHORT).show();
        } else if (newState == -1) {
            Toast.makeText(this, R.string.comment_disliked_toast, Toast.LENGTH_SHORT).show();
        }
        String actionParams = targetState == 1 ? comment.getLikeActionParams() : comment.getDislikeActionParams();
        if (actionParams != null && !actionParams.trim().isEmpty()) {
            Locale locale = Locale.getDefault();
            executor.execute(() -> {
                String token = getValidAccessToken();
                if (token != null) {
                    innerTubeClient.performCommentAction(
                            token, actionParams, locale.getLanguage(), getEffectiveCountryCode());
                }
            });
        }
    }

    private void refreshActiveCommentDrawer() {
        if (playerRightDrawer.getVisibility() != View.VISIBLE) {
            return;
        }
        if (activeDrawerMode == DrawerMode.COMMENTS) {
            renderCommentsDrawerFromCache();
        } else if (activeDrawerMode == DrawerMode.COMMENT_THREAD) {
            renderCommentThreadDrawer(false);
        }
    }

    private void setupAccountOverlay() {
        accountAvatarAdapter = new AccountAvatarAdapter(new AccountAvatarAdapter.OnAccountActionListener() {
            @Override
            public void onAccountSelected(AccountProfile profile) {
                accountRepository.setActiveAccountId(profile.getId());
                updateAccountRailUi();
                closeAccountOverlay();
                reloadCurrentSection();
                Toast.makeText(MainActivity.this,
                        getString(R.string.account_signed_in_toast, profile.getDisplayName()),
                        Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onAddAccountClicked() {
                OAuthClientConfig cfg = accountRepository.getOAuthClientConfig();
                if (cfg.isConfigured()) {
                    startDeviceFlowSignIn(cfg);
                } else {
                    openOAuthConfigPanel();
                }
            }
        });
        accountsRecyclerView.setLayoutManager(new LinearLayoutManager(this, RecyclerView.HORIZONTAL, false));
        accountsRecyclerView.setAdapter(accountAvatarAdapter);

        btnWatchAsGuest.setOnClickListener(v -> {
            accountRepository.setActiveAccountId("guest");
            updateAccountRailUi();
            closeAccountOverlay();
            reloadCurrentSection();
        });
        btnConfigOAuth.setOnClickListener(v -> openOAuthConfigPanel());
        btnCancelDeviceAuth.setOnClickListener(v -> {
            activeDeviceAuthToken++;
            openAccountPickerPanel();
        });
        btnCancelOAuthConfig.setOnClickListener(v -> openAccountPickerPanel());
        btnSaveOAuthAndStart.setOnClickListener(v -> {
            String cid = inputOAuthClientId.getText() != null ? inputOAuthClientId.getText().toString().trim() : "";
            String csec = inputOAuthClientSecret.getText() != null
                    ? inputOAuthClientSecret.getText().toString().trim() : "";
            if (cid.isEmpty()) {
                Toast.makeText(this, R.string.account_oauth_missing, Toast.LENGTH_SHORT).show();
                return;
            }
            OAuthClientConfig cfg = new OAuthClientConfig(cid, csec);
            accountRepository.saveOAuthClientConfig(cfg);
            startDeviceFlowSignIn(cfg);
        });
    }

    private void openAccountOverlay() {
        accountOverlay.setVisibility(View.VISIBLE);
        openAccountPickerPanel();
    }

    private void closeAccountOverlay() {
        activeDeviceAuthToken++;
        accountOverlay.setVisibility(View.GONE);
        syncOverlayFocusContainment();
        railAccount.requestFocus();
    }

    private void openAccountPickerPanel() {
        accountPickerPanel.setVisibility(View.VISIBLE);
        accountDeviceFlowPanel.setVisibility(View.GONE);
        accountOAuthConfigPanel.setVisibility(View.GONE);
        boolean oauthConfigured = accountRepository.getOAuthClientConfig().isConfigured();
        btnConfigOAuth.setVisibility(oauthConfigured ? View.GONE : View.VISIBLE);
        btnWatchAsGuest.setNextFocusRightId(oauthConfigured ? R.id.btnWatchAsGuest : R.id.btnConfigOAuth);
        syncOverlayFocusContainment();
        btnWatchAsGuest.requestFocus();
        accountAvatarAdapter.submitList(accountRepository.getAccounts());
        accountsRecyclerView.post(() -> {
            if (accountOverlay.getVisibility() != View.VISIBLE
                    || accountPickerPanel.getVisibility() != View.VISIBLE) {
                return;
            }
            RecyclerView.ViewHolder vh = accountsRecyclerView.findViewHolderForAdapterPosition(0);
            if (vh != null) {
                vh.itemView.requestFocus();
            } else {
                btnWatchAsGuest.requestFocus();
            }
        });
    }

    private void restoreActiveAccountPanelFocus() {
        if (accountOAuthConfigPanel.getVisibility() == View.VISIBLE) {
            inputOAuthClientId.requestFocus();
        } else if (accountDeviceFlowPanel.getVisibility() == View.VISIBLE) {
            btnCancelDeviceAuth.requestFocus();
        } else {
            RecyclerView.ViewHolder vh = accountsRecyclerView.findViewHolderForAdapterPosition(0);
            if (vh != null) {
                vh.itemView.requestFocus();
            } else {
                btnWatchAsGuest.requestFocus();
            }
        }
    }

    private boolean isDescendantOf(View child, View parent) {
        if (child == null || parent == null) {
            return false;
        }
        View cur = child;
        while (cur != null) {
            if (cur == parent) {
                return true;
            }
            if (!(cur.getParent() instanceof View)) {
                break;
            }
            cur = (View) cur.getParent();
        }
        return false;
    }

    private void openOAuthConfigPanel() {
        accountPickerPanel.setVisibility(View.GONE);
        accountDeviceFlowPanel.setVisibility(View.GONE);
        accountOAuthConfigPanel.setVisibility(View.VISIBLE);
        syncOverlayFocusContainment();
        OAuthClientConfig cfg = accountRepository.getOAuthClientConfig();
        inputOAuthClientId.setText(cfg.getClientId());
        inputOAuthClientSecret.setText(cfg.getClientSecret());
        inputOAuthClientId.requestFocus();
    }

    private void startDeviceFlowSignIn(OAuthClientConfig cfg) {
        final long flowToken = ++activeDeviceAuthToken;
        accountPickerPanel.setVisibility(View.GONE);
        accountOAuthConfigPanel.setVisibility(View.GONE);
        accountDeviceFlowPanel.setVisibility(View.VISIBLE);
        syncOverlayFocusContainment();
        oauthUserCodeText.setText("…");
        oauthStepsText.setText(R.string.account_waiting);
        oauthStatusText.setText(R.string.account_waiting);
        btnCancelDeviceAuth.requestFocus();

        executor.execute(() -> {
            try {
                DeviceCodeResponse res = deviceAuthClient.requestDeviceCode(cfg.getClientId());
                Bitmap qr = QrCodeGenerator.generate(res.getVerificationUrl(), 440);
                mainHandler.post(() -> {
                    if (flowToken != activeDeviceAuthToken || accountOverlay.getVisibility() != View.VISIBLE) {
                        return;
                    }
                    oauthUserCodeText.setText(res.getUserCode());
                    oauthStepsText.setText(getString(R.string.account_link_steps, res.getVerificationUrl()));
                    if (qr != null) {
                        oauthQrImage.setImageBitmap(qr);
                    }
                });
                pollDeviceCodeLoop(flowToken, cfg, res);
            } catch (Exception e) {
                mainHandler.post(() -> {
                    if (flowToken == activeDeviceAuthToken) {
                        oauthStatusText.setText(getString(R.string.account_auth_failed,
                                e.getMessage() != null ? e.getMessage() : "Error"));
                    }
                });
            }
        });
    }

    private void pollDeviceCodeLoop(long flowToken, OAuthClientConfig cfg, DeviceCodeResponse res) {
        int intervalMs = Math.max(5000, res.getIntervalSeconds() * 1000);
        long deadlineMs = System.currentTimeMillis() + Math.max(120, res.getExpiresInSeconds()) * 1000L;
        while (flowToken == activeDeviceAuthToken && System.currentTimeMillis() < deadlineMs) {
            try {
                Thread.sleep(intervalMs);
            } catch (InterruptedException ignored) {
                return;
            }
            if (flowToken != activeDeviceAuthToken) {
                return;
            }
            try {
                GoogleDeviceAuthClient.TokenPollResult poll = deviceAuthClient.pollTokenOnce(
                        cfg.getClientId(), cfg.getClientSecret(), res.getDeviceCode());
                if (poll.status == GoogleDeviceAuthClient.TokenPollResult.Status.SLOW_DOWN) {
                    intervalMs += 3000;
                } else if (poll.status == GoogleDeviceAuthClient.TokenPollResult.Status.EXPIRED_OR_DENIED) {
                    mainHandler.post(() -> {
                        if (flowToken == activeDeviceAuthToken) {
                            oauthStatusText.setText(getString(R.string.account_auth_failed, poll.errorMessage));
                        }
                    });
                    return;
                } else if (poll.status == GoogleDeviceAuthClient.TokenPollResult.Status.SUCCESS) {
                    AccountProfile profile = deviceAuthClient.fetchAccountProfile(
                            poll.accessToken, poll.refreshToken, poll.expiresAtMs);
                    accountRepository.saveOrUpdateAccount(profile);
                    mainHandler.post(() -> {
                        if (flowToken == activeDeviceAuthToken) {
                            updateAccountRailUi();
                            closeAccountOverlay();
                            reloadCurrentSection();
                            Toast.makeText(MainActivity.this,
                                    getString(R.string.account_signed_in_toast, profile.getDisplayName()),
                                    Toast.LENGTH_LONG).show();
                        }
                    });
                    return;
                }
            } catch (Exception e) {
                mainHandler.post(() -> {
                    if (flowToken == activeDeviceAuthToken) {
                        oauthStatusText.setText(getString(R.string.account_auth_failed,
                                e.getMessage() != null ? e.getMessage() : "Network error"));
                    }
                });
            }
        }
    }

    @Nullable
    private String getValidAccessToken() {
        AccountProfile active = accountRepository.getActiveSignedInAccount();
        if (active == null) {
            return null;
        }
        if (!active.isTokenExpired()) {
            return active.getAccessToken();
        }
        if (active.getRefreshToken() == null || active.getRefreshToken().isEmpty()) {
            return active.getAccessToken();
        }
        OAuthClientConfig cfg = accountRepository.getOAuthClientConfig();
        if (!cfg.isConfigured()) {
            return active.getAccessToken();
        }
        try {
            GoogleDeviceAuthClient.TokenPollResult refreshed = deviceAuthClient.refreshAccessToken(
                    cfg.getClientId(), cfg.getClientSecret(), active.getRefreshToken());
            if (refreshed.status == GoogleDeviceAuthClient.TokenPollResult.Status.SUCCESS
                    && refreshed.accessToken != null) {
                active.setAccessToken(refreshed.accessToken);
                active.setExpiresAtMs(refreshed.expiresAtMs);
                accountRepository.saveOrUpdateAccount(active);
                return refreshed.accessToken;
            }
        } catch (Exception e) {
            Log.w("PopTube", "Token refresh failed", e);
        }
        return active.getAccessToken();
    }

    private void updateAccountRailUi() {
        AccountProfile active = accountRepository.getActiveSignedInAccount();
        if (active == null) {
            labelAccount.setText(R.string.account_sign_in);
            railAccountAvatar.setImageResource(R.drawable.ic_account);
        } else {
            String name = active.getDisplayName() != null && !active.getDisplayName().isEmpty()
                    ? active.getDisplayName() : active.getEmail();
            labelAccount.setText(name != null ? name : getString(R.string.nav_account));
            if (active.getAvatarUrl() != null && !active.getAvatarUrl().isEmpty()) {
                Glide.with(this).load(active.getAvatarUrl()).circleCrop().into(railAccountAvatar);
            } else {
                railAccountAvatar.setImageResource(R.drawable.ic_account);
            }
        }
    }

    private void loadRydVotesAsync(String videoId, PlaybackInfo info) {
        if (!settings.isReturnDislikeEnabled()) {
            return;
        }
        executor.execute(() -> {
            VoteStats stats = rydClient.fetchVoteStats(videoId);
            if (stats == null) {
                return;
            }
            mainHandler.post(() -> {
                if (currentPlayingMedia == null || !videoId.equals(currentPlayingMedia.getVideoId())) {
                    return;
                }
                String base = buildPlayerMeta(info);
                String votes = getString(R.string.player_votes_format,
                        ReturnYouTubeDislikeClient.formatCompactCount(stats.getLikes()),
                        ReturnYouTubeDislikeClient.formatCompactCount(stats.getDislikes()));
                osdChannelMeta.setText(base.isEmpty() ? votes : (base + " · " + votes));
                if (isShortsPlayerActive && shortsLikeCount != null && stats.getLikes() > 0) {
                    shortsLikeCount.setText(ReturnYouTubeDislikeClient.formatCompactCount(stats.getLikes()));
                }
            });
        });
    }

    private List<SettingCategoryAdapter.CategoryItem> buildSettingCategories() {
        return settingsCoordinator.buildCategories();
    }

    private void refreshSettingsRows() {
        String code = loungeCastCoordinator != null ? loungeCastCoordinator.getCurrentPairingCode() : "";
        settingsAdapter.submitList(settingsCoordinator.buildRows(settings, code));
    }

    private void handleSettingRowClick(
            SettingsAdapter.SettingRow row,
            SettingsAdapter.RowAction action,
            int clickedChildId
    ) {
        settingsCoordinator.handleRowAction(row, action, settings, new SettingsCoordinator.HostActions() {
            @Override
            public void onPipCornerChanged() {
                applyPipCorner(settings.getPipCorner());
            }

            @Override
            public void onSubtitlesStyleChanged() {
                playerController.applySubtitleStyle(fullPlayerView, settings);
                if (shortsPlayerView != null) {
                    playerController.applySubtitleStyle(shortsPlayerView, settings);
                }
                applyDualSubtitleStyling();
                PlaybackInfo curInfo = playerController != null ? playerController.getCurrentPlaybackInfo() : null;
                if (playerOverlay.getVisibility() == View.VISIBLE && curInfo != null) {
                    configurePlaybackSubtitlesAsync(curInfo, activePrimarySubtitleTrack);
                }
            }

            @Override
            public void onLinkTvCodeRequested() {
                if (settings.isLoungeCastEnabled()) {
                    loungeCastCoordinator.startPairingAndListen();
                } else {
                    loungeCastCoordinator.stop();
                }
            }

            @Override
            public void onHomeCleanupToggled() {
                reloadCurrentSection();
            }

            @Override
            public void onPlayerButtonsChanged() {
                refreshOsdLayout();
                applyOsdRelatedLayoutMode();
                rebuildOsdShelves(playerController != null ? playerController.getCurrentPlaybackInfo() : null);
            }

            @Override
            public void onUiScaleChanged() {
                applyUiScaleToAdapters();
            }

            @Override
            public void onBufferPresetChanged() {
                if (playerController.ensureBufferPreset(settings.getVideoBufferPreset())) {
                    if (isMiniPlayerActive) {
                        miniPlayerView.setPlayer(playerController.getExoPlayer());
                    } else {
                        fullPlayerView.setPlayer(playerController.getExoPlayer());
                    }
                }
            }

            @Override
            public void onContentCountryPickerRequested() {
                showContentCountryPicker();
            }

            @Override
            public void onCommentApiKeyRequested(String provider) {
                showCommentApiKeyDialog(provider);
            }
        });
        final String clickedRowId = row.id;
        settingsRepository.save(settings);
        refreshSettingsRows();
        if (clickedRowId.startsWith("pbtn_") || clickedRowId.startsWith("ctx_action_")) {
            focusSettingsRowChildById(clickedRowId, clickedChildId);
        }
    }

    private void focusSettingsRowChildById(@NonNull String rowId, int childViewId) {
        int pos = settingsAdapter.findPositionById(rowId);
        if (pos < 0) {
            return;
        }
        settingsRecyclerView.scrollToPosition(pos);
        settingsRecyclerView.post(() -> {
            if (settingsContainer.getVisibility() != View.VISIBLE) {
                return;
            }
            RecyclerView.ViewHolder vh = settingsRecyclerView.findViewHolderForAdapterPosition(pos);
            if (vh != null) {
                View target = childViewId != View.NO_ID ? vh.itemView.findViewById(childViewId) : null;
                if (target != null && target.isFocusable()) {
                    target.requestFocus();
                } else {
                    vh.itemView.requestFocus();
                }
            } else {
                settingsRecyclerView.scrollToPosition(pos);
                settingsRecyclerView.post(() -> {
                    RecyclerView.ViewHolder vhRetry = settingsRecyclerView.findViewHolderForAdapterPosition(pos);
                    if (vhRetry != null) {
                        View target = childViewId != View.NO_ID ? vhRetry.itemView.findViewById(childViewId) : null;
                        if (target != null && target.isFocusable()) {
                            target.requestFocus();
                        } else {
                            vhRetry.itemView.requestFocus();
                        }
                    }
                });
            }
        });
    }

    private List<ShelfSection> filterShelves(List<ShelfSection> raw) {
        if (raw == null) {
            return new ArrayList<>();
        }
        List<ShelfSection> out = new ArrayList<>();
        for (ShelfSection s : raw) {
            String title = s.getTitle() != null ? s.getTitle().toLowerCase(Locale.ROOT) : "";
            if (settings.isHideMixesOnHome() && title.contains("mix") && !title.contains("music")) {
                continue;
            }
            if (settings.isHideBreakingNews() && (title.contains("breaking news") || title.contains("news"))) {
                continue;
            }
            List<MediaItem> filtered = filterItems(s.getItems());
            if (!filtered.isEmpty()) {
                ShelfSection copy = new ShelfSection(s.getTitle(), filtered);
                copy.setCardStyle(s.getCardStyle());
                copy.setShowMusicLogo(s.isShowMusicLogo());
                copy.setExtendable(s.isExtendable());
                copy.setBrowseId(s.getBrowseId());
                out.add(copy);
            }
        }
        return out;
    }

    private List<MediaItem> filterItems(List<MediaItem> raw) {
        if (raw == null) {
            return new ArrayList<>();
        }
        if (!settings.isHideShorts()) {
            return raw;
        }
        List<MediaItem> out = new ArrayList<>();
        for (MediaItem item : raw) {
            if (!item.isShortForm()) {
                out.add(item);
            }
        }
        return out;
    }

    private String buildPlayerMeta(PlaybackInfo info) {
        StringBuilder sb = new StringBuilder();
        if (info.getChannelName() != null) {
            sb.append(info.getChannelName());
        }
        String views = YouTubeExtractorService.formatViewCount(info.getViewCount());
        if (!views.isEmpty()) {
            sb.append(" · ").append(views);
        }
        return sb.toString();
    }

    private void disableChangeAnimations(RecyclerView recyclerView) {
        if (recyclerView != null && recyclerView.getItemAnimator() instanceof SimpleItemAnimator) {
            ((SimpleItemAnimator) recyclerView.getItemAnimator()).setSupportsChangeAnimations(false);
        }
    }

    private void syncOverlayFocusContainment() {
        boolean acctOpen = accountOverlay.getVisibility() == View.VISIBLE;
        boolean railDialogOpen = railActionDialogOverlay != null
                && railActionDialogOverlay.getVisibility() == View.VISIBLE;
        boolean ctxMenuOpen = videoContextMenuOverlay != null
                && videoContextMenuOverlay.getVisibility() == View.VISIBLE;
        boolean playerOpen = playerOverlay.getVisibility() == View.VISIBLE;
        boolean drawerOpen = playerRightDrawer.getVisibility() == View.VISIBLE;
        boolean osdOpen = osdContainer.getVisibility() == View.VISIBLE;

        mainShell.setDescendantFocusability(
                (acctOpen || playerOpen || railDialogOpen || ctxMenuOpen)
                        ? ViewGroup.FOCUS_BLOCK_DESCENDANTS : ViewGroup.FOCUS_AFTER_DESCENDANTS);
        miniPlayerContainer.setDescendantFocusability(
                (acctOpen || playerOpen || railDialogOpen || ctxMenuOpen)
                        ? ViewGroup.FOCUS_BLOCK_DESCENDANTS : ViewGroup.FOCUS_AFTER_DESCENDANTS);
        if (railActionDialogOverlay != null) {
            railActionDialogOverlay.setDescendantFocusability(
                    railDialogOpen ? ViewGroup.FOCUS_AFTER_DESCENDANTS : ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        }
        if (videoContextMenuOverlay != null) {
            videoContextMenuOverlay.setDescendantFocusability(
                    ctxMenuOpen ? ViewGroup.FOCUS_AFTER_DESCENDANTS : ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        }

        if (acctOpen) {
            accountPickerPanel.setDescendantFocusability(
                    accountPickerPanel.getVisibility() == View.VISIBLE
                            ? ViewGroup.FOCUS_AFTER_DESCENDANTS : ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            accountDeviceFlowPanel.setDescendantFocusability(
                    accountDeviceFlowPanel.getVisibility() == View.VISIBLE
                            ? ViewGroup.FOCUS_AFTER_DESCENDANTS : ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            accountOAuthConfigPanel.setDescendantFocusability(
                    accountOAuthConfigPanel.getVisibility() == View.VISIBLE
                            ? ViewGroup.FOCUS_AFTER_DESCENDANTS : ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        }

        playerRightDrawer.setDescendantFocusability(
                drawerOpen ? ViewGroup.FOCUS_AFTER_DESCENDANTS : ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        osdContainer.setDescendantFocusability(
                (!acctOpen && playerOpen && osdOpen && !drawerOpen)
                        ? ViewGroup.FOCUS_AFTER_DESCENDANTS : ViewGroup.FOCUS_BLOCK_DESCENDANTS);
    }

    private void showBrowseLoading() {
        if (shelvesRecyclerView.hasFocus() && navigationStack.getCurrent() == NavigationStack.Section.HOME) {
            restoreBrowseFocusAfterLoad = true;
        }
        shelvesRecyclerView.setVisibility(View.GONE);
        shelfAdapter.submitList(new ArrayList<>());
        browseStatusContainer.setVisibility(View.GONE);
        browseSkeletonView.setVisibility(View.VISIBLE);
        btnRetryBrowse.setVisibility(View.GONE);
        boolean chipsVisible = chipsRecyclerView.getVisibility() == View.VISIBLE;
        if (btnTopBrowseSearch != null) {
            btnTopBrowseSearch.setNextFocusDownId(chipsVisible ? R.id.chipsRecyclerView : R.id.btnTopBrowseSearch);
        }
        chipsRecyclerView.setNextFocusDownId(R.id.chipsRecyclerView);
        chipAdapter.setNavigationTargets(chipsRecyclerView, R.id.chipsRecyclerView, R.id.chipsRecyclerView);
    }

    private void showBrowseMessage(String message, boolean showRetry) {
        shelvesRecyclerView.setVisibility(View.GONE);
        shelfAdapter.submitList(new ArrayList<>());
        browseSkeletonView.setVisibility(View.GONE);
        browseStatusContainer.setVisibility(View.VISIBLE);
        browseProgress.setVisibility(View.GONE);
        browseStatusText.setText(message);
        btnRetryBrowse.setVisibility(showRetry ? View.VISIBLE : View.GONE);
        boolean chipsVisible = chipsRecyclerView.getVisibility() == View.VISIBLE;
        if (btnTopBrowseSearch != null) {
            btnTopBrowseSearch.setNextFocusDownId(
                    chipsVisible ? R.id.chipsRecyclerView : (showRetry ? R.id.btnRetryBrowse : R.id.shelvesRecyclerView));
        }
        if (showRetry) {
            chipsRecyclerView.setNextFocusDownId(R.id.btnRetryBrowse);
            chipAdapter.setNavigationTargets(chipsRecyclerView, R.id.chipsRecyclerView, R.id.btnRetryBrowse);
            btnRetryBrowse.setNextFocusUpId(chipsVisible ? R.id.chipsRecyclerView : R.id.btnTopBrowseSearch);
        }
    }

    private void hideBrowseStatus() {
        browseSkeletonView.setVisibility(View.GONE);
        browseStatusContainer.setVisibility(View.GONE);
        shelvesRecyclerView.setVisibility(View.VISIBLE);
        boolean chipsVisible = chipsRecyclerView.getVisibility() == View.VISIBLE;
        if (btnTopBrowseSearch != null) {
            btnTopBrowseSearch.setNextFocusDownId(chipsVisible ? R.id.chipsRecyclerView : R.id.shelvesRecyclerView);
        }
        chipsRecyclerView.setNextFocusDownId(R.id.shelvesRecyclerView);
        chipAdapter.setNavigationTargets(chipsRecyclerView, R.id.chipsRecyclerView, R.id.shelvesRecyclerView);
    }

    private void attachPillFocusTextContrast(Button... buttons) {
        for (Button btn : buttons) {
            if (btn == null) {
                continue;
            }
            btn.setOnFocusChangeListener((v, hasFocus) -> btn.setTextColor(ContextCompat.getColor(
                    this, hasFocus ? R.color.yt_chip_selected_text : R.color.yt_text_primary)));
        }
    }

    private void attachCircleIconFocusContrast(ImageButton... buttons) {
        for (ImageButton btn : buttons) {
            if (btn == null) {
                continue;
            }
            btn.setOnFocusChangeListener((v, hasFocus) -> btn.setColorFilter(ContextCompat.getColor(
                    this, hasFocus ? R.color.yt_chip_selected_text : R.color.yt_text_primary)));
        }
    }

    private void attachOsdButtonHintAndContrast(ImageButton btn, String label) {
        if (btn == null) {
            return;
        }
        btn.setOnFocusChangeListener((v, hasFocus) -> {
            if ((btn == pillLike || btn == pillDislike) && !hasFocus) {
                updateVoteButtonsVisibilityAndTint();
            } else {
                btn.setColorFilter(ContextCompat.getColor(
                        this, hasFocus ? R.color.yt_chip_selected_text : R.color.yt_text_primary));
            }
            if (osdActionHint != null) {
                boolean showOnFocus = PlayerSettings.TOOLTIP_ON_FOCUS.equals(settings.getOsdButtonTooltipMode());
                if (hasFocus && showOnFocus) {
                    osdActionHint.setText(label);
                    osdActionHint.setVisibility(View.VISIBLE);
                } else {
                    mainHandler.post(() -> {
                        if (!PlayerSettings.TOOLTIP_ON_FOCUS.equals(settings.getOsdButtonTooltipMode())
                                || getCurrentFocus() == null
                                || !isOsdActionButton(getCurrentFocus())) {
                            osdActionHint.setVisibility(View.INVISIBLE);
                        }
                    });
                }
            }
        });
        btn.setOnLongClickListener(v -> {
            if (!PlayerSettings.TOOLTIP_LONG_PRESS.equals(settings.getOsdButtonTooltipMode())
                    || osdActionHint == null) {
                return false;
            }
            osdActionHint.setText(label);
            osdActionHint.setVisibility(View.VISIBLE);
            mainHandler.postDelayed(() -> {
                if (osdActionHint != null && v.isFocused()) {
                    osdActionHint.setVisibility(View.INVISIBLE);
                }
            }, 2000L);
            return true;
        });
    }

    private void initOsdLayoutCoordinator() {
        Map<String, ImageButton> map = new HashMap<>();
        map.put("media_mode", pillMediaMode);
        map.put("queue", pillQueue);
        map.put("subscribe", pillSubscribe);
        map.put("description", pillDescription);
        map.put("chapters", pillChapters);
        map.put("audio_lang", pillAudioLang);
        map.put("save", pillSave);
        map.put("pip", pillPip);
        map.put("like", pillLike);
        map.put("dislike", pillDislike);
        map.put("comments", pillComments);
        map.put("quality", pillQuality);
        map.put("captions", pillCaptions);
        map.put("speed", pillSpeed);
        map.put("sleep", pillSleep);
        map.put("screen_off", pillScreenOff);
        map.put("stats", pillStats);
        map.put("autoplay", pillAutoplay);
        map.put("more", pillMore);
        osdLayoutCoordinator = new OsdLayoutCoordinator(
                this, osdLeftPillGroup, osdRightPillGroup,
                pillPrev, pillPlayPause, pillNext, map);
    }

    private void refreshOsdLayout() {
        if (osdLayoutCoordinator == null) {
            return;
        }
        OsdLayoutCoordinator.ContextState state = new OsdLayoutCoordinator.ContextState();
        state.signedIn = accountRepository.getActiveSignedInAccount() != null;
        state.isMusicContext = isMusicContext;
        state.hasLyrics = hasLyricsAvailable;
        state.hasChapters = hasChaptersAvailable;
        state.hasSubtitles = hasSubtitlesAvailable;
        osdLayoutCoordinator.applyLayout(settings, state);
    }

    private void applyUiScaleToAdapters() {
        float cardScale = resolveScaleFactor(settings.getShelfCardScale(), 0.85f, 1.0f, 1.18f);
        float textScale = resolveScaleFactor(settings.getUiTextScale(), 0.90f, 1.0f, 1.15f);
        if (shelfAdapter != null) {
            shelfAdapter.setScaleFactors(cardScale, textScale);
        }
        if (osdShelfAdapter != null) {
            osdShelfAdapter.setScaleFactors(cardScale, textScale);
        }
        if (osdRelatedGridAdapter != null) {
            osdRelatedGridAdapter.setScaleFactors(cardScale, textScale);
        }
        if (osdVideoTitle != null) {
            osdVideoTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 24f * textScale);
        }
    }

    private static float resolveScaleFactor(String scale, float compact, float normal, float large) {
        if (PlayerSettings.SCALE_COMPACT.equals(scale)) {
            return compact;
        }
        if (PlayerSettings.SCALE_LARGE.equals(scale)) {
            return large;
        }
        return normal;
    }

    private boolean isOsdActionButton(View v) {
        return osdLayoutCoordinator != null && osdLayoutCoordinator.isManagedButton(v);
    }

    private void refreshCurrentChannelSubscriptionAsync(@Nullable String channelId) {
        String cid = channelId != null ? channelId.trim() : "";
        currentSubscribedChannelId = cid;
        currentChannelSubscribed = false;
        syncSubscribePillUi();
        if (cid.isEmpty()) {
            return;
        }
        AccountProfile account = accountRepository.getActiveSignedInAccount();
        if (account == null || account.getAccessToken() == null || account.getAccessToken().isEmpty()) {
            return;
        }
        executor.execute(() -> {
            boolean subscribed = innerTubeClient.isChannelSubscribed(account.getAccessToken(), cid);
            mainHandler.post(() -> {
                if (cid.equals(currentSubscribedChannelId)) {
                    currentChannelSubscribed = subscribed;
                    syncSubscribePillUi();
                }
            });
        });
    }

    private void toggleCurrentChannelSubscription() {
        AccountProfile account = accountRepository.getActiveSignedInAccount();
        if (account == null || account.getAccessToken() == null || account.getAccessToken().isEmpty()) {
            openAccountOverlay();
            return;
        }
        PlaybackInfo info = playerController.getCurrentPlaybackInfo();
        String cid = info != null && info.getChannelId() != null ? info.getChannelId().trim()
                : (currentPlayingMedia != null && currentPlayingMedia.getChannelId() != null
                        ? currentPlayingMedia.getChannelId().trim() : "");
        if (cid.isEmpty()) {
            Toast.makeText(this, R.string.player_toast_subscribe_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        String chName = info != null && info.getChannelName() != null && !info.getChannelName().trim().isEmpty()
                ? info.getChannelName().trim() : "";
        boolean targetState = !currentChannelSubscribed;
        currentSubscribedChannelId = cid;
        currentChannelSubscribed = targetState;
        syncSubscribePillUi();
        executor.execute(() -> {
            boolean ok = innerTubeClient.setChannelSubscribed(account.getAccessToken(), cid, targetState);
            mainHandler.post(() -> {
                if (!ok) {
                    if (cid.equals(currentSubscribedChannelId)) {
                        currentChannelSubscribed = !targetState;
                        syncSubscribePillUi();
                    }
                    Toast.makeText(this, R.string.player_toast_subscribe_failed, Toast.LENGTH_SHORT).show();
                    return;
                }
                Toast.makeText(this,
                        getString(targetState ? R.string.player_toast_subscribed : R.string.player_toast_unsubscribed,
                                chName.isEmpty() ? getString(R.string.ctx_action_open_channel) : chName),
                        Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void syncSubscribePillUi() {
        if (pillSubscribe == null) {
            return;
        }
        pillSubscribe.setImageResource(
                currentChannelSubscribed ? R.drawable.ic_subscribed_check : R.drawable.ic_subscribe_person);
        String label = getString(currentChannelSubscribed ? R.string.player_pill_subscribed : R.string.player_pill_subscribe);
        pillSubscribe.setContentDescription(label);
    }

    private boolean detectHardwareAv1Support() {
        try {
            MediaCodecList list = new MediaCodecList(MediaCodecList.REGULAR_CODECS);
            for (MediaCodecInfo info : list.getCodecInfos()) {
                if (info.isEncoder()) {
                    continue;
                }
                for (String type : info.getSupportedTypes()) {
                    if ("video/av01".equalsIgnoreCase(type)) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            if (info.isHardwareAccelerated() && !info.isSoftwareOnly()) {
                                return true;
                            }
                        } else {
                            String name = info.getName().toLowerCase(Locale.ROOT);
                            if (!name.startsWith("omx.google.") && !name.startsWith("c2.android.")) {
                                return true;
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private void toggleAsmrBlackVideoMode() {
        isAsmrBlackMode = !isAsmrBlackMode;
        if (isAsmrBlackMode) {
            playerBlackCurtain.setVisibility(View.VISIBLE);
            hideOsd();
            Toast.makeText(this, R.string.asmr_black_on, Toast.LENGTH_SHORT).show();
        } else {
            playerBlackCurtain.setVisibility(View.GONE);
            Toast.makeText(this, R.string.asmr_black_off, Toast.LENGTH_SHORT).show();
        }
        resetOsdAutoHide();
    }

    private String resolveChannelKey(@Nullable PlaybackInfo info) {
        if (info != null && info.getChannelId() != null && !info.getChannelId().isEmpty()) {
            return info.getChannelId();
        }
        if (info != null && info.getChannelName() != null && !info.getChannelName().trim().isEmpty()) {
            return info.getChannelName().trim().toLowerCase(Locale.ROOT);
        }
        if (currentPlayingMedia != null && currentPlayingMedia.getChannelName() != null) {
            return currentPlayingMedia.getChannelName().trim().toLowerCase(Locale.ROOT);
        }
        return "";
    }

    @Nullable
    private SubtitleTrack findChannelSubtitleTrack(@NonNull PlaybackInfo info) {
        String key = resolveChannelKey(info);
        if (key.isEmpty()) {
            return null;
        }
        PlayerSettings.ChannelSubtitlePref pref = settings.getChannelSubtitlePref(key);
        if (pref == null || !pref.enabled || info.getSubtitles() == null || info.getSubtitles().isEmpty()) {
            return null;
        }
        String want = pref.languageCode != null ? pref.languageCode.toLowerCase(Locale.ROOT) : "";
        for (SubtitleTrack st : info.getSubtitles()) {
            String lang = st.getLanguageCode() != null ? st.getLanguageCode().toLowerCase(Locale.ROOT) : "";
            if (!want.isEmpty() && (lang.equals(want) || lang.startsWith(want) || want.startsWith(lang))) {
                return st;
            }
        }
        return info.getSubtitles().get(0);
    }

    @Nullable
    private SubtitleTrack pickTranslationSourceTrack(
            @Nullable PlaybackInfo info,
            @Nullable SubtitleTrack currentActive
    ) {
        if (currentActive != null && currentActive.getUrl() != null && !currentActive.getUrl().contains("#tlang=")) {
            return currentActive;
        }
        if (info == null || info.getSubtitles() == null || info.getSubtitles().isEmpty()) {
            return null;
        }
        for (SubtitleTrack st : info.getSubtitles()) {
            if (!st.isAutoGenerated()) {
                return st;
            }
        }
        return info.getSubtitles().get(0);
    }

    private final Runnable syncDualSubtitlesRunnable = new Runnable() {
        @Override
        public void run() {
            if (!settings.isSecondarySubtitlesEnabled()
                    || playerOverlay == null || playerOverlay.getVisibility() != View.VISIBLE
                    || playerController == null || playerController.getExoPlayer() == null
                    || dualSubtitleContainer == null) {
                stopDualSubtitlesOverlay();
                return;
            }
            long posMs = playerController.getExoPlayer().getCurrentPosition();
            String pText = SubtitleTranslatorHelper.findCueTextAtPosition(activePrimaryCues, posMs);
            String sText = SubtitleTranslatorHelper.findCueTextAtPosition(activeSecondaryCues, posMs);

            if (!pText.isEmpty()) {
                dualSubPrimaryText.setText(pText);
                dualSubPrimaryText.setVisibility(View.VISIBLE);
            } else {
                dualSubPrimaryText.setVisibility(View.GONE);
            }
            if (!sText.isEmpty() && !sText.equals(pText)) {
                dualSubSecondaryText.setText(sText);
                dualSubSecondaryText.setVisibility(View.VISIBLE);
            } else {
                dualSubSecondaryText.setVisibility(View.GONE);
            }
            dualSubtitleContainer.setVisibility(
                    (dualSubPrimaryText.getVisibility() == View.VISIBLE
                            || dualSubSecondaryText.getVisibility() == View.VISIBLE)
                            ? View.VISIBLE : View.GONE);
            mainHandler.postDelayed(this, 100L);
        }
    };

    private void stopDualSubtitlesOverlay() {
        activeSubtitleLoadToken++;
        mainHandler.removeCallbacks(syncDualSubtitlesRunnable);
        activePrimaryCues = new ArrayList<>();
        activeSecondaryCues = new ArrayList<>();
        if (dualSubtitleContainer != null) {
            dualSubtitleContainer.setVisibility(View.GONE);
        }
        if (fullPlayerView != null && fullPlayerView.getSubtitleView() != null) {
            fullPlayerView.getSubtitleView().setVisibility(View.VISIBLE);
        }
        if (shortsPlayerView != null && shortsPlayerView.getSubtitleView() != null) {
            shortsPlayerView.getSubtitleView().setVisibility(View.VISIBLE);
        }
    }

    private void applyDualSubtitleStyling() {
        if (dualSubtitleContainer == null || dualSubPrimaryText == null || dualSubSecondaryText == null) {
            return;
        }
        int screenH = getResources().getDisplayMetrics().heightPixels;
        int bottomPx = Math.max(dpToPx(24), Math.round(screenH * settings.getSubtitleBottomPaddingFraction()));
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) dualSubtitleContainer.getLayoutParams();
        lp.bottomMargin = bottomPx;
        dualSubtitleContainer.setLayoutParams(lp);

        int baseText = settings.getSubtitleTextColor();
        int primaryColor = Color.argb(
                settings.getSubtitleTextAlpha(),
                Color.red(baseText), Color.green(baseText), Color.blue(baseText));
        int secondaryBase = (baseText == 0xFFFFEB3B) ? 0xFFFFFFFF : 0xFFFFEB3B;
        int secondaryColor = Color.argb(
                settings.getSubtitleTextAlpha(),
                Color.red(secondaryBase), Color.green(secondaryBase), Color.blue(secondaryBase));

        int baseBg = settings.getSubtitleBgColor();
        int bgColor = Color.argb(
                settings.getSubtitleBgAlpha(),
                Color.red(baseBg), Color.green(baseBg), Color.blue(baseBg));
        float shadowR = PlayerSettings.SUB_EDGE_NONE.equals(settings.getSubtitleEdgeStyle()) ? 0f : 4f;
        Typeface tf = resolveDualTypeface(settings.getSubtitleFontFamily());

        styleDualCaptionView(dualSubPrimaryText, settings.getSubtitleFontSizeSp(), primaryColor, bgColor, shadowR, tf);
        styleDualCaptionView(dualSubSecondaryText, Math.max(12f, settings.getSubtitleFontSizeSp() * 0.9f),
                secondaryColor, bgColor, shadowR, tf);
    }

    private void styleDualCaptionView(
            TextView tv,
            float sizeSp,
            int textColor,
            int bgColor,
            float shadowRadius,
            Typeface tf
    ) {
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        tv.setTextColor(textColor);
        tv.setTypeface(tf);
        tv.setShadowLayer(shadowRadius, 1.5f, 1.5f, settings.getSubtitleEdgeColor());
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dpToPx(6));
        tv.setBackground(bg);
    }

    private static Typeface resolveDualTypeface(String fontFamily) {
        if (PlayerSettings.SUB_FONT_SANS.equals(fontFamily)) {
            return Typeface.SANS_SERIF;
        }
        if (PlayerSettings.SUB_FONT_SERIF.equals(fontFamily)) {
            return Typeface.SERIF;
        }
        if (PlayerSettings.SUB_FONT_SERIF_BOLD.equals(fontFamily)) {
            return Typeface.create(Typeface.SERIF, Typeface.BOLD);
        }
        if (PlayerSettings.SUB_FONT_MONO.equals(fontFamily)) {
            return Typeface.MONOSPACE;
        }
        if (PlayerSettings.SUB_FONT_CASUAL.equals(fontFamily)) {
            return Typeface.create("casual", Typeface.NORMAL);
        }
        return Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD);
    }

    @Nullable
    private SubtitleTrack resolveTrackForLangMode(
            @NonNull PlaybackInfo info,
            @NonNull String langMode,
            @Nullable SubtitleTrack excludeTrack
    ) {
        if (PlayerSettings.SUB_LANG_OFF.equals(langMode) || info.getSubtitles() == null || info.getSubtitles().isEmpty()) {
            return null;
        }
        if (PlayerSettings.SUB_LANG_ORIGINAL.equals(langMode)) {
            SubtitleTrack fallback = null;
            for (SubtitleTrack st : info.getSubtitles()) {
                if (st.getUrl() != null && st.getUrl().contains("#tlang=")) {
                    continue;
                }
                boolean excluded = excludeTrack != null && excludeTrack.getUrl() != null
                        && excludeTrack.getUrl().equals(st.getUrl());
                if (!st.isAutoGenerated() && !excluded) {
                    return st;
                }
                if (fallback == null && !excluded) {
                    fallback = st;
                }
            }
            return fallback != null ? fallback : info.getSubtitles().get(0);
        }
        String want = langMode.toLowerCase(Locale.ROOT);
        SubtitleTrack autoMatch = null;
        for (SubtitleTrack st : info.getSubtitles()) {
            String code = st.getLanguageCode() != null ? st.getLanguageCode().toLowerCase(Locale.ROOT) : "";
            if (code.equals(want) || code.startsWith(want + "-") || want.startsWith(code + "-")) {
                if (!st.isAutoGenerated()) {
                    return st;
                }
                if (autoMatch == null) {
                    autoMatch = st;
                }
            }
        }
        if (autoMatch != null) {
            return autoMatch;
        }
        SubtitleTrack source = pickTranslationSourceTrack(info, excludeTrack);
        if (source == null) {
            return null;
        }
        String label = want.toUpperCase(Locale.ROOT) + " (Auto)";
        return SubtitleTranslatorHelper.translateTrack(MainActivity.this, source, want, label);
    }

    private void configurePlaybackSubtitlesAsync(
            @NonNull PlaybackInfo info,
            @Nullable SubtitleTrack overridePrimary
    ) {
        if (info.getSubtitles() == null || info.getSubtitles().isEmpty()) {
            stopDualSubtitlesOverlay();
            return;
        }
        final String videoId = info.getVideoId() != null ? info.getVideoId() : "";
        final long subToken = ++activeSubtitleLoadToken;
        final boolean dualEnabled = settings.isSecondarySubtitlesEnabled();
        String primaryMode = settings.getPrimarySubtitleLanguage();
        if (PlayerSettings.SUB_LANG_ORIGINAL.equals(primaryMode)
                && !settings.getSubtitleAutoTranslateLang().isEmpty()) {
            primaryMode = settings.getSubtitleAutoTranslateLang();
        }
        final String resolvedPrimaryMode = primaryMode;
        final String secondaryMode = settings.getSecondarySubtitleLanguage();

        if (!dualEnabled) {
            stopDualSubtitlesOverlay();
            if (overridePrimary != null) {
                activePrimarySubtitleTrack = overridePrimary;
                maybeAutoTranslateSubtitleAsync(videoId, info, overridePrimary);
                return;
            }
            String chKey = resolveChannelKey(info);
            PlayerSettings.ChannelSubtitlePref chPref = !chKey.isEmpty() ? settings.getChannelSubtitlePref(chKey) : null;
            if ((chPref != null && !chPref.enabled) || PlayerSettings.SUB_LANG_OFF.equals(resolvedPrimaryMode)) {
                activePrimarySubtitleTrack = null;
                playerController.switchSubtitle(null, settings);
                return;
            }
            executor.execute(() -> {
                SubtitleTrack primary = resolveTrackForLangMode(info, resolvedPrimaryMode, null);
                if (primary != null && (primary.getCachedLocalUri() == null || primary.getCachedLocalUri().isEmpty())) {
                    SubtitleCacheHelper.validateAndCache(MainActivity.this, primary);
                }
                mainHandler.post(() -> {
                    if (currentPlayingMedia == null || !videoId.equals(currentPlayingMedia.getVideoId())) {
                        return;
                    }
                    activePrimarySubtitleTrack = primary;
                    playerController.switchSubtitle(primary, settings);
                });
            });
            return;
        }

        executor.execute(() -> {
            SubtitleTrack primary = overridePrimary != null
                    ? overridePrimary
                    : resolveTrackForLangMode(info, resolvedPrimaryMode, null);
            SubtitleTrack secondary = resolveTrackForLangMode(info, secondaryMode, primary);
            List<SubtitleTranslatorHelper.TimedCue> pCues = primary != null
                    ? SubtitleTranslatorHelper.loadTimedCues(MainActivity.this, primary) : new ArrayList<>();
            List<SubtitleTranslatorHelper.TimedCue> sCues = secondary != null
                    ? SubtitleTranslatorHelper.loadTimedCues(MainActivity.this, secondary) : new ArrayList<>();

            mainHandler.post(() -> {
                if (subToken != activeSubtitleLoadToken
                        || currentPlayingMedia == null || !videoId.equals(currentPlayingMedia.getVideoId())) {
                    return;
                }
                activePrimarySubtitleTrack = primary;
                activePrimaryCues = pCues;
                activeSecondaryCues = sCues;
                playerController.switchSubtitle(null, settings);
                if (fullPlayerView != null && fullPlayerView.getSubtitleView() != null) {
                    fullPlayerView.getSubtitleView().setVisibility(View.GONE);
                }
                if (shortsPlayerView != null && shortsPlayerView.getSubtitleView() != null) {
                    shortsPlayerView.getSubtitleView().setVisibility(View.GONE);
                }
                applyDualSubtitleStyling();
                mainHandler.removeCallbacks(syncDualSubtitlesRunnable);
                mainHandler.post(syncDualSubtitlesRunnable);
            });
        });
    }

    private void maybeAutoTranslateSubtitleAsync(
            @NonNull String videoId,
            @NonNull PlaybackInfo info,
            @Nullable SubtitleTrack currentSub
    ) {
        String targetLang = settings.getSubtitleAutoTranslateLang();
        if (targetLang.isEmpty() || info.getSubtitles() == null || info.getSubtitles().isEmpty()) {
            return;
        }
        if (currentSub != null && currentSub.getLanguageCode() != null
                && currentSub.getLanguageCode().toLowerCase(Locale.ROOT).startsWith(targetLang)) {
            return;
        }
        for (SubtitleTrack st : info.getSubtitles()) {
            if (st.getLanguageCode() != null && st.getLanguageCode().toLowerCase(Locale.ROOT).startsWith(targetLang)) {
                return;
            }
        }
        SubtitleTrack source = pickTranslationSourceTrack(info, currentSub);
        if (source == null) {
            return;
        }
        String label = "es".equals(targetLang)
                ? getString(R.string.caption_translate_es)
                : ("en".equals(targetLang)
                ? getString(R.string.caption_translate_en)
                : targetLang.toUpperCase(Locale.ROOT) + " (Auto)");
        executor.execute(() -> {
            SubtitleTrack translated = SubtitleTranslatorHelper.translateTrack(
                    MainActivity.this, source, targetLang, label);
            if (translated == null) {
                return;
            }
            mainHandler.post(() -> {
                if (currentPlayingMedia == null || !videoId.equals(currentPlayingMedia.getVideoId())) {
                    return;
                }
                playerController.switchSubtitle(translated, settings);
            });
        });
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (playerController != null && !playerController.isAudioOnlyMode()) {
            playerController.pause();
        }
    }

    private void registerDebugBridgeStateProvider() {
        TvDebugBridge.registerStateProvider("player", new StateProvider() {
            @Override
            public Map<String, Object> getState() {
                final Map<String, Object> state = new LinkedHashMap<>();
                final CountDownLatch latch = new CountDownLatch(1);
                Runnable readTask = new Runnable() {
                    @Override
                    public void run() {
                        try {
                            state.put("shortsActive", isShortsPlayerActive);
                            state.put("playerOverlayVisible", playerOverlay != null && playerOverlay.getVisibility() == View.VISIBLE);
                            if (playerController != null) {
                                PlaybackInfo info = playerController.getCurrentPlaybackInfo();
                                if (info != null) {
                                    state.put("videoId", info.getVideoId());
                                    state.put("title", info.getTitle());
                                    state.put("channelName", info.getChannelName());
                                    state.put("durationSeconds", info.getDurationSeconds());
                                    state.put("live", info.isLive());
                                }
                                StreamSelector.SelectedStreams sel = playerController.getCurrentSelection();
                                if (sel != null && sel.video != null) {
                                    state.put("resolution", sel.video.getResolution());
                                    state.put("fps", sel.video.getFps());
                                    state.put("bitrateBps", sel.video.getBitrate());
                                    state.put("videoCodec", sel.video.getCodec());
                                    state.put("videoUrl", sel.video.getUrl());
                                }
                                if (sel != null && sel.audio != null) {
                                    state.put("audioBitrateBps", sel.audio.getBitrate());
                                    state.put("audioCodec", sel.audio.getCodec());
                                }
                                state.put("audioOnlyMode", playerController.isAudioOnlyMode());
                                state.put("speed", playerController.getCurrentSpeed());
                                if (playerController.getExoPlayer() != null) {
                                    state.put("playing", playerController.getExoPlayer().isPlaying());
                                    state.put("playWhenReady", playerController.getExoPlayer().getPlayWhenReady());
                                    state.put("playbackState", playerController.getExoPlayer().getPlaybackState());
                                    state.put("positionMs", playerController.getExoPlayer().getCurrentPosition());
                                    state.put("durationMs", playerController.getExoPlayer().getDuration());
                                    state.put("bufferedMs", playerController.getExoPlayer().getBufferedPosition());
                                }
                            }
                        } catch (Throwable ignored) {
                        } finally {
                            latch.countDown();
                        }
                    }
                };
                if (Looper.myLooper() == Looper.getMainLooper()) {
                    readTask.run();
                } else {
                    mainHandler.post(readTask);
                    try {
                        latch.await(500, TimeUnit.MILLISECONDS);
                    } catch (InterruptedException ignored) {
                    }
                }
                return state;
            }
        });
    }

    @Override
    protected void onDestroy() {
        TvDebugBridge.unregisterStateProvider("player");
        mainHandler.removeCallbacksAndMessages(null);
        if (loungeCastCoordinator != null) {
            loungeCastCoordinator.stop();
        }
        executor.shutdownNow();
        if (playerController != null) {
            playerController.release();
        }
        super.onDestroy();
    }

    private static final class OsdQueueHeaderAdapter
            extends RecyclerView.Adapter<OsdQueueHeaderAdapter.Holder> {
        private final VideoCardAdapter queueAdapter;
        private boolean visible = false;
        private String title = "";
        @Nullable
        private RecyclerView boundRecycler;

        OsdQueueHeaderAdapter(VideoCardAdapter queueAdapter) {
            this.queueAdapter = queueAdapter;
        }

        void setQueueState(boolean visible, String title) {
            boolean wasVisible = this.visible;
            this.visible = visible;
            this.title = title != null ? title : "";
            if (!wasVisible && visible) {
                notifyItemInserted(0);
            } else if (wasVisible && !visible) {
                notifyItemRemoved(0);
            } else if (visible) {
                notifyItemChanged(0);
            }
        }

        @Nullable
        RecyclerView getBoundRecycler() {
            return boundRecycler;
        }

        @Override
        public int getItemCount() {
            return visible ? 1 : 0;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_osd_queue_section, parent, false);
            return new Holder(view, queueAdapter);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            holder.titleView.setText(title);
            boundRecycler = holder.recyclerView;
        }

        static final class Holder extends RecyclerView.ViewHolder {
            final TextView titleView;
            final RecyclerView recyclerView;

            Holder(@NonNull View itemView, VideoCardAdapter queueAdapter) {
                super(itemView);
                titleView = itemView.findViewById(R.id.osdQueueTitle);
                recyclerView = itemView.findViewById(R.id.osdQueueRecycler);
                recyclerView.setLayoutManager(new SmoothShelfLayoutManager(
                        itemView.getContext(), RecyclerView.HORIZONTAL, false));
                recyclerView.setAdapter(queueAdapter);
                RecyclerView.ItemAnimator animator = recyclerView.getItemAnimator();
                if (animator instanceof SimpleItemAnimator) {
                    ((SimpleItemAnimator) animator).setSupportsChangeAnimations(false);
                }
            }
        }
    }

    private static final class OsdSectionHeaderAdapter
            extends RecyclerView.Adapter<OsdSectionHeaderAdapter.Holder> {
        private final String title;
        private boolean visible = false;

        OsdSectionHeaderAdapter(String title) {
            this.title = title != null ? title : "";
        }

        void setVisible(boolean visible) {
            if (this.visible == visible) {
                return;
            }
            this.visible = visible;
            if (visible) {
                notifyItemInserted(0);
            } else {
                notifyItemRemoved(0);
            }
        }

        @Override
        public int getItemCount() {
            return visible ? 1 : 0;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_osd_section_header, parent, false);
            return new Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            holder.titleView.setText(title);
        }

        static final class Holder extends RecyclerView.ViewHolder {
            final TextView titleView;

            Holder(@NonNull View itemView) {
                super(itemView);
                titleView = itemView.findViewById(R.id.osdRelatedHeader);
            }
        }
    }
}
