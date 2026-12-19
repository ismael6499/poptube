package com.nitsutech.poptube.ui.coordinator;

import android.content.Context;

import androidx.annotation.NonNull;

import com.nitsutech.poptube.R;
import com.nitsutech.poptube.model.PlayerSettings;
import com.nitsutech.poptube.ui.adapter.SettingCategoryAdapter;
import com.nitsutech.poptube.ui.adapter.SettingsAdapter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Encapsulates categorized TV Settings construction and click handling outside MainActivity.
 */
public class SettingsCoordinator {

    public interface HostActions {
        void onPipCornerChanged();
        void onSubtitlesStyleChanged();
        void onLinkTvCodeRequested();
        void onHomeCleanupToggled();
        void onPlayerButtonsChanged();
        void onUiScaleChanged();
        void onBufferPresetChanged();
        void onContentCountryPickerRequested();
        void onCommentApiKeyRequested(String provider);
    }

    private static final int MODE_CHANGE_ZONE = 0;
    private static final int MODE_MOVE_UP = 1;
    private static final int MODE_MOVE_DOWN = 2;

    private final Context context;
    private String activeCategory = "controls";
    private int buttonEditMode = MODE_CHANGE_ZONE;

    public SettingsCoordinator(@NonNull Context context) {
        this.context = context;
    }

    public String getActiveCategory() {
        return activeCategory;
    }

    public void setActiveCategory(String category) {
        this.activeCategory = category;
    }

    public List<SettingCategoryAdapter.CategoryItem> buildCategories() {
        return Arrays.asList(
                new SettingCategoryAdapter.CategoryItem(
                        "controls", context.getString(R.string.settings_cat_controls),
                        "controls".equals(activeCategory)),
                new SettingCategoryAdapter.CategoryItem(
                        "video", context.getString(R.string.settings_cat_video),
                        "video".equals(activeCategory)),
                new SettingCategoryAdapter.CategoryItem(
                        "player", context.getString(R.string.settings_cat_player),
                        "player".equals(activeCategory)),
                new SettingCategoryAdapter.CategoryItem(
                        "player_buttons", context.getString(R.string.settings_cat_player_buttons),
                        "player_buttons".equals(activeCategory)),
                new SettingCategoryAdapter.CategoryItem(
                        "context_menu", context.getString(R.string.settings_cat_context_menu),
                        "context_menu".equals(activeCategory)),
                new SettingCategoryAdapter.CategoryItem(
                        "sponsorblock", context.getString(R.string.settings_cat_sponsorblock),
                        "sponsorblock".equals(activeCategory)),
                new SettingCategoryAdapter.CategoryItem(
                        "subtitles", context.getString(R.string.settings_cat_subtitles),
                        "subtitles".equals(activeCategory)),
                new SettingCategoryAdapter.CategoryItem(
                        "casting", context.getString(R.string.settings_cat_casting),
                        "casting".equals(activeCategory)),
                new SettingCategoryAdapter.CategoryItem(
                        "interface", context.getString(R.string.settings_cat_interface),
                        "interface".equals(activeCategory))
        );
    }

    public List<SettingsAdapter.SettingRow> buildRows(@NonNull PlayerSettings settings, String pairingCode) {
        String on = context.getString(R.string.state_on);
        String off = context.getString(R.string.state_off);
        List<SettingsAdapter.SettingRow> rows = new ArrayList<>();

        switch (activeCategory) {
            case "controls":
                rows.add(new SettingsAdapter.SettingRow(
                        "silent_ok",
                        context.getString(R.string.setting_silent_ok_title),
                        context.getString(R.string.setting_silent_ok_desc),
                        settings.isSilentOkPause() ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "ok_status_pill",
                        context.getString(R.string.setting_ok_status_pill_title),
                        context.getString(R.string.setting_ok_status_pill_desc),
                        settings.isShowOkStatusPill() ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "seek_step",
                        context.getString(R.string.setting_seek_step_title),
                        "",
                        context.getString(R.string.setting_seek_step_value, settings.getSeekStepSeconds())));
                rows.add(new SettingsAdapter.SettingRow(
                        "seek_preview_confirm",
                        context.getString(R.string.setting_seek_preview_title),
                        context.getString(R.string.setting_seek_preview_desc),
                        settings.isSeekPreviewConfirmEnabled() ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "seek_remap",
                        context.getString(R.string.setting_seek_remap_title),
                        context.getString(R.string.setting_seek_remap_desc),
                        context.getString(settings.getSeekBackKeyAction() == 0
                                ? R.string.setting_seek_remap_step : R.string.setting_seek_remap_prev)));
                rows.add(new SettingsAdapter.SettingRow(
                        "confirm_exit_back",
                        context.getString(R.string.setting_confirm_exit_back_title),
                        context.getString(R.string.setting_confirm_exit_back_desc),
                        settings.isConfirmExitOnBack() ? on : off));
                break;

            case "video":
                rows.add(new SettingsAdapter.SettingRow(
                        "max_quality",
                        context.getString(R.string.setting_max_quality_title),
                        "",
                        settings.getPreferredMaxHeight() + "p"));
                rows.add(new SettingsAdapter.SettingRow(
                        "remember_quality",
                        context.getString(R.string.setting_remember_quality_title),
                        context.getString(R.string.setting_remember_quality_desc),
                        settings.isRememberQualityFromPlayer() ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "codec",
                        context.getString(R.string.setting_codec_title),
                        "",
                        PlayerSettings.CODEC_AUTO.equals(settings.getPreferredCodec())
                                ? context.getString(R.string.setting_codec_auto)
                                : settings.getPreferredCodec().toUpperCase(Locale.ROOT)));
                rows.add(new SettingsAdapter.SettingRow(
                        "decoder_mode",
                        context.getString(R.string.setting_decoder_title),
                        context.getString(R.string.setting_decoder_desc),
                        getDecoderLabel(settings.getDecoderMode())));
                rows.add(new SettingsAdapter.SettingRow(
                        "buffer_size",
                        context.getString(R.string.setting_buffer_title),
                        context.getString(R.string.setting_buffer_desc),
                        getBufferLabel(settings.getVideoBufferPreset())));
                rows.add(new SettingsAdapter.SettingRow(
                        "speed",
                        context.getString(R.string.setting_speed_title),
                        "",
                        settings.getDefaultSpeed() + "x"));
                rows.add(new SettingsAdapter.SettingRow(
                        "audio_lang",
                        context.getString(R.string.setting_audio_lang_title),
                        context.getString(R.string.setting_audio_lang_desc),
                        getAudioLangLabel(settings.getPreferredAudioLanguage())));
                rows.add(new SettingsAdapter.SettingRow(
                        "afr",
                        context.getString(R.string.setting_afr_title),
                        context.getString(R.string.setting_afr_desc),
                        settings.isAfrEnabled() ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "ryd",
                        context.getString(R.string.setting_ryd_title),
                        context.getString(R.string.setting_ryd_desc),
                        settings.isReturnDislikeEnabled() ? on : off));
                break;

            case "player":
                rows.add(new SettingsAdapter.SettingRow(
                        "autoplay",
                        context.getString(R.string.setting_autoplay_title),
                        context.getString(R.string.setting_autoplay_desc),
                        settings.isAutoPlayNext() ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "home_row_auto_queue",
                        context.getString(R.string.setting_home_row_auto_queue_title),
                        context.getString(R.string.setting_home_row_auto_queue_desc),
                        settings.isHomeRowAutoLoadQueue() ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "autoplay_row",
                        context.getString(R.string.setting_autoplay_row_title),
                        context.getString(R.string.setting_autoplay_row_desc),
                        settings.isAutoplayEnabledForSource(PlayerSettings.AUTOPLAY_SRC_ROW) ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "autoplay_row_mix",
                        context.getString(R.string.setting_autoplay_source_title,
                                context.getString(R.string.autoplay_src_row_mix)),
                        "",
                        settings.isAutoplayEnabledForSource(PlayerSettings.AUTOPLAY_SRC_ROW_MIX) ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "autoplay_music",
                        context.getString(R.string.setting_autoplay_source_title,
                                context.getString(R.string.autoplay_src_music)),
                        "",
                        settings.isAutoplayEnabledForSource(PlayerSettings.AUTOPLAY_SRC_MUSIC) ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "autoplay_mix",
                        context.getString(R.string.setting_autoplay_source_title,
                                context.getString(R.string.autoplay_src_mix)),
                        "",
                        settings.isAutoplayEnabledForSource(PlayerSettings.AUTOPLAY_SRC_MIX) ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "autoplay_playlist",
                        context.getString(R.string.setting_autoplay_source_title,
                                context.getString(R.string.autoplay_src_playlist)),
                        "",
                        settings.isAutoplayEnabledForSource(PlayerSettings.AUTOPLAY_SRC_PLAYLIST) ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "autoplay_watch_later",
                        context.getString(R.string.setting_autoplay_source_title,
                                context.getString(R.string.autoplay_src_watch_later)),
                        "",
                        settings.isAutoplayEnabledForSource(PlayerSettings.AUTOPLAY_SRC_WATCH_LATER) ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "autoplay_queue",
                        context.getString(R.string.setting_autoplay_source_title,
                                context.getString(R.string.autoplay_src_queue)),
                        "",
                        settings.isAutoplayEnabledForSource(PlayerSettings.AUTOPLAY_SRC_QUEUE) ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "autoplay_single",
                        context.getString(R.string.setting_autoplay_source_title,
                                context.getString(R.string.autoplay_src_single)),
                        "",
                        settings.isAutoplayEnabledForSource(PlayerSettings.AUTOPLAY_SRC_SINGLE) ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "back_pip",
                        context.getString(R.string.setting_back_pip_title),
                        context.getString(R.string.setting_back_pip_desc),
                        settings.isBackEntersPip() ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "pip_corner",
                        context.getString(R.string.setting_pip_corner_title),
                        "",
                        getPipCornerLabel(settings.getPipCorner())));
                rows.add(new SettingsAdapter.SettingRow(
                        "music_default",
                        context.getString(R.string.setting_music_default_title),
                        context.getString(R.string.setting_music_default_desc),
                        context.getString(settings.isPreferMusicSongMode()
                                ? R.string.player_mode_song : R.string.player_mode_video)));
                rows.add(new SettingsAdapter.SettingRow(
                        "music_prompt",
                        context.getString(R.string.setting_music_prompt_title),
                        context.getString(R.string.setting_music_prompt_desc),
                        settings.isMusicModePromptEnabled() ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "osd_related_layout",
                        context.getString(R.string.setting_related_layout_title),
                        context.getString(R.string.setting_related_layout_desc),
                        context.getString(settings.isOsdShelvesGridMode()
                                ? R.string.layout_grid : R.string.layout_shelves)));
                rows.add(new SettingsAdapter.SettingRow(
                        "osd_timeout",
                        context.getString(R.string.setting_osd_timeout_title),
                        "",
                        getOsdTimeoutLabel(settings.getOsdAutoHideMs())));
                break;

            case "player_buttons":
                rows.add(new SettingsAdapter.SettingRow(
                        "btn_osd_size",
                        context.getString(R.string.pbtn_size_title),
                        "",
                        getScaleLabel(settings.getOsdButtonScale())));
                rows.add(new SettingsAdapter.SettingRow(
                        "btn_reset_layout",
                        context.getString(R.string.pbtn_reset_title),
                        context.getString(R.string.pbtn_reset_desc),
                        ""));
                appendOrderedButtonRows(rows, settings, settings.getOsdLeftButtons(), PlayerSettings.ZONE_LEFT);
                appendOrderedButtonRows(rows, settings, settings.getOsdRightButtons(), PlayerSettings.ZONE_RIGHT);
                appendOrderedButtonRows(rows, settings, settings.getOsdHiddenButtons(), PlayerSettings.ZONE_HIDDEN);
                break;

            case "context_menu": {
                rows.add(new SettingsAdapter.SettingRow(
                        "ctx_reset_defaults",
                        context.getString(R.string.ctx_setting_reset_title),
                        context.getString(R.string.ctx_setting_reset_desc),
                        ""));
                List<String> order = settings.getContextMenuOrder();
                int size = order.size();
                for (int i = 0; i < size; i++) {
                    String actionId = order.get(i);
                    boolean visible = settings.isContextMenuActionVisible(actionId);
                    String value = visible
                            ? context.getString(R.string.ctx_action_pos, i + 1)
                            : context.getString(R.string.ctx_action_hidden);
                    boolean canUp = i > 0;
                    boolean canDown = i < size - 1;
                    rows.add(SettingsAdapter.SettingRow.playerButton(
                            "ctx_action_" + actionId,
                            getContextActionTitle(actionId),
                            value,
                            visible ? PlayerSettings.ZONE_LEFT : PlayerSettings.ZONE_HIDDEN,
                            visible,
                            canUp,
                            canDown));
                }
                break;
            }

            case "sponsorblock":
                for (String cat : PlayerSettings.SPONSOR_CATEGORIES) {
                    rows.add(new SettingsAdapter.SettingRow(
                            "sb_" + cat,
                            getSponsorCategoryTitle(cat),
                            context.getString(R.string.sb_setting_desc),
                            getSponsorActionLabel(settings.getSponsorAction(cat))));
                }
                break;

            case "subtitles":
                rows.add(new SettingsAdapter.SettingRow(
                        "sub_primary_lang",
                        context.getString(R.string.setting_sub_primary_lang_title),
                        context.getString(R.string.setting_sub_primary_lang_desc),
                        getDualSubLangLabel(settings.getPrimarySubtitleLanguage())));
                rows.add(new SettingsAdapter.SettingRow(
                        "sub_secondary_toggle",
                        context.getString(R.string.setting_sub_secondary_toggle_title),
                        context.getString(R.string.setting_sub_secondary_toggle_desc),
                        settings.isSecondarySubtitlesEnabled() ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "sub_secondary_lang",
                        context.getString(R.string.setting_sub_secondary_lang_title),
                        context.getString(R.string.setting_sub_secondary_lang_desc),
                        getDualSubLangLabel(settings.getSecondarySubtitleLanguage())));
                rows.add(new SettingsAdapter.SettingRow(
                        "sub_auto_translate",
                        context.getString(R.string.setting_sub_translate_title),
                        context.getString(R.string.setting_sub_translate_desc),
                        getSubTranslateLabel(settings.getSubtitleAutoTranslateLang())));
                rows.add(new SettingsAdapter.SettingRow(
                        "sub_size",
                        context.getString(R.string.setting_sub_size_title),
                        "",
                        Math.round(settings.getSubtitleFontSizeSp()) + " sp"));
                rows.add(new SettingsAdapter.SettingRow(
                        "sub_bottom",
                        context.getString(R.string.setting_sub_bottom_title),
                        "",
                        Math.round(settings.getSubtitleBottomPaddingFraction() * 100f) + "%"));
                rows.add(new SettingsAdapter.SettingRow(
                        "sub_text_color",
                        context.getString(R.string.setting_sub_text_color_title),
                        "",
                        getSubColorLabel(settings.getSubtitleTextColor())));
                rows.add(new SettingsAdapter.SettingRow(
                        "sub_text_alpha",
                        context.getString(R.string.setting_sub_text_alpha_title),
                        "",
                        Math.round((settings.getSubtitleTextAlpha() / 255f) * 100f) + "%"));
                rows.add(new SettingsAdapter.SettingRow(
                        "sub_bg_color",
                        context.getString(R.string.setting_sub_bg_color_title),
                        "",
                        getSubColorLabel(settings.getSubtitleBgColor())));
                rows.add(new SettingsAdapter.SettingRow(
                        "sub_bg",
                        context.getString(R.string.setting_sub_bg_title),
                        "",
                        Math.round((settings.getSubtitleBgAlpha() / 255f) * 100f) + "%"));
                rows.add(new SettingsAdapter.SettingRow(
                        "sub_edge_style",
                        context.getString(R.string.setting_sub_edge_style_title),
                        "",
                        getSubEdgeStyleLabel(settings.getSubtitleEdgeStyle())));
                rows.add(new SettingsAdapter.SettingRow(
                        "sub_edge_color",
                        context.getString(R.string.setting_sub_edge_color_title),
                        "",
                        getSubColorLabel(settings.getSubtitleEdgeColor())));
                rows.add(new SettingsAdapter.SettingRow(
                        "sub_font",
                        context.getString(R.string.setting_sub_font_title),
                        "",
                        getSubFontLabel(settings.getSubtitleFontFamily())));
                break;

            case "casting":
                rows.add(new SettingsAdapter.SettingRow(
                        "lounge_toggle",
                        context.getString(R.string.setting_lounge_title),
                        context.getString(R.string.setting_lounge_desc),
                        settings.isLoungeCastEnabled() ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "lounge_code",
                        context.getString(R.string.setting_lounge_code_title),
                        context.getString(R.string.setting_lounge_code_desc),
                        pairingCode == null || pairingCode.isEmpty()
                                ? context.getString(R.string.setting_lounge_generate)
                                : pairingCode));
                break;

            case "interface":
                rows.add(new SettingsAdapter.SettingRow(
                        "content_country",
                        context.getString(R.string.setting_content_country_title),
                        context.getString(R.string.setting_content_country_desc),
                        formatCountryLabel(context, settings.getContentCountryCode())));
                rows.add(new SettingsAdapter.SettingRow(
                        "hide_shorts",
                        context.getString(R.string.setting_hide_shorts_title),
                        context.getString(R.string.setting_hide_shorts_desc),
                        settings.isHideShorts() ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "hide_mixes",
                        context.getString(R.string.setting_hide_mixes_title),
                        context.getString(R.string.setting_hide_mixes_desc),
                        settings.isHideMixesOnHome() ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "hide_news",
                        context.getString(R.string.setting_hide_news_title),
                        context.getString(R.string.setting_hide_news_desc),
                        settings.isHideBreakingNews() ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "show_category_chips",
                        context.getString(R.string.setting_show_chips_title),
                        context.getString(R.string.setting_show_chips_desc),
                        settings.isShowCategoryChips() ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "osd_tooltip_mode",
                        context.getString(R.string.setting_osd_tooltip_title),
                        context.getString(R.string.setting_osd_tooltip_desc),
                        getTooltipModeLabel(settings.getOsdButtonTooltipMode())));
                rows.add(new SettingsAdapter.SettingRow(
                        "card_scale",
                        context.getString(R.string.setting_card_scale_title),
                        "",
                        getScaleLabel(settings.getShelfCardScale())));
                rows.add(new SettingsAdapter.SettingRow(
                        "text_scale",
                        context.getString(R.string.setting_text_scale_title),
                        "",
                        getScaleLabel(settings.getUiTextScale())));
                rows.add(new SettingsAdapter.SettingRow(
                        "save_search",
                        context.getString(R.string.setting_save_search_title),
                        context.getString(R.string.setting_save_search_desc),
                        settings.isSaveSearchHistoryLocally() ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "ghost_mode",
                        context.getString(R.string.setting_ghost_mode_title),
                        context.getString(R.string.setting_ghost_mode_desc),
                        settings.isGhostMode() ? on : off));
                rows.add(new SettingsAdapter.SettingRow(
                        "comment_translate_provider",
                        context.getString(R.string.setting_comment_translate_provider_title),
                        "",
                        getCommentTranslateProviderLabel(settings.getCommentTranslateProvider())));
                rows.add(new SettingsAdapter.SettingRow(
                        "comment_translate_target",
                        context.getString(R.string.setting_comment_translate_target_title),
                        "",
                        "en".equalsIgnoreCase(settings.getCommentTranslateTargetLang()) ? "English" : "Español"));
                rows.add(new SettingsAdapter.SettingRow(
                        "gemini_api_key",
                        context.getString(R.string.setting_gemini_api_key_title),
                        "",
                        formatApiKeyMask(settings.getGeminiApiKey())));
                rows.add(new SettingsAdapter.SettingRow(
                        "openrouter_api_key",
                        context.getString(R.string.setting_openrouter_api_key_title),
                        "",
                        formatApiKeyMask(settings.getOpenRouterApiKey())));
                break;
        }
        return rows;
    }

    public void handleRowClick(
            @NonNull SettingsAdapter.SettingRow row,
            @NonNull PlayerSettings settings,
            @NonNull HostActions host
    ) {
        handleRowAction(row, SettingsAdapter.RowAction.CLICK, settings, host);
    }

    public void handleRowAction(
            @NonNull SettingsAdapter.SettingRow row,
            @NonNull SettingsAdapter.RowAction action,
            @NonNull PlayerSettings settings,
            @NonNull HostActions host
    ) {
        if (row.id.startsWith("pbtn_")) {
            String btnId = row.id.substring(5);
            if (action == SettingsAdapter.RowAction.MOVE_UP) {
                if (PlayerSettings.ZONE_HIDDEN.equals(settings.getOsdButtonZone(btnId))) {
                    android.widget.Toast.makeText(
                            context, R.string.pbtn_hidden_move_hint, android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }
                settings.moveOsdButton(btnId, -1);
            } else if (action == SettingsAdapter.RowAction.MOVE_DOWN) {
                if (PlayerSettings.ZONE_HIDDEN.equals(settings.getOsdButtonZone(btnId))) {
                    android.widget.Toast.makeText(
                            context, R.string.pbtn_hidden_move_hint, android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }
                settings.moveOsdButton(btnId, 1);
            } else if (action == SettingsAdapter.RowAction.TOGGLE_ZONE) {
                settings.toggleOsdButtonLeftRight(btnId);
            } else if (action == SettingsAdapter.RowAction.TOGGLE_VISIBILITY) {
                settings.toggleOsdButtonVisibility(btnId);
            } else {
                settings.cycleOsdButtonZone(btnId);
            }
            host.onPlayerButtonsChanged();
            return;
        }
        if (row.id.startsWith("ctx_action_")) {
            String actionId = row.id.substring("ctx_action_".length());
            if (action == SettingsAdapter.RowAction.MOVE_UP) {
                settings.moveContextMenuAction(actionId, -1);
            } else if (action == SettingsAdapter.RowAction.MOVE_DOWN) {
                settings.moveContextMenuAction(actionId, 1);
            } else {
                boolean cur = settings.isContextMenuActionVisible(actionId);
                settings.setContextMenuActionVisible(actionId, !cur);
            }
            return;
        }
        if (row.id.startsWith("sb_")) {
            String cat = row.id.substring(3);
            PlayerSettings.SponsorAction cur = settings.getSponsorAction(cat);
            PlayerSettings.SponsorAction[] cycle = PlayerSettings.SponsorAction.values();
            int next = (cur.ordinal() + 1) % cycle.length;
            settings.setSponsorAction(cat, cycle[next]);
            return;
        }

        switch (row.id) {
            case "silent_ok":
                settings.setSilentOkPause(!settings.isSilentOkPause());
                break;
            case "ok_status_pill":
                settings.setShowOkStatusPill(!settings.isShowOkStatusPill());
                break;
            case "seek_step": {
                int[] steps = {5, 10, 15, 30};
                settings.setSeekStepSeconds(nextIntInCycle(steps, settings.getSeekStepSeconds()));
                break;
            }
            case "seek_preview_confirm":
                settings.setSeekPreviewConfirmEnabled(!settings.isSeekPreviewConfirmEnabled());
                break;
            case "seek_remap":
                settings.setSeekBackKeyAction((settings.getSeekBackKeyAction() + 1) % 2);
                break;
            case "confirm_exit_back":
                settings.setConfirmExitOnBack(!settings.isConfirmExitOnBack());
                break;
            case "max_quality": {
                int[] heights = {2160, 1440, 1080, 720, 480, 360};
                settings.setPreferredMaxHeight(nextIntInCycle(heights, settings.getPreferredMaxHeight()));
                break;
            }
            case "remember_quality":
                settings.setRememberQualityFromPlayer(!settings.isRememberQualityFromPlayer());
                break;
            case "decoder_mode": {
                String[] modes = {
                        PlayerSettings.DECODER_AUTO,
                        PlayerSettings.DECODER_HARDWARE,
                        PlayerSettings.DECODER_SOFTWARE
                };
                int idx = Arrays.asList(modes).indexOf(settings.getDecoderMode());
                settings.setDecoderMode(modes[(idx + 1) % modes.length]);
                host.onBufferPresetChanged();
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
            case "buffer_size": {
                String[] presets = {
                        PlayerSettings.BUFFER_LOW,
                        PlayerSettings.BUFFER_MEDIUM,
                        PlayerSettings.BUFFER_HIGH,
                        PlayerSettings.BUFFER_VERY_HIGH
                };
                int idx = Arrays.asList(presets).indexOf(settings.getVideoBufferPreset());
                settings.setVideoBufferPreset(presets[(idx + 1) % presets.length]);
                host.onBufferPresetChanged();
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
            case "audio_lang": {
                String[] langs = {PlayerSettings.AUDIO_LANG_ORIGINAL, "es", "en", "pt", "ja", "ko"};
                int idx = Arrays.asList(langs).indexOf(settings.getPreferredAudioLanguage());
                settings.setPreferredAudioLanguage(langs[(idx + 1) % langs.length]);
                break;
            }
            case "afr":
                settings.setAfrEnabled(!settings.isAfrEnabled());
                break;
            case "ryd":
                settings.setReturnDislikeEnabled(!settings.isReturnDislikeEnabled());
                break;
            case "autoplay":
                settings.setAutoPlayNext(!settings.isAutoPlayNext());
                break;
            case "home_row_auto_queue":
                settings.setHomeRowAutoLoadQueue(!settings.isHomeRowAutoLoadQueue());
                break;
            case "autoplay_row":
                toggleSourceAutoplay(settings, PlayerSettings.AUTOPLAY_SRC_ROW);
                break;
            case "autoplay_row_mix":
                toggleSourceAutoplay(settings, PlayerSettings.AUTOPLAY_SRC_ROW_MIX);
                break;
            case "autoplay_music":
                toggleSourceAutoplay(settings, PlayerSettings.AUTOPLAY_SRC_MUSIC);
                break;
            case "autoplay_mix":
                toggleSourceAutoplay(settings, PlayerSettings.AUTOPLAY_SRC_MIX);
                break;
            case "autoplay_playlist":
                toggleSourceAutoplay(settings, PlayerSettings.AUTOPLAY_SRC_PLAYLIST);
                break;
            case "autoplay_watch_later":
                toggleSourceAutoplay(settings, PlayerSettings.AUTOPLAY_SRC_WATCH_LATER);
                break;
            case "autoplay_queue":
                toggleSourceAutoplay(settings, PlayerSettings.AUTOPLAY_SRC_QUEUE);
                break;
            case "autoplay_single":
                toggleSourceAutoplay(settings, PlayerSettings.AUTOPLAY_SRC_SINGLE);
                break;
            case "back_pip":
                settings.setBackEntersPip(!settings.isBackEntersPip());
                break;
            case "pip_corner":
                settings.setPipCorner(settings.getPipCorner() + 1);
                host.onPipCornerChanged();
                break;
            case "music_default":
                settings.setPreferMusicSongMode(!settings.isPreferMusicSongMode());
                break;
            case "music_prompt":
                settings.setMusicModePromptEnabled(!settings.isMusicModePromptEnabled());
                break;
            case "osd_related_layout":
                settings.setOsdShelvesGridMode(!settings.isOsdShelvesGridMode());
                host.onPlayerButtonsChanged();
                break;
            case "osd_timeout": {
                int[] timeouts = {3000, 4000, 6000, 10000, 3600000};
                settings.setOsdAutoHideMs(nextIntInCycle(timeouts, settings.getOsdAutoHideMs()));
                break;
            }
            case "btn_click_mode":
                buttonEditMode = (buttonEditMode + 1) % 3;
                break;
            case "btn_osd_size":
                settings.setOsdButtonScale(nextScale(settings.getOsdButtonScale()));
                host.onPlayerButtonsChanged();
                break;
            case "btn_reset_layout":
                settings.resetOsdLayoutDefaults();
                host.onPlayerButtonsChanged();
                break;
            case "osd_tooltip_mode": {
                String[] tooltipModes = {
                        PlayerSettings.TOOLTIP_OFF,
                        PlayerSettings.TOOLTIP_LONG_PRESS,
                        PlayerSettings.TOOLTIP_ON_FOCUS
                };
                int idx = Arrays.asList(tooltipModes).indexOf(settings.getOsdButtonTooltipMode());
                settings.setOsdButtonTooltipMode(tooltipModes[(idx + 1) % tooltipModes.length]);
                break;
            }
            case "card_scale":
                settings.setShelfCardScale(nextScale(settings.getShelfCardScale()));
                host.onUiScaleChanged();
                break;
            case "text_scale":
                settings.setUiTextScale(nextScale(settings.getUiTextScale()));
                host.onUiScaleChanged();
                break;
            case "save_search":
                settings.setSaveSearchHistoryLocally(!settings.isSaveSearchHistoryLocally());
                break;
            case "ghost_mode":
                settings.setGhostMode(!settings.isGhostMode());
                break;
            case "comment_translate_provider": {
                String[] providers = {
                        PlayerSettings.COMMENT_TRANSLATE_GOOGLE,
                        PlayerSettings.COMMENT_TRANSLATE_GEMINI,
                        PlayerSettings.COMMENT_TRANSLATE_OPENROUTER
                };
                int idx = Arrays.asList(providers).indexOf(settings.getCommentTranslateProvider());
                settings.setCommentTranslateProvider(providers[(idx + 1) % providers.length]);
                break;
            }
            case "comment_translate_target":
                settings.setCommentTranslateTargetLang(
                        "en".equalsIgnoreCase(settings.getCommentTranslateTargetLang()) ? "es" : "en");
                break;
            case "gemini_api_key":
                host.onCommentApiKeyRequested(PlayerSettings.COMMENT_TRANSLATE_GEMINI);
                break;
            case "openrouter_api_key":
                host.onCommentApiKeyRequested(PlayerSettings.COMMENT_TRANSLATE_OPENROUTER);
                break;
            case "sub_primary_lang": {
                String[] primaryCycle = {
                        PlayerSettings.SUB_LANG_ORIGINAL, "es", "en", "pt", "fr", "ko", "ja", "de", "it",
                        PlayerSettings.SUB_LANG_OFF
                };
                int idx = Arrays.asList(primaryCycle).indexOf(settings.getPrimarySubtitleLanguage());
                String nextLang = primaryCycle[(idx + 1) % primaryCycle.length];
                settings.setPrimarySubtitleLanguage(nextLang);
                settings.setSubtitleAutoTranslateLang("");
                host.onSubtitlesStyleChanged();
                break;
            }
            case "sub_secondary_toggle":
                settings.setSecondarySubtitlesEnabled(!settings.isSecondarySubtitlesEnabled());
                host.onSubtitlesStyleChanged();
                break;
            case "sub_secondary_lang": {
                String[] secondaryCycle = {
                        PlayerSettings.SUB_LANG_ORIGINAL, "es", "en", "pt", "fr", "ko", "ja", "de", "it"
                };
                int idx = Arrays.asList(secondaryCycle).indexOf(settings.getSecondarySubtitleLanguage());
                settings.setSecondarySubtitleLanguage(secondaryCycle[(idx + 1) % secondaryCycle.length]);
                host.onSubtitlesStyleChanged();
                break;
            }
            case "sub_auto_translate": {
                String[] langs = {"", "es", "en", "pt"};
                int idx = Arrays.asList(langs).indexOf(settings.getSubtitleAutoTranslateLang());
                settings.setSubtitleAutoTranslateLang(langs[(idx + 1) % langs.length]);
                break;
            }
            case "sub_size": {
                int[] sizes = {14, 18, 22, 26, 30, 36, 42};
                settings.setSubtitleFontSizeSp(nextIntInCycle(sizes, Math.round(settings.getSubtitleFontSizeSp())));
                host.onSubtitlesStyleChanged();
                break;
            }
            case "sub_bottom": {
                int[] pcts = {4, 8, 14, 20, 28};
                int curPct = Math.round(settings.getSubtitleBottomPaddingFraction() * 100f);
                int nextPct = nextIntInCycle(pcts, curPct);
                settings.setSubtitleBottomPaddingFraction(nextPct / 100f);
                host.onSubtitlesStyleChanged();
                break;
            }
            case "sub_text_color": {
                int[] colors = {0xFFFFFFFF, 0xFFFFEB3B, 0xFF4DD0E1, 0xFF81C784, 0xFFE0E0E0};
                settings.setSubtitleTextColor(nextIntInCycle(colors, settings.getSubtitleTextColor()));
                host.onSubtitlesStyleChanged();
                break;
            }
            case "sub_text_alpha": {
                int[] alphas = {255, 230, 191, 140};
                settings.setSubtitleTextAlpha(nextIntInCycle(alphas, settings.getSubtitleTextAlpha()));
                host.onSubtitlesStyleChanged();
                break;
            }
            case "sub_bg_color": {
                int[] colors = {0xFF000000, 0xFF222222, 0xFF0D1B2A};
                settings.setSubtitleBgColor(nextIntInCycle(colors, settings.getSubtitleBgColor()));
                host.onSubtitlesStyleChanged();
                break;
            }
            case "sub_bg": {
                int[] alphas = {0, 64, 128, 160, 204, 255};
                settings.setSubtitleBgAlpha(nextIntInCycle(alphas, settings.getSubtitleBgAlpha()));
                host.onSubtitlesStyleChanged();
                break;
            }
            case "sub_edge_style": {
                String[] edges = {
                        PlayerSettings.SUB_EDGE_SHADOW,
                        PlayerSettings.SUB_EDGE_OUTLINE,
                        PlayerSettings.SUB_EDGE_RAISED,
                        PlayerSettings.SUB_EDGE_DEPRESSED,
                        PlayerSettings.SUB_EDGE_NONE
                };
                int idx = Arrays.asList(edges).indexOf(settings.getSubtitleEdgeStyle());
                settings.setSubtitleEdgeStyle(edges[(idx + 1) % edges.length]);
                host.onSubtitlesStyleChanged();
                break;
            }
            case "sub_edge_color": {
                int[] colors = {0xFF000000, 0xFF333333, 0xFFFFFFFF};
                settings.setSubtitleEdgeColor(nextIntInCycle(colors, settings.getSubtitleEdgeColor()));
                host.onSubtitlesStyleChanged();
                break;
            }
            case "sub_font": {
                String[] fonts = {
                        PlayerSettings.SUB_FONT_SANS_BOLD,
                        PlayerSettings.SUB_FONT_SANS,
                        PlayerSettings.SUB_FONT_SERIF,
                        PlayerSettings.SUB_FONT_SERIF_BOLD,
                        PlayerSettings.SUB_FONT_MONO,
                        PlayerSettings.SUB_FONT_CASUAL
                };
                int idx = Arrays.asList(fonts).indexOf(settings.getSubtitleFontFamily());
                settings.setSubtitleFontFamily(fonts[(idx + 1) % fonts.length]);
                host.onSubtitlesStyleChanged();
                break;
            }
            case "lounge_toggle":
                settings.setLoungeCastEnabled(!settings.isLoungeCastEnabled());
                if (settings.isLoungeCastEnabled()) {
                    host.onLinkTvCodeRequested();
                }
                break;
            case "lounge_code":
                settings.setLoungeCastEnabled(true);
                host.onLinkTvCodeRequested();
                break;
            case "content_country":
                host.onContentCountryPickerRequested();
                break;
            case "hide_shorts":
                settings.setHideShorts(!settings.isHideShorts());
                host.onHomeCleanupToggled();
                break;
            case "hide_mixes":
                settings.setHideMixesOnHome(!settings.isHideMixesOnHome());
                host.onHomeCleanupToggled();
                break;
            case "hide_news":
                settings.setHideBreakingNews(!settings.isHideBreakingNews());
                host.onHomeCleanupToggled();
                break;
            case "show_category_chips":
                settings.setShowCategoryChips(!settings.isShowCategoryChips());
                host.onHomeCleanupToggled();
                break;
            case "ctx_reset_defaults":
                settings.resetContextMenuDefaults();
                break;
        }
    }

    private String getContextActionTitle(String actionId) {
        switch (actionId) {
            case PlayerSettings.CTX_PLAY:
                return context.getString(R.string.ctx_action_play);
            case PlayerSettings.CTX_PLAY_NEXT:
                return context.getString(R.string.ctx_action_play_next);
            case PlayerSettings.CTX_ADD_QUEUE:
                return context.getString(R.string.ctx_action_add_queue);
            case PlayerSettings.CTX_REMOVE_FROM_QUEUE:
                return context.getString(R.string.ctx_action_remove_queue);
            case PlayerSettings.CTX_WATCH_LATER:
                return context.getString(R.string.ctx_action_save_watch_later);
            case PlayerSettings.CTX_OPEN_CHANNEL:
                return context.getString(R.string.ctx_action_open_channel);
            case PlayerSettings.CTX_NOT_INTERESTED:
                return context.getString(R.string.ctx_action_not_interested);
            case PlayerSettings.CTX_MARK_WATCHED:
                return context.getString(R.string.ctx_action_mark_watched);
            case PlayerSettings.CTX_REMOVE_HISTORY:
                return context.getString(R.string.ctx_action_remove_history);
            case PlayerSettings.CTX_OPEN_PLAYLIST:
                return context.getString(R.string.ctx_action_open_playlist);
            case PlayerSettings.CTX_SEARCH_SIMILAR:
                return context.getString(R.string.ctx_action_search_similar);
            case PlayerSettings.CTX_SHARE_LINK:
                return context.getString(R.string.ctx_action_share_link);
            default:
                return actionId;
        }
    }

    public String getPipCornerLabel(int corner) {
        switch (corner) {
            case PlayerSettings.PIP_BOTTOM_LEFT:
                return context.getString(R.string.pip_corner_bottom_left);
            case PlayerSettings.PIP_TOP_LEFT:
                return context.getString(R.string.pip_corner_top_left);
            case PlayerSettings.PIP_TOP_RIGHT:
                return context.getString(R.string.pip_corner_top_right);
            case PlayerSettings.PIP_BOTTOM_RIGHT:
            default:
                return context.getString(R.string.pip_corner_bottom_right);
        }
    }

    private String getSponsorCategoryTitle(String cat) {
        switch (cat) {
            case "music_offtopic":
                return context.getString(R.string.sb_cat_music_offtopic);
            case "intro":
                return context.getString(R.string.sb_cat_intro);
            case "outro":
                return context.getString(R.string.sb_cat_outro);
            case "selfpromo":
                return context.getString(R.string.sb_cat_selfpromo);
            case "interaction":
                return context.getString(R.string.sb_cat_interaction);
            case "preview":
                return context.getString(R.string.sb_cat_preview);
            case "filler":
                return context.getString(R.string.sb_cat_filler);
            case "sponsor":
            default:
                return context.getString(R.string.sb_cat_sponsor);
        }
    }

    private String getSponsorActionLabel(PlayerSettings.SponsorAction action) {
        switch (action) {
            case SKIP_BUTTON:
                return context.getString(R.string.sb_action_button);
            case AUTO_SKIP:
                return context.getString(R.string.sb_action_auto);
            case HIGHLIGHT_ONLY:
                return context.getString(R.string.sb_action_highlight);
            case OFF:
            default:
                return context.getString(R.string.state_off);
        }
    }

    private String getAudioLangLabel(String code) {
        if (PlayerSettings.AUDIO_LANG_ORIGINAL.equals(code)) {
            return context.getString(R.string.setting_audio_lang_original);
        }
        switch (code) {
            case "es":
                return "Español";
            case "en":
                return "English";
            case "pt":
                return "Português";
            case "ja":
                return "日本語";
            case "ko":
                return "한국어";
            default:
                return code.toUpperCase(Locale.ROOT);
        }
    }

    private static int nextIntInCycle(int[] values, int current) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == current) {
                return values[(i + 1) % values.length];
            }
        }
        return values[0];
    }

    private void appendOrderedButtonRows(
            List<SettingsAdapter.SettingRow> rows,
            PlayerSettings settings,
            List<String> ids,
            String zone
    ) {
        int size = ids.size();
        for (int i = 0; i < size; i++) {
            String id = ids.get(i);
            String title = context.getString(OsdLayoutCoordinator.getLabelResForId(id));
            String value;
            boolean visible = !PlayerSettings.ZONE_HIDDEN.equals(zone);
            if (PlayerSettings.ZONE_LEFT.equals(zone)) {
                value = context.getString(R.string.pbtn_zone_left, i + 1);
            } else if (PlayerSettings.ZONE_RIGHT.equals(zone)) {
                value = context.getString(R.string.pbtn_zone_right, i + 1);
            } else {
                value = context.getString(R.string.pbtn_zone_hidden);
            }
            boolean canUp = visible && i > 0;
            boolean canDown = visible && i < size - 1;
            rows.add(SettingsAdapter.SettingRow.playerButton(
                    "pbtn_" + id, title, value, zone, visible, canUp, canDown));
        }
    }

    private String getButtonClickModeLabel() {
        switch (buttonEditMode) {
            case MODE_MOVE_UP:
                return context.getString(R.string.pbtn_mode_up);
            case MODE_MOVE_DOWN:
                return context.getString(R.string.pbtn_mode_down);
            case MODE_CHANGE_ZONE:
            default:
                return context.getString(R.string.pbtn_mode_zone);
        }
    }

    private String getOsdTimeoutLabel(int ms) {
        if (ms >= 60000) {
            return context.getString(R.string.setting_osd_timeout_never);
        }
        return (ms / 1000) + "s";
    }

    private String getScaleLabel(String scale) {
        if (PlayerSettings.SCALE_COMPACT.equals(scale)) {
            return context.getString(R.string.scale_compact);
        }
        if (PlayerSettings.SCALE_LARGE.equals(scale)) {
            return context.getString(R.string.scale_large);
        }
        return context.getString(R.string.scale_normal);
    }

    private static String nextScale(String cur) {
        if (PlayerSettings.SCALE_COMPACT.equals(cur)) {
            return PlayerSettings.SCALE_NORMAL;
        }
        if (PlayerSettings.SCALE_NORMAL.equals(cur)) {
            return PlayerSettings.SCALE_LARGE;
        }
        return PlayerSettings.SCALE_COMPACT;
    }

    private String getBufferLabel(String preset) {
        switch (preset) {
            case PlayerSettings.BUFFER_LOW:
                return context.getString(R.string.buffer_low);
            case PlayerSettings.BUFFER_HIGH:
                return context.getString(R.string.buffer_high);
            case PlayerSettings.BUFFER_VERY_HIGH:
                return context.getString(R.string.buffer_very_high);
            case PlayerSettings.BUFFER_MEDIUM:
            default:
                return context.getString(R.string.buffer_medium);
        }
    }

    private String getDecoderLabel(String mode) {
        switch (mode) {
            case PlayerSettings.DECODER_HARDWARE:
                return context.getString(R.string.decoder_hardware);
            case PlayerSettings.DECODER_SOFTWARE:
                return context.getString(R.string.decoder_software);
            case PlayerSettings.DECODER_AUTO:
            default:
                return context.getString(R.string.decoder_auto);
        }
    }

    private String getTooltipModeLabel(String mode) {
        if (PlayerSettings.TOOLTIP_LONG_PRESS.equals(mode)) {
            return context.getString(R.string.tooltip_long_press);
        }
        if (PlayerSettings.TOOLTIP_ON_FOCUS.equals(mode)) {
            return context.getString(R.string.tooltip_on_focus);
        }
        return context.getString(R.string.tooltip_off);
    }

    private String getDualSubLangLabel(String lang) {
        if (PlayerSettings.SUB_LANG_OFF.equals(lang)) {
            return context.getString(R.string.state_off);
        }
        if (PlayerSettings.SUB_LANG_ORIGINAL.equals(lang)) {
            return context.getString(R.string.sub_lang_original);
        }
        switch (lang) {
            case "es":
                return "Español";
            case "en":
                return "English";
            case "pt":
                return "Português";
            case "fr":
                return "Français";
            case "ko":
                return "한국어 (Korean)";
            case "ja":
                return "日本語 (Japanese)";
            case "de":
                return "Deutsch";
            case "it":
                return "Italiano";
            default:
                return lang != null ? lang.toUpperCase(java.util.Locale.ROOT) : context.getString(R.string.state_off);
        }
    }

    private String getSubTranslateLabel(String lang) {
        if ("es".equals(lang)) {
            return "Español";
        }
        if ("en".equals(lang)) {
            return "English";
        }
        if ("pt".equals(lang)) {
            return "Português";
        }
        return context.getString(R.string.state_off);
    }

    private String getSubColorLabel(int color) {
        switch (color) {
            case 0xFFFFEB3B:
                return context.getString(R.string.sub_color_yellow);
            case 0xFF4DD0E1:
                return context.getString(R.string.sub_color_cyan);
            case 0xFF81C784:
                return context.getString(R.string.sub_color_green);
            case 0xFFE0E0E0:
                return context.getString(R.string.sub_color_light_gray);
            case 0xFF000000:
                return context.getString(R.string.sub_color_black);
            case 0xFF222222:
            case 0xFF333333:
                return context.getString(R.string.sub_color_dark_gray);
            case 0xFF0D1B2A:
                return context.getString(R.string.sub_color_navy);
            case 0xFFFFFFFF:
            default:
                return context.getString(R.string.sub_color_white);
        }
    }

    private String getSubEdgeStyleLabel(String edgeStyle) {
        if (PlayerSettings.SUB_EDGE_NONE.equals(edgeStyle)) {
            return context.getString(R.string.sub_edge_none);
        }
        if (PlayerSettings.SUB_EDGE_OUTLINE.equals(edgeStyle)) {
            return context.getString(R.string.sub_edge_outline);
        }
        if (PlayerSettings.SUB_EDGE_RAISED.equals(edgeStyle)) {
            return context.getString(R.string.sub_edge_raised);
        }
        if (PlayerSettings.SUB_EDGE_DEPRESSED.equals(edgeStyle)) {
            return context.getString(R.string.sub_edge_depressed);
        }
        return context.getString(R.string.sub_edge_shadow);
    }

    private String getSubFontLabel(String font) {
        if (PlayerSettings.SUB_FONT_SANS.equals(font)) {
            return context.getString(R.string.sub_font_sans);
        }
        if (PlayerSettings.SUB_FONT_SERIF.equals(font)) {
            return context.getString(R.string.sub_font_serif);
        }
        if (PlayerSettings.SUB_FONT_SERIF_BOLD.equals(font)) {
            return context.getString(R.string.sub_font_serif_bold);
        }
        if (PlayerSettings.SUB_FONT_MONO.equals(font)) {
            return context.getString(R.string.sub_font_mono);
        }
        if (PlayerSettings.SUB_FONT_CASUAL.equals(font)) {
            return context.getString(R.string.sub_font_casual);
        }
        return context.getString(R.string.sub_font_sans_bold);
    }

    public static String formatCountryLabel(@NonNull Context context, String code) {
        if (PlayerSettings.COUNTRY_AUTO.equalsIgnoreCase(code)) {
            return context.getString(R.string.setting_content_country_auto);
        }
        String normalized = (code == null || code.trim().isEmpty())
                ? PlayerSettings.COUNTRY_DEFAULT
                : code.trim().toUpperCase(Locale.ROOT);
        Locale countryLocale = new Locale("", normalized);
        String display = countryLocale.getDisplayCountry(Locale.getDefault());
        if (display == null || display.trim().isEmpty() || display.equalsIgnoreCase(normalized)) {
            return normalized;
        }
        return display + " (" + normalized + ")";
    }

    private static void toggleSourceAutoplay(PlayerSettings settings, String source) {
        settings.setAutoplayEnabledForSource(source, !settings.isAutoplayEnabledForSource(source));
    }

    private String getCommentTranslateProviderLabel(String provider) {
        if (PlayerSettings.COMMENT_TRANSLATE_GEMINI.equalsIgnoreCase(provider)) {
            return context.getString(R.string.translate_provider_gemini);
        }
        if (PlayerSettings.COMMENT_TRANSLATE_OPENROUTER.equalsIgnoreCase(provider)) {
            return context.getString(R.string.translate_provider_openrouter);
        }
        return context.getString(R.string.translate_provider_google);
    }

    private String formatApiKeyMask(String key) {
        if (key == null || key.trim().isEmpty()) {
            return context.getString(R.string.state_off);
        }
        String trimmed = key.trim();
        if (trimmed.length() <= 8) {
            return "••••";
        }
        return trimmed.substring(0, 4) + "•••" + trimmed.substring(trimmed.length() - 4);
    }
}
