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
    }

    private final Context context;
    private String activeCategory = "controls";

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
                        "seek_step",
                        context.getString(R.string.setting_seek_step_title),
                        "",
                        context.getString(R.string.setting_seek_step_value, settings.getSeekStepSeconds())));
                rows.add(new SettingsAdapter.SettingRow(
                        "seek_remap",
                        context.getString(R.string.setting_seek_remap_title),
                        context.getString(R.string.setting_seek_remap_desc),
                        context.getString(settings.getSeekBackKeyAction() == 0
                                ? R.string.setting_seek_remap_step : R.string.setting_seek_remap_prev)));
                break;

            case "video":
                rows.add(new SettingsAdapter.SettingRow(
                        "max_quality",
                        context.getString(R.string.setting_max_quality_title),
                        "",
                        settings.getPreferredMaxHeight() + "p"));
                rows.add(new SettingsAdapter.SettingRow(
                        "codec",
                        context.getString(R.string.setting_codec_title),
                        "",
                        PlayerSettings.CODEC_AUTO.equals(settings.getPreferredCodec())
                                ? context.getString(R.string.setting_codec_auto)
                                : settings.getPreferredCodec().toUpperCase(Locale.ROOT)));
                rows.add(new SettingsAdapter.SettingRow(
                        "speed",
                        context.getString(R.string.setting_speed_title),
                        "",
                        settings.getDefaultSpeed() + "x"));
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
                break;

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
                        "sub_size",
                        context.getString(R.string.setting_sub_size_title),
                        "",
                        Math.round(settings.getSubtitleFontSizeSp()) + " sp"));
                rows.add(new SettingsAdapter.SettingRow(
                        "sub_bg",
                        context.getString(R.string.setting_sub_bg_title),
                        "",
                        Math.round((settings.getSubtitleBgAlpha() / 255f) * 100f) + "%"));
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
                break;
        }
        return rows;
    }

    public void handleRowClick(
            @NonNull SettingsAdapter.SettingRow row,
            @NonNull PlayerSettings settings,
            @NonNull HostActions host
    ) {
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
            case "seek_step": {
                int[] steps = {5, 10, 15, 30};
                settings.setSeekStepSeconds(nextIntInCycle(steps, settings.getSeekStepSeconds()));
                break;
            }
            case "seek_remap":
                settings.setSeekBackKeyAction((settings.getSeekBackKeyAction() + 1) % 2);
                break;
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
            case "afr":
                settings.setAfrEnabled(!settings.isAfrEnabled());
                break;
            case "ryd":
                settings.setReturnDislikeEnabled(!settings.isReturnDislikeEnabled());
                break;
            case "autoplay":
                settings.setAutoPlayNext(!settings.isAutoPlayNext());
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
            case "sub_size": {
                int[] sizes = {18, 22, 26, 32};
                settings.setSubtitleFontSizeSp(nextIntInCycle(sizes, Math.round(settings.getSubtitleFontSizeSp())));
                host.onSubtitlesStyleChanged();
                break;
            }
            case "sub_bg": {
                int[] alphas = {0, 120, 160, 220};
                settings.setSubtitleBgAlpha(nextIntInCycle(alphas, settings.getSubtitleBgAlpha()));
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

    private static int nextIntInCycle(int[] values, int current) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == current) {
                return values[(i + 1) % values.length];
            }
        }
        return values[0];
    }
}
