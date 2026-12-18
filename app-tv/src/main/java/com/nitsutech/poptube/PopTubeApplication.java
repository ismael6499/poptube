package com.nitsutech.poptube;

import android.app.Application;

import com.nitsutech.poptube.extractor.ExtractorInitializer;

import java.util.Locale;

/**
 * Application entry point initializing the NewPipeExtractor runtime with device localization.
 */
public class PopTubeApplication extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        Locale locale = Locale.getDefault();
        ExtractorInitializer.ensureInitialized(locale.getLanguage(), locale.getCountry());
    }
}
