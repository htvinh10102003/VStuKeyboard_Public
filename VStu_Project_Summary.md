# ⌨️ VStuKeyboard - Project Overview

VStuKeyboard là một ứng dụng bàn phím thông minh dựa trên mã nguồn mở FlorisBoard, được tích hợp AI dịch thuật thời gian thực và hệ thống đồng bộ đám mây cá nhân hóa.

---

## 🚀 Công Nghệ Sử Dụng (Tech Stack)

- **Ngôn ngữ:** Kotlin & Jetpack Compose (UI)
- **Lõi bàn phím:** FlorisBoard Core
- **AI Dịch thuật:** Google ML Kit Translation (Hỗ trợ dịch Offline)
- **Backend/Cloud:** Firebase (Authentication, Cloud Storage, Google Services)
- **Quản lý tài khoản:** Google Sign-In

---

## ✨ Các Tính Năng Đã Triển Khai

### 1. Bộ Gõ Tiếng Việt Telex (Customized)
- Đã can thiệp vào lõi để xử lý tiếng Việt chuẩn xác hơn theo nhu cầu người dùng.

### 2. Dịch Thuật Thời Gian Thực (Live Translate)
- **Vị trí:** Tích hợp trực tiếp trên Smartbar (biểu tượng Google Translate).
- **Cơ chế:** "Magic Replace" – Gõ văn bản → Bấm dịch → Tự động thay thế bằng bản dịch trong ô nhập liệu.
- **Hỗ trợ ngôn ngữ:** Anh, Trung, Nhật, Hàn, Pháp, Nga...
- **Tự động chuyển ngôn ngữ:** Theo cài đặt hệ thống (Anh/Việt).
- **File quan trọng:**
    - `VStuTranslator.kt`
    - `TranslationInputView.kt`

### 3. Hệ Thống Tài Khoản (Firebase Auth)
- Đăng nhập bằng Google Sign-In.
- `UserProfileCard` hiển thị thông tin người dùng.
- Dashboard thống kê:
    - Số từ đã gõ
    - Số Sticker hiện có
- **File quan trọng:**
    - `UserProfileCard.kt`
    - `HomeScreen.kt`

### 4. Đồng Bộ Đám Mây (Cloud Sync)
- Lưu trữ Sticker trên Firebase Cloud Storage.
- Phân quyền theo `uid`.
- Chỉ chủ tài khoản mới đọc/ghi dữ liệu của mình.
- Nút “Đồng bộ từ Cloud”.
- **File quan trọng:** `StickerSyncManager.kt`

### 5. Quản Lý Sticker (Sticker Manager)
- Thêm Sticker cá nhân.
- Hỗ trợ ảnh nền trong suốt (Transparent background).

---

## 📂 Cấu Trúc File Đã Chỉnh Sửa

| File | Chức năng |
|------|------------|
| `VStuTranslator.kt` | Lõi xử lý AI dịch thuật ML Kit |
| `TranslationInputView.kt` | Giao diện ô gõ dịch thuật |
| `Smartbar.kt` | Tích hợp nút dịch thuật |
| `UserProfileCard.kt` | Hiển thị thông tin user |
| `HomeScreen.kt` | Màn hình cài đặt chính |
| `StickerSyncManager.kt` | Logic đồng bộ Firebase |
| `build.gradle.kts` | Khai báo ML Kit, Firebase, Google Auth |
| `strings.xml` | Từ điển đa ngôn ngữ |

---

## 🛠️ Lưu Ý Cấu Hình (Cho Developer)

- **Firebase:**
    - Cần `google-services.json` trong `/app`
    - Thêm SHA-1 vào Firebase Console
- **Google Sign-In:**
    - Cập nhật Web Client ID trong `UserProfileCard.kt`
- **Permissions:**
    - `INTERNET`
    - `ACCESS_NETWORK_STATE`
- **Firebase Storage Rules:**
    - Chỉ cho phép `auth != null`
    - Truy cập thư mục theo `uid`

---

## 📂 Cấu Trúc Dự Án (Project Architecture)

├── build.gradle.kts                # File cấu hình build Gradle cấp root
├── settings.gradle.kts             # Định nghĩa các module trong project
├── gradle.properties               # Cấu hình biến môi trường cho Gradle
├── lint.xml, proguard-rules.pro    # Cấu hình kiểm tra lỗi và thu gọn code
├── VStu_Project_Summary.md         # File tóm tắt project
├── gradle/
│   ├── libs.versions.toml          # Quản lý phiên bản thư viện tập trung
│   └── wrapper/                    # Gradle wrapper
├── fastlane/                       # Script tự động hóa build & deploy (CH Play)
├── utils/                          # Các script Python hỗ trợ build/tạo data
│
├── app/                            # MODULE CHÍNH CỦA ỨNG DỤNG
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml # Khai báo app, quyền, và InputMethodService
│       │   ├── assets/             # Dữ liệu tĩnh của bàn phím
│       │   │   ├── ime/
│       │   │   │   ├── dict/       # Từ điển mặc định
│       │   │   │   ├── keyboard/   # Layout các ngôn ngữ (layout json)
│       │   │   │   ├── media/      # Emoji & Emoticon data
│       │   │   │   └── theme/      # Các theme có sẵn (.json)
│       │   │   ├── vstu_dictionary.json # [Đặc chế] Từ điển VStu
│       │   │   └── selfie_segmenter.tflite # Model AI xử lý ảnh/camera
│       │   ├── res/                # Tài nguyên giao diện (Android)
│       │   │   ├── drawable/       # Icons
│       │   │   ├── layout/         # XML Layouts
│       │   │   ├── mipmap/         # App icons
│       │   │   ├── values/         # strings.xml, colors.xml (Đa ngôn ngữ)
│       │   │   └── xml/            # Cấu hình phương thức nhập (method.xml)
│       │   └── kotlin/dev/patrickgold/florisboard/ # MÃ NGUỒN CHÍNH
│       │       ├── FlorisApplication.kt            # Lớp Application
│       │       ├── FlorisImeService.kt             # Lớp CORE: Bàn phím chính
│       │       ├── FlorisSpellCheckerService.kt    # Dịch vụ kiểm tra chính tả
│       │       ├── app/                            # Màn hình cài đặt App (Jetpack Compose)
│       │       ├── ime/                            # Logic nội bộ của bàn phím
│       │       │   ├── clipboard/                  # Quản lý bộ nhớ tạm
│       │       │   ├── core/                       # Quản lý Subtype (Ngôn ngữ)
│       │       │   ├── dictionary/                 # Engine từ điển
│       │       │   ├── editor/                     # Xử lý kết nối với ô nhập liệu
│       │       │   ├── keyboard/                   # Render Layout, tính toán phím
│       │       │   ├── media/                      # Xử lý Emoji, Sticker
│       │       │   ├── nlp/                        # Xử lý ngôn ngữ tự nhiên
│       │       │   ├── smartbar/                   # Thanh công cụ bên trên bàn phím
│       │       │   ├── text/                       # Logic gõ text (Swipe, Telex...)
│       │       │   ├── theme/                      # Áp dụng Theme
│       │       │   ├── translation/                # Tính năng dịch AI
│       │       │   └── window/                     # Quản lý cửa sổ bàn phím
│       │       └── lib/                            # Các thư viện nội bộ
│       └── test/ & androidTest/    # Các file viết Unit Test
│
├── lib/                            # CÁC MODULE THƯ VIỆN DÙNG CHUNG
│   ├── android/                    # Context, Settings, Toast, Vibrator...
│   ├── color/                      # Material You, Color mappings
│   ├── compose/                    # Các hàm UI tái sử dụng
│   ├── kotlin/                     # Các tiện ích mở rộng
│   ├── native/                     # TÍNH NĂNG XỬ LÝ LÕI BẰNG RUST/C++
│   │   └── src/main/rust/          # Mã nguồn Rust (Cargo.toml, lib.rs)
│   └── snygg/                      # ENGINE THEME (Snygg)
│
└── benchmark/                      # Module đo lường hiệu năng

---

## 🚩 Lộ Trình Tiếp Theo (Roadmap)

- [ ] Triển khai Word Counter thực tế
- [ ] Tối ưu tốc độ tải Sticker (Caching)
- [ ] Thêm gợi ý từ thông minh dựa trên hành vi người dùng

---

© VStuKeyboard Project
