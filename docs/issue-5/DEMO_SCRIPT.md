# Kịch bản Trình diễn (Demo) Bảo mật – Issue #5 (Nhóm 12)

Tài liệu này hướng dẫn từng bước trình diễn trực tiếp các hạng mục bảo mật của **Issue #5**: chuẩn hóa đường dẫn (`Path.normalize()`), khóa điểm cuối quản trị và Actuator, ghi nhật ký bảo mật theo thời gian thực và kiểm thử hồi quy trên hệ thống `ThietBi247` (`http://localhost:8081/thietbi247`).

---

## 1. Chuẩn bị môi trường trước khi trình diễn

1. **Khởi động cơ sở dữ liệu MySQL** (cơ sở dữ liệu `thietbi247`) và thiết lập thư mục gốc cho phép lưu tệp:
   ```powershell
   $env:APP_STORAGE_DIR = "D:\1\ecommerce-springboot-security\quan_ly_thiet_bi_muon\backend\uploads"
   ```
2. **Tạo một tệp mẫu hợp lệ** nằm trong thư mục gốc để so sánh giữa tải tệp hợp lệ và tấn công vượt thư mục gốc:
   ```powershell
   New-Item -ItemType Directory -Force -Path "quan_ly_thiet_bi_muon\backend\uploads" | Out-Null
   Set-Content -Path "quan_ly_thiet_bi_muon\backend\uploads\huong-dan.txt" -Value "Huong dan su dung he thong ThietBi247"
   ```
3. **Khởi chạy máy chủ Backend Spring Boot:**
   - **Cách 1 (dùng MySQL thật):**
     ```powershell
     cd quan_ly_thiet_bi_muon\backend
     .\mvnw.cmd spring-boot:run
     ```
   - **Cách 2 (chạy nhanh bằng cơ sở dữ liệu H2 trong RAM, không cần cài MySQL):**
     ```powershell
     cd quan_ly_thiet_bi_muon\backend
     .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=demo-h2"
     ```
4. **Mở một cửa sổ PowerShell thứ hai để theo dõi nhật ký bảo mật trực tiếp:**
   ```powershell
   Get-Content -Path "quan_ly_thiet_bi_muon\backend\logs\security-audit.log" -Wait
   ```
5. **Tài khoản mẫu sử dụng khi trình diễn:**
   - Tài khoản quản trị viên mặc định: `admin` / `admin`
   - Tài khoản nhân viên mẫu: `nv_demo` / `Password123!` (vai trò `EMPLOYEE`, do quản trị viên tạo sẵn)

---

## 2. Các bước trình diễn đối chiếu Trước / Sau

### Phần A: Khóa quyền đường dẫn quản trị và Spring Boot Actuator

1. **Khách chưa đăng nhập thử tạo mới danh mục quản trị (`POST /api/admin/category`):**
   ```powershell
   curl.exe -i -X POST http://localhost:8081/thietbi247/api/admin/category `
     -H "Content-Type: application/json" `
     -d "{\"category_name\":\"DanhMucTraiPhep\",\"status\":true}"
   ```
   - **Trước khi sửa:** Trả về `201 Created` và ghi thẳng danh mục mới vào cơ sở dữ liệu.
   - **Sau khi sửa:** Bị chặn với mã `401 Unauthorized`; cửa sổ nhật ký hiện ngay dòng cảnh báo `UNAUTHORIZED_ACCESS` với `actor=anonymous`.

2. **Kiểm tra khóa quyền Spring Boot Actuator:**
   ```powershell
   # Kiểm tra trạng thái sống công khai: chỉ trả {"status":"UP"}, không lộ chi tiết nội bộ
   curl.exe -i http://localhost:8081/thietbi247/actuator/health

   # Khách chưa đăng nhập gọi /actuator/info và /actuator/env -> bị chặn 401
   curl.exe -i http://localhost:8081/thietbi247/actuator/info
   curl.exe -i http://localhost:8081/thietbi247/actuator/env
   ```
   - Đăng nhập lấy mã xác thực cho **Quản trị viên** (`$ADMIN_TOKEN`) và **Nhân viên** (`$EMP_TOKEN`):
   ```powershell
   $ADMIN_TOKEN = (Invoke-RestMethod -Method Post -Uri "http://localhost:8081/thietbi247/api/auth/token" `
     -ContentType "application/json" -Body '{"username":"admin","password":"admin"}').data.token

   $EMP_TOKEN = (Invoke-RestMethod -Method Post -Uri "http://localhost:8081/thietbi247/api/auth/token" `
     -ContentType "application/json" -Body '{"username":"nv_demo","password":"Password123!"}').data.token
   ```
   - Dùng mã xác thực của **Nhân viên** gọi `/actuator/info`, `/actuator/env`, `/api/admin/approval`:
     ```powershell
     curl.exe -i http://localhost:8081/thietbi247/actuator/env -H "Authorization: Bearer $EMP_TOKEN"
     curl.exe -i http://localhost:8081/thietbi247/api/admin/approval -H "Authorization: Bearer $EMP_TOKEN"
     ```
     - **Trước khi sửa:** `/actuator/env` trả `200 OK` làm lộ cấu hình hệ thống; `/api/admin/approval` trả mã `400`.
     - **Sau khi sửa:** Đều bị chặn với mã `403 Forbidden` và ghi nhận dòng nhật ký `ACCESS_DENIED` mức `HIGH` kèm tên tài khoản `nv_demo`.
   - Dùng mã xác thực của **Quản trị viên** kiểm tra lại:
     ```powershell
     curl.exe -i http://localhost:8081/thietbi247/actuator/info -H "Authorization: Bearer $ADMIN_TOKEN"
     curl.exe -i http://localhost:8081/thietbi247/actuator/env -H "Authorization: Bearer $ADMIN_TOKEN"
     ```
     - **Kết quả mong đợi:** `/actuator/info` trả `200 OK`; `/actuator/env` và `/actuator/beans` trả `404 Not Found` do đã bị tắt ở cấu hình hệ thống.

---

### Phần B: Chuẩn hóa đường dẫn (`Path.normalize()`) và kiểm duyệt tệp tin

1. **Tải tệp hợp lệ nằm trong thư mục gốc cho phép:**
   ```powershell
   curl.exe -i "http://localhost:8081/thietbi247/api/files/download?name=huong-dan.txt" `
     -H "Authorization: Bearer $ADMIN_TOKEN"
   ```
   - **Kết quả mong đợi:** Trả `200 OK`, có tiêu đề chống đoán kiểu tệp `X-Content-Type-Options: nosniff` và trả đúng nội dung tệp hướng dẫn.

2. **Thử tấn công vượt thư mục gốc (`../../etc/passwd` hoặc `..\application.yaml`):**
   ```powershell
   curl.exe -i "http://localhost:8081/thietbi247/api/files/download?name=../../etc/passwd" `
     -H "Authorization: Bearer $ADMIN_TOKEN"
   ```
   - **Sau khi sửa:** Bị từ chối ngay với mã `400 Bad Request` (`"code": 1011, "message": "Invalid or unsafe file path"`) và cửa sổ nhật ký ghi sự kiện `PATH_TRAVERSAL_ATTEMPT` mức `HIGH`.

3. **Thử tải lên tệp mã độc không đúng định dạng ảnh (`POST /api/images/upload`):**
   ```powershell
   Set-Content -Path "$env:TEMP\shell.jsp" -Value "<% out.println(1); %>"
   curl.exe -i -X POST http://localhost:8081/thietbi247/api/images/upload `
     -H "Authorization: Bearer $ADMIN_TOKEN" `
     -F "file=@$env:TEMP\shell.jsp"
   ```
   - **Trước khi sửa:** Ngay cả nhân viên thường cũng tải được tệp tên `../../etc/passwd.jsp` thẳng lên Cloudinary (`200 OK`).
   - **Sau khi sửa:** Bị chặn ngay với mã `400 Bad Request` (`"code": 1012`) trước khi gửi lên Cloudinary và ghi nhật ký `MALICIOUS_FILE_UPLOAD` mức `HIGH`.

---

### Phần C: Nhật ký bảo mật cho truy cập trái phép và dữ liệu đầu vào bất thường

1. **Đăng nhập sai mật khẩu (chứng minh không rò rỉ mật khẩu vào nhật ký):**
   ```powershell
   curl.exe -i -X POST http://localhost:8081/thietbi247/api/auth/token `
     -H "Content-Type: application/json" `
     -d "{\"username\":\"admin\",\"password\":\"MatKhauSai999!\"}"
   ```
   - **Sau khi sửa:** Trả `401 Unauthorized`; tệp `security-audit.log` ghi `AUTH_LOGIN_FAILURE` cho tài khoản `admin` và **tuyệt đối không chứa** chuỗi `MatKhauSai999!`.

2. **Gửi mã JWT giả mạo:**
   ```powershell
   curl.exe -i http://localhost:8081/thietbi247/api/admin/approval `
     -H "Authorization: Bearer eyJhbGciOiJIUzUxMiJ9.eyJzdWIiOiJhZG1pbiJ9.chukygia"
   ```
   - **Sau khi sửa:** Trả `401 Unauthorized` và ghi đồng thời `AUTH_INVALID_TOKEN` và `UNAUTHORIZED_ACCESS` (không ghi chuỗi token thô).

3. **Gửi tham số chứa dấu hiệu tấn công SQL Injection và XSS:**
   ```powershell
   curl.exe -i "http://localhost:8081/thietbi247/api/admin/device?q=' OR '1'='1' --&filter=<script>alert(1)</script>"
   ```
   - **Sau khi sửa:** Cửa sổ nhật ký lập tức xuất hiện 2 cảnh báo `SUSPICIOUS_INPUT` mức `HIGH` cho dấu hiệu chèn mã SQL và mã kịch bản XSS.

---

### Phần D: Chạy kiểm thử hồi quy tự động toàn bộ hệ thống

Chạy một câu lệnh duy nhất để chứng minh **17/17 ca kiểm thử bảo mật và luồng nghiệp vụ chính** (xem danh mục/thiết bị, đăng nhập, tạo phiếu mượn, phê duyệt, báo lỗi, trả thiết bị, đăng xuất) đều đạt:

```powershell
cd quan_ly_thiet_bi_muon\backend
.\mvnw.cmd test
```

- **Kết quả kỳ vọng:** `Tests run: 17, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`.
