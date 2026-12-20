export interface AndroidFileEntry {
  path: string;
  module: string;
  responsibility: string;
}

export const ANDROID_REPO_FILES: AndroidFileEntry[] = [
  { path: 'android-app/settings.gradle.kts', module: 'Build', responsibility: 'Project root name and Google/Maven Central repositories' },
  { path: 'android-app/build.gradle.kts', module: 'Build', responsibility: 'AGP, Kotlin, and Compose compiler plugin declarations' },
  { path: 'android-app/gradle.properties', module: 'Build', responsibility: 'JVM heap tuning, AndroidX, non-transitive R class flags' },
  { path: 'android-app/gradle/wrapper/gradle-wrapper.properties', module: 'Build', responsibility: 'Pinned Gradle 8.9 wrapper distribution URL' },
  { path: 'android-app/app/build.gradle.kts', module: 'App Build', responsibility: 'com.thewayyer.moreframex config, API 26–35, conditional release signing' },
  { path: 'android-app/app/src/main/AndroidManifest.xml', module: 'Manifest', responsibility: 'MediaProjection foreground service, permissions, and app declaration' },
  { path: 'android-app/app/src/main/java/com/thewayyer/moreframex/MainActivity.kt', module: 'Entry', responsibility: 'Compose root host, theme binding, SAF & MediaProjection launchers' },
  { path: 'android-app/app/src/main/java/com/thewayyer/moreframex/domain/Models.kt', module: 'Domain', responsibility: 'Profiles, video metadata, jobs, diagnostics, benchmark, and update models' },
  { path: 'android-app/app/src/main/java/com/thewayyer/moreframex/engine/video/VideoMetadataReader.kt', module: 'Video Engine', responsibility: 'MediaMetadataRetriever & MediaExtractor metadata parsing' },
  { path: 'android-app/app/src/main/java/com/thewayyer/moreframex/engine/video/MotionFrameEngine.kt', module: 'Video Engine', responsibility: 'Reusable-buffer SAD block matching, motion interpolation, blending fallback & filters' },
  { path: 'android-app/app/src/main/java/com/thewayyer/moreframex/engine/video/VideoProcessingPipeline.kt', module: 'Video Engine', responsibility: 'MediaCodec decode/encode (AVC/HEVC, up to 4K/120fps) + MediaMuxer audio passthrough with cancel & OOM guards' },
  { path: 'android-app/app/src/main/java/com/thewayyer/moreframex/engine/video/EncoderCapabilityDetector.kt', module: 'Video Engine', responsibility: 'MediaCodecList / VideoCapabilities probe for 1080p/2K/4K, 120 FPS, HW accel, RAM, storage & thermal' },
  { path: 'android-app/app/src/main/java/com/thewayyer/moreframex/engine/video/OutputQualityVerifier.kt', module: 'Video Engine', responsibility: 'Post-export MediaExtractor / Retriever check of width, height, FPS timestamps, codec, bitrate & audio sync' },
  { path: 'android-app/app/src/main/java/com/thewayyer/moreframex/engine/capture/ScreenCaptureService.kt', module: 'Live Capture', responsibility: 'MediaProjection foreground service, VirtualDisplay, ImageReader, notification & cleanup' },
  { path: 'android-app/app/src/main/java/com/thewayyer/moreframex/engine/diagnostics/DeviceDiagnosticsCollector.kt', module: 'Diagnostics', responsibility: 'CPU, RAM, battery temp, thermal status (API 29+), StatFs storage, refresh rate & network' },
  { path: 'android-app/app/src/main/java/com/thewayyer/moreframex/engine/diagnostics/BenchmarkRunner.kt', module: 'Diagnostics', responsibility: 'Repeatable native frame-processing benchmark and JSON/CSV report builder' },
  { path: 'android-app/app/src/main/java/com/thewayyer/moreframex/data/storage/MoreFrameXStorage.kt', module: 'Persistence', responsibility: 'SharedPreferences JSON persistence for profiles, settings, history, and benchmarks' },
  { path: 'android-app/app/src/main/java/com/thewayyer/moreframex/data/update/UpdateChecker.kt', module: 'Updates', responsibility: 'HTTPS-only HttpURLConnection update manifest verifier with offline safety' },
  { path: 'android-app/app/src/main/java/com/thewayyer/moreframex/ui/MoreFrameXApp.kt', module: 'UI', responsibility: 'Material 3 Compose navigation shell covering all 9 More FrameX screens' },
  { path: 'android-app/app/src/test/java/com/thewayyer/moreframex/MotionFrameEngineTest.kt', module: 'Unit Tests', responsibility: 'JUnit tests for luma, blending, motion estimation, interpolation & filter bounds' },
  { path: 'android-app/app/src/test/java/com/thewayyer/moreframex/AppLogicTest.kt', module: 'Unit Tests', responsibility: 'JUnit tests for Redmi Y1 safety clamps, semver comparison & profile validation' },
  { path: 'android-app/.github/workflows/android-build.yml', module: 'CI / APK', responsibility: 'GitHub Actions JDK 17 + Android SDK pipeline building unit tests, lint, debug/release APK' },
  { path: 'android-app/README.md', module: 'Docs', responsibility: 'Setup, Gradle build commands, signing configuration & GitHub APK download guide' },
  { path: 'android-app/DEPENDENCIES_AND_LICENSES.md', module: 'Docs', responsibility: 'License audit of every AndroidX and Kotlin dependency' },
  { path: 'android-app/REDMI_Y1_TESTING_CHECKLIST.md', module: 'QA', responsibility: 'Physical device verification checklist for Snapdragon 435 / Adreno 505 / Android 12 ROM' },
];

export const COMPATIBILITY_MATRIX = [
  {
    feature: 'Video import & metadata inspection',
    web: 'Supported (browser decoder)',
    android: 'Supported (MediaExtractor / Retriever)',
    redmiY1: 'Supported (H.264/VP8 recommended)',
  },
  {
    feature: 'Motion-estimated frame interpolation',
    web: 'Supported (real SAD block matching)',
    android: 'Supported (MotionFrameEngine.kt)',
    redmiY1: 'Limited: 360p–480p non-real-time CPU processing',
  },
  {
    feature: 'Frame blending fallback',
    web: 'Supported (clearly labeled fallback)',
    android: 'Supported (clearly labeled fallback)',
    redmiY1: 'Supported (lowest CPU/heat cost)',
  },
  {
    feature: 'Enhancement filters & preview',
    web: 'Supported (live split-wipe canvas)',
    android: 'Supported (pixel pipeline + preview)',
    redmiY1: 'Supported (lightweight sharpness/color)',
  },
  {
    feature: 'Video export with audio',
    web: 'WebM via MediaRecorder (best-effort audio)',
    android: 'MP4 via MediaCodec + MediaMuxer',
    redmiY1: 'Supported with even dims & thermal guard',
  },
  {
    feature: 'Live screen capture preview',
    web: 'Supported (getDisplayMedia)',
    android: 'Supported (MediaProjection + FGS)',
    redmiY1: 'Limited: 360p–480p preview, battery impact',
  },
  {
    feature: 'Inject frames into other games',
    web: 'Unsupported (OS/browser limit)',
    android: 'Unsupported by Android API',
    redmiY1: 'Not possible without OS compositor access',
  },
  {
    feature: 'Battery temperature & thermal status',
    web: 'Unavailable (browser sandbox)',
    android: 'Supported (temp API 26+, thermal API 29+)',
    redmiY1: 'Supported on Android 12 custom ROM',
  },
  {
    feature: 'GPU utilization % (Adreno 505)',
    web: 'Unavailable',
    android: 'Unsupported on non-root Android',
    redmiY1: 'Not exposed by standard Android APIs',
  },
];

export const GITHUB_CI_SUMMARY = [
  'Checks out repository on ubuntu-latest runner',
  'Installs Eclipse Temurin JDK 17 and Android SDK platform 35',
  'Validates Gradle wrapper and runs ./gradlew testDebugUnitTest',
  'Runs ./gradlew lintDebug and fails visibly on errors',
  'Builds ./gradlew assembleDebug -> MoreFrameX-debug.apk',
  'Builds signed release APK only when KEYSTORE_BASE64 secrets exist',
  'Uploads APKs, lint reports, and JUnit XML results as artifacts',
];
