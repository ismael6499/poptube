const fs = require('fs');
const path = require('path');

const appResDir = path.resolve(__dirname, '..', 'app-tv', 'src', 'main', 'res');
const layoutDir = path.join(appResDir, 'layout');
const enStringsPath = path.join(appResDir, 'values', 'strings.xml');
const esStringsPath = path.join(appResDir, 'values-es', 'strings.xml');

function extractStringKeys(xmlContent) {
    const keys = new Set();
    const regex = /<string\s+name="([^"]+)"/g;
    let match;
    while ((match = regex.exec(xmlContent)) !== null) {
        keys.add(match[1]);
    }
    return keys;
}

const enKeys = extractStringKeys(fs.readFileSync(enStringsPath, 'utf8'));
const esKeys = extractStringKeys(fs.readFileSync(esStringsPath, 'utf8'));

let failures = 0;

for (const k of enKeys) {
    if (!esKeys.has(k)) {
        console.error(`[i18n] Missing Spanish translation for key: ${k}`);
        failures++;
    }
}
for (const k of esKeys) {
    if (!enKeys.has(k)) {
        console.error(`[i18n] Extra Spanish key without English default: ${k}`);
        failures++;
    }
}

const layoutFiles = fs.readdirSync(layoutDir).filter(f => f.endsWith('.xml'));
const hardcodedTextRegex = /android:text="(?!@string\/)([^"]+)"/g;
const stringRefRegex = /@string\/([a-zA-Z0-9_]+)/g;

for (const file of layoutFiles) {
    const content = fs.readFileSync(path.join(layoutDir, file), 'utf8');
    let m;
    while ((m = hardcodedTextRegex.exec(content)) !== null) {
        console.error(`[layout] Hardcoded android:text="${m[1]}" in ${file}`);
        failures++;
    }
    while ((m = stringRefRegex.exec(content)) !== null) {
        if (!enKeys.has(m[1])) {
            console.error(`[layout] Missing @string/${m[1]} referenced in ${file}`);
            failures++;
        }
    }
}

const mainLayout = fs.readFileSync(path.join(layoutDir, 'activity_main.xml'), 'utf8');
const requiredIds = [
    'navRail', 'railSearch', 'railHome', 'railShorts', 'railMusic', 'railSubscriptions', 'railPlaylists', 'railLibrary', 'railSettings',
    'railDynamicGroup', 'topRightBrandLogo', 'btnTopBrowseSearch', 'chipsRecyclerView', 'shelvesRecyclerView', 'searchContainer', 'keyboardGrid', 'btnVoiceSearch', 'btnVoiceLang',
    'searchWatchedRecycler', 'searchShortsRecycler',
    'playerOverlay', 'playerView', 'silentStatusPill', 'osdContainer', 'osdSeekBar',
    'osdHeaderGroup', 'osdControlsGroup', 'osdShelvesContainer', 'osdShelvesRecycler',
    'osdLeftPillGroup', 'osdRightPillGroup', 'pillMediaMode', 'pillDescription',
    'pillAudioLang', 'pillSpeed', 'pillSleep', 'pillScreenOff', 'pillStats',
    'mediaModePromptGroup', 'btnPromptVideo', 'btnPromptSong', 'btnPromptLyrics', 'playerRightDrawer', 'drawerStatsScroll', 'miniPlayerContainer',
    'shortsPlayerContainer', 'shortsVideoFrame', 'shortsPlayerView', 'btnShortsTitle', 'btnShortsChannel', 'btnShortsLike', 'btnShortsComments', 'btnShortsMore'
];
for (const id of requiredIds) {
    if (!mainLayout.includes(`@+id/${id}`)) {
        console.error(`[vdom] Missing expected TV shell node id: ${id}`);
        failures++;
    }
}

if (failures > 0) {
    console.error(`UI/i18n audit failed with ${failures} issue(s).`);
    process.exit(1);
}

console.log(`UI/i18n audit passed (${enKeys.size} localized strings, ${layoutFiles.length} layouts verified).`);
