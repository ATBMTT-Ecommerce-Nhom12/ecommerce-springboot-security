package com.thietbi247.backend.service;

import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.dto.responsitory.ChatAIReponse;
import com.thietbi247.backend.exception.AppException;
import com.thietbi247.backend.util.HtmlSanitizerUtil;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.content.Media;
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

    public ChatAIService(ChatClient.Builder builder) {
        chatClient = builder.build();
    }

    public ChatAIReponse chatImageOptional(MultipartFile file, String message) {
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

        String data = promptBuilder.call().content();

        // Safely convert Markdown to allowlisted HTML (escapes raw HTML & blocks javascript: URLs)
        String safeHtml = HtmlSanitizerUtil.renderSafeMarkdownToHtml(data);

        return ChatAIReponse.builder()
                .message(safeHtml)
                .build();
    }
}
