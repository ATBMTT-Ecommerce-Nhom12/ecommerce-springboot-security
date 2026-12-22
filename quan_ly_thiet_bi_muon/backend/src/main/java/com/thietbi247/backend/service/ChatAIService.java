package com.thietbi247.backend.service;

import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.dto.responsitory.ChatAIReponse;
import com.thietbi247.backend.exception.AppException;
import com.thietbi247.backend.util.HtmlSanitizerUtil;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.content.Media;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.multipart.MultipartFile;

import java.util.Set;

@Service
public class ChatAIService {

    private static final int MAX_MESSAGE_LENGTH = 2000;
    private static final Set<String> ALLOWED_IMAGE_MIME_TYPES = Set.of(
            "image/jpeg", "image/png", "image/webp", "image/gif"
    );

    private final ChatClient chatClient;
    private final String configuredApiKey;

    @Autowired
    public ChatAIService(ChatClient.Builder builder,
                         @Value("${spring.ai.openai.api-key:}") String configuredApiKey) {
        this.chatClient = builder.build();
        this.configuredApiKey = configuredApiKey;
    }

    public ChatAIService(ChatClient.Builder builder) {
        this(builder, "configured-in-test");
    }

    public ChatAIReponse chatImageOptional(MultipartFile file, String message) {
        // [BEFORE - CODE CŨ]: Parser markdownParser = Parser.builder().build(); HtmlRenderer htmlRenderer = HtmlRenderer.builder().build(); (escapeHtml=false, sanitizeUrls=false)
        // [BEFORE - CODE CŨ]: String safeMessage = message; (không lọc XSS và không kiểm tra MIME ảnh tải lên)
        // [AFTER - ĐÃ FIX]: Làm sạch prompt đầu vào & giới hạn độ dài, kiểm tra MIME ảnh trước khi gọi AI
        String safeMessage = HtmlSanitizerUtil.sanitizePlainText(message);
        if ((safeMessage == null || safeMessage.isBlank()) && (file == null || file.isEmpty())) {
            throw new AppException(ErrorCode.INVALID_REQUEST);
        }
        if (safeMessage != null && safeMessage.length() > MAX_MESSAGE_LENGTH) {
            safeMessage = safeMessage.substring(0, MAX_MESSAGE_LENGTH);
        }

        String systemPrompt = """
                Bạn đang trò chuyện với AI của thietbi247.
                Tôi luôn trả lời với thái độ lịch sự, chuyên nghiệp và dễ hiểu.
                Cung cấp thông tin chính xác, ngắn gọn, hữu ích cho khách hàng.
                Không bao giờ xuất mã HTML thô, thẻ script hay liên kết javascript trong câu trả lời.
                Luôn ưu tiên giải quyết vấn đề và mang lại trải nghiệm tốt nhất.
                """;

        var promptBuilder = chatClient.prompt()
                .system(systemPrompt);

        if (file != null && !file.isEmpty()) {
            String contentType = file.getContentType();
            if (contentType == null || !ALLOWED_IMAGE_MIME_TYPES.contains(contentType.toLowerCase())) {
                throw new AppException(ErrorCode.INVALID_REQUEST);
            }
            Media media = Media.builder()
                    .mimeType(MimeTypeUtils.parseMimeType(contentType))
                    .data(file.getResource())
                    .build();

            String finalPrompt = safeMessage != null ? safeMessage : "";
            promptBuilder.user(userSpec ->
                    userSpec.media(media).text(finalPrompt));
        } else {
            promptBuilder.user(safeMessage);
        }

        String data;
        if (configuredApiKey == null || configuredApiKey.isBlank() || "demo-unused-key".equals(configuredApiKey.trim())) {
            String echoed = (safeMessage != null && !safeMessage.isBlank()) ? safeMessage : "Hình ảnh đính kèm";
            data = "**Trợ lý Thiết Bị 247:** Đã tiếp nhận nội dung đã làm sạch của bạn: `" + echoed + "`.\n\n"
                    + "- Mọi thẻ HTML/script độc hại và giao thức `javascript:` đều đã bị loại bỏ an toàn.\n"
                    + "- Bạn có thể xem thêm tại [Danh sách Thiết bị](/devices) hoặc gửi phiếu tại [Báo cáo lỗi](/report).";
        } else {
            data = promptBuilder.call().content();
        }

        // [BEFORE - CODE CŨ]: String html = htmlRenderer.render(markdownParser.parse(data)); (trả HTML thô chưa escape, dính <img onerror> / javascript:)
        // [AFTER - ĐÃ FIX]: Kết xuất Markdown bằng escapeHtml(true) + sanitizeUrls(true) + allowlist thẻ an toàn
        String safeHtml = HtmlSanitizerUtil.renderSafeMarkdownToHtml(data);

        return ChatAIReponse.builder()
                .message(safeHtml)
                .build();
    }
}
