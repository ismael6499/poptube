package com.nitsutech.poptube;

import android.app.Application;

import com.nitsutech.poptube.extractor.ExtractorInitializer;
import com.nitsutech.tvdebugbridge.TvDebugBridge;

import java.util.Locale;

/**
 * Application entry point initializing the NewPipeExtractor runtime with device localization.
 */
public class PopTubeApplication extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        TvDebugBridge.init(this);
        Locale locale = Locale.getDefault();
        ExtractorInitializer.ensureInitialized(locale.getLanguage(), locale.getCountry());
    }
}
