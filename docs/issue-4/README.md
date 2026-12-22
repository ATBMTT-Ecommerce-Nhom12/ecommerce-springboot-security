# An toàn đường dẫn/tài nguyên file & Cấu hình Spring Boot

**Nhóm 12 · Đảm bảo an toàn hệ thống thông tin · 22/12/2026**

[Issue #4](https://github.com/ATBMTT-Ecommerce-Nhom12/ecommerce-springboot-security/issues/4) · Nhánh `feat/thinh-path-hardening` · Nhánh đích `dev`

## 1. Kết quả chính

Bộ ca kiểm thử an toàn tệp gồm 7 ca. Trên mã gốc, 6 ca trong số đó thất bại (ca thứ bảy được thêm sau khi vá và chỉ chạy ở bản sau). Sau khi vá, cả 7 ca đạt và toàn bộ 81 ca Maven đạt.

| Hạng mục | Trước | Sau | Bằng chứng |
| --- | --- | --- | --- |
| Maven test toàn bộ | 74 ca, 1 thất bại | 81 ca, 0 thất bại | [Trước](before/maven-test.txt) · [Sau](after/maven-test.txt) |
| Kiểm thử an toàn tệp | 6/6 thất bại | 7/7 đạt | [Trước](before/upload-security.txt) · [Sau](after/maven-test.txt) |
| Bản dựng React (Vite 7.3.7) | — | Thành công, 2.081 mô-đun | [Sau](after/frontend-build.txt) |

Các bằng chứng ở trên được ghi trên bản mã có sẵn trong thư mục làm việc. Khi đồng bộ với nhánh `feat/thinh-path-hardening` trên GitHub (đã chứa phần access control ở `d5f4886`), bản vá được áp lại thích ứng và chạy lại trên cây mã mới: 8 ca Maven đạt (1 ca khởi tạo ứng dụng và 7 ca an toàn tệp), bản dựng React thành công. Nhánh remote chưa có các lớp access control test nên số ca ở đó ít hơn.

Ca thất bại có sẵn trước khi sửa là `OwnershipTest.ownerCreatesBorrowWithLinkedRecords`: yêu cầu thiếu trường `dueDate` bắt buộc nên bị trả 400. Cùng với lỗi biên dịch ở `GlobalExceptionHandler` và `RequestBorrowService`, đây là những lỗi có sẵn trong bản mã nhận được, được sửa để bộ kiểm thử chạy được. Không ca nào trong số đó liên quan tới nội dung bảo mật của thay đổi này.

## 2. CVE tham chiếu và cách áp dụng

Các CVE dưới đây dùng để đối chiếu nguyên nhân và cách khắc phục. Điểm CVSS thuộc về sản phẩm trong từng hồ sơ CVE, chưa có cơ sở gán các mã hoặc điểm này cho ứng dụng của nhóm.

| CVE | Công bố | Điểm và phân loại | Phạm vi và bản sửa | Áp dụng ở đây |
| --- | --- | --- | --- | --- |
| [CVE-2024-38819](https://spring.io/security/cve-2024-38819/) | 17/10/2024 | CVSS 3.1 **7,5** cao, CWE-22 | Spring Framework 5.3.0–5.3.40, 6.0.0–6.0.24, 6.1.0–6.1.13; sửa ở 6.1.14 | Đường dẫn tài nguyên không được tin từ tên tệp do người dùng gửi |
| [CVE-2025-24813](https://nvd.nist.gov/vuln/detail/cve-2025-24813) | 10/03/2025 | CVSS 3.1 **9,8** nghiêm trọng, CWE-22/CWE-502 | Apache Tomcat 9.0.0.M1–9.0.98, 10.1.0-M1–10.1.34, 11.0.0-M1–11.0.2; sửa ở 9.0.99, 10.1.35, 11.0.3 | Ghi tệp qua servlet mặc định; dự án không bật servlet mặc định ghi tệp |
| [CVE-2025-41249](https://spring.io/security/cve-2025-41249/) | 15/09/2025 | CVSS 3.1 **7,5** cao, CWE-285 | Spring Framework 6.2.x < 6.2.11, 6.1.x < 6.1.23; sửa ở 6.2.11 | `@EnableMethodSecurity` được dùng; cần giữ kiểm tra ở URL lẫn Service |
| [CVE-2025-55163](https://github.com/netty/netty/security/advisories/GHSA-prj3-ccx8-p6x4) | 13/08/2025 | CVSS 4.0 **8,2** cao, CVSS 3.1 7,5 | Netty < 4.1.124.Final, < 4.2.4.Final | Giới hạn kích thước yêu cầu trước khi đọc tệp |
| [CVE-2025-48924](https://nvd.nist.gov/vuln/detail/cve-2025-48924) | 11/07/2025 | CVSS 3.1 **5,3** trung bình, CWE-674 | `commons-lang3` 3.0–3.17.0; sửa ở 3.18.0 | Ghim `commons-lang3.version=3.18.0` trong `pom.xml` |

## 3. Lỗ hổng tìm thấy trong mã nguồn

1. **Không kiểm tra tệp tải lên.** `ImageUploadController` chuyển nguyên `MultipartFile` sang `CloudinaryService`; loại tệp, kích thước và nội dung đều do phía client khai báo. `resource_type` được đặt là `auto` nên Cloudinary chấp nhận cả tệp không phải ảnh.
2. **Tên tệp không được kiểm soát.** Tên do client gửi (`..\..\evil.png`) được dùng nguyên; không có bước tách đoạn đường dẫn hay loại ký tự điều khiển.
3. **Rò rỉ thông tin qua lỗi.** Controller trả `"Upload failed: " + e.getMessage()`, lộ đường dẫn nội bộ và chi tiết của dịch vụ lưu trữ.
4. **Không giới hạn kích thước multipart.** `application.yaml` không đặt `spring.servlet.multipart.max-file-size`; tệp lớn được đọc hết vào bộ nhớ trước khi gửi đi.
5. **Cấu hình lộ bí mật.** Mật khẩu MySQL và bộ khóa Cloudinary (`api_secret`) được ghi thẳng trong mã nguồn; `show-sql` bật ở mọi môi trường.
6. **Trang lỗi mặc định lộ chi tiết.** Cấu hình `server.error.*` để mặc định nên phản hồi lỗi có thể chứa thông điệp ngoại lệ, stack trace và binding error.
7. **Khóa JWT ghi cứng.** `jwt.signer_key` nằm trong `application.yaml` đã commit, nên bất kỳ ai có mã nguồn đều ký được token hợp lệ.

## 4. Cách khắc phục

- [FileSafety](../../quan_ly_thiet_bi_muon/backend/src/main/java/com/thietbi247/backend/service/FileSafety.java): một nơi duy nhất kiểm tra tệp. Danh sách loại cho phép (`png`, `jpeg`, `gif`, `webp`), chặn trên 5 MB, và đối chiếu **chữ ký byte** đầu tệp với loại khai báo. Tên tệp có dấu phân cách đường dẫn bị từ chối; ký tự điều khiển và zero-width bị loại bỏ, độ dài tối đa 200.
- [CloudinaryService](../../quan_ly_thiet_bi_muon/backend/src/main/java/com/thietbi247/backend/service/CloudinaryService.java): gọi `FileSafety` trước khi đọc byte; `resource_type` cố định là `image`; lỗi được log ở phía máy chủ với tên tệp đã làm sạch và trả `FILE_STORAGE_FAILED`, không kèm văn bản ngoại lệ.
- [ChatAIService](../../quan_ly_thiet_bi_muon/backend/src/main/java/com/thietbi247/backend/service/ChatAIService.java): cùng quy tắc `FileSafety` cho ảnh gửi tới AI, nên không còn đường vòng qua `chat_AI`.
- [GlobalExceptionHandler](../../quan_ly_thiet_bi_muon/backend/src/main/java/com/thietbi247/backend/exception/GlobalExceptionHandler.java): `AppException` trả đúng HTTP status của mã lỗi (trước đây luôn 400), `MaxUploadSizeExceededException` thành 413, thiếu phần multipart thành 400, mọi ngoại lệ khác thành 500 chung chung có log nội bộ.
- [application.yaml](../../quan_ly_thiet_bi_muon/backend/src/main/resources/application.yaml): `multipart.max-file-size: 5MB`, `max-request-size: 6MB`; thông tin đăng nhập MySQL, `JWT_SIGNER_KEY` và khóa Cloudinary lấy từ biến môi trường; `show-sql` mặc định tắt; `server.error.include-*` đặt `never`.
- [CloudinaryConfig](../../quan_ly_thiet_bi_muon/backend/src/main/java/com/thietbi247/backend/config/CloudinaryConfig.java): nhận khóa qua `@Value` từ biến môi trường, cảnh báo khi thiếu thay vì dùng khóa ghi cứng.
- [pom.xml](../../quan_ly_thiet_bi_muon/backend/pom.xml): ghim `commons-lang3 3.18.0`; thêm H2 và `spring-security-test` cho phạm vi test.

| Mã lỗi | HTTP | Ý nghĩa |
| --- | --- | --- |
| `FILE_MISSING` | 400 | Không có tệp hoặc tệp rỗng |
| `FILE_NAME_INVALID` | 400 | Tên tệp rỗng, quá dài hoặc chứa dấu phân cách đường dẫn |
| `FILE_TYPE_NOT_ALLOWED` | 415 | Loại khai báo không có trong danh sách cho phép, hoặc byte không khớp loại khai báo |
| `FILE_TOO_LARGE` | 413 | Vượt 5 MB, kiểm tra ở cả `FileSafety` lẫn multipart của container |
| `FILE_UNREADABLE` | 400 | Không đọc được nội dung tệp |
| `FILE_STORAGE_FAILED` | 500 | Dịch vụ lưu trữ lỗi; chi tiết chỉ nằm trong log máy chủ |
| `UNCATEGORIZED_EXCEPTION` | 500 | Ngoại lệ ngoài dự kiến, nội dung chung chung |
## 5. Kịch bản kiểm thử

Tệp [FileUploadSecurityTest](../../quan_ly_thiet_bi_muon/backend/src/test/java/com/thietbi247/backend/security/FileUploadSecurityTest.java) dùng `Cloudinary` giả lập, lớp sản phẩm vẫn là lớp thật.

| Ca | Yêu cầu | Mong đợi | Trước | Sau |
| --- | --- | --- | --- | --- |
| `nonImageUploadIsRejected` | `file=note.txt`, `text/plain` | 415 | 200 | 415 |
| `oversizedImageIsRejected` | `file=big.png`, 6 MB | 413 | 200 | 413 |
| `traversalFileNameIsRejected` | `file=..\..\evil.png` | 400 | 200 | 400 |
| `declaredImageWithNonImageBytesIsRejected` | khai báo `image/png`, nội dung `<script>` | 415 | (thêm sau khi vá) | 415 |
| `uploadFailureDoesNotLeakInternalDetails` | Cloudinary ném lỗi chứa `/srv/secret` | 500, không lộ chuỗi | 500 kèm `/srv/secret` | 500 chung |
| `chatRejectsNonImageFile` | `chat_AI` với `script.html` | 415 | 200 | 415 |
| `chatRejectsUnknownContentType` | `chat_AI` với tệp không có content type | 415 | 200 | 415 |

## 6. Chạy lại

Yêu cầu JDK 17 hoặc 21 và Node tương thích Vite 7.

```powershell
Push-Location .\quan_ly_thiet_bi_muon\backend
try {
    .\mvnw.cmd test
    if ($LASTEXITCODE -ne 0) { throw 'Backend tests failed' }
} finally {
    Pop-Location
}

Push-Location .\quan_ly_thiet_bi_muon\frontend
try {
    npm ci --legacy-peer-deps
    if ($LASTEXITCODE -ne 0) { throw 'Frontend install failed' }
    npm run build
    if ($LASTEXITCODE -ne 0) { throw 'Frontend build failed' }
} finally {
    Pop-Location
}
```

Chạy riêng bộ ca an toàn tệp: `.\mvnw.cmd "-Dtest=FileUploadSecurityTest" test`.

## 7. Lưu ý khi tích hợp

- **Xoay khóa ngay.** `cloudinary.api_secret`, `jwt.signer_key` và mật khẩu MySQL từng nằm trong mã nguồn, nên coi như đã lộ. Cần tạo lại khóa Cloudinary và khóa JWT mới, đặt qua `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET`, `JWT_SIGNER_KEY`, cùng `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`.
- **Không có thông tin xác thực trong tài liệu hay Git.** Biến môi trường không được đưa vào tệp cấu hình đã commit.
- Kết quả chạy trên H2 (chế độ MySQL). Cần chạy lại trên MySQL thật khi tích hợp với môi trường nhóm. Chưa kiểm thử dịch vụ AI hay Cloudinary thật vì bộ kiểm thử không gọi dịch vụ ngoài.
- Giới hạn 5 MB là giá trị chọn cho ảnh thiết bị; chỉnh đồng thời ở `FileSafety.MAX_IMAGE_BYTES` và `spring.servlet.multipart.max-file-size`.
