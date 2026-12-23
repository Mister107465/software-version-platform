package com.example.versionplatform.distribution.controller;

import com.example.versionplatform.common.ApiResponse;
import com.example.versionplatform.distribution.dto.TicketDtos.TicketRequest;
import com.example.versionplatform.distribution.dto.TicketDtos.TicketResponse;
import com.example.versionplatform.distribution.service.FileDownloadService;
import com.example.versionplatform.security.SecurityUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "分发下载")
@RestController
@RequestMapping("/api/v1/files")
@RequiredArgsConstructor
public class FileController {

    private final FileDownloadService fileDownloadService;

    @Operation(summary = "申请短时效下载票据")
    @PostMapping("/ticket")
    public ApiResponse<TicketResponse> ticket(@Valid @RequestBody TicketRequest request) {
        var user = SecurityUtil.currentUserOrNull();
        return ApiResponse.ok(fileDownloadService.createTicket(request, user == null ? null : user.getId()));
    }

    @Operation(summary = "凭票据下载文件（支持匿名，短时效）")
    @GetMapping("/download")
    public ResponseEntity<Resource> download(@RequestParam String token, HttpServletRequest request) {
        return fileDownloadService.download(token, request);
    }
}
