# MotTube

App Android dùng cá nhân để nghe nhạc và xem video YouTube: không quảng cáo, phát nền, đăng nhập tài khoản và dùng playlist của tài khoản.

MotTube là bản đổi tên của [Metrolist](https://github.com/MetrolistGroup/Metrolist) 14.2.1, theo giấy phép [GPL-3.0](LICENSE). Phần xem video, phát nhạc và đăng nhập là của nhóm Metrolist. Tài liệu kỹ thuật gốc nằm trong [docs](docs/README.md).

## Khác bản gốc

- Trang chủ có nút chuyển **Xem** và **Nghe**. Phần Xem tìm được mọi video YouTube, có trang kênh, trang danh sách phát, video xem dở và video mới của kênh bạn theo dõi.
- Kênh theo dõi và vị trí xem dở lưu trên máy, không cần tài khoản Google. Chúng chưa nằm trong file sao lưu của app.
- Video thường không tính vào lịch sử nghe nhạc. Trên màn hình khoá có thêm nút tua lùi và tua tới.
- Vuốt app khỏi danh sách gần đây thì vẫn phát tiếp. Đổi lại được trong phần cài đặt phát nhạc.
- Tên, biểu tượng và mã ứng dụng `com.mottube.app` (bản debug là `com.mottube.app.debug`).
- Tắt phần tự cập nhật, vì nó sẽ mời cài gói của Metrolist.
- Bỏ Gradle Build Scan và các workflow của dự án gốc.

## Lấy APK

Mỗi lần đẩy lên `main` hoặc nhánh `mottube-…`, workflow **Build APK** tạo APK. Mở tab **Actions**, chọn lần chạy mới nhất, rồi tải **MotTube-debug** ở cuối trang.

Bản debug mỗi lần được ký bằng một khoá tạm khác nhau, nên phải gỡ bản cũ trước khi cài bản mới và đăng nhập lại.

## Bản release ký bằng khoá riêng

Thêm bốn mục trong **Settings > Secrets and variables > Actions**, rồi chạy lại workflow để có thêm **MotTube-release**:

| Tên | Giá trị |
| --- | --- |
| `KEYSTORE_BASE64` | nội dung file keystore đã mã hoá base64 |
| `KEYSTORE_PASSWORD` | mật khẩu keystore |
| `KEY_ALIAS` | tên khoá |
| `KEY_PASSWORD` | mật khẩu khoá |

Không đưa file keystore hay mật khẩu vào repo.

## Build trên máy

Cần JDK 25, Android SDK 37 và các submodule:

```
git submodule update --init --recursive
./gradlew :androidApp:assembleStandardDebug
```
