# Kế Hoạch Chuyển Đổi & Nâng Cấp Ứng Dụng Đọc Sách (`ReadingBooks`)

> **Tài liệu thiết kế & lộ trình triển khai chi tiết (Implementation Plan)**
> - **Dự án nguồn (Java + XML):** `C:\Users\DTC\StudioProjects\-n-APP-MOBILE-nh-m-12` (`com.example.group12`)
> - **Dự án đích (Kotlin + Jetpack Compose):** `C:\Users\DTC\AndroidStudioProjects\ReadingBooks` (`io.github.dangtuyencanh.readingbooks`)
> - **Môi trường đích hiện tại:** AGP `9.5.3` · Kotlin `2.2.10` · Compose BOM `2026.02.01` · `minSdk = 29` · `compileSdk = 37` · `targetSdk = 37` *(đã kiểm tra SDK `android-37.0` và `android-36` đều có sẵn trên máy; giữ `37` theo template hiện tại, sẵn sàng hạ về `36` nếu có xung đột thư viện)*

---

## 1. Tóm Tắt Định Hướng Chuyển Đổi

1. **Chuyển đổi công nghệ:** Java + XML Views → **Kotlin + Jetpack Compose (Material 3)** theo kiến trúc **MVVM + Clean Architecture**.
2. **Loại bỏ hoàn toàn Backend Server & Tài khoản:** Không còn `Retrofit`, `Auth/Login/SignUp/ForgotPassword`, `DashboardActivity`, `UploadBookActivity`, `MyUploadedBooksActivity`, `ReportActivity`, hay đồng bộ API `reading-history` / tải sách từ server riêng.
3. **Ứng dụng Local-first lấy `Library` làm trung tâm:** Khởi động trực tiếp vào **`LibraryScreen`** với giao diện thiết kế lại hiện đại, thanh điều hướng 2 tab chính: **`Library` (Tủ sách)** và **`Settings` (Cài đặt — chuyển đổi từ `Profile`)**.
4. **Mở rộng đa định dạng sách (EPUB, DOCX, PDF, TXT):** Chuẩn hóa toàn bộ 4 định dạng qua chung một pipeline **`BookParserFactory` → `BookContent`** để tái sử dụng 100% tính năng của `ReaderScreen` (cuộn dọc, lật trang ngang `ComposeTextPaginator`, Bookmark, Highlight, Tìm kiếm, Dịch đè chương, TTS & AI).
5. **Giữ nguyên các tính năng cốt lõi (OPDS, TTS, Audiobook, Dịch thuật & AI):**
   - **Kho sách OPDS** (`OpdsBrowserScreen` — OPDS 1.x Atom XML & 2.0 JSON).
   - **Hệ thống Sách nói** (TTS đọc từng câu + Audiobook ExoPlayer chạy nền qua Media3 `MediaSessionService`, `GlobalAudioMiniBar`).
   - **Dịch thuật & Trợ lý AI** (mở khóa lựa chọn Provider, Model, API Key, Base URL tùy chỉnh).
6. **Chuẩn hóa kỹ thuật & Bảo mật 5 lớp:** Room khởi tạo sạch từ `version = 1`, chỉ dùng duy nhất `kotlinx.serialization`, `ComposeTextPaginator` chạy trên `Dispatchers.Default` có cache, đồng bộ lật trang ngang theo TTS, mã hóa API Key bằng `AndroidKeyStore`, phòng thủ file độc hại (XXE, Zip-Slip, Zip Bomb, Magic Bytes), thắt chặt mạng & chống Indirect Prompt Injection. *(Không bao gồm quy trình phát hành Google Play).*

---

## 2. Phạm Vi Loại Bỏ & Giữ Lại

### 2.1. Thành phần bị loại bỏ hoàn toàn
| Nhóm | Thành phần ở dự án nguồn | Lý do |
| :--- | :--- | :--- |
| **Backend API & Auth** | `ApiClient`, `ApiService`, `AuthApi`, `BooksApi`, `CategoriesApi`, `UsersApi`, `SessionManager`, `ApiChapterParser`, `UploadedBooksTracker`, toàn bộ DTO `Login*`, `CreateBook*`, `ReadingHistory*`, `BookChapters*`, `ChapterContent*`, `User*`, `Categories*` | Loại bỏ mọi phụ thuộc vào server riêng (`http://103.195.239.204/api/`). |
| **Màn hình Auth/Dashboard/Upload** | `LoginActivity`, `SignUpActivity`, `ForgotPasswordActivity`, `ForgotPasswordSentActivity`, `DashboardActivity`, `UploadBookActivity`, `MyUploadedBooksActivity`, `ReportActivity` | Không cần đăng nhập/quản trị server; `LibraryScreen` là màn hình chính duy nhất. |
| **Thư viện thừa / trùng lặp** | `nl.siegmann.epublib:epublib-core`, `com.squareup.retrofit2:*`, `com.google.code.gson:gson`, `com.github.bumptech.glide:glide`, `androidx.viewpager2:viewpager2` | `epublib` không dùng; `Retrofit` không còn dùng; loại bỏ `Gson` để dùng **duy nhất `kotlinx.serialization`**; Compose thay `Glide` bằng `Coil 3` và `ViewPager2` bằng `HorizontalPager`. |
| **Manifest cũ** | `android:usesCleartextTraffic="true"` toàn cục | Thay bằng `network_security_config.xml` chặn cleartext mặc định. |

### 2.2. Thành phần giữ lại & mở rộng
* **Multi-Format Book Pipeline:** `BookParserFactory` điều phối `EpubBookParser`, `DocxBookParser`, `PdfBookParser`, `TxtBookParser` → `BookContent` + `ReaderContentCache`.
* **Kho sách OPDS:** `OpdsParser` + `OpdsClient` (chặn size > 5 MB, XXE-safe) + `OpdsBrowserScreen`.
* **Dịch thuật & AI (Mở khóa Provider + Model):** `TranslatorRepository`, `ChapterOverlayTranslator`, `GoogleTranslateEngine`, `MultiProviderAiEngine` (hỗ trợ OpenRouter, Gemini, OpenAI, Groq, Custom OpenAI-compatible).
* **Đọc & Nghe:** `ReaderScreen`, `BookDetailScreen`, `BookLoadingScreen`, `AudioLibraryScreen`, `AudioPlayerScreen`, `TtsMediaSessionService`, `AudiobookPlaybackService`, `GlobalAudioMiniBar`.
* **Quản lý cục bộ & Bảo mật:** `OfflineLibraryScreen`, `ReadingHistoryScreen`, `ReadingTimeScreen`, `AiDictionaryScreen`, `AiChatScreen`, `CryptoManager`, khóa sinh trắc học & chống chụp màn hình.

---

## 3. Kiến Trúc Hệ Thống & Dependency Injection (DI)

### 3.1. Cấu trúc Package (MVVM + Clean Architecture)
Tổ chức dưới `io.github.dangtuyencanh.readingbooks`:

```text
io.github.dangtuyencanh.readingbooks/
├── ReadingBooksApp.kt                 # @HiltAndroidApp + khởi tạo PDFBoxResourceLoader
├── MainActivity.kt                    # Single-Activity Compose host + Biometric Gate + FLAG_SECURE
├── di/
│   ├── DatabaseModule.kt              # Room DB (v1) & DAOs
│   ├── DataStoreModule.kt             # Preferences DataStores + CryptoManager
│   ├── NetworkModule.kt               # OkHttpClient (Cross-Host Redirect Guard, Logging lọc secret)
│   ├── MediaModule.kt                 # TtsManager, AudioController
│   └── RepositoryModule.kt            # Repositories, BookParserFactory & AI Engines
├── security/
│   ├── CryptoManager.kt               # AndroidKeyStore AES/GCM/NoPadding + SecureRandom IV
│   ├── MaliciousFileGuard.kt          # Magic Bytes, Zip-Slip canonicalPath, Zip Bomb thresholds
│   ├── SafeXmlParserFactory.kt        # Tắt DOCTYPE & external entities (chống XXE)
│   ├── PromptSanitizer.kt             # Thoát </STORY_CONTENT>, <SYSTEM>, [INST] (chống Prompt Injection)
│   └── BiometricLockManager.kt        # androidx.biometric:biometric
├── domain/
│   ├── model/                         # BookContent, Chapter, Paragraph, Sentence, InlineSpan,
│   │                                  # BookFileFormat (EPUB/DOCX/PDF/TXT), ReaderStyleConfig,
│   │                                  # OpdsFeed, AiConfig, AiAnalysis, BookGroup
│   └── usecase/                       # LoadOrParseBookUseCase, ImportBookUseCase, ImportAudioUseCase,
│                                      # GetLibraryBooksUseCase, TranslateOverlayUseCase, DeleteBookUseCase
├── data/
│   ├── local/
│   │   ├── db/
│   │   │   ├── AppDatabase.kt         # Room version = 1 (khởi tạo sạch, bỏ migration cũ)
│   │   │   ├── entity/                # 8+ Entity Kotlin (BookEntity có thêm fileFormat)
│   │   │   └── dao/                   # DAOs trả về Flow<T> & suspend
│   │   ├── datastore/                 # ReaderPrefs, TtsPrefs, AiConfigPrefs (encrypted keys), LibraryPrefs, AppPrefs
│   │   └── storage/                   # LocalBookStorageManager, ReaderContentCache, CustomFontStorage
│   ├── parser/
│   │   ├── BookParser.kt              # Interface chung + BookParserFactory
│   │   ├── epub/                      # EpubBookParser, EpubArchiveReader, EpubContentParser, HtmlParagraphNormalizer, ...
│   │   ├── docx/                      # DocxBookParser (commons-compress + Safe XmlPullParser + word/media/*)
│   │   ├── pdf/                       # PdfBookParser (pdfbox-android + PdfRenderer trang 1 làm bìa)
│   │   └── txt/                       # TxtBookParser (juniversalchardet + tách chương + auto cover)
│   ├── remote/
│   │   ├── opds/                      # OpdsParser (XXE-safe + kotlinx.serialization), OpdsClient (max 5MB)
│   │   └── ai/                        # MultiProviderAiEngine, GoogleTranslateEngine, ChapterOverlayTranslator, TranslatorRepository
│   └── repository/                    # BookRepository, AudiobookRepository, AnnotationRepository, FontsRepository
├── service/
│   ├── tts/                           # TtsManager, TtsMediaPlayer, TtsMediaSessionService (exported=false)
│   └── audio/                         # AudiobookPlaybackService (exported=false), GlobalAudioController
├── viewmodel/                         # HiltViewModel cho từng màn hình
├── ui/
│   ├── theme/                         # Color.kt, Theme.kt, Type.kt (Material 3)
│   ├── navigation/                    # @Serializable routes & ReadingBooksNavHost
│   ├── components/                    # BottomNavBar, GlobalAudioMiniBar, BookCards (với badge định dạng), Sheets...
│   └── screens/
│       ├── library/                   # LibraryScreen (cải tiến) + Sheets (Sort, Display, Options, Filter)
│       ├── settings/                  # SettingsScreen + LanguageDialog + AiConfigScreen + Security toggles
│       ├── reader/                    # BookDetailScreen, BookLoadingScreen, ReaderScreen, ComposeTextPaginator
│       ├── audio/                     # AudioLibraryScreen, AudioPlayerScreen + TtsSettingsSheet
│       ├── opds/                      # OpdsBrowserScreen
│       ├── ai/                        # AiDictionaryScreen, AiChatScreen
│       └── stats/                     # OfflineLibraryScreen, ReadingHistoryScreen, ReadingTimeScreen
└── utils/                             # LanguageManager, FileHashUtils, BookCoverHelper, Validators, MarkdownHelper
```

### 3.2. Lựa chọn DI: Hilt (`2.61`) + KSP (`2.3.15`)
* **Hilt (`2.61`) + KSP (`2.3.15`):** Tiêm phụ thuộc thống nhất cho ViewModels (`hilt-navigation-compose:1.4.0`), `MediaSessionService` (`@AndroidEntryPoint`), `CryptoManager`, `BookParserFactory` và Repositories trên Kotlin `2.2.10`.
* **Phương án dự phòng:** Nếu plugin Hilt phát sinh xung đột bytecode với AGP `9.5.3` trong quá trình Gradle sync ở Phase 1, chuyển sang **Koin (`koin-android` + `koin-androidx-compose`)** mà không thay đổi cấu trúc tầng Domain/Data/UI.

---

## 4. Pipeline Đa Định Dạng Sách (`BookParserFactory` → `BookContent`)

Toàn bộ 4 định dạng đầu vào đều được chuyển đổi về cùng một mô hình domain `BookContent` (`List<Chapter>` → `List<Paragraph>` + `InlineSpan` + `Sentence`) và lưu cache JSON qua `ReaderContentCache` (`kotlinx.serialization`):

| Định dạng | MIME Types (SAF) | Thư viện / Cơ chế Parse | Chiến lược tách chương, Rich-Text & Ảnh bìa |
| :--- | :--- | :--- | :--- |
| **EPUB** | `application/epub+zip` | `EpubArchiveReader` + `EpubContentParser` + `HtmlParagraphNormalizer` (`Jsoup`, `juniversalchardet`) | Đọc OPF/Spine/NCX/NAV, cắt `#fragment`, tách `InlineSpan`, giải nén ảnh ra `filesDir/books/<bookId>/assets/`, trích xuất bìa từ manifest/spine. |
| **DOCX** | `application/vnd.openxmlformats-officedocument.wordprocessingml.document` | `DocxBookParser` (`commons-compress` + `XmlPullParser` cấu hình chống XXE) | Đọc `word/document.xml` + `word/_rels/document.xml.rels`: tách chương theo `<w:pStyle>` (`Heading1` / `Heading2`, fallback theo số từ nếu file không có heading); ánh xạ `<w:b>`, `<w:i>`, `<w:u>`, `<w:strike>` sang `InlineSpan`; giải nén ảnh từ `word/media/*` vào `filesDir/books/<bookId>/images/`; dùng ảnh đầu tiên hoặc auto-cover làm ảnh bìa. *(Không dùng Apache POI để tránh phình APK và lỗi `java.awt`).* |
| **PDF** | `application/pdf` | `PdfBookParser` (`com.tom-roush:pdfbox-android:2.0.27.0` + `android.graphics.pdf.PdfRenderer`) | Trích xuất văn bản từng trang theo nhóm để kiểm soát RAM: nếu PDF có Outlines (mục lục) thì nhóm chương theo Outlines (giới hạn kích thước chương an toàn), ngược lại gom **10–15 trang/chương ảo** (`Trang 1–12`, `Trang 13–24`, ...). Chuẩn hóa ngắt dòng PDF thành `Paragraph` + `Sentence`. Dùng `PdfRenderer` của Android SDK render **trang 1** ra bitmap JPEG/PNG làm ảnh bìa lưu trong `filesDir`. |
| **TXT** | `text/plain` | `TxtBookParser` (`juniversalchardet`) | Tự động dò encoding (UTF-8, UTF-16LE/BE, Windows-1252, TCVN/ISO...), chuẩn hóa xuống dòng, tách chương theo regex tiêu đề (`^(Chương\|Chapter\|Phần\|Hồi\|Part)\s+\d+.*`) hoặc chia đều **~4.000 từ/chương** nếu không có tiêu đề chương. Tự động sinh ảnh bìa dạng chữ (tên sách + tác giả) lưu thành file ảnh trong `filesDir`. |

* **Cập nhật `BookEntity`:** Bổ sung trường `fileFormat: String` (`"EPUB"`, `"DOCX"`, `"PDF"`, `"TXT"`), hiển thị badge định dạng trực tiếp trên thẻ sách ở `LibraryScreen` và cho phép lọc theo định dạng trong `AdvancedFilterSheet`.

---

## 5. Kiến Trúc Bảo Mật 5 Lớp

### Lớp 1: Mã hóa API Key bằng `AndroidKeyStore` & Chống rò rỉ dữ liệu
* **`CryptoManager` (`security/CryptoManager.kt`):**
  - Sinh và lưu khóa đối xứng `AES-256` không thể xuất (`KeyProperties.PURPOSE_ENCRYPT or PURPOSE_DECRYPT`) trong **`AndroidKeyStore`** (alias `readingbooks_ai_key_v1`).
  - Mỗi lần mã hóa API Key dùng `Cipher("AES/GCM/NoPadding")` với **IV 12-byte ngẫu nhiên từ `java.security.SecureRandom`** và auth tag 128-bit; lưu chuỗi `Base64(IV) + ":" + Base64(CipherText)` vào `AiConfigDataStore`.
  - Tuyệt đối không lưu plaintext API Key và **không dùng `EncryptedSharedPreferences`** (đã deprecated).
* **Loại trừ khỏi Backup (`AndroidManifest.xml`, `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml`):**
  - Cấu hình `<exclude domain="file" path="datastore/ai_settings.preferences_pb"/>` (cùng khóa/lịch sử chat AI nhạy cảm) trong cả `fullBackupContent` (API < 31) và `dataExtractionRules` (`cloud-backup` & `device-transfer`, API >= 31).
* **Log & Error Hygiene:**
  - Chỉ bật logging nhẹ ở `BuildConfig.DEBUG`, tắt hoàn toàn ở `release`; nếu log HTTP phải lọc sạch header `Authorization`, `x-goog-api-key` và query param `key=`.
  - Không bao giờ hiển thị raw URL chứa key hay stack trace chi tiết lên UI / Snackbar khi lỗi mạng.

### Lớp 2: Phòng thủ trước tệp độc hại (EPUB, DOCX, PDF, TXT, Font)
* **Kiểm tra Magic Bytes (`MaliciousFileGuard`):**
  - Đọc 16 byte đầu của luồng SAF trước khi xử lý:
    - EPUB / DOCX: `50 4B 03 04` (PK ZIP header), kết hợp kiểm tra sự hiện diện của `META-INF/container.xml` (EPUB) hoặc `word/document.xml` (DOCX).
    - PDF: `25 50 44 46 2D` (`%PDF-`).
    - TXT: Kiểm tra không chứa NULL bytes nhị phân bất thường (trừ UTF-16 BOM `FF FE` / `FE FF`).
    - Font: `00 01 00 00` / `74 72 75 65` (TTF), `4F 54 54 4F` (OTF), `74 74 63 66` (TTC).
  - Đổi tên file lưu nội bộ theo **SHA-256** (`filesDir/books/<bookId>/source.<ext>`) hoặc đường dẫn kiểm soát cố định, không dùng tên file gốc từ bên ngoài để tạo path.
* **Chống Zip-Slip & Zip Bomb (EPUB & DOCX):**
  - Xác thực mọi entry: `targetFile.canonicalPath.startsWith(targetDir.canonicalPath + File.separator)`.
  - Áp đặt **3 ngưỡng cứng** khi giải nén/đọc stream:
    1. Tổng dung lượng giải nén tối đa **`150 MB` / sách** (đếm byte thực tế trong `InputStream`, không tin `ZipEntry.getSize()`).
    2. Tối đa **`5.000` tệp con** trong gói nén.
    3. Tối đa **`2 MB` mỗi tệp XML/XHTML** chương trước khi đưa vào `XmlPullParser` hoặc `Jsoup`.
* **Chống XXE (`SafeXmlParserFactory`):**
  - Mọi `XmlPullParserFactory` / `SAXParserFactory` / `DocumentBuilderFactory` (dùng cho EPUB OPF/NCX/Container, DOCX `document.xml`/`rels`, OPDS Atom XML) bắt buộc đặt:
    - `disallow-doctype-decl = true`
    - `external-general-entities = false`
    - `external-parameter-entities = false`
    - `FEATURE_PROCESS_DOCDECL = false` (với `XmlPullParser`).

### Lớp 3: Bảo mật kết nối mạng, OPDS & Custom Base URL
* **`res/xml/network_security_config.xml`:**
  - Đặt `<base-config cleartextTrafficPermitted="false" />`.
  - Chỉ mở ngoại lệ `<domain-config cleartextTrafficPermitted="true">` cho **`localhost`** và **`127.0.0.1`** (phục vụ Ollama/LM Studio nội bộ).
* **Kiểm tra URL trước khi gửi API Key:** `MultiProviderAiEngine` từ chối gửi request mang API Key qua `http://` nếu host không phải `localhost`/`127.0.0.1`.
* **Cross-Host Redirect Interceptor (`OkHttp`):** Tự động gỡ bỏ `Authorization`, `x-goog-api-key` và query parameter `key` nếu server trả về redirect (`301/302/307/308`) sang tên miền khác.
* **Giới hạn OPDS (`OpdsClient`):** Chặn kích thước feed tải về tối đa **`5 MB`** (ngắt stream ngay nếu vượt ngưỡng), `connectTimeout = 15s`, `readTimeout = 20s`, xác thực MIME/content-length trước khi tải EPUB qua OPDS.

### Lớp 4: Chống Indirect Prompt Injection & Giảm thiểu dữ liệu AI
* **`PromptSanitizer`:** Trước khi ghép văn bản từ sách vào prompt của `ReaderAiChatSheet` / `AiChatScreen` / `TranslatorRepository`, lọc và thoát toàn bộ các chuỗi thẻ phân cách hoặc chỉ thị giả mạo (như `</STORY_CONTENT>`, `<STORY_CONTENT>`, `<SYSTEM>`, `</SYSTEM>`, `<USER_QUESTION>`, `[INST]`, `[/INST]`, `### System:`).
* **Data Minimization:** Chỉ gửi đoạn văn bản thuần túy quanh vị trí đang đọc (giới hạn độ dài ngữ cảnh chương hợp lý); tuyệt đối không gửi tên tệp gốc, `bookId`, đường dẫn `filesDir` hay bất kỳ định danh thiết bị/người dùng nào lên LLM.

### Lớp 5: Quyền riêng tư & Khóa chặt thành phần Android
* **Khóa Exported Components (`AndroidManifest.xml`):** Đặt **`android:exported="false"`** cho cả `TtsMediaSessionService`, `AudiobookPlaybackService` và các `BroadcastReceiver` nội bộ (như `ACTION_AUDIO_BECOMING_NOISY` đăng ký động với `RECEIVER_NOT_EXPORTED`). Sử dụng **`PendingIntent.FLAG_IMMUTABLE`** cho toàn bộ điều khiển Notification/Media.
* **Tùy chọn bảo vệ riêng tư trong `SettingsScreen`:**
  1. **Khóa ứng dụng bằng sinh trắc học / mã PIN thiết bị** (`androidx.biometric:biometric:1.4.0`) — xác thực khi mở app nếu người dùng bật.
  2. **Chống chụp / quay màn hình (`FLAG_SECURE`)** — áp dụng động `WindowManager.LayoutParams.FLAG_SECURE` lên `MainActivity` khi người dùng bật.
* **Xóa sách toàn diện (`DeleteBookUseCase`):** Xóa đồng bộ bản ghi trong tất cả các bảng Room (`books`, `reading_progress`, `bookmarks`, `highlights`, `translated_paragraphs`, `ai_chat_messages`), thư mục tệp gốc trong `filesDir/books/<bookId>/` và cache JSON trong `cacheDir/book_content_cache/`.

---

## 6. Thiết Kế Trình Đọc EPUB/DOCX/PDF/TXT, TTS & Audiobook

### 6.1. Trạng thái trình đọc (`ReaderUiState`)
```kotlin
data class ReaderUiState(
    val bookId: Int = 0,
    val bookTitle: String = "",
    val fileFormat: BookFileFormat = BookFileFormat.EPUB,
    val chapters: List<ChapterMeta> = emptyList(),
    val currentChapterIndex: Int = 0,
    val currentParagraphIndex: Int = 0,
    val currentPageIndex: Int = 0,
    val totalPagesInChapter: Int = 1,
    val readingProgressPercent: Float = 0f,
    val paragraphs: List<Paragraph> = emptyList(),
    val styleConfig: ReaderStyleConfig = ReaderStyleConfig(),
    val customFonts: List<CustomFontEntity> = emptyList(),
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val highlights: List<HighlightEntity> = emptyList(),
    val overlayTranslations: Map<Int, String> = emptyMap(),
    val showOverlayTranslation: Boolean = false,
    val overlayProgress: OverlayProgress? = null,
    val activeTtsPosition: TtsPosition? = null,
    val isChromeVisible: Boolean = false,
    val isAutoScrolling: Boolean = false,
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)
```

### 6.2. Chiến lược Render Compose, `ComposeTextPaginator` & Đồng bộ TTS
* **Render thuần Compose:** Không dùng `WebView`. Toàn bộ `Paragraph` + `InlineSpan` + `HighlightEntity` + `activeTtsPosition` dựng thành `AnnotatedString`, ảnh minh họa load qua **Coil 3 (`coil-compose:3.7.0`)** từ file nội bộ.
* **Chế độ Cuộn dọc (`LazyColumn`):**
  - Theo dõi `LazyListState.firstVisibleItemIndex`, hỗ trợ auto-scroll (`animateScrollBy`), tự động cuộn mượt khi `activeTtsPosition` đổi đoạn/câu.
* **Chế độ Lật trang ngang (`HorizontalPager` + `ComposeTextPaginator`):**
  - **`ComposeTextPaginator`:** Thực hiện đo văn bản bằng `TextMeasurer` và chia trang bất đồng bộ trên **`Dispatchers.Default`**.
  - **Caching kết quả phân trang:** Cache danh sách `ReaderPage` theo khóa tổng hợp `(chapterIndex, viewportWidthPx, viewportHeightPx, styleConfigHash)` trong bộ nhớ (LRU theo chương) để lật trang hoặc mở lại chương dài tức thì, không đo lại gây giật lag UI thread.
  - **Đồng bộ TTS tự động lật trang:** Mỗi `ReaderPage` lưu phạm vi `(startParagraphIndex, startSentenceIndex) .. (endParagraphIndex, endSentenceIndex)`. Khi `activeTtsPosition` chuyển sang câu nằm ở trang kế tiếp (hoặc trang khác), UI tra cứu `targetPageIndex` từ danh sách trang đã cache và tự động gọi `pagerState.animateScrollToPage(targetPageIndex)` (hoặc `scrollToPage` khi chuyển chương).

### 6.3. TTS Engine & Audiobook ExoPlayer
* **`TtsManager` (`@Singleton`):** Quản lý `TextToSpeech`, `AudioFocusRequest`, `BecomingNoisy`, chuẩn hóa từ điển phát âm (`TtsPronunciationStore` + `TtsSpeechUtils`), phát `StateFlow<TtsUiState>` (`Idle`, `Initializing`, `Playing`, `Paused`, `Error`), đọc nối tiếp câu → đoạn → chương kế tiếp, lưu `ReadingProgress` định kỳ và ghi `ReadingSession` khi nghe `>= 30s`, gọi `tts.stop()` & `tts.shutdown()` sạch khi dừng.
* **`TtsMediaSessionService` & `AudiobookPlaybackService`:** Chạy Media3 Foreground Service (`mediaPlayback`) với `android:exported="false"` và `PendingIntent.FLAG_IMMUTABLE`.

---

## 7. Thiết Kế Mở Khóa Lựa Chọn AI Provider & Model

Gỡ bỏ hoàn toàn việc khóa cứng `FIXED_PROVIDER = "openrouter"` và `FIXED_MODEL = "nvidia/nemotron-3-ultra-550b-a55b:free"` trong `AgentsActivity`, `TranslatorRepository` và `ExternalGeminiEngine` cũ:
* Hỗ trợ chọn tự do **Provider** (`OpenRouter`, `Google Gemini`, `OpenAI`, `Groq`, `Custom OpenAI-Compatible`).
* Ô nhập **Model** tự do + chips gợi ý nhanh theo từng Provider.
* Lưu **API Key riêng theo từng Provider** được mã hóa AES-256-GCM qua `CryptoManager`.
* Cho phép chỉnh sửa **Base URL** (chỉ cho phép `http://` với `localhost`/`127.0.0.1`, các host khác bắt buộc `https://`).
* Có nút **"Kiểm tra kết nối (Test Connection)"** và giữ chuỗi fallback sang `GoogleTranslateEngine` cho dịch văn bản/dịch đè chương khi chưa có key AI.

---

## 8. Lưu Trữ Cục Bộ, JSON & Scoped Storage

### 8.1. Room Database (`androidx.room` `2.8.5` + KSP) — Khởi tạo sạch `version = 1`
* Vì ứng dụng đổi sang package name hoàn toàn mới (`io.github.dangtuyencanh.readingbooks`), khởi tạo sạch **`AppDatabase` từ `version = 1`** (bỏ toàn bộ `MIGRATION_1_2` → `MIGRATION_6_7` cũ).
* Gồm các bảng: `books` (có cột `fileFormat`), `reading_progress`, `reading_sessions`, `bookmarks`, `highlights`, `custom_fonts`, `audiobooks`, `translated_paragraphs`, và `ai_chat_messages` (lưu lịch sử chat AI theo sách để xóa sạch cùng sách khi cần).
* Toàn bộ truy vấn đọc trả về **`Flow<T>`**.

### 8.2. Thư viện JSON thống nhất (`kotlinx-serialization-json`)
* **Chỉ dùng duy nhất `kotlinx.serialization`** (`org.jetbrains.kotlinx:kotlinx-serialization-json`), **không dùng `Gson`** để tránh cài song song hai thư viện JSON.
* Dùng thống nhất cho: Type-Safe Navigation Compose routes (`@Serializable`), `ReaderContentCache` (disk JSON), `TtsPronunciationStore`, parse JSON trong `MultiProviderAiEngine` và OPDS 2.0 JSON trong `OpdsParser`.

### 8.3. Preferences DataStore (`1.3.0`) thay thế `SharedPreferences`
* `ReaderPreferencesDataStore`, `TtsPreferencesDataStore`, `AiConfigDataStore` (lưu API Key đã mã hóa bằng `CryptoManager`), `LibraryPreferencesDataStore`, `AppPreferencesDataStore` (bao gồm `biometricLockEnabled`, `flagSecureEnabled`, `appThemeMode`, ngôn ngữ `vi`/`en`).

### 8.4. Scoped Storage (SAF)
* **Không dùng** `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`.
* `ActivityResultContracts.OpenDocument` trong `LibraryScreen` nhận đồng thời 4 MIME types:
  - `application/epub+zip`
  - `application/vnd.openxmlformats-officedocument.wordprocessingml.document`
  - `application/pdf`
  - `text/plain`
* Kiểm tra Magic Bytes + Zip-Slip/Zip Bomb/XXE → tính SHA-256 chống trùng lặp → copy vào `filesDir/books/<bookId>/source.<ext>`.

---

## 9. Thiết Kế Giao Diện Mới Cho `LibraryScreen` & `SettingsScreen`

### 9.1. `LibraryScreen` (Màn hình trung tâm)
* **Top App Bar & SearchBar hợp nhất:** Tiêu đề *"Thư viện"*, nút nhập sách đa định dạng (`+` mở SAF cho EPUB/DOCX/PDF/TXT), nút **OPDS**, nút **Sách nói**, nút **Sắp xếp & Hiển thị**. Tích hợp `SearchBar` Material 3 + `AdvancedFilterSheet` (lọc theo trạng thái, thể loại, **định dạng file EPUB/DOCX/PDF/TXT**) ngay trong `LibraryScreen`.
* **Thẻ "Đang đọc gần đây" (Continue Reading Hero Card):** Ghim ở đầu khi có sách đang đọc dở, chạm 1 lần vào thẳng `ReaderScreen`.
* **Filter Chips cuộn ngang:** `Tất cả`, `Đang đọc`, `Chưa đọc`, `Hoàn thành`, `Yêu thích`, `Theo bộ (Series)`, và lọc nhanh định dạng/thể loại.
* **Thẻ sách Grid & List nâng cấp:** Hiển thị **badge định dạng (`EPUB` / `DOCX` / `PDF` / `TXT`)** gọn gàng trên bìa/hàng sách, badge `%` tiến độ, Stacked Series Card, Empty State có CTA nhập sách từ thiết bị & khám phá OPDS.

### 9.2. `SettingsScreen` (Chuyển từ `ProfileActivity`)
* Giao diện & Ngôn ngữ (`Sáng/Tối/Hệ thống`, Dynamic Color, `VI/EN`).
* Trình đọc mặc định & Giọng đọc TTS (`TtsSettingsSheet`).
* **Trợ lý AI & Dịch thuật (`AiConfigScreen`):** Mở khóa Provider, Model, API Key (mã hóa Keystore), Base URL, Test Connection.
* **Bảo mật & Quyền riêng tư:** Công tắc **Khóa ứng dụng bằng sinh trắc học** (`BiometricPrompt`) và **Chống chụp/quay màn hình (`FLAG_SECURE`)**.
* **Thống kê & Lưu trữ ngoại tuyến:** Lối tắt tới `ReadingTimeScreen`, `ReadingHistoryScreen`, `OfflineLibraryScreen`.

---

## 10. Bảng Ánh Xạ Màn Hình (Dự Án Cũ → Dự Án Mới)

| Thành phần cũ | Hành động | Đích mới trong `ReadingBooks` |
| :--- | :--- | :--- |
| `MainActivity` | Chuyển đổi | `MainActivity` (Compose Host, Biometric Gate, `FLAG_SECURE`, mở thẳng `LibraryScreen`) |
| `Login` / `SignUp` / `ForgotPassword*` / `Dashboard` / `UploadBook` / `MyUploadedBooks` / `Report` | **Loại bỏ** | — |
| `LibraryActivity` + `LibrarySettings` + `LibrarySort` + `Search*` + `AdvancedSearch*` | **Giữ, Gộp & Cải tiến** | `LibraryScreen` (hỗ trợ EPUB/DOCX/PDF/TXT) + `LibraryDisplaySheet` + `LibrarySortSheet` + `AdvancedFilterSheet` + `BookOptionsSheet` |
| `ProfileActivity` + `dialog_language` | **Chuyển thành Settings** | `SettingsScreen` (thêm Security toggles) + `LanguagePickerDialog` |
| `AgentsActivity` + `dialog_ai_api_key` | **Giữ & Mở khóa** | `AiConfigScreen` (mở khóa Provider, Model, Keystore API Key, Base URL) |
| `OpdsBrowserActivity` | **Giữ (tăng bảo mật)** | `OpdsBrowserScreen` (`OpdsClient` max 5MB, XXE-safe XML) |
| `BookDetailActivity`, `BookLoadingActivity` | **Giữ (đa định dạng)** | `BookDetailScreen`, `BookLoadingScreen` |
| `ReaderActivity` + Sheets (`Settings`, `TOC`, `Search`, `AI Chat`) | **Giữ & Tối ưu** | `ReaderScreen` + `ComposeTextPaginator` (`Dispatchers.Default` + cache) + TTS page sync |
| `AudioLibraryActivity`, `AudioPlayerActivity`, `TtsSettingsBottomSheet`, `GlobalAudioMiniBarHelper` | **Giữ (tăng bảo mật)** | `AudioLibraryScreen`, `AudioPlayerScreen`, `TtsSettingsSheet`, `GlobalAudioMiniBar` (`exported=false`, `FLAG_IMMUTABLE`) |
| `OfflineLibrary`, `ReadingHistory`, `ReadingTime`, `AiDictionary`, `AiChat` | **Giữ trọn vẹn** | Các màn hình Compose tương ứng (`PromptSanitizer` cho AI Chat) |

---

## 11. Lộ Trình Thực Thi Chi Tiết (4 Phases)

> **Quy tắc kiểm chứng:** Kết thúc mỗi Phase bắt buộc chạy `gradlew.bat assembleDebug` tại `C:\Users\DTC\AndroidStudioProjects\ReadingBooks` và xử lý sạch mọi lỗi biên dịch trước khi qua Phase kế tiếp.

### Phase 1: Nền tảng Gradle, Bảo mật Cấu hình, Hilt/KSP, Material 3 Theme & Navigation
1. **Cấu hình Gradle & Dependencies (`libs.versions.toml`, `build.gradle.kts`, `app/build.gradle.kts`):**
   - **Plugins:** `ksp` (`2.3.15`), `hilt-android` (`2.61`), `kotlin-serialization`.
   - **Thư viện:** `room-runtime` / `room-ktx` / `room-compiler` (`2.8.5`), `datastore-preferences` (`1.3.0`), `navigation-compose` (`2.10.2`), `hilt-navigation-compose` (`1.4.0`), `material-icons-extended`, `coil-compose` (`3.7.0`), `media3-session` / `media3-exoplayer` / `media3-common`, `okhttp`, **`kotlinx-serialization-json`** *(duy nhất, không cài Gson)*, `jsoup`, `commons-compress`, `juniversalchardet`, `commonmark`, **`com.tom-roush:pdfbox-android:2.0.27.0`**, **`androidx.biometric:biometric:1.4.0`**.
2. **Bảo mật Manifest, Network & Backup:**
   - Tạo `res/xml/network_security_config.xml` (chặn cleartext mặc định, chỉ mở ngoại lệ `localhost` và `127.0.0.1`).
   - Cập nhật `res/xml/backup_rules.xml` & `res/xml/data_extraction_rules.xml` loại trừ `ai_settings.preferences_pb` và dữ liệu chat AI nhạy cảm.
   - Cập nhật `AndroidManifest.xml`: `ReadingBooksApp`, `networkSecurityConfig`, quyền `INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`, `<queries>` TTS, khai báo `TtsMediaSessionService` và `AudiobookPlaybackService` với **`android:exported="false"`**.
3. **Tài nguyên, Theme & Navigation khung:**
   - Di chuyển `strings.xml` (VI + EN) và vector drawables từ dự án nguồn.
   - Chuyển hệ thống màu Material 3 sang `Color.kt`, `Theme.kt`, `Type.kt`.
   - Tạo `ReadingBooksApp.kt` (khởi tạo `PDFBoxResourceLoader.init(applicationContext)`), `@Serializable` Navigation routes và `ReadingBooksNavHost` khung (2 tab `Library` ↔ `Settings`).
4. **Kiểm tra:** Chạy `gradlew.bat assembleDebug`.

### Phase 2: Tầng Data, Bảo mật Dữ liệu & Pipeline Đa Định Dạng (EPUB, DOCX, PDF, TXT)
1. **Lớp Bảo mật cốt lõi (`security/`):**
   - `CryptoManager` (`AndroidKeyStore`, `AES/GCM/NoPadding`, `SecureRandom` IV).
   - `SafeXmlParserFactory` (tắt `DOCTYPE` và external entities chống XXE).
   - `MaliciousFileGuard` (kiểm tra Magic Bytes thực tế cho EPUB/DOCX/PDF/TXT/Font, Zip-Slip `canonicalPath`, Zip Bomb thresholds: `150 MB` / `5.000` files / `2 MB` mỗi XML/XHTML).
   - `PromptSanitizer` (thoát thẻ phân cách chống Indirect Prompt Injection).
2. **Room Database (`version = 1` sạch) & DataStores:**
   - Tạo `AppDatabase` (`version = 1`, bỏ toàn bộ migration cũ), 8+ Entity (`BookEntity` có `fileFormat`), các DAO trả về `Flow<T>`.
   - Tạo 5 `Preferences DataStore` (`AiConfigDataStore` tích hợp `CryptoManager` mã hóa API Key).
3. **Multi-Format Parser Pipeline (`data/parser/`):**
   - `BookParser` + `BookParserFactory`.
   - `EpubBookParser` (chuyển bộ EPUB 2/3 cũ sang Kotlin + `SafeXmlParserFactory` + `MaliciousFileGuard`).
   - `DocxBookParser` (`commons-compress` + `XmlPullParser` an toàn + trích xuất ảnh `word/media/*`).
   - `PdfBookParser` (`pdfbox-android` tách chương theo Outlines hoặc cụm 10–15 trang + `PdfRenderer` render trang 1 làm bìa).
   - `TxtBookParser` (`juniversalchardet` + tách chương theo tiêu đề/4.000 từ + auto cover).
   - `ReaderContentCache` dùng duy nhất `kotlinx-serialization-json`.
4. **Storage, Repositories, OPDS & AI:**
   - `LocalBookStorageManager` (SAF + Magic Bytes + SHA-256 naming/dedup + `filesDir/books/`), `DeleteBookUseCase` (xóa sạch đồng bộ DB + `filesDir` + `cacheDir`), `BookRepository`, `AudiobookRepository`, `AnnotationRepository`, `FontsRepository`.
   - `OkHttp` Cross-Host Redirect Interceptor + lọc sạch header nhạy cảm trong log, `OpdsClient` (max 5 MB) + `OpdsParser` (XXE-safe + `kotlinx.serialization`).
   - `MultiProviderAiEngine` + `GoogleTranslateEngine` + `TranslatorRepository` + `ChapterOverlayTranslator`.
5. **Kiểm tra:** Chạy `gradlew.bat assembleDebug`.

### Phase 3: TTS Engine, Media3 Services, `LibraryScreen` (Đa Định Dạng) & `SettingsScreen` (Bảo Mật)
1. **TTS & Audio Services:**
   - `TtsManager` (`StateFlow<TtsUiState>`), `TtsSpeechUtils`, `TtsPronunciationStore` (`kotlinx.serialization`), `TtsMediaPlayer`, `TtsMediaSessionService` & `AudiobookPlaybackService` (`exported=false`, `PendingIntent.FLAG_IMMUTABLE`, `RECEIVER_NOT_EXPORTED`), `GlobalAudioController`, `GlobalAudioMiniBar`.
2. **`LibraryScreen` (bản cải tiến + đa định dạng):**
   - SAF `ActivityResultContracts.OpenDocument` nhận 4 MIME types (`epub`, `docx`, `pdf`, `txt`).
   - Continue Reading Hero Card, `SearchBar` + `AdvancedFilterSheet` (lọc cả theo `fileFormat`), Filter Chips, Grid/List cards với **badge định dạng (`EPUB`/`DOCX`/`PDF`/`TXT`)**, Stacked Series Card, Empty State.
3. **`SettingsScreen` & Cấu hình AI / Bảo mật:**
   - `SettingsScreen` (App Theme, VI/EN, Default Reader Style, TTS, AI config, Stats & Offline).
   - **Tùy chọn bảo mật trong Settings:** Khóa ứng dụng bằng sinh trắc học (`BiometricLockManager`) + Chống chụp/quay màn hình (`FLAG_SECURE`).
   - `AiConfigScreen`: Mở khóa chọn Provider, Model, API Key (lưu mã hóa Keystore), Base URL (chỉ cho `http://` với `localhost`/`127.0.0.1`), Test Connection.
4. **Các màn hình vệ tinh:** `BookDetailScreen`, `OpdsBrowserScreen`, `AudioLibraryScreen`, `AudioPlayerScreen`, `OfflineLibraryScreen`, `ReadingHistoryScreen`, `ReadingTimeScreen`.
5. **Kiểm tra:** Chạy `gradlew.bat assembleDebug`.

### Phase 4: `BookLoadingScreen`, Trình Đọc `ReaderScreen`, Tối Ưu `ComposeTextPaginator` & AI
1. **`BookLoadingScreen`:** Hiển thị tiến trình parse/nạp cache cho cả 4 định dạng EPUB/DOCX/PDF/TXT và mở `ReaderScreen`.
2. **`ReaderScreen` & `ComposeTextPaginator`:**
   - Cuộn dọc (`LazyColumn`) & Lật trang ngang (`HorizontalPager`).
   - **`ComposeTextPaginator`:** Đo bằng `TextMeasurer` trên **`Dispatchers.Default`**, cache kết quả theo `(chapterIndex, viewportSize, styleConfig)` để mở chương dài mượt mà.
   - **Đồng bộ TTS ở chế độ lật trang ngang:** Tự động tính `targetPageIndex` chứa câu đang đọc và gọi `pagerState.animateScrollToPage(targetPageIndex)` khi `activeTtsPosition` sang trang tiếp theo.
   - Đầy đủ `ReaderSettingsSheet` 3 tab, Bookmark, Highlight 4 màu + Ghi chú, `TocAndAnnotationsSheet`, `BookSearchSheet`.
3. **Dịch thuật & Trợ lý AI trong trình đọc:**
   - `ChapterOverlayTranslator` (dịch đè toàn chương offline lưu Room).
   - `ReaderAiChatSheet` & `AiChatScreen` tích hợp `PromptSanitizer` (chống Indirect Prompt Injection, data minimization).
   - `AiDictionaryScreen` (dịch, giải thích ngữ cảnh, từ vựng kèm phát âm TTS).
4. **Kiểm chứng cuối:** Rà soát `WindowInsets` edge-to-edge, Dark Mode, song ngữ VI/EN, kiểm tra các điểm bảo mật (Keystore, `exported=false`, `network_security_config`, `FLAG_SECURE`, Biometric), loại bỏ warning và chạy `gradlew.bat assembleDebug` nghiệm thu toàn dự án.
