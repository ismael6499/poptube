package com.nitsutech.poptube.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.media3.common.Player;
import androidx.media3.ui.PlayerView;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.SimpleItemAnimator;

import com.bumptech.glide.Glide;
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
import com.nitsutech.poptube.player.MixQueueManager;
import com.nitsutech.poptube.player.PopTubePlayerController;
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
import com.nitsutech.poptube.ui.adapter.VideoCardAdapter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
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
    private PlayerSettings settings;

    // Navigation Rail
    private LinearLayout mainShell;
    private LinearLayout navRail;
    private TextView railBrandTitle;
    private TextView railBrandBadge;
    private LinearLayout railAccount;
    private ImageView railAccountAvatar;
    private TextView labelAccount;
    private LinearLayout railSearch;
    private LinearLayout railHome;
    private LinearLayout railMusic;
    private LinearLayout railSubscriptions;
    private LinearLayout railLibrary;
    private LinearLayout railNowPlaying;
    private LinearLayout railSettings;
    private List<TextView> railLabels;
    private List<LinearLayout> railButtons;
    private boolean railExpanded = false;

    // Content Hosts
    private LinearLayout browseContainer;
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
    private Button btnKeySymbols;
    private RecyclerView keyboardGrid;
    private RecyclerView searchSuggestionsRecycler;
    private TextView searchSuggestionsLabel;
    private RecyclerView searchResultsRecycler;
    private ProgressBar searchProgress;

    private LinearLayout settingsContainer;
    private RecyclerView settingsCategoriesRecycler;
    private RecyclerView settingsRecyclerView;

    // Adapters
    private ChipAdapter chipAdapter;
    private ShelfAdapter shelfAdapter;
    private ChipAdapter suggestionAdapter;
    private VideoCardAdapter searchResultAdapter;
    private VideoCardAdapter upNextAdapter;
    private DrawerOptionAdapter drawerOptionAdapter;
    private SettingCategoryAdapter settingCategoryAdapter;
    private SettingsAdapter settingsAdapter;
    private String activeSettingsCategory = "controls";

    // Player & Corner Mini-Player
    private FrameLayout playerOverlay;
    private PlayerView fullPlayerView;
    private ProgressBar playerLoadingSpinner;
    private TextView silentStatusPill;
    private FrameLayout osdContainer;
    private TextView osdVideoTitle;
    private TextView osdChannelMeta;
    private TextView osdTimeCurrent;
    private TextView osdTimeTotal;
    private SeekBar osdSeekBar;
    private TextView osdActionHint;
    private ImageButton pillSongVideo;
    private ImageButton pillQueue;
    private ImageButton pillLyrics;
    private ImageButton pillSave;
    private ImageButton pillPrev;
    private ImageButton pillPlayPause;
    private ImageButton pillNext;
    private ImageButton pillLike;
    private ImageButton pillDislike;
    private ImageButton pillComments;
    private ImageButton pillQuality;
    private ImageButton pillSpeed;
    private ImageButton pillCaptions;
    private ImageButton pillSleepTimer;
    private ImageButton pillChapters;
    private ImageButton pillPip;
    private ImageButton pillStats;
    private RecyclerView osdUpNextRecycler;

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
    private boolean isMusicSongMode = false;
    private boolean isLyricsVisible = false;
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

    private LinearLayout playerRightDrawer;
    private TextView drawerTitle;
    private Button btnCloseDrawer;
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
        musicClient = new YouTubeMusicClient();
        deviceAuthClient = new GoogleDeviceAuthClient();
        extractorService = new YouTubeExtractorService();
        settingsRepository = new SettingsRepository(this);
        historyRepository = new HistoryRepository(this);
        accountRepository = new AccountRepository(this);
        settings = settingsRepository.load();

        playerController = new PopTubePlayerController(this);
        initVoiceLauncher();
        bindViews();
        setupAdapters();
        setupRail();
        setupSearch();
        setupPlayer();
        setupAccountOverlay();
        setupBackNavigation();

        updateAccountRailUi();
        selectSection(NavigationStack.Section.HOME, false);
        mainHandler.post(progressTickRunnable);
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
        railBrandTitle = findViewById(R.id.railBrandTitle);
        railBrandBadge = findViewById(R.id.railBrandBadge);
        railAccount = findViewById(R.id.railAccount);
        railAccountAvatar = findViewById(R.id.railAccountAvatar);
        labelAccount = findViewById(R.id.labelAccount);
        railSearch = findViewById(R.id.railSearch);
        railHome = findViewById(R.id.railHome);
        railMusic = findViewById(R.id.railMusic);
        railSubscriptions = findViewById(R.id.railSubscriptions);
        railLibrary = findViewById(R.id.railLibrary);
        railNowPlaying = findViewById(R.id.railNowPlaying);
        railSettings = findViewById(R.id.railSettings);

        railButtons = Arrays.asList(
                railAccount, railSearch, railHome, railMusic, railSubscriptions, railLibrary, railNowPlaying, railSettings);
        railLabels = Arrays.asList(
                labelAccount,
                findViewById(R.id.labelSearch),
                findViewById(R.id.labelHome),
                findViewById(R.id.labelMusic),
                findViewById(R.id.labelSubscriptions),
                findViewById(R.id.labelLibrary),
                findViewById(R.id.labelNowPlaying),
                findViewById(R.id.labelSettings)
        );

        browseContainer = findViewById(R.id.browseContainer);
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
        btnKeySymbols = findViewById(R.id.btnKeySymbols);
        keyboardGrid = findViewById(R.id.keyboardGrid);
        searchSuggestionsRecycler = findViewById(R.id.searchSuggestionsRecycler);
        searchSuggestionsLabel = findViewById(R.id.searchSuggestionsLabel);
        searchResultsRecycler = findViewById(R.id.searchResultsRecycler);
        searchProgress = findViewById(R.id.searchProgress);

        settingsContainer = findViewById(R.id.settingsContainer);
        settingsCategoriesRecycler = findViewById(R.id.settingsCategoriesRecycler);
        settingsRecyclerView = findViewById(R.id.settingsRecyclerView);

        playerOverlay = findViewById(R.id.playerOverlay);
        fullPlayerView = findViewById(R.id.playerView);
        playerLoadingSpinner = findViewById(R.id.playerLoadingSpinner);
        silentStatusPill = findViewById(R.id.silentStatusPill);
        osdContainer = findViewById(R.id.osdContainer);
        osdVideoTitle = findViewById(R.id.osdVideoTitle);
        osdChannelMeta = findViewById(R.id.osdChannelMeta);
        osdTimeCurrent = findViewById(R.id.osdTimeCurrent);
        osdTimeTotal = findViewById(R.id.osdTimeTotal);
        osdSeekBar = findViewById(R.id.osdSeekBar);
        osdActionHint = findViewById(R.id.osdActionHint);
        pillSongVideo = findViewById(R.id.pillSongVideo);
        pillQueue = findViewById(R.id.pillQueue);
        pillLyrics = findViewById(R.id.pillLyrics);
        pillSave = findViewById(R.id.pillSave);
        pillPrev = findViewById(R.id.pillPrev);
        pillPlayPause = findViewById(R.id.pillPlayPause);
        pillNext = findViewById(R.id.pillNext);
        pillLike = findViewById(R.id.pillLike);
        pillDislike = findViewById(R.id.pillDislike);
        pillComments = findViewById(R.id.pillComments);
        pillQuality = findViewById(R.id.pillQuality);
        pillSpeed = findViewById(R.id.pillSpeed);
        pillCaptions = findViewById(R.id.pillCaptions);
        pillSleepTimer = findViewById(R.id.pillSleepTimer);
        pillChapters = findViewById(R.id.pillChapters);
        pillPip = findViewById(R.id.pillPip);
        pillStats = findViewById(R.id.pillStats);
        osdUpNextRecycler = findViewById(R.id.osdUpNextRecycler);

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
        shelvesRecyclerView.setLayoutManager(new LinearLayoutManager(this, RecyclerView.VERTICAL, false));
        shelvesRecyclerView.setAdapter(shelfAdapter);

        suggestionAdapter = new ChipAdapter((chip, position) -> {
            searchInput.setText(chip.getTitle());
            searchInput.setSelection(chip.getTitle().length());
            executeSearch(chip.getTitle());
        });
        searchSuggestionsRecycler.setLayoutManager(new LinearLayoutManager(this, RecyclerView.HORIZONTAL, false));
        searchSuggestionsRecycler.setAdapter(suggestionAdapter);
        disableChangeAnimations(searchSuggestionsRecycler);

        searchResultAdapter = new VideoCardAdapter(false, this::playMediaItem);
        searchResultsRecycler.setLayoutManager(new LinearLayoutManager(this, RecyclerView.HORIZONTAL, false));
        searchResultsRecycler.setAdapter(searchResultAdapter);

        upNextAdapter = new VideoCardAdapter(false, item -> {
            int idx = findQueueIndex(item);
            if (idx >= 0) {
                MediaItem target = mixQueueManager.jumpTo(idx);
                if (target != null) {
                    playMediaItemInternal(target, false, 0L, isMusicSongMode);
                    return;
                }
            }
            playMediaItem(item);
        });
        osdUpNextRecycler.setLayoutManager(new LinearLayoutManager(this, RecyclerView.HORIZONTAL, false));
        osdUpNextRecycler.setAdapter(upNextAdapter);

        lyricsAdapter = new LyricsAdapter();
        musicLyricsRecycler.setLayoutManager(new LinearLayoutManager(this, RecyclerView.VERTICAL, false));
        musicLyricsRecycler.setAdapter(lyricsAdapter);

        drawerOptionAdapter = new DrawerOptionAdapter(this::handleDrawerOptionClick);
        drawerOptionsRecycler.setLayoutManager(new LinearLayoutManager(this, RecyclerView.VERTICAL, false));
        drawerOptionsRecycler.setAdapter(drawerOptionAdapter);

        settingCategoryAdapter = new SettingCategoryAdapter((item, position) -> {
            activeSettingsCategory = item.id;
            settingCategoryAdapter.selectIndex(position);
            refreshSettingsRows();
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
        attachPillFocusTextContrast(
                btnRetryBrowse, btnCloseDrawer, btnPipExpand, btnPipMove, btnPipClose,
                btnWatchAsGuest, btnConfigOAuth, btnCancelDeviceAuth, btnSaveOAuthAndStart, btnCancelOAuthConfig);
        attachCircleIconFocusContrast(btnVoiceSearch);
        attachOsdButtonHintAndContrast(pillSongVideo, getString(R.string.player_pill_song_video));
        attachOsdButtonHintAndContrast(pillQueue, getString(R.string.player_pill_queue));
        attachOsdButtonHintAndContrast(pillLyrics, getString(R.string.player_pill_lyrics));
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
        attachOsdButtonHintAndContrast(pillSpeed, getString(R.string.player_pill_speed));
        attachOsdButtonHintAndContrast(pillCaptions, getString(R.string.player_pill_captions));
        attachOsdButtonHintAndContrast(pillSleepTimer, getString(R.string.player_pill_sleep_timer));
        attachOsdButtonHintAndContrast(pillStats, getString(R.string.player_pill_stats));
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

        railAccount.setOnClickListener(v -> openAccountOverlay());
        railSearch.setOnClickListener(v -> selectSection(NavigationStack.Section.SEARCH, true));
        railHome.setOnClickListener(v -> selectSection(NavigationStack.Section.HOME, true));
        railMusic.setOnClickListener(v -> selectSection(NavigationStack.Section.MUSIC, true));
        railSubscriptions.setOnClickListener(v -> selectSection(NavigationStack.Section.SUBSCRIPTIONS, true));
        railLibrary.setOnClickListener(v -> selectSection(NavigationStack.Section.LIBRARY, true));
        railNowPlaying.setOnClickListener(v -> expandMiniPlayerToFullscreen());
        railSettings.setOnClickListener(v -> selectSection(NavigationStack.Section.SETTINGS, true));

        railHome.requestFocus();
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
        int widthDp = expanded ? 224 : 76;
        ViewGroup.LayoutParams lp = navRail.getLayoutParams();
        lp.width = dpToPx(widthDp);
        navRail.setLayoutParams(lp);

        int vis = expanded ? View.VISIBLE : View.GONE;
        railBrandTitle.setVisibility(vis);
        railBrandBadge.setVisibility(vis);
        for (TextView label : railLabels) {
            label.setVisibility(vis);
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
        keyboardGrid.setLayoutManager(new GridLayoutManager(this, 7));
        keyboardGrid.setAdapter(keyboardAdapter);

        findViewById(R.id.btnKeySpace).setOnClickListener(v -> searchInput.append(" "));
        findViewById(R.id.btnKeyClear).setOnClickListener(v -> {
            searchInput.setText("");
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

    private void launchVoiceSearch() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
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
                });
            }

            @Override
            public void onVideoSizeChanged(int width, int height) {
            }

            @Override
            public void onPlayerError(@NonNull String message) {
                mainHandler.post(() -> {
                    playerLoadingSpinner.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this,
                            getString(R.string.player_error, message), Toast.LENGTH_LONG).show();
                });
            }

            @Override
            public void onMediaEnded() {
                mainHandler.post(() -> {
                    if (!settings.isAutoPlayNext()) {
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
        pillSongVideo.setOnClickListener(v -> toggleSongVideoMode());
        pillQueue.setOnClickListener(v -> openQueueDrawer());
        pillLyrics.setOnClickListener(v -> toggleLyricsPanel());
        pillQuality.setOnClickListener(v -> openQualityDrawer());
        pillSpeed.setOnClickListener(v -> openSpeedDrawer());
        pillCaptions.setOnClickListener(v -> openCaptionsDrawer());
        pillSleepTimer.setOnClickListener(v -> openSleepTimerDrawer());
        pillChapters.setOnClickListener(v -> openChaptersDrawer());
        pillSave.setOnClickListener(v -> openSavePlaylistDrawer());
        pillLike.setOnClickListener(v -> toggleLikeCurrentVideo());
        pillDislike.setOnClickListener(v -> dislikeCurrentVideo());
        pillComments.setOnClickListener(v -> openCommentsDrawer());
        pillPip.setOnClickListener(v -> enterMiniPlayerMode());
        pillStats.setOnClickListener(v -> openStatsDrawer());

        btnPipExpand.setOnClickListener(v -> expandMiniPlayerToFullscreen());
        btnPipMove.setOnClickListener(v -> cyclePipCorner());
        btnPipClose.setOnClickListener(v -> closePlayerCompletely());
        applyPipCorner(settings.getPipCorner());
    }

    private void setupBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (accountOverlay.getVisibility() == View.VISIBLE) {
                    closeAccountOverlay();
                    return;
                }
                if (playerRightDrawer.getVisibility() == View.VISIBLE) {
                    closeRightDrawer();
                    return;
                }
                if (playerOverlay.getVisibility() == View.VISIBLE) {
                    if (osdContainer.getVisibility() == View.VISIBLE) {
                        hideOsd();
                    } else if (settings.isBackEntersPip()) {
                        enterMiniPlayerMode();
                    } else {
                        closePlayerCompletely();
                    }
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
                finish();
            }
        });
    }

    private void selectSection(NavigationStack.Section section, boolean recordHistory) {
        if (recordHistory) {
            navigationStack.navigateTo(section);
        }
        applySectionUi(section, true);
    }

    private void applySectionUi(NavigationStack.Section section, boolean focusContent) {
        railSearch.setSelected(section == NavigationStack.Section.SEARCH);
        railHome.setSelected(section == NavigationStack.Section.HOME);
        railMusic.setSelected(section == NavigationStack.Section.MUSIC);
        railSubscriptions.setSelected(section == NavigationStack.Section.SUBSCRIPTIONS);
        railLibrary.setSelected(section == NavigationStack.Section.LIBRARY);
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
            case HOME:
                browseContainer.setVisibility(View.VISIBLE);
                chipsRecyclerView.setVisibility(View.VISIBLE);
                if (chipAdapter.getItemCount() == 0) {
                    chipAdapter.submitList(InnerTubeClient.defaultHomeChips(currentChipParams));
                }
                railHome.setNextFocusRightId(R.id.chipsRecyclerView);
                loadHomeFeed(currentChipParams);
                if (focusContent && chipsRecyclerView.getChildCount() > 0) {
                    chipsRecyclerView.requestFocus();
                }
                break;
            case MUSIC:
                browseContainer.setVisibility(View.VISIBLE);
                chipsRecyclerView.setVisibility(View.VISIBLE);
                chipAdapter.submitList(YouTubeMusicClient.defaultMoodChips(currentMusicMoodParams));
                railMusic.setNextFocusRightId(R.id.chipsRecyclerView);
                loadMusicHome(currentMusicMoodParams);
                if (focusContent && chipsRecyclerView.getChildCount() > 0) {
                    chipsRecyclerView.requestFocus();
                }
                break;
            case SUBSCRIPTIONS:
                browseContainer.setVisibility(View.VISIBLE);
                railSubscriptions.setNextFocusRightId(R.id.shelvesRecyclerView);
                loadSubscriptionsFeed();
                break;
            case LIBRARY:
                browseContainer.setVisibility(View.VISIBLE);
                railLibrary.setNextFocusRightId(R.id.shelvesRecyclerView);
                loadLibrary();
                break;
            case SETTINGS:
                settingsContainer.setVisibility(View.VISIBLE);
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
        executor.execute(() -> {
            try {
                String accessToken = getValidAccessToken();
                HomeFeedResult result = innerTubeClient.fetchHomeFeed(
                        accessToken, chipParams, locale.getLanguage(), locale.getCountry());
                List<ShelfSection> filtered = filterShelves(result.getShelves());
                mainHandler.post(() -> {
                    if (token != activeLoadToken || navigationStack.getCurrent() != NavigationStack.Section.HOME) {
                        return;
                    }
                    chipAdapter.submitList(result.getChips());
                    if (filtered.isEmpty()) {
                        showBrowseMessage(getString(R.string.error_loading_feed), true);
                    } else {
                        hideBrowseStatus();
                        shelfAdapter.submitList(filtered);
                    }
                });
            } catch (Exception e) {
                Log.e("PopTube", "loadHomeFeed failed", e);
                mainHandler.post(() -> {
                    if (token == activeLoadToken && navigationStack.getCurrent() == NavigationStack.Section.HOME) {
                        showBrowseMessage(getString(R.string.error_loading_feed), true);
                    }
                });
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
                HomeFeedResult result = musicClient.fetchMusicHome(
                        accessToken, moodParams, locale.getLanguage(), locale.getCountry());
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
                        accessToken, locale.getLanguage(), locale.getCountry());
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
            try {
                String accessToken = getValidAccessToken();
                HomeFeedResult remote = innerTubeClient.fetchAccountLibrary(
                        accessToken, locale.getLanguage(), locale.getCountry());
                combined.addAll(filterShelves(remote.getShelves()));
            } catch (Exception e) {
                Log.w("PopTube", "loadAccountLibrary remote failed", e);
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

    private void appendLocalLibraryShelves(List<ShelfSection> sections) {
        List<MediaItem> history = historyRepository.getWatchHistory();
        if (!history.isEmpty() && !hasShelfWithTitle(sections, getString(R.string.section_library_title))) {
            sections.add(new ShelfSection(getString(R.string.section_library_title), history));
        }
        List<MediaItem> liked = accountRepository.getLocalLikedVideos();
        if (!liked.isEmpty() && !hasShelfWithTitle(sections, getString(R.string.section_library_liked))) {
            sections.add(new ShelfSection(getString(R.string.section_library_liked), liked));
        }
        List<MediaItem> watchLater = accountRepository.getLocalWatchLater();
        if (!watchLater.isEmpty() && !hasShelfWithTitle(sections, getString(R.string.section_library_watch_later))) {
            sections.add(new ShelfSection(getString(R.string.section_library_watch_later), watchLater));
        }
    }

    private boolean hasShelfWithTitle(List<ShelfSection> sections, String title) {
        for (ShelfSection s : sections) {
            if (title.equalsIgnoreCase(s.getTitle())) {
                return true;
            }
        }
        return false;
    }

    private void refreshRecentSearches() {
        searchSuggestionsLabel.setText(R.string.search_recent_title);
        List<String> recent = historyRepository.getSearchHistory();
        List<CategoryChip> chips = new ArrayList<>();
        for (String q : recent) {
            chips.add(new CategoryChip(q, q, false));
        }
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
                    searchSuggestionsLabel.setText(R.string.search_suggestions_title);
                    List<CategoryChip> chips = new ArrayList<>();
                    for (String s : suggestions) {
                        chips.add(new CategoryChip(s, s, false));
                    }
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
        historyRepository.recordSearch(query);
        searchProgress.setVisibility(View.VISIBLE);
        Locale locale = Locale.getDefault();
        executor.execute(() -> {
            try {
                List<MediaItem> results = innerTubeClient.search(
                        query, locale.getLanguage(), locale.getCountry());
                if (results.isEmpty()) {
                    results = extractorService.searchVideos(query);
                }
                List<MediaItem> filtered = filterItems(results);
                mainHandler.post(() -> {
                    searchProgress.setVisibility(View.GONE);
                    searchResultAdapter.submitList(filtered);
                    if (filtered.isEmpty()) {
                        Toast.makeText(MainActivity.this,
                                getString(R.string.search_no_results, query), Toast.LENGTH_SHORT).show();
                    } else {
                        searchResultsRecycler.requestFocus();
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

    private void playMediaItem(MediaItem item) {
        if (item == null || item.getVideoId() == null || item.getVideoId().isEmpty()) {
            return;
        }
        boolean musicContext = item.isMusicItem()
                || navigationStack.getCurrent() == NavigationStack.Section.MUSIC
                || item.getMusicVideoType() == MediaItem.MusicVideoType.ATV
                || (item.getPlaylistId() != null && item.getPlaylistId().startsWith("RD"));
        boolean startSongMode = musicContext && settings.isPreferMusicSongMode();
        playMediaItemInternal(item, true, 0L, startSongMode);
    }

    private void playMediaItemInternal(MediaItem item, boolean initNewMix, long startPosMs, boolean songMode) {
        if (item == null || item.getVideoId() == null || item.getVideoId().isEmpty()) {
            return;
        }
        currentPlayingMedia = item;
        isMusicSongMode = songMode;
        historyRepository.recordWatch(item);

        isMiniPlayerActive = false;
        miniPlayerContainer.setVisibility(View.GONE);
        miniPlayerView.setPlayer(null);
        fullPlayerView.setPlayer(playerController.getExoPlayer());

        playerOverlay.setVisibility(View.VISIBLE);
        playerLoadingSpinner.setVisibility(View.VISIBLE);
        osdContainer.setVisibility(View.GONE);
        playerRightDrawer.setVisibility(View.GONE);
        screenOffOverlay.setVisibility(View.GONE);
        osdVideoTitle.setText(item.getTitle() != null ? item.getTitle() : "");
        osdChannelMeta.setText(item.getChannelName() != null ? item.getChannelName() : "");
        updateMusicStageVisuals(item);
        syncOverlayFocusContainment();
        playerOverlay.requestFocus();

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
                            locale.getCountry());
                    mainHandler.post(() -> {
                        if (currentPlayingMedia != null
                                && targetVideoId.equals(currentPlayingMedia.getVideoId())
                                && !mix.getTracks().isEmpty()) {
                            mixQueueManager.startMix(item, mix);
                            upNextAdapter.submitList(filterItems(mixQueueManager.getQueueSnapshot()));
                            updateMusicStageVisuals(item);
                        }
                    });
                } catch (Exception ignored) {
                }
            });
        }

        executor.execute(() -> {
            try {
                PlaybackInfo info = extractorService.extractPlaybackInfo(targetVideoId);
                mainHandler.post(() -> {
                    if (currentPlayingMedia == null || !targetVideoId.equals(currentPlayingMedia.getVideoId())) {
                        return;
                    }
                    playerLoadingSpinner.setVisibility(View.GONE);
                    boolean started = playerController.play(
                            info, settings, null, null, startPosMs, isMusicSongMode);
                    if (!started) {
                        Toast.makeText(MainActivity.this,
                                getString(R.string.player_error, "No compatible stream"), Toast.LENGTH_LONG).show();
                        return;
                    }
                    osdVideoTitle.setText(info.getTitle());
                    osdChannelMeta.setText(buildPlayerMeta(info));
                    if (mixQueueManager.getQueueSnapshot().isEmpty()) {
                        mixQueueManager.setSingleFallbackQueue(item, info.getRelatedItems());
                    }
                    upNextAdapter.submitList(filterItems(mixQueueManager.getQueueSnapshot()));
                    if (isLyricsVisible) {
                        loadLyricsForCurrentTrack(targetVideoId);
                    }
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    playerLoadingSpinner.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this,
                            getString(R.string.player_error, e.getMessage() != null ? e.getMessage() : ""),
                            Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void enterMiniPlayerMode() {
        playerRightDrawer.setVisibility(View.GONE);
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
        isMiniPlayerActive = false;
        miniPlayerContainer.setVisibility(View.GONE);
        railNowPlaying.setVisibility(View.GONE);
        miniPlayerView.setPlayer(null);
        playerOverlay.setVisibility(View.GONE);
        playerController.pause();
        syncOverlayFocusContainment();
        railHome.requestFocus();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (accountOverlay.getVisibility() == View.VISIBLE && event.getAction() == KeyEvent.ACTION_DOWN) {
            boolean handled = super.dispatchKeyEvent(event);
            View focus = getCurrentFocus();
            if (focus == null || !isDescendantOf(focus, accountOverlay)) {
                restoreActiveAccountPanelFocus();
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
                    closeRightDrawer();
                    return true;
                }
                return super.dispatchKeyEvent(event);
            }

            if (osdContainer.getVisibility() == View.GONE) {
                if (code == KeyEvent.KEYCODE_DPAD_CENTER
                        || code == KeyEvent.KEYCODE_ENTER
                        || code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
                    boolean nowPlaying = playerController.togglePlayPause();
                    if (settings.isSilentOkPause()) {
                        showSilentStatusPill(getString(
                                nowPlaying ? R.string.player_resumed_silent : R.string.player_paused_silent));
                    } else {
                        showOsd();
                    }
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_MEDIA_REWIND) {
                    int step = settings.getSeekStepSeconds();
                    playerController.seekBySeconds(-step);
                    showSilentStatusPill(getString(R.string.player_seek_backward, step));
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) {
                    int step = settings.getSeekStepSeconds();
                    playerController.seekBySeconds(step);
                    showSilentStatusPill(getString(R.string.player_seek_forward, step));
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN
                        || code == KeyEvent.KEYCODE_MENU) {
                    showOsd();
                    return true;
                }
            } else {
                resetOsdAutoHide();
                if (osdSeekBar.isFocused()
                        && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                    int delta = (code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1) * settings.getSeekStepSeconds();
                    playerController.seekBySeconds(delta);
                    updatePlayerProgressUi();
                    return true;
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private void showSilentStatusPill(String text) {
        silentStatusPill.setText(text);
        silentStatusPill.setVisibility(View.VISIBLE);
        mainHandler.removeCallbacks(hideSilentPillRunnable);
        mainHandler.postDelayed(hideSilentPillRunnable, 1200);
    }

    private void showOsd() {
        osdContainer.setVisibility(View.VISIBLE);
        syncOverlayFocusContainment();
        pillPlayPause.setImageResource(
                playerController.getExoPlayer().isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play);
        updatePlayerProgressUi();
        pillPlayPause.requestFocus();
        resetOsdAutoHide();
    }

    private void hideOsd() {
        mainHandler.removeCallbacks(hideOsdRunnable);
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

    private void updatePlayerProgressUi() {
        if (playerOverlay.getVisibility() != View.VISIBLE || isSeekingFromBar) {
            return;
        }
        long pos = Math.max(0L, playerController.getExoPlayer().getCurrentPosition());
        long dur = Math.max(0L, playerController.getExoPlayer().getDuration());
        String currentText = YouTubeExtractorService.formatDuration(pos / 1000L);
        osdTimeCurrent.setText(currentText.isEmpty() ? "0:00" : currentText);
        if (dur > 0) {
            String totalText = YouTubeExtractorService.formatDuration(dur / 1000L);
            osdTimeTotal.setText(totalText.isEmpty() ? "0:00" : totalText);
            int progress = (int) ((pos * 1000L) / dur);
            osdSeekBar.setProgress(Math.max(0, Math.min(1000, progress)));
        } else {
            osdSeekBar.setProgress(0);
        }
        if (isLyricsVisible && musicLyricsPanel.getVisibility() == View.VISIBLE && lyricsAdapter.getItemCount() > 0) {
            int lineIdx = lyricsAdapter.updateActivePosition(pos);
            if (lineIdx >= 0) {
                musicLyricsRecycler.smoothScrollToPosition(lineIdx);
            }
        }
    }

    private enum DrawerMode {
        QUALITY,
        SPEED,
        CAPTIONS,
        CHAPTERS,
        STATS,
        SAVE_PLAYLIST,
        COMMENTS,
        QUEUE,
        SLEEP_TIMER
    }

    private DrawerMode activeDrawerMode = DrawerMode.QUALITY;

    private void openQualityDrawer() {
        PlaybackInfo info = playerController.getCurrentPlaybackInfo();
        if (info == null) {
            return;
        }
        activeDrawerMode = DrawerMode.QUALITY;
        drawerTitle.setText(R.string.drawer_quality_title);
        drawerStatsBody.setVisibility(View.GONE);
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
        drawerStatsBody.setVisibility(View.GONE);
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
        activeDrawerMode = DrawerMode.CAPTIONS;
        drawerTitle.setText(R.string.drawer_captions_title);
        drawerStatsBody.setVisibility(View.GONE);
        drawerOptionsRecycler.setVisibility(View.VISIBLE);

        SubtitleTrack active = playerController.getCurrentSubtitle();
        List<DrawerOptionAdapter.OptionItem> options = new ArrayList<>();
        options.add(new DrawerOptionAdapter.OptionItem(getString(R.string.drawer_captions_off), active == null, null));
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
            drawerStatsBody.setVisibility(View.VISIBLE);
            drawerStatsBody.setText(R.string.drawer_chapters_empty);
            drawerOptionsRecycler.setVisibility(View.GONE);
        } else {
            drawerStatsBody.setVisibility(View.GONE);
            drawerOptionsRecycler.setVisibility(View.VISIBLE);
            List<DrawerOptionAdapter.OptionItem> options = new ArrayList<>();
            for (VideoChapter ch : info.getChapters()) {
                String label = YouTubeExtractorService.formatDuration(ch.getStartMs() / 1000L)
                        + "  ·  " + ch.getTitle();
                options.add(new DrawerOptionAdapter.OptionItem(label, false, ch));
            }
            drawerOptionAdapter.submitList(options);
        }
        openRightDrawer();
    }

    private void openStatsDrawer() {
        PlaybackInfo info = playerController.getCurrentPlaybackInfo();
        if (info == null) {
            return;
        }
        activeDrawerMode = DrawerMode.STATS;
        drawerTitle.setText(R.string.drawer_stats_title);
        drawerOptionsRecycler.setVisibility(View.GONE);
        drawerStatsBody.setVisibility(View.VISIBLE);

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

    private void openRightDrawer() {
        mainHandler.removeCallbacks(hideOsdRunnable);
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
        playerRightDrawer.setVisibility(View.GONE);
        syncOverlayFocusContainment();
        if (osdContainer.getVisibility() == View.VISIBLE) {
            pillQuality.requestFocus();
        } else {
            playerOverlay.requestFocus();
        }
        resetOsdAutoHide();
    }

    private void handleDrawerOptionClick(DrawerOptionAdapter.OptionItem item) {
        if (activeDrawerMode == DrawerMode.QUALITY) {
            if (item.payload instanceof StreamVariant) {
                playerController.switchQuality((StreamVariant) item.payload, settings);
            } else {
                PlaybackInfo info = playerController.getCurrentPlaybackInfo();
                if (info != null) {
                    long pos = playerController.getExoPlayer().getCurrentPosition();
                    playerController.play(info, settings, null, playerController.getCurrentSubtitle(), pos);
                }
            }
        } else if (activeDrawerMode == DrawerMode.SPEED && item.payload instanceof Float) {
            playerController.setSpeed((Float) item.payload);
        } else if (activeDrawerMode == DrawerMode.CAPTIONS) {
            SubtitleTrack track = item.payload instanceof SubtitleTrack ? (SubtitleTrack) item.payload : null;
            playerController.switchSubtitle(track, settings);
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
        } else if (activeDrawerMode == DrawerMode.COMMENTS) {
            return;
        } else if (activeDrawerMode == DrawerMode.QUEUE) {
            if ("shuffle".equals(item.payload)) {
                mixQueueManager.toggleShuffle();
                upNextAdapter.submitList(filterItems(mixQueueManager.getQueueSnapshot()));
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
                        null, plId, cont, locale.getLanguage(), locale.getCountry());
                mainHandler.post(() -> {
                    mixQueueManager.appendContinuationTracks(more.getTracks(), more.getContinuationToken());
                    upNextAdapter.submitList(filterItems(mixQueueManager.getQueueSnapshot()));
                });
            } catch (Exception e) {
                mixQueueManager.setFetchingContinuation(false);
            }
        });
    }

    private void updateMusicStageVisuals(MediaItem item) {
        boolean showStage = isMusicSongMode || isLyricsVisible;
        musicStageOverlay.setVisibility(showStage ? View.VISIBLE : View.GONE);
        musicLyricsPanel.setVisibility(isLyricsVisible ? View.VISIBLE : View.GONE);
        pillSongVideo.setImageResource(isMusicSongMode ? R.drawable.ic_music : R.drawable.ic_song_video);

        String modeLabel = isMusicSongMode ? getString(R.string.player_mode_song) : getString(R.string.player_mode_video);
        String plId = mixQueueManager.getActivePlaylistId();
        if (plId != null && !plId.isEmpty()) {
            musicStageModeBadge.setText(getString(R.string.music_mix_badge) + " · " + modeLabel);
        } else {
            musicStageModeBadge.setText(modeLabel);
        }

        if (showStage && item != null && item.getThumbnailUrl() != null && !item.getThumbnailUrl().isEmpty()) {
            Glide.with(this).load(item.getThumbnailUrl()).centerCrop().into(musicBackdropArt);
            Glide.with(this).load(item.getThumbnailUrl()).centerCrop().into(musicStageCover);
        }
    }

    private void toggleSongVideoMode() {
        if (currentPlayingMedia == null) {
            return;
        }
        final boolean targetSongMode = !isMusicSongMode;
        final long resumePos = Math.max(0L, playerController.getExoPlayer().getCurrentPosition());
        String label = getString(targetSongMode ? R.string.player_mode_song : R.string.player_mode_video);
        Toast.makeText(this, getString(R.string.music_switching_mode, label), Toast.LENGTH_SHORT).show();

        final MediaItem snapshot = currentPlayingMedia;
        Locale locale = Locale.getDefault();
        executor.execute(() -> {
            SongVideoPair pair = musicClient.resolveSongVideoPair(
                    snapshot, locale.getLanguage(), locale.getCountry());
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

    private void toggleLyricsPanel() {
        isLyricsVisible = !isLyricsVisible;
        if (currentPlayingMedia != null) {
            updateMusicStageVisuals(currentPlayingMedia);
            if (isLyricsVisible) {
                loadLyricsForCurrentTrack(currentPlayingMedia.getVideoId());
            }
        }
        resetOsdAutoHide();
    }

    private void loadLyricsForCurrentTrack(String videoId) {
        if (videoId == null || videoId.isEmpty()) {
            return;
        }
        musicLyricsEmpty.setVisibility(View.VISIBLE);
        musicLyricsEmpty.setText(R.string.loading_feed);
        musicLyricsRecycler.setVisibility(View.GONE);
        Locale locale = Locale.getDefault();
        executor.execute(() -> {
            List<LyricLine> lines = musicClient.fetchLyrics(videoId, locale.getLanguage(), locale.getCountry());
            mainHandler.post(() -> {
                if (currentPlayingMedia == null || !videoId.equals(currentPlayingMedia.getVideoId())) {
                    return;
                }
                if (lines.isEmpty()) {
                    musicLyricsEmpty.setVisibility(View.VISIBLE);
                    musicLyricsEmpty.setText(R.string.music_lyrics_empty);
                    musicLyricsRecycler.setVisibility(View.GONE);
                } else {
                    musicLyricsEmpty.setVisibility(View.GONE);
                    musicLyricsRecycler.setVisibility(View.VISIBLE);
                    lyricsAdapter.submitList(lines);
                }
            });
        });
    }

    private void openQueueDrawer() {
        activeDrawerMode = DrawerMode.QUEUE;
        drawerTitle.setText(R.string.drawer_queue_title);
        drawerStatsBody.setVisibility(View.GONE);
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
        drawerStatsBody.setVisibility(View.GONE);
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
        Toast.makeText(this, likedNow ? R.string.player_liked_toast : R.string.player_unliked_toast,
                Toast.LENGTH_SHORT).show();
        executor.execute(() -> {
            String token = getValidAccessToken();
            if (token != null) {
                innerTubeClient.rateVideo(token, target.getVideoId(), likedNow ? "LIKE" : "INDIFFERENT");
            }
        });
        resetOsdAutoHide();
    }

    private void dislikeCurrentVideo() {
        PlaybackInfo info = playerController.getCurrentPlaybackInfo();
        String videoId = currentPlayingMedia != null ? currentPlayingMedia.getVideoId()
                : (info != null ? info.getVideoId() : null);
        if (videoId == null) {
            return;
        }
        Toast.makeText(this, R.string.player_disliked_toast, Toast.LENGTH_SHORT).show();
        executor.execute(() -> {
            String token = getValidAccessToken();
            if (token != null) {
                innerTubeClient.rateVideo(token, videoId, "DISLIKE");
            }
        });
        resetOsdAutoHide();
    }

    private void openSavePlaylistDrawer() {
        if (currentPlayingMedia == null && playerController.getCurrentPlaybackInfo() == null) {
            return;
        }
        activeDrawerMode = DrawerMode.SAVE_PLAYLIST;
        drawerTitle.setText(R.string.drawer_save_title);
        drawerStatsBody.setVisibility(View.GONE);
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

    private void openCommentsDrawer() {
        PlaybackInfo info = playerController.getCurrentPlaybackInfo();
        String videoId = info != null ? info.getVideoId()
                : (currentPlayingMedia != null ? currentPlayingMedia.getVideoId() : null);
        if (videoId == null) {
            return;
        }
        activeDrawerMode = DrawerMode.COMMENTS;
        drawerTitle.setText(R.string.drawer_comments_title);
        drawerOptionsRecycler.setVisibility(View.GONE);
        drawerStatsBody.setVisibility(View.VISIBLE);
        drawerStatsBody.setText(R.string.loading_feed);
        openRightDrawer();

        Locale locale = Locale.getDefault();
        executor.execute(() -> {
            List<VideoComment> comments = innerTubeClient.fetchVideoComments(
                    videoId, locale.getLanguage(), locale.getCountry());
            mainHandler.post(() -> {
                if (activeDrawerMode != DrawerMode.COMMENTS
                        || playerRightDrawer.getVisibility() != View.VISIBLE) {
                    return;
                }
                if (comments.isEmpty()) {
                    drawerOptionsRecycler.setVisibility(View.GONE);
                    drawerStatsBody.setVisibility(View.VISIBLE);
                    drawerStatsBody.setText(R.string.drawer_comments_empty);
                } else {
                    drawerStatsBody.setVisibility(View.GONE);
                    drawerOptionsRecycler.setVisibility(View.VISIBLE);
                    List<DrawerOptionAdapter.OptionItem> rows = new ArrayList<>();
                    for (VideoComment c : comments) {
                        String header = c.getAuthorName() != null ? c.getAuthorName() : "";
                        if (c.getPublishedText() != null && !c.getPublishedText().isEmpty()) {
                            header += " · " + c.getPublishedText();
                        }
                        if (c.getLikeCountText() != null && !c.getLikeCountText().isEmpty()) {
                            header += " · " + c.getLikeCountText();
                        }
                        rows.add(new DrawerOptionAdapter.OptionItem(header + "\n" + c.getText(), false, c));
                    }
                    drawerOptionAdapter.submitList(rows);
                }
            });
        });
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
            labelAccount.setText(R.string.account_guest_active);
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

    private List<SettingCategoryAdapter.CategoryItem> buildSettingCategories() {
        return Arrays.asList(
                new SettingCategoryAdapter.CategoryItem(
                        "controls", getString(R.string.settings_cat_controls), "controls".equals(activeSettingsCategory)),
                new SettingCategoryAdapter.CategoryItem(
                        "video", getString(R.string.settings_cat_video), "video".equals(activeSettingsCategory)),
                new SettingCategoryAdapter.CategoryItem(
                        "player", getString(R.string.settings_cat_player), "player".equals(activeSettingsCategory)),
                new SettingCategoryAdapter.CategoryItem(
                        "interface", getString(R.string.settings_cat_interface), "interface".equals(activeSettingsCategory))
        );
    }

    private void refreshSettingsRows() {
        String on = getString(R.string.state_on);
        String off = getString(R.string.state_off);
        List<SettingsAdapter.SettingRow> rows = new ArrayList<>();
        switch (activeSettingsCategory) {
            case "controls":
                rows.add(new SettingsAdapter.SettingRow(
                        "silent_ok",
                        getString(R.string.setting_silent_ok_title),
                        getString(R.string.setting_silent_ok_desc),
                        settings.isSilentOkPause() ? on : off
                ));
                rows.add(new SettingsAdapter.SettingRow(
                        "seek_step",
                        getString(R.string.setting_seek_step_title),
                        "",
                        getString(R.string.setting_seek_step_value, settings.getSeekStepSeconds())
                ));
                break;
            case "video":
                rows.add(new SettingsAdapter.SettingRow(
                        "max_quality",
                        getString(R.string.setting_max_quality_title),
                        "",
                        settings.getPreferredMaxHeight() + "p"
                ));
                rows.add(new SettingsAdapter.SettingRow(
                        "codec",
                        getString(R.string.setting_codec_title),
                        "",
                        PlayerSettings.CODEC_AUTO.equals(settings.getPreferredCodec())
                                ? getString(R.string.setting_codec_auto)
                                : settings.getPreferredCodec().toUpperCase(Locale.ROOT)
                ));
                rows.add(new SettingsAdapter.SettingRow(
                        "speed",
                        getString(R.string.setting_speed_title),
                        "",
                        settings.getDefaultSpeed() + "x"
                ));
                break;
            case "player":
                rows.add(new SettingsAdapter.SettingRow(
                        "autoplay",
                        getString(R.string.setting_autoplay_title),
                        getString(R.string.setting_autoplay_desc),
                        settings.isAutoPlayNext() ? on : off
                ));
                rows.add(new SettingsAdapter.SettingRow(
                        "back_pip",
                        getString(R.string.setting_back_pip_title),
                        getString(R.string.setting_back_pip_desc),
                        settings.isBackEntersPip() ? on : off
                ));
                rows.add(new SettingsAdapter.SettingRow(
                        "pip_corner",
                        getString(R.string.setting_pip_corner_title),
                        "",
                        getPipCornerLabel(settings.getPipCorner())
                ));
                rows.add(new SettingsAdapter.SettingRow(
                        "music_default",
                        getString(R.string.setting_music_default_title),
                        getString(R.string.setting_music_default_desc),
                        getString(settings.isPreferMusicSongMode()
                                ? R.string.player_mode_song : R.string.player_mode_video)
                ));
                break;
            case "interface":
                rows.add(new SettingsAdapter.SettingRow(
                        "hide_shorts",
                        getString(R.string.setting_hide_shorts_title),
                        getString(R.string.setting_hide_shorts_desc),
                        settings.isHideShorts() ? on : off
                ));
                break;
        }
        settingsAdapter.submitList(rows);
    }

    private String getPipCornerLabel(int corner) {
        switch (corner) {
            case PlayerSettings.PIP_BOTTOM_LEFT:
                return getString(R.string.pip_corner_bottom_left);
            case PlayerSettings.PIP_TOP_LEFT:
                return getString(R.string.pip_corner_top_left);
            case PlayerSettings.PIP_TOP_RIGHT:
                return getString(R.string.pip_corner_top_right);
            case PlayerSettings.PIP_BOTTOM_RIGHT:
            default:
                return getString(R.string.pip_corner_bottom_right);
        }
    }

    private void handleSettingRowClick(SettingsAdapter.SettingRow row) {
        switch (row.id) {
            case "silent_ok":
                settings.setSilentOkPause(!settings.isSilentOkPause());
                break;
            case "seek_step": {
                int[] steps = {5, 10, 15, 30};
                settings.setSeekStepSeconds(nextIntInCycle(steps, settings.getSeekStepSeconds()));
                break;
            }
            case "max_quality": {
                int[] heights = {2160, 1440, 1080, 720};
                settings.setPreferredMaxHeight(nextIntInCycle(heights, settings.getPreferredMaxHeight()));
                break;
            }
            case "codec": {
                String[] codecs = {
                        PlayerSettings.CODEC_AUTO,
                        PlayerSettings.CODEC_AV1,
                        PlayerSettings.CODEC_VP9,
                        PlayerSettings.CODEC_H264
                };
                int idx = Arrays.asList(codecs).indexOf(settings.getPreferredCodec());
                settings.setPreferredCodec(codecs[(idx + 1) % codecs.length]);
                break;
            }
            case "speed": {
                float[] speeds = {0.75f, 1.0f, 1.25f, 1.5f, 2.0f};
                int nextIdx = 0;
                for (int i = 0; i < speeds.length; i++) {
                    if (Math.abs(speeds[i] - settings.getDefaultSpeed()) < 0.01f) {
                        nextIdx = (i + 1) % speeds.length;
                        break;
                    }
                }
                settings.setDefaultSpeed(speeds[nextIdx]);
                break;
            }
            case "hide_shorts":
                settings.setHideShorts(!settings.isHideShorts());
                break;
            case "autoplay":
                settings.setAutoPlayNext(!settings.isAutoPlayNext());
                break;
            case "back_pip":
                settings.setBackEntersPip(!settings.isBackEntersPip());
                break;
            case "pip_corner":
                settings.setPipCorner(settings.getPipCorner() + 1);
                applyPipCorner(settings.getPipCorner());
                break;
            case "music_default":
                settings.setPreferMusicSongMode(!settings.isPreferMusicSongMode());
                break;
        }
        settingsRepository.save(settings);
        refreshSettingsRows();
    }

    private static int nextIntInCycle(int[] values, int current) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == current) {
                return values[(i + 1) % values.length];
            }
        }
        return values[0];
    }

    private List<ShelfSection> filterShelves(List<ShelfSection> raw) {
        if (!settings.isHideShorts() || raw == null) {
            return raw == null ? new ArrayList<>() : raw;
        }
        List<ShelfSection> out = new ArrayList<>();
        for (ShelfSection s : raw) {
            List<MediaItem> filtered = filterItems(s.getItems());
            if (!filtered.isEmpty()) {
                ShelfSection copy = new ShelfSection(s.getTitle(), filtered);
                copy.setSquareCards(s.isSquareCards());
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
        boolean playerOpen = playerOverlay.getVisibility() == View.VISIBLE;
        boolean drawerOpen = playerRightDrawer.getVisibility() == View.VISIBLE;
        boolean osdOpen = osdContainer.getVisibility() == View.VISIBLE;

        mainShell.setDescendantFocusability(
                (acctOpen || playerOpen) ? ViewGroup.FOCUS_BLOCK_DESCENDANTS : ViewGroup.FOCUS_AFTER_DESCENDANTS);
        miniPlayerContainer.setDescendantFocusability(
                (acctOpen || playerOpen) ? ViewGroup.FOCUS_BLOCK_DESCENDANTS : ViewGroup.FOCUS_AFTER_DESCENDANTS);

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
        shelvesRecyclerView.setVisibility(View.GONE);
        shelfAdapter.submitList(new ArrayList<>());
        browseStatusContainer.setVisibility(View.GONE);
        browseSkeletonView.setVisibility(View.VISIBLE);
        btnRetryBrowse.setVisibility(View.GONE);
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
        if (showRetry) {
            chipsRecyclerView.setNextFocusDownId(R.id.btnRetryBrowse);
            chipAdapter.setNavigationTargets(chipsRecyclerView, R.id.chipsRecyclerView, R.id.btnRetryBrowse);
            btnRetryBrowse.setNextFocusUpId(R.id.chipsRecyclerView);
        }
    }

    private void hideBrowseStatus() {
        browseSkeletonView.setVisibility(View.GONE);
        browseStatusContainer.setVisibility(View.GONE);
        shelvesRecyclerView.setVisibility(View.VISIBLE);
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
            btn.setColorFilter(ContextCompat.getColor(
                    this, hasFocus ? R.color.yt_chip_selected_text : R.color.yt_text_primary));
            if (osdActionHint != null) {
                if (hasFocus) {
                    osdActionHint.setText(label);
                    osdActionHint.setVisibility(View.VISIBLE);
                } else {
                    mainHandler.post(() -> {
                        if (getCurrentFocus() == null || !isOsdActionButton(getCurrentFocus())) {
                            osdActionHint.setVisibility(View.INVISIBLE);
                        }
                    });
                }
            }
        });
    }

    private boolean isOsdActionButton(View v) {
        return v == pillSongVideo || v == pillQueue || v == pillLyrics
                || v == pillPip || v == pillChapters || v == pillSave
                || v == pillPrev || v == pillPlayPause || v == pillNext
                || v == pillLike || v == pillDislike || v == pillComments
                || v == pillQuality || v == pillSpeed || v == pillCaptions
                || v == pillSleepTimer || v == pillStats;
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

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        executor.shutdownNow();
        if (playerController != null) {
            playerController.release();
        }
        super.onDestroy();
    }
}
