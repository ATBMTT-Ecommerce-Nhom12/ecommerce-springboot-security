# Kiểm soát truy cập và quyền sở hữu dữ liệu

**Lê Văn Tiến · Nhóm 12 · Đảm bảo an toàn hệ thống thông tin · 15/12/2026**

[Issue #1](https://github.com/ATBMTT-Ecommerce-Nhom12/ecommerce-springboot-security/issues/1) · Nhánh `feat/tien-access-control` · Nhánh đích `dev`

## 1. Kết quả chính

Trong bộ 16 ca đối chiếu, bản gốc đạt 1 ca và bản sửa đạt cả 16. Mười lăm ca chưa đạt ban đầu bao gồm cả lỗi phản hồi HTTP. Không thể coi đây là 15 lần truy cập thành công vào dữ liệu của người khác.

Hai ca có tác động trực tiếp đến lịch sử cho thấy sự khác biệt rõ nhất. Trên bộ dữ liệu giả lập, khi nhân viên A gửi yêu cầu trả hoặc báo lỗi liên quan tới phiếu của B, bản gốc ghi thêm một phê duyệt và một dòng lịch sử trong mỗi ca. Bản sửa trả HTTP 404, giữ nguyên bốn phê duyệt, bốn dòng lịch sử và các mốc thời gian của B. Các ca dương xác nhận người sở hữu vẫn thực hiện được thao tác hợp lệ.

| Hạng mục | Kết quả | Bằng chứng |
| --- | --- | --- |
| Cùng 16 ca MockMvc, Service và H2 | 1/16 → 16/16 | [Log trước](before/mockmvc.txt) · [Log sau](after/mockmvc.txt) |
| Toàn bộ Maven test | 74 đạt, 0 lỗi, 0 bỏ qua, đã gồm 16 ca trên | [Tổng hợp Maven và Vite](after/build.txt) |
| Giao diện kết nối Spring Boot qua HTTP | 20 bước kiểm tra đạt, gồm đăng nhập, phân quyền, duyệt, trả và đăng xuất | [Nhật ký Chromium](after/browser.txt) |
| Bản dựng React | Vite 7.3.7 hoàn tất, 2.081 mô-đun | [Kết quả build](after/build.txt) |

## 2. CVE tham chiếu và cách áp dụng

Các ví dụ bên dưới dùng để đối chiếu nguyên nhân và cách khắc phục. Điểm CVSS thuộc về sản phẩm trong từng hồ sơ CVE. Chưa có cơ sở gán các mã CVE hoặc điểm số này cho ứng dụng của nhóm.

| CVE | Công bố | Điểm và phân loại | Phạm vi và bản sửa |
| --- | --- | --- | --- |
| [CVE-2026-54322](https://www.cve.org/CVERecord?id=CVE-2026-54322) | Hồ sơ CVE 23/06/2026, thông báo dự án 09/06/2026 | CVSS 3.1 **7,7** cao, CWE-639 và CWE-862 | Daytona trước 0.185.0, sửa trong 0.185.0 |
| [CVE-2026-66849](https://www.cve.org/CVERecord?id=CVE-2026-66849) | Hồ sơ CVE 14/10/2026, thông báo dự án 29/08/2026 | CVSS 3.1 **4,3** trung bình theo CISA ADP, CWE-284 | Gitea đến 1.27.2, sửa trong 1.27.3 |
| [CVE-2024-38821](https://spring.io/security/cve-2024-38821/) | Spring công bố 22/10/2024, NVD ghi nhận 28/10/2024 | CVSS 4.0 **9,3** nghiêm trọng theo GHSA, CWE-285 và CWE-770 | Spring Security WebFlux, ví dụ nhánh 6.3.0–6.3.3 sửa ở 6.3.4, nhánh 6.2.0–6.2.6 sửa ở 6.2.7 |

### Phạm vi của khóa dữ liệu

Daytona kiểm tra quyền của người gọi trong một tổ chức nhưng tra vai trò đích theo mã riêng lẻ. Bản sửa ràng buộc cả tổ chức khi tra cứu và trả về kết quả không tìm thấy nếu bản ghi nằm ngoài phạm vi. Với hệ thống mượn thiết bị, truy vấn một phiếu để thay đổi trạng thái phải đồng thời xác nhận người mượn và chủ thể của phê duyệt. Mã phiếu do giao diện gửi chỉ giúp chọn bản ghi.

Nguồn gồm [thông báo Daytona](https://github.com/daytonaio/daytona/security/advisories/GHSA-qxvm-pcfm-qc39), [GitHub Advisory Database](https://github.com/advisories/GHSA-qxvm-pcfm-qc39) và [hồ sơ ngày công bố](https://vulnerability.circl.lu/vuln/fkie_cve-2026-54322).

### Quyền theo vai trò

Gitea áp dụng điều kiện khác nhau cho kho gói của tổ chức và kho của cá nhân. Nhánh xử lý kho cá nhân đã bỏ qua trạng thái hạn chế của tài khoản. Bản 1.27.3 bổ sung kiểm tra đối với nhóm tài khoản này. Bài học cho dự án là phải kiểm tra riêng từng quyền đọc, ghi, xem toàn bộ và duyệt, kể cả khi tất cả cùng nằm dưới tiền tố URL quản trị.

Nguồn gồm [thông báo Gitea](https://github.com/go-gitea/gitea/security/advisories/GHSA-px3q-x2mm-55wg), [bản phát hành 1.27.3](https://blog.gitea.com/release-of-1.27.3/) và [bản ghi CVE kèm điểm CISA ADP](https://db.gcve.eu/vuln/cve-2026-66849).

### Quy tắc đường dẫn trong Spring Security

CVE-2024-38821 liên quan tới WebFlux phục vụ tài nguyên tĩnh có quy tắc giới hạn truy cập. Bản sửa bổ sung tường lửa ở chuỗi lọc WebFlux nhằm kiểm tra yêu cầu trước khi chọn chuỗi xử lý. Dự án dùng Spring MVC với Servlet. Phần áp dụng ở đây là thu hẹp danh sách URL công khai, phân biệt phương thức HTTP và giữ kiểm tra ở Service khi có nhiều đường gọi tới cùng nghiệp vụ.

Nguồn gồm [khuyến cáo của Spring](https://spring.io/security/cve-2024-38821/), [phân loại và điểm GHSA](https://github.com/advisories/GHSA-c4q5-6c82-3qpw) và [thay đổi của Spring Security](https://github.com/spring-projects/spring-security/commit/4ce7cde15599c0447163fd46bac616e03318bf5b).

## 3. Đối chiếu trước và sau

Bản gốc của cả hai nhánh tại thời điểm lấy mã là `d5f4886`. Nhật ký trước sửa được lưu từ lần chạy lúc 20:35 ngày 15/12/2026. Đã kiểm tra lại mã SHA-256 của lớp `AccessControlRegressionTest` và tệp `access-fixtures.sql` giữa hai lần chạy. Cả hai tệp giống nhau. Phần trước sửa chỉ bổ sung phụ thuộc và cấu hình kiểm thử vào backend gốc. Mỗi ca MockMvc này chạy trong giao dịch riêng có hoàn tác. Dòng `flush` phản ánh trạng thái SQL trong giao dịch, trước khi hoàn tác.

| Trường hợp | Trước sửa | Sau sửa và cách kiểm chứng |
| --- | --- | --- |
| Khách xem lịch sử cá nhân | 403 | 401, phản hồi yêu cầu xác thực |
| Alice xem lịch sử của mình | 200, đúng hai dòng của Alice | 200, vẫn đúng hai dòng |
| Kỹ thuật viên chỉ có quyền kỹ thuật xem lịch sử báo lỗi nhân viên | 200, tập rỗng | 403 ngay tại bộ lọc |
| Alice xem danh sách lịch sử, thông báo, phiếu mượn hoặc phê duyệt toàn hệ thống | HTTP 400, nội dung ghi FORBIDDEN | HTTP 403 nhất quán với nội dung |
| Alice xử lý phê duyệt của Bob | Đã từ chối nhưng HTTP 400 | 403, phiếu vẫn chờ và không phát sinh thông báo |
| Nhân viên xem hoặc xóa toàn bộ lượt trả, xem toàn bộ lịch sử công việc | 200 trên tập rỗng | 403. Kết quả trước chỉ chứng minh đường gọi được chấp nhận trên tập rỗng |
| Xóa thông báo của Bob | URL trả 404 rỗng do ánh xạ sai. Gọi trực tiếp Service làm số dòng của thông báo giảm còn 0 | URL trả 404 có cấu trúc. Service từ chối, còn 1 dòng. Alice xóa được thông báo của mình |
| Hủy phiếu chờ của Bob | Trả 200 trước khi xác nhận ghi cơ sở dữ liệu | 404, dòng phiếu vẫn còn. Không suy diễn rằng bản cũ đã xóa vĩnh viễn |
| Trả hoặc báo lỗi trên phiếu của Bob | Mỗi ca trả 201, lịch sử của Bob thay đổi, số phê duyệt và lịch sử tăng từ 4 lên 5 | Mỗi ca trả 404, không ghi mới và không đổi mốc thời gian |

**Bằng chứng kiểm thử.** Hai ảnh dưới đây trình bày dữ liệu trích từ log MockMvc. Các tệp văn bản kèm theo chứa phương thức, đường dẫn, nội dung yêu cầu, mã HTTP, phản hồi và các kiểm tra dữ liệu bằng tài khoản giả lập. Không lưu thông tin xác thực.

[Before] · [Log gốc đã lọc](before/mockmvc.txt)

![Bảng trích từ log 16 ca trước khi sửa](before/test-results.png)

[After] · [Log gốc đã lọc](after/mockmvc.txt)

![Bảng trích từ log 16 ca sau khi sửa](after/test-results.png)

## 4. Thiết kế quyền sau sửa

Các đường dẫn dưới đây tương đối so với `/thietbi247/api`. Spring Security so khớp phần sau context path. Quy tắc cá nhân đứng trước quy tắc chung của `/admin/**`.

| Chủ thể | Thao tác | Phạm vi |
| --- | --- | --- |
| Khách | GET `admin/category`, `admin/device`, `admin/device/{name}`. POST `auth/token`, `auth/introspect`, `auth/logout`, `chat_AI` | Danh mục và chức năng công khai hiện có. Introspect và logout kiểm tra token đầu vào |
| ADMIN, EMPLOYEE hoặc TECHNICIAN | GET `admin/employee/myinfo` | Hồ sơ hiện tại |
| ADMIN hoặc EMPLOYEE | GET `admin/category/{id}` | Chi tiết danh mục |
| EMPLOYEE | GET các lịch sử cá nhân, thông báo, số chưa đọc, phiếu mượn, phiếu chưa trả, lượt trả và báo lỗi của mình | Ràng buộc tài khoản trong truy vấn |
| EMPLOYEE | POST yêu cầu mượn, trả, báo lỗi. DELETE một thông báo hoặc một phiếu mượn | Chủ sở hữu, trạng thái hợp lệ. Chỉ hủy phiếu chờ |
| TECHNICIAN | GET công việc được giao, tiến độ và lịch sử cá nhân. PUT `admin/task` | Tra theo cả mã công việc và kỹ thuật viên |
| ADMIN | Danh sách toàn hệ thống, quản lý vai trò, quyền, tài khoản, thiết bị, tải ảnh, duyệt và thao tác hàng loạt | Các thao tác quản trị được kiểm soát tại URL và Service |
| Các đường dẫn còn lại | Từ chối mặc định | Giữ xử lý CORS preflight và điều phối lỗi nội bộ |

### Xác thực và chủ sở hữu

- [SecurityConfig](../../quan_ly_thiet_bi_muon/backend/src/main/java/com/thietbi247/backend/config/SecurityConfig.java) giới hạn quyền theo phương thức HTTP. [CurrentUser](../../quan_ly_thiet_bi_muon/backend/src/main/java/com/thietbi247/backend/service/CurrentUser.java) xác định tài khoản từ danh tính đã xác thực. Tài khoản có cả ADMIN và EMPLOYEE vẫn chỉ thấy dữ liệu của mình khi gọi API cá nhân.
- [CustomJwtDecoder](../../quan_ly_thiet_bi_muon/backend/src/main/java/com/thietbi247/backend/config/impl/CustomJwtDecoder.java) kiểm tra chữ ký HS512, nguồn cấp, thời hạn, mã phiên, trạng thái thu hồi và sự khớp đúng giữa mã tài khoản, tên đăng nhập và quyền hiện hành. Tên quyền thông thường không được tạo vai trò mới qua tiền tố `ROLE_`.
- [BorrowAccess](../../quan_ly_thiet_bi_muon/backend/src/main/java/com/thietbi247/backend/service/BorrowAccess.java) giới hạn truy vấn theo người dùng, kiểm tra liên kết lịch sử và phê duyệt trước khi ghi. Phiếu đã trả hoặc chưa được duyệt không được dùng để tạo lượt trả. Việc lấy danh sách chưa trả xét liên kết trả thiết bị và ngày trả, vì mỗi yêu cầu hợp lệ vốn đã có lịch sử.
- [ApprovalService](../../quan_ly_thiet_bi_muon/backend/src/main/java/com/thietbi247/backend/service/ApprovalService.java) khóa bản ghi trong giao dịch và chỉ xử lý quyết định khi phiếu đang chờ. Ghi quyết định và tạo thông báo cùng giao dịch. Hai lần duyệt đồng thời trong bài kiểm thử cho một phản hồi 200, một phản hồi 409 và đúng một thông báo.
- [PrivateRoute](../../quan_ly_thiet_bi_muon/frontend/src/components/shared/PrivateRoute.jsx) chuyển người dùng về trang phù hợp với vai trò. Backend kiểm tra lại mọi yêu cầu. 401 của phiên đang dùng dẫn về đăng nhập. 403 giữ nguyên phiên.

| HTTP | Ý nghĩa trong các ca kiểm thử |
| --- | --- |
| 400 | Thiếu dữ liệu, quyết định không hợp lệ hoặc phiếu mượn chưa được duyệt |
| 401 | Thiếu xác thực, token sai, đã thu hồi hoặc không còn phù hợp với quyền hiện tại |
| 403 | Tài khoản đã xác thực nhưng thiếu vai trò |
| 404 | Đối tượng không tồn tại hoặc nằm ngoài phạm vi của tài khoản. Cùng thông báo cho cả hai trường hợp |
| 409 | Trạng thái đã thay đổi, yêu cầu trùng hoặc cố hủy phiếu đã quyết định |

Tài liệu kỹ thuật tham khảo gồm [OWASP IDOR Prevention](https://cheatsheetseries.owasp.org/cheatsheets/Insecure_Direct_Object_Reference_Prevention_Cheat_Sheet.html), [Spring Security Request Authorization](https://docs.spring.io/spring-security/reference/servlet/authorization/authorize-http-requests.html) và [Spring Method Security](https://docs.spring.io/spring-security/reference/servlet/authorization/method-security.html).

## 5. Kiểm thử và tái hiện

Môi trường đã chạy gồm OpenJDK 21.0.13.1, biên dịch cho Java 17, Maven 3.9.11, Spring Boot 3.5.3, H2 2.3.232 ở chế độ MySQL, Node 24.24.0, npm 11.21.3 và Chromium 158. Cơ sở dữ liệu trong bộ nhớ tách biệt với dữ liệu phát triển. Bộ test không gọi Cloudinary hay dịch vụ AI.

| Lớp kiểm thử | Số ca đạt | Nội dung |
| --- | ---: | --- |
| AccessControlRegressionTest | 16 | Đối chiếu trước và sau, kiểm tra trạng thái SQL |
| OwnershipTest | 19 | Chủ sở hữu hợp lệ, tài khoản khác, nhiều vai trò, liên kết sai, thao tác trùng, kiểm tra Service trực tiếp |
| UrlAuthorizationTest | 34 | Phương thức HTTP, CORS, nội dung công khai, nhân viên, quản trị và kỹ thuật viên |
| JwtAccessTest | 3 | Đăng nhập thực trên H2, thay đổi quyền, đăng xuất, token sai và phân tách quyền với vai trò |
| ConcurrentDecisionTest | 1 | Hai yêu cầu duyệt đồng thời trong hai giao dịch |
| BackendApplicationTests | 1 | Khởi tạo ứng dụng |
| **Tổng** | **74** | **0 thất bại, 0 lỗi, 0 bỏ qua** |

Chạy từ thư mục gốc của repo bằng PowerShell với JDK 17 hoặc 21 và Node tương thích Vite 7. Cần tải các gói phụ thuộc nếu chạy lần đầu.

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

Maven đọc [dữ liệu kiểm thử](../../quan_ly_thiet_bi_muon/backend/src/test/resources/access-fixtures.sql) qua [cấu hình test](../../quan_ly_thiet_bi_muon/backend/src/test/resources/application.properties). Kết quả từng lớp nằm trong `backend/target/surefire-reports`. Các dòng bắt đầu bằng `ACL |` dùng để đối chiếu với hai nhật ký ở mục 3.

### Kiểm tra giao diện

Phiên kiểm thử Chromium riêng kết nối bản dựng React ở cổng 5173 với Spring Boot ở cổng 8081 trên máy cục bộ. Phiên này dùng dữ liệu mẫu, mật khẩu ngẫu nhiên chỉ tồn tại khi chạy và một công việc được giao cho kỹ thuật viên. Kiểm tra trình duyệt được thực hiện riêng với Maven và lệnh build. Để trình diễn lại trên dữ liệu thử, dùng hai nhân viên, một quản trị viên và một kỹ thuật viên.

1. Mở trang phê duyệt khi chưa đăng nhập. Trình duyệt chuyển tới trang đăng nhập.
2. Đăng nhập lần lượt bằng Alice và Bob. Kiểm tra mỗi người chỉ thấy thông báo tương ứng. Alice có hai dòng lịch sử và không mở được trang quản trị hay trang kỹ thuật.
3. Quản trị viên xem bốn yêu cầu và duyệt phiếu chờ của Alice. Phiếu của Bob vẫn chờ.
4. Alice xem lại quyết định và gửi yêu cầu trả. Lịch sử tăng từ hai lên ba dòng.
5. Kỹ thuật viên xem công việc được giao rồi đăng xuất. Truy cập lại lịch sử công việc phải yêu cầu đăng nhập.

| Ảnh chụp từ ứng dụng | Tệp |
| --- | --- |
| Lịch sử hợp lệ trước sửa | [Ảnh trước](before/employee-history.png) · [Nhật ký](before/browser.txt) |
| Lịch sử hợp lệ sau sửa | [Ảnh sau](after/employee-history.png) |
| Thông báo của Alice | [Ảnh thông báo](after/employee-notifications.png) |
| Màn hình duyệt của quản trị viên | [Ảnh phê duyệt](after/admin-approval.png) |

Bản giao diện trước sửa chỉ đổi chữ hoa trong đường dẫn import `NotificationService` để Vite dựng được trên Linux. Ảnh lịch sử trước và sau xác nhận luồng hợp lệ vẫn hoạt động. Bằng chứng từ chối truy cập nằm ở các phản hồi MockMvc và trạng thái cơ sở dữ liệu.

## 6. Lưu ý khi tích hợp

- Người dùng cần đăng nhập lại sau khi triển khai vì token có thêm mã tài khoản và kiểm tra nguồn cấp. Đặt `JWT_SIGNER_KEY` bằng bí mật ngẫu nhiên tối thiểu 64 byte, dùng chung giữa các máy chủ cần xác thực cùng phiên. Khi để trống, ứng dụng tạo khóa tạm cho tiến trình hiện tại và yêu cầu đăng nhập lại sau mỗi lần khởi động. Không đưa khóa vào Git.
- Cấu hình Hibernate giới hạn độ sâu tải liên kết ở mức 2 để tránh truy vấn nối quá sâu giữa lịch sử, phê duyệt và phiếu mượn. Bộ kiểm thử đọc lại dữ liệu đã ghi và đã chạy với `open-in-view=false`.
- Kết quả xác nhận hành vi trên H2. Cần kiểm tra lại khóa đồng thời trên MySQL thực khi tích hợp với môi trường nhóm. Chưa kiểm thử dịch vụ AI, tải ảnh ra ngoài hoặc dữ liệu sản xuất. Không có thao tác gửi yêu cầu tới hệ thống triển khai của nhóm.
