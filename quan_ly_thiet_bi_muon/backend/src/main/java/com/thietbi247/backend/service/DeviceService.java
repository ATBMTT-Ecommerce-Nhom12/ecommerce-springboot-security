package com.thietbi247.backend.service;

import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.dto.request.DeviceCreatRequest;
import com.thietbi247.backend.dto.request.DeviceUpdateRequest;
import com.thietbi247.backend.dto.responsitory.DeviceResponse;
import com.thietbi247.backend.entity.Device;
import com.thietbi247.backend.exception.AppException;
import com.thietbi247.backend.mapper.DeviceMapper;
import com.thietbi247.backend.repository.DeviceRepository;
import com.thietbi247.backend.util.HtmlSanitizerUtil;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
@Slf4j
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class DeviceService {
    DeviceMapper mapper;
    DeviceRepository repository;

    @PreAuthorize("hasRole('ADMIN')")
    public DeviceResponse createDevice(DeviceCreatRequest request) {
        // [BEFORE - CODE CŨ]: Device device = mapper.toDevice(request); (lưu thẳng productName, description, status và URL image chứa javascript:/data: vào DB)
        // [AFTER - ĐÃ FIX]: Làm sạch text và kiểm duyệt allowlist URL ảnh bằng HtmlSanitizerUtil
        Device device = mapper.toDevice(request);
        device.setProductName(HtmlSanitizerUtil.sanitizeRequiredPlainText(request.getProductName()));
        device.setDescription(HtmlSanitizerUtil.sanitizePlainText(request.getDescription()));
        device.setStatus(HtmlSanitizerUtil.sanitizePlainText(request.getStatus()));
        device.setImage(HtmlSanitizerUtil.sanitizeUrl(request.getImage()));
        repository.save(device);
        return mapper.toDeviceResponse(device);
    }


    public List<DeviceResponse> getAllDevices() {
        List<Device> devices = repository.findAll();
        return devices.stream()
                .map(mapper::toDeviceResponse)
                .collect(Collectors.toList());
    }

    @PreAuthorize("hasRole('ADMIN')")
    public void deleteDevice(String id){
        if (!repository.existsById(id)){
            throw new AppException(ErrorCode.DEVICE_NOT_EXISTS);
        }
        repository.deleteById(id);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public void updateDevice(DeviceUpdateRequest request){
        Device device = repository.findById(request.getId()).orElseThrow(() ->
                new AppException(ErrorCode.DEVICE_NOT_EXISTS));

        // [BEFORE - CODE CŨ]: mapper.updateDevice(device, request); (chưa lọc XSS tên/mô tả và URL ảnh)
        // [AFTER - ĐÃ FIX]: Áp dụng sanitizeRequiredPlainText / sanitizePlainText / sanitizeUrl khi cập nhật
        mapper.updateDevice(device, request);
        device.setProductName(HtmlSanitizerUtil.sanitizeRequiredPlainText(request.getProductName()));
        device.setDescription(HtmlSanitizerUtil.sanitizePlainText(request.getDescription()));
        device.setStatus(HtmlSanitizerUtil.sanitizePlainText(request.getStatus()));
        device.setImage(HtmlSanitizerUtil.sanitizeUrl(request.getImage()));
        repository.save(device);
    }

    // [CODE CU - BEFORE FIX Task #2]
    // public List<DeviceResponse> getDeviceByName(String name){
    //     List<Device> devices = repository.findByProductNameContainingIgnoreCase(name);
    //     if (devices.isEmpty()){
    //         throw new AppException(ErrorCode.DEVICE_NOT_EXISTS);
    //     }
    //     return devices.stream().map(mapper::toDeviceResponse).collect(Collectors.toList());
    // }
    private static final Pattern ZERO_WIDTH_AND_CONTROL_PATTERN = Pattern.compile("[\\u200B-\\u200D\\uFEFF\\p{Cntrl}]");
    private static final Pattern REPEATED_WILDCARD_PATTERN = Pattern.compile("(?:_{3,}|%{3,})");

    // [CODE CO BAN - BASIC FIX Task #2]
    // public List<DeviceResponse> getDeviceByName(String name){
    //     if (name == null || name.trim().isEmpty()) {
    //         throw new IllegalArgumentException("Từ khóa tìm kiếm thiết bị không được để trống hoặc chỉ chứa khoảng trắng");
    //     }
    //     String normalizedName = name.trim();
    //     if (normalizedName.length() > 100) {
    //         throw new IllegalArgumentException("Từ khóa tìm kiếm thiết bị không được vượt quá 100 ký tự");
    //     }
    //     List<Device> devices = repository.findByProductNameContainingIgnoreCase(normalizedName);
    //     if (devices.isEmpty()){
    //         throw new AppException(ErrorCode.DEVICE_NOT_EXISTS);
    //     }
    //     return devices.stream().map(mapper::toDeviceResponse).collect(Collectors.toList());
    // }
    // [CODE NANG CAO - ADVANCED FIX Task #2] Loại bỏ ký tự zero-width/control, giữ trim & giới hạn 100 ký tự, và chặn lặp wildcard (_ hoặc % >= 3 lần)
    public List<DeviceResponse> getDeviceByName(String name){
        if (name == null) {
            throw new IllegalArgumentException("Từ khóa tìm kiếm thiết bị không được để trống");
        }
        String sanitized = ZERO_WIDTH_AND_CONTROL_PATTERN.matcher(name).replaceAll("").trim();
        if (sanitized.isEmpty()) {
            throw new IllegalArgumentException("Từ khóa tìm kiếm thiết bị không được để trống hoặc chỉ chứa ký tự điều khiển/khoảng trắng");
        }
        if (sanitized.length() > 100) {
            throw new IllegalArgumentException("Từ khóa tìm kiếm thiết bị không được vượt quá 100 ký tự");
        }
        if (REPEATED_WILDCARD_PATTERN.matcher(sanitized).find()) {
            throw new IllegalArgumentException("Từ khóa tìm kiếm không được chứa ký tự wildcard (_ hoặc %) lặp liên tiếp từ 3 lần trở lên");
        }
        List<Device> devices = repository.findByProductNameContainingIgnoreCase(sanitized);
        if (devices.isEmpty()){
            throw new AppException(ErrorCode.DEVICE_NOT_EXISTS);
        }
        return devices.stream().map(mapper::toDeviceResponse).collect(Collectors.toList());
    }

    @PreAuthorize("hasRole('ADMIN')")
    public void deleteAllDevice() {
       repository.deleteAll();
    }


}
