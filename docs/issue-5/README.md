# [Task 5] Nhật ký bảo mật, chuẩn hóa đường dẫn, khóa Actuator & Kiểm thử hồi quy Trước/Sau

**Nhóm 12 · Môn Đảm bảo an toàn hệ thống thông tin · 16/12/2026**  
[Issue #5](https://github.com/ATBMTT-Ecommerce-Nhom12/ecommerce-springboot-security/issues/5) · Nhánh làm việc: `feat/txt-test-logs` · Nhánh đích: `dev`

---

## 1. Tóm tắt kết quả

| Hạng mục | Trước khi sửa | Sau khi sửa | Bằng chứng |
| --- | --- | --- | --- |
| Chuẩn hóa đường dẫn (`Path.normalize()`) & kiểm soát thư mục gốc | Chưa có kiểm tra; tên tệp `../../etc/passwd.jsp` đi thẳng qua bộ điều khiển lên Cloudinary (`HTTP 200`) | Chặn tuyệt đối `../`, `..\`, `%2e%2e`, ký tự rỗng (`null byte`), đường dẫn tuyệt đối, liên kết tượng trưng vượt thư mục gốc và tệp ảnh giả mạo chữ ký đầu tệp (`HTTP 400`) | [Bản ghi trước khi sửa](before/baseline-before.txt) · [Bản ghi sau khi sửa](after/test-after.txt) |
| Khóa quyền đường dẫn quản trị & Actuator | Khách chưa đăng nhập tạo được danh mục qua `POST /api/admin/category` (`HTTP 201`); nhân viên (`EMPLOYEE`) đọc được `/actuator/env` (`HTTP 200`) và `/actuator/beans` (`195 KB`) | Khóa chặt `POST /api/admin/**`, `/api/images/upload`, `/actuator/**` cho quản trị viên (`ROLE_ADMIN`); tắt hoàn toàn `env`, `beans`, `mappings`, `heapdump`; `/actuator/health` chỉ trả trạng thái cơ bản `{"status":"UP"}` | [Bản ghi trước khi sửa](before/baseline-before.txt) · [Bản ghi sau khi sửa](after/test-after.txt) |
| Nhật ký bảo mật (`SECURITY_AUDIT`) | `0` bản ghi bảo mật cho các hành vi vượt quyền, đăng nhập sai, mã thông báo lỗi, chèn mã độc hoặc leo thang thư mục | Tự động ghi nhận 9 loại sự kiện bảo mật có cấu trúc ra tệp `logs/security-audit.log` và màn hình dòng lệnh, chống chèn dòng giả mạo nhật ký, không lưu mật khẩu hay mã JWT thô | [Nhật ký bảo mật mẫu](after/security-audit-sample.log) |
| Kiểm thử hồi quy & biên dịch Maven | Chỉ có 1 bài kiểm thử khởi tạo ngữ cảnh rỗng | **17/17 ca kiểm thử đạt** (`0` thất bại, `0` lỗi, `0` bỏ qua), bao gồm toàn bộ luồng nghiệp vụ chính từ đầu đến cuối | [Kết quả chạy Maven](after/test-after.txt) |

---

## 2. Phân loại lỗ hổng & Tiêu chuẩn bảo mật áp dụng

- **CWE-22 (Lỗi leo thang đường dẫn thư mục):** Áp dụng chuẩn hóa đường dẫn bằng `Path.normalize()`, xác minh nghiêm ngặt đường dẫn sau chuẩn hóa phải nằm bên trong thư mục gốc cho phép (`candidate.startsWith(allowedRootDir)`) và đối chiếu đường dẫn thực (`toRealPath()`) để ngăn thoát thư mục gốc qua liên kết tượng trưng.
- **CWE-434 (Tải lên tệp nguy hiểm không kiểm soát):** Giới hạn danh sách phần mở rộng ảnh hợp lệ (`png`, `jpg`, `jpeg`, `gif`, `webp`), kiểm tra kiểu nội dung (MIME), giới hạn dung lượng tối đa `5 MB` và kiểm tra chữ ký byte đầu tệp nhằm tránh tệp mã độc giả mạo ảnh.
- **CWE-284 / CWE-862 (Kiểm soát truy cập lỏng lẻo & lộ điểm cuối quản trị):** Loại bỏ các đường dẫn quản trị (`POST /api/admin/category`, `/device`, `/employee`) khỏi nhóm công khai; tắt các điểm cuối Actuator nhạy cảm (`env`, `beans`, `heapdump`, `threaddump`, `mappings`, `configprops`, `shutdown`) và khóa `/actuator/**` chỉ cho quản trị viên (`ROLE_ADMIN`).
- **CWE-778 (Thiếu ghi nhận nhật ký bảo mật) & CWE-117 (Chèn dữ liệu giả mạo vào nhật ký):** Thiết lập kênh nhật ký bảo mật riêng `SECURITY_AUDIT` lưu ra tệp xoay vòng `logs/security-audit.log`, lọc sạch ký tự xuống dòng `\r`, `\n` và ký tự điều khiển, tuyệt đối không ghi mật khẩu hoặc chuỗi JWT nguyên bản.

---

## 3. Các thành phần mã nguồn đã triển khai

1. **Chuẩn hóa đường dẫn & Kiểm soát tệp tin**
   - `SafePathService.java`: Dịch vụ chuẩn hóa đường dẫn (`Path.normalize()`), kiểm tra thư mục gốc và kiểm duyệt ảnh tải lên.
   - `FileStorageController.java`: Đường dẫn tải tệp nội bộ có kiểm soát (`GET /api/files/download?name=...`) gắn tiêu đề `X-Content-Type-Options: nosniff`.
   - `ImageUploadController.java` & `ErrorCode.java`: Khóa quyền tải ảnh cho `ROLE_ADMIN`, kiểm duyệt tệp trước khi gửi lên Cloudinary và ẩn thông điệp lỗi nội bộ.
2. **Khóa quyền đường dẫn quản trị & Spring Boot Actuator**
   - `SecurityConfig.java`: Siết chặt phân quyền cho `/api/admin/**`, `/api/images/upload`, `/api/files/**` và `/actuator/**`; gắn bộ lọc giám sát bảo mật và bộ xử lý từ chối truy cập.
   - `application.yaml` & `pom.xml`: Khai báo Actuator với cấu hình tối thiểu (`health,info`), tắt hoàn toàn các điểm cuối lộ thông tin hệ thống và giới hạn chi tiết trạng thái chỉ hiển thị với quản trị viên.
3. **Hệ thống ghi nhật ký bảo mật có cấu trúc**
   - `SecurityAuditLogger.java` & `logback-spring.xml`: Ghi sự kiện bảo mật định dạng chuẩn ra `logs/security-audit.log` (tự động xoay vòng theo ngày và dung lượng) và cửa sổ dòng lệnh.
   - `SecurityAuditFilter.java`: Phát hiện và chặn yêu cầu chứa chuỗi leo thang đường dẫn (`..`, `%2e%2e`, `\`, `%00`), đồng thời ghi cảnh báo khi phát hiện tham số có dấu hiệu chèn mã SQL hoặc mã kịch bản XSS.
   - `SecurityAccessDeniedHandler.java`, `JwtAuthenticationEntryPoint.java`, `CustomJwtDecoder.java`, `GlobalExceptionHandler.java`, `AuthenticationService.java`: Ghi nhật ký cho các sự kiện đăng nhập thành công/thất bại, mã JWT giả mạo hoặc đã đăng xuất (trả đúng mã `401`), truy cập chưa xác thực (`401`), truy cập vượt quyền (`403`) và dữ liệu đầu vào không hợp lệ (`400`).

---

## 4. Bảng đối chiếu chi tiết Trước / Sau (`Before / After`)

Kết quả **Trước khi sửa** được đo trực tiếp trên phiên bản mã nguồn gốc `d5f4886` (không chỉnh sửa `src/main`) và lưu tại [baseline-before.txt](before/baseline-before.txt). Kết quả **Sau khi sửa** được xác minh bằng bộ kiểm thử tự động 17 ca trên cơ sở dữ liệu H2 cô lập.

| STT | Kịch bản kiểm thử | Kết quả Trước khi sửa | Kết quả Sau khi sửa | Nhật ký bảo mật ghi nhận |
| --- | --- | --- | --- | --- |
| 1 | Khách chưa đăng nhập gửi `POST /api/admin/category` | **HTTP 201** (tạo thành công danh mục quản trị) | **HTTP 401** (từ chối do chưa đăng nhập) | `UNAUTHORIZED_ACCESS` (`actor=anonymous`) |
| 2 | Khách chưa đăng nhập gửi `POST /api/admin/device` | Không bị chặn ở tầng bảo mật (`permitAll`) | **HTTP 401** (từ chối do chưa đăng nhập) | `UNAUTHORIZED_ACCESS` (`actor=anonymous`) |
| 3 | Khách chưa đăng nhập gọi `GET /api/admin/approval` | HTTP 403 (sai mã trạng thái cho người chưa đăng nhập), `0` dòng nhật ký | **HTTP 401** (đúng chuẩn yêu cầu xác thực) | `UNAUTHORIZED_ACCESS` (`actor=anonymous`) |
| 4 | Nhân viên (`EMPLOYEE`) gọi `GET /api/admin/approval` | HTTP 400 (trả sai mã lỗi do bộ xử lý ngoại lệ cũ), `0` dòng nhật ký | **HTTP 403** (từ chối do không đủ quyền) | `ACCESS_DENIED` (`actor=emp1`) |
| 5 | Nhân viên gọi `GET /actuator/env` và `/actuator/beans` | **HTTP 200** (lộ toàn bộ cấu hình và `195 KB` thông tin nội bộ) | **HTTP 403** (cấm truy cập và đã tắt khỏi danh sách công khai) | `ACCESS_DENIED` (`actor=emp1`) |
| 6 | Khách gọi `GET /actuator/health` | Chưa ẩn chi tiết cấu phần theo vai trò | **HTTP 200**, chỉ trả `{"status":"UP"}` (ẩn toàn bộ chi tiết thành phần) | Bảo đảm không lộ cấu hình hệ thống |
| 7 | Quản trị viên gọi `GET /actuator/info` và `/actuator/env` | Chưa phân tách quyền và điểm cuối nhạy cảm | `/actuator/info` → **HTTP 200**; `/actuator/env`, `beans`, `mappings` → **HTTP 404** | Đảm bảo nguyên tắc tối thiểu đặc quyền |
| 8 | Nhân viên tải lên `../../etc/passwd.jsp` qua `POST /api/images/upload` | **HTTP 200** (đẩy thẳng tệp lên Cloudinary), `0` dòng nhật ký | **HTTP 403** với nhân viên; **HTTP 400** (`code=1011`) nếu quản trị viên gửi đường dẫn vượt cấp | `ACCESS_DENIED` / `PATH_TRAVERSAL_ATTEMPT` |
| 9 | Quản trị viên tải lên `shell.jsp` hoặc ảnh giả mạo `spoofed.png` chứa `<script>` | Chưa kiểm tra phần mở rộng và byte nhận dạng đầu tệp | **HTTP 400** (`code=1012`), chặn ngay trước khi gọi Cloudinary | `MALICIOUS_FILE_UPLOAD` (`actor=admin`) |
| 10 | Tải tệp `GET /api/files/download?name=../../etc/passwd` | Chưa có chuẩn hóa `Path.normalize()` và kiểm soát thư mục gốc | **HTTP 400** (`code=1011`); tệp hợp lệ trong thư mục gốc trả **HTTP 200** kèm `X-Content-Type-Options: nosniff` | `PATH_TRAVERSAL_ATTEMPT` (mức `HIGH`) |
| 11 | Đăng nhập sai mật khẩu / gửi JWT giả mạo / dùng token sau khi đăng xuất | Không có nhật ký; JWT giả mạo gây lỗi ngoại lệ hệ thống | **HTTP 401**, không lộ mật khẩu/mã JWT, lọc ký tự xuống dòng chống giả mạo nhật ký | `AUTH_LOGIN_FAILURE`, `AUTH_INVALID_TOKEN` |
| 12 | Gửi tham số truy vấn chứa chuỗi nghi vấn SQLi (`' OR '1'='1'`) hoặc XSS (`<script>`) | Đi qua không có cảnh báo (`0` dòng nhật ký) | Hệ thống phát hiện và ghi cảnh báo mức cao (`HIGH`) | `SUSPICIOUS_INPUT` (mức `HIGH`) |
| 13 | Gửi dữ liệu sai ràng buộc hợp lệ (`POST /api/admin/employee`) | Trả HTTP 400, không có nhật ký bảo mật | **HTTP 400** và ghi nhận sự kiện kiểm tra đầu vào thất bại | `VALIDATION_FAILURE` (mức `MEDIUM`) |

### Hình ảnh bằng chứng đối chiếu & giao diện thực tế

#### Bảng đối chiếu Trước / Sau và trích xuất nhật ký bảo mật thực tế
![Bảng đối chiếu kiểm thử bảo mật Trước và Sau cùng trích xuất nhật ký security-audit.log](after/before-after-summary.png)

#### Giao diện Web kết nối Backend Spring Boot (`demo-h2`) sau khi tăng cường bảo mật
- **Trang danh sách thiết bị công khai (`/devices`):** người dùng chưa đăng nhập vẫn xem được danh mục và thiết bị công khai bình thường.

![Giao diện danh sách thiết bị công khai](after/public-devices.png)

- **Trang quản lý thiết bị của Quản trị viên (`/admin/devices`):** tài khoản `admin` đăng nhập bằng JWT hợp lệ truy cập đầy đủ chức năng quản trị.

![Giao diện quản lý thiết bị quản trị viên](after/admin-devices.png)

- **Trang lịch sử mượn của Nhân viên (`/history`):** tài khoản `nv_demo` (`ROLE_EMPLOYEE`) vẫn sử dụng bình thường các màn hình cá nhân sau khi siết phân quyền `/api/admin/**`.

![Giao diện lịch sử mượn của nhân viên](after/employee-history.png)

#### Kiểm chứng trực tiếp Actuator và chặn vượt thư mục gốc trên trình duyệt
- **Actuator công khai (`/thietbi247/actuator/health`):** chỉ hiển thị trạng thái tối giản `{"status":"UP"}`, ẩn toàn bộ cấu phần hệ thống.

![Actuator health chỉ trả trạng thái tối giản](after/actuator-health.png)

- **Chặn Path Traversal (`/thietbi247/api/files/download?name=../../etc/passwd`):** từ chối ngay với mã lỗi `1011` (`BAD_REQUEST`) và ghi nhận sự kiện `PATH_TRAVERSAL_ATTEMPT`.

![Chặn yêu cầu vượt thư mục gốc Path Traversal](after/path-traversal-blocked.png)

---

## 5. Kiểm thử hồi quy toàn bộ luồng nghiệp vụ

Bộ kiểm thử tự động được đặt trong `quan_ly_thiet_bi_muon/backend/src/test/java/com/thietbi247/backend/security/`:

- **`PathHardeningAndActuatorTest` (10 ca):** Kiểm thử chuẩn hóa đường dẫn `Path.normalize()`, chặn vượt thư mục gốc, kiểm duyệt tải ảnh, phân quyền `/api/admin/**` và khóa Spring Boot Actuator.
- **`SecurityAuditLoggingTest` (5 ca):** Kiểm chứng tự động việc phát sinh nhật ký bảo mật trên kênh `SECURITY_AUDIT`, xác minh không bị chèn dòng giả mạo (CRLF) và không rò rỉ mật khẩu hay chuỗi token.
- **`BusinessFlowRegressionTest` (1 ca toàn luồng nghiệp vụ):** Đảm bảo mọi chức năng cốt lõi vẫn hoạt động ổn định sau khi tăng cường bảo mật:
  1. Khách xem công khai danh mục (`GET /api/admin/category`) và thiết bị (`GET /api/admin/device`).
  2. Quản trị viên đăng nhập (`POST /api/auth/token`), kiểm tra tính hợp lệ mã thông báo (`introspect`) và xem thông tin cá nhân (`myinfo`).
  3. Quản trị viên tạo danh mục, tạo thiết bị và tạo tài khoản nhân viên (`EMPLOYEE`).
  4. Nhân viên đăng nhập, tạo phiếu mượn thiết bị (`POST /api/admin/request_borrow`), xem danh sách phiếu cá nhân (`GET /api/admin/request_borrow/myInfo`).
  5. Quản trị viên xem danh sách chờ duyệt (`GET /api/admin/approval`) và phê duyệt phiếu mượn (`PUT /api/admin/approval`).
  6. Nhân viên gửi báo lỗi thiết bị (`POST /api/admin/error_report`), gửi yêu cầu trả thiết bị (`POST /api/admin/return_device`), kiểm tra lịch sử và thông báo cá nhân.
  7. Nhân viên đăng xuất (`POST /api/auth/logout`) và xác nhận mã thông báo cũ bị từ chối ngay với mã `401`.

### Chạy lại kiểm thử hồi quy sau khi gộp các Pull Request khác vào nhánh `dev`

Sau khi các thành viên khác hoàn tất gộp PR (Issue #1 đến #4) vào `dev`, thực hiện đồng bộ và chạy lại toàn bộ kiểm thử:

```powershell
git fetch origin
git checkout feat/txt-test-logs
git merge origin/dev
cd quan_ly_thiet_bi_muon\backend
.\mvnw.cmd test
```

---

## 6. Kịch bản trình diễn (Demo)

Xem hướng dẫn chi tiết từng bước thực hiện (chuẩn bị dữ liệu, câu lệnh kiểm thử, kết quả đối chiếu Trước/Sau và cách quan sát trực tiếp tệp nhật ký `logs/security-audit.log`) tại [DEMO_SCRIPT.md](DEMO_SCRIPT.md).
